package com.mechanical.worldgen;

import static com.mechanical.Mechanical.ENTITY_TYPES;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
    /** Where the spirit floats, from the centre: three north of the sigil, inside Highwatch. */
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
        return !BareWorld.ON && !(server instanceof net.minecraft.gametest.framework.GameTestServer) && !server.getWorldData().getLevelName().endsWith("Shots")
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
            Mechanical.LOGGER.info("World spawn (Highwatch) built at {}", c);
            Mechanical.LOGGER.info("Eldrin's house built at {}", an.eldrin() != null ? EldrinHouse.establish(level, an.eldrin().getX(), an.eldrin().getZ())
                    : EldrinHouse.establishNear(level, c));
            com.mechanical.LoadStatus.set("lindholt");
            Mechanical.LOGGER.info("Lindholt built at {}", an.lindholt() != null ? Lindholt.establish(level, an.lindholt().getX(), an.lindholt().getZ(),
                    an.lindholtTurn()) : Lindholt.establishNear(level, c));
            com.mechanical.LoadStatus.set("ashford");
            AshfordTown.Built ash = AshfordTown.establish(level, net);
            Mechanical.LOGGER.info("Ashford built at {}", ash == null ? "none (no site)" : ash.centre());
            com.mechanical.LoadStatus.set("ward_land_ruins");
            WardLandRuins.establish(level, net);
            com.mechanical.LoadStatus.clear();
            return;
        }
        // no wall (classic.mainquest=false): the seed put the monument where its road from the network ends (RoadNetwork.spawn)
        RoadNetwork.Spawn planned = net == null ? null : net.spawn().orElse(null);
        BlockPos at;
        if (planned != null) {
            at = planned.at();
            RoadNetwork.Road road = planned.road().roads().isEmpty() ? null : planned.road().roads().getFirst();
            Mechanical.LOGGER.info("World spawn road: {}", road == null ? "none (no main road within reach)"
                    : road.size() + " blocks from " + (int) road.x()[0] + " " + (int) road.z()[0] + " to " + (int) road.x()[road.size() - 1] + " " + (int) road.z()[road.size() - 1]);
        } else {
            BlockPos forest = forestNear(level, BlockPos.ZERO, FOREST_RADIUS);
            Mechanical.LOGGER.info("World spawn forest: {}", forest == null ? "none within " + FOREST_RADIUS + ", keeping vanilla's spawn" : forest);
            // forest all round the ruin if there is such ground, else forest at its middle, else vanilla's spawn
            at = forest == null ? null : site(level, forest, p -> forestAround(level, p, true));
            if (at == null && forest != null) at = site(level, forest, p -> forestAround(level, p, false));
            if (at == null) at = site(level, level.getRespawnData().pos());
        }
        BlockPos c = establish(level, at.getX(), at.getZ());
        Mechanical.LOGGER.info("World spawn monument built at {}", c);
        if (!MainQuestSetting.enabled) { // classic.mainquest=false: the monument only, no Eldrin, Lindholt or Ashford
            com.mechanical.LoadStatus.clear();
            return;
        }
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
        // in a world with The Old Ward the roads were planned round the tower at the seed's spawn: build it as they expect
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        RoadNetwork.Inner in = net == null ? null : net.inner().orElse(null);
        RoadNetwork.Spawn sp = net == null || in != null ? null : net.spawn().orElse(null);
        BlockPos c;
        if (in != null && in.anchors().spawn().getX() == x && in.anchors().spawn().getZ() == z)
            c = place(level, x, z, in.entrance(), in.tower(), keep(in.roads(), x, z));
        else if (sp != null && sp.at().getX() == x && sp.at().getZ() == z) // classic.mainquest=false: its road leaves by the arch
            c = place(level, x, z, sp.entrance(), sp.tower(), keep(sp.road().roads(), x, z));
        else c = place(level, x, z);
        Data data = Data.get(level);
        data.pending = false;
        data.centre = c;
        data.setDirty();
        level.getServer().setRespawnData(LevelData.RespawnData.of(Level.OVERWORLD, c, 180.0F, 0.0F)); // facing north, at the spirit
        level.getGameRules().set(GameRules.RESPAWN_RADIUS, SPAWN_RADIUS, level.getServer());
        return c;
    }

    /** The columns (BlockPos.asLong at y 0) within 64 of x, z that the roads cross, two to spare: kept free of rubble. */
    private static Set<Long> keep(List<RoadNetwork.Road> roads, int x, int z) {
        Set<Long> keep = new HashSet<>();
        for (RoadNetwork.Road r : roads)
            for (int k = 0; k < r.size(); k++) {
                int rx = (int) Math.floor(r.x()[k]), rz = (int) Math.floor(r.z()[k]);
                if (Math.abs(rx - x) > 64 || Math.abs(rz - z) > 64) continue;
                for (int ox = -2; ox <= 2; ox++) for (int oz = -2; oz <= 2; oz++) keep.add(BlockPos.asLong(rx + ox, 0, rz + oz));
            }
        return keep;
    }

    /** The monument, its spirit and its map mark, without touching the world spawn (game tests). Returns the centre. */
    public static BlockPos place(ServerLevel level, int x, int z) {
        return place(level, x, z, Direction.SOUTH, null, Set.of());
    }

    /** As {@link #place(ServerLevel, int, int)} with the arch's way, the layout (null: from the seed) and the road columns kept clear. */
    public static BlockPos place(ServerLevel level, int x, int z, Direction entrance, double @Nullable [] tower, Set<Long> keep) {
        BlockPos c = build(level, x, z, entrance, tower, keep);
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
        s.setUp(post(centre), 0.0F); // facing south, over the sigil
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

    /**
     * The monument is Highwatch (docs/warded-wood-ruins-plan.md §1), centred on column x, z: its arch faces
     * {@code entrance}, {@code tower} is its layout (Highwatch.layout; null: from the seed), {@code keep} the columns
     * (BlockPos.asLong at y 0) the roads cross. Its signpost stands beside the arch, off the road. Returns the centre at the
     * feet of whoever spawns (on the sigil).
     */
    public static BlockPos build(ServerLevel level, int x, int z, Direction entrance, double @Nullable [] tower, Set<Long> keep) {
        BlockPos c = tower == null ? Highwatch.build(level, x, z, entrance, new double[0], Double.NaN)
                : Highwatch.build(level, x, z, entrance, tower, keep);
        Direction side = entrance.getClockWise();
        // the first free spot beside the arch: a stone or flower of the ruin may lie on the nearest
        done:
        for (int out = 12; out >= 11; out--)
            for (int across : new int[] {4, -4, 5, -5, 3, -3})
                if (Signposts.place(level, null, x + entrance.getStepX() * out + side.getStepX() * across, z + entrance.getStepZ() * out + side.getStepZ() * across))
                    break done;
        return c;
    }

    /** Highwatch with its arch south, its fall from the seed (game tests, worlds without The Old Ward). */
    public static BlockPos build(ServerLevel level, int x, int z) {
        return build(level, x, z, Direction.SOUTH, null, Set.of());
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
