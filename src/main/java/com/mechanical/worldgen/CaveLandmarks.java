package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mechanical.Caves;
import com.mechanical.RopeBridgeBlock;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.material.Fluids;

/**
 * Features that dress the landmark caves (scripts/gen_cave_landmarks.py carves them): {@link #HALL_LAKE} sinks a lake
 * into the lowest point of a tall cave floor (up to 3 deep, a shore of the cave's rock wherever the floor falls away, a
 * gravel and clay bed) and opens a spring in the ceiling above it, so a waterfall drops into it; {@link #POOL} sinks a
 * small clean pool the same way (the Limestone Caverns' travertine pools); {@link #ROPE_BRIDGE} spans a
 * 2-9 block gap over a deep drop (a chasm or ravine) with a Rope Bridge, sagging toward the middle, its ropes tied to
 * posts on both landings; where a wall has no ledge, a landing and a short passage on to the nearest cave are cut into it. Placement: scripts/gen_cave_content.py.
 */
final class CaveLandmarks extends StoneAgeFeature {
    enum Kind { HALL_LAKE, POOL, ROPE_BRIDGE }

    static final CaveLandmarks HALL_LAKE = new CaveLandmarks(Kind.HALL_LAKE), POOL = new CaveLandmarks(Kind.POOL), ROPE_BRIDGE = new CaveLandmarks(Kind.ROPE_BRIDGE);
    /** A hall: at least this much air over the floor. The lake: within LAKE_RADIUS of the origin, at least LAKE_MIN cells. */
    static final int HALL_HEIGHT = 14, LAKE_RADIUS = 13, LAKE_MIN = 24;
    /** POOL: a small clean pool (radius 2-4, 1-2 deep) in a cave biome's floor, rimmed with the floor's own block. */
    static final int POOL_MIN = 6;
    /** POOL: at least this share of the open floor in the bowl must be level. */
    static final double POOL_FLAT = 0.85;
    /** Rope bridges: gaps of MIN_GAP to MAX_GAP blocks, at least DROP deep. */
    static final int MIN_GAP = 2, MAX_GAP = 9, DROP = 10, TUNNEL = 9, ALCOVE = 3;

    private final Kind kind;
    private final MapCodec<CaveLandmarks> codec;

    private CaveLandmarks(Kind kind) {
        this.kind = kind;
        this.codec = MapCodec.unit(this);
    }

    @Override
    public MapCodec<CaveLandmarks> codec() {
        return codec;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        return switch (kind) {
            case HALL_LAKE -> lake(level, random, origin);
            case POOL -> pool(level, random, origin);
            case ROPE_BRIDGE -> bridge(level, random, origin);
        };
    }

