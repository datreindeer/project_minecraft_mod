package com.mechanical.village;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;
import java.util.function.IntBinaryOperator;

import com.mechanical.capital.CapitalKit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Rotation;

/**
 * A walled town, medieval London style: crooked lanes round an uneven market square, and every plot along them filled
 * with houses standing wall to wall. Every town comes out different from its seed: its size, where its gates, square,
 * church and mayor's house stand, and the lanes, which wind the cheapest way over a noisy cost map from the gates to the
 * square and out to the wall, with alleys added until no spot is far from a lane.
 * Local coordinates: the main gate in the north wall (z = 0) at x = 0; the wall lines at x = xw and xe, and z = depth.
 * The town follows the land: level at the wall, rising and falling inside it no steeper than half a block per block, each
 * house on its own floor height with a stone foot where the ground falls away.
 */
public final class MedievalTown {
    /** How far outside the wall the land is shaped: a level band at the wall's foot, then a slope back to the land. */
    public static final int MARGIN = 26, BAND = 4, BLEND = 16;
    private static final int FREE = 0, STREET = 1, SQUARE = 2, TAKEN = 3, YARD = 4, FIELD = 5;
    /**
     * The sizes built from a drawn plan ({@link #plannedLayout}): the large town, the smaller town, and the farming village
     * that lies near a town and belongs to it (no wall, no mayor, fields inside its hedge).
     */
    public static final int PLANNED = 3, TOWN = 4, VILLAGE = 5;

    public static boolean planned(int size) {
        return size >= PLANNED;
    }

    /** How big a place of this size is, old or planned: 0 a village, 1 a town, 2 a large town (its watch, its workers). */
    public static int rank(int size) {
        return size == PLANNED ? 2 : size == TOWN ? 1 : size == VILLAGE ? 0 : Math.max(0, Math.min(2, size));
    }

    private static long mix(long s) {
        s = (s ^ s >>> 31) * 0xBF58476D1CE4E5B9L;
        s = (s ^ s >>> 29) * 0x94D049BB133111EBL;
        return s ^ s >>> 32;
    }

    /** Which of a size's drawn plans a seed gets, and whether it is built mirrored east to west. */
    static int variant(long seed, int size) {
        return planned(size) ? (int) (mix(seed) >>> 33 & 1) : 0;
    }

    static boolean mirrored(long seed) {
        return (mix(seed) >>> 40 & 1) == 1;
    }
    public static final int NONE = Integer.MIN_VALUE;
    private static final int NORTH = 0, SOUTH = 1, WEST = 2, EAST = 3;
    private static final String[] ROOFS = {"dark_oak", "dark_oak", "spruce", "spruce", "deepslate_tile", "deepslate_tile", "brick"};
    private static final String[] PLASTERS = {"calcite", "calcite", "calcite", "mushroom_stem", "mushroom_stem", "white_terracotta", "smooth_sandstone"};
    /** The desert's parapets and walls, and the savanna's daubs, drawn with the same odds as the temperate roofs and plasters. */
    private static final String[] DESERT_ROOFS = {"plain", "plain", "crenel", "stepped", "stepped", "plain", "crenel"};
    private static final String[] DESERT_WALLS = {"smooth_sandstone", "smooth_sandstone", "sandstone", "mechanical:adobe_bricks", "mud_bricks",
            "white_terracotta", "smooth_red_sandstone"};
    private static final String[] SAVANNA_WALLS = {"mechanical:wattle_and_daub", "mechanical:wattle_and_daub", "mechanical:wattle_and_daub", "packed_mud",
            "packed_mud", "white_terracotta", "mechanical:adobe_bricks"};

    /** The roof a house of this style gets for draw i (0..6). */
    static String roof(Medieval.Style style, int i) {
        return switch (style) {
            case DESERT -> DESERT_ROOFS[i];
            case SAVANNA -> Medieval.THATCH;
            default -> ROOFS[i];
        };
    }

    /** The wall finish a house of this style gets for draw i (0..6). */
    static String plaster(Medieval.Style style, int i) {
        return switch (style) {
            case DESERT -> DESERT_WALLS[i];
            case SAVANNA -> SAVANNA_WALLS[i];
            default -> PLASTERS[i];
        };
    }

    /** The wall lines, and inside them the cells a lane or house may use. */
    public final int xw, xe, depth;
    private final int X0, X1, Z0, Z1;
    /** Gates as {side, position along that wall}; the first is the main gate at north x = 0. */
    private final List<int[]> gates = new ArrayList<>();
    /** The market square: middle and radii. */
    private int sx, sz;
    private double rx, rz, wobble;
    /** Plots kept for the church and the mayor's house while the lanes are laid out: {anchor x, z, rotation, w, d}. */
    private int[] churchPlot, mayorPlot, innPlot;

    private final int[][] cells;
    /** Cells no lane may cross (kept plots, towers). */
    private final boolean[][] blocked;
    /** Walk height in half blocks over local y 0, wall line to wall line; and a house's floor (half blocks) on its plot. */
    private final int[][] h2, floor2;
    private final List<Runnable> buildings = new ArrayList<>();
    /** The open cell before each door, to check they can all be walked to from the gate. */
    private final List<int[]> doors = new ArrayList<>();
    private int[] innAt = {0, 0};
    /** The planned town: mirrored east to west or not, the cells a house may front, the mayor's spot, its trees. */
    private final boolean planned, mirror, village, dressed;
    private final int kind, variant;
    private boolean[][] fronts;
    /** Of the drawn plan (unmirrored): the streets paved as main streets, the graveyard, the watch's posts {x, z, yaw}, the market {fountain z, north row z, south row z}. */
    private final List<int[]> mains = new ArrayList<>();
    private int[] graves = {0, 0, -1, -1}, marketAt = {48, 41, 55};
    private int[][] watch = {};
    private BlockPos hall;
    private final List<int[]> trees = new ArrayList<>();
    /** The main lanes and the streets out to the wall (not the alleys): where the street lamps go. */
    private final List<List<int[]>> ways = new ArrayList<>();
    private final List<BlockPos> lamps = new ArrayList<>();
    private BlockPos store;
    private final Medieval m;
    private final BlockPos origin;
    private final Random random;
    private final long seed;
    /** The ground before the town: walk height (blocks over local y 0) at local x,z. */
    private final IntBinaryOperator terrain;
    private int square, lanes;
    int houses, landmarks;
    private final List<String> built = new ArrayList<>();

    private MedievalTown(BlockPos origin, long seed, int size, IntBinaryOperator terrain, Medieval.Style style) {
        m = new Medieval(style);
        this.origin = origin;
        // each spot of land is asked for once: the smoothing reads every cell's neighbours, and in worldgen every answer is a
        // noise sample (the plan would otherwise take half a million of them)
        java.util.Map<Long, Integer> known = new java.util.HashMap<>();
        this.terrain = (x, z) -> known.computeIfAbsent(((long) x << 32) ^ (z & 0xFFFFFFFFL), k -> terrain.applyAsInt(x, z));
        this.seed = seed;
        random = new Random(seed);
        int[] dims = dims(random, size);
        xw = dims[0];
        xe = dims[1];
        depth = dims[2];
        X0 = xw + 2;
        X1 = xe - 2;
        Z0 = 2;
        Z1 = depth - 2;
        cells = new int[X1 - X0 + 1][Z1 - Z0 + 1];
        blocked = new boolean[X1 - X0 + 1][Z1 - Z0 + 1];
        h2 = new int[xe - xw + 1][depth + 1];
        floor2 = new int[xe - xw + 1][depth + 1];
        for (int[] column : floor2) java.util.Arrays.fill(column, NONE);
        double[] square = square(random, size);
        rx = square[0];
        rz = square[1];
        wobble = square[2];
        gates.addAll(gates(random, seed, size, dims));
        planned = planned(size);
        kind = size;
        variant = variant(seed, size);
        mirror = planned && mirrored(seed);
        village = size == VILLAGE;
        dressed = planned && style == Medieval.Style.TEMPERATE; // the Capital's kit, paving and street set are the temperate town's
    }

    /** The square's half axes and the wobble of its edge: drawn between the walls and the gates. */
    private static double[] square(Random random, int size) {
        double rx = new double[] {8, 11, 14}[Math.max(0, Math.min(2, size))] + random.nextInt(3) - 1;
        double rz = rx * (0.65 + 0.1 * random.nextDouble());
        return new double[] {rx, rz, random.nextDouble() * Math.PI * 2};
    }

    private static List<int[]> gates(Random random, long seed, int size, int[] dims) {
        int xw = dims[0], xe = dims[1], depth = dims[2];
        List<int[]> out = new ArrayList<>();
        out.add(new int[] {NORTH, 0});
        if (planned(size)) { // the drawn plan's gates
            int side = mirrored(seed) ? WEST : EAST, v = variant(seed, size);
            if (size == PLANNED && v == 1) { // the cross street runs gate to gate
                out.add(new int[] {EAST, 60});
                out.add(new int[] {WEST, 60});
            } else if (size == VILLAGE && v == 1) out.add(new int[] {side, 46});
            else if (size == TOWN && v == 1) out.add(new int[] {side, 38});
            else {
                out.add(new int[] {SOUTH, 0});
                if (size == PLANNED) out.add(new int[] {side, 52});
            }
            return out;
        }
        if (size > 0 && random.nextInt(100) < 65) {
            int side = new int[] {SOUTH, SOUTH, WEST, EAST}[random.nextInt(4)];
            out.add(side == SOUTH ? new int[] {SOUTH, xw + 16 + random.nextInt(Math.max(1, xe - xw - 31))}
                    : new int[] {side, 18 + random.nextInt(Math.max(1, depth - 35))});
        }
        return out;
    }

    /**
     * Where a town of this seed and size gets its gates, without planning it (for the roads): {local x, local z, outward x,
     * outward z} of the middle of each gate in the wall line; the first is the main gate.
     */
    public static List<int[]> gateWays(long seed, int size) {
        Random random = new Random(seed);
        int[] dims = dims(random, size);
        square(random, size);
        List<int[]> out = new ArrayList<>();
        for (int[] g : gates(random, seed, size, dims))
            out.add(switch (g[0]) {
                case NORTH -> new int[] {g[1], 0, 0, -1};
                case SOUTH -> new int[] {g[1], dims[2], 0, 1};
                case WEST -> new int[] {dims[0], g[1], -1, 0};
                default -> new int[] {dims[1], g[1], 1, 0};
            });
        return out;
    }

    /** The wall lines {xw, xe, depth} a town of this seed and size gets: the first draws of its random. */
    public static int[] dims(long seed, int size) {
        return dims(new Random(seed), size);
    }

    private static int[] dims(Random random, int size) {
        if (size == PLANNED) return new int[] {-54, 54, 104};
        if (size == TOWN) return new int[] {-40, 40, 76};
        if (size == VILLAGE) return new int[] {-46, 46, 92};
        int[][] ranges = {{22, 27, 48, 56}, {32, 40, 64, 76}, {44, 52, 88, 100}}; // half width range, depth range
        int[] r = ranges[Math.max(0, Math.min(2, size))];
        int xw = -(r[0] + random.nextInt(r[1] - r[0] + 1)), xe = r[0] + random.nextInt(r[1] - r[0] + 1);
        return new int[] {xw, xe, r[2] + random.nextInt(r[3] - r[2] + 1)};
    }

    /** A town of {@code size} 0 (small), 1 or 2 (large), built for the climate {@code style}. */
    public static MedievalTown plan(BlockPos origin, long seed, int size, IntBinaryOperator terrain, Medieval.Style style) {
        return plan(origin, seed, size, terrain, style, Heraldry.DEFAULT);
    }

