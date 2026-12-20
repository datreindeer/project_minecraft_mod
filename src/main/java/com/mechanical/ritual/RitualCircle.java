package com.mechanical.ritual;

import org.jspecify.annotations.Nullable;

import com.mechanical.ritual.worldgen.RitualTints;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Builds a Ritual Circle as the approved mockup draws it (docs/ritual-circles-plan.md "Look"), round an altar: out to
 * {@link #BAND} one carved floor picture (RitualProps.Floor: flagstones in rings, nine glowing cracks running out from
 * the altar, a band of twenty glowing glyphs at 4.9, a glowing seam at {@link #FLOOR} where the inner ring ends (stand
 * inside it to take part), the bloodstone band), every glowing part in the group's boss's colour (RitualProps.GLOW),
 * a ragged ash edge to {@link #EDGE}, spiked obelisks with slit eyes on the four diagonals, braziers on the
 * four sides, and the altar's blood bowl on a two-step dais. Past the edge the circle frays out into the land: ash
 * drifting in patches that thin out (further in some places than others, so the outline reads round and ragged, never
 * square), fragments of its floor, and the old broken ring of standing stones at {@link #RING} in the land's own stone.
 * Each biome group's own relics lie on the rim (RitualTints and {@link #dress}). The barrier (11) stands just inside the
 * stones; everything lies within 15 of the altar (worldgen's skirt). Used by {@code /ritual place} and by worldgen
 * (ritual.worldgen.RitualCircleStructure).
 */
public final class RitualCircle {
    public static final double FLOOR = 6.9, BAND = 7.9, EDGE = 11, RING = 12.1;
    /** How far out everything lies at most. */
    public static final int R = 15;
    /** Where the obelisks stand, on the diagonals. */
    static final int OB = 4;
    private static final int NONE = Integer.MIN_VALUE;

    /** Builds a circle whose floor replaces the block under {@code feet}; returns the altar's position (on the floor). */
    public static BlockPos build(ServerLevel level, BlockPos feet, int ritualLevel, Ritual.Group group) {
        return build(level, feet, ritualLevel, group, null);
    }

    /**
     * The same in any level (worldgen's region too), writing only inside {@code clip} when one is given: each chunk of a
     * generated circle draws its own slice of it (the random comes from {@code feet}, so the slices line up).
     */
    public static BlockPos build(LevelAccessor level, BlockPos feet, int ritualLevel, Ritual.Group group, @Nullable BoundingBox clip) {
        Writer w = new Writer(level, clip, feet, feet.getY() - 1);
        RandomSource rnd = RandomSource.create(feet.asLong());
        int fy = w.fy;
        BlockPos altar = new BlockPos(feet.getX(), fy + 1, feet.getZ());
        if (level.getBlockEntity(altar) instanceof RitualAltarBlockEntity old && old.running()) old.participants().clear(); // it fails and ends
        int look = RitualProps.look(group);
        // floor, footing under it, air over it; and past the edge the ash fraying out into the land
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > R || !w.inside(dx, dz)) continue; // another chunk's slice
                BlockPos f = w.at(dx, fy, dz);
                if (d <= EDGE) {
                    for (int up = 1; up <= Ritual.HEIGHT + 3; up++) set(w, f.above(up), Blocks.AIR.defaultBlockState());
                    // inside the band, one carved picture in the group's glow and touch; past it ash, or here and there the land's own ground
                    set(w, f, d <= BAND ? RitualBlocks.FLOOR.get().defaultBlockState().setValue(RitualProps.Floor.PX, dx + 7)
                            .setValue(RitualProps.Floor.PZ, dz + 7).setValue(RitualProps.GLOW, look) : RitualTints.edge(group, f));
                    for (int down = 1; down <= 4; down++) {
                        BlockPos b = f.below(down);
                        BlockState s = level.getBlockState(b);
                        if (!s.canBeReplaced() && s.getFluidState().isEmpty()) break;
                        set(w, b, RitualBlocks.STONE.get().defaultBlockState());
                    }
                }
                fray(w, group, f, dx, dz, d);
            }
        fillPits(w);
        // the old ring of standing stones round it, broken (two gone): the land's own stone, a few gone black with the Rift
        int n = 13, gap = rnd.nextInt(n);
        for (int i = 0; i < n; i++) {
            double a = (i + (rnd.nextDouble() - 0.5) * 0.5) / n * Mth.TWO_PI;
            int shape = new int[] {0, 0, 3, 1, 0, 2, 3, 1}[rnd.nextInt(8)], stoneLook = rnd.nextFloat() < 0.2F ? 0 : look;
            Direction facing = Direction.from2DDataValue(rnd.nextInt(4));
            if (i == gap || i == (gap + 5) % n) continue;
            ruin(w, (int) Math.round(Math.cos(a) * RING), (int) Math.round(Math.sin(a) * RING), shape, stoneLook, facing);
        }
        // broken black stubs on the ash edge
        for (int i = 0; i < 6; i++) {
            double a = rnd.nextDouble() * Mth.TWO_PI;
            int x = (int) Math.round(Math.cos(a) * 10.8), z = (int) Math.round(Math.sin(a) * 10.8);
            Direction facing = Direction.from2DDataValue(rnd.nextInt(4));
            if (Math.hypot(x, z) <= BAND || brazier(x, z)) continue;
            ruin(w, x, z, new int[] {1, 2, 1, 3}[i % 4], 0, facing);
        }
        dress(w, group, rnd);
        // obelisks on the diagonals (wearing the group's crust), a leaning shard at each foot; braziers on the sides
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                BlockPos o = w.at(sx * OB, fy + 1, sz * OB);
                for (RitualObeliskBlock.Part part : RitualObeliskBlock.Part.values())
                    set(w, o.above(part.ordinal()), RitualBlocks.OBELISK.get().defaultBlockState().setValue(RitualObeliskBlock.PART, part)
                            .setValue(RitualObeliskBlock.LOOK, look));
                set(w, o.offset(sx, 0, 0), RitualBlocks.RUIN.get().defaultBlockState().setValue(RitualProps.Ruin.SHAPE, 3)
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.from2DDataValue((sx + sz + 2) / 2)));
            }
        for (int[] s : new int[][] {{7, 0}, {-7, 0}, {0, 7}, {0, -7}})
            set(w, w.at(s[0], fy + 1, s[1]), RitualBlocks.BRAZIER.get().defaultBlockState().setValue(RitualProps.GLOW, look));
        // the dais: a low step (Chebyshev 2) and a high one (1), rounded at the corners, every riser facing out
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                int c = Math.max(Math.abs(dx), Math.abs(dz));
                if (c == 0) continue;
                boolean corner = Math.abs(dx) == Math.abs(dz);
                var block = c == 1 ? corner ? RitualBlocks.DAIS_CORNER : RitualBlocks.DAIS : corner ? RitualBlocks.DAIS_STEP_CORNER : RitualBlocks.DAIS_STEP;
                // a corner piece is rounded toward its facing's clockwise side: south-east when it faces south
                Direction facing = corner ? (dx > 0 ? dz > 0 ? Direction.SOUTH : Direction.EAST : dz > 0 ? Direction.WEST : Direction.NORTH)
                        : dz == c ? Direction.SOUTH : dz == -c ? Direction.NORTH : dx == c ? Direction.EAST : Direction.WEST;
                set(w, altar.offset(dx, 0, dz), block.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing)
                        .setValue(RitualProps.GLOW, look));
            }
        set(w, altar, RitualBlocks.ALTAR.get().defaultBlockState().setValue(RitualProps.GLOW, look));
        if ((clip == null || clip.isInside(altar)) && level.getBlockEntity(altar) instanceof RitualAltarBlockEntity a) a.setup(ritualLevel, group);
        // by hand (a command): its map mark now; worldgen's slices are marked as their chunk loads (Landmarks)
        if (clip == null && level instanceof ServerLevel server && server.dimension() == net.minecraft.world.level.Level.OVERWORLD)
            com.mechanical.dashboard.Landmarks.ritualCircle(server, feet.getX(), feet.getZ(), ritualLevel, group.key());
        return altar;
    }

    /**
     * Past the band the circle frays: ash (and the land's own drift) in patches of 1-3 layers, thinning out to a reach that
     * wanders with the angle, so the outline is round and ragged; out past the edge, a fragment of the floor now and then.
     */
    private static void fray(Writer w, Ritual.Group group, BlockPos f, int dx, int dz, double d) {
        double a = Math.atan2(dz, dx), reach = EDGE + 1.5 + 0.8 * Math.sin(3 * a + 1.3) + 0.6 * Math.sin(7 * a + 0.4);
        if (d <= BAND - 0.5 || d >= reach) return;
        double fall = Math.min(1, (reach - d) / (reach - BAND + 0.5)); // 1 at the band, 0 at the reach
        float r = roll(f, 5);
        int top = w.top(dx, dz);
        if (top == NONE) return;
        if (d > EDGE && r < fall * 0.35) {
            int y = top - 1;
            if (y >= w.fy - 3) set(w, w.at(dx, y, dz), (roll(f, 6) < 0.6F ? RitualBlocks.ASH : RitualBlocks.STONE).get().defaultBlockState());
        }
        if (r >= 0.15 + fall * 0.75) return;
        int layers = Mth.clamp(1 + (int) (fall * 2.6 * roll(f, 7) + fall), 1, 3);
        BlockPos at = w.at(dx, top, dz);
        float pick = roll(f, 8);
        if (group == Ritual.Group.FOREST && pick < 0.35F) {
            set(w, at, Blocks.MOSS_CARPET.defaultBlockState());
            return;
        }
        RitualProps.Drift.Look look = RitualTints.drift(group);
        float share = group == Ritual.Group.COLD ? 0.6F : group == Ritual.Group.PLAINS ? 0.2F : 0.5F;
        if (look == null || pick >= share) look = d < EDGE && roll(f, 9) < 0.3F ? RitualProps.Drift.Look.SOOT : RitualProps.Drift.Look.ASH;
        set(w, at, RitualBlocks.DRIFT.get().defaultBlockState().setValue(RitualProps.Drift.LAYERS, layers).setValue(RitualProps.Drift.LOOK, look));
    }

    /** The biome group's relics on the rim and just past it: each group has one big thing that reads from far off. */
    private static void dress(Writer w, Ritual.Group group, RandomSource rnd) {
        double a0 = rnd.nextDouble() * Mth.TWO_PI; // where the group's big piece lies
        switch (group) {
            case COLD -> scatter(w, rnd, 0, 8, 10.7, 13.5); // ice shards
            case SAND -> { // a great beast half buried across the rim: a row of ribs arching in, its skull at the end
                double c = Math.cos(a0), s = Math.sin(a0), tx = -s, tz = c;
                for (int k = -2; k <= 2; k++) {
                    int x = (int) Math.round(c * 12.1 + tx * k * 1.2), z = (int) Math.round(s * 12.1 + tz * k * 1.2);
                    relic(w, x, z, 10, toward(-x, -z));
                }
                relic(w, (int) Math.round(c * 11.9 + tx * 3.6), (int) Math.round(s * 11.9 + tz * 3.6), 11, toward(tx, tz));
                scatter(w, rnd, 1, 4, 10.7, 13.5); // bones
                scatter(w, rnd, 2, 2, 11.5, 13.5); // sarcophagus lids
            }
            case FOREST -> { // blighted roots crawling in over the rim, fungus
                for (int k = 0; k < 6; k++) {
                    double a = a0 + k / 6.0 * Mth.TWO_PI + (rnd.nextDouble() - 0.5) * 0.6;
                    int x = (int) Math.round(Math.cos(a) * 11.1), z = (int) Math.round(Math.sin(a) * 11.1);
                    relic(w, x, z, 12, toward(-x, -z));
                }
                scatter(w, rnd, 3, 5, 10.3, 13);
                scatter(w, rnd, 4, 6, 10.7, 13.5);
            }
            case SWAMP -> { // drowned snags, black pools, reeds
                for (int k = 0; k < 3; k++) {
                    double a = a0 + k / 3.0 * Mth.TWO_PI;
                    relic(w, (int) Math.round(Math.cos(a) * 13.1), (int) Math.round(Math.sin(a) * 13.1), 14, Direction.from2DDataValue(rnd.nextInt(4)));
                }
                int[][] pool = {{0, 0}, {1, 0}, {0, 1}, {1, 1}, {-1, 0}};
                for (int k = 0; k < 4; k++) {
                    double a = a0 + (k + 0.5) / 4 * Mth.TWO_PI;
                    int cx = (int) Math.round(Math.cos(a) * 11.9), cz = (int) Math.round(Math.sin(a) * 11.9);
                    for (int i = 0; i < 3 + k % 3; i++) relic(w, cx + pool[i][0], cz + pool[i][1], 6, Direction.SOUTH);
                }
                scatter(w, rnd, 5, 10, 10.9, 13.8);
            }
            case MOUNTAIN -> { // slate spires broken out of the ground, slate shards, a fallen gargoyle or two
                for (int k = 0; k < 4; k++) {
                    double a = a0 + k / 4.0 * Mth.TWO_PI + (rnd.nextDouble() - 0.5) * 0.6;
                    relic(w, (int) Math.round(Math.cos(a) * 12.8), (int) Math.round(Math.sin(a) * 12.8), 13, Direction.from2DDataValue(rnd.nextInt(4)));
                }
                scatter(w, rnd, 7, 5, 10.7, 13.5);
                for (int k = 0; k < 2; k++) {
                    double a = a0 + (k + 0.5) * Math.PI;
                    int x = (int) Math.round(Math.cos(a) * 11.2), z = (int) Math.round(Math.sin(a) * 11.2);
                    relic(w, x, z, 8, toward(-x, -z));
                }
            }
            case PLAINS -> { // two barrows by the ring, their doors to the circle, on the ground in a notch of the mound; grave slabs
                for (double a : new double[] {a0, a0 + Math.PI * 0.9}) {
                    double cx = Math.cos(a) * 12.9, cz = Math.sin(a) * 12.9;
                    int doorX = (int) Math.round(Math.cos(a) * 10.8), doorZ = (int) Math.round(Math.sin(a) * 10.8);
                    for (int ox = -3; ox <= 3; ox++)
                        for (int oz = -3; oz <= 3; oz++) {
                            int x = (int) Math.round(cx) + ox, z = (int) Math.round(cz) + oz;
                            double d = Math.hypot(x, z), r = Math.hypot(ox, oz);
                            int h = r <= 1.5 ? 2 : r <= 2.6 ? 1 : 0; // a low dome: a 3x3 crown on a ring, never a lone column
                            if (d > R || d < EDGE + 0.1 || h < 1 || x == doorX && z == doorZ || !w.inside(x, z)) continue;
                            int y0 = w.top(x, z);
                            if (y0 == NONE) continue;
                            for (int y = 0; y < h; y++)
                                set(w, w.at(x, y0 + y, z), (y == h - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState());
                        }
                    relic(w, doorX, doorZ, 15, toward(-Math.cos(a), -Math.sin(a)));
                }
                scatter(w, rnd, 9, 6, 10.9, 13.5);
            }
        }
    }

    private static void scatter(Writer w, RandomSource rnd, int kind, int count, double r0, double r1) {
        for (int i = 0; i < count; i++) {
            double a = rnd.nextDouble() * Mth.TWO_PI, r = r0 + rnd.nextDouble() * (r1 - r0);
            relic(w, (int) Math.round(Math.cos(a) * r), (int) Math.round(Math.sin(a) * r), kind, Direction.from2DDataValue(rnd.nextInt(4)));
        }
    }

    private static void relic(Writer w, int x, int z, int kind, Direction facing) {
        if (Math.hypot(x, z) > R - 0.5 || brazier(x, z) || !w.inside(x, z) || w.top(x, z) == NONE) return;
        BlockPos at = w.at(x, w.top(x, z), z);
        if (taken(w.level.getBlockState(at)) || onAPillar(w, x, z, at.getY())) return;
        set(w, at, RitualBlocks.RELIC.get().defaultBlockState().setValue(RitualProps.Relic.KIND, kind)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
    }

    private static void ruin(Writer w, int x, int z, int shape, int look, Direction facing) {
        if (!w.inside(x, z) || w.top(x, z) == NONE) return;
        BlockPos at = w.at(x, w.top(x, z), z);
        if (taken(w.level.getBlockState(at))) return;
        set(w, at, RitualBlocks.RUIN.get().defaultBlockState().setValue(RitualProps.Ruin.SHAPE, shape).setValue(RitualProps.Ruin.LOOK, look)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
    }

    /** Ground at y in column (x, z) standing up over three or more of its neighbours: a relic there would sit on a post. */
    private static boolean onAPillar(Writer w, int x, int z, int y) {
        int lower = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int t = w.top(x + d.getStepX(), z + d.getStepZ());
            if (t != NONE && t < y) lower++;
        }
        return lower >= 3;
    }

    /**
     * Past the band: a column whose ground lies lower than all four of its neighbours' (a one-block pit left in the ash
     * edge or the eased ground round it) is filled to their level with the lowest neighbour's top block.
     */
    private static void fillPits(Writer w) {
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= BAND || d > R || !w.inside(dx, dz)) continue;
                int top = w.top(dx, dz), low = Integer.MAX_VALUE;
                Direction lowest = null;
                for (Direction dir : Direction.Plane.HORIZONTAL) {
                    int t = w.top(dx + dir.getStepX(), dz + dir.getStepZ());
                    // shortcut: a pit on a chunk seam is left (the next slice may not be drawn yet), fill it there too if seen
                    if (t == NONE || !w.inside(dx + dir.getStepX(), dz + dir.getStepZ())) low = Integer.MIN_VALUE;
                    else if (t < low) {
                        low = t;
                        lowest = dir;
                    }
                }
                if (top == NONE || lowest == null || low <= top) continue;
                BlockState ground = w.level.getBlockState(w.at(dx + lowest.getStepX(), low - 1, dz + lowest.getStepZ()));
                for (int y = top; y < low; y++) set(w, w.at(dx, y, dz), y == low - 1 ? ground : RitualBlocks.STONE.get().defaultBlockState());
            }
    }

    private static boolean taken(BlockState s) {
        return s.is(RitualBlocks.RUIN.get()) || s.is(RitualBlocks.RELIC.get()) || s.is(RitualBlocks.BRAZIER.get()) || s.is(RitualBlocks.OBELISK.get());
    }

    private static boolean brazier(int x, int z) {
        return Math.abs(x) == 7 && z == 0 || Math.abs(z) == 7 && x == 0;
    }

    /** The horizontal facing nearest to the direction (dx, dz). */
    private static Direction toward(double dx, double dz) {
        return Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    /** 0..1 from the position alone, so every chunk's slice agrees. */
    private static float roll(BlockPos pos, int salt) {
        return (Mth.getSeed(pos.getX(), pos.getY() + salt * 31, pos.getZ()) >>> 20 & 1023) / 1024F;
    }

    /** Where wave {@code i}'s monster comes out: on the open ash behind an obelisk, two blocks of room all round. */
    static BlockPos spawnPoint(BlockPos altar, int i) {
        int sx = (i & 1) == 0 ? 1 : -1, sz = (i & 2) == 0 ? 1 : -1;
        return altar.offset(sx * (OB + 2), 0, sz * (OB + 2));
    }

    private record Writer(LevelAccessor level, @Nullable BoundingBox clip, BlockPos feet, int fy) {
        BlockPos at(int dx, int y, int dz) {
            return new BlockPos(feet.getX() + dx, y, feet.getZ() + dz);
        }

        /** True if column (dx, dz) is this slice's to read and write. */
        boolean inside(int dx, int dz) {
            return clip == null || clip.isInside(feet.getX() + dx, clip.minY(), feet.getZ() + dz);
        }

        /**
         * Where something can stand in column (dx, dz): over the top solid ground near the floor's level (drifts, plants and
         * the circle's own dressing don't count), or {@link #NONE} if water lies over it (a stream by the circle).
         */
        int top(int dx, int dz) {
            for (int y = fy + 4; y >= fy - 5; y--) {
                BlockState s = level.getBlockState(at(dx, y, dz));
                if (!s.getFluidState().isEmpty()) return NONE;
                if (!s.isAir() && !s.canBeReplaced() && !s.is(RitualBlocks.DRIFT.get()) && !s.is(RitualBlocks.RUIN.get()) && !s.is(RitualBlocks.RELIC.get()))
                    return y + 1;
            }
            return fy + 1;
        }
    }

    private static void set(Writer w, BlockPos pos, BlockState state) {
        if (w.clip == null || w.clip.isInside(pos)) w.level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    private RitualCircle() {}
}
