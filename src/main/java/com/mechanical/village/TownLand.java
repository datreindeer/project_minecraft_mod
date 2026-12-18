package com.mechanical.village;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;

import com.mechanical.capital.CapitalKit;
import com.mechanical.capital.CapitalParade;
import com.mechanical.worldgen.region.TownSites;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The plan of one walled town land (docs/town-lands-plan.md, docs/maps/town-land-v2.png): where its wall, castle, roads,
 * brook, houses, fields and woods lie, and the height of its ground. Everything follows from its site and the land's own
 * height, so each chunk can be built by itself. Local coordinates: blocks from the middle of the castle, x east, z south;
 * heights are the world's own.
 * <p>The land keeps its hills, but no slope inside the wall is steeper than half a block a block, and everything built
 * stands on level ground of its own.
 */
public final class TownLand {
    public static final int R = TownSites.REACH, N = 2 * R + 1, NONE = Integer.MIN_VALUE;
    /** What covers a column. */
    static final byte WILD = 0, GRASS = 1, ROAD = 2, LANE = 3, PATH = 4, SQUARE = 5, FIELD = 6, WATER = 7, GRAVES = 8, GARDEN = 9, PLOT = 10, COURT = 11,
            ORCHARD = 12, PASTURE = 13, VINES = 14, BRIDGE = 15, WALL = 16, RING = 17;
    /** The middle of the wall's line at each fifteenth of the round, as on the map; a gate at the four quarters. */
    private static final int[] RADII = {350, 346, 352, 340, 350, 356, 350, 346, 352, 344, 350, 342, 350, 352, 344, 350, 354, 346, 350, 342, 338, 348, 352, 344};
    static final int GATE = 350, GATE_HALF = 16;
    /** Level ground before and behind a gate. */
    private static final int PAD = 14;
    private static final int SQUARE_Z = 94, SQUARE_RX = 34, SQUARE_RZ = 23;

    private record Way(String name, int width, double[][] points) {}

    private static Way way(String name, int width, double... p) {
        double[][] out = new double[p.length / 2][];
        for (int i = 0; i < out.length; i++) out[i] = new double[] {p[2 * i], p[2 * i + 1]};
        return new Way(name, width, out);
    }

    /** The brook: straight where the mills stand on its north bank. */
    private static final Way BROOK = way("brook", 9, -356, -150, -316, -130, -296, -95, -284, -40, -262, 30, -222, 95, -182, 168, -136, 214, -104, 224, -48, 224, -16, 236, 14, 240, 42, 232,
            62, 226, 112, 226, 140, 234, 168, 244, 218, 272, 238, 285);
    /** Main roads first; each ends on one laid before it or in a gate. */
    private static final List<Way> ROADS = List.of(
            way("south", 6, 0, 52, 0, 95, 6, 150, -3, 205, 0, 240, 3, 275, 6, 300, 0, 336, 0, 396),
            way("west", 6, 0, 95, -76, 118, -150, 108, -240, 122, -300, 60, -330, 6, -350, 0, -396, 0),
            way("east", 6, 0, 95, 90, 104, 180, 72, 270, 48, 336, 0, 396, 0),
            way("north", 5, 86, 103, 94, 30, 84, -50, 44, -100, 30, -180, -8, -265, 0, -336, 0, -396),
            way("mine", 4, 44, -100, -40, -96, -125, -135, -192, -178, -226, -168),
            way("link", 4, -125, -135, -165, -40, -150, 108),
            way("barley", 4, 30, -180, 95, -205, 165, -200, 215, -180),
            way("meadow", 4, 180, 72, 196, 120, 232, 165, 262, 190),
            way("wood", 4, 5, 286, -55, 284, -120, 268, -165, 258),
            way("church", 4, -118, 112, -124, 150, -104, 180, -72, 192),
            way("guild", 4, 90, 104, 102, 140, 92, 178, 66, 192),
            way("fold", 4, 94, 30, 160, 12, 215, 22, 270, 48),
            way("ridge", 4, 84, -50, 150, -68, 215, -64, 286, -78),
            way("reeds", 4, -240, 122, -264, 160, -240, 205),
            way("farms", 4, 5, 286, 70, 284, 145, 284),
            way("brookside", 4, -165, -40, -215, -48, -266, -58),
            way("mills", 4, -72, 192, -30, 188, 4, 184, 40, 188, 66, 192));

    /** Homes along a road: between which x and z, how far apart, and what kind (0 the town's timber houses, 1 cottages, 2 stone). */
    private record Row(String road, int x0, int x1, int z0, int z1, int every, int look) {}

    private static final List<Row> ROWS = List.of(new Row("south", -30, 30, 118, 226, 15, 0), new Row("west", -190, -42, 90, 130, 15, 0),
            new Row("east", 40, 176, 60, 112, 15, 0), new Row("church", -140, -84, 120, 190, 15, 0), new Row("guild", 84, 112, 116, 184, 15, 0),
            new Row("mills", -60, 60, 180, 196, 16, 0), new Row("north", 60, 100, -60, 90, 18, 0), new Row("mine", -185, -20, -180, -90, 22, 2), new Row("barley", 44, 210, -230, -170, 21, 1),
            new Row("meadow", 180, 262, 85, 192, 19, 1), new Row("wood", -150, -10, 245, 295, 22, 1), new Row("ridge", 100, 280, -90, -45, 24, 1),
            new Row("fold", 108, 250, 0, 48, 24, 1), new Row("reeds", -275, -230, 130, 205, 20, 1), new Row("farms", 16, 145, 270, 292, 24, 1),
            new Row("brookside", -262, -176, -70, -35, 23, 1), new Row("link", -175, -130, -110, 92, 23, 1), new Row("north", -20, 60, -320, -110, 26, 1),
            new Row("south", -10, 14, 296, 330, 18, 1), new Row("west", -300, -200, 60, 130, 24, 1), new Row("east", 190, 300, 30, 80, 24, 1));

