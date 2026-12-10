package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mechanical.Mechanical;
import com.mechanical.StoneFamilies;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * Highwatch (docs/warded-wood-ruins-plan.md §1), PROTOTYPE: the Ward's old watch and beacon tower, fallen. A round
 * Dolomite shell (inner diameter 15, wall two thick) still stands 12-19 high all round, its crown ragged and highest on
 * one side, where it leans; the only way in is one wide round arch. No roof and no floors are left, only joist holes and
 * corbels where they lay. Inside: old paving with grass in the joints, the Spirit Sigil and its runes in the middle, Spirit
 * Orbs in wall niches, the Spawn Spirit at its usual post, and a broken spiral stair that ends in the air by the breach.
 * The top fell to one side: a long tongue of rubble, crown stones, wall pieces and the iron beacon basket, grassed over,
 * never across the given road corridors or the entrance. Built by /structure highwatch [x z]; not yet the world spawn.
 * Blocks' art and data: scripts/gen_highwatch.py.
 */
public final class Highwatch {
    /** A dressed crown (coping) stone fallen from the parapet; TILT: it lies askew. */
    public static final DeferredBlock<Piece> CROWN_STONE = Mechanical.BLOCKS.registerBlock("fallen_crown_stone",
            p -> new Piece(p, Block.box(0, 0, 0, 16, 13, 16)), p -> p.mapColor(MapColor.QUARTZ).strength(2.0F, 6.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.STONE).noOcclusion());
    /** A wreck of the iron fire basket that crowned the tower, lying on its side, cold coals spilling. */
    public static final DeferredBlock<Piece> BEACON_BASKET = Mechanical.BLOCKS.registerBlock("beacon_basket",
            p -> new Piece(p, Block.box(0, 0, 0, 16, 14, 16)), p -> p.mapColor(MapColor.TERRACOTTA_BROWN).strength(3.0F, 6.0F)
                    .requiresCorrectToolForDrops().sound(SoundType.CHAIN).noOcclusion());
    /** A rusted iron grate from the basket, lying flat or (TILT) propped up on one edge. */
    public static final DeferredBlock<Piece> RUSTED_GRATE = Mechanical.BLOCKS.registerBlock("rusted_grate",
            p -> new Piece(p, Block.box(0, 0, 0, 16, 2, 16)), p -> p.mapColor(MapColor.TERRACOTTA_BROWN).strength(2.0F, 6.0F)
                    .requiresCorrectToolForDrops().sound(SoundType.CHAIN).noOcclusion());

    static {
        for (var b : List.of(CROWN_STONE, BEACON_BASKET, RUSTED_GRATE)) Mechanical.ITEMS.registerSimpleBlockItem(b);
    }

    public static void init(IEventBus modEventBus) {
        HighwatchTest.init(modEventBus);
    }

    /** A loose piece of the fallen tower: faces the way it is placed, may lie tilted. */
    public static class Piece extends Block {
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final BooleanProperty TILT = BooleanProperty.create("tilt");
        private final VoxelShape shape;

        public Piece(BlockBehaviour.Properties p, VoxelShape shape) {
            super(p);
            this.shape = shape;
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(TILT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, TILT);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape;
        }
    }

    // ------------------------------------------------------------------ the op command

