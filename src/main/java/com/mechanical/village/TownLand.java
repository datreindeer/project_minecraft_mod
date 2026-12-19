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
    public static final int NONE = Integer.MIN_VALUE;
    /** What covers a column. */
    static final byte WILD = 0, GRASS = 1, ROAD = 2, LANE = 3, PATH = 4, SQUARE = 5, FIELD = 6, WATER = 7, GRAVES = 8, GARDEN = 9, PLOT = 10, COURT = 11,
            ORCHARD = 12, PASTURE = 13, VINES = 14, BRIDGE = 15, WALL = 16, RING = 17, GREEN = 18;
    static final int GATE_HALF = 16;
    /** Level ground before and behind a gate. */
    private static final int PAD = 14;

    private record Way(String name, int width, double[][] points) {}

    private static Way way(String name, int width, double... p) {
        double[][] out = new double[p.length / 2][];
        for (int i = 0; i < out.length; i++) out[i] = new double[] {p[2 * i], p[2 * i + 1]};
        return new Way(name, width, out);
    }

    /** Homes along a road: between which x and z, how far apart, and what kind (0 the town's timber houses, 1 cottages, 2 stone, 3 a poor village's). */
    private record Row(String road, int x0, int x1, int z0, int z1, int every, int look) {}

    /**
     * A drawn plan (docs/town-lands-plan.md): the line of its wall (a village: of its edge) at each fifteenth of the round,
     * how far out its gates' roads run, the quarters they lie in (bits N, E, S, W), its brook, roads (main roads first, each
     * ending on one laid before it or in a gate), rows of homes, fields {middle x, z, width, depth} and the other land, and
     * its square (a village's green) at x 0, z {@code squareZ}.
     */
    private record Layout(String name, int[] radii, int ends, int gates, Way brook, List<Way> roads, List<Row> rows, int[][] fields, int[] pasture, int[] vines, int[] orchard,
            int[] churchyard, int[] pond, int squareZ, int squareRx, int squareRz, int[][] wells) {}

    /** The large town, as on the approved map (docs/maps/town-land-v2.png). */
    private static final Layout LARGE = new Layout("large",
            new int[] {350, 346, 352, 340, 350, 356, 350, 346, 352, 344, 350, 342, 350, 352, 344, 350, 354, 346, 350, 342, 338, 348, 352, 344}, 396, 15,
            // the brook: straight where the mills stand on its north bank
            way("brook", 9, -356, -150, -316, -130, -296, -95, -284, -40, -262, 30, -222, 95, -182, 168, -136, 214, -104, 224, -48, 224, -16, 236, 14, 240, 42, 232,
                    62, 226, 112, 226, 140, 234, 168, 244, 218, 272, 238, 285),
            List.of(way("south", 6, 0, 52, 0, 95, 6, 150, -3, 205, 0, 240, 3, 275, 6, 300, 0, 336, 0, 396),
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
                    way("mills", 4, -72, 192, -30, 188, 4, 184, 40, 188, 66, 192)),
            List.of(new Row("south", -30, 30, 118, 226, 15, 0), new Row("west", -190, -42, 90, 130, 15, 0),
                    new Row("east", 40, 176, 60, 112, 15, 0), new Row("church", -140, -84, 120, 190, 15, 0), new Row("guild", 84, 112, 116, 184, 15, 0),
                    new Row("mills", -60, 60, 180, 196, 16, 0), new Row("north", 60, 100, -60, 90, 18, 0), new Row("mine", -185, -20, -180, -90, 22, 2), new Row("barley", 44, 210, -230, -170, 21, 1),
                    new Row("meadow", 180, 262, 85, 192, 19, 1), new Row("wood", -150, -10, 245, 295, 22, 1), new Row("ridge", 100, 280, -90, -45, 24, 1),
                    new Row("fold", 108, 250, 0, 48, 24, 1), new Row("reeds", -275, -230, 130, 205, 20, 1), new Row("farms", 16, 145, 270, 292, 24, 1),
                    new Row("brookside", -262, -176, -70, -35, 23, 1), new Row("link", -175, -130, -110, 92, 23, 1), new Row("north", -20, 60, -320, -110, 26, 1),
                    new Row("south", -10, 14, 296, 330, 18, 1), new Row("west", -300, -200, 60, 130, 24, 1), new Row("east", 190, 300, 30, 80, 24, 1)),
            new int[][] {{62, -262, 54, 40}, {120, -258, 50, 40}, {178, -246, 46, 34}, {110, -160, 48, 28}, {166, -158, 44, 28}, {246, 112, 32, 44}, {286, 122, 30, 44},
                    {158, 174, 40, 44}, {204, 204, 36, 30}, {-240, -118, 40, 36}, {-316, -34, 26, 36}, {276, -134, 38, 36}, {108, 310, 36, 20}, {64, 312, 36, 24}, {122, -20, 38, 34}, {186, -20, 34, 34},
                    {-212, 34, 44, 40}, {-70, -170, 44, 36}, {222, -226, 34, 30}, {-190, 262, 34, 34}},
            new int[] {262, -20, 78, 52}, new int[] {140, -112, 48, 26}, new int[] {226, -150, 42, 42}, new int[] {-110, 34, 52, 34}, new int[] {146, 56, 27, 18}, 94, 34, 23,
            new int[][] {{-128, 128}, {114, 126}, {140, -208}, {222, 148}, {-118, -124}, {-84, 270}, {148, -60}, {-176, -30}});

    /** The smaller town: the same castle, a square, church, inn, guild and workshops in a wall half as long; the brook behind the castle. */
    private static final Layout SMALL = new Layout("small",
            new int[] {222, 218, 224, 214, 222, 228, 222, 216, 224, 216, 222, 214, 222, 224, 216, 222, 226, 218, 222, 214, 212, 220, 224, 216}, 266, 15,
            way("brook", 8, -270, -58, -222, -78, -176, -108, -128, -138, -84, -152, -30, -152, 14, -148, 58, -142, 104, -128, 150, -116, 196, -104, 270, -84),
            List.of(way("south", 6, 0, 52, 0, 92, 5, 134, -2, 176, 0, 222, 0, 266),
                    way("west", 6, 0, 92, -62, 108, -118, 98, -164, 62, -200, 10, -222, 0, -266, 0),
                    way("east", 6, 0, 92, 66, 104, 124, 86, 172, 42, 204, 4, 222, 0, 266, 0),
                    way("north", 5, 66, 104, 88, 40, 86, -40, 56, -92, 18, -150, 0, -222, 0, -266),
                    way("link", 4, -118, 98, -132, 30, -116, -52, -66, -98, 56, -92),
                    way("church", 4, -62, 108, -80, 142, -66, 172, -38, 188),
                    way("orchard", 4, 5, 134, 56, 150, 104, 144, 150, 112),
                    way("ridge", 4, 86, -40, 140, -62, 188, -58)),
            List.of(new Row("south", -26, 26, 110, 200, 20, 0), new Row("west", -175, -40, 80, 120, 22, 0), new Row("east", 30, 185, 30, 112, 28, 0),
                    new Row("church", -95, -40, 112, 192, 26, 0), new Row("north", 60, 100, -96, 92, 40, 0), new Row("link", -150, -60, -110, 96, 44, 1),
                    new Row("ridge", 90, 190, -80, -30, 40, 1), new Row("orchard", 10, 155, 100, 165, 40, 1)),
            new int[][] {{-130, -112, 40, 34}, {-70, -156, 44, 30}, {64, -158, 40, 28}, {142, -12, 36, 32}, {-172, -28, 30, 40}, {-122, 142, 36, 28}, {90, 166, 36, 24},
                    {120, -112, 34, 28}, {176, 76, 26, 36}},
            null, null, new int[] {-150, 104, 34, 30}, new int[] {-100, 34, 40, 28}, null, 92, 28, 18,
            new int[][] {{-104, 116}, {94, 124}, {-70, -84}, {136, -36}, {-140, 20}});

    /** A poor village along one street, its crofts behind the houses, fields beyond them. */
    private static final Layout STREET = new Layout("street",
            new int[] {98, 104, 108, 112, 106, 102, 104, 110, 114, 108, 100, 96, 98, 104, 110, 108, 104, 100, 106, 112, 110, 104, 98, 96}, 134, 2 | 8,
            null,
            List.of(way("street", 5, -134, 0, -108, 4, -74, 8, -40, -2, -6, 4, 28, -4, 62, 4, 94, -2, 134, 0),
                    way("croft", 3, -6, 4, -2, -30, 6, -62, 0, -88),
                    way("back", 3, 28, -4, 36, 28, 24, 62)),
            List.of(new Row("street", -104, 104, -30, 30, 18, 3), new Row("croft", -20, 20, -80, -20, 16, 3), new Row("back", 10, 50, 20, 70, 16, 3)),
            new int[][] {{-62, -54, 44, 30}, {50, -52, 40, 30}, {-56, 54, 40, 30}, {76, 54, 30, 28}, {-28, -84, 36, 20}},
            new int[] {-92, -28, 22, 26}, null, new int[] {58, -84, 30, 22}, null, null, 20, 13, 8,
            new int[][] {{-2, 18}});

    /** A poor village round its green, three lanes out to the fields. */
    private static final Layout ROUND = new Layout("round",
            new int[] {104, 100, 96, 100, 106, 110, 106, 100, 98, 102, 108, 112, 108, 102, 98, 96, 100, 106, 110, 106, 100, 96, 98, 102}, 134, 2 | 4,
            null,
            List.of(way("ring", 4, 0, -26, 22, -19, 32, 0, 22, 19, 0, 26, -22, 19, -32, 0, -22, -19, 0, -26),
                    way("south", 4, 0, 26, 5, 60, -3, 94, 0, 134),
                    way("east", 4, 32, 0, 66, 6, 98, -4, 134, 0),
                    way("field", 3, 0, -26, -6, -60, 4, -92)),
            List.of(new Row("ring", -60, 60, -60, 60, 9, 3), new Row("south", -20, 20, 30, 90, 16, 3), new Row("east", 36, 96, -20, 20, 16, 3)),
            new int[][] {{-58, -56, 40, 32}, {52, -58, 40, 30}, {-62, 52, 36, 34}, {62, 56, 38, 30}},
            new int[] {-78, 2, 26, 30}, null, new int[] {30, -88, 28, 20}, null, null, 0, 17, 12,
            new int[][] {{5, 4}});

    private static Layout layout(TownSites.Site site) {
        return switch (site.size()) {
            case TownSites.LARGE -> LARGE;
            case TownSites.SMALL -> SMALL;
            default -> (site.seed() >>> 52 & 1) == 0 ? STREET : ROUND;
        };
    }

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
    /** How far its plan reaches from its middle, and the side of its square of columns. */
    public final int R, N;
    private final Layout plan;
    /** Its gates' quarters (bits N, E, S, W): a smaller town has two or three of the four, as its seed says. */
    private final int gateBits;
    /** Inside this round every column lies inside the wall (the edge). */
    private final int inner;
    final boolean village;
    /** The climate it is built for: the temperate town, the desert's or the savanna's (TownStyle). */
    final Medieval.Style style;
    /** What its fields, gardens and orchard grow in its climate. */
    final TownCrops crops;
    /** Walk height in half blocks, what covers the column, and for a field, garden or road its number or wear. */
    private final short[] h2;
    final byte[] kind;
    private final short[] which;
    /** The brook's or pond's first free y above the water. */
    private final Map<Integer, Integer> water = new HashMap<>();
    public final List<Building> buildings = new ArrayList<>();
    final List<int[]> trees = new ArrayList<>();
    /** Small things set on the ground: {x, z, kind, seed}. */
    final List<Building> small = new ArrayList<>();
    final Map<String, double[][]> roads = new LinkedHashMap<>();
    final double[][] wall;
    private final Random random;

    /** {@code terrain}: the land's walk height before the town, at world x, z. */
    TownLand(TownSites.Site site, Heraldry arms, IntBinaryOperator terrain) {
        this.site = site;
        this.arms = arms;
        cx = site.x();
        cz = site.z();
        R = site.reach();
        N = 2 * R + 1;
        plan = layout(site);
        village = site.village();
        style = site.style();
        crops = new TownCrops(this);
        h2 = new short[N * N];
        kind = new byte[N * N];
        which = new short[N * N];
        int drop = site.size() == TownSites.SMALL ? (int) Math.floorMod(site.seed() >>> 36, 6L) : -1; // 0-2: one of N, E, W shut (three gates); 3-5: two of them (two gates)
        int bits = plan.gates;
        if (drop >= 0) bits &= ~(new int[] {1, 2, 8, 1 | 2, 1 | 8, 2 | 8}[drop]);
        gateBits = bits;
        inner = inner(site);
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

    /** Which drawn plan it follows: large, small, street or round. */
    String layoutName() {
        return plan.name;
    }

    /** The fields that lie too far from the brook or the pond (the desert's): date groves, sown under the palms from a cistern's channels. */
    private boolean[] dry;
    /** Each date grove's first row of palms (local x): its palms stand in rows 6 apart from there. */
    private int[] grove;

    boolean dry(int field) {
        return dry != null && field >= 0 && field < dry.length && dry[field];
    }

    /** Where local x lies across a date grove's rows: 0 under a row of palms, 3 the channel halfway between, else a sown strip. */
    int groveRow(int field, int x) {
        return Math.floorMod(x - grove[field], 6);
    }

    /** How far out its gates stand. */
    int gateRadius() {
        return plan.radii[0];
    }

    /** Turns a box of open ground over to a use: a garden ({@code value} its own number), a yard (PLOT, 1). */
    void mark(int x0, int z0, int x1, int z1, byte k, int value) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                kind[at(x, z)] = k;
                which[at(x, z)] = (short) value;
            }
    }

    /** Whether its brook runs through it. */
    boolean brook;

    /** Its gates' quarters (bit q: 0 north, 1 east, 2 south, 3 west) as drawn. */
    boolean gate(int q) {
        return (gateBits >> q & 1) != 0;
    }

    /** Where each gate's two corners start in {@link #wall}, in order. */
    private final List<Integer> gateCorners = new ArrayList<>();

    /** The wall's corners, clockwise from the north as drawn, turned as the land stands; each gate in the middle of a straight stretch of its own. */
    private double[][] wallLine() {
        List<double[]> out = new ArrayList<>();
        int[] radii = plan.radii;
        int gate = radii[0];
        for (int i = 0; i < 24; i++) {
            int q = i / 6;
            if (i % 6 == 0 && gate(q) && !village) {
                int sx = q == 1 ? 1 : q == 3 ? -1 : 0, sz = q == 0 ? -1 : q == 2 ? 1 : 0;
                gateCorners.add(out.size());
                for (int s : new int[] {-1, 1}) out.add(new double[] {sx * gate - sz * s * GATE_HALF, sz * gate + sx * s * GATE_HALF});
            } else {
                double a = Math.toRadians(i * 15);
                out.add(new double[] {Math.round(radii[i] * Math.sin(a)), Math.round(-radii[i] * Math.cos(a))});
            }
        }
        List<double[]> turned = new ArrayList<>(out.stream().map(p -> turned(p[0], p[1])).toList());
        if (site.turn() > 3) { // mirrored: back to clockwise
            java.util.Collections.reverse(turned);
            gateCorners.replaceAll(i -> out.size() - 2 - i);
            java.util.Collections.sort(gateCorners);
        }
        return turned.toArray(double[][]::new);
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

    private int at(int x, int z) {
        return (x + R) * N + z + R;
    }

    boolean holds(int x, int z) {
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
        List<int[]> out = new ArrayList<>();
        for (int q = 0; q < 4; q++) {
            if (!gate(q)) continue;
            double[] d = turned(q == 1 ? 1 : q == 3 ? -1 : 0, q == 0 ? -1 : q == 2 ? 1 : 0);
            int dx = (int) d[0], dz = (int) d[1], e = plan.ends;
            out.add(new int[] {cx + dx * e, cz + dz * e, dx, dz, ground(dx * e, dz * e)});
        }
        return out.toArray(int[][]::new);
    }

    /** The middle of its square (a village's green), local. */
    double[] square() {
        return turned(0, plan.squareZ);
    }

    /** Within this of its middle a point is surely inside the wall (the edge); past {@link #outer} surely not. */
    public int inner() {
        return inner;
    }

    /** {@link #inner()} without the plan, from the site alone. */
    static int inner(TownSites.Site site) {
        return Arrays.stream(layout(site).radii).min().orElseThrow() - 30;
    }

    public int outer() {
        return Arrays.stream(plan.radii).max().orElseThrow() + 5;
    }

    /** The roads that pass for main roads (lamps along them in a town). */
    List<String> mainRoads() {
        return roads.keySet().stream().filter(n -> !n.equals("brook")).limit(4).toList();
    }

    int[][] wells() {
        return plan.wells;
    }

    private TownWall built;

    /** The wall round it, with its towers and gatehouses (world coordinates). */
    synchronized TownWall wall() {
        if (built == null) {
            double[][] corners = Arrays.stream(wall).map(p -> new double[] {p[0] + cx, p[1] + cz}).toArray(double[][]::new);
            boolean[] tower = new boolean[corners.length];
            for (int i = 0; i < corners.length; i++) tower[i] = !gateCorners.contains(i) && !gateCorners.contains(i - 1); // none at a gate's two corners
            built = new TownWall(corners, tower, gateCorners.stream().mapToInt(i -> i).toArray(), (x, z) -> ground(x - cx, z - cz),
                    (x, z) -> kind(x - cx, z - cz) == WATER ? water(x - cx, z - cz) : NONE, arms, site.seed(), style);
        }
        return built;
    }

    /** Inside the wall's line (world x, z). */
    public boolean inside(int wx, int wz) {
        int x = wx - cx, z = wz - cz;
        return holds(x, z) && past(x, z) < 0;
    }

    /** How far past the wall the ground goes back into the land it stands in. */
    int blend() {
        return village ? 30 : 44;
    }

    /**
     * How much the ground at x, z gives way to the real surface of the land, 0 to 1: the plan only knows that surface roughly, so
     * where the plan hands over to the wild ground the column follows what is really there, else a straight bank would show.
     * A road only where none of the land's roads takes it on ({@code free}): else it keeps the plan's even slope out to its
     * end, where the land's road goes on at that height ({@link #gates}); a dead end goes back into the land as the ground round it.
     */
    double yields(int x, int z, boolean free) {
        byte k = kind(x, z);
        if (k != WILD && k != PATH && !(free && (k == ROAD || k == LANE)) || Math.hypot(x, z) < inner) return 0;
        double p = past(x, z), y = smooth(blend() - 16, blend() + 2, p);
        if (y == 0) return 0;
        // beside a road the land leans to the road's height, so no bank opens along it; at the land's edge it is the land's own
        int d2 = 257;
        for (int i = -16; i <= 16; i++)
            for (int j = -16; j <= 16; j++) {
                byte n = kind(x + i, z + j);
                if ((n == BRIDGE || !free && (n == ROAD || n == LANE)) && i * i + j * j < d2) d2 = i * i + j * j; // a free road goes back into the land too
            }
        return y * Math.max(smooth(2, 16, Math.sqrt(d2)), smooth(blend() - 6, blend() + 2, p));
    }

    private static double smooth(double a, double b, double v) {
        double t = Math.clamp((v - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private float[] blur(float[] in, int r) {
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
        // the wall's own strip, and what lies outside it (a village: only its edge)
        for (int x = -R; x <= R; x++)
            for (int z = -R; z <= R; z++) {
                double p = Math.hypot(x, z) < inner ? -30 : past(x, z);
                kind[at(x, z)] = village ? p > 0 ? WILD : GRASS : p > 3.5 ? WILD : p > -3.5 ? WALL : p > -13 ? RING : GRASS;
            }
        // level places first: the gates, the castle, the square before it
        int gate = plan.radii[0];
        for (int q = 0; q < 4; q++) {
            if (village || !gate(q)) continue;
            double[] d = turned(q == 1 ? 1 : q == 3 ? -1 : 0, q == 0 ? -1 : q == 2 ? 1 : 0);
            int sx = (int) d[0], sz = (int) d[1], x = sx * gate, z = sz * gate, u = GATE_HALF + 4;
            pin(x - (sx == 0 ? u : PAD), z - (sx == 0 ? PAD : u), x + (sx == 0 ? u : PAD), z + (sx == 0 ? PAD : u), want[at(x, z)]);
        }
        if (!village) {
            double mean = 0;
            int n = 0;
            for (int x = -60; x <= 60; x += 4) for (int z = -60; z <= 56; z += 4) { mean += base[at(x, z)]; n++; }
            int court = 2 * (int) Math.round(mean / n + 1);
            int[] c0 = box(new int[] {0, -3, 134, 128}, 0);
            pin(c0[0], c0[1], c0[2], c0[3], court);
            for (int x = c0[0]; x <= c0[2]; x++) for (int z = c0[1]; z <= c0[3]; z++) kind[at(x, z)] = COURT;
            // the castle stands on the court, its gate toward the square
            buildings.add(new Building("castle", 0, 0, 1, 1, 70, Rotation.values()[site.turn() & 3], 0, m -> TownCastle.build(m, site.seed())));
        }
        double[] sq = square();
        int[] sb = box(new int[] {0, plan.squareZ, 2 * plan.squareRx, 2 * plan.squareRz}, 0);
        pin(sb[0], sb[1], sb[2], sb[3], want[at((int) sq[0], (int) sq[1])]);

        // the brook runs from whichever end stands higher, never uphill; half the smaller towns have none
        if (plan.brook != null && (site.size() != TownSites.SMALL || (site.seed() >>> 40 & 1) == 0)) {
            this.brook = true;
            double[][] brook = line(plan.brook);
            int L = brook.length;
            if (want[near(brook[0])] < want[near(brook[L - 1])]) for (int i = 0; i < L / 2; i++) { double[] t = brook[i]; brook[i] = brook[L - 1 - i]; brook[L - 1 - i] = t; }
            int[] fall = new int[L];
            int low = want[near(brook[0])] / 2 - 1;
            for (int i = 0; i < L; i++) fall[i] = low = Math.min(low, want[near(brook[i])] / 2 - 1);
            for (int i = 0; i < L; i += 6) pins.add(new int[] {(int) brook[i][0] - 7, (int) brook[i][1] - 7, (int) brook[i][0] + 7, (int) brook[i][1] + 7, 2 * fall[i]});
            for (int i = 0; i < L; i++) wet(brook[i], i < 16 || i > L - 16 ? 5.5 : 4.5, fall[i]);
        }
        if (plan.pond != null) {
            int[] pb = box(plan.pond, 1);
            int[] pond = pin(pb[0] - 1, pb[1] - 1, pb[2] + 1, pb[3] + 1, want[at((pb[0] + pb[2]) / 2, (pb[1] + pb[3]) / 2)]);
            if (pond != null) for (int x = pb[0]; x <= pb[2]; x++) for (int z = pb[1]; z <= pb[3]; z++) {
                double ex = (x - (pb[0] + pb[2]) / 2.0) / ((pb[2] - pb[0]) / 2.0), ez = (z - (pb[1] + pb[3]) / 2.0) / ((pb[3] - pb[1]) / 2.0);
                if (ex * ex + ez * ez <= 1 - 0.16 * noise(x, z, 5, 3)) {
                    kind[at(x, z)] = WATER;
                    water.put(at(x, z), pond[4] / 2);
                }
            }
        }

        // the roads; over the brook each on a bridge
        for (Way w : plan.roads) {
            double[][] l = line(shut(w));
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
                if (village ? ex * ex + ez * ez <= 1 - 0.12 * noise(x, z, 4, 9) && kind[at(x, z)] == GRASS : ex * ex * ex * ex + ez * ez * ez * ez <= 1) kind[at(x, z)] = village ? GREEN : SQUARE;
            }
        int[] h = relaxed(want);

        // what the land is for
        if (plan.churchyard != null) area(plan.churchyard, GRAVES, 0, h);
        if (plan.pasture != null) area(plan.pasture, PASTURE, 0, h);
        if (plan.vines != null) area(plan.vines, VINES, 0, h);
        if (plan.orchard != null) area(plan.orchard, ORCHARD, 0, h);
        TownBuildings.works(this, h);
        for (int i = 0; i < plan.fields.length; i++) area(plan.fields[i], FIELD, i, h);
        // in the desert only the fields the brook or the pond can water are sown; the others are groves of date palms
        dry = new boolean[plan.fields.length];
        if (style == Medieval.Style.DESERT) for (int i = 0; i < dry.length; i++) {
            int[] b = box(plan.fields[i], 0);
            dry[i] = !nearWater((b[0] + b[2]) / 2, (b[1] + b[3]) / 2, Math.max(b[2] - b[0], b[3] - b[1]) / 2 + 24);
        }
        rows(h);
        h = relaxed(want);
        level(h);
        h = relaxed(h);
        for (Building b : buildings) {
            int[] f = b.box(0);
            b.floor = Math.floorDiv(h[at((f[0] + f[2]) / 2, (f[1] + f[3]) / 2)], 2);
        }
        // past the wall the ground goes back into the land it stands in; round a village, sooner
        int blend = blend();
        // the cleared ground outside rolls a little, as grazed land does, but never under a road, a field or a building
        float[] open = new float[N * N];
        for (int i = 0; i < open.length; i++) open[i] = kind[i] == WILD ? 1 : 0;
        for (Building b : buildings) {
            int[] f = b.box(4);
            for (int x = Math.max(-R, f[0]); x <= Math.min(R, f[2]); x++) for (int z = Math.max(-R, f[1]); z <= Math.min(R, f[3]); z++) open[at(x, z)] = 0;
        }
        open = blur(open, 4);
        for (int x = -R; x <= R; x++)
            for (int z = -R; z <= R; z++) {
                int i = at(x, z);
                double p = Math.hypot(x, z) < inner ? -20 : past(x, z);
                double w = village ? smooth(3, 22, p) : smooth(17, 42, p);
                double own = smooth(blend - 14, blend, p); // the land's bumps come back last of all, so the road out stays even
                double roll = kind[i] != WILD ? 0 : (village ? smooth(2, 10, p) : smooth(6, 16, p)) * (1 - own) * open[i] * open[i]
                        * (style == Medieval.Style.DESERT ? 1.0 : 2.4) * (noise(x, z, 20, 71) - 0.5); // the desert's: fewer half steps, the sand's slab edges show // blocks: long low swells, no small bumps to step up and down
                h2[i] = (short) Math.round(h[i] * (1 - w) + 2 * (base[i] * (1 - own) + raw[i] * own) * w + 2 * roll);
                if (p > blend + 2 && kind[i] == WILD) h2[i] = Short.MIN_VALUE;
            }
        // the open land outside: each half step's edge the median of the 7 x 7 round it, so a slope near a half step's height
        // does not break up into islands and ragged strips of slab, but rises in long clean steps
        short[] was = h2.clone();
        short[] near = new short[49];
        for (int x = -R + 3; x <= R - 3; x++)
            for (int z = -R + 3; z <= R - 3; z++) {
                int i = at(x, z), n = 0;
                if (kind[i] != WILD || was[i] == Short.MIN_VALUE || Math.hypot(x, z) < inner) continue;
                for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
                    short v = was[at(x + a, z + b)];
                    if (v != Short.MIN_VALUE) near[n++] = v;
                }
                Arrays.sort(near, 0, n);
                h2[i] = near[n / 2];
            }
        TownBuildings.dress(this);
        woods();
    }

    /** A road as drawn, or where it would lead to a gate this land has not got, ending well inside the wall. */
    private Way shut(Way w) {
        double[] end = w.points[w.points.length - 1];
        if (village || Math.hypot(end[0], end[1]) < inner) return w;
        int q = Math.abs(end[0]) > Math.abs(end[1]) ? end[0] > 0 ? 1 : 3 : end[1] < 0 ? 0 : 2;
        if (gate(q)) return w;
        return new Way(w.name, w.width, Arrays.stream(w.points).filter(p -> Math.hypot(p[0], p[1]) < plan.radii[0] - 40).toArray(double[][]::new));
    }

    private int near(double[] p) {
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
        for (Way w : plan.roads) {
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
    private void sweep(int[] a, int s) {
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
                if (past(x, z) > (village ? -3 : -16)) continue;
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
        Building b = placeAt(w, (int) Math.round(c[0]), (int) Math.round(c[1]), shift, from, to, h, null, true);
        return b != null ? b : placeAt(w, (int) Math.round(c[0]), (int) Math.round(c[1]), shift, from, to, h, null, false); // nowhere under the wall top: rather tall than missing
    }

    /** {@code low}: only where it keeps under the wall's top ({@link #overWall}). */
    private Building placeAt(Wish w, int x, int z, int shift, int from, int to, int[] h, Rotation only, boolean low) {
        int[] tall = {-1};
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
                    if (!clear(f[0], f[1], f[2], f[3], GRASS) || low && overWall(b, w, h, tall)) continue;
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

    /** Within this of the wall's line a building must keep under the top of the wall's parapet. */
    private static final int UNDER_WALL = 24;

    /**
     * Whether a building close behind the wall would stand up over it: seen from outside, no roof should top the wall right
     * behind it. Its height ({@code tall}, worked out once) against the walk over the wall's foot nearest it.
     */
    private boolean overWall(Building b, Wish w, int[] h, int[] tall) {
        if (village) return false;
        int[] f = b.box(0);
        double near = -Double.MAX_VALUE;
        int nx = 0, nz = 0;
        for (int[] c : new int[][] {{f[0], f[1]}, {f[2], f[1]}, {f[0], f[3]}, {f[2], f[3]}}) {
            double p = past(c[0], c[1]);
            if (p > near) {
                near = p;
                nx = c[0];
                nz = c[1];
            }
        }
        if (near < -UNDER_WALL) return false;
        if (tall[0] < 0) {
            Medieval m = new Medieval(style);
            m.arms = arms;
            w.draw().accept(m.at(BlockPos.ZERO, Rotation.NONE));
            tall[0] = m.blocks.keySet().stream().mapToInt(BlockPos::getY).max().orElse(0) + 1;
        }
        double r = Math.max(1, Math.hypot(nx, nz)), k = (r - near + 2) / r; // out along the radius to the wall's middle
        int wx = (int) Math.clamp(Math.round(nx * k), -R, R), wz = (int) Math.clamp(Math.round(nz * k), -R, R);
        int floor = Math.floorDiv(h[at((f[0] + f[2]) / 2, (f[1] + f[3]) / 2)], 2);
        return floor + tall[0] > Math.floorDiv(h[at(wx, wz)], 2) + TownWall.WALK + 2; // over the parapet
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
        double[] sq = back(square());
        boolean huddled = village && style == Medieval.Style.DESERT; // a desert village huddles: more homes, yard to yard
        int left = village ? (huddled ? 15 : 9) + (int) Math.floorMod(site.seed() >>> 24, 6L) : Integer.MAX_VALUE; // a poor village: 9 to 14 homes
        for (Row row : plan.rows) {
            double[][] l = roads.get(row.road);
            Way w = plan.roads.stream().filter(r -> r.name.equals(row.road)).findFirst().orElseThrow();
            double[][] drawn = new double[l.length][];
            for (int i = 0; i < l.length; i++) drawn[i] = back(l[i]);
            for (int pass = village ? 1 : -1; pass <= 1; pass += 2) // a village's homes stand on either side as it falls, in one pass
                for (int i = pass > 0 ? row.every : 4; i < l.length - 4; i += 3) {
                    int side = huddled ? (left & 1) == 0 ? 1 : -1 : village ? random.nextBoolean() ? 1 : -1 : pass; // a huddled village: either side by turns
                    if (drawn[i][0] < row.x0 || drawn[i][0] > row.x1 || drawn[i][1] < row.z0 || drawn[i][1] > row.z1 || huddled && Math.hypot(drawn[i][0], drawn[i][1]) > 64) continue;
                    double dx = l[i + 4][0] - l[i - 4][0], dz = l[i + 4][1] - l[i - 4][1], len = Math.max(0.1, Math.hypot(dx, dz));
                    double nx = -dz / len * side, nz = dx / len * side;
                    Wish home = TownBuildings.home(row.look, random, style);
                    double off = w.width / 2.0 + 3 + home.d / 2.0 + random.nextInt(3);
                    Rotation r = Math.abs(nx) > Math.abs(nz) ? nx > 0 ? Rotation.COUNTERCLOCKWISE_90 : Rotation.CLOCKWISE_90 : nz > 0 ? Rotation.NONE : Rotation.CLOCKWISE_180;
                    int hx = (int) Math.round(l[i][0] + nx * off), hz = (int) Math.round(l[i][1] + nz * off);
                    Building b = placeAt(home, hx, hz, 1, 2, 9, h, r, true);
                    for (int tries = 0; b == null && !village && tries < 3 && past(hx, hz) > -UNDER_WALL - home.d; tries++) // too tall so near the wall: a low cottage
                        b = placeAt(TownBuildings.home(3, random, style), hx, hz, 1, 2, 9, h, r, true);
                    if (b == null) continue;
                    if (!huddled) garden(b, row.look == 0 ? 5 : row.look == 3 ? 6 : 8);
                    if (--left == 0) return;
                    // close together round the square, farther and farther apart out on the land
                    double out = village ? 0.15 : Math.clamp((Math.hypot(drawn[i][0] - sq[0], drawn[i][1] - sq[1]) - 60) / 90, 0, 1);
                    i += huddled ? 12 + random.nextInt(5) : village ? 2 * row.every + random.nextInt(2 * row.every) - 6 : (int) (2 * row.every * (1 + 1.7 * out)) - 6; // a village's: at odd gaps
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
        int far = R - 60, wall = plan.radii[0];
        for (int x = -far; x <= far; x += 6)
            for (int z = -far; z <= far; z += 6) {
                int tx = x + (int) (hash(x, z, 41) * 6), tz = z + (int) (hash(x, z, 42) * 6);
                double wild = noise(tx, tz, 70, 43) * 0.7 + noise(tx, tz, 24, 44) * 0.3 + 0.10 * Math.hypot(tx, tz) / wall;
                if (wild < (village ? 0.56 : 0.60) && hash(tx, tz, 45) > (village ? 0.08 : 0.05) || !clear(tx - 4, tz - 4, tx + 4, tz + 4, GRASS) || past(tx, tz) > (village ? -4 : -18)) continue;
                if (style == Medieval.Style.SAVANNA && hash(tx, tz, 46) > 0.3) continue; // open grassland: an acacia here and there
                if (style == Medieval.Style.DESERT && !nearWater(tx, tz, 12) && hash(tx, tz, 46) > 0.06) continue; // palms by the water
                trees.add(new int[] {tx, tz, 0});
            }
        if (!village) // inside the wall, now and then a tree of its own on the open grass (the desert's a palm on the sand): shade by the ways and the yards
            for (int x = -far; x <= far; x += 9)
                for (int z = -far; z <= far; z += 9) {
                    int tx = x + (int) (hash(x, z, 47) * 7) - 3, tz = z + (int) (hash(x, z, 48) * 7) - 3;
                    if (hash(tx, tz, 49) > (style == Medieval.Style.TEMPERATE ? 0.4 : 0.22) || past(tx, tz) > -16 || !clear(tx - 3, tz - 3, tx + 3, tz + 3, GRASS)) continue;
                    if (trees.stream().anyMatch(o -> Math.abs(o[0] - tx) < 7 && Math.abs(o[1] - tz) < 7) || small.stream().anyMatch(o -> Math.abs(o.ax - tx) < 4 && Math.abs(o.az - tz) < 4)) continue;
                    trees.add(new int[] {tx, tz, 0});
                }
        grove = new int[plan.fields.length];
        for (int i = 0; i < plan.fields.length; i++) {
            if (!dry(i)) continue;
            int[] f = box(plan.fields[i], -3);
            grove[i] = f[0];
            for (int x = f[0]; x <= f[2]; x += 6) // 12 along a row, the next row's halfway between: the crops and channels show under the crowns
                for (int z = f[1] + (Math.floorDiv(x - f[0], 6) & 1) * 6; z <= f[3]; z += 12) if (kind(x, z) == FIELD && which(x, z) == i) trees.add(new int[] {x, z, 1});
        }
        if (plan.orchard != null) {
            int[] o = box(plan.orchard, -3);
            for (int x = o[0]; x <= o[2]; x += 9) // grown fruit trees spread wide: 9 apart, each row half a step along from the last, crowns just apart
                for (int z = o[1] + (Math.floorDiv(x - o[0], 9) & 1) * 4; z <= o[3]; z += 9) if (kind(x, z) == ORCHARD) trees.add(new int[] {x, z, 1});
        }
        if (plan.churchyard != null) {
            int[] y = box(plan.churchyard, -4);
            for (int[] p : new int[][] {{y[0], y[1]}, {y[2], y[1]}, {y[0], y[3]}}) if (kind(p[0], p[1]) == GRAVES) trees.add(new int[] {p[0], p[1], 2});
        }
        if (style == Medieval.Style.DESERT) trees.removeIf(p -> kind(p[0], p[1]) != ORCHARD && !palmRoom(p[0], p[1]));
    }

    private volatile boolean[] busy;

    /** Whether local x, z is near a tree's foot or something small set down on the open ground (a lamp, a stall): no dune rises there. */
    boolean busy(int x, int z) {
        boolean[] b = busy;
        if (b == null) synchronized (this) {
            if ((b = busy) == null) {
                b = new boolean[N * N];
                List<int[]> boxes = new ArrayList<>();
                for (int[] t : trees) boxes.add(new int[] {t[0] - 2, t[1] - 2, t[0] + 2, t[1] + 2});
                for (Building s : small) boxes.add(s.box(2));
                for (int[] f : boxes)
                    for (int i = Math.max(-R, f[0]); i <= Math.min(R, f[2]); i++) for (int j = Math.max(-R, f[1]); j <= Math.min(R, f[3]); j++) b[at(i, j)] = true;
                busy = b;
            }
        }
        return holds(x, z) && b[at(x, z)];
    }

    /** Whether a palm at local x, z keeps trunk and crown off every building, eaves and all: none grows into a roof. */
    boolean palmRoom(int x, int z) {
        List<int[]> near = new ArrayList<>();
        for (Building b : buildings) {
            int[] f = b.box(1);
            if (f[0] <= x + 9 && f[2] >= x - 9 && f[1] <= z + 9 && f[3] >= z - 9) near.add(f);
        }
        return near.isEmpty() || TownStyle.palmClear(x, z, site.seed() + x * 7919L + z, near);
    }

    private boolean nearWater(int x, int z, int r) {
        for (int dx = -r; dx <= r; dx += 2) for (int dz = -r; dz <= r; dz += 2) if (kind(x + dx, z + dz) == WATER) return true;
        return false;
    }

    // ---- drawing ----

    /** The nearest point of a road's middle line to local x, z, within 4 (local, rounded), or null. */
    int[] middle(int x, int z) {
        double best = 16;
        int[] out = null;
        for (var e : roads.entrySet()) {
            if (e.getKey().equals("brook")) continue;
            for (double[] q : e.getValue()) {
                double d = (q[0] - x) * (q[0] - x) + (q[1] - z) * (q[1] - z);
                if (d < best) {
                    best = d;
                    out = new int[] {(int) Math.round(q[0]), (int) Math.round(q[1])};
                }
            }
        }
        return out;
    }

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
            Medieval m = new Medieval(style);
            m.arms = arms;
            b.draw.accept(m.at(new BlockPos(cx + b.ax, b.floor, cz + b.az), b.turn));
            if (style != Medieval.Style.TEMPERATE) m.blocks.replaceAll((p, s) -> TownStyle.apply(style, s)); // what the plans lay by hand (paving)
            Map<Long, List<Map.Entry<BlockPos, BlockState>>> by = new HashMap<>();
            for (var e : m.blocks.entrySet()) by.computeIfAbsent(ChunkPos.pack(e.getKey()), k -> new ArrayList<>()).add(e);
            b.drawn = new java.lang.ref.SoftReference<>(d = new Drawn(m, by));
            return d;
        }
    }

    /**
     * Blocks of a building (the castle aside, which is walled itself) standing over its floor where the town wall, a tower or a
     * gatehouse stands or keeps its clearance ({@link TownWall#near}): no roof may cross the wall or lean on a gatehouse. Empty
     * in a village. A few, for a message.
     */
    List<BlockPos> wallClash(Building b) {
        if (village || b.name.equals("castle")) return List.of();
        TownWall wall = wall();
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : drawn(b).plan.blocks.keySet())
            if (p.getY() > b.floor && wall.near(p.getX(), p.getZ()) && out.size() < 4) out.add(p);
        return out;
    }

    /** A tree's third number for a palm set by hand on the square or by a street: it stands nearly upright. */
    static final int UPRIGHT = 3;

    /** A tree's blocks (world coordinates), standing at local x, z. */
    void tree(int[] t, CapitalParade.Put put) {
        long seed = site.seed() + t[0] * 7919L + t[1];
        int x = cx + t[0], y = ground(t[0], t[1]) - 1, z = cz + t[1];
        if (kind(t[0], t[1]) == ORCHARD) {
            crops.tree(put, x, y, z, seed);
            return;
        }
        switch (style) {
            case DESERT -> TownStyle.palm(put, x, y, z, seed, t[2] == UPRIGHT);
            case SAVANNA -> {
                if (t[2] == 0) TownStyle.acacia(put, x, y, z, seed);
                else CapitalParade.tree(put, x, y, z, seed, false);
            }
            default -> CapitalParade.tree(put, x, y, z, seed, false);
        }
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