    /** Fields: middle x, z, width, depth. */
    private static final int[][] FIELDS = {{62, -262, 54, 40}, {120, -258, 50, 40}, {178, -246, 46, 34}, {110, -160, 48, 28}, {166, -158, 44, 28}, {246, 112, 32, 44}, {286, 122, 30, 44},
            {158, 174, 40, 44}, {204, 204, 36, 30}, {-240, -118, 40, 36}, {-316, -34, 26, 36}, {276, -134, 38, 36}, {108, 310, 36, 20}, {64, 312, 36, 24}, {122, -20, 38, 34}, {186, -20, 34, 34},
            {-212, 34, 44, 40}, {-70, -170, 44, 36}, {222, -226, 34, 30}, {-190, 262, 34, 34}};
    private static final int[] PASTURE_AT = {262, -20, 78, 52}, VINES_AT = {140, -112, 48, 26}, ORCHARD_AT = {226, -150, 42, 42}, CHURCHYARD = {-110, 34, 52, 34}, POND = {146, 56, 27, 18};

    /** A building: its plot's corner, turn and floor, and what draws it. */
    public static final class Building {
        public final String name;
        final int ax, az, w, d, reach;
        final Rotation turn;
        final Consumer<Medieval> draw;
        int floor;
        /** Where its door's front cell lies (local). */
        final int doorX, doorZ;
        private java.lang.ref.SoftReference<Drawn> drawn;

        private Building(String name, int ax, int az, int w, int d, int reach, Rotation turn, int door, Consumer<Medieval> draw) {
            this.name = name;
            this.ax = ax;
            this.az = az;
            this.w = w;
            this.d = d;
            this.reach = reach;
            this.turn = turn;
            this.draw = draw;
            BlockPos before = cell(door, -1);
            doorX = before.getX();
            doorZ = before.getZ();
        }

        BlockPos cell(int x, int z) {
            return new BlockPos(x, 0, z).rotate(turn).offset(ax, 0, az);
        }

        /** {minX, minZ, maxX, maxZ} of its plot grown by {@code g}. */
        int[] box(int g) {
            BlockPos a = cell(0, 0), b = cell(w - 1, d - 1);
            return new int[] {Math.min(a.getX(), b.getX()) - g, Math.min(a.getZ(), b.getZ()) - g, Math.max(a.getX(), b.getX()) + g, Math.max(a.getZ(), b.getZ()) + g};
        }
    }

    /** A building's blocks by chunk, in world coordinates. */
    record Drawn(Medieval plan, Map<Long, List<Map.Entry<BlockPos, BlockState>>> byChunk) {}

    public final TownSites.Site site;
    final Heraldry arms;
    final int cx, cz;
    /** Walk height in half blocks, what covers the column, and for a field, garden or road its number or wear. */
    private final short[] h2 = new short[N * N];
    final byte[] kind = new byte[N * N];
    private final short[] which = new short[N * N];
    /** The brook's or pond's first free y above the water. */
    private final Map<Integer, Integer> water = new HashMap<>();
    public final List<Building> buildings = new ArrayList<>();
    final List<int[]> trees = new ArrayList<>();
    /** Small things set on the ground: {x, z, kind, seed}. */
    private final List<Building> small = new ArrayList<>();
    final Map<String, double[][]> roads = new LinkedHashMap<>();
    final double[][] wall;
    private final Random random;

    /** {@code terrain}: the land's walk height before the town, at world x, z. */
    TownLand(TownSites.Site site, Heraldry arms, IntBinaryOperator terrain) {
        this.site = site;
        this.arms = arms;
        cx = site.x();
        cz = site.z();
        random = new Random(site.seed());
        wall = wallLine();
        float[] raw = new float[N * N];
        int step = 4, m = 2 * R / step + 1;
        float[][] coarse = new float[m][m];
        for (int i = 0; i < m; i++) for (int j = 0; j < m; j++) coarse[i][j] = terrain.applyAsInt(cx - R + i * step, cz - R + j * step);
        for (int x = 0; x < N; x++)
            for (int z = 0; z < N; z++) {
                int i = Math.min(m - 2, x / step), j = Math.min(m - 2, z / step);
                float fx = (x - i * step) / (float) step, fz = (z - j * step) / (float) step;
                raw[x * N + z] = (coarse[i][j] * (1 - fx) + coarse[i + 1][j] * fx) * (1 - fz) + (coarse[i][j + 1] * (1 - fx) + coarse[i + 1][j + 1] * fx) * fz;
            }
        float[] base = blur(blur(raw, 7), 7);
        plan(base, raw);
    }

    // ---- turning the drawn plan ----

    /** A point of the drawn plan turned as this town stands. */
    double[] turn(double x, double z) {
        return turned(x, z);
    }

    private double[] turned(double x, double z) {
        if (site.turn() > 3) x = -x;
        return switch (site.turn() & 3) {
            case 1 -> new double[] {-z, x};
            case 2 -> new double[] {-x, -z};
            case 3 -> new double[] {z, -x};
            default -> new double[] {x, z};
        };
    }