    // ---------------------------------------------------------------- hall lake and waterfall
    static boolean lake(WorldGenLevel level, RandomSource random, BlockPos origin) {
        BlockPos f = CaveClutter.floor(level, origin, 16);
        if (f == null || headroom(level, f, HALL_HEIGHT) < HALL_HEIGHT) return false;
        // roll downhill to the lowest point near by
        for (int i = 0; i < 16; i++) {
            BlockPos low = f;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos n = CaveClutter.floor(level, f.relative(d), 3);
                if (n != null && n.getY() < low.getY() && Math.abs(n.getX() - origin.getX()) < LAKE_RADIUS && Math.abs(n.getZ() - origin.getZ()) < LAKE_RADIUS) low = n;
            }
            if (low == f) break;
            f = low;
        }
        Set<BlockPos> water = sink(level, random, f, origin, 4, 8, 3, true);
        if (water == null) return false;
        int w = f.getY() - 1;
        List<Set<BlockPos>> layers = List.of(water.stream().filter(p -> p.getY() == w).collect(java.util.stream.Collectors.toSet()));
        spring(level, random, layers);
        Decor.logPlaced("hall_lake", f);
        return true;
    }

    /** A small pool in the floor near origin, like the hall lake but small, shallow and without a gravel bed. */
    static boolean pool(WorldGenLevel level, RandomSource random, BlockPos origin) {
        BlockPos f = CaveClutter.floor(level, origin, 12);
        if (f == null || sink(level, random, f, origin, 2, 4, 2, false) == null) return false;
        Decor.logPlaced("cave_pool", f);
        return true;
    }

    /** The lake: a bowl sunk into the floor round f (air over the floor), up to 3 deep in the middle, its surface level
     * with the floor there; rock standing higher stays as islands and shore. The water cells, or null if too small. */
    static Set<BlockPos> sink(WorldGenLevel level, RandomSource random, BlockPos f, BlockPos origin, int rMin, int rMax, int maxDepth, boolean gravelBed) {
        int w = f.getY() - 1, rx = rMin + random.nextInt(rMax - rMin + 1), rz = rMin + random.nextInt(rMax - rMin + 1);
        BlockState rock = level.getBlockState(f.below());
        if (!rock.isSolidRender()) rock = Blocks.STONE.defaultBlockState();
        Set<BlockPos> water = new HashSet<>();
        int inside = 0;
        // a wobbly blob, not a speckled ellipse: the edge swells and dips smoothly round the bowl
        double a2 = 0.1 + random.nextDouble() * 0.15, p2 = random.nextDouble() * Math.PI * 2, a3 = random.nextDouble() * 0.15, p3 = random.nextDouble() * Math.PI * 2;
        for (int dx = -rx; dx <= rx; dx++) {
            for (int dz = -rz; dz <= rz; dz++) {
                double r = (double) dx * dx / (rx * rx) + (double) dz * dz / (rz * rz), t = Math.atan2(dz, dx);
                if (r > 1 + a2 * Math.sin(2 * t + p2) + a3 * Math.sin(3 * t + p3)) continue;
                BlockPos col = new BlockPos(f.getX() + dx, w, f.getZ() + dz);
                // open to the hall above, and floor at the lake's level (or, for a lake, a 1-block dip): no water walls over a drop-off
                if (!reach(origin, col) || !level.getBlockState(col.above()).isAir()) continue;
                inside++;
                if (!level.getBlockState(col).isSolidRender() && (!gravelBed || !level.getBlockState(col.below()).isSolidRender())) continue;
                int depth = Mth.clamp((int) Math.round((maxDepth + 0.2) * (1 - r)), 1, maxDepth);
                for (int y = 0; y < depth; y++) water.add(col.below(y));
            }
        }
        // a pool only goes on level floor: on a slope its cells at different heights made a striped mesh of water and rim
        if (water.size() < (gravelBed ? LAKE_MIN : POOL_MIN) || !gravelBed && water.stream().filter(p -> p.getY() == w).count() < inside * POOL_FLAT) return null;
        for (BlockPos p : water) set(level, p, Blocks.WATER.defaultBlockState());
        for (BlockPos p : water) {
            for (Direction d : Direction.Plane.HORIZONTAL) { // a shore wherever the floor dips away outside the bowl
                BlockPos n = p.relative(d);
                if (!water.contains(n) && !level.getBlockState(n).isSolidRender()) set(level, n, rock);
            }
            BlockPos bed = p.below();
            if (water.contains(bed)) continue;
            BlockState under = level.getBlockState(bed);
            if (!under.isSolidRender()) set(level, bed, rock);
            else if (gravelBed && under.is(BlockTags.BASE_STONE_OVERWORLD) && random.nextInt(5) < 3) set(level, bed, random.nextInt(3) > 0 ? Blocks.GRAVEL.defaultBlockState() : Blocks.CLAY.defaultBlockState());
        }
        return water;
    }

    /** The spring: a water source set into the ceiling over the lake's surface, held in rock on every side but its open
     * face, so it falls as a waterfall into the lake. */
    private static void spring(WorldGenLevel level, RandomSource random, List<Set<BlockPos>> layers) {
        // the spring: a water source set into the ceiling over the lake, held in rock on every side but its open face
        List<BlockPos> top = new ArrayList<>(layers.get(layers.size() - 1));
        for (int tries = 0; tries < 12 && !top.isEmpty(); tries++) {
            BlockPos p = top.get(random.nextInt(top.size()));
            int up = 1;
            while (up < 48 && level.getBlockState(p.above(up)).isAir()) up++;
            BlockPos spring = p.above(up);
            if (up < 8 || !level.getBlockState(spring).is(BlockTags.BASE_STONE_OVERWORLD) || !held(level, spring)) continue;
            set(level, spring, Blocks.WATER.defaultBlockState());
            level.scheduleTick(spring, Fluids.WATER, 0);
            break;
        }
    }

    private static boolean held(WorldGenLevel level, BlockPos p) {
        for (Direction d : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST})
            if (!level.getBlockState(p.relative(d)).isSolidRender()) return false;
        return true;
    }

    static int headroom(WorldGenLevel level, BlockPos p, int max) {
        int h = 0;
        while (h < max && level.getBlockState(p.above(h)).isAir()) h++;
        return h;
    }

    // ---------------------------------------------------------------- rope bridge
    /** Over a chasm: a spot in mid-air (a deep drop under it) between two walls MIN_GAP to MAX_GAP apart along x or z.
     * Each end lands on a ledge that is there, or on one cut 2 deep into the wall, from which a short passage is cut on
     * until it meets a cave (TUNNEL blocks at most); without a way on at both ends there is no bridge. */
    static boolean bridge(WorldGenLevel level, RandomSource random, BlockPos origin) {
        for (int tries = 0; tries < 12; tries++) {
            BlockPos p = origin.above(random.nextInt(17) - 8);
            if (!open(level, p) || drop(level, p) < DROP) {
                Decor.reject("rope_bridge:no_drop");
                continue;
            }
            List<Direction.Axis> axes = new ArrayList<>(List.of(Direction.Axis.X, Direction.Axis.Z));
            if (random.nextBoolean()) java.util.Collections.reverse(axes);
            for (Direction.Axis axis : axes) {
                Direction d = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
                int fwd = edge(level, p, d), back = edge(level, p, d.getOpposite());
                if (fwd < 0 || back < 0) {
                    Decor.reject("rope_bridge:too_wide");
                    continue;
                }
                int gap = fwd + back - 1;
                if (gap < MIN_GAP || gap > MAX_GAP) {
                    Decor.reject("rope_bridge:gap_size");
                    continue;
                }
                BlockPos start = p.relative(d, -back), end = p.relative(d, fwd); // the first blocks past the gap
                List<BlockPos> cut = new ArrayList<>(), heaps = new ArrayList<>();
                if (!landing(level, origin, start, d.getOpposite(), cut, heaps) || !landing(level, origin, end, d, cut, heaps)) {
                    Decor.reject("rope_bridge:no_landing");
                    continue;
                }
                for (BlockPos c : cut) set(level, c, AIR);
                build(level, start, d, gap + 1);
                for (BlockPos h : heaps) caveIn(level, random, h, d.getAxis());
                Decor.logPlaced("rope_bridge", start);
                return true;
            }
        }
        return false;
    }

    /** Air at p and the two blocks over it (room to walk). */
    private static boolean open(WorldGenLevel level, BlockPos p) {
        return level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir() && level.getBlockState(p.above(2)).isAir();
    }

    private static int drop(WorldGenLevel level, BlockPos p) {
        int n = 1;
        while (n <= DROP && level.getBlockState(p.below(n)).isAir()) n++;
        return n - 1;
    }

    /** Steps along d over the drop to the far side: the distance to the first block that is rock, or air with ground right
     * under it (the chasm's sloping wall too), or -1. */
    private static int edge(WorldGenLevel level, BlockPos p, Direction d) {
        for (int k = 1; k <= MAX_GAP + 1; k++) {
            BlockPos q = p.relative(d, k);
            if (!open(level, q) || drop(level, q) == 0) return k;
        }
        return -1;
    }

    /** The landing at e (the first block past the gap, heading out along d): a ledge already (standable, open ahead), or
     * cut: e and the block behind it opened 3 high on a solid floor, then a passage on along d until it reaches a cave. If
     * none is near, the passage stops ALCOVE deep in a heap of fallen rock (added to `heaps`): the way on caved in. */
    private static boolean landing(WorldGenLevel level, BlockPos origin, BlockPos e, Direction d, List<BlockPos> cut, List<BlockPos> heaps) {
        if (!reach(origin, e)) return false;
        if (standable(level, e) && open(level, e) && standable(level, e.relative(d))) return true;
        List<BlockPos> mine = new ArrayList<>();
        for (int k = 0; k <= TUNNEL; k++) {
            BlockPos q = e.relative(d, k);
            if (!reach(origin, q) || !level.getBlockState(q.below()).isSolidRender()) break;
            if (k >= 2 && open(level, q)) {
                cut.addAll(mine);
                return true; // through to a cave
            }
            boolean wet = false;
            for (int y = 0; y < (k < 2 ? 3 : 2); y++) {
                BlockState s = level.getBlockState(q.above(y));
                wet |= !s.getFluidState().isEmpty();
                if (!s.isAir()) mine.add(q.above(y));
            }
            if (wet) return false;
        }
        // no cave near: a short dead end, choked with rubble
        BlockPos end = e.relative(d, ALCOVE);
        if (!reach(origin, end)) return false;
        for (int k = 0; k <= ALCOVE; k++) {
            BlockPos q = e.relative(d, k);
            if (!level.getBlockState(q.below()).isSolidRender()) return false;
            for (int y = 0; y < 3; y++) if (!level.getBlockState(q.above(y)).isAir()) cut.add(q.above(y));
        }
        heaps.add(end);
        return true;
    }

    /** Within the 3x3 chunks a feature may write to round its origin's chunk. */
    static boolean reach(BlockPos origin, BlockPos p) {
        return Math.abs((p.getX() >> 4) - (origin.getX() >> 4)) <= 1 && Math.abs((p.getZ() >> 4) - (origin.getZ() >> 4)) <= 1;
    }

    /** Distance from ledge a to the far ledge along d over a deep gap, or -1 if there is none (the game test's simple case). */
    static int span(WorldGenLevel level, BlockPos a, Direction d) {
        for (int k = 1; k <= MAX_GAP + 1; k++) {
            BlockPos p = a.relative(d, k);
            for (int y = 0; y < 3; y++) if (!level.getBlockState(p.above(y)).isAir()) return -1; // a wall or low roof in the way
            if (level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) return k - 1 >= MIN_GAP && standable(level, p) ? k : -1;
            for (int y = 1; y <= DROP; y++) if (!level.getBlockState(p.below(y)).isAir()) return -1; // only a dip, not a drop
        }
        return -1;
    }

    /** Landings at 0 and k (posts on their outer edges), sagging deck between. */
    static void build(WorldGenLevel level, BlockPos a, Direction d, int k) {
        boolean positive = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        BlockState deck = Caves.ROPE_BRIDGE.get().defaultBlockState().setValue(RopeBridgeBlock.AXIS, d.getAxis());
        float droop = Math.min(1F, (k - 1) / 5F);
        for (int i = 0; i <= k; i++) {
            int end = i == 0 ? (positive ? 1 : 2) : i == k ? (positive ? 2 : 1) : 0;
            int sag = end != 0 ? 0 : Mth.clamp(Math.round(3 * droop * Mth.sin((float) Math.PI * i / k)), 0, 3);
            set(level, a.relative(d, i), deck.setValue(RopeBridgeBlock.SAG, sag).setValue(RopeBridgeBlock.END, end));
        }
    }

    /** Fallen rock filling the end of a cut passage: two high in the middle, loose rocks on the slope in front. */
    private static void caveIn(WorldGenLevel level, RandomSource random, BlockPos end, Direction.Axis axis) {
        BlockState rock = level.getBlockState(end.below());
        var loose = CaveClutter.loose(rock);
        for (int y = 0; y < 3; y++) set(level, end.above(y), y == 2 && random.nextBoolean() ? Blocks.GRAVEL.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState());
        Direction back = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
        for (Direction d : new Direction[] {back, back.getOpposite()}) {
            BlockPos front = end.relative(d);
            if (level.getBlockState(front).isAir() && !level.getBlockState(front).is(Caves.ROPE_BRIDGE.get())) {
                set(level, front, Blocks.GRAVEL.defaultBlockState());
                if (level.getBlockState(front.above()).isAir())
                    set(level, front.above(), loose.defaultBlockState().setValue(com.mechanical.RockBlock.SIZE, 1 + random.nextInt(3)));
            }
        }
    }

    private static boolean standable(WorldGenLevel level, BlockPos p) {
        return level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir() && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP);
    }
}