    /** /structure highwatch [x z]: builds the prototype here (or at x z), entrance south. Does not move the world spawn. */
    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("highwatch")
                .executes(ctx -> run(ctx.getSource(), BlockPos.containing(ctx.getSource().getPosition())))
                .then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                                .executes(ctx -> run(ctx.getSource(), new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0, IntegerArgumentType.getInteger(ctx, "z"))))));
    }

    private static int run(CommandSourceStack source, BlockPos at) {
        ServerLevel level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("Highwatch can only stand in the overworld"));
            return 0;
        }
        // shortcut: road corridors are a guess (south, north-east, north-west) until the inner roads (feat/inner-roads) pass theirs
        BlockPos c = build(level, at.getX(), at.getZ(), Direction.SOUTH, new double[] {0, 135, 225}, Double.NaN);
        source.sendSuccess(() -> Component.literal("Built Highwatch at " + c.getX() + " " + c.getY() + " " + c.getZ()), true);
        return 1;
    }

    // ------------------------------------------------------------------ shape

    /** Inner and outer edge of the wall (distance from the centre column), the plinth one further out. */
    static final double RI = 7.2, RO = 9.3, PLINTH = 10.3;
    /** The lowest the crown comes anywhere, the highest it stands (blocks over the paving). */
    static final int MIN_H = 12, MAX_H = 19, LEAN_FROM = 13;
    /** Heights (over the paving) of the floors that are gone: joist holes, corbels under them. */
    static final int[] FLOORS = {6, 11};
    /** Half widths of the corridors kept free of rubble: the entrance's, each road's. */
    static final double GATE_HALF = 3.5, ROAD_HALF = 3.0;

    /** Unit vector of a yaw (Minecraft's: 0 south, 90 west, 180 north, 270 east). */
    static double[] dir(double yaw) {
        double a = Math.toRadians(yaw);
        return new double[] {-Math.sin(a), Math.cos(a)};
    }

    static double yawOf(double dx, double dz) {
        return Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** Smallest angle between two yaws, 0-180. */
    static double gap(double a, double b) {
        double d = Math.abs(((a - b) % 360 + 360) % 360);
        return d > 180 ? 360 - d : d;
    }

    private static long hash(long seed, int a, int b) {
        long h = seed ^ a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 31) * 0xBF58476D1CE4E5B9L;
        return h ^ h >>> 29;
    }

    /** 0..1 from a cell. */
    private static double noise(long seed, int a, int b) {
        return (hash(seed, a, b) >>> 11) / (double) (1L << 53);
    }

    /** Smooth 0..1 round the ring (a few harmonics), so the crown rises and falls in runs, not cell by cell. */
    private static double ringNoise(long seed, double yaw) {
        double a = Math.toRadians(yaw), v = 0;
        for (int k = 2; k <= 5; k++) v += Math.sin(a * k + noise(seed, k, 7) * 6.283) / k;
        return 0.5 + v * 0.55;
    }

    /** The layout: centre column, yaws of entrance, roads, fall and high side, the seed. */
    record Plan(int x, int z, int paving, double gate, double[] roads, double fall, double high, int tongue, long seed) {
        boolean corridor(double dx, double dz) {
            if (lane(dx, dz, gate, GATE_HALF)) return true;
            for (double r : roads) if (lane(dx, dz, r, ROAD_HALF)) return true;
            return false;
        }

        private static boolean lane(double dx, double dz, double yaw, double half) {
            double[] d = dir(yaw);
            double a = dx * d[0] + dz * d[1], b = -dx * d[1] + dz * d[0];
            return a > RO - 1 && Math.abs(b) <= half;
        }

        /** Crown height of the wall over the paving at this yaw, before the per-stone jitter. */
        double crown(double yaw) {
            double up = Math.pow((1 + Math.cos(Math.toRadians(gap(yaw, high)))) / 2, 1.4);
            double h = MIN_H + 0.5 + (MAX_H - MIN_H - 0.5) * up + (ringNoise(seed, yaw) - 0.5) * 3.0;
            if (gap(yaw, fall) < 28) h = Math.min(h, MIN_H + gap(yaw, fall) / 14.0); // the breach the top fell through
            return Math.max(MIN_H, h);
        }

        /** How far (blocks) the wall at height y leans out toward the high side. */
        double lean(int y) {
            return Math.max(0, y - LEAN_FROM) * 0.32;
        }
    }

    /** The yaw the top fell to: seed-chosen among those at least 55 degrees from the entrance and every road. */
    static double chooseFall(RandomSource r, double gate, double[] roads) {
        List<Double> ok = new ArrayList<>();
        double best = 0, bestGap = -1;
        for (int y = 0; y < 360; y += 5) {
            double g = gap(y, gate);
            for (double rd : roads) g = Math.min(g, gap(y, rd));
            if (g >= 55) ok.add((double) y);
            if (g > bestGap) {
                bestGap = g;
                best = y;
            }
        }
        return ok.isEmpty() ? best : ok.get(r.nextInt(ok.size()));
    }

    // ------------------------------------------------------------------ blocks

    private static BlockState fam(String name) {
        return StoneFamilies.block(name).defaultBlockState();
    }

    private static void set(ServerLevel level, BlockPos p, BlockState s) {
        level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static BlockState brick(RandomSource r, int moss, int crack) {
        int n = r.nextInt(100);
        return fam(n < moss ? "mossy_dolomite_bricks" : n < moss + crack ? "cracked_dolomite_bricks" : n < moss + crack + 4 ? "dolomite" : "dolomite_bricks");
    }

    private static BlockState stair(RandomSource r, Direction facing, Half half) {
        return fam(r.nextInt(3) == 0 ? "mossy_dolomite_brick_stairs" : "dolomite_brick_stairs").setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, half);
    }

    private static BlockState slab(RandomSource r, SlabType type) {
        return fam(r.nextInt(2) == 0 ? "mossy_dolomite_brick_slab" : "dolomite_brick_slab").setValue(SlabBlock.TYPE, type);
    }

    /** The horizontal direction nearest a vector. */
    static Direction nearest(double dx, double dz) {
        return Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
    }

    private static Direction randomFacing(RandomSource r) {
        return Direction.from2DDataValue(r.nextInt(4));
    }

    private static BlockState piece(Block b, RandomSource r, boolean tilt) {
        return b.defaultBlockState().setValue(Piece.FACING, randomFacing(r)).setValue(Piece.TILT, tilt);
    }

    // ------------------------------------------------------------------ building

    /**
     * Builds Highwatch centred on column x, z: entrance facing {@code entrance}, rubble kept off the corridors of the roads
     * leaving at the given yaws (Minecraft yaw: 0 south, 90 west, 180 north, 270 east), the top fallen toward {@code fall}
     * (NaN: chosen from the seed). Places its Spawn Spirit at the usual post. Returns the centre at the feet of whoever
     * stands on the sigil.
     */
    public static BlockPos build(ServerLevel level, int x, int z, Direction entrance, double[] roads, double fall) {
        return build(level, plan(level, x, z, entrance, roads, fall));
    }

    /** Where everything goes, before anything is built (the shot harness reads it too). */
    static Plan plan(ServerLevel level, int x, int z, Direction entrance, double[] roads, double fall) {
        long seed = BlockPos.asLong(x, 0, z) ^ 0x4849474857L;
        RandomSource r = RandomSource.create(seed);
        double gate = entrance.toYRot();
        if (Double.isNaN(fall)) fall = chooseFall(r, gate, roads);
        double high = fall + 180 + (r.nextDouble() - 0.5) * 70;
        int tongue = 14 + r.nextInt(10);
        // the paving lies at the median ground under the tower (raised out of water)
        List<Integer> heights = new ArrayList<>();
        for (int dx = -10; dx <= 10; dx++)
            for (int dz = -10; dz <= 10; dz++)
                if (Math.hypot(dx, dz) <= PLINTH) heights.add(Waystones.ground(level, x + dx, z + dz).getY());
        heights.sort(null);
        int g = heights.get(heights.size() / 2);
        int water = Waystones.ground(level, x, z).getY();
        while (!level.getFluidState(new BlockPos(x, water, z)).isEmpty() && water < g + 24) water++;
        return new Plan(x, z, Math.max(g - 1, water), gate, roads, fall, high, tongue, seed);
    }

    static BlockPos build(ServerLevel level, Plan plan) {
        RandomSource r = RandomSource.create(plan.seed() * 31 + 7);
        Direction entrance = Direction.fromYRot(plan.gate());
        int x = plan.x(), z = plan.z(), pave = plan.paving();
        clear(level, plan);
        Set<Long> stair = stair(plan);
        shell(level, r, plan, stair);
        entrance(level, r, plan, entrance);
        floor(level, r, plan, stair);
        stairs(level, r, plan);
        niches(level, r, plan, stair, entrance);
        crown(level, r, plan);
        // the crown beside the top tread kept bare, so the view out over the breach is open
        int[] top = treads(plan).get(treads(plan).size() - 1);
        for (BlockPos q : BlockPos.betweenClosed(x + top[0] - 2, pave + MIN_H - 1, z + top[2] - 2, x + top[0] + 2, pave + MAX_H + 4, z + top[2] + 2)) {
            BlockState s = level.getBlockState(q);
            if (s.is(Blocks.GRASS_BLOCK)) set(level, q, brick(r, 60, 20));
            else if (s.is(Blocks.SHORT_GRASS) || s.is(Blocks.FERN) || s.is(Blocks.MOSS_CARPET)) set(level, q, Blocks.AIR.defaultBlockState());
        }
        rubble(level, r, plan);
        scatter(level, r, plan);
        BlockPos c = new BlockPos(x, pave + 1, z);
        SpawnMonument.spawnSpirit(level, c);
        return c;
    }

    /** The glade: trees gone round the tower and over the rubble, hummocks taken down, the inside emptied above the paving. */
    private static void clear(ServerLevel level, Plan p) {
        double[] f = dir(p.fall);
        int reach = (int) PLINTH + p.tongue + 8;
        RandomSource r = RandomSource.create(p.seed ^ 0x57554D50L);
        // whole trees go: any tree with a log in the glade, or a leaf over the tower, trunk, branches and all its own leaves
        java.util.ArrayDeque<BlockPos> seeds = new java.util.ArrayDeque<>();
        for (int dx = -reach; dx <= reach; dx++)
            for (int dz = -reach; dz <= reach; dz++) {
                double d = Math.hypot(dx, dz);
                if (!glade(p, f, dx, dz, d)) continue;
                for (int y = p.paving - 3; y <= p.paving + 34; y++) {
                    BlockPos q = new BlockPos(p.x + dx, y, p.z + dz);
                    BlockState s = level.getBlockState(q);
                    // standing trunks anywhere in the glade; fallen logs (and their root plates) only where the tower or the rubble lies
                    if (s.is(BlockTags.LOGS) && (!s.hasProperty(RotatedPillarBlock.AXIS) || s.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y
                            || d <= PLINTH + 3 || onTongue(p, f, dx, dz))) seeds.add(q);
                    else if (s.is(BlockTags.LEAVES) && d <= PLINTH + 2) {
                        for (BlockPos l : BlockPos.betweenClosed(q.offset(-4, -4, -4), q.offset(4, 4, 4)))
                            if (level.getBlockState(l).is(BlockTags.LOGS)) seeds.add(l.immutable());
                        set(level, q, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        Set<BlockPos> logs = new HashSet<>();
        while (!seeds.isEmpty()) {
            BlockPos start = seeds.poll();
            if (logs.contains(start) || !part(level.getBlockState(start))) continue;
            // one tree: its logs, 26-connected
            List<BlockPos> tree = new ArrayList<>();
            java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>(List.of(start));
            logs.add(start);
            while (!todo.isEmpty() && tree.size() < 600) {
                BlockPos q = todo.poll();
                tree.add(q);
                for (BlockPos n : BlockPos.betweenClosed(q.offset(-1, -1, -1), q.offset(1, 1, 1)))
                    if (!logs.contains(n) && Math.abs(n.getX() - p.x) <= reach + 14 && Math.abs(n.getZ() - p.z) <= reach + 14
                            && part(level.getBlockState(n))) {
                        logs.add(n.immutable());
                        todo.add(n.immutable());
                    }
            }
            BlockPos foot = tree.stream().min(java.util.Comparator.comparingInt(BlockPos::getY)).orElse(start);
            BlockState footState = level.getBlockState(foot);
            long lying = tree.stream().map(level::getBlockState)
                    .filter(s -> s.hasProperty(RotatedPillarBlock.AXIS) && s.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y).count();
            boolean fallen = lying * 2 > tree.size();
            for (BlockPos q : tree) set(level, q, Blocks.AIR.defaultBlockState());
            // a fallen tree's root plate (ForestDecor.plate) goes with it: the earth and stones standing on edge above its butt
            if (fallen) {
                java.util.ArrayDeque<BlockPos> plate = new java.util.ArrayDeque<>(tree);
                Set<BlockPos> seen = new HashSet<>(tree);
                while (!plate.isEmpty() && seen.size() < tree.size() + 70) {
                    BlockPos q = plate.poll();
                    for (Direction dn : Direction.values()) {
                        BlockPos n = q.relative(dn);
                        if (n.getY() < foot.getY() || !seen.add(n) || !plateBlock(level.getBlockState(n))) continue;
                        set(level, n, Blocks.AIR.defaultBlockState());
                        plate.add(n);
                    }
                }
            }
            // now and then a stump is left, away from the tower, the rubble and the roads
            int fx = foot.getX() - p.x, fz = foot.getZ() - p.z;
            if (!fallen && (r.nextInt(3) == 0 && Math.hypot(fx, fz) > PLINTH + 5 && !p.corridor(fx, fz) && fx * f[0] + fz * f[1] < RO || r.nextInt(3) == 0 && Math.hypot(fx, fz) > PLINTH + 5
                    && !p.corridor(fx, fz) && Math.abs(-fx * f[1] + fz * f[0]) > 9))
                if (level.getBlockState(foot.below()).isSolid()) set(level, foot, footState);
        }
        // their leaves: every leaf near a felled log that no standing log holds up any more
        Set<BlockPos> looked = new HashSet<>();
        for (BlockPos lg : logs)
            for (BlockPos q : BlockPos.betweenClosed(lg.offset(-5, -5, -5), lg.offset(5, 5, 5))) {
                if (!level.getBlockState(q).is(BlockTags.LEAVES) || !looked.add(q.immutable())) continue;
                boolean held = false;
                for (BlockPos l : BlockPos.betweenClosed(q.offset(-4, -4, -4), q.offset(4, 4, 4)))
                    if (level.getBlockState(l).is(BlockTags.LOGS)) {
                        held = true;
                        break;
                    }
                if (!held) set(level, q, Blocks.AIR.defaultBlockState());
            }
        // the ground: the tower's footprint emptied above the paving, hummocks round it sloped down (standing trees untouched)
        for (int dx = -reach; dx <= reach; dx++)
            for (int dz = -reach; dz <= reach; dz++) {
                double d = Math.hypot(dx, dz);
                boolean glade = glade(p, f, dx, dz, d) && d <= PLINTH + 12;
                if (d > PLINTH + 1 && !glade) continue;
                for (int y = p.paving + 34; y > p.paving; y--) {
                    BlockPos q = new BlockPos(p.x + dx, y, p.z + dz);
                    BlockState s = level.getBlockState(q);
                    if (s.isAir()) continue;
                    boolean cut = d <= PLINTH + 1 || !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES) && y > p.paving + (d - PLINTH - 1) * 1.1
                            && s.getFluidState().isEmpty();
                    if (cut) set(level, q, Blocks.AIR.defaultBlockState());
                }
                if (d > PLINTH + 0.5) {
                    BlockPos top2 = Waystones.ground(level, p.x + dx, p.z + dz).below();
                    if (level.getBlockState(top2).is(Blocks.DIRT) && level.getFluidState(top2.above()).isEmpty())
                        set(level, top2, Blocks.GRASS_BLOCK.defaultBlockState());
                }
            }
    }

    /** What a root plate is made of (see ForestDecor.plate and soil). */
    private static boolean plateBlock(BlockState s) {
        return s.is(Blocks.ROOTED_DIRT) || s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.HANGING_ROOTS) || s.is(Blocks.MANGROVE_ROOTS)
                || s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.STONE) || s.is(Blocks.ANDESITE) || s.is(Blocks.TUFF);
    }

    /** A tree's wood: logs and the root flare some trees stand on. */
    private static boolean part(BlockState s) {
        return s.is(BlockTags.LOGS) || s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.MUDDY_MANGROVE_ROOTS);
    }

    private static boolean onTongue(Plan p, double[] f, int dx, int dz) {
        double a = dx * f[0] + dz * f[1], b = Math.abs(-dx * f[1] + dz * f[0]);
        return a > 0 && a < PLINTH + p.tongue + 6 && b < 10;
    }

    /** The glade the trees are taken from: round the tower (a ragged edge) and over the tongue of rubble. */
    private static boolean glade(Plan p, double[] f, int dx, int dz, double d) {
        double a = dx * f[0] + dz * f[1], b = Math.abs(-dx * f[1] + dz * f[0]);
        return d <= PLINTH + 12 + noise(p.seed, dx >> 2, dz >> 2) * 4 || a > 0 && a < PLINTH + p.tongue + 6 && b < 10;
    }

    /** Founds column (x, y, z) down to solid ground with rough stone. */
    private static void found(ServerLevel level, RandomSource r, BlockPos top) {
        BlockPos q = top.below();
        for (int i = 0; i < 30 && q.getY() > level.getMinY() && (!level.getBlockState(q).isSolid() || !level.getFluidState(q).isEmpty()); i++, q = q.below())
            set(level, q, i < 2 ? brick(r, 30, 25) : fam("dolomite"));
    }

    /** Whether wall stands at (dx, y over paving, dz), the lean taken into account. */
    static boolean inWall(Plan p, int dx, int h, int dz) {
        double[] l = dir(p.high);
        double s = p.lean(h), ex = dx - l[0] * s, ez = dz - l[1] * s, d = Math.hypot(ex, ez);
        return d > RI && d <= RO;
    }

    /** The crown height of the wall stone at (dx, dz): smooth run plus a per-stone jitter, the inner skin a little lower. */
    static int top(Plan p, int dx, int dz) {
        double yaw = yawOf(dx, dz), d = Math.hypot(dx, dz);
        int h = (int) Math.floor(p.crown(yaw) + noise(p.seed, dx, dz) * 2.2 - 0.8 - (d < 8.3 ? noise(p.seed, dz, dx) * 1.6 : 0));
        return Math.max(MIN_H, h);
    }

    /** The wall: plinth, two-thick shell to its ragged crown (leaning near the top on the high side), a string course. */
    private static void shell(ServerLevel level, RandomSource r, Plan p, Set<Long> stair) {
        double[] e = dir(p.gate);
        for (int dx = -13; dx <= 13; dx++)
            for (int dz = -13; dz <= 13; dz++) {
                double d = Math.hypot(dx, dz), yaw = yawOf(dx, dz);
                boolean shadow = gap(yaw, 180) < 70; // the north face, out of the sun
                BlockPos base = new BlockPos(p.x + dx, p.paving, p.z + dz);
                if (d > RI && d <= PLINTH) {
                    // the plinth course under everything, founded down
                    set(level, base, brick(r, shadow ? 45 : 30, 20));
                    found(level, r, base);
                    if (d > RO) {
                        boolean front = dx * e[0] + dz * e[1] > 0 && Math.abs(-dx * e[1] + dz * e[0]) <= 2.5;
                        if (!front) set(level, base.above(), stair(r, nearest(-dx, -dz), Half.BOTTOM));
                    }
                }
                for (int h = 1; h <= MAX_H + 3; h++) {
                    if (!inWall(p, dx, h, dz)) continue;
                    double[] l = dir(p.high);
                    double s = p.lean(h);
                    int ox = (int) Math.round(dx - l[0] * s), oz = (int) Math.round(dz - l[1] * s);
                    if (h > top(p, ox, oz)) continue;
                    int moss = Math.max(4, (shadow ? 42 : 26) - h * 2), crack = 16 + h;
                    BlockState s2 = brick(r, moss, crack);
                    double dd = Math.hypot(dx - l[0] * s, dz - l[1] * s);
                    if (h == FLOORS[0] && dd > 8.3) s2 = fam("chiseled_dolomite_bricks"); // the band at the first floor, outside
                    set(level, base.above(h), s2);
                }
            }
    }

    /** The round arch, five wide, its ring of polished stone and a keystone; a fallen door leaf in front. */
    private static void entrance(ServerLevel level, RandomSource r, Plan p, Direction out) {
        Direction right = out.getClockWise();
        BlockPos c = new BlockPos(p.x, p.paving, p.z);
        for (int a = 5; a <= 11; a++)
            for (int u = -3; u <= 3; u++) {
                BlockPos col = c.relative(out, a).relative(right, u);
                double d = Math.hypot(col.getX() - p.x, col.getZ() - p.z);
                if (d <= RI || d > PLINTH) continue;
                int au = Math.abs(u);
                Direction jamb = u > 0 ? right : right.getOpposite();
                if (au <= 2) {
                    set(level, col, fam("polished_dolomite")); // the worn threshold
                    for (int h = 1; h <= 7; h++) {
                        if (d > RO && h > 1) break;
                        BlockState s;
                        if (h <= 4 || h == 5 && au <= 1 || h == 6 && au == 0) s = Blocks.AIR.defaultBlockState();
                        else if (h == 5 && au == 2 || h == 6 && au == 1)
                            s = fam("polished_dolomite_stairs").setValue(StairBlock.FACING, jamb).setValue(StairBlock.HALF, Half.TOP); // the curve
                        else if (h == 7 && au == 0) s = fam("chiseled_dolomite_bricks"); // the keystone
                        else s = fam("polished_dolomite"); // the arch ring
                        set(level, col.above(h), s);
                    }
                } else if (d <= RO) {
                    for (int h = 1; h <= 5; h++) set(level, col.above(h), fam("polished_dolomite")); // the jambs
                }
            }
        // an orb set over the keystone, outside, in a niche
        BlockPos key = null;
        for (int a = 10; a >= 7 && key == null; a--) {
            BlockPos q = c.relative(out, a);
            double d = Math.hypot(q.getX() - p.x, q.getZ() - p.z);
            if (d <= RO && d > 8.3) key = q;
        }
        if (key != null) {
            set(level, key.above(8), fam("chiseled_dolomite_bricks"));
            set(level, key.above(9), SpawnMonument.ORB.get().defaultBlockState());
            set(level, key.above(10), fam("polished_dolomite_slab").setValue(SlabBlock.TYPE, SlabType.TOP));
        }
        // the door, fallen out on its face: spruce boards gone grey, half of it rotted away
        int[][] leaf = {{12, -1}, {12, 0}, {13, -1}, {13, 0}, {14, 0}, {12, 1}};
        for (int[] k : leaf) {
            if (r.nextInt(5) == 0) continue;
            BlockPos q = Waystones.ground(level, c.relative(out, k[0]).relative(right, k[1]).getX(), c.relative(out, k[0]).relative(right, k[1]).getZ());
            if (!free(level, q)) continue;
            set(level, q, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, out).setValue(TrapDoorBlock.HALF, Half.BOTTOM));
        }
    }

    /** Old paving: the rune star, its runes and chiseled ring as on the monument, flagstones round it with grass in the joints. */
    private static void floor(ServerLevel level, RandomSource r, Plan p, Set<Long> stair) {
        for (int dx = -8; dx <= 8; dx++)
            for (int dz = -8; dz <= 8; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > RI) continue;
                int ring = Math.max(Math.abs(dx), Math.abs(dz));
                BlockPos q = new BlockPos(p.x + dx, p.paving, p.z + dz);
                BlockState s;
                BlockState over = null;
                if (ring == 0) s = SpawnMonument.SIGIL.get().defaultBlockState();
                else if (ring == 1) s = fam("chiseled_dolomite_bricks");
                else if (ring == 2 && (dx == 0 || dz == 0 || Math.abs(dx) == 2 && Math.abs(dz) == 2)) s = SpawnMonument.RUNE.get().defaultBlockState();
                else if (ring <= 3) s = r.nextInt(100) < 14 ? brick(r, 35, 65) : fam("polished_dolomite");
                else {
                    int n = r.nextInt(100);
                    double wild = (d - 3) / 4.2; // grass takes more of it toward the wall
                    if (n < 14 * wild + 4) {
                        s = Blocks.GRASS_BLOCK.defaultBlockState();
                        if (r.nextInt(5) < 2) over = (r.nextInt(4) == 0 ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState();
                    } else if (n < 22 * wild + 6) s = Blocks.MOSS_BLOCK.defaultBlockState();
                    else if (n < 60) s = fam("polished_dolomite");
                    else s = brick(r, 30, 30);
                    if (over == null && s.isSolid() && r.nextInt(14) == 0) over = Blocks.MOSS_CARPET.defaultBlockState();
                }
                set(level, q, s);
                found(level, r, q);
                if (over != null && !stair.contains(BlockPos.asLong(dx, 0, dz))) set(level, q.above(), over);
            }
        // a few stones come down inside, against the wall away from the door and the stair
        for (int i = 0; i < 9; i++) {
            double yaw = r.nextDouble() * 360, rr = 5.6 + r.nextDouble() * 1.4;
            double[] v = dir(yaw);
            int dx = (int) Math.round(v[0] * rr), dz = (int) Math.round(v[1] * rr);
            if (gap(yaw, p.gate) < 40 || near(stair, dx, dz) || Math.hypot(dx, dz) > RI) continue;
            BlockPos q = new BlockPos(p.x + dx, p.paving + 1, p.z + dz);
            if (!level.getBlockState(q).canBeReplaced()) continue;
            BlockState s = switch (r.nextInt(5)) {
                case 0 -> piece(CROWN_STONE.get(), r, r.nextBoolean());
                case 1 -> stair(r, randomFacing(r), Half.BOTTOM);
                case 2 -> slab(r, SlabType.BOTTOM);
                default -> brick(r, 50, 30);
            };
            set(level, q, s);
        }
    }

    /** Room for a loose piece at q: replaceable, dry, on a sturdy top. */
    private static boolean free(ServerLevel level, BlockPos q) {
        return level.getBlockState(q).canBeReplaced() && level.getFluidState(q).isEmpty() && level.getBlockState(q.below()).isFaceSturdy(level, q.below(), Direction.UP);
    }

    private static boolean near(Set<Long> cells, int dx, int dz) {
        for (int ox = -1; ox <= 1; ox++)
            for (int oz = -1; oz <= 1; oz++)
                if (cells.contains(BlockPos.asLong(dx + ox, 0, dz + oz))) return true;
        return false;
    }

    // ------------------------------------------------------------------ the stair

    /**
     * The spiral stair's treads (dx, step, dz), in order up: the floor cells against the wall, one block up per cell, every
     * tread beside the last. It climbs toward the breach from the side away from the door and ends one under the lowest
     * crown, so from its top you look out over the breach.
     */
    static List<int[]> treads(Plan p) {
        List<int[]> rim = new ArrayList<>();
        for (int dx = -8; dx <= 8; dx++)
            for (int dz = -8; dz <= 8; dz++) {
                if (Math.hypot(dx, dz) > RI) continue;
                boolean edge = false;
                for (Direction d : Direction.Plane.HORIZONTAL) edge |= Math.hypot(dx + d.getStepX(), dz + d.getStepZ()) > RI;
                if (edge) rim.add(new int[] {dx, dz});
            }
        rim.sort((u, v) -> Double.compare(yawOf(u[0], u[1]), yawOf(v[0], v[1])));
        int at = 0;
        for (int i = 1; i < rim.size(); i++)
            if (gap(yawOf(rim.get(i)[0], rim.get(i)[1]), p.fall) < gap(yawOf(rim.get(at)[0], rim.get(at)[1]), p.fall)) at = i;
        // from the breach back down: toward the side whose middle lies further from the door
        int step = gap(p.gate, p.fall - 50) > gap(p.gate, p.fall + 50) ? -1 : 1;
        List<int[]> path = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        int[] cur = rim.get(at);
        path.add(cur);
        seen.add(BlockPos.asLong(cur[0], 0, cur[1]));
        for (int i = 1; path.size() < MIN_H + 1 && i < rim.size(); i++) {
            int[] next = rim.get(Math.floorMod(at + step * i, rim.size()));
            if (next[0] != cur[0] && next[1] != cur[1]) {
                // a diagonal: the corner cell nearer the wall goes between, so each tread touches the last
                int[] a = {cur[0], next[1]}, b = {next[0], cur[1]};
                double da = Math.hypot(a[0], a[1]), db = Math.hypot(b[0], b[1]);
                int[] corner = da > RI ? b : db > RI ? a : da > db ? a : b;
                if (seen.add(BlockPos.asLong(corner[0], 0, corner[1]))) path.add(corner);
            }
            if (path.size() < MIN_H + 1 && seen.add(BlockPos.asLong(next[0], 0, next[1]))) path.add(next);
            cur = next;
        }
        List<int[]> res = new ArrayList<>();
        for (int i = 0; i < path.size(); i++) {
            int[] c = path.get(path.size() - 1 - i);
            res.add(new int[] {c[0], i + 1, c[1]});
        }
        return res;
    }

    private static Set<Long> stair(Plan p) {
        Set<Long> s = new HashSet<>();
        for (int[] t : treads(p)) s.add(BlockPos.asLong(t[0], 0, t[2]));
        return s;
    }

    /** The treads: solid steps low down, cantilevered stone treads over a slab higher up; the last one broken off. */
    private static void stairs(ServerLevel level, RandomSource r, Plan p) {
        List<int[]> t = treads(p);
        for (int i = 0; i < t.size(); i++) {
            int[] k = t.get(i);
            BlockPos q = new BlockPos(p.x + k[0], p.paving + k[1], p.z + k[2]);
            Direction up = i + 1 < t.size() ? nearest(t.get(i + 1)[0] - k[0], t.get(i + 1)[2] - k[2]) : nearest(k[0] - t.get(i - 1)[0], k[2] - t.get(i - 1)[2]);
            boolean last = i == t.size() - 1;
            if (last) set(level, q, slab(r, SlabType.BOTTOM)); // broken off
            else set(level, q, stair(r, up, Half.BOTTOM));
            if (k[1] <= 3) for (int h = 1; h < k[1]; h++) set(level, q.below(h), brick(r, 30, 20)); // a solid foot
            else if (!last) set(level, q.below(), slab(r, SlabType.TOP));
        }
        // the treads that broke away lie on the paving under the end
        int[] end = t.get(t.size() - 1);
        for (int i = 0; i < 2; i++) {
            BlockPos q = new BlockPos(p.x + (int) Math.round(end[0] * 0.8) + i, p.paving + 1, p.z + (int) Math.round(end[2] * 0.8));
            if (Math.hypot(q.getX() - p.x, q.getZ() - p.z) <= RI && level.getBlockState(q).canBeReplaced() && Math.max(Math.abs(q.getX() - p.x), Math.abs(q.getZ() - p.z)) > 2)
                set(level, q, i == 0 ? stair(r, randomFacing(r), Half.BOTTOM) : slab(r, SlabType.BOTTOM));
        }
    }

    // ------------------------------------------------------------------ niches, holes, corbels

    /** An inner-skin wall cell at this yaw (or null). */
    private static int[] innerCell(Plan p, double yaw) {
        double[] v = dir(yaw);
        for (double rr = 7.4; rr <= 8.4; rr += 0.2) {
            int dx = (int) Math.round(v[0] * rr), dz = (int) Math.round(v[1] * rr);
            double d = Math.hypot(dx, dz);
            if (d > RI && d <= 8.3) return new int[] {dx, dz};
        }
        return null;
    }

    /** Four orbs in niches; joist holes and corbels where the two floors were, a rotten beam end or two still in. */
    private static void niches(ServerLevel level, RandomSource r, Plan p, Set<Long> stair, Direction out) {
        List<Double> orbs = new ArrayList<>();
        for (double off : new double[] {50, 130, 230, 310}) {
            double yaw = p.gate + off;
            for (int k = 0; k < 8 && (blockedByStair(p, stair, yaw)); k++) yaw += k % 2 == 0 ? 12 * (k + 1) : -12 * (k + 1);
            orbs.add(yaw);
        }
        for (double yaw : orbs) {
            int[] c = innerCell(p, yaw);
            if (c == null) continue;
            BlockPos q = new BlockPos(p.x + c[0], p.paving, p.z + c[1]);
            set(level, q.above(2), fam("chiseled_dolomite_bricks"));
            set(level, q.above(3), SpawnMonument.ORB.get().defaultBlockState());
            set(level, q.above(4), Blocks.AIR.defaultBlockState());
            set(level, q.above(5), fam("polished_dolomite"));
        }
        int beams = 0;
        for (int fl : FLOORS) {
            for (double yaw = r.nextDouble() * 20; yaw < 360; yaw += 22.5) {
                if (gap(yaw, p.gate) < 26) continue;
                int[] c = innerCell(p, yaw);
                if (c == null || near(stair, (int) Math.round(c[0] * 0.88), (int) Math.round(c[1] * 0.88))) continue;
                BlockPos q = new BlockPos(p.x + c[0], p.paving + fl, p.z + c[1]);
                if (fl > top(p, c[0], c[1]) - 2) continue;
                boolean nearOrb = false;
                for (double o : orbs) nearOrb |= gap(o, yaw) < 9;
                if (nearOrb) continue;
                set(level, q, Blocks.AIR.defaultBlockState()); // the joist socket
                Direction toWall = nearest(c[0], c[1]);
                BlockPos in = q.relative(toWall.getOpposite());
                if (Math.hypot(in.getX() - p.x, in.getZ() - p.z) > RI) continue;
                if (beams < 2 && r.nextInt(5) == 0) {
                    // a rotten beam end, still in its socket
                    set(level, q, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, toWall.getAxis()));
                    set(level, in, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, toWall.getAxis()));
                    beams++;
                } else if (r.nextInt(2) == 0) {
                    set(level, in.below(), stair(r, toWall, Half.TOP)); // a corbel under where the beam lay
                }
            }
        }
    }

    private static boolean blockedByStair(Plan p, Set<Long> stair, double yaw) {
        int[] c = innerCell(p, yaw);
        if (c == null) return true;
        double[] v = dir(yaw);
        for (double rr = 5; rr <= 7.2; rr += 0.5)
            if (near(stair, (int) Math.round(v[0] * rr), (int) Math.round(v[1] * rr))) return true;
        return false;
    }

    // ------------------------------------------------------------------ the crown

    /** The broken crown: stair and slab edges, grass and moss on top, vines down both faces (more on the shaded north). */
    private static void crown(ServerLevel level, RandomSource r, Plan p) {
        for (int dx = -14; dx <= 14; dx++)
            for (int dz = -14; dz <= 14; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < 6.5 || d > 11.5) continue;
                BlockPos col = new BlockPos(p.x + dx, p.paving, p.z + dz);
                int h = -1;
                for (int y = MAX_H + 4; y >= 1; y--) {
                    BlockState s = level.getBlockState(col.above(y));
                    if (s.is(BlockTags.STAIRS) || s.is(BlockTags.SLABS) || s.getBlock() == StoneFamilies.block("dolomite_bricks") || s.getBlock() == StoneFamilies.block("mossy_dolomite_bricks")
                            || s.getBlock() == StoneFamilies.block("cracked_dolomite_bricks") || s.getBlock() == StoneFamilies.block("dolomite")
                            || s.getBlock() == StoneFamilies.block("chiseled_dolomite_bricks")) {
                        h = y;
                        break;
                    }
                }
                if (h < MIN_H - 1) continue;
                BlockPos t = col.above(h);
                BlockState ts = level.getBlockState(t);
                if (ts.is(BlockTags.STAIRS) || ts.is(BlockTags.SLABS)) continue;
                boolean shadow = gap(yawOf(dx, dz), 180) < 70;
                int n = r.nextInt(100);
                if (n < 24 && h > MIN_H) set(level, t, r.nextBoolean() ? slab(r, SlabType.BOTTOM) : stair(r, randomFacing(r), Half.BOTTOM));
                else if (n < 32) {
                    set(level, t, Blocks.GRASS_BLOCK.defaultBlockState());
                    if (r.nextInt(3) == 0) set(level, t.above(), (r.nextInt(3) == 0 ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState());
                } else if (n < 62) set(level, t.above(), Blocks.MOSS_CARPET.defaultBlockState());
                // vines down a face that has air beside it
                if (r.nextInt(100) < (shadow ? 30 : 14)) {
                    for (Direction side : Direction.Plane.HORIZONTAL) {
                        BlockPos v = t.relative(side);
                        if (!level.getBlockState(v).isAir() || !level.getBlockState(v.above()).isAir() && !level.getBlockState(v.above()).is(Blocks.VINE)) continue;
                        int len = 2 + r.nextInt(shadow ? 8 : 5);
                        for (int i = 0; i < len; i++) {
                            BlockPos q = v.below(i);
                            if (!level.getBlockState(q).isAir() || !level.getBlockState(q.relative(side.getOpposite())).isSolid()) break;
                            set(level, q, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(side.getOpposite()), true));
                        }
                        break;
                    }
                }
            }
    }

    // ------------------------------------------------------------------ what fell

    /** The tongue of rubble where the top came down: a heap against the wall thinning outward, a wall piece on its side, crown stones, the basket. */
    private static void rubble(ServerLevel level, RandomSource r, Plan p) {
        double[] f = dir(p.fall);
        double[] l = {-f[1], f[0]};
        double far = RO + p.tongue;
        int reach = (int) far + 4;
        for (int dx = -reach; dx <= reach; dx++)
            for (int dz = -reach; dz <= reach; dz++) {
                double a = dx * f[0] + dz * f[1], b = dx * l[0] + dz * l[1];
                if (a < RO + 0.4 || a > far + 2) continue;
                double t = (a - RO) / p.tongue;
                double w = 5.2 - 2.8 * t + (noise(p.seed, dx, dz) - 0.5) * 1.6 + (a < RO + 3 ? 1.6 : 0);
                if (Math.abs(b) > w || t > 1 + (noise(p.seed, dz, dx) - 0.5) * 0.3 || p.corridor(dx, dz) || Math.hypot(dx, dz) <= PLINTH) continue;
                double hh = (3.6 - 2.8 * t) * (1 - (b / w) * (b / w)) + (noise(p.seed, dx + 99, dz) - 0.5) * 1.1;
                int n = (int) Math.floor(hh + 0.35);
                if (n <= 0) {
                    if (r.nextDouble() > 0.62 - 0.35 * t) continue;
                    n = 1;
                }
                BlockPos g = Waystones.ground(level, p.x + dx, p.z + dz);
                if (!level.getFluidState(g).isEmpty() || !level.getFluidState(g.below()).isEmpty()) continue;
                for (int i = 0; i < n; i++) {
                    BlockPos q = g.above(i);
                    boolean topmost = i == n - 1;
                    BlockState s;
                    if (!topmost) s = r.nextInt(4) == 0 ? fam("dolomite") : brick(r, 30, 35);
                    else {
                        int k = r.nextInt(100);
                        double edge = hh - Math.floor(hh + 0.35) + 0.35; // how much of this top course there is
                        if (edge < 0.45 && k < 55) s = k < 30 ? slab(r, SlabType.BOTTOM) : stair(r, randomFacing(r), Half.BOTTOM);
                        else if (k < 9) s = Blocks.GRASS_BLOCK.defaultBlockState();
                        else if (k < 19) s = Blocks.MOSS_BLOCK.defaultBlockState();
                        else s = brick(r, 45, 30);
                    }
                    set(level, q, s);
                }
                BlockPos up = g.above(n);
                BlockState top = level.getBlockState(g.above(n - 1));
                if (level.getBlockState(up).isAir()) {
                    if (top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.MOSS_BLOCK)) {
                        if (r.nextInt(3) > 0) set(level, up, (r.nextInt(3) == 0 ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState());
                    } else if (top.isSolid() && !top.is(BlockTags.STAIRS) && !top.is(BlockTags.SLABS) && r.nextInt(4) == 0) set(level, up, Blocks.MOSS_CARPET.defaultBlockState());
                }
            }

        // a piece of the wall lying on its side: three courses of face, two deep, along the fall
        Direction along = nearest(f[0], f[1]);
        Direction side = along.getClockWise();
        int[][] slabs = {{(int) Math.round(RO + 4 + r.nextInt(3)), r.nextBoolean() ? 2 : -2, 6, 3}, {(int) Math.round(RO + p.tongue * 0.55), r.nextBoolean() ? 1 : -1, 4, 2}};
        for (int[] k : slabs) {
            int cx = (int) Math.round(f[0] * k[0] + l[0] * k[1]), cz = (int) Math.round(f[1] * k[0] + l[1] * k[1]);
            BlockPos g0 = Waystones.ground(level, p.x + cx, p.z + cz);
            int base = g0.getY() - 1; // bedded into the heap
            for (int a = 0; a < k[2]; a++)
                for (int s = 0; s < k[3]; s++) {
                    if ((a == 0 || a == k[2] - 1) && (s == 0 || s == k[3] - 1) && r.nextBoolean()) continue; // broken corners
                    BlockPos col = new BlockPos(p.x + cx, base, p.z + cz).relative(along, a - k[2] / 2).relative(side, s - k[3] / 2);
                    if (p.corridor(col.getX() - p.x, col.getZ() - p.z)) continue;
                    for (int y = 0; y < 2; y++) {
                        BlockState st = s == 0 ? fam("chiseled_dolomite_bricks") : brick(r, 35, 30); // the band runs along one edge
                        set(level, col.above(y), st);
                    }
                    found(level, r, col);
                    // anything the heap had on top of it is buried
                    BlockPos over = col.above(2);
                    for (int y = 0; y < 3; y++) if (!level.getBlockState(over.above(y)).isAir() && !level.getBlockState(over.above(y)).isSolid()) set(level, over.above(y), Blocks.AIR.defaultBlockState());
                    if (r.nextInt(3) == 0 && level.getBlockState(over).isAir()) set(level, over, Blocks.MOSS_CARPET.defaultBlockState());
                }
        }

        // crown stones thrown along the tongue, two rolled past its end
        for (int i = 0; i < 14; i++) {
            double a = RO + 2 + r.nextDouble() * (p.tongue + (i < 2 ? 4 : -1));
            double b = (r.nextDouble() - 0.5) * (i < 2 ? 8 : 6);
            int dx = (int) Math.round(f[0] * a + l[0] * b), dz = (int) Math.round(f[1] * a + l[1] * b);
            if (p.corridor(dx, dz)) continue;
            BlockPos q = Waystones.ground(level, p.x + dx, p.z + dz);
            if (!free(level, q)) continue;
            set(level, q, piece(CROWN_STONE.get(), r, r.nextInt(3) > 0));
        }

        // the beacon basket, flung furthest, its grates round it and a length of chain
        double ba = RO + p.tongue * 0.78;
        int bx = (int) Math.round(f[0] * ba + l[0] * 1.5), bz = (int) Math.round(f[1] * ba + l[1] * 1.5);
        BlockPos basket = Waystones.ground(level, p.x + bx, p.z + bz);
        if (free(level, basket)) {
            set(level, basket, BEACON_BASKET.get().defaultBlockState().setValue(Piece.FACING, along.getClockWise()).setValue(Piece.TILT, r.nextBoolean()));
            int[][] grates = {{1, 0}, {-1, 1}, {0, -1}, {2, 1}, {-2, -1}};
            int placed = 0;
            for (int[] k : grates) {
                if (placed >= 4) break;
                BlockPos q = Waystones.ground(level, basket.getX() + k[0], basket.getZ() + k[1]);
                if (!free(level, q)) continue;
                // a tilted grate leans on the basket: its raised edge toward it
                boolean lean = placed == 0;
                Direction face = lean ? nearest(basket.getX() - q.getX(), basket.getZ() - q.getZ()) : randomFacing(r);
                set(level, q, RUSTED_GRATE.get().defaultBlockState().setValue(Piece.FACING, face).setValue(Piece.TILT, lean));
                placed++;
            }
            BlockPos ch = Waystones.ground(level, basket.getX() - along.getStepX() * 2, basket.getZ() - along.getStepZ() * 2);
            if (free(level, ch))
                set(level, ch, Blocks.IRON_CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, side.getAxis()));
        }
        // a grate or two that fell nearer the wall
        for (int i = 0; i < 2; i++) {
            double a = RO + 3 + r.nextDouble() * p.tongue * 0.4, b = (r.nextDouble() - 0.5) * 5;
            int dx = (int) Math.round(f[0] * a + l[0] * b), dz = (int) Math.round(f[1] * a + l[1] * b);
            BlockPos q = Waystones.ground(level, p.x + dx, p.z + dz);
            if (p.corridor(dx, dz) || !free(level, q)) continue;
            set(level, q, piece(RUSTED_GRATE.get(), r, false));
        }
    }

    /** Sparser stones round the rest of the tower, off the corridors and the tongue; flowers in the glade. */
    private static void scatter(ServerLevel level, RandomSource r, Plan p) {
        Block rock = StoneFamilies.LOOSE_ROCKS.get("dolomite").get();
        for (int i = 0; i < 34; i++) {
            double yaw = r.nextDouble() * 360, d = PLINTH + 0.8 + r.nextDouble() * 8;
            if (gap(yaw, p.fall) < 35) continue;
            double[] v = dir(yaw);
            int dx = (int) Math.round(v[0] * d), dz = (int) Math.round(v[1] * d);
            if (p.corridor(dx, dz)) continue;
            BlockPos q = Waystones.ground(level, p.x + dx, p.z + dz);
            if (!free(level, q)) continue;
            int k = r.nextInt(10);
            if (k < 5) StoneAgeFeature.rock(level, r, q, rock);
            else if (k < 7) set(level, q, brick(r, 55, 30));
            else if (k < 8) set(level, q, stair(r, randomFacing(r), Half.BOTTOM));
            else if (k < 9) set(level, q, slab(r, SlabType.BOTTOM));
            else set(level, q, piece(CROWN_STONE.get(), r, r.nextBoolean()));
            if (k >= 5 && k < 7 && r.nextBoolean() && level.getBlockState(q.above()).isAir()) set(level, q.above(), Blocks.MOSS_CARPET.defaultBlockState());
        }
        for (int i = 0; i < 14; i++) {
            double yaw = r.nextDouble() * 360, d = PLINTH + 1.5 + r.nextDouble() * 5;
            double[] v = dir(yaw);
            Decor.flower(level, r, Waystones.ground(level, p.x + (int) Math.round(v[0] * d), p.z + (int) Math.round(v[1] * d)));
        }
    }

    private Highwatch() {}
}