    /** The same, flying the town's own {@code arms} on its banners. */
    public static MedievalTown plan(BlockPos origin, long seed, int size, IntBinaryOperator terrain, Medieval.Style style, Heraldry arms) {
        MedievalTown t = new MedievalTown(origin, seed, size, terrain, style);
        t.m.arms = arms;
        if (t.dressed) { // level ground, the drawn plan, then rows of houses along its streets
            t.plannedLayout();
            t.plannedBuildings();
            t.rows();
        } else if (t.planned) { // the desert's and the savanna's: the same drawn streets, built with their own houses
            t.plannedLayout();
            t.church();
            t.mayor();
            if (!t.village) {
                t.landmark(true);
                t.placeStorehouse();
                t.landmark(false);
            }
            t.fill(2);
            t.fill(1);
        } else {
            t.layout();
            t.heights();
            t.church();
            t.mayor();
            t.landmark(true);
            t.placeStorehouse(); // before the smithy: the workers need it more, and a small town has room for one of them
            t.landmark(false);
            t.fill(2);
            t.fill(1); // corners and bends: a front that only half meets a lane will do
            t.fill(0); // the gaps left: any house whose front meets open ground at all
        }
        t.shape();
        t.buildings.forEach(Runnable::run);
        if (t.dressed) // the smithy's quenching tub is a trough here: a cauldron of water is a tanner's place of work to any villager passing
            t.m.blocks.replaceAll((p, s) -> s.is(Blocks.WATER_CAULDRON) ? com.mechanical.capital.CapitalFurniture.of("trough", Direction.NORTH, 0) : s);
        t.ground();
        if (t.village) t.green();
        else if (t.dressed) t.plannedMarket();
        else t.market();
        if (!t.village) {
            t.streetLamps();
            t.bell(); // after the lamps, so none lands in its frame
            t.walls();
        } else t.hedge();
        t.m.openDoorsteps();
        t.fillPits();
        return t;
    }

    /** Raises the floor of every pit {@link #pits} finds, until the townsfolk can step out of it again. */
    private void fillPits() {
        BlockState fill = (m.style == Medieval.Style.DESERT ? Blocks.SANDSTONE : Blocks.COBBLESTONE).defaultBlockState();
        for (int pass = 0; pass < 3; pass++) {
            List<BlockPos> pits = pits();
            if (pits.isEmpty()) return;
            pits.forEach(p -> m.blocks.put(p, fill));
        }
    }

    /**
     * Spots inside the walls a villager can drop into from the square's side but never walk back from (a church bay under a
     * higher terrace, a gap behind hay bales): strolling villagers piled up in them for good.
     */
    List<BlockPos> pits() {
        Map<BlockPos, List<BlockPos>> out = new HashMap<>(), in = new HashMap<>();
        for (int x = xw + 1; x < xe; x++)
            for (int z = 1; z < depth; z++)
                for (int y = surface(x, z) - 3; y <= surface(x, z) + 4; y++) {
                    BlockPos a = origin.offset(x, y, z);
                    double from = floor(a);
                    if (Double.isNaN(from)) continue;
                    for (Direction d : Direction.Plane.HORIZONTAL)
                        for (int dy = 1; dy >= -3; dy--) {
                            BlockPos b = a.relative(d).above(dy);
                            double rise = floor(b) - from;
                            if (!(rise <= 1.125 && rise >= -3) || rise > 0.6 && top(a.above(2)) > 0) continue;
                            boolean clear = true;
                            for (int up = b.getY() + 1; up <= a.getY() + 1; up++) clear &= top(b.atY(up)) == 0;
                            if (!clear) continue;
                            out.computeIfAbsent(a, k -> new ArrayList<>()).add(b);
                            in.computeIfAbsent(b, k -> new ArrayList<>()).add(a);
                        }
                }
        for (int[] c : squareCells()) {
            BlockPos start = origin.offset(c[0], squareY(), c[1]);
            if (Double.isNaN(floor(start)) || !out.containsKey(start)) continue;
            Set<BlockPos> pits = flood(out, start);
            Set<BlockPos> back = flood(in, start);
            if (back.size() < 100) continue; // a nook of the square, not the town
            pits.removeAll(back);
            pits.removeIf(p -> {
                int x = p.getX() - origin.getX(), z = p.getZ() - origin.getZ();
                // an upper floor at a stair's head is no pit: its ways on were never scanned (the scan stops four over the ground)
                return x <= xw || x >= xe || z <= 0 || z >= depth || p.getY() - origin.getY() > surface(x, z) + 4;
            });
            return List.copyOf(pits);
        }
        return List.of();
    }

    private static Set<BlockPos> flood(Map<BlockPos, List<BlockPos>> ways, BlockPos start) {
        Set<BlockPos> seen = new LinkedHashSet<>(List.of(start));
        Deque<BlockPos> open = new ArrayDeque<>(seen);
        while (!open.isEmpty()) for (BlockPos next : ways.getOrDefault(open.poll(), List.of())) if (seen.add(next)) open.add(next);
        return seen;
    }

    /** How high the block at p stands in the planned town (0 open, doors open); where it plans nothing, the land. */
    private double top(BlockPos p) {
        BlockState s = m.blocks.get(p);
        if (s == null) {
            int x = p.getX() - origin.getX(), z = p.getZ() - origin.getZ();
            return p.getY() - origin.getY() < Math.min(land(x, z), surface(x, z)) ? 1 : 0;
        }
        if (s.getBlock() instanceof DoorBlock) return 0;
        var shape = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
    }

    /** The height a villager stands at in cell p, NaN where it cannot. */
    private double floor(BlockPos p) {
        double here = top(p), below = top(p.below());
        if (here > 0.5 || top(p.above()) > 0) return Double.NaN;
        if (here > 0) return p.getY() + here;
        return below > 0.5 && below <= 1 ? p.getY() - 1 + below : Double.NaN;
    }

    public Medieval blocks() {
        return m;
    }

    /** Beds in the town: a home for one villager each. */
    public int beds() {
        return m.beds;
    }

    /**
     * The walk height (blocks over local y 0) the town leaves at local x,z, house floors included, out to the margin; NONE
     * outside it. Everything above it that the town does not build is cleared (trees, plants).
     */
    public int surface(int x, int z) {
        if (x < xw - MARGIN || x > xe + MARGIN || z < -MARGIN || z > depth + MARGIN) return NONE;
        if (x > xw && x < xe && z > 0 && z < depth) return base(x, z);
        return reworked(x, z) ? outside(x, z) : NONE;
    }

    /** True outside the wall where x,z lies: the town changes nothing there that it does not have to. */
    public boolean beyondWall(int x, int z) {
        return x <= xw || x >= xe || z <= 0 || z >= depth;
    }

    /** The ground before the town at local x,z (walk height over local y 0). */
    public int land(int x, int z) {
        return terrain.applyAsInt(x, z);
    }

    /** How far x,z lies outside the wall line, past a ragged edge: 0 or less on the level ground at the wall's foot. */
    private double pastFoot(int x, int z) {
        int dx = Math.max(Math.max(xw - x, x - xe), 0), dz = Math.max(Math.max(-z, z - depth), 0);
        return Math.hypot(dx, dz) - BAND - 3 * noise(2 * x + 501, 2 * z + 977);
    }

    /** Outside the wall: level ground at its foot, then an S-curve back into the land over BLEND blocks. */
    private int outside(int x, int z) {
        double w = Math.max(0, Math.min(1, pastFoot(x, z) / BLEND));
        return (int) Math.round(terrain.applyAsInt(x, z) * w * w * (3 - 2 * w));
    }

    /** Whether the town reshapes the ground outside its wall here (the foot always: the wall stands on it). */
    private boolean reworked(int x, int z) {
        return pastFoot(x, z) <= 0 || outside(x, z) != terrain.applyAsInt(x, z);
    }

