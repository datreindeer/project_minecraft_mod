package com.mechanical.worldgen;

import static com.mechanical.Mechanical.ENTITY_TYPES;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.StoneFamilies;
import com.mechanical.people.SpawnSpirit;
import com.mechanical.people.StoneWatchers;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * The World Spawn Monument (docs/spawn-monument.md): a weathered Dolomite ruin on a raised, stepped platform where new
 * players arrive, light-blue Spirit Orbs burning on its pillars and over its gateway arch, and the {@link SpawnSpirit}
 * keeping it. A new world builds it once, on dry land near vanilla's spawn, moves the world spawn onto the platform and
 * sets respawn_radius so players land on it. An old world never builds it by itself: an op runs
 * /structure world_spawn [x z]. The spirit is put back whenever a player is near and it is missing. Marked on both maps
 * (landmark kind world_spawn). Blocks, spirit art, lang: scripts/gen_spawn_monument.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class SpawnMonument {
    /** A glowing orb in a stone cradle, set on the pillars. Unbreakable like the waystone's blocks. */
    public static final DeferredBlock<OrbBlock> ORB = Mechanical.BLOCKS.registerBlock("spirit_orb", OrbBlock::new,
            p -> p.mapColor(MapColor.COLOR_LIGHT_BLUE).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE)
                    .sound(SoundType.AMETHYST).lightLevel(s -> 15).noOcclusion().isValidSpawn((s, l, pos, e) -> false));
    /** The rune star at the heart of the platform. */
    public static final DeferredBlock<Block> SIGIL = Mechanical.BLOCKS.registerBlock("spirit_sigil", Block::new,
            p -> p.mapColor(MapColor.STONE).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE)
                    .sound(SoundType.DEEPSLATE_TILES).lightLevel(s -> 15).isValidSpawn((s, l, pos, e) -> false));
    /** The ring of small runes round the sigil, so the platform itself glows at night. */
    public static final DeferredBlock<Block> RUNE = Mechanical.BLOCKS.registerBlock("spirit_rune", Block::new,
            p -> p.mapColor(MapColor.STONE).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE)
                    .sound(SoundType.DEEPSLATE_TILES).lightLevel(s -> 11).isValidSpawn((s, l, pos, e) -> false));
    public static final DeferredHolder<EntityType<?>, EntityType<SpawnSpirit>> SPIRIT = ENTITY_TYPES.registerEntityType(
            "spawn_spirit", SpawnSpirit::new, MobCategory.MISC, b -> b.sized(0.7F, 2.3F).eyeHeight(2.0F).clientTrackingRange(10).fireImmune());

    /** The respawn_radius set with the monument: everyone lands on the open 5 x 5 in the middle of the platform. */
    public static final int SPAWN_RADIUS = 2;
    /** Where the spirit floats, from the centre: the north edge of the platform, between two orb pillars, under the arch. */
    static final int SPIRIT_DZ = -3;
    public static final String LANDMARK = "world_spawn";

    public static void init(IEventBus modEventBus) {
        com.mechanical.people.SpawnSpiritTest.init(modEventBus);
        com.mechanical.people.SpawnIntro.init();
        SpawnPoints.init();
        com.mechanical.people.SpawnIntroTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(SPIRIT.get(), SpawnSpirit.createAttributes().build());
    }

    // ------------------------------------------------------------------ the record

    /** Whether a new world still owes its monument, where the last one built stands (its centre, at the feet of whoever spawns) (an old world's stored "name" is ignored). */
    static final class Data extends SavedData {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("pending", false).forGetter(d -> d.pending),
                BlockPos.CODEC.optionalFieldOf("centre").forGetter(d -> Optional.ofNullable(d.centre)))
                .apply(i, (p, c) -> new Data(p, c.orElse(null))));
        private static final SavedDataType<Data> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "spawn_monument"),
                () -> new Data(false, null), CODEC);

        boolean pending;
        @Nullable BlockPos centre;

        private Data(boolean pending, @Nullable BlockPos centre) {
            this.pending = pending;
            this.centre = centre;
        }

        static Data get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }
    }

    /** The world's name: always Ealdmark (docs/warded-wood-plan.md), lang key place.mechanical.ealdmark. Old worlds' stored random names are ignored. */
    public static String worldName() {
        return "Ealdmark";
    }

    public static @Nullable BlockPos centre(ServerLevel level) {
        return Data.get(level).centre;
    }

    // ------------------------------------------------------------------ the protected ground

    /** Whether the overworld column x, z lies in the World Spawn ground: the monument's chunk and the eight round it. Two integer compares. */
    public static boolean isProtected(@Nullable LevelAccessor level, int x, int z) {
        if (!(level instanceof ServerLevel sl) || sl.dimension() != Level.OVERWORLD) return false;
        BlockPos c = Data.get(sl).centre;
        return c != null && Math.abs((x >> 4) - (c.getX() >> 4)) <= 1 && Math.abs((z >> 4) - (c.getZ() >> 4)) <= 1;
    }

    public static boolean isProtected(@Nullable LevelAccessor level, BlockPos pos) {
        return isProtected(level, pos.getX(), pos.getZ());
    }

    /** The protected ground as a box round the monument at {@code centre}, from the world floor to the build limit. */
    public static AABB ground(BlockPos centre) {
        int x0 = ((centre.getX() >> 4) - 1) * 16, z0 = ((centre.getZ() >> 4) - 1) * 16;
        return new AABB(x0, -64, z0, x0 + 48, 330, z0 + 48);
    }

    /** Creative players and ops (level 2) may build and break there, to repair the monument. */
    public static boolean canBuild(net.minecraft.world.entity.player.Player player) {
        return player.isCreative() || player instanceof ServerPlayer sp && Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(sp.createCommandSourceStack());
    }

    /** Game tests: pretends the monument stands at {@code centre} (null: not at all) without building it. */
    public static void setCentreForTest(ServerLevel level, @Nullable BlockPos centre) {
        Data.get(level).centre = centre;
    }

    // ------------------------------------------------------------------ new worlds

    /** Shot harness worlds (named *Shots) stage their own scenes at spawn; game tests build theirs in their own areas. */
    static boolean builtByItself(MinecraftServer server) {
        return !(server instanceof net.minecraft.gametest.framework.GameTestServer) && !server.getWorldData().getLevelName().endsWith("Shots")
                && System.getenv("MECHANICAL_NOSPAWNRUIN") == null;
    }

    /** Fires only when a world is created: the monument is owed, and built once the server has started. */
    @SubscribeEvent
    static void onCreateSpawn(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || !builtByItself(level.getServer())) return;
        com.mechanical.LoadStatus.set("start");
        Data data = Data.get(level);
        data.pending = true;
        data.setDirty();
    }

    @SubscribeEvent
    static void onStarted(ServerStartedEvent event) {
        ServerLevel level = event.getServer().overworld();
        if (!Data.get(level).pending) return;
        com.mechanical.LoadStatus.set("monument");
        // a world with The Old Ward: everything stands where the seed put it, the roads inside the wall lead there (WardAnchors)
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        WardAnchors.Anchors an = net == null ? null : net.anchors().orElse(null);
        if (an != null) {
            BlockPos c = establish(level, an.spawn().getX(), an.spawn().getZ());
            Mechanical.LOGGER.info("World spawn monument built at {}", c);
            Mechanical.LOGGER.info("Eldrin's house built at {}", an.eldrin() != null ? EldrinHouse.establish(level, an.eldrin().getX(), an.eldrin().getZ())
                    : EldrinHouse.establishNear(level, c));
            com.mechanical.LoadStatus.set("lindholt");
            Mechanical.LOGGER.info("Lindholt built at {}", an.lindholt() != null ? Lindholt.establish(level, an.lindholt().getX(), an.lindholt().getZ(),
                    an.lindholtTurn()) : Lindholt.establishNear(level, c));
            com.mechanical.LoadStatus.set("ashford");
            AshfordTown.Built ash = AshfordTown.establish(level, net);
            Mechanical.LOGGER.info("Ashford built at {}", ash == null ? "none (no site)" : ash.centre());
            com.mechanical.LoadStatus.clear();
            return;
        }
        BlockPos forest = forestNear(level, BlockPos.ZERO, FOREST_RADIUS);
        Mechanical.LOGGER.info("World spawn forest: {}", forest == null ? "none within " + FOREST_RADIUS + ", keeping vanilla's spawn" : forest);
        // forest all round the ruin if there is such ground, else forest at its middle, else vanilla's spawn
        BlockPos at = forest == null ? null : site(level, forest, p -> forestAround(level, p, true));
        if (at == null && forest != null) at = site(level, forest, p -> forestAround(level, p, false));
        if (at == null) at = site(level, level.getRespawnData().pos());
        BlockPos c = establish(level, at.getX(), at.getZ());
        Mechanical.LOGGER.info("World spawn monument built at {}", c);
        Mechanical.LOGGER.info("Eldrin's house built at {}", EldrinHouse.establishNear(level, c));
        com.mechanical.LoadStatus.set("lindholt");
        Mechanical.LOGGER.info("Lindholt built at {}", Lindholt.establishNear(level, c));
        // Fisherman's Landing off until its rework (terrain blend, own furniture) is done; /structure fisherman still builds it
        // Mechanical.LOGGER.info("Fisherman's Landing built at {}", FisherLanding.establishNear(level, c));
        com.mechanical.LoadStatus.clear();
    }

    /** How far from the origin a new world looks for the forest its players first stand in. */
    static final int FOREST_RADIUS = 3200;

    /** Forest-type biomes: vanilla's is_forest (forest, flower forest, birch, old growth birch, dark forest) and the mod's Deciduous Forest. */
    public static boolean isForest(Holder<Biome> biome) {
        return biome.is(BiomeTags.IS_FOREST);
    }

    /** Forest at column p, and when {@code all} also 20 blocks north, south, east and west of it (the ruin sits in the forest, not on its edge). */
    static boolean forestAround(ServerLevel level, BlockPos p, boolean all) {
        int y = level.getSeaLevel();
        if (!isForest(level.getBiome(p.atY(y)))) return false;
        if (!all) return true;
        for (Direction d : Direction.Plane.HORIZONTAL)
            if (!isForest(level.getBiome(p.relative(d, 20).atY(y)))) return false;
        return true;
    }

    /** A block of the nearest forest-type biome to {@code origin} within {@code radius}, or null. */
    public static @Nullable BlockPos forestNear(ServerLevel level, BlockPos origin, int radius) {
        return biomeNear(level, origin, radius, SpawnMonument::isForest);
    }

    /** The nearest block (sampled 32 apart) of a biome the test accepts, or null. */
    public static @Nullable BlockPos biomeNear(ServerLevel level, BlockPos origin, int radius, Predicate<Holder<Biome>> test) {
        var found = level.findClosestBiome3d(test, origin.atY(level.getSeaLevel()), radius, 32, 64);
        return found == null ? null : found.getFirst();
    }

    /** Near {@code near}: the first column (spiralling out, 8 apart) whose ground is dry and even under the whole ruin. */
    static BlockPos site(ServerLevel level, BlockPos near) {
        BlockPos at = site(level, near, p -> true);
        return at != null ? at : near;
    }

    /** As {@link #site(ServerLevel, BlockPos)}, only on columns {@code ok} accepts; null when there is none. */
    static @Nullable BlockPos site(ServerLevel level, BlockPos near, Predicate<BlockPos> ok) {
        BlockPos best = null;
        int bestSpread = Integer.MAX_VALUE;
        for (int ring = 0; ring <= 8; ring++)
            for (int dx = -ring; dx <= ring; dx++)
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = near.getX() + dx * 8, z = near.getZ() + dz * 8, lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                    if (!ok.test(new BlockPos(x, 0, z))) continue;
                    boolean dry = true;
                    for (int sx = -8; sx <= 8 && dry; sx += 4)
                        for (int sz = -8; sz <= 8 && dry; sz += 4) {
                            BlockPos g = Waystones.ground(level, x + sx, z + sz);
                            dry = level.getFluidState(g).isEmpty() && level.getFluidState(g.below()).isEmpty();
                            lo = Math.min(lo, g.getY());
                            hi = Math.max(hi, g.getY());
                        }
                    if (!dry) continue;
                    if (hi - lo <= 2) return new BlockPos(x, 0, z);
                    if (hi - lo < bestSpread) {
                        bestSpread = hi - lo;
                        best = new BlockPos(x, 0, z);
                    }
                }
        return best;
    }

    /**
     * Builds the monument in column x, z (its chunks are loaded or generated), gives it its spirit and landmark, records it
     * and moves the world spawn onto it. Returns the centre.
     */
    public static BlockPos establish(ServerLevel level, int x, int z) {
        BlockPos c = place(level, x, z);
        Data data = Data.get(level);
        data.pending = false;
        data.centre = c;
        data.setDirty();
        level.getServer().setRespawnData(LevelData.RespawnData.of(Level.OVERWORLD, c, 180.0F, 0.0F)); // facing north, at the spirit
        level.getGameRules().set(GameRules.RESPAWN_RADIUS, SPAWN_RADIUS, level.getServer());
        return c;
    }

    /** The monument, its spirit and its map mark, without touching the world spawn (game tests). Returns the centre. */
    public static BlockPos place(ServerLevel level, int x, int z) {
        BlockPos c = build(level, x, z);
        spawnSpirit(level, c);
        com.mechanical.dashboard.Landmarks.add(level, LANDMARK, c.getX(), c.getZ());
        return c;
    }

    // ------------------------------------------------------------------ the spirit

    public static BlockPos post(BlockPos centre) {
        return centre.offset(0, 0, SPIRIT_DZ);
    }

    public static List<SpawnSpirit> spirits(Level level, BlockPos centre) {
        BlockPos post = post(centre);
        return level.getEntitiesOfClass(SpawnSpirit.class, new AABB(post).inflate(12), s -> s.isAlive() && post.equals(s.post()));
    }

    static SpawnSpirit spawnSpirit(ServerLevel level, BlockPos centre) {
        if (!spirits(level, centre).isEmpty()) return null;
        SpawnSpirit s = SPIRIT.get().create(level, EntitySpawnReason.TRIGGERED);
        if (s == null) return null;
        s.setUp(post(centre), 0.0F); // facing south, over the platform
        level.addFreshEntity(s);
        return s;
    }

    /** Puts the spirit back if it is gone. With the entities round its post loaded, "none near" really means none. */
    public static SpawnSpirit ensureSpirit(ServerLevel level, BlockPos centre) {
        if (!level.areEntitiesLoaded(ChunkPos.pack(post(centre)))) return null;
        return spawnSpirit(level, centre);
    }

    @SubscribeEvent
    static void tend(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 40 != 7 || player.level().dimension() != Level.OVERWORLD) return;
        ServerLevel level = (ServerLevel) player.level();
        BlockPos c = Data.get(level).centre;
        if (c != null && c.distSqr(player.blockPosition()) < 64 * 64) ensureSpirit(level, c);
    }

    /** The Spirit Orbs within r of at. */
    public static List<BlockPos> orbsNear(Level level, BlockPos at, int r) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -4, -r), at.offset(r, 8, r)))
            if (level.getBlockState(p).is(ORB.get())) out.add(p.immutable());
        return out;
    }

    // ------------------------------------------------------------------ the op command

    /** /structure world_spawn [x z]: builds it here (or at x z), moves the world spawn onto it. For worlds made before it. */
    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("world_spawn")
                .executes(ctx -> run(ctx.getSource(), BlockPos.containing(ctx.getSource().getPosition())))
                .then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                                .executes(ctx -> run(ctx.getSource(), new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0, IntegerArgumentType.getInteger(ctx, "z"))))));
    }

    private static int run(CommandSourceStack source, BlockPos at) {
        ServerLevel level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("The world spawn monument can only stand in the overworld"));
            return 0;
        }
        BlockPos c = establish(level, at.getX(), at.getZ());
        source.sendSuccess(() -> Component.literal("Built the world spawn monument at " + c.getX() + " " + c.getY() + " " + c.getZ()
                + " and moved the world spawn there (respawn_radius " + SPAWN_RADIUS + ")"), true);
        return 1;
    }

    // ------------------------------------------------------------------ building

    /** Platform top (one under the feet of whoever spawns), terrace top one lower; terrace reach, stairs one further out. */
    static final int TERRACE = 6, CLEAR = 8, TREES = 11;

    private static BlockState fam(String name) {
        return StoneFamilies.block(name).defaultBlockState();
    }

    private static void set(ServerLevel level, BlockPos p, BlockState s) {
        level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** Weathered dolomite brick: plain, mossy or cracked, {@code moss} and {@code crack} out of 100. */
    private static BlockState brick(RandomSource r, int moss, int crack) {
        int n = r.nextInt(100);
        return fam(n < moss ? "mossy_dolomite_bricks" : n < moss + crack ? "cracked_dolomite_bricks" : "dolomite_bricks");
    }

    private static BlockState stair(RandomSource r, Direction facing, Half half) {
        return fam(r.nextInt(3) == 0 ? "mossy_dolomite_brick_stairs" : "dolomite_brick_stairs").setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, half);
    }

    private static BlockState slab(RandomSource r, SlabType type) {
        return fam(r.nextInt(2) == 0 ? "mossy_dolomite_brick_slab" : "dolomite_brick_slab").setValue(SlabBlock.TYPE, type);
    }

    static boolean onPlatform(int dx, int dz) {
        int ax = Math.abs(dx), az = Math.abs(dz);
        return Math.max(ax, az) <= 4 && !(ax == 4 && az == 4);
    }

    static boolean onTerrace(int dx, int dz) {
        int ax = Math.abs(dx), az = Math.abs(dz);
        return Math.max(ax, az) <= TERRACE && ax + az <= 10;
    }

    /** A stair column: the three middle columns of each side, at ring {@code ring}. */
    private static boolean stairs(int dx, int dz, int ring) {
        return Math.max(Math.abs(dx), Math.abs(dz)) == ring && Math.min(Math.abs(dx), Math.abs(dz)) <= 1;
    }

    private static Direction inward(int dx, int dz) {
        return Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.WEST : Direction.EAST) : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
    }

    /** Columns that carry something tall: pillars, arch feet. No erosion there. */
    private static boolean carries(int dx, int dz) {
        int ax = Math.abs(dx), az = Math.abs(dz);
        return ax == 2 && az == TERRACE || ax == TERRACE && az == 2;
    }

    /**
     * The ruin itself, centred on column x, z. The platform stands one block over the median ground, the terrace round it
     * at ground level plus one, founded down to solid ground (or up out of water); trees and hummocks round it are cleared
     * so it sits in a little open glade. Returns the centre at the feet of whoever spawns.
     */
    public static BlockPos build(ServerLevel level, int x, int z) {
        RandomSource r = RandomSource.create(BlockPos.asLong(x, 0, z) ^ 0x5350415752L);
        List<Integer> heights = new ArrayList<>();
        for (int dx = -TERRACE; dx <= TERRACE; dx++)
            for (int dz = -TERRACE; dz <= TERRACE; dz++)
                if (onTerrace(dx, dz)) heights.add(Waystones.ground(level, x + dx, z + dz).getY());
        heights.sort(null);
        int g = heights.get(heights.size() / 2);
        BlockPos col = Waystones.ground(level, x, z);
        int water = col.getY();
        while (!level.getFluidState(new BlockPos(x, water, z)).isEmpty() && water < col.getY() + 24) water++;
        int y0 = Math.max(g + 2, water + 2);
        BlockPos c = new BlockPos(x, y0, z);
        int platformY = y0 - 1, terraceY = y0 - 2;

        // a glade: trees gone (stumps too), the ground over the terrace level taken down in a gentle slope round it
        for (int dx = -TREES; dx <= TREES; dx++)
            for (int dz = -TREES; dz <= TREES; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > TREES + 0.5) continue;
                for (int y = y0 + 26; y >= terraceY - 10; y--) {
                    BlockPos p = new BlockPos(x + dx, y, z + dz);
                    BlockState s = level.getBlockState(p);
                    boolean tree = s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES);
                    boolean over = Math.max(Math.abs(dx), Math.abs(dz)) <= CLEAR ? y > terraceY : y > terraceY + (d - CLEAR) * 1.2 && s.getFluidState().isEmpty();
                    if (!s.isAir() && (tree || over && y <= y0 + 26)) set(level, p, Blocks.AIR.defaultBlockState());
                }
                // the cut leaves bare dirt: grass it over, and nothing left standing on air
                if (Math.max(Math.abs(dx), Math.abs(dz)) > CLEAR || !onTerrace(dx, dz)) {
                    BlockPos top = Waystones.ground(level, x + dx, z + dz).below();
                    if (level.getBlockState(top).is(Blocks.DIRT) && level.getFluidState(top.above()).isEmpty())
                        set(level, top, Blocks.GRASS_BLOCK.defaultBlockState());
                }
            }

        // terrace, platform and their foundations
        for (int dx = -TERRACE - 1; dx <= TERRACE + 1; dx++)
            for (int dz = -TERRACE - 1; dz <= TERRACE + 1; dz++) {
                int ring = Math.max(Math.abs(dx), Math.abs(dz));
                BlockState top;
                int topY;
                if (onPlatform(dx, dz)) {
                    topY = platformY;
                    top = ring == 0 ? SIGIL.get().defaultBlockState() : ring == 2 && (dx == 0 || dz == 0 || Math.abs(dx) == 2 && Math.abs(dz) == 2)
                            ? RUNE.get().defaultBlockState() : ring == 1 ? fam("chiseled_dolomite_bricks")
                            : ring <= 3 ? (r.nextInt(100) < 14 ? brick(r, 35, 65) : fam("polished_dolomite")) : brick(r, 30, 22);
                } else if (onTerrace(dx, dz)) {
                    topY = terraceY;
                    top = brick(r, ring == TERRACE ? 45 : 30, 20);
                    if (ring == TERRACE && !stairs(dx, dz, TERRACE) && !carries(dx, dz) && r.nextInt(5) == 0) { // fallen away
                        topY = terraceY - 1;
                        top = r.nextBoolean() ? Blocks.MOSS_BLOCK.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
                    }
                } else if (stairs(dx, dz, TERRACE + 1)) {
                    topY = terraceY;
                    top = stair(r, inward(dx, dz), Half.BOTTOM);
                } else continue;
                BlockPos p = new BlockPos(x + dx, topY, z + dz);
                set(level, p, top);
                BlockPos q = p.below();
                for (int i = 0; i < 30 && q.getY() > level.getMinY() && (!level.getBlockState(q).isSolid() || !level.getFluidState(q).isEmpty()); i++, q = q.below())
                    set(level, q, i < 2 ? brick(r, 35, 25) : fam("dolomite"));
                if (stairs(dx, dz, 5)) set(level, p.above(), stair(r, inward(dx, dz), Half.BOTTOM)); // up from terrace to platform
            }

        // four orb pillars round the open middle, of two heights
        int[][] corners = {{-3, -3, 4}, {3, -3, 3}, {3, 3, 4}, {-3, 3, 3}};
        for (int[] k : corners) {
            BlockPos base = c.offset(k[0], 0, k[1]);
            pillar(level, r, base, k[2], true);
            vines(level, r, base, k[2] - 1, Integer.signum(k[0]), Integer.signum(k[1]));
        }
        // the gateway arch over the north stairs, an orb on its keystone; the south one has fallen
        arch(level, r, c.offset(0, -2, -TERRACE), true);
        arch(level, r, c.offset(0, -2, TERRACE), false);
        // broken stubs flanking the east and west stairs
        int[][] stubs = {{TERRACE, -2, 3}, {TERRACE, 2, 1}, {-TERRACE, -2, 2}, {-TERRACE, 2, 3}};
        for (int[] k : stubs) pillar(level, r, c.offset(k[0], -1, k[1]), k[2], false);

        rubble(level, r, c, terraceY);
        // moss on the stones, vines down the terrace edge
        for (int dx = -TERRACE; dx <= TERRACE; dx++)
            for (int dz = -TERRACE; dz <= TERRACE; dz++) {
                if (!onTerrace(dx, dz) || Math.max(Math.abs(dx), Math.abs(dz)) <= SPAWN_RADIUS) continue;
                BlockPos top = new BlockPos(x + dx, onPlatform(dx, dz) ? platformY : terraceY, z + dz);
                BlockState s = level.getBlockState(top);
                if (!s.isSolid() || s.getBlock() instanceof StairBlock || s.is(SIGIL.get()) || s.is(RUNE.get())) continue;
                if (level.getBlockState(top.above()).isAir() && r.nextInt(onPlatform(dx, dz) ? 14 : 6) == 0)
                    set(level, top.above(), Blocks.MOSS_CARPET.defaultBlockState());
                if (Math.max(Math.abs(dx), Math.abs(dz)) == TERRACE && r.nextInt(3) == 0) {
                    Direction out = inward(dx, dz).getOpposite();
                    for (int i = 0; i < 1 + r.nextInt(2); i++) {
                        BlockPos v = top.relative(out).below(i);
                        if (!level.getBlockState(v).isAir() || !level.getBlockState(v.relative(out.getOpposite())).isSolid()) break;
                        set(level, v, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(out.getOpposite()), true));
                    }
                }
            }
        Decor.rocks(level, r, c.atY(terraceY), 7, TERRACE + 2.5, TREES - 1, StoneFamilies.LOOSE_ROCKS.get("dolomite").get());
        for (int i = 0; i < 10; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = TERRACE + 2 + r.nextDouble() * 4;
            Decor.flower(level, r, Waystones.ground(level, x + (int) Math.round(Math.cos(a) * d), z + (int) Math.round(Math.sin(a) * d)));
        }
        Signposts.place(level, null, x + 3, z + TERRACE + 2); // beside the south stairs
        return c;
    }

    /** A pillar from {@code base} up: carved foot, shaft, and a carved capital with an orb; or broken off in a jagged top. */
    private static void pillar(ServerLevel level, RandomSource r, BlockPos base, int height, boolean orb) {
        set(level, base, fam("chiseled_dolomite_bricks"));
        for (int i = 1; i < height; i++) set(level, base.above(i), brick(r, 30, 25));
        if (orb) {
            set(level, base.above(height), fam("chiseled_dolomite_bricks"));
            set(level, base.above(height + 1), ORB.get().defaultBlockState());
        } else if (r.nextBoolean()) set(level, base.above(height), slab(r, SlabType.BOTTOM));
        else set(level, base.above(height), stair(r, Direction.from2DDataValue(r.nextInt(4)), Half.BOTTOM));
    }

    /** Vines down the pillar's two outer faces. */
    private static void vines(ServerLevel level, RandomSource r, BlockPos base, int top, int sx, int sz) {
        for (Direction out : new Direction[] {sx > 0 ? Direction.EAST : Direction.WEST, sz > 0 ? Direction.SOUTH : Direction.NORTH}) {
            if (r.nextInt(3) == 0) continue;
            int from = top - r.nextInt(2), length = 1 + r.nextInt(3);
            for (int i = 0; i < length && from - i >= 1; i++) {
                BlockPos v = base.above(from - i).relative(out);
                if (!level.getBlockState(v).isAir()) break;
                set(level, v, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(out.getOpposite()), true));
            }
        }
    }

    /**
     * A gateway across the stairs at {@code at} (the terrace top block in the middle of the gap): feet two either side,
     * a lintel four over the platform with rounded corners under it, a keystone and an orb. A fallen one keeps only its west
     * foot and a stub of lintel; the rest lies broken in the grass.
     */
    private static void arch(ServerLevel level, RandomSource r, BlockPos at, boolean whole) {
        BlockPos west = at.offset(-2, 1, 0), east = at.offset(2, 1, 0);
        int lintel = 5; // over the terrace top
        pillar(level, r, west, lintel - 1, false); // its broken top is where the lintel sits
        if (whole) {
            pillar(level, r, east, lintel - 1, false);
            for (int dx = -2; dx <= 2; dx++)
                set(level, at.offset(dx, lintel, 0), Math.abs(dx) != 1 ? fam("chiseled_dolomite_bricks") : brick(r, 40, 20));
            set(level, at.offset(-1, lintel - 1, 0), stair(r, Direction.WEST, Half.TOP));
            set(level, at.offset(1, lintel - 1, 0), stair(r, Direction.EAST, Half.TOP));
            set(level, at.offset(-2, lintel + 1, 0), slab(r, SlabType.BOTTOM));
            set(level, at.offset(1, lintel + 1, 0), slab(r, SlabType.BOTTOM));
            set(level, at.offset(0, lintel + 1, 0), ORB.get().defaultBlockState());
        } else {
            set(level, at.offset(-2, lintel, 0), brick(r, 50, 20));
            set(level, at.offset(-1, lintel, 0), stair(r, Direction.WEST, Half.BOTTOM));
            set(level, at.offset(-1, lintel - 1, 0), stair(r, Direction.WEST, Half.TOP));
            // the east foot broken off low
            set(level, east, fam("chiseled_dolomite_bricks"));
            set(level, east.above(), fam("cracked_dolomite_bricks"));
            set(level, east.above(2), stair(r, Direction.EAST, Half.BOTTOM));
        }
    }

    /** What fell from the south arch, lying in the grass beyond it, and a toppled column to the west. */
    private static void rubble(ServerLevel level, RandomSource r, BlockPos c, int terraceY) {
        int[][] pieces = {{3, 9, 0}, {4, 8, 1}, {2, 10, 2}, {5, 10, 1}, {-9, 2, 0}, {-9, 3, 3}, {-9, 4, 3}, {-9, 5, 0}, {-8, 7, 2}};
        for (int[] k : pieces) {
            BlockPos p = Waystones.ground(level, c.getX() + k[0], c.getZ() + k[1]);
            if (!level.getFluidState(p).isEmpty() || p.getY() > terraceY + 2) continue;
            BlockState s = switch (k[2]) {
                case 0 -> fam("chiseled_dolomite_bricks");
                case 1 -> slab(r, SlabType.BOTTOM);
                case 2 -> stair(r, Direction.from2DDataValue(r.nextInt(4)), Half.BOTTOM);
                default -> brick(r, 60, 30);
            };
            set(level, p, s);
            if (k[2] == 3 && r.nextBoolean()) set(level, p.above(), Blocks.MOSS_CARPET.defaultBlockState());
        }
        set(level, c.offset(3, -1, 5), brick(r, 70, 30)); // a block come down on the terrace
    }

    // ------------------------------------------------------------------ the orb

    /** A light-blue orb floating in a carved stone cradle; it sheds slow motes of light. */
    public static final class OrbBlock extends Block {
        private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 14, 14);

        public OrbBlock(Properties p) {
            super(p);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            double x = pos.getX() + 0.5, y = pos.getY() + 0.6, z = pos.getZ() + 0.5;
            if (random.nextInt(3) == 0)
                level.addParticle(StoneWatchers.orbit(random.nextInt(3) == 0 ? SpawnSpirit.PALE : SpawnSpirit.GLOW), x, y - 0.3, z, 0.42, 0.012,
                        random.nextDouble() * Math.PI * 2);
            if (random.nextInt(5) == 0)
                level.addParticle(StoneWatchers.mote(SpawnSpirit.GLOW), x + (random.nextDouble() - 0.5) * 0.5, y + 0.3, z + (random.nextDouble() - 0.5) * 0.5,
                        (random.nextDouble() - 0.5) * 0.01, 0.015 + random.nextDouble() * 0.01, (random.nextDouble() - 0.5) * 0.01);
        }
    }

    private SpawnMonument() {}
}