    private double[][] line(Way w) {
        double[][] p = Arrays.stream(w.points).map(q -> turned(q[0], q[1])).toArray(double[][]::new);
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i + 1 < p.length; i++) { // Catmull-Rom, a sample every half block or so
            double[] a = p[Math.max(0, i - 1)], b = p[i], c = p[i + 1], e = p[Math.min(p.length - 1, i + 2)];
            int n = Math.max(2, (int) (Math.hypot(c[0] - b[0], c[1] - b[1]) * 2));
            boolean straight = b[0] == c[0] || b[1] == c[1];
            for (int k = 0; k < n; k++) {
                double t = k / (double) n;
                double[] s = new double[2];
                for (int d = 0; d < 2; d++)
                    s[d] = straight ? b[d] + (c[d] - b[d]) * t : 0.5 * (2 * b[d] + (c[d] - a[d]) * t + (2 * a[d] - 5 * b[d] + 4 * c[d] - e[d]) * t * t + (3 * b[d] - a[d] - 3 * c[d] + e[d]) * t * t * t);
                out.add(s);
            }
        }
        out.add(p[p.length - 1]);
        return out.toArray(double[][]::new);
    }

    /** The wall's corners, clockwise from the north; each gate in the middle of a straight stretch of its own. */
    private static double[][] wallLine() {
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            if (i % 6 == 0) {
                int q = i / 6, sx = q == 1 ? 1 : q == 3 ? -1 : 0, sz = q == 0 ? -1 : q == 2 ? 1 : 0;
                for (int s : new int[] {-1, 1}) out.add(new double[] {sx * GATE - sz * s * GATE_HALF, sz * GATE + sx * s * GATE_HALF});
            } else {
                double a = Math.toRadians(i * 15);
                out.add(new double[] {Math.round(RADII[i] * Math.sin(a)), Math.round(-RADII[i] * Math.cos(a))});
            }
        }
        return out.toArray(double[][]::new);
    }

    /** Signed distance from the wall's line, positive outside. */
    double past(double x, double z) {
        double best = Double.MAX_VALUE;
        boolean in = false;
        for (int i = 0, j = wall.length - 1; i < wall.length; j = i++) {
            double ax = wall[j][0], az = wall[j][1], bx = wall[i][0] - ax, bz = wall[i][1] - az;
            double t = Math.clamp(((x - ax) * bx + (z - az) * bz) / (bx * bx + bz * bz), 0, 1);
            best = Math.min(best, Math.hypot(x - ax - t * bx, z - az - t * bz));
            if (wall[i][1] > z != az > z && x < bx * (z - az) / bz + ax) in = !in;
        }
        return in ? -best : best;
    }

    // ---- columns ----

    private static int at(int x, int z) {
        return (x + R) * N + z + R;
    }

    static boolean holds(int x, int z) {
        return x >= -R && x <= R && z >= -R && z <= R;
    }

    /** The first free y over the ground at local x, z (on a half slab: over the full block under it). */
    public int ground(int x, int z) {
        return Math.floorDiv(h2[at(x, z)], 2);
    }

    int half(int x, int z) {
        return h2[at(x, z)];
    }

    byte kind(int x, int z) {
        return holds(x, z) ? kind[at(x, z)] : WILD;
    }

    int which(int x, int z) {
        return which[at(x, z)];
    }

    /** The first free y over the water at local x, z, or NONE where it is dry. */
    int water(int x, int z) {
        return holds(x, z) ? water.getOrDefault(at(x, z), NONE) : NONE;
    }

    /** Where a road comes in from outside, at the end of each gate's own (world): {x, z, way out x, way out z, walk height}. */
    public int[][] gates() {
        int[][] out = new int[4][];
        for (int q = 0; q < 4; q++) {
            int dx = q == 1 ? 1 : q == 3 ? -1 : 0, dz = q == 0 ? -1 : q == 2 ? 1 : 0;
            out[q] = new int[] {cx + dx * 396, cz + dz * 396, dx, dz, ground(dx * 396, dz * 396)};
        }
        return out;
    }

    private TownWall built;

    /** The wall round it, with its towers and gatehouses (world coordinates). */
    synchronized TownWall wall() {
        if (built == null) {
            double[][] corners = Arrays.stream(wall).map(p -> new double[] {p[0] + cx, p[1] + cz}).toArray(double[][]::new);
            boolean[] tower = new boolean[corners.length];
            List<Integer> gates = new ArrayList<>();
            for (int i = 0; i < corners.length; i++) // each gate's two corners follow on one another, then five towers
                if (i % 7 == 0) gates.add(i);
                else tower[i] = i % 7 != 1;
            built = new TownWall(corners, tower, gates.stream().mapToInt(i -> i).toArray(), (x, z) -> ground(x - cx, z - cz),
                    (x, z) -> kind(x - cx, z - cz) == WATER ? water(x - cx, z - cz) : NONE, arms, site.seed());
        }
        return built;
    }

    /** Inside the wall's line (world x, z). */
    public boolean inside(int wx, int wz) {
        int x = wx - cx, z = wz - cz;
        return holds(x, z) && past(x, z) < 0;
    }

    private static double smooth(double a, double b, double v) {
        double t = Math.clamp((v - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float[] blur(float[] in, int r) {
        float[] mid = new float[in.length], out = new float[in.length];
        for (int x = 0; x < N; x++) {
            double sum = 0;
            int n = 0;
            for (int z = -r; z < N; z++) {
                if (z + r < N) { sum += in[x * N + z + r]; n++; }
                if (z - r - 1 >= 0) { sum -= in[x * N + z - r - 1]; n--; }
                if (z >= 0) mid[x * N + z] = (float) (sum / n);
            }
        }
        for (int z = 0; z < N; z++) {
            double sum = 0;
            int n = 0;
            for (int x = -r; x < N; x++) {
                if (x + r < N) { sum += mid[(x + r) * N + z]; n++; }
                if (x - r - 1 >= 0) { sum -= mid[(x - r - 1) * N + z]; n--; }
                if (x >= 0) out[x * N + z] = (float) (sum / n);
            }
        }
        return out;
    }

    /** Smooth noise 0..1, {@code s} blocks to a wave. */
    double noise(double x, double z, double s, int salt) {
        x /= s;
        z /= s;
        int gx = (int) Math.floor(x), gz = (int) Math.floor(z);
        double fx = x - gx, fz = z - gz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = hash(gx, gz, salt), b = hash(gx + 1, gz, salt), c = hash(gx, gz + 1, salt), d = hash(gx + 1, gz + 1, salt);
        return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
    }

    double hash(int x, int z, int salt) {
        long h = site.seed() + x * 341873128712L + z * 132897987541L + salt * 0x9E3779B97F4A7C15L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) >>> 40) / (double) (1 << 24);
    }

    // ---- the plan ----

    /** Level ground something stands on: {x0, z0, x1, z1, walk height in half blocks}. */
    private final List<int[]> pins = new ArrayList<>();
    private static final int FREE = Integer.MIN_VALUE / 2;

    /** The level nearest {@code want} that no other level ground is too near to be reached from at half a block a block. */
    private int level(int[] b, int want) {
        int lo = -10000, hi = 10000;
        for (int[] p : pins) {
            int gap = Math.max(0, Math.max(p[0] - b[2], b[0] - p[2])) + Math.max(0, Math.max(p[1] - b[3], b[1] - p[3]));
            if (gap > 300) continue;
            lo = Math.max(lo, p[4] - gap);
            hi = Math.min(hi, p[4] + gap);
        }
        int v = Math.max(lo, Math.min(hi, want));
        return lo > hi ? NONE : (v & 1) == 0 ? v : v + 1 <= hi ? v + 1 : v - 1 >= lo ? v - 1 : NONE;
    }

    private int[] pin(int x0, int z0, int x1, int z1, int want) {
        int[] b = {x0, z0, x1, z1, 0};
        b[4] = level(b, want);
        if (b[4] == NONE) return null;
        pins.add(b);
        return b;
    }

    private int[] box(int[] middle, int grow) {
        double[] c = turned(middle[0], middle[1]);
        boolean swap = (site.turn() & 1) == 1;
        int w = (swap ? middle[3] : middle[2]) / 2 + grow, d = (swap ? middle[2] : middle[3]) / 2 + grow;
        return new int[] {(int) Math.round(c[0]) - w, (int) Math.round(c[1]) - d, (int) Math.round(c[0]) + w, (int) Math.round(c[1]) + d};
    }

    /** Paints a kind along a line, {@code width} across. */
    private void stroke(double[][] line, double width, byte k, int value, java.util.function.BiPredicate<Integer, Integer> where) {
        int r = (int) Math.ceil(width / 2);
        for (double[] p : line) {
            int px = (int) Math.round(p[0]), pz = (int) Math.round(p[1]);
            for (int x = px - r; x <= px + r; x++)
                for (int z = pz - r; z <= pz + r; z++)
                    if (holds(x, z) && Math.hypot(x - p[0], z - p[1]) <= width / 2 && where.test(x, z)) {
                        kind[at(x, z)] = k;
                        which[at(x, z)] = (short) value;
                    }
        }
    }

    private void plan(float[] base, float[] raw) {
        int[] want = new int[N * N];
        for (int i = 0; i < want.length; i++) want[i] = Math.round(2 * base[i]);
        // the wall's own strip, and what lies outside it
        for (int x = -R; x <= R; x++)
            for (int z = -R; z <= R; z++) {
                double p = Math.hypot(x, z) < 320 ? -30 : past(x, z);
                kind[at(x, z)] = p > 3.5 ? WILD : p > -3.5 ? WALL : p > -13 ? RING : GRASS;
            }
        // level places first: the gates, the castle, the square before it
        int[][] gatePads = new int[4][];
        for (int q = 0; q < 4; q++) {
            int sx = q == 1 ? 1 : q == 3 ? -1 : 0, sz = q == 0 ? -1 : q == 2 ? 1 : 0, x = sx * GATE, z = sz * GATE, u = GATE_HALF + 4;
            gatePads[q] = pin(x - (sx == 0 ? u : PAD), z - (sx == 0 ? PAD : u), x + (sx == 0 ? u : PAD), z + (sx == 0 ? PAD : u), want[at(x, z)]);
        }
        double mean = 0;
        int n = 0;
        for (int x = -60; x <= 60; x += 4) for (int z = -60; z <= 56; z += 4) { mean += base[at(x, z)]; n++; }
        int court = 2 * (int) Math.round(mean / n + 1);
        int[] c0 = box(new int[] {0, -3, 134, 128}, 0);
        pin(c0[0], c0[1], c0[2], c0[3], court);
        for (int x = c0[0]; x <= c0[2]; x++) for (int z = c0[1]; z <= c0[3]; z++) kind[at(x, z)] = COURT;
        // the castle stands on the court, its gate toward the square
        buildings.add(new Building("castle", 0, 0, 1, 1, 70, Rotation.values()[site.turn() & 3], 0, m -> TownCastle.build(m, site.seed())));
        double[] sq = turned(0, SQUARE_Z);
        int[] sb = box(new int[] {0, SQUARE_Z, 2 * SQUARE_RX, 2 * SQUARE_RZ}, 0);
        pin(sb[0], sb[1], sb[2], sb[3], want[at((int) sq[0], (int) sq[1])]);

        // the brook runs from whichever end stands higher, never uphill
        double[][] brook = line(BROOK);
        int L = brook.length;
        if (want[near(brook[0])] < want[near(brook[L - 1])]) for (int i = 0; i < L / 2; i++) { double[] t = brook[i]; brook[i] = brook[L - 1 - i]; brook[L - 1 - i] = t; }
        int[] fall = new int[L];
        int low = want[near(brook[0])] / 2 - 1;
        for (int i = 0; i < L; i++) fall[i] = low = Math.min(low, want[near(brook[i])] / 2 - 1);
        for (int i = 0; i < L; i += 6) pins.add(new int[] {(int) brook[i][0] - 7, (int) brook[i][1] - 7, (int) brook[i][0] + 7, (int) brook[i][1] + 7, 2 * fall[i]});
        for (int i = 0; i < L; i++) wet(brook[i], i < 16 || i > L - 16 ? 5.5 : 4.5, fall[i]);
        int[] pb = box(POND, 1);
        int[] pond = pin(pb[0] - 1, pb[1] - 1, pb[2] + 1, pb[3] + 1, want[at((pb[0] + pb[2]) / 2, (pb[1] + pb[3]) / 2)]);
        if (pond != null) for (int x = pb[0]; x <= pb[2]; x++) for (int z = pb[1]; z <= pb[3]; z++) {
            double ex = (x - (pb[0] + pb[2]) / 2.0) / ((pb[2] - pb[0]) / 2.0), ez = (z - (pb[1] + pb[3]) / 2.0) / ((pb[3] - pb[1]) / 2.0);
            if (ex * ex + ez * ez <= 1 - 0.16 * noise(x, z, 5, 3)) {
                kind[at(x, z)] = WATER;
                water.put(at(x, z), pond[4] / 2);
            }
        }

        // the roads; over the brook each on a bridge
        for (Way w : ROADS) {
            double[][] l = line(w);
            roads.put(w.name, l);
            stroke(l, w.width, w.width > 4 ? ROAD : LANE, 0, (x, z) -> {
                byte k = kind[at(x, z)];
                return k == GRASS || k == RING || k == WALL || k == WILD || k == LANE;
            });
            for (int i = 0; i < l.length; i += 2) { // where its middle comes to water: a straight way over, from bank to bank
                if (kind[near(l[i])] != WATER) continue;
                int a = i, b = i;
                while (a > 0 && wetAround(l[a])) a--;
                while (b < l.length - 1 && wetAround(l[b])) b++;
                bridge(l[a], l[b], w.width, water.getOrDefault(near(l[i]), 0));
                i = b;
            }
        }
        for (int x = sb[0]; x <= sb[2]; x++)
            for (int z = sb[1]; z <= sb[3]; z++) {
                double ex = (x - sq[0]) / ((sb[2] - sb[0]) / 2.0), ez = (z - sq[1]) / ((sb[3] - sb[1]) / 2.0);
                if (ex * ex * ex * ex + ez * ez * ez * ez <= 1) kind[at(x, z)] = SQUARE;
            }
        int[] h = relaxed(want);

        // what the land is for
        area(CHURCHYARD, GRAVES, 0, h);
        area(PASTURE_AT, PASTURE, 0, h);
        area(VINES_AT, VINES, 0, h);
        area(ORCHARD_AT, ORCHARD, 0, h);
        TownBuildings.works(this, h);
        for (int i = 0; i < FIELDS.length; i++) area(FIELDS[i], FIELD, i, h);
        rows(h);
        h = relaxed(want);
        level(h);
        h = relaxed(h);
        for (Building b : buildings) {
            int[] f = b.box(0);
            b.floor = Math.floorDiv(h[at((f[0] + f[2]) / 2, (f[1] + f[3]) / 2)], 2);
        }
        // past the wall the ground goes back into the land it stands in
        for (int x = -R; x <= R; x++)
            for (int z = -R; z <= R; z++) {
                int i = at(x, z);
                double p = Math.hypot(x, z) < 330 ? -20 : past(x, z);
                double w = smooth(17, 42, p);
                double own = smooth(30, 44, p); // the land's bumps come back last of all, so the road out stays even
                h2[i] = (short) Math.round(h[i] * (1 - w) + 2 * (base[i] * (1 - own) + raw[i] * own) * w);
                if (p > 46 && kind[i] == WILD) h2[i] = Short.MIN_VALUE;
            }
        TownBuildings.dress(this);
        woods();
    }

    private static int near(double[] p) {
        return at((int) Math.clamp(Math.round(p[0]), -R, R), (int) Math.clamp(Math.round(p[1]), -R, R));
    }

    private void wet(double[] p, double r, int level) {
        int q = (int) Math.ceil(r) + 1;
        for (int x = (int) p[0] - q; x <= p[0] + q; x++)
            for (int z = (int) p[1] - q; z <= p[1] + q; z++)
                if (holds(x, z) && Math.hypot(x - p[0], z - p[1]) <= r + noise(x, z, 6, 7) - 0.5) {
                    kind[at(x, z)] = WATER;
                    water.merge(at(x, z), level, Math::min);
                }
    }

    private boolean wetAround(double[] p) {
        int x = (int) Math.round(p[0]), z = (int) Math.round(p[1]);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (holds(x + dx, z + dz) && water.containsKey(at(x + dx, z + dz))) return true;
        return false;
    }

    /** A stone bridge of the road from a to b: level, two blocks over the banks, its ends running out on them. */
    private void bridge(double[] a, double[] b, int width, int water) {
        double l = Math.max(1, Math.hypot(b[0] - a[0], b[1] - a[1])), ux = (b[0] - a[0]) / l, uz = (b[1] - a[1]) / l;
        int r = (int) l + width;
        for (int x = (int) a[0] - r; x <= a[0] + r; x++)
            for (int z = (int) a[1] - r; z <= a[1] + r; z++) {
                double t = (x - a[0]) * ux + (z - a[1]) * uz, s = Math.abs((x - a[0]) * uz - (z - a[1]) * ux);
                if (!holds(x, z) || t < -0.5 || t > l + 0.5 || s > width / 2.0 + 1.2) continue;
                kind[at(x, z)] = BRIDGE;
                which[at(x, z)] = (short) (s > width / 2.0 + 0.2 ? 1 : 0); // 1: under the parapet
                pins.add(new int[] {x, z, x, z, 2 * water + 4});
            }
    }

    /** The roads' and lanes' ground made level across, each cell as high as the middle of the road beside it. */
    private void level(int[] h) {
        int[] out = h.clone();
        for (Way w : ROADS) {
            double[][] l = roads.get(w.name);
            double[] mid = new double[l.length];
            for (int i = 0; i < l.length; i++) { // the middle's height, its bumps taken off
                double sum = 0;
                int n = 0;
                for (int k = Math.max(0, i - 16); k <= Math.min(l.length - 1, i + 16); k++, n++) sum += h[near(l[k])];
                mid[i] = sum / n;
            }
            double[] best = new double[N * N];
            Arrays.fill(best, 1e9);
            int r = w.width / 2 + 2;
            for (int i = 0; i < l.length; i++)
                for (int x = (int) l[i][0] - r; x <= l[i][0] + r; x++)
                    for (int z = (int) l[i][1] - r; z <= l[i][1] + r; z++) {
                        if (!holds(x, z) || kind[at(x, z)] != ROAD && kind[at(x, z)] != LANE) continue;
                        double d = Math.hypot(x - l[i][0], z - l[i][1]);
                        if (d < best[at(x, z)]) {
                            best[at(x, z)] = d;
                            out[at(x, z)] = (int) Math.round(mid[i]);
                        }
                    }
        }
        System.arraycopy(out, 0, h, 0, h.length);
    }

    /** The ground nearest {@code want} with every {@link #pins pinned} place at its level and no slope over half a block a block. */
    private int[] relaxed(int[] want) {
        int[] h = want.clone(), low = new int[h.length];
        Arrays.fill(low, FREE);
        for (int[] p : pins)
            for (int x = Math.max(-R, p[0]); x <= Math.min(R, p[2]); x++)
                for (int z = Math.max(-R, p[1]); z <= Math.min(R, p[3]); z++) {
                    int i = at(x, z);
                    boolean brook = water.containsKey(i) && kind[i] == WATER;
                    h[i] = brook ? Math.min(h[i], p[4]) : p[4];
                    if (!brook) low[i] = Math.max(low[i], p[4]);
                }
        for (var e : water.entrySet()) if (kind[e.getKey()] == WATER) {
            h[e.getKey()] = 2 * e.getValue();
            low[e.getKey()] = FREE;
        }
        sweep(h, 1);
        sweep(low, -1);
        for (int i = 0; i < h.length; i++) h[i] = Math.max(h[i], low[i]);
        return h;
    }

    /** s 1: lowers every cell to at most a half block over its neighbours; -1: raises it to at most that under them. */
    private static void sweep(int[] a, int s) {
        for (int x = 0; x < N; x++)
            for (int z = 0; z < N; z++) {
                int i = x * N + z, v = a[i] * s;
                if (x > 0) v = Math.min(v, a[i - N] * s + 1);
                if (z > 0) v = Math.min(v, a[i - 1] * s + 1);
                a[i] = v * s;
            }
        for (int x = N - 1; x >= 0; x--)
            for (int z = N - 1; z >= 0; z--) {
                int i = x * N + z, v = a[i] * s;
                if (x < N - 1) v = Math.min(v, a[i + N] * s + 1);
                if (z < N - 1) v = Math.min(v, a[i + 1] * s + 1);
                a[i] = v * s;
            }
    }

    /** Turns the free ground of a drawn area over to a use, its edge softened and never less than two from anything else. */
    private void area(int[] middle, byte k, int value, int[] h) {
        int[] b = box(middle, 0);
        for (int x = b[0]; x <= b[2]; x++)
            for (int z = b[1]; z <= b[3]; z++) {
                int in = Math.min(Math.min(x - b[0], b[2] - x), Math.min(z - b[1], b[3] - z));
                if (in < 3 * noise(x, z, 11, 20 + value) - 0.8 || !holds(x, z) || kind(x, z) != GRASS || !clear(x - 2, z - 2, x + 2, z + 2, k)) continue;
                if (past(x, z) > -16) continue;
                kind[at(x, z)] = k;
                which[at(x, z)] = (short) value;
            }
    }

    /** Whether the box holds nothing but open grass (or {@code also}). */
    boolean clear(int x0, int z0, int x1, int z1, byte also) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (kind(x, z) != GRASS && kind(x, z) != also) return false;
        return true;
    }

    /** A building to stand somewhere: its plot and how far its blocks may reach past it, its door's column, and what draws it. */
    record Wish(String name, int w, int d, int reach, int door, Consumer<Medieval> draw) {}

    /**
     * Sets a building down as near plan x, z as it fits, its front to a road {@code from}..{@code to} blocks off, and a path
     * from its door to it. Null where there is no room within {@code shift}.
     */
    Building place(Wish w, double px, double pz, int shift, int from, int to, int[] h) {
        double[] c = turned(px, pz);
        return placeAt(w, (int) Math.round(c[0]), (int) Math.round(c[1]), shift, from, to, h, null);
    }

    private Building placeAt(Wish w, int x, int z, int shift, int from, int to, int[] h, Rotation only) {
        for (int s = 0; s <= shift; s++) {
            Building best = null;
            int least = Integer.MAX_VALUE, length = 0;
            for (int i = 0; i < Math.max(1, 8 * s); i++) { // the ring s steps of two out
                int dx = s == 0 ? 0 : i < 2 * s ? -s + i : i < 4 * s ? s : i < 6 * s ? s - (i - 4 * s) : -s;
                int dz = s == 0 ? 0 : i < 2 * s ? -s : i < 4 * s ? -s + (i - 2 * s) : i < 6 * s ? s : s - (i - 6 * s);
                for (Rotation r : only != null ? new Rotation[] {only} : Rotation.values()) {
                    BlockPos mid = new BlockPos(w.w / 2, 0, w.d / 2).rotate(r);
                    Building b = new Building(w.name, x + 2 * dx - mid.getX(), z + 2 * dz - mid.getZ(), w.w, w.d, w.reach, r, w.door, w.draw);
                    int[] f = b.box(1);
                    if (!clear(f[0], f[1], f[2], f[3], GRASS)) continue;
                    int way = toRoad(b, from, to);
                    if (way < 0) continue;
                    int cost = way + (int) (hash(b.ax, b.az, 31) * 3);
                    if (cost < least) {
                        least = cost;
                        best = b;
                        length = way;
                    }
                }
            }
            if (best == null) continue;
            int[] f = best.box(1);
            BlockPos road = best.cell(w.door, -1 - length);
            if (pin(f[0], f[1], f[2], f[3], h[at(road.getX(), road.getZ())]) == null) continue;
            return settle(best, w, length);
        }
        return null;
    }

    /** Gives a building its plot and the path from its door to the road {@code length} off. */
    private Building settle(Building best, Wish w, int length) {
        int[] f = best.box(1);
        for (int gx = f[0]; gx <= f[2]; gx++) for (int gz = f[1]; gz <= f[3]; gz++) {
            if (kind[at(gx, gz)] == WATER) continue;
            kind[at(gx, gz)] = PLOT;
            which[at(gx, gz)] = (short) (gx == f[0] || gx == f[2] || gz == f[1] || gz == f[3] ? 1 : 0);
        }
        for (int k = 0; k <= length; k++) // two wide, from the step to the road
            for (int side = 0; side <= 1; side++) {
                BlockPos p = best.cell(w.door + (w.door * 2 < w.w ? side : -side), -1 - k);
                byte was = kind(p.getX(), p.getZ());
                if (was == GRASS || was == PLOT) kind[at(p.getX(), p.getZ())] = PATH;
            }
        buildings.add(best);
        return best;
    }

    /**
     * Sets a building down with its back to the brook or the pond, its ground one block over the water: plan px, pz is the
     * middle of its back edge, its front north or {@code south}. Behind it the water is made to reach from {@code from} to
     * {@code to} (its own z). Null where the plot is not free.
     */
    Building byWater(Wish w, double px, double pz, boolean south, int from, int to) {
        double[] c = turned(px, pz);
        Rotation r = Rotation.values()[site.turn() & 3 ^ (south ? 2 : 0)];
        BlockPos back = new BlockPos(w.w / 2, 0, w.d - 1).rotate(r);
        Building b = new Building(w.name, (int) Math.round(c[0]) - back.getX(), (int) Math.round(c[1]) - back.getZ(), w.w, w.d, w.reach, r, w.door, w.draw);
        BlockPos wet = b.cell(w.w / 2, (from + to) / 2);
        int level = water(wet.getX(), wet.getZ());
        int[] f = b.box(1);
        for (int x = f[0]; x <= f[2]; x++) for (int z = f[1]; z <= f[3]; z++) if (kind(x, z) != GRASS && kind(x, z) != WATER) return null;
        int length = toRoad(b, 2, 40);
        if (level == NONE || length < 0) return null;
        f = b.box(0);
        pins.add(new int[] {f[0], f[1], f[2], f[3], 2 * level + 2});
        for (int x = f[0]; x <= f[2]; x++) for (int z = f[1]; z <= f[3]; z++) if (water.remove(at(x, z)) != null) kind[at(x, z)] = GRASS;
        for (int x = 0; x < w.w; x++) for (int z = from; z <= to; z++) {
            BlockPos p = b.cell(x, z);
            kind[at(p.getX(), p.getZ())] = WATER;
            water.put(at(p.getX(), p.getZ()), level);
        }
        return settle(b, w, length);
    }

    /** Steps straight out from the door to a road, {@code from}..{@code to} of them over open ground; -1: none. */
    private int toRoad(Building b, int from, int to) {
        for (int k = 0; k <= to; k++) {
            BlockPos p = b.cell(Math.max(0, Math.min(b.w - 1, doorOf(b))), -1 - k);
            byte at = kind(p.getX(), p.getZ());
            if (at == ROAD || at == LANE || at == SQUARE) return k >= from ? k : -1;
            if (at != GRASS && at != PATH) return -1;
        }
        return -1;
    }

    private static int doorOf(Building b) {
        for (int x = 0; x < b.w; x++) {
            BlockPos p = b.cell(x, -1);
            if (p.getX() == b.doorX && p.getZ() == b.doorZ) return x;
        }
        return b.w / 2;
    }

    /** The homes, in rows along their roads, each with a garden behind it where there is room. */
    private void rows(int[] h) {
        for (Row row : ROWS) {
            double[][] l = roads.get(row.road);
            Way w = ROADS.stream().filter(r -> r.name.equals(row.road)).findFirst().orElseThrow();
            double[][] drawn = new double[l.length][];
            for (int i = 0; i < l.length; i++) drawn[i] = back(l[i]);
            for (int side = -1; side <= 1; side += 2)
                for (int i = side > 0 ? row.every : 4; i < l.length - 4; i += 3) {
                    if (drawn[i][0] < row.x0 || drawn[i][0] > row.x1 || drawn[i][1] < row.z0 || drawn[i][1] > row.z1) continue;
                    double dx = l[i + 4][0] - l[i - 4][0], dz = l[i + 4][1] - l[i - 4][1], len = Math.max(0.1, Math.hypot(dx, dz));
                    double nx = -dz / len * side, nz = dx / len * side;
                    Wish home = TownBuildings.home(row.look, random);
                    double off = w.width / 2.0 + 3 + home.d / 2.0 + random.nextInt(3);
                    Rotation r = Math.abs(nx) > Math.abs(nz) ? nx > 0 ? Rotation.COUNTERCLOCKWISE_90 : Rotation.CLOCKWISE_90 : nz > 0 ? Rotation.NONE : Rotation.CLOCKWISE_180;
                    Building b = placeAt(home, (int) Math.round(l[i][0] + nx * off), (int) Math.round(l[i][1] + nz * off), 1, 2, 9, h, r);
                    if (b == null) continue;
                    garden(b, row.look == 0 ? 5 : 8);
                    // close together round the square, farther and farther apart out on the land
                    double out = Math.clamp((Math.hypot(drawn[i][0], drawn[i][1] - SQUARE_Z) - 60) / 90, 0, 1);
                    i += (int) (2 * row.every * (1 + 1.7 * out)) - 6;
                }
        }
    }

    /** A point of the turned plan as drawn on the map. */
    private double[] back(double[] p) {
        double x = p[0], z = p[1];
        double[] q = switch (site.turn() & 3) {
            case 1 -> new double[] {z, -x};
            case 2 -> new double[] {-x, -z};
            case 3 -> new double[] {-z, x};
            default -> new double[] {x, z};
        };
        if (site.turn() > 3) q[0] = -q[0];
        return q;
    }

    private void garden(Building b, int deep) {
        int made = 0;
        for (int z = b.d + 1; z <= b.d + deep; z++) {
            for (int x = 0; x < b.w; x++) {
                BlockPos p = b.cell(x, z);
                if (kind(p.getX(), p.getZ()) != GRASS) return;
            }
            made++;
            for (int x = 0; x < b.w; x++) {
                BlockPos p = b.cell(x, z);
                kind[at(p.getX(), p.getZ())] = GARDEN;
                which[at(p.getX(), p.getZ())] = (short) buildings.size();
            }
        }
    }

    /** Groves where the land is left to itself, single trees here and there, the orchard's and the churchyard's. */
    private void woods() {
        for (int x = -340; x <= 340; x += 6)
            for (int z = -340; z <= 340; z += 6) {
                int tx = x + (int) (hash(x, z, 41) * 6), tz = z + (int) (hash(x, z, 42) * 6);
                double wild = noise(tx, tz, 70, 43) * 0.7 + noise(tx, tz, 24, 44) * 0.3 + 0.10 * Math.hypot(tx, tz) / 350;
                if (wild < 0.60 && hash(tx, tz, 45) > 0.05 || !clear(tx - 4, tz - 4, tx + 4, tz + 4, GRASS) || past(tx, tz) > -18) continue;
                trees.add(new int[] {tx, tz, 0});
            }
        int[] o = box(ORCHARD_AT, -3), y = box(CHURCHYARD, -4);
        for (int x = o[0]; x <= o[2]; x += 7) for (int z = o[1]; z <= o[3]; z += 7) if (kind(x, z) == ORCHARD) trees.add(new int[] {x, z, 1});
        for (int[] p : new int[][] {{y[0], y[1]}, {y[2], y[1]}, {y[0], y[3]}}) if (kind(p[0], p[1]) == GRAVES) trees.add(new int[] {p[0], p[1], 2});
    }

    // ---- drawing ----

    /** Something small drawn at local x, z (a lamp, a stall), its own plot of nothing. */
    void set(int x, int z, Rotation r, int reach, Consumer<Medieval> draw) {
        Building b = new Building("", x, z, 1, 1, reach, r, 0, draw);
        b.floor = ground(x, z);
        small.add(b);
    }

    /** Every building or small thing that may have a block in the box (local). */
    List<Building> touching(int x0, int z0, int x1, int z1) {
        List<Building> out = new ArrayList<>();
        for (List<Building> all : List.of(buildings, small))
            for (Building b : all) {
                int[] f = b.box(b.reach);
                if (f[0] <= x1 && f[2] >= x0 && f[1] <= z1 && f[3] >= z0) out.add(b);
            }
        return out;
    }

    /** A building's blocks in the world; kept as long as there is memory to spare. */
    Drawn drawn(Building b) {
        synchronized (b) {
            Drawn d = b.drawn == null ? null : b.drawn.get();
            if (d != null) return d;
            Medieval m = new Medieval();
            m.arms = arms;
            b.draw.accept(m.at(new BlockPos(cx + b.ax, b.floor, cz + b.az), b.turn));
            Map<Long, List<Map.Entry<BlockPos, BlockState>>> by = new HashMap<>();
            for (var e : m.blocks.entrySet()) by.computeIfAbsent(ChunkPos.pack(e.getKey()), k -> new ArrayList<>()).add(e);
            b.drawn = new java.lang.ref.SoftReference<>(d = new Drawn(m, by));
            return d;
        }
    }

    /** A tree's blocks (world coordinates), standing at local x, z. */
    void tree(int[] t, CapitalParade.Put put) {
        CapitalParade.tree(put, cx + t[0], ground(t[0], t[1]) - 1, cz + t[1], site.seed() + t[0] * 7919L + t[1], false);
    }

    private Map<Integer, int[]> fieldGates;
    private Map<Integer, List<int[]>> fieldPaths;

    /** Each field's gap in its fence (local x, z, by field number): the edge cell with the shortest way over open grass to a road, lane or path. */
    synchronized Map<Integer, int[]> fieldGates() {
        if (fieldGates != null) return fieldGates;
        // outward from every way over open ground: how far, and the step back toward the way
        int[] dist = new int[N * N], back = new int[N * N];
        Arrays.fill(dist, Integer.MAX_VALUE);
        java.util.ArrayDeque<Integer> open = new java.util.ArrayDeque<>();
        for (int i = 0; i < N * N; i++) {
            byte k = kind[i];
            if (k == ROAD || k == LANE || k == PATH || k == SQUARE) {
                dist[i] = 0;
                back[i] = -1;
                open.add(i);
            }
        }
        int[] steps = {N, -N, 1, -1};
        while (!open.isEmpty()) {
            int i = open.poll();
            for (int s : steps) {
                int j = i + s;
                if (j < 0 || j >= N * N || Math.abs(j / N - i / N) + Math.abs(j % N - i % N) != 1 || dist[j] != Integer.MAX_VALUE) continue;
                if (kind[j] != GRASS && kind[j] != RING) continue;
                dist[j] = dist[i] + 1;
                back[j] = i;
                open.add(j);
            }
        }
        Map<Integer, int[]> gates = new HashMap<>();
        Map<Integer, Integer> best = new HashMap<>(), from = new HashMap<>();
        for (int i = 0; i < N * N; i++) {
            if (kind[i] != FIELD) continue;
            for (int s : steps) {
                int j = i + s;
                if (j < 0 || j >= N * N || Math.abs(j / N - i / N) + Math.abs(j % N - i % N) != 1 || dist[j] == Integer.MAX_VALUE) continue;
                if (dist[j] < best.getOrDefault((int) which[i], Integer.MAX_VALUE)) {
                    best.put((int) which[i], dist[j]);
                    gates.put((int) which[i], new int[] {i / N - R, i % N - R});
                    from.put((int) which[i], j);
                }
            }
        }
        Map<Integer, List<int[]>> paths = new HashMap<>();
        from.forEach((w, j) -> {
            List<int[]> p = new ArrayList<>();
            for (int c = j; c >= 0; c = back[c]) p.add(new int[] {c / N - R, c % N - R});
            paths.put(w, p);
        });
        fieldPaths = paths;
        return fieldGates = gates;
    }

    /** The way in to each field: cells from just outside its gate to the road, lane or path it is reached from. */
    Map<Integer, List<int[]>> fieldPaths() {
        fieldGates();
        return fieldPaths;
    }

    /** Whether local x, z lies in a field's gap (its gate cell and the cells beside it). */
    boolean fieldGate(int x, int z) {
        int[] g = kind(x, z) == FIELD ? fieldGates().get(which(x, z)) : null;
        return g != null && Math.abs(g[0] - x) <= 1 && Math.abs(g[1] - z) <= 1;
    }

    /** Beds in all its houses. */
    public int beds() {
        return buildings.stream().mapToInt(b -> { // the kit's households count theirs, the other buildings mark them as posts
            Medieval m = drawn(b).plan;
            return Math.max(m.beds, (int) m.posts.stream().filter(p -> p.job().startsWith("bed_")).count());
        }).sum();
    }

    static CapitalKit.Spec spec(int w, int d, int storeys, int ground, boolean gable, boolean stone, int jetty, int pitch, int roof, CapitalKit.Front front, boolean hoist,
            boolean dormers, boolean chimney, boolean rich, CapitalKit.Style style, long seed) {
        return new CapitalKit.Spec(w, d, storeys, ground, gable, stone, jetty, pitch, roof, front, hoist, dormers, chimney, rich, 0, seed, style);
    }
}
