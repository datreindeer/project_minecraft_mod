package com.mechanical.worldgen;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.MapCodec;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The Large Corrupt Waystones: a split black monolith, 4 x 4 and 28 high, bleeding red and black magic on a scorched
 * field, held (barely) by a ring of Stone Watchers and their Warden (people.CorruptWatcher). One try per
 * {@link #REGION}-block region from the world seed; /locate corrupt_waystone finds the nearest and /structure
 * corrupt_waystone raises one by hand. In time it will lead to another dimension. Data, models and textures:
 * scripts/gen_corrupt_waystone.py; the beams, shards and darkness round it: client.CorruptClient.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class CorruptWaystones {
    public static final int REGION = 4096, WIDTH = 4, HEIGHT = 28, MIN_FROM_SPAWN = 1500;
    /** How far the scorched ground reaches from the stone's middle. */
    static final int FIELD = 22;
    /** The platform, in blocks from the stone's middle: its dais and that dais's steps, the whole flags, the obelisks. */
    private static final double DAIS = 4.6, DAIS_STEPS = 6.2, FLAGS = 13.5, OBELISKS = 18.0;
    public static final int PYLONS = 8;
    private static final int REGION_CHUNKS = REGION / 16, TRIES = 12;

    /** Which of the stone's 4 x 28 x 4 cells a block is. */
    public static final IntegerProperty CX = IntegerProperty.create("cx", 0, WIDTH - 1), CY = IntegerProperty.create("cy", 0, HEIGHT - 1),
            CZ = IntegerProperty.create("cz", 0, WIDTH - 1);

    public static final DeferredBlock<StoneBlock> STONE = Mechanical.BLOCKS.registerBlock("corrupt_waystone", StoneBlock::new,
            p -> p.mapColor(MapColor.COLOR_BLACK).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE)
                    .sound(SoundType.DEEPSLATE_BRICKS).lightLevel(s -> 6).noOcclusion().isValidSpawn((s, l, pos, e) -> false));
    /** The ground split open round the stone: black rock with red light in its cracks. */
    public static final DeferredBlock<Block> SCAR = Mechanical.BLOCKS.registerBlock("corrupt_rock", Block::new,
            p -> p.mapColor(MapColor.COLOR_BLACK).strength(3.0F, 9.0F).sound(SoundType.BASALT).lightLevel(s -> 4).requiresCorrectToolForDrops());
    // the platform: unbreakable like a waystone's, so the circle stays whole
    private static BlockBehaviour.Properties platform(BlockBehaviour.Properties p, int light) {
        return p.mapColor(MapColor.COLOR_BLACK).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE)
                .sound(SoundType.DEEPSLATE_TILES).lightLevel(s -> light).isValidSpawn((s, l, pos, e) -> false);
    }

    public static final DeferredBlock<Block> TILE = Mechanical.BLOCKS.registerBlock("corrupt_tile", Block::new, p -> platform(p, 3));
    public static final DeferredBlock<Block> RUNE = Mechanical.BLOCKS.registerBlock("corrupt_rune", Block::new, p -> platform(p, 9));
    public static final DeferredBlock<StepBlock> STEP = Mechanical.BLOCKS.registerBlock("corrupt_step", StepBlock::new, p -> platform(p, 5));
    public static final DeferredBlock<PostBlock> OBELISK = Mechanical.BLOCKS.registerBlock("corrupt_obelisk",
            p -> new PostBlock(p, Block.box(2, 0, 2, 14, 16, 14)), p -> platform(p, 7).noOcclusion());
    public static final DeferredBlock<PostBlock> CRYSTAL = Mechanical.BLOCKS.registerBlock("corrupt_crystal",
            p -> new PostBlock(p, Block.box(3, 0, 3, 13, 15, 13)), p -> platform(p, 12).noOcclusion().sound(SoundType.AMETHYST));

    public static final Supplier<BlockEntityType<StoneEntity>> STONE_ENTITY = Mechanical.BLOCK_ENTITIES.register("corrupt_waystone",
            () -> new BlockEntityType<>(StoneEntity::new, STONE.get()));

    static {
        Structures.FEATURE_TYPES.register("corrupt_waystone", () -> Site.CODEC);
    }

    public static void init() {}

    /** What the loaded stone's block entity does each tick, set by client.CorruptClient (darkness, ambience). */
    public static BiConsumer<Level, BlockPos> clientTick = (level, pos) -> {};

    // ------------------------------------------------------------------ where they stand

    private record Key(long seed, int rx, int rz) {}

    private static final Map<Key, int[]> SITES = new ConcurrentHashMap<>();

    /** The chunk {x, z} of the region's corrupt stone, or an empty array when it has none. */
    static int[] site(long seed, ChunkGenerator generator, RandomState randomState, int rx, int rz) {
        return SITES.computeIfAbsent(new Key(seed, rx, rz), k -> {
            RandomSource r = RandomSource.create(seed ^ rx * 341873128712L ^ rz * 132897987541L ^ 0x434F5252555054L);
            BiomeResolver biomes = generator.getBiomeSource().createUncachedResolver(randomState);
            int qy = QuartPos.fromBlock(generator.getSeaLevel());
            for (int i = 0; i < TRIES; i++) {
                int x = rx * REGION_CHUNKS + 8 + r.nextInt(REGION_CHUNKS - 16), z = rz * REGION_CHUNKS + 8 + r.nextInt(REGION_CHUNKS - 16);
                if (Math.hypot(x * 16 + 8, z * 16 + 8) < MIN_FROM_SPAWN) continue;
                // the whole field on land: the middle and the four corners of the chunks round it
                if (Waystones.land(biomes, x, z, qy) && Waystones.land(biomes, x - 1, z - 1, qy) && Waystones.land(biomes, x + 1, z - 1, qy)
                        && Waystones.land(biomes, x - 1, z + 1, qy) && Waystones.land(biomes, x + 1, z + 1, qy)) return new int[] {x, z};
            }
            return new int[0];
        });
    }

    /** Adds to {@code out} the work still to do before {@link #all} answers at once. */
    static void missing(long seed, ChunkGenerator generator, RandomState randomState, int px, int pz, int reach, java.util.List<Runnable> out) {
        int rx0 = Math.floorDiv(px, REGION), rz0 = Math.floorDiv(pz, REGION);
        for (int rx = rx0 - reach; rx <= rx0 + reach; rx++)
            for (int rz = rz0 - reach; rz <= rz0 + reach; rz++) {
                int x = rx, z = rz;
                if (!SITES.containsKey(new Key(seed, x, z))) out.add(() -> site(seed, generator, randomState, x, z));
            }
    }

    private static int[] site(ServerLevel level, int rx, int rz) {
        var source = level.getChunkSource();
        return site(level.getSeed(), source.getGenerator(), source.randomState(), rx, rz);
    }

    /** The column (y 0) of the nearest corrupt stone of the world's own, or null. */
    public static BlockPos nearest(ServerLevel level, double px, double pz) {
        int rx0 = Math.floorDiv((int) px, REGION), rz0 = Math.floorDiv((int) pz, REGION);
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int rx = rx0 - 2; rx <= rx0 + 2; rx++)
            for (int rz = rz0 - 2; rz <= rz0 + 2; rz++) {
                int[] s = site(level, rx, rz);
                if (s.length == 0) continue;
                double d = Math.hypot(s[0] * 16 + 8 - px, s[1] * 16 + 8 - pz);
                if (d < bestD) {
                    bestD = d;
                    best = new BlockPos(s[0] * 16 + 8, 0, s[1] * 16 + 8);
                }
            }
        return best;
    }

    /** The columns (y 0) of the world's own corrupt stones within {@code reach} regions of (px, pz). */
    public static java.util.List<BlockPos> all(ServerLevel level, int px, int pz, int reach) {
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        int rx0 = Math.floorDiv(px, REGION), rz0 = Math.floorDiv(pz, REGION);
        for (int rx = rx0 - reach; rx <= rx0 + reach; rx++)
            for (int rz = rz0 - reach; rz <= rz0 + reach; rz++) {
                int[] s = site(level, rx, rz);
                if (s.length > 0) out.add(new BlockPos(s[0] * 16 + 8, 0, s[1] * 16 + 8));
            }
        return out;
    }

    // ------------------------------------------------------------------ building

    /**
     * Raises a corrupt stone with its middle at the corner (x, z): the land round it levelled, flagged and burnt, a
     * stepped dais under the stone, a pedestal for each of its Watchers and a broader one for the Warden, eight obelisks
     * with crystals round them, cracks of red light running out through it all and black spikes at the rim. Returns the
     * anchor (the stone's lower north-west cell).
     */
    public static BlockPos build(WorldGenLevel level, int x, int z, Direction face, RandomSource random) {
        BlockPos ground = Waystones.ground(level, x, z);
        int y = ground.getY();
        while (!level.getFluidState(new BlockPos(x, y, z)).isEmpty() && y < ground.getY() + 16) y++;
        y = Math.min(y, level.getMaxY() - HEIGHT - 2); // on the highest peaks it is cut into the mountain: all of it must fit
        BlockPos anchor = new BlockPos(x - WIDTH / 2, y + 1, z - WIDTH / 2);
        scorch(level, x, y - 1, z, random);
        cracks(level, x, y - 1, z, random);
        dais(level, x, y, z);
        for (int seat = -1; seat < com.mechanical.people.CorruptWatcher.ringSize(anchor); seat++) {
            var at = com.mechanical.people.CorruptWatcher.home(anchor, seat);
            pedestal(level, BlockPos.containing(at.x, y, at.z), seat < 0 ? 3.4 : 1.5);
        }
        Waystones.Look look = Waystones.look(level.getBiome(anchor));
        for (int k = 0; k < PYLONS; k++) obelisk(level, crystal(anchor, k), y, look);
        spikes(level, x, y, z, face, random);
        place(level, anchor);
        return anchor;
    }

    /** Where obelisk {@code k} of the stone with this anchor holds its crystal; none stands straight before the Warden. */
    public static BlockPos crystal(BlockPos anchor, int k) {
        Direction face = face(anchor);
        double a = Math.atan2(face.getStepZ(), face.getStepX()) + Math.PI * 2 * (k + 0.5) / PYLONS;
        int tall = k == 0 || k == PYLONS - 1 ? 9 : k % 2 == 0 ? 7 : 5; // the pair flanking the way in stand tallest
        return BlockPos.containing(anchor.getX() + WIDTH / 2 + Math.cos(a) * OBELISKS, anchor.getY() + tall,
                anchor.getZ() + WIDTH / 2 + Math.sin(a) * OBELISKS);
    }

    private static BlockState step(int dx, int dz) {
        return STEP.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.getApproximateNearest(dx, 0, dz));
    }

    /** The raised floor under the stone: flags with a ring of runes at its edge, and a step all round. */
    private static void dais(WorldGenLevel level, int x, int y, int z) {
        for (int dx = -7; dx < 7; dx++)
            for (int dz = -7; dz < 7; dz++) {
                double d = Math.hypot(dx + 0.5, dz + 0.5);
                if (d > DAIS_STEPS) continue;
                BlockPos p = new BlockPos(x + dx, y, z + dz);
                if (d > DAIS) StoneAgeFeature.set(level, p, step(2 * dx + 1, 2 * dz + 1));
                else StoneAgeFeature.set(level, p, (d > DAIS - 1 && Math.floorMod(dx + dz, 2) == 0 ? RUNE : TILE).get().defaultBlockState());
            }
    }

    /** A round stand of flags with a rune in its middle and a step round it, at the height of the dais. */
    private static void pedestal(WorldGenLevel level, BlockPos at, double radius) {
        int n = (int) Math.ceil(radius);
        for (int dx = -n; dx <= n; dx++)
            for (int dz = -n; dz <= n; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > radius) continue;
                BlockState s = d > radius - 1.4 ? step(dx, dz) : (dx == 0 && dz == 0 ? RUNE : TILE).get().defaultBlockState();
                StoneAgeFeature.set(level, at.offset(dx, 0, dz), s);
            }
    }

    /** The obelisks are the Watchers' work, in the biome's colours like them. */
    private static void obelisk(WorldGenLevel level, BlockPos top, int y, Waystones.Look look) {
        BlockPos foot = new BlockPos(top.getX(), y, top.getZ());
        pedestal(level, foot, 1.5);
        for (BlockPos p = foot.above(); p.getY() < top.getY(); p = p.above()) StoneAgeFeature.set(level, p, OBELISK.get().defaultBlockState().setValue(Waystones.LOOK, look));
        StoneAgeFeature.set(level, top, CRYSTAL.get().defaultBlockState().setValue(Waystones.LOOK, look));
    }

    /** Repaints standing obelisks that do not wear the biome's colours (stones raised before they did). */
    public static void dressPylons(ServerLevel level, BlockPos anchor) {
        Waystones.Look look = Waystones.look(level.getBiome(anchor));
        for (int k = 0; k < PYLONS; k++) {
            BlockPos p = crystal(anchor, k);
            if (!level.isLoaded(p)) continue;
            BlockState s = level.getBlockState(p);
            if (!s.is(CRYSTAL.get()) || s.getValue(Waystones.LOOK) == look) continue;
            do {
                level.setBlock(p, s.setValue(Waystones.LOOK, look), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                p = p.below();
                s = level.getBlockState(p);
            } while (s.is(OBELISK.get()));
        }
    }

    /** All the cells of the stone, the anchor at {@code anchor}. */
    static void place(net.minecraft.world.level.LevelAccessor level, BlockPos anchor) {
        for (int dy = 0; dy < HEIGHT; dy++)
            for (int dx = 0; dx < WIDTH; dx++)
                for (int dz = 0; dz < WIDTH; dz++)
                    level.setBlock(anchor.offset(dx, dy, dz), STONE.get().defaultBlockState().setValue(CX, dx).setValue(CY, dy).setValue(CZ, dz),
                            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static BlockState burnt(RandomSource r, double far) {
        int n = r.nextInt(100);
        if (far > 0.75 && n < 40) return Blocks.COARSE_DIRT.defaultBlockState();
        if (n < 45) return Blocks.BLACKSTONE.defaultBlockState();
        if (n < 68) return Blocks.BASALT.defaultBlockState();
        if (n < 80) return Blocks.SOUL_SOIL.defaultBlockState();
        if (n < 92) return Blocks.TUFF.defaultBlockState();
        return Blocks.GRAVEL.defaultBlockState();
    }

    /** Level under the whole platform: whole flags near the stone, broken ones further out, fading raggedly into the land. */
    private static void scorch(WorldGenLevel level, int x, int y, int z, RandomSource random) {
        for (int dx = -FIELD; dx < FIELD; dx++)
            for (int dz = -FIELD; dz < FIELD; dz++) {
                double d = Math.hypot(dx + 0.5, dz + 0.5);
                if (d > FIELD - random.nextDouble() * 2.5) continue;
                if (d <= FIELD - 2) {
                    BlockPos p = new BlockPos(x + dx, y, z + dz);
                    int head = d < 9 ? HEIGHT + 6 : 12;
                    for (int h = 1; h <= head; h++) if (!level.getBlockState(p.above(h)).isAir()) StoneAgeFeature.set(level, p.above(h), StoneAgeFeature.AIR);
                    boolean flag = d <= FLAGS || random.nextDouble() < (FIELD - 3 - d) / (FIELD - 3 - FLAGS) * 0.7;
                    boolean border = Math.abs(d - FLAGS + 0.5) < 0.5;
                    StoneAgeFeature.set(level, p, border && random.nextInt(3) > 0 ? RUNE.get().defaultBlockState()
                            : flag ? TILE.get().defaultBlockState() : burnt(random, d / FIELD));
                    BlockPos q = p.below();
                    for (int i = 0; i < 24 && q.getY() > level.getMinY() && (!level.getBlockState(q).isSolid() || !level.getFluidState(q).isEmpty()); i++, q = q.below())
                        StoneAgeFeature.set(level, q, Blocks.BLACKSTONE.defaultBlockState());
                } else { // the rim only burns what is there
                    BlockPos top = Waystones.ground(level, x + dx, z + dz);
                    if (Math.abs(top.getY() - y - 1) > 6 || !level.getFluidState(top.below()).isEmpty()) continue;
                    if (!level.getBlockState(top).isAir() && level.getFluidState(top).isEmpty()) StoneAgeFeature.set(level, top, StoneAgeFeature.AIR);
                    StoneAgeFeature.set(level, top.below(), burnt(random, 1));
                }
            }
    }

    /** Eight to ten jagged cracks breaking out from under the dais through the flags, forking now and then. */
    private static void cracks(WorldGenLevel level, int x, int y, int z, RandomSource random) {
        int arms = 8 + random.nextInt(3);
        for (int a = 0; a < arms; a++) {
            double angle = Math.PI * 2 * (a + random.nextDouble() * 0.6) / arms;
            crack(level, x, y, z, angle, DAIS_STEPS, 8 + random.nextInt(8), random, true);
        }
    }

    private static void crack(WorldGenLevel level, int x, int y, int z, double angle, double from, int length, RandomSource random, boolean fork) {
        double px = Math.cos(angle) * from, pz = Math.sin(angle) * from, heading = angle;
        for (int i = 0; i < length && px * px + pz * pz < (FIELD - 2) * (FIELD - 2); i++) {
            StoneAgeFeature.set(level, BlockPos.containing(x + px, y, z + pz), SCAR.get().defaultBlockState());
            heading += (random.nextDouble() - 0.5) * 1.1 + (angle - heading) * 0.3;
            px += Math.cos(heading) * 0.9;
            pz += Math.sin(heading) * 0.9;
            if (fork && i == length / 2 && random.nextBoolean())
                crack(level, x + (int) Math.floor(px), y, z + (int) Math.floor(pz), angle + (random.nextBoolean() ? 0.8 : -0.8), 0, length / 2, random, false);
        }
    }

    /** Leaning spikes of black rock thrown up round the rim, none across the way in. */
    private static void spikes(WorldGenLevel level, int x, int y, int z, Direction face, RandomSource random) {
        double front = Math.atan2(face.getStepZ(), face.getStepX());
        int n = 22 + random.nextInt(8);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * (i + random.nextDouble() * 0.6) / n;
            if (Math.abs(Math.IEEEremainder(a - front, Math.PI * 2)) < 0.4) continue;
            double r = 20.0 + random.nextDouble() * 0.8;
            int height = 2 + random.nextInt(random.nextInt(5) == 0 ? 4 : 3);
            for (int h = 0; h < height; h++) {
                double lean = Math.min(FIELD - 0.7, r + h * 0.18);
                BlockPos p = BlockPos.containing(x + Math.cos(a) * lean, y + h, z + Math.sin(a) * lean);
                BlockState s = h == height - 1 ? Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState()
                        : (random.nextInt(4) == 0 ? Blocks.BLACKSTONE : Blocks.BASALT).defaultBlockState();
                StoneAgeFeature.set(level, p, s);
                if (h > 0) StoneAgeFeature.set(level, p.below(), Blocks.BLACKSTONE.defaultBlockState()); // no gaps where it leans
                if (h < height / 2) StoneAgeFeature.set(level, p.relative(face.getClockWise()), Blocks.BLACKSTONE.defaultBlockState());
            }
        }
    }

    /** The way the stone faces (where its Warden stands): toward world spawn, from its anchor alone. */
    public static Direction face(BlockPos anchor) {
        return Direction.getApproximateNearest(-anchor.getX() - WIDTH / 2, 0, -anchor.getZ() - WIDTH / 2);
    }

    static final class Site extends StoneAgeFeature {
        static final MapCodec<Site> CODEC = MapCodec.unit(Site::new);

        @Override
        public MapCodec<Site> codec() {
            return CODEC;
        }

        @Override
        public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
            int cx = origin.getX() >> 4, cz = origin.getZ() >> 4;
            int[] s = site(level.getSeed(), generator, level.getLevel().getChunkSource().randomState(),
                    Math.floorDiv(cx, REGION_CHUNKS), Math.floorDiv(cz, REGION_CHUNKS));
            if (s.length == 0 || s[0] != cx || s[1] != cz) return false;
            int x = cx * 16 + 8, z = cz * 16 + 8;
            build(level, x, z, face(new BlockPos(x - WIDTH / 2, 0, z - WIDTH / 2)), random);
            return true;
        }
    }

    // ------------------------------------------------------------------ commands

    @SubscribeEvent
    static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("locate").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("corrupt_waystone").executes(ctx -> {
                    var at = ctx.getSource().getPosition();
                    BlockPos p = nearest(ctx.getSource().getLevel(), at.x, at.z);
                    if (p == null) {
                        ctx.getSource().sendFailure(Component.literal("No corrupt waystone nearby"));
                        return 0;
                    }
                    int dist = (int) Math.hypot(p.getX() - at.x, p.getZ() - at.z);
                    ctx.getSource().sendSuccess(() -> Component.literal("Corrupt Waystone ").append(ComponentUtils.wrapInSquareBrackets(
                            Component.literal(p.getX() + ", ~, " + p.getZ())).withStyle(s -> s.withColor(ChatFormatting.GREEN)
                            .withClickEvent(new ClickEvent.SuggestCommand("/tp @s " + p.getX() + " ~ " + p.getZ()))))
                            .append(" distance " + dist), false);
                    return dist;
                })));
        event.getDispatcher().register(Commands.literal("structure").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("corrupt_waystone").then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000)).executes(ctx -> {
                            ServerLevel level = ctx.getSource().getLevel();
                            int x = IntegerArgumentType.getInteger(ctx, "x"), z = IntegerArgumentType.getInteger(ctx, "z");
                            for (int cx = (x - FIELD - 2) >> 4; cx <= (x + FIELD + 2) >> 4; cx++)
                                for (int cz = (z - FIELD - 2) >> 4; cz <= (z + FIELD + 2) >> 4; cz++) level.getChunk(cx, cz);
                            BlockPos anchor = build(level, x, z, face(new BlockPos(x - WIDTH / 2, 0, z - WIDTH / 2)), level.getRandom());
                            ctx.getSource().sendSuccess(() -> Component.literal("Raised a corrupt waystone at " + x + " " + anchor.getY() + " " + z), true);
                            return 1;
                        })))));
    }

    // ------------------------------------------------------------------ the block

    public static final class StoneBlock extends Block implements EntityBlock {
        /** Made stable by the Rift's victory: pale light in place of the red, and no way through. */
        public static final net.minecraft.world.level.block.state.properties.BooleanProperty STABLE =
                net.minecraft.world.level.block.state.properties.BooleanProperty.create("stable");

        public StoneBlock(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(CX, 0).setValue(CY, 0).setValue(CZ, 0).setValue(STABLE, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(CX, CY, CZ, STABLE);
        }

        /** Creative placement: the whole stone grows from the clicked spot. */
        @Override
        public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            for (int dy = 0; dy < HEIGHT; dy++)
                for (int dx = 0; dx < WIDTH; dx++)
                    for (int dz = 0; dz < WIDTH; dz++)
                        if (!ctx.getLevel().getBlockState(ctx.getClickedPos().offset(dx, dy, dz)).canBeReplaced(ctx)) return null;
            return defaultBlockState();
        }

        @Override
        public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity by, net.minecraft.world.item.ItemStack stack) {
            place(level, pos);
        }

        /** A cell whose neighbouring cell is gone goes too (only creative can remove one): the whole stone falls. */
        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir, BlockPos nPos,
                BlockState neighbour, RandomSource random) {
            int[] n = {state.getValue(CX) + dir.getStepX(), state.getValue(CY) + dir.getStepY(), state.getValue(CZ) + dir.getStepZ()};
            boolean part = n[0] >= 0 && n[0] < WIDTH && n[1] >= 0 && n[1] < HEIGHT && n[2] >= 0 && n[2] < WIDTH;
            if (part && !(neighbour.is(this) && neighbour.getValue(CX) == n[0] && neighbour.getValue(CY) == n[1] && neighbour.getValue(CZ) == n[2]))
                return Blocks.AIR.defaultBlockState();
            return super.updateShape(state, level, ticks, pos, dir, nPos, neighbour, random);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
            com.mechanical.people.CorruptWatcher.touched(sp, pos.offset(-state.getValue(CX), -state.getValue(CY), -state.getValue(CZ)));
            return InteractionResult.SUCCESS;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return state.getValue(CX) == 0 && state.getValue(CY) == 0 && state.getValue(CZ) == 0 ? new StoneEntity(pos, state) : null;
        }

        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            if (level.isClientSide()) return (l, pos, s, be) -> clientTick.accept(l, pos);
            return (l, pos, s, be) -> {
                if (l.getGameTime() % 40 != 0) return;
                com.mechanical.people.CorruptWatcher.muster((ServerLevel) l, pos);
                dressPylons((ServerLevel) l, pos);
                com.mechanical.rift.Rift.tendGrave((ServerLevel) l, pos);
            };
        }
    }

    /** At the anchor: it keeps the Watchers at their posts, and the client draws the stone's wild magic from it. */
    public static final class StoneEntity extends BlockEntity {
        public StoneEntity(BlockPos pos, BlockState state) {
            super(STONE_ENTITY.get(), pos, state);
        }

        /** The middle of the stone at its foot. */
        public static net.minecraft.world.phys.Vec3 middle(BlockPos anchor) {
            return new net.minecraft.world.phys.Vec3(anchor.getX() + WIDTH / 2, anchor.getY(), anchor.getZ() + WIDTH / 2);
        }
    }

    /** The step round the dais and the pedestals: half a block, lit runes on its outer face. */
    public static final class StepBlock extends HorizontalDirectionalBlock {
        public StepBlock(BlockBehaviour.Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return Block.box(0, 0, 0, 16, 8, 16);
        }
    }

    /** An obelisk's shaft, or the crystal on it. */
    public static final class PostBlock extends Block {
        private final VoxelShape shape;

        public PostBlock(BlockBehaviour.Properties p, VoxelShape shape) {
            super(p);
            this.shape = shape;
            registerDefaultState(defaultBlockState().setValue(Waystones.LOOK, Waystones.Look.GREY));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(Waystones.LOOK);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape;
        }
    }

    private CorruptWaystones() {}
}