    /** Open cells of the square (local x, z) at its height {@link #squareY}: where the townsfolk first stand. */
    public List<int[]> squareCells() {
        List<int[]> out = new ArrayList<>();
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) if (cells[x - X0][z - Z0] == SQUARE && inSquare(x, z)) out.add(new int[] {x, z});
        return out;
    }

    public int squareY() {
        return square / 2;
    }

    /** Where the guards keep watch (local x, walk height, z): just inside each gate, and the square. */
    public List<BlockPos> posts() {
        List<BlockPos> out = new ArrayList<>();
        for (int[] g : gates) {
            int[] c = inner(g);
            out.add(new BlockPos(c[0], Math.floorDiv(h(c[0], c[1]), 2), c[1]));
        }
        out.add(new BlockPos(sx, square / 2, sz));
        return out;
    }

    private int cell(int x, int z) {
        return x < X0 || x > X1 || z < Z0 || z > Z1 ? TAKEN : cells[x - X0][z - Z0];
    }

    private boolean open(int x, int z) {
        int c = cell(x, z);
        return c == STREET || c == SQUARE;
    }

    private boolean inside(int x, int z) {
        return x >= xw && x <= xe && z >= 0 && z <= depth;
    }

    private int h(int x, int z) {
        return inside(x, z) ? h2[x - xw][z] : 0;
    }

    private Medieval at(int x, int y, int z, Rotation r) {
        return m.at(origin.offset(x, y, z), r);
    }

    // ---- layout ----

    /** Along-wall and inward distance of x,z from a gate: {u, v}. */
    private int[] fromGate(int[] g, int x, int z) {
        return switch (g[0]) {
            case NORTH -> new int[] {x - g[1], z};
            case SOUTH -> new int[] {x - g[1], depth - z};
            case WEST -> new int[] {z - g[1], x - xw};
            default -> new int[] {z - g[1], xe - x};
        };
    }

    private boolean inSquare(int x, int z) {
        if (planned) return Math.abs(x - sx) <= rx && Math.abs(z - sz) <= rz;
        double dx = (x - sx) / rx, dz = (z - sz) / rz;
        return dx * dx + dz * dz <= 1 + 0.18 * Math.sin(Math.atan2(dz, dx) * 3 + wobble);
    }

    /** The rotation whose front (local -z) faces the given way. */
    private static Rotation facing(int side) {
        return switch (side) {
            case NORTH -> Rotation.NONE;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.CLOCKWISE_90;
        };
    }

    /**
     * A plot w x d whose front faces the square from the given side of it, the door column's front cell {@code gap} cells
     * beyond the square's edge; null if it does not fit inside the lane round the wall.
     */
    private int[] plotBySquare(int side, int w, int d, int door, int gap) {
        int ux = side == WEST ? -1 : side == EAST ? 1 : 0, uz = side == NORTH ? -1 : side == SOUTH ? 1 : 0;
        int reach = (int) Math.ceil(ux != 0 ? rx : rz) + gap;
        int fx = sx + ux * reach, fz = sz + uz * reach;
        // the building stands on the far side of its front cell, facing back toward the square
        Rotation r = facing(side == NORTH ? SOUTH : side == SOUTH ? NORTH : side == WEST ? EAST : WEST);
        BlockPos off = new BlockPos(door, 0, -1).rotate(r);
        int ax = fx - off.getX(), az = fz - off.getZ();
        for (int x = -1; x <= w; x++)
            for (int z = -1; z <= d; z++) {
                BlockPos c = turned(ax, az, r, x, z);
                if (c.getX() < X0 + 2 || c.getX() > X1 - 2 || c.getZ() < Z0 + 2 || c.getZ() > Z1 - 2) return null;
            }
        return new int[] {ax, az, r.ordinal(), w, d};
    }

    private void keep(int[] plot, boolean value) {
        Rotation r = Rotation.values()[plot[2]];
        for (int x = 0; x < plot[3]; x++)
            for (int z = 0; z < plot[4]; z++) {
                BlockPos c = turned(plot[0], plot[1], r, x, z);
                blocked[c.getX() - X0][c.getZ() - Z0] = value;
            }
    }

    private boolean overlaps(int[] a, int[] b) {
        Rotation ra = Rotation.values()[a[2]], rb = Rotation.values()[b[2]];
        BlockPos a0 = turned(a[0], a[1], ra, 0, 0), a1 = turned(a[0], a[1], ra, a[3] - 1, a[4] - 1);
        BlockPos b0 = turned(b[0], b[1], rb, 0, 0), b1 = turned(b[0], b[1], rb, b[3] - 1, b[4] - 1);
        return Math.min(a0.getX(), a1.getX()) - 2 <= Math.max(b0.getX(), b1.getX()) && Math.min(b0.getX(), b1.getX()) - 2 <= Math.max(a0.getX(), a1.getX())
                && Math.min(a0.getZ(), a1.getZ()) - 2 <= Math.max(b0.getZ(), b1.getZ()) && Math.min(b0.getZ(), b1.getZ()) - 2 <= Math.max(a0.getZ(), a1.getZ());
    }

    /** Smooth noise 0..1 over the cells, so the cheapest ways wander. */
    private double noise(int x, int z) {
        int s = 7, gx = Math.floorDiv(x, s), gz = Math.floorDiv(z, s);
        double fx = (x - gx * s) / (double) s, fz = (z - gz * s) / (double) s;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = lattice(gx, gz), b = lattice(gx + 1, gz), c = lattice(gx, gz + 1), d = lattice(gx + 1, gz + 1);
        return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
    }

    private double lattice(int x, int z) {
        long h = seed * 6364136223846793005L + x * 341873128712L + z * 132897987541L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h & 0xFFFF) / 65535.0;
    }

    /** The cheapest way over the cells from x,z to the first cell {@code goal} accepts, round the blocked ones; empty if none. */
    private List<int[]> route(int x, int z, java.util.function.BiPredicate<Integer, Integer> goal) {
        int nx = X1 - X0 + 1, nz = Z1 - Z0 + 1;
        double[][] cost = new double[nx][nz];
        int[][] from = new int[nx][nz];
        for (double[] c : cost) java.util.Arrays.fill(c, Double.MAX_VALUE);
        PriorityQueue<double[]> queue = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        cost[x - X0][z - Z0] = 0;
        from[x - X0][z - Z0] = -1;
        queue.add(new double[] {0, x, z});
        int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            double[] q = queue.poll();
            int cx = (int) q[1], cz = (int) q[2];
            if (q[0] > cost[cx - X0][cz - Z0]) continue;
            if (goal.test(cx, cz) && (cx != x || cz != z)) {
                List<int[]> way = new ArrayList<>();
                for (int at = (cx - X0) * nz + (cz - Z0); at >= 0; at = from[at / nz][at % nz]) way.add(new int[] {at / nz + X0, at % nz + Z0});
                return way;
            }
            for (int[] s : steps) {
                int ax = cx + s[0], az = cz + s[1];
                if (ax < X0 || ax > X1 || az < Z0 || az > Z1 || blocked[ax - X0][az - Z0]) continue;
                double c = q[0] + 1 + 4 * noise(ax, az);
                if (c < cost[ax - X0][az - Z0]) {
                    cost[ax - X0][az - Z0] = c;
                    from[ax - X0][az - Z0] = (cx - X0) * nz + (cz - Z0);
                    queue.add(new double[] {c, ax, az});
                }
            }
        }
        return List.of();
    }

    /** Paves a way as a lane {@code radius} wide each side of its line. */
    private void pave(List<int[]> way, double radius) {
        int r = (int) Math.ceil(radius);
        for (int[] p : way)
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    int x = p[0] + dx, z = p[1] + dz;
                    if (Math.hypot(dx, dz) > radius || x < X0 || x > X1 || z < Z0 || z > Z1 || blocked[x - X0][z - Z0]) continue;
                    if (cells[x - X0][z - Z0] == FREE) cells[x - X0][z - Z0] = STREET;
                }
        if (!way.isEmpty()) lanes++;
    }

    /** The open cell just inside a gate. */
    private int[] inner(int[] g) {
        return switch (g[0]) {
            case NORTH -> new int[] {g[1], Z0};
            case SOUTH -> new int[] {g[1], Z1};
            case WEST -> new int[] {X0, g[1]};
            default -> new int[] {X1, g[1]};
        };
    }

    private void layout() {
        // the square, the church on one side of it and the mayor on another: tried at random spots till all fit
        for (int attempt = 0; attempt < 400; attempt++) {
            sx = X0 + 12 + random.nextInt(Math.max(1, X1 - X0 - 23));
            sz = Z0 + 12 + random.nextInt(Math.max(1, Z1 - Z0 - 23));
            if (sx - rx < X0 + 4 || sx + rx > X1 - 4 || sz - rz < Z0 + 5 || sz + rz > Z1 - 4) continue;
            int cs = random.nextInt(4), ms = (cs + 1 + random.nextInt(3)) % 4;
            int[] church = plotBySquare(cs, 13, 19, 6, 3), mayor = plotBySquare(ms, 9, 9, 4, 1);
            if (church == null || mayor == null || overlaps(church, mayor)) continue;
            churchPlot = church;
            mayorPlot = mayor;
            for (int is = 0; is < 4 && innPlot == null; is++) { // the inn on a third side if there is room
                int[] inn = is == cs || is == ms ? null : plotBySquare(is, 9, 9, 4, 1);
                if (inn != null && !overlaps(inn, church) && !overlaps(inn, mayor)) innPlot = inn;
            }
            break;
        }
        edgeCells();
        // the open ground before the church and the mayor's door belongs to the square
        if (churchPlot != null) front(churchPlot, 3);
        if (mayorPlot != null) front(mayorPlot, 1);
        if (innPlot != null) front(innPlot, 2);
        for (int[] plot : new int[][] {churchPlot, mayorPlot, innPlot}) if (plot != null) keep(plot, true);
        // main lanes from each gate to the square, streets from the square out to the wall, then alleys into every deep block
        for (int[] g : gates) {
            int[] s = inner(g);
            List<int[]> way = route(s[0], s[1], (x, z) -> cells[x - X0][z - Z0] == SQUARE);
            pave(way, rx >= 11 ? 2.0 : 1.6);
            ways.add(way);
        }
        int streets = 2 + (int) (rx / 6);
        for (int i = 0; i < streets; i++) {
            int side = random.nextInt(4), along = random.nextInt(100);
            int x = side == WEST ? X0 : side == EAST ? X1 : X0 + 4 + along * (X1 - X0 - 8) / 100;
            int z = side == NORTH ? Z0 : side == SOUTH ? Z1 : Z0 + 4 + along * (Z1 - Z0 - 8) / 100;
            if (blocked[x - X0][z - Z0]) continue;
            List<int[]> way = route(x, z, (cx, cz) -> cells[cx - X0][cz - Z0] == SQUARE);
            pave(way, 1.6);
            ways.add(way);
        }
        for (int i = 0; i < 80; i++) {
            int[] far = farthest();
            if (far[2] <= 9) break;
            pave(route(far[0], far[1], (x, z) -> cells[x - X0][z - Z0] == STREET || cells[x - X0][z - Z0] == SQUARE), 1.2);
        }
        for (int[] plot : new int[][] {churchPlot, mayorPlot, innPlot}) if (plot != null) keep(plot, false);
    }

    /** The lane inside the wall, the square, and the ground the towers and gatehouses stand on. */
    private void edgeCells() {
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                int c = FREE;
                if (x <= X0 + 1 || x >= X1 - 1 || z <= Z0 + 1 || z >= Z1 - 1) c = STREET; // the lane inside the wall
                if (inSquare(x, z)) c = SQUARE;
                // room round the corner towers and the gatehouses, and a way round each
                double corner = Math.min(Math.min(Math.hypot(x - xw, z), Math.hypot(x - xe, z)), Math.min(Math.hypot(x - xw, depth - z), Math.hypot(x - xe, depth - z)));
                boolean tower = corner <= 6.8, round = corner <= 8.6;
                for (int[] g : gates) {
                    int[] uv = fromGate(g, x, z);
                    int u = Math.abs(uv[0]);
                    if (u >= 4 && u <= 11 && uv[1] <= 3) tower = true;
                    if (u >= 3 && u <= 12 && uv[1] <= 5) round = true;
                }
                if (round && c != SQUARE) c = STREET;
                if (tower) {
                    c = TAKEN;
                    blocked[x - X0][z - Z0] = true;
                }
                cells[x - X0][z - Z0] = c;
            }
    }

    /** Marks the rows before a kept plot's front as square, each column on until it meets the square itself. */
    private void front(int[] plot, int rows) {
        Rotation r = Rotation.values()[plot[2]];
        for (int x = -1; x <= plot[3]; x++)
            for (int z = -1; z >= -rows - 8; z--) {
                BlockPos c = turned(plot[0], plot[1], r, x, z);
                if (c.getX() < X0 || c.getX() > X1 || c.getZ() < Z0 || c.getZ() > Z1 || blocked[c.getX() - X0][c.getZ() - Z0]) break;
                if (z < -rows && inSquare(c.getX(), c.getZ())) break;
                cells[c.getX() - X0][c.getZ() - Z0] = SQUARE;
            }
    }

    /** The free cell farthest (by steps) from any open ground, round blocked cells: {x, z, steps}. */
    private int[] farthest() {
        int nx = X1 - X0 + 1, nz = Z1 - Z0 + 1;
        int[][] dist = new int[nx][nz];
        java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>();
        for (int x = 0; x < nx; x++)
            for (int z = 0; z < nz; z++) {
                boolean open = cells[x][z] == STREET || cells[x][z] == SQUARE;
                dist[x][z] = open ? 0 : Integer.MAX_VALUE;
                if (open) todo.add(new int[] {x, z});
            }
        int[] best = {0, 0, 0};
        while (!todo.isEmpty()) {
            int[] c = todo.poll();
            for (int[] s : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = c[0] + s[0], z = c[1] + s[1];
                if (x < 0 || z < 0 || x >= nx || z >= nz || blocked[x][z] || dist[x][z] != Integer.MAX_VALUE) continue;
                dist[x][z] = dist[c[0]][c[1]] + 1;
                if (dist[x][z] > best[2]) best = new int[] {x + X0, z + Z0, dist[x][z]};
                todo.add(new int[] {x, z});
            }
        }
        return best;
    }

    // ---- the ground ----

    /**
     * The town's ground: the land smoothed, held level near the wall (the wall stands on local y 0), the square flat, and no
     * step between neighbours over half a block.
     */
    private void heights() {
        int nx = xe - xw + 1, nz = depth + 1, r = 3;
        double[][] blur = new double[nx][nz];
        for (int x = 0; x < nx; x++)
            for (int z = 0; z < nz; z++) {
                double sum = 0;
                int n = 0;
                for (int dx = -r; dx <= r; dx++)
                    for (int dz = -r; dz <= r; dz++)
                        if (inside(x + xw + dx, z + dz)) {
                            sum += terrain.applyAsInt(x + xw + dx, z + dz);
                            n++;
                        }
                blur[x][z] = sum / n;
            }
        boolean[][] pinned = new boolean[nx][nz];
        for (int x = 0; x < nx; x++)
            for (int z = 0; z < nz; z++) {
                int edge = Math.min(Math.min(x, nx - 1 - x), Math.min(z, nz - 1 - z));
                double w = Math.max(0, Math.min(1, (edge - 6) / 8.0));
                h2[x][z] = (int) Math.round(2 * w * blur[x][z]);
                pinned[x][z] = edge <= 5;
            }
        square = 2 * Math.round(h2[sx - xw][sz] / 2f);
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++)
                if (cell(x, z) == SQUARE) {
                    h2[x - xw][z] = square;
                    pinned[x - xw][z] = true;
                }
        // no step over half a block: the highest such ground under the wish (each cell lowered to its neighbours + 1), but
        // never below the slopes falling away from the pinned cells, so they keep their heights. Both are exact two-pass sweeps.
        int[][] low = new int[nx][nz];
        for (int x = 0; x < nx; x++)
            for (int z = 0; z < nz; z++) low[x][z] = pinned[x][z] ? h2[x][z] : Integer.MIN_VALUE / 2;
        sweep(h2, true);
        sweep(low, false);
        for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) h2[x][z] = Math.max(h2[x][z], low[x][z]);
    }

    /** Lowers (or with {@code down} false raises) every cell to within 1 of its neighbours, by grid distance. */
    private static void sweep(int[][] a, boolean down) {
        int nx = a.length, nz = a[0].length, s = down ? 1 : -1;
        for (int x = 0; x < nx; x++)
            for (int z = 0; z < nz; z++) {
                if (x > 0) a[x][z] = down ? Math.min(a[x][z], a[x - 1][z] + s) : Math.max(a[x][z], a[x - 1][z] + s);
                if (z > 0) a[x][z] = down ? Math.min(a[x][z], a[x][z - 1] + s) : Math.max(a[x][z], a[x][z - 1] + s);
            }
        for (int x = nx - 1; x >= 0; x--)
            for (int z = nz - 1; z >= 0; z--) {
                if (x < nx - 1) a[x][z] = down ? Math.min(a[x][z], a[x + 1][z] + s) : Math.max(a[x][z], a[x + 1][z] + s);
                if (z < nz - 1) a[x][z] = down ? Math.min(a[x][z], a[x][z + 1] + s) : Math.max(a[x][z], a[x][z + 1] + s);
            }
    }

    // ---- plots ----

    /** The town cell under local x,z of a plot anchored at ax,az and turned by r. */
    private static BlockPos turned(int ax, int az, Rotation r, int x, int z) {
        return new BlockPos(x, 0, z).rotate(r).offset(ax, 0, az);
    }

    private boolean free(int ax, int az, Rotation r, int w, int d) {
        for (int x = 0; x < w; x++)
            for (int z = 0; z < d; z++) {
                BlockPos c = turned(ax, az, r, x, z);
                if (cell(c.getX(), c.getZ()) != FREE) return false;
            }
        return true;
    }

    /** Takes the plot and gives it its floor (blocks over local y 0). */
    private void take(int ax, int az, Rotation r, int w, int d, int floor) {
        for (int x = 0; x < w; x++)
            for (int z = 0; z < d; z++) {
                BlockPos c = turned(ax, az, r, x, z);
                cells[c.getX() - X0][c.getZ() - Z0] = TAKEN;
                floor2[c.getX() - xw][c.getZ()] = 2 * floor;
            }
    }

    /** How many of the plot's w columns have open ground right before the door side. */
    private int frontage(int ax, int az, Rotation r, int w) {
        int n = 0;
        for (int x = 0; x < w; x++) {
            BlockPos c = turned(ax, az, r, x, -1);
            if (open(c.getX(), c.getZ())) n++;
        }
        return n;
    }

    /** A door column (1..w-2) with open ground before it: the middle of a wide house if it can, else at random; -1 if none. */
    private int door(int ax, int az, Rotation r, int w) {
        List<Integer> ok = new ArrayList<>();
        for (int x = 1; x < w - 1; x++) {
            BlockPos c = turned(ax, az, r, x, -1);
            if (open(c.getX(), c.getZ())) ok.add(x);
        }
        if (ok.isEmpty()) return -1;
        return w >= 7 && ok.contains(w / 2) && random.nextInt(5) < 2 ? w / 2 : ok.get(random.nextInt(ok.size()));
    }

    /** The floor that puts the door at the lane's height before column x: level with it, or half a block up from a slab. */
    private int floorAt(int ax, int az, Rotation r, int x) {
        BlockPos c = turned(ax, az, r, x, -1);
        return Math.floorDiv(h(c.getX(), c.getZ()) + 1, 2);
    }

    /** The church on its kept plot, its tower looking onto the square. */
    private void church() {
        if (churchPlot == null) return;
        int ax = churchPlot[0], az = churchPlot[1];
        Rotation r = Rotation.values()[churchPlot[2]];
        int floor = floorAt(ax, az, r, 6);
        take(ax, az, r, 13, 19, floor);
        buildings.add(() -> at(ax, floor, az, r).church());
        BlockPos before = turned(ax, az, r, 6, -1);
        doors.add(new int[] {before.getX(), before.getZ()});
        landmarks++;
        built.add("church@" + before.getX() + "," + before.getZ());
    }

    /** The mayor's house on its kept plot, facing the square. */
    private void mayor() {
        if (mayorPlot == null) return;
        int ax = mayorPlot[0], az = mayorPlot[1];
        Rotation r = Rotation.values()[mayorPlot[2]];
        int floor = floorAt(ax, az, r, 4);
        take(ax, az, r, 9, 9, floor);
        buildings.add(() -> at(ax, floor, az, r).mayorHouse(9, 9));
        BlockPos before = turned(ax, az, r, 4, -1);
        doors.add(new int[] {before.getX(), before.getZ()});
        houses++;
        landmarks++;
        built.add("mayor@" + before.getX() + "," + before.getZ());
    }

    /**
     * The inn ({@code inn}), whose whole front looks onto the square, or the smithy, out on a lane: 9 x 9 plots, the first
     * that fits.
     */
    private void landmark(boolean inn) {
        int w = 9, d = 9;
        if (inn && innPlot != null) {
            int ax = innPlot[0], az = innPlot[1];
            Rotation r = Rotation.values()[innPlot[2]];
            int floor = floorAt(ax, az, r, 4);
            take(ax, az, r, w, d, floor);
            BlockPos before = turned(ax, az, r, 4, -1);
            doors.add(new int[] {before.getX(), before.getZ()});
            innAt = new int[] {ax, az};
            buildings.add(() -> at(ax, floor, az, r).inn());
            houses++;
            landmarks++;
            built.add("inn@" + before.getX() + "," + before.getZ());
            return;
        }
        for (int z = Z0; z <= Z1; z++)
            for (int x = X0; x <= X1; x++)
                for (Rotation r : Rotation.values()) {
                    if (!free(x, z, r, w, d)) continue;
                    int front = 0; // all of it, or all but a corner
                    for (int c = 0; c < w; c++) {
                        BlockPos p = turned(x, z, r, c, -1);
                        if (inn ? cell(p.getX(), p.getZ()) == SQUARE : open(p.getX(), p.getZ())) front++;
                    }
                    int door = inn ? 4 : 6; // the smithy's door is at the back of its open forge
                    BlockPos before = turned(x, z, r, door, -1);
                    // the inn: most of its front on the square, its door onto it
                    if (inn ? front < 6 || cell(before.getX(), before.getZ()) != SQUARE : front < w - 1 || !open(before.getX(), before.getZ())) continue;
                    int floor = floorAt(x, z, r, 4);
                    take(x, z, r, w, d, floor);
                    doors.add(new int[] {before.getX(), before.getZ()});
                    if (inn) innAt = new int[] {x, z};
                    int ax = x, az = z;
                    buildings.add(() -> {
                        Medieval at = at(ax, floor, az, r);
                        if (inn) at.inn();
                        else at.smithy();
                    });
                    houses++;
                    landmarks++;
                    built.add((inn ? "inn@" : "smithy@") + before.getX() + "," + before.getZ());
                    return;
                }
    }

    /**
     * The storehouse: a 9 x 9 plot whose double doors (columns 4 and 5) open onto a lane, the one nearest a gate. Its spot
     * inside the doors is kept for {@link #storehouse()}.
     */
    private void placeStorehouse() {
        int w = 9, d = 9, best = Integer.MAX_VALUE;
        int[] at = null;
        for (int need = w - 1; at == null && need >= 2; need -= 3) // a whole front on a lane if any; in a crowded small town, just the doors'
            for (int z = Z0; z <= Z1; z++)
            for (int x = X0; x <= X1; x++)
                for (Rotation r : Rotation.values()) {
                    if (!free(x, z, r, w, d) || frontage(x, z, r, w) < need) continue;
                    BlockPos a = turned(x, z, r, 4, -1), b = turned(x, z, r, 5, -1);
                    if (!open(a.getX(), a.getZ()) || !open(b.getX(), b.getZ()) || h(a.getX(), a.getZ()) != h(b.getX(), b.getZ())) continue;
                    for (int[] g : gates) {
                        int[] c = inner(g);
                        int dist = Math.abs(a.getX() - c[0]) + Math.abs(a.getZ() - c[1]);
                        if (dist < best) {
                            best = dist;
                            at = new int[] {x, z, r.ordinal()};
                        }
                    }
                }
        if (at == null) return;
        int ax = at[0], az = at[1];
        Rotation r = Rotation.values()[at[2]];
        int floor = floorAt(ax, az, r, 4);
        take(ax, az, r, w, d, floor);
        for (int c : new int[] {4, 5}) {
            BlockPos before = turned(ax, az, r, c, -1);
            doors.add(new int[] {before.getX(), before.getZ()});
        }
        BlockPos inside = turned(ax, az, r, 4, 1);
        store = new BlockPos(inside.getX(), floor, inside.getZ());
        buildings.add(() -> at(ax, floor, az, r).storehouse());
        landmarks++;
        built.add("storehouse@" + store.getX() + "," + store.getZ());
    }

    /**
     * The storehouse's spot (local x, floor, z) on the floor just inside its doors: all its chests and barrels lie within 3
     * blocks of it across and -1..+2 up. Null if no plot was found.
     */
    /** The stretches of wall walk a crossbowman paces: {from, to}, local. */
    private final List<BlockPos[]> wallRoutes = new ArrayList<>();

    public List<BlockPos[]> wallRoutes() {
        return wallRoutes;
    }

    /** A sentry's spot (local) and the way he faces (yaw): out through his gate. */
    public record Sentry(BlockPos pos, float yaw) {}

    /** Two sentries at every gate, one each side of the way through the arch, at its outer end, facing out. */
    public List<Sentry> sentries() {
        List<Sentry> out = new ArrayList<>();
        if (village) return out; // its watch is the town's
        for (int[] g : gates) {
            BlockPos base = switch (g[0]) {
                case NORTH -> new BlockPos(g[1], 0, 0);
                case SOUTH -> new BlockPos(g[1], 0, depth);
                case WEST -> new BlockPos(xw, 0, g[1]);
                default -> new BlockPos(xe, 0, g[1]);
            };
            Rotation r = switch (g[0]) {
                case NORTH -> Rotation.NONE;
                case SOUTH -> Rotation.CLOCKWISE_180;
                case WEST -> Rotation.COUNTERCLOCKWISE_90;
                default -> Rotation.CLOCKWISE_90;
            };
            float yaw = switch (g[0]) {
                case NORTH -> 180;
                case SOUTH -> 0;
                case WEST -> 90;
                default -> -90;
            };
            for (int x : new int[] {-2, 2}) out.add(new Sentry(new BlockPos(x, 0, -2).rotate(r).offset(base), yaw));
        }
        // the watch inside the town: before the Town Hall and where the streets meet the square
        for (int[] p : watch) out.add(new Sentry(new BlockPos(mx(p[0]), 0, p[1]), mirror && p[2] != 180 ? -p[2] : p[2]));
        return out;
    }

    /** Inside the mayor's hall, by its door (local x, floor, z), or null where the town has none. */
    public BlockPos mayorHall() {
        if (hall != null) return hall;
        if (mayorPlot == null) return null;
        BlockPos c = turned(mayorPlot[0], mayorPlot[1], Rotation.values()[mayorPlot[2]], 4, 2);
        return new BlockPos(c.getX(), Math.floorDiv(floor2[c.getX() - xw][c.getZ()], 2), c.getZ());
    }

    public BlockPos storehouse() {
        return store;
    }

    /** The lanterns of the town's street lamps (local positions of the lantern blocks), square and gates included. */
    public List<BlockPos> lamps() {
        return lamps;
    }

    /** About sixteen points spread over the lanes and the square (local x, walk height, z): a sweeper's round. */
    public List<BlockPos> beat() {
        List<int[]> open = new ArrayList<>();
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) if (open(x, z)) open.add(new int[] {x, z});
        List<int[]> picked = new ArrayList<>();
        picked.add(inner(gates.getFirst()));
        while (picked.size() < 16 && !open.isEmpty()) { // each next the open cell farthest from all picked so far
            int[] far = null;
            double most = -1;
            for (int[] c : open) {
                double near = Double.MAX_VALUE;
                for (int[] q : picked) near = Math.min(near, Math.hypot(c[0] - q[0], c[1] - q[1]));
                if (near > most) {
                    most = near;
                    far = c;
                }
            }
            picked.add(far);
        }
        List<BlockPos> out = new ArrayList<>();
        for (int[] c : picked) out.add(new BlockPos(c[0], Math.floorDiv(h(c[0], c[1]), 2), c[1]));
        return out;
    }

    /** A spot on the road six blocks outside the main gate (local x, walk height, z). */
    public BlockPos outsideGate() {
        return new BlockPos(0, outside(0, -6), -6);
    }

    /**
     * Lamp posts beside each gate and every dozen steps or so along the main lanes and streets, on a level cell at the lane's
     * edge (a house, yard or wall behind it), never before a door, at least eight apart.
     */
    private void streetLamps() {
        java.util.Set<Long> nearDoor = new java.util.HashSet<>();
        for (int[] d : doors) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) nearDoor.add(BlockPos.asLong(d[0] + dx, 0, d[1] + dz));
        List<int[]> spots = new ArrayList<>();
        for (int[] g : gates)
            for (int u : new int[] {-3, 3}) {
                int x = switch (g[0]) { case NORTH, SOUTH -> g[1] + u; case WEST -> xw + 4; default -> xe - 4; };
                int z = switch (g[0]) { case NORTH -> 4; case SOUTH -> depth - 4; default -> g[1] + u; };
                spots.add(new int[] {x, z});
            }
        for (int[] c : spots) lamp(c[0], c[1], nearDoor);
        for (List<int[]> way : ways) // along each way, the first good edge cell once ten steps have passed since the last lamp
            for (int i = 0, since = 6; i < way.size(); i++, since++) {
                if (since < 10) continue;
                search:
                for (int reach = 1; reach <= 3; reach++)
                    for (int[] s : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        int x = way.get(i)[0] + s[0] * reach, z = way.get(i)[1] + s[1] * reach;
                        if (cell(x, z) == STREET && !open(x + s[0], z + s[1]) && lamp(x, z, nearDoor)) {
                            since = 0;
                            break search;
                        }
                    }
            }
    }

    /** A lamp post on x,z if it is open, level, clear of doors and eight from the next lamp. */
    private boolean lamp(int x, int z, java.util.Set<Long> nearDoor) {
        int g = h(x, z);
        if (!open(x, z) || g % 2 != 0 || nearDoor.contains(BlockPos.asLong(x, 0, z))) return false;
        for (BlockPos l : lamps) if (Math.hypot(l.getX() - x, l.getZ() - z) < 8) return false;
        at(x, g / 2, z, Rotation.NONE).lampPost();
        lamps.add(new BlockPos(x, g / 2 + 3, z));
        return true;
    }

    /** Plots every free spot facing a lane. Scanning cell by cell makes each house land against the one before. */
    private void fill(int slack) {
        int[][] sizes = {{7, 9}, {7, 7}, {5, 9}, {5, 7}, {9, 7}, {5, 6}, {5, 5}, {4, 7}, {4, 5}};
        Rotation[] turns = Rotation.values();
        for (int z = Z0; z <= Z1; z++)
            for (int x = X0; x <= X1; x++)
                for (Rotation r : turns) {
                    if (village && houses >= 9) return; // a village is a handful of farms
                    int first = random.nextInt(4); // so the widths along a lane vary
                    for (int i = 0; i < sizes.length; i++) {
                        int[] size = sizes[i < 4 ? (first + i) % 4 : i];
                        int w = size[0], d = size[1];
                        if (!free(x, z, r, w, d)) continue;
                        int front = frontage(x, z, r, w);
                        if (planned) { // on a drawn plan houses front its streets, not the lane under the wall, so the blocks keep their yards
                            front = 0;
                            for (int c = 0; c < w; c++) {
                                BlockPos p = turned(x, z, r, c, -1);
                                if (open(p.getX(), p.getZ()) && fronts[p.getX() - X0][p.getZ() - Z0]) front++;
                            }
                        }
                        if (front < (slack == 2 ? w - 1 : slack == 1 ? (w + 1) / 2 : 1)) continue;
                        int door = door(x, z, r, w);
                        if (door < 0) continue; // its only open ground is at a corner: no door can open onto it
                        int floor = floorAt(x, z, r, door);
                        boolean[] flush = new boolean[w]; // where the lane runs level with the floor, a plinth can stand on it
                        for (int c = 0; c < w; c++) {
                            BlockPos p = turned(x, z, r, c, -1);
                            flush[c] = open(p.getX(), p.getZ()) && h(p.getX(), p.getZ()) == 2 * floor;
                        }
                        take(x, z, r, w, d, floor);
                        BlockPos before = turned(x, z, r, door, -1);
                        doors.add(new int[] {before.getX(), before.getZ()});
                        boolean steep = random.nextInt(3) > 0;
                        var house = new Medieval.House(w, d, w >= 7 && random.nextInt(3) == 0 || random.nextInt(5) == 0 ? 2 : 1,
                                random.nextInt(3), random.nextInt(4) == 0, steep, random.nextInt(10) < 3,
                                roof(m.style, random.nextInt(ROOFS.length)), plaster(m.style, random.nextInt(PLASTERS.length)));
                        // lean out only over open lane, never into a neighbour round the corner (the roof reaches one further)
                        boolean jetty = front == w;
                        int seed = random.nextInt(100000), ax = x, az = z;
                        buildings.add(() -> at(ax, floor, az, r).house(house, jetty, seed, door, flush));
                        houses++;
                        break;
                    }
                }
    }

    /**
     * Earthworks inside the wall: land above a cell's height dug away, below it filled; under houses with masonry, so a
     * house that stands higher than the lane beside it shows a stone foot.
     */
    private void shape() {
        // outside the wall: level at its foot, sloping back to the land; under the wall a stone footing down to the ground
        for (int x = xw - MARGIN; x <= xe + MARGIN; x++)
            for (int z = -MARGIN; z <= depth + MARGIN; z++) {
                if (x > xw && x < xe && z > 0 && z < depth || !reworked(x, z)) continue;
                int t = outside(x, z), old = terrain.applyAsInt(x, z);
                boolean wall = !village && Math.max(Math.max(xw - x, x - xe), Math.max(-z, z - depth)) <= 5;
                Medieval at = at(x, 0, z, Rotation.NONE);
                for (int y = t; y < old; y++) at.block(0, y, 0, "air");
                for (int y = Math.min(old, t - 1); y < t; y++) {
                    if (wall && y < t - 1) at.masonry(0, y, 0);
                    else at.block(0, y, 0, y == t - 1 ? "grass_block" : "dirt");
                }
            }
        for (int x = xw + 1; x < xe; x++)
            for (int z = 1; z < depth; z++) {
                boolean house = floor2[x - xw][z] != NONE;
                int base = base(x, z), old = terrain.applyAsInt(x, z);
                int low = Math.min(Math.min(base(x - 1, z), base(x + 1, z)), Math.min(base(x, z - 1), base(x, z + 1)));
                Medieval at = at(x, 0, z, Rotation.NONE);
                // shortcut: digs only to the old ground's height, so trees stay; clear the plot when building on real land
                for (int y = base; y < old; y++) at.block(0, y, 0, "air");
                // filled up, and wherever a lower neighbour would bare the old earth in the side: stone
                for (int y = Math.min(old, low); y <= base - 2; y++) {
                    if (house || y >= base - 3 || y >= low - 1) at.masonry(0, y, 0);
                    else at.block(0, y, 0, "dirt");
                }
            }
    }

    /** The block a cell's ground (or a house's floor) stands on top of, plus one. */
    private int base(int x, int z) {
        int f = inside(x, z) ? floor2[x - xw][z] : NONE;
        return Math.floorDiv(f != NONE ? f : h(x, z), 2);
    }

    /** Paving everywhere, half steps as slabs; what no house took becomes yards, with clutter against the walls. */
    private void ground() {
        for (int x = xw + 1; x < xe; x++)
            for (int z = 1; z < depth; z++) {
                int c = cell(x, z);
                if (c == TAKEN && floor2[x - xw][z] != NONE) continue;
                if (village) {
                    villageGround(x, z, c);
                    continue;
                }
                if (dressed && (c == FREE || c == YARD)) {
                    yard(x, z);
                    continue;
                }
                if (dressed) { // the Capital's paving: flagstones on the square inside a cobbled band, fan setts on the two main streets
                    boolean band = c == SQUARE && (cell(x - 1, z) != SQUARE || cell(x + 1, z) != SQUARE || cell(x, z - 1) != SQUARE || cell(x, z + 1) != SQUARE)
                            && !(cell(x - 1, z) == TAKEN || cell(x + 1, z) == TAKEN || cell(x, z - 1) == TAKEN || cell(x, z + 1) == TAKEN);
                    boolean main = false;
                    for (int[] r : mains) main |= mx(x) >= r[0] && mx(x) <= r[2] && z >= r[1] && z <= r[3];
                    boolean edge = !open(x - 1, z) || !open(x + 1, z) || !open(x, z - 1) || !open(x, z + 1);
                    double n = lattice(x * 3 + 11, z * 5 + 7);
                    at(x, 0, z, Rotation.NONE).capitalPaving(c == SQUARE && !band ? 2 : main && c != SQUARE ? 0 : 1, edge && n < 0.6 ? 2 : n > 0.72 ? 1 : 0);
                    continue;
                }
                int g = h(x, z);
                Medieval at = at(x, Math.floorDiv(g, 2), z, Rotation.NONE);
                if (g % 2 != 0) at.halfPaving(c == SQUARE);
                else {
                    boolean edge = h(x - 1, z) < g || h(x + 1, z) < g || h(x, z - 1) < g || h(x, z + 1) < g;
                    at.paving(c == SQUARE, edge);
                    if (c == FREE && random.nextInt(7) == 0) {
                        int thing = random.nextInt(6);
                        if (!byDoor(x, z)) at.yardThing(thing);
                    }
                }
            }
        // the gateways' own floor, 5 wide through the wall: the road beyond it is the road network's (worldgen/Trails)
        for (int[] g : gates)
            for (int v = 0; v <= 2; v++)
                for (int u = -2; u <= 2; u++) {
                    int x = g[0] == WEST ? xw - v : g[0] == EAST ? xe + v : g[1] + u;
                    int z = g[0] == NORTH ? -v : g[0] == SOUTH ? depth + v : g[1] + u;
                    if (village) at(x, outside(x, z), z, Rotation.NONE).block(0, -1, 0, "mechanical:trodden_earth");
                    else at(x, outside(x, z), z, Rotation.NONE).paving(false);
                }
    }

    /** Within two of the ground before a door: a log or barrel there, under the hood, catches whoever comes out. */
    private boolean byDoor(int x, int z) {
        return doors.stream().anyMatch(d -> Math.abs(d[0] - x) <= 2 && Math.abs(d[1] - z) <= 2);
    }

    private void market() {
        int y = square / 2;
        double kx = rx / 14, kz = rz / 10;
        at(sx, y, sz, Rotation.NONE).well();
        String[] colours = {"red", "blue", "yellow", "green"};
        int[][] stalls = {{-8, -4}, {4, -4}, {-8, 3}, {5, 3}};
        for (int i = 0; i < (rx >= 11 ? 4 : 2); i++) // a small square has room for two
            at(sx + (int) Math.round(stalls[i][0] * kx), y, sz + (int) Math.round(stalls[i][1] * kz), Rotation.NONE).stall(colours[i], i);
        for (int[] lamp : new int[][] {{-10, 0}, {10, 0}, {0, -6}, {0, 6}}) {
            int lx = sx + (int) Math.round(lamp[0] * kx), lz = sz + (int) Math.round(lamp[1] * kz);
            at(lx, y, lz, Rotation.NONE).lampPost();
            lamps.add(new BlockPos(lx, y + 3, lz));
        }
    }

    /** The bell frame on the square, as near the well as there is clear ground round it. */
    private void bell() {
        int y = square / 2;
        List<int[]> spots = squareCells();
        spots.sort(java.util.Comparator.comparingInt(c -> (c[0] - sx) * (c[0] - sx) + (c[1] - sz) * (c[1] - sz)));
        for (int[] c : spots) {
            boolean clear = true;
            for (int dx = -2; dx <= 2 && clear; dx++)
                for (int dz = -2; dz <= 2 && clear; dz++) {
                    clear = open(c[0] + dx, c[1] + dz) && h(c[0] + dx, c[1] + dz) == square;
                    for (int dy = 0; dy <= 4 && clear; dy++) clear = !m.blocks.containsKey(origin.offset(c[0] + dx, y + dy, c[1] + dz));
                }
            if (!clear) continue;
            at(c[0], y, c[1], Rotation.NONE).bellPost();
            return;
        }
    }

    /** The wall round all four sides, broken by the gates, with a round tower on each corner. */
    private void walls() {
        for (int side = 0; side < 4; side++) {
            boolean alongX = side == NORTH || side == SOUTH;
            int lo = (alongX ? xw : 0) + 4, hi = (alongX ? xe : depth) - 4;
            List<int[]> gaps = new ArrayList<>();
            for (int[] g : gates) if (g[0] == side) gaps.add(new int[] {g[1] - 10, g[1] + 10});
            gaps.sort((a, b) -> a[0] - b[0]);
            int a = lo;
            for (int[] gap : gaps) {
                segment(side, a, gap[0] - 1);
                a = gap[1] + 1;
            }
            segment(side, a, hi);
        }
        for (int[] g : gates)
            switch (g[0]) {
                case NORTH -> at(g[1], 0, 0, Rotation.NONE).gatehouse("red");
                case SOUTH -> at(g[1], 0, depth, Rotation.CLOCKWISE_180).gatehouse("red");
                case WEST -> at(xw, 0, g[1], Rotation.COUNTERCLOCKWISE_90).gatehouse("red");
                default -> at(xe, 0, g[1], Rotation.CLOCKWISE_90).gatehouse("red");
            }
        for (int x : new int[] {xw, xe}) for (int z : new int[] {0, depth}) at(x, 0, z, Rotation.NONE).tower(4.4, 12, "red");
    }

    /** A stretch of wall on one side, from a to b along it. */
    private void segment(int side, int a, int b) {
        if (b < a) return;
        int n = b - a + 1;
        if (n >= 8) { // a crossbowman paces this stretch of the wall walk (on top of the wall, y 7, by the parapet so he sees out)
            BlockPos from = switch (side) {
                case NORTH -> new BlockPos(a + 1, 7, -1);
                case SOUTH -> new BlockPos(a + 1, 7, depth + 1);
                case WEST -> new BlockPos(xw - 1, 7, a + 1);
                default -> new BlockPos(xe + 1, 7, a + 1);
            };
            BlockPos to = switch (side) {
                case NORTH -> new BlockPos(b - 1, 7, -1);
                case SOUTH -> new BlockPos(b - 1, 7, depth + 1);
                case WEST -> new BlockPos(xw - 1, 7, b - 1);
                default -> new BlockPos(xe + 1, 7, b - 1);
            };
            wallRoutes.add(new BlockPos[] {from, to});
        }
        switch (side) {
            case NORTH -> at(a, 0, 0, Rotation.NONE).wall(n);
            case SOUTH -> at(b, 0, depth, Rotation.CLOCKWISE_180).wall(n);
            case WEST -> at(xw, 0, b, Rotation.COUNTERCLOCKWISE_90).wall(n);
            default -> at(xe, 0, a, Rotation.CLOCKWISE_90).wall(n);
        }
    }

    /** Self-check for the sample command: how dense it came out, how hilly, and that no neighbouring cells differ by over a half step. */
    public List<String> report() {
        int[] n = new int[6];
        for (int[] column : cells) for (int c : column) n[c]++;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE, steep = 0;
        for (int x = xw; x <= xe; x++)
            for (int z = 0; z <= depth; z++) {
                lo = Math.min(lo, h(x, z));
                hi = Math.max(hi, h(x, z));
                if (x < xe && Math.abs(h(x, z) - h(x + 1, z)) > 1 || z < depth && Math.abs(h(x, z) - h(x, z + 1)) > 1) steep++;
            }
        // every door's lane joined to the main gate's over open ground
        boolean[][] seen = new boolean[X1 - X0 + 1][Z1 - Z0 + 1];
        java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>();
        todo.add(new int[] {0, Z0});
        seen[-X0][0] = true;
        while (!todo.isEmpty()) {
            int[] c = todo.poll();
            for (int[] s : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = c[0] + s[0], z = c[1] + s[1];
                if (!open(x, z) || seen[x - X0][z - Z0]) continue;
                seen[x - X0][z - Z0] = true;
                todo.add(new int[] {x, z});
            }
        }
        int cut = 0;
        StringBuilder where = new StringBuilder();
        for (int[] d : doors)
            if (!open(d[0], d[1]) || !seen[d[0] - X0][d[1] - Z0]) {
                cut++;
                where.append(' ').append(d[0]).append(',').append(d[1]).append(open(d[0], d[1]) ? "" : "(shut)");
            }
        List<String> out = new ArrayList<>();
        out.add((xe - xw) + "x" + depth + ", " + gates.size() + " gates, " + lanes + " lanes, " + houses + " houses, "
                + (n[STREET] + n[SQUARE]) + " street cells, " + n[FREE] + " yard cells, ground " + lo / 2.0 + ".." + hi / 2.0
                + ", steep joints " + steep + ", landmarks " + built + ", square at " + sx + "," + sz + " y " + square / 2
                + ", beds " + m.beds + ", work blocks " + m.jobs + ", lamps " + lamps.size() + ", doors cut off " + cut + "/" + doors.size() + where);
        return out;
    }

    // ---- the planned town (docs/villages-plan.md, "Planstaden") ----

    private int mx(int x) {
        return mirror ? -x : x;
    }

    /** Marks a rectangle of the drawn plan (given unmirrored); towers, gatehouses and the square are left as they are. */
    private void rect(int x0, int z0, int x1, int z1, int kind, boolean houses) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                int cx = mx(x);
                if (cx < X0 || cx > X1 || z < Z0 || z > Z1 || cells[cx - X0][z - Z0] == TAKEN || cells[cx - X0][z - Z0] == SQUARE) continue;
                cells[cx - X0][z - Z0] = kind;
                fronts[cx - X0][z - Z0] = houses;
            }
    }

    private List<int[]> line(int x0, int z0, int x1, int z1) {
        List<int[]> out = new ArrayList<>();
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int z = z0; z <= z1; z++) out.add(new int[] {x, z});
        return out;
    }

    /** The square of a drawn plan, then the lane under the wall and the ground the towers stand on (a village has neither). */
    private void start(int x, int z, int halfX, int halfZ) {
        sx = x;
        sz = z;
        rx = halfX;
        rz = halfZ;
        fronts = new boolean[X1 - X0 + 1][Z1 - Z0 + 1];
        if (village) for (int cx = X0; cx <= X1; cx++) for (int cz = Z0; cz <= Z1; cz++) cells[cx - X0][cz - Z0] = inSquare(cx, cz) ? SQUARE : FREE;
        else edgeCells();
        for (int cx = X0; cx <= X1; cx++) for (int cz = Z0; cz <= Z1; cz++) fronts[cx - X0][cz - Z0] = cells[cx - X0][cz - Z0] == SQUARE;
    }

    /** A street of the drawn plan that houses front, with a lamp line down its middle; {@code main} ones get the fan setts. */
    private void street(int x0, int z0, int x1, int z1, boolean main) {
        rect(x0, z0, x1, z1, STREET, true);
        if (main) mains.add(new int[] {x0, z0, x1, z1});
        boolean alongX = x1 - x0 > z1 - z0;
        int mid = alongX ? (z0 + z1) / 2 : (x0 + x1) / 2;
        ways.add(alongX ? line(mx(x0), mid, mx(x1), mid) : line(mx(mid), z0, mx(mid), z1));
    }

    /** The plot an old-style building (the desert's, the savanna's) of w x d takes with its front-left corner drawn at x0,z0. */
    private int[] old(int x0, int z0, int side, int w, int d) {
        boolean alongX = side == NORTH || side == SOUTH;
        int x1 = x0 + (alongX ? w : d) - 1, z1 = z0 + (alongX ? d : w) - 1;
        if (mirror) {
            int t = -x0;
            x0 = -x1;
            x1 = t;
            side = side == WEST ? EAST : side == EAST ? WEST : side;
        }
        return new int[] {side == NORTH || side == WEST ? x0 : x1, side == NORTH || side == EAST ? z0 : z1, facing(side).ordinal(), w, d};
    }

    /** Where the desert's and savanna's own church (13 x 19), mayor's house and inn (9 x 9) stand on a drawn plan: {x0, z0, side} each. */
    private void civic(int[] church, int[] mayor, int[] inn) {
        if (dressed) return;
        churchPlot = old(church[0], church[1], church[2], 13, 19);
        mayorPlot = old(mayor[0], mayor[1], mayor[2], 9, 9);
        innPlot = old(inn[0], inn[1], inn[2], 9, 9);
    }

    /**
     * The drawn plans, on level ground. Houses front the streets and the square, never the lane under the wall, so every
     * block keeps its yards in the middle.
     */
    private void plannedLayout() {
        if (kind == VILLAGE) layoutVillage();
        else if (kind == TOWN) layoutTown();
        else if (variant == 0) layoutCity();
        else layoutCityB();
        lanes = ways.size();
    }

    /** The large town, first plan: the main street gate to gate through the square, a cross street from the side gate, a back street either side. */
    private void layoutCity() {
        start(0, 52, 17, 15);
        street(-2, Z0, 2, Z1, true);
        street(18, 50, X1, 54, true);
        street(X0, 50, -32, 54, true);
        street(-31, 4, -28, 100, false);
        street(28, 4, 31, 100, false);
        rect(3, 17, 27, 19, YARD, false); // the churchyard, along the church's north side
        graves = new int[] {3, 17, 27, 19};
        watch = new int[][] {{-17, 50, -90}, {-17, 54, -90}, {-3, 38, 180}, {3, 38, 180}, {17, 49, -90}, {17, 55, -90}};
        marketAt = new int[] {48, 41, 55};
        civic(new int[] {3, 20, WEST}, new int[] {-26, 48, EAST}, new int[] {18, 55, WEST});
    }

    /**
     * The large town, second plan: the main street ends in the square, the cross street runs gate to gate along the square's
     * south side, and beyond it the church stands in its churchyard, its tower closing the view down the main street.
     */
    private void layoutCityB() {
        start(0, 45, 15, 12);
        street(-2, Z0, 2, 62, true);
        street(X0, 58, X1, 62, true);
        street(-31, 4, -28, 100, false);
        street(28, 4, 31, 100, false);
        street(-27, 95, 27, 98, false);
        graves = new int[] {-15, 63, 15, 93};
        watch = new int[][] {{-15, 43, -90}, {-15, 47, -90}, {-3, 57, 0}, {3, 57, 0}};
        marketAt = new int[] {48, 42, 54};
        civic(new int[] {-6, 63, NORTH}, new int[] {-24, 41, EAST}, new int[] {16, 45, WEST});
    }

    /** The smaller town: one main street gate to gate through the square, a back street either side, the church on its green north of the square. */
    private void layoutTown() {
        start(0, 38, 12, 9);
        street(-25, 4, -23, 72, false);
        street(-22, 26, -3, 28, false);
        if (variant == 0) {
            street(-2, Z0, 2, Z1, true);
            street(23, 29, 25, 72, false);
            street(3, 50, 22, 52, false);
        } else { // second plan: the main street turns east in the square and leaves by the side gate; a quiet south end with no gate
            street(-2, Z0, 2, 72, true);
            street(13, 36, X1, 40, true);
            street(23, 41, 25, 72, false);
        }
        rect(3, 7, 27, 9, YARD, false);
        graves = new int[] {3, 7, 27, 9};
        watch = new int[][] {{-12, 35, -90}, {-12, 39, -90}, {-3, 30, 180}, {3, 30, 180}};
        marketAt = new int[] {38, 32, 44};
        civic(new int[] {3, 10, WEST}, new int[] {-21, 33, EAST}, variant == 0 ? new int[] {13, 36, WEST} : new int[] {3, 48, NORTH});
    }

    /**
     * The farming village: a trodden track through a green with the well, cottages standing apart along it, a barn, and
     * strip fields behind them, all inside a hedge. First plan: the track runs through, north to south. Second: it turns
     * east at the green, and the fields lie to the south and west.
     */
    private void layoutVillage() {
        start(0, 46, 10, 8);
        rect(-43, 5, -16, 87, FIELD, false);
        if (variant == 0) {
            rect(16, 5, 43, 87, FIELD, false);
            street(-3, Z0, 3, Z1, false); // the track, three wide, between grass verges
            pen = new int[] {18, 40, 28, 50};
        } else {
            rect(16, 5, 43, 31, FIELD, false);
            rect(16, 61, 43, 87, FIELD, false);
            rect(-15, 68, 15, 87, FIELD, false);
            street(-3, Z0, 3, 49, false);
            street(4, 43, X1, 49, false);
            pen = new int[] {-28, 40, -18, 50};
        }
    }

    /** The village's paddock (unmirrored x0, z0, x1, z1), fenced off from its fields. */
    private int[] pen = {0, 0, -1, -1};

    /** The middle of the village's paddock (local), where its few beasts are put; null in a town. */
    public BlockPos paddock() {
        return pen[2] < pen[0] ? null : new BlockPos(mx((pen[0] + pen[2]) / 2), 0, (pen[1] + pen[3]) / 2);
    }

    /**
     * A plot of the drawn plan on x0..x1, z0..z1 (unmirrored), its front looking out of {@code side}, with a strip of yard
     * round its sides and back so the building stands free: {anchor x, z, rotation, w, d}, or null if the ground is taken.
     */
    private int[] plot(int x0, int z0, int x1, int z1, int side, boolean onSquare) {
        if (mirror) {
            int t = -x0;
            x0 = -x1;
            x1 = t;
            side = side == WEST ? EAST : side == EAST ? WEST : side;
        }
        boolean alongX = side == NORTH || side == SOUTH;
        Rotation r = facing(side);
        int w = alongX ? x1 - x0 + 1 : z1 - z0 + 1, d = alongX ? z1 - z0 + 1 : x1 - x0 + 1;
        int ax = side == NORTH || side == WEST ? x0 : x1, az = side == NORTH || side == EAST ? z0 : z1;
        for (int x = 0; x < w; x++)
            for (int z = 0; z < d; z++) {
                BlockPos c = turned(ax, az, r, x, z);
                if (cell(c.getX(), c.getZ()) != (onSquare ? SQUARE : FREE)) return null;
            }
        take(ax, az, r, w, d, 0);
        for (int x = -1; x <= w; x++)
            for (int z = 0; z <= d; z++) {
                BlockPos c = turned(ax, az, r, x, z);
                if ((x < 0 || x >= w || z >= d) && cell(c.getX(), c.getZ()) == FREE) cells[c.getX() - X0][c.getZ() - Z0] = YARD;
            }
        return new int[] {ax, az, r.ordinal(), w, d};
    }

    /** A public building on its plot, its door in column {@code door}. */
    private int[] special(int x0, int z0, int x1, int z1, int side, int door, boolean onSquare, String name, java.util.function.Consumer<Medieval> build) {
        int[] p = plot(x0, z0, x1, z1, side, onSquare);
        if (p == null) return null;
        Rotation r = Rotation.values()[p[2]];
        BlockPos before = turned(p[0], p[1], r, door, -1);
        doors.add(new int[] {before.getX(), before.getZ()});
        buildings.add(() -> build.accept(at(p[0], 0, p[1], r)));
        landmarks++;
        built.add(name + "@" + before.getX() + "," + before.getZ());
        return p;
    }

    /** A public building of the Capital's house kit, its front-left corner (as the plan is drawn) at x0,z0. */
    private int[] kit(int x0, int z0, int side, CapitalKit.Spec k, String name, java.util.function.Consumer<Medieval> inside) {
        boolean alongX = side == NORTH || side == SOUTH;
        return special(x0, z0, x0 + (alongX ? k.w() : k.d()) - 1, z0 + (alongX ? k.d() : k.w()) - 1, side, CapitalKit.doorX(k), false, name, at -> inside.accept(at.kit(k)));
    }

    private static CapitalKit.Spec spec(int w, int d, int storeys, int ground, boolean gable, int jetty, int roof, CapitalKit.Front front, boolean hoist,
                                        boolean dormers, boolean chimney, boolean rich, CapitalKit.Style style, long seed) {
        return new CapitalKit.Spec(w, d, storeys, ground, gable, true, jetty, 1, roof, front, hoist, dormers, chimney, rich, 0, seed, style);
    }

    /**
     * The buildings nobody lives in, each on its drawn plot: church and churchyard, Town Hall, guildhall and inn round the
     * square with the open market hall on it, the watch house and the bakehouse by the north gate, stable and smithy by
     * the side gate, storehouse and tithe barn by the south gate, the almshouse on the back street.
     */
    private void plannedBuildings() {
        int q = (int) (seed >>> 8 & 0x7FFF);
        var home = CapitalKit.Front.HOME;
        var cart = CapitalKit.Front.CART;
        var timber = CapitalKit.Style.TIMBER;
        var stone = CapitalKit.Style.STONE;
        Direction n = Direction.NORTH;
        if (kind == VILLAGE) { // only the barn all the village shares
            CapitalKit.Spec barn = new CapitalKit.Spec(9, 11, 0, 5, true, false, 0, 1, CapitalKit.UMBER, cart, false, false, false, false, 0, q + 7, timber);
            java.util.function.Consumer<Medieval> inside = at -> at.stock(9, 11, q + 7, "hay", "sacks", "hay", "crate", "hay_rack");
            if (variant == 0) kit(-14, 62, EAST, barn, "barn", inside);
            else kit(-4, 55, NORTH, barn, "barn", inside);
            return;
        }
        boolean b = kind == PLANNED && variant == 1, town = kind == TOWN, t2 = town && variant == 1;
        if (town) special(3, 10, 27, 26, WEST, 8, false, "church", Medieval::parishChurch);
        else if (b) {
            special(-8, 63, 8, 87, NORTH, 8, false, "church", Medieval::parishChurch);
            rect(-15, 63, 15, 93, YARD, false); // the churchyard, all round it
        } else special(3, 20, 27, 36, WEST, 8, false, "church", Medieval::parishChurch);
        if (t2) special(26, 52, 34, 60, WEST, 6, false, "smithy", Medieval::smithy);
        else if (town) special(3, 58, 11, 66, WEST, 6, false, "smithy", Medieval::smithy);
        else if (b) special(38, 49, 46, 57, SOUTH, 6, false, "smithy", Medieval::smithy);
        else special(38, 41, 46, 49, SOUTH, 6, false, "smithy", Medieval::smithy);
        if (b) special(-12, 33, 12, 39, SOUTH, 12, true, "market", at -> at.marketHall(25, q));
        else if (!town) special(-12, 61, 12, 67, NORTH, 12, true, "market", at -> at.marketHall(25, q));
        CapitalKit.Spec townHall = town ? spec(13, 9, 1, 4, false, 0, CapitalKit.SLATE, home, false, true, true, true, stone, q + 1)
                : spec(15, 10, 2, 4, false, 0, CapitalKit.SLATE, home, false, true, true, true, stone, q + 1);
        int[] th = kit(town ? -21 : b ? -25 : -27, town ? 31 : b ? 38 : 45, EAST, townHall, "mayor",
                at -> at.banners(CapitalKit.doorX(townHall), 3).label(1, 2, "Town|Hall").townHall(townHall, q + 1));
        if (th != null) {
            BlockPos c = turned(th[0], th[1], Rotation.values()[th[2]], CapitalKit.doorX(townHall), 2);
            hall = new BlockPos(c.getX(), 0, c.getZ());
        }
        CapitalKit.Spec guild = spec(12, 10, 2, 4, false, 2, CapitalKit.RED, home, false, true, true, true, timber, q + 2);
        if (!town) kit(b ? 16 : 18, b ? 32 : 38, WEST, guild, "guildhall", at -> at.label(1, 2, "Guild|Hall").guildHall(guild, q + 2));
        CapitalKit.Spec inn = spec(13, 10, 2, 4, false, 1, CapitalKit.UMBER, home, false, true, true, false, timber, q + 3);
        int[] ip = kit(t2 ? 3 : town ? 13 : b ? 16 : 18, t2 ? 48 : town ? 36 : b ? 45 : 55, t2 ? NORTH : WEST, inn, "inn", at -> at.innSigns(13).inn(inn, q + 3)
                .piece(2, 0, -1, "street_bench", n).piece(10, 0, -1, "street_bench", n));
        if (ip != null) innAt = new int[] {ip[0], ip[1]};
        CapitalKit.Spec watchHouse = spec(9, 9, 1, 4, false, 0, CapitalKit.SLATE, home, false, false, true, false, stone, q + 4);
        java.util.function.Consumer<Medieval> watchIn = at -> at.label(1, 2, "Watch").watchHouse(watchHouse, q + 4);
        if (t2) kit(-12, 48, NORTH, watchHouse, "watch", watchIn);
        else if (town) kit(-11, 49, EAST, watchHouse, "watch", watchIn);
        else kit(3, 7, WEST, watchHouse, "watch", watchIn);
        CapitalKit.Spec stable = spec(15, 9, 1, 5, false, 0, CapitalKit.UMBER, cart, false, false, false, false, timber, q + 5);
        if (!town) kit(34, b ? 63 : 55, NORTH, stable, "stable", at -> at.label(1, 2, "Stables").stables(stable, q + 5)
                .piece(1, 0, -1, "street_hitching_post", n).piece(13, 0, -1, "street_hitching_post", n));
        CapitalKit.Spec storeSpec = spec(11, 15, 1, 5, true, 0, CapitalKit.RED, cart, true, false, false, false, timber, q + 6);
        java.util.function.Consumer<Medieval> storeIn = at -> at.label(1, 2, "Storehouse").storehouse(storeSpec, q + 6);
        int[] sp = town ? kit(-17, t2 ? 58 : 59, EAST, storeSpec, "storehouse", storeIn) : b ? kit(-27, 63, NORTH, storeSpec, "storehouse", storeIn)
                : kit(-17, 82, EAST, storeSpec, "storehouse", storeIn);
        if (sp != null) {
            BlockPos c = turned(sp[0], sp[1], Rotation.values()[sp[2]], 3, 4);
            store = new BlockPos(c.getX(), 0, c.getZ());
        }
        CapitalKit.Spec barn = spec(11, 17, 1, 5, true, 0, CapitalKit.UMBER, cart, true, false, false, false, timber, q + 7);
        java.util.function.Consumer<Medieval> barnIn = at -> at.label(1, 2, "Tithe|Barn").titheBarn(barn, q + 7);
        if (b) kit(17, 63, NORTH, barn, "barn", barnIn);
        else if (!town) kit(3, 80, WEST, barn, "barn", barnIn);
        CapitalKit.Spec bakery = spec(11, 9, 1, 4, false, 1, CapitalKit.RED, CapitalKit.Front.SHOP, false, false, true, false, timber, q + 8);
        kit(-11, 8, EAST, bakery, "bakehouse", at -> at.label(5, 2, "Bakery").bakehouse(bakery, q + 8));
        CapitalKit.Spec alms = spec(11, 9, 1, 4, false, 0, CapitalKit.SLATE, home, false, true, true, false, stone, q + 9);
        if (!town) kit(32, 20, WEST, alms, "almshouse", at -> at.label(1, 2, "Alms|House").almsHouse(alms, q + 9));
    }

    /** Whether a building stands on this cell. */
    private boolean built(int x, int z) {
        return inside(x, z) && cell(x, z) == TAKEN && floor2[x - xw][z] != NONE;
    }

    /** The kit's party bits for a plot: a building against its left, right or back wall. */
    private int party(int ax, int az, Rotation r, int w, int d) {
        int p = 0;
        for (int z = 0; z < d; z++) {
            BlockPos l = turned(ax, az, r, -1, z), rt = turned(ax, az, r, w, z);
            if (built(l.getX(), l.getZ())) p |= CapitalKit.LEFT;
            if (built(rt.getX(), rt.getZ())) p |= CapitalKit.RIGHT;
        }
        for (int x = 0; x < w; x++) {
            BlockPos b = turned(ax, az, r, x, d);
            if (built(b.getX(), b.getZ())) p |= CapitalKit.BACK;
        }
        return p;
    }

    /**
     * Rows of houses of the Capital's kit, wall to wall, wherever a whole front meets a street or the square. Each leans
     * out no further than half the street before it, so the houses across never meet overhead.
     */
    private void rows() {
        int[] widths = {9, 8, 10, 7, 11};
        for (int z = Z0; z <= Z1; z++)
            for (int x = X0; x <= X1; x++)
                for (Rotation r : Rotation.values()) {
                    if (cell(x, z) != FREE) break;
                    int first = random.nextInt(widths.length);
                    for (int i = 0; i < widths.length; i++) {
                        int w = widths[(first + i) % widths.length], d = 8 + random.nextInt(2);
                        if (!free(x, z, r, w, d)) continue;
                        int front = 0, room = 0;
                        for (int c = 0; c < w; c++) {
                            BlockPos p = turned(x, z, r, c, -1);
                            if (open(p.getX(), p.getZ()) && fronts[p.getX() - X0][p.getZ() - Z0]) front++;
                        }
                        if (front < w) continue;
                        for (int out = 1; out <= 8; out++, room++) {
                            BlockPos p = turned(x, z, r, w / 2, -out);
                            if (!open(p.getX(), p.getZ())) break;
                        }
                        int reach = room >= 8 ? 3 : room / 2;
                        boolean gable = w <= 9 && random.nextInt(5) < 2;
                        // a village's cottages are low and plain: one floor under the roof, now and then a loft storey, no shops
                        int storeys = village ? random.nextInt(4) == 0 ? 1 : 0 : random.nextInt(4) == 0 ? 2 : 1;
                        int wish = village || random.nextInt(4) == 0 ? 0 : storeys == 2 && random.nextInt(3) == 0 ? 2 : 1;
                        int jetty = Math.max(0, Math.min(wish, gable ? reach - 2 : reach - 1));
                        boolean stone = !village && random.nextInt(3) > 0, rich = !village && random.nextInt(10) < 3;
                        CapitalKit.Front shop = !village && w >= 8 && random.nextInt(4) == 0 ? CapitalKit.Front.SHOP : CapitalKit.Front.HOME;
                        int pitch = (gable ? w : d + jetty) <= 10 && random.nextBoolean() ? 2 : 1;
                        int roof = village ? CapitalKit.UMBER : random.nextInt(20) < 9 ? CapitalKit.RED : random.nextInt(11) < 6 ? CapitalKit.UMBER : CapitalKit.SLATE;
                        long hs = random.nextLong();
                        int beds = 1 + random.nextInt(w >= 9 ? 3 : 2), ax = x, az = z;
                        boolean work = village || shop == CapitalKit.Front.SHOP || random.nextInt(5) < 5; // every house: its head works (the draw kept, so the plans stay as they were)
                        CapitalKit.Style look = village && random.nextInt(3) == 0 ? CapitalKit.Style.SHACK : CapitalKit.Style.TIMBER;
                        java.util.function.IntFunction<CapitalKit.Spec> make = party -> new CapitalKit.Spec(w, d, storeys, 4, gable, stone, jetty, pitch, roof, shop,
                                false, !village && !gable && w >= 9, true, rich, party, hs, look);
                        int door = CapitalKit.doorX(make.apply(0));
                        take(x, z, r, w, d, 0);
                        if (village) // cottages stand apart, a strip of garden between them
                            for (int gz = 0; gz < d; gz++)
                                for (int gx : new int[] {-4, -3, -2, -1, w, w + 1, w + 2, w + 3}) {
                                    BlockPos g = turned(x, z, r, gx, gz);
                                    if (cell(g.getX(), g.getZ()) == FREE) cells[g.getX() - X0][g.getZ() - Z0] = YARD;
                                }
                        BlockPos before = turned(x, z, r, door, -1);
                        doors.add(new int[] {before.getX(), before.getZ()});
                        buildings.add(() -> {
                            CapitalKit.Spec k = make.apply(party(ax, az, r, w, d));
                            at(ax, 0, az, r).kit(k).household(k, beds, (int) (hs & 0xFFFFF), work, village);
                        });
                        houses++;
                        break;
                    }
                }
    }

    /**
     * A cell of yard: turf, fenced where it meets a street (a gap now and then), firewood and barrels against the houses,
     * shrubs, flowers and berry bushes, a tree where there is room for its crown; in the churchyard a low wall and graves.
     */
    private void yard(int x, int z) {
        Medieval at = at(x, 0, z, Rotation.NONE);
        at.block(0, -1, 0, "grass_block");
        int n = (int) (lattice(x * 7 + 3, z * 13 + 1) * 65535);
        int ux = mx(x);
        boolean graves = ux >= this.graves[0] && ux <= this.graves[2] && z >= this.graves[1] && z <= this.graves[3];
        if (open(x - 1, z) || open(x + 1, z) || open(x, z - 1) || open(x, z + 1)) {
            if (n % 9 != 0) at.block(0, 0, 0, graves ? "mossy_cobblestone_wall" : "spruce_fence");
            return;
        }
        if (graves) {
            if (Math.floorMod(x, 3) == 0 && Math.floorMod(z, 3) == 0) at.block(0, 0, 0, "mossy_stone_brick_wall[up=true]");
            else if (n % 4 == 0) at.block(0, 0, 0, n % 8 == 0 ? "fern" : "oxeye_daisy");
            return;
        }
        if (built(x - 1, z) || built(x + 1, z) || built(x, z - 1) || built(x, z + 1)) {
            if (n % 5 == 0) at.piece(0, 0, 0, new String[] {"street_woodpile", "street_barrels", "street_crates", "wheelbarrow"}[n / 5 % 4],
                    built(x, z + 1) ? Direction.NORTH : built(x, z - 1) ? Direction.SOUTH : built(x + 1, z) ? Direction.WEST : Direction.EAST);
            return;
        }
        boolean roomy = true;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) roomy &= cell(x + dx, z + dz) == FREE || cell(x + dx, z + dz) == YARD;
        if (roomy && n % 5 == 0 && trees.stream().noneMatch(t -> Math.hypot(t[0] - x, t[1] - z) < 8)) {
            trees.add(new int[] {x, z});
            com.mechanical.capital.CapitalParade.tree((tx, ty, tz, s) -> {
                BlockPos p = new BlockPos(tx, ty, tz);
                if (s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock) m.blocks.putIfAbsent(p, s);
                else m.blocks.put(p, s);
            }, origin.getX() + x, origin.getY() - 1, origin.getZ() + z, seed + n, false);
            return;
        }
        switch (n % 14) {
            case 0 -> at.block(0, 0, 0, "oak_leaves[persistent=true]");
            case 1, 2, 3 -> at.block(0, 0, 0, "short_grass");
            case 4 -> at.block(0, 0, 0, new String[] {"poppy", "dandelion", "cornflower", "oxeye_daisy"}[n / 14 % 4]);
            case 5 -> at.block(0, 0, 0, "sweet_berry_bush[age=2]");
            case 6 -> {
                if (n / 14 % 4 == 0) at.piece(0, 0, 0, "beehive", Direction.NORTH);
            }
            default -> {}
        }
    }

    /**
     * The planned square: the fountain in its middle with benches round it, two rows of market stalls either side of the
     * street's line, tubs of flowers, goods set down, and a lamp in each corner.
     */
    private void plannedMarket() {
        int q = (int) (seed >>> 4 & 0x7FFF), fz = marketAt[0], zn = marketAt[1], zs = marketAt[2], e = (int) rx - 2;
        at(0, 0, fz, Rotation.NONE).fountain();
        int[] xs = rx >= 15 ? new int[] {-14, -9, 6, 11} : new int[] {-10, 6};
        for (int i = 0; i < xs.length; i++) { // stalls: the north row looks south to the fountain, the south row north
            at(xs[i] + 3, 0, zn, Rotation.CLOCKWISE_180).marketStall(0, 0, q + i);
            at(xs[i], 0, zs, Rotation.NONE).marketStall(0, 0, q + 9 + i);
        }
        for (int[] lamp : new int[][] {{-e, zn - 2}, {e, zn - 2}, {-e, zs + 2}, {e, zs + 2}, {-4, fz - 4}, {4, fz + 4}}) {
            at(lamp[0], 0, lamp[1], Rotation.NONE).lampPost();
            lamps.add(new BlockPos(lamp[0], 3, lamp[1]));
        }
        Medieval f = at(0, 0, fz, Rotation.NONE);
        f.run(-1, 0, -5, 3, "street_bench", Direction.NORTH).run(-1, 0, 5, 3, "street_bench", Direction.SOUTH);
        for (int[] c : new int[][] {{-5, -1}, {-5, 1}, {5, -1}, {5, 1}}) f.part(c[0], 0, c[1], "street_planter", Direction.NORTH, Math.floorMod(q + c[0] + c[1], 4));
        for (int[] c : new int[][] {{-e - 1, fz - 4}, {-e - 1, fz - 3}, {e + 1, zs + 2}, {e, zs + 2}, {-e - 1, zs + 3}, {e + 1, fz - 2}}) // goods waiting by the walls
            f.piece(c[0], 0, c[1] - fz, new String[] {"street_barrels", "street_crates", "street_sacks"}[Math.floorMod(c[0] * 3 + c[1], 3)], Direction.NORTH);
        at(-7, 0, fz, Rotation.NONE).part(0, 0, 0, "street_handcart", Direction.NORTH, 0);
    }

    // ---- the farming village ----

    private static final String[] CROPS = {"wheat[age=%d]", "carrots[age=%d]", "potatoes[age=%d]", "wheat[age=%d]", "beetroots[age=%d]"};

    /**
     * A cell of the village's ground: the trodden track, the green's turf (worn where the track crosses it), yards as in
     * a town, and the strip fields: bands of one crop seven rows deep, a grass balk between them, a water hole every few
     * steps keeping the earth wet.
     */
    private void villageGround(int x, int z, int c) {
        Medieval at = at(x, 0, z, Rotation.NONE);
        int n = (int) (lattice(x * 7 + 3, z * 13 + 1) * 65535), ux = mx(x);
        boolean track = (c == STREET || c == SQUARE) && (Math.abs(x) <= 1 && (variant == 0 || z <= sz + 1) || variant == 1 && Math.abs(z - sz) <= 1 && ux >= 0);
        if (c == TAKEN) { // the strip under the hedge, and the track out through its gaps
            boolean gap = false;
            for (int[] g : gates) gap |= Math.abs(fromGate(g, x, z)[0]) <= 1;
            at.block(0, -1, 0, gap ? "mechanical:trodden_earth" : "grass_block");
        } else if (track) at.block(0, -1, 0, n % 11 == 0 ? "coarse_dirt" : "mechanical:trodden_earth");
        else if (c == SQUARE || c == STREET) { // the green, and the verges of the track
            at.block(0, -1, 0, "grass_block");
            if (n % 6 == 0 && !m.blocks.containsKey(origin.offset(x, 0, z))) at.block(0, 0, 0, n % 12 == 0 ? "dandelion" : "short_grass");
        } else if (c == FIELD && ux >= pen[0] && ux <= pen[2] && z >= pen[1] && z <= pen[3]) { // the paddock: trampled turf inside a fence, hay and water by it
            boolean edge = ux == pen[0] || ux == pen[2] || z == pen[1] || z == pen[3];
            at.block(0, -1, 0, !edge && n % 4 == 0 ? "coarse_dirt" : "grass_block");
            if (edge) at.block(0, 0, 0, "spruce_fence");
            else if (ux == pen[0] + 1 && z == pen[1] + 1) at.part(0, 0, 0, "hay_rack", Direction.SOUTH, 0);
            else if (ux == pen[2] - 1 && z == pen[1] + 1) at.part(0, 0, 0, "trough", Direction.SOUTH, 0);
        } else if (c == FIELD) {
            int row = Math.floorMod(z - 5, 8), band = Math.floorDiv(z - 5, 8) + (x > 0 ? 3 : 0);
            if (row == 7) {
                at.block(0, -1, 0, "grass_block");
                if (n % 13 == 0) at.block(0, 0, 0, "hay_block[axis=x]");
            } else if (row == 3 && Math.floorMod(x, 8) == 4) at.block(0, -1, 0, "water");
            else {
                at.block(0, -1, 0, "farmland[moisture=7]");
                String crop = CROPS[Math.floorMod(band + (int) (seed & 7), CROPS.length)];
                at.block(0, 0, 0, String.format(crop, crop.startsWith("beet") ? 1 + n % 3 : 3 + n % 5));
            }
        } else yard(x, z);
    }

    /** The village green: the well, a tree with a bench under it, a cart and hay left standing, a lamp at either end. */
    private void green() {
        Medieval g = at(sx, 0, sz, Rotation.NONE);
        at(sx + mx(-6), 0, sz + 4, Rotation.NONE).well();
        trees.add(new int[] {sx + mx(-6), sz - 4});
        com.mechanical.capital.CapitalParade.tree((tx, ty, tz, s) -> {
            BlockPos p = new BlockPos(tx, ty, tz);
            if (s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock) m.blocks.putIfAbsent(p, s);
            else m.blocks.put(p, s);
        }, origin.getX() + sx + mx(-6), origin.getY() - 1, origin.getZ() + sz - 4, seed, false);
        g.run(mx(-6) - 1, 0, -2, 2, "street_bench", Direction.SOUTH);
        g.part(mx(6), 0, -5, "street_handcart", Direction.NORTH, 0);
        g.part(mx(7), 0, 5, "hay", Direction.NORTH, 0).part(mx(6), 0, 6, "street_sacks", Direction.NORTH, 0).part(mx(7), 0, 6, "trough", Direction.NORTH, 0);
        for (int[] lamp : new int[][] {{mx(4), -7}, {mx(-4), 7}}) {
            at(sx + lamp[0], 0, sz + lamp[1], Rotation.NONE).lampPost();
            lamps.add(new BlockPos(sx + lamp[0], 3, sz + lamp[1]));
        }
    }

    /** The village's bounds: no wall, a rough fence grown through with hedge, open where the track goes out. */
    private void hedge() {
        for (int x = xw; x <= xe; x++)
            for (int z = 0; z <= depth; z++) {
                if (x != xw && x != xe && z != 0 && z != depth) continue;
                boolean gap = false;
                for (int[] g : gates) gap |= Math.abs(fromGate(g, x, z)[0]) <= 2 && fromGate(g, x, z)[1] == 0;
                if (gap) continue;
                int n = (int) (lattice(x * 5 + 1, z * 3 + 9) * 65535);
                at(x, 0, z, Rotation.NONE).block(0, -1, 0, "grass_block").block(0, 0, 0, n % 3 == 0 ? "oak_leaves[persistent=true]" : "spruce_fence");
            }
    }

    /**
     * The beds and stair heads of the kit houses that nobody can walk to from the street before the doors
     * ({@link Medieval#unreached}).
     */
    List<BlockPos> unreached() {
        List<BlockPos> starts = new ArrayList<>();
        for (int[] d : doors) for (int y = -1; y <= 1; y++) starts.add(origin.offset(d[0], surface(d[0], d[1]) + y, d[1]));
        return m.unreached(starts, p -> p.getY() - origin.getY() < Math.min(land(p.getX() - origin.getX(), p.getZ() - origin.getZ()),
                surface(p.getX() - origin.getX(), p.getZ() - origin.getZ())));
    }
}
