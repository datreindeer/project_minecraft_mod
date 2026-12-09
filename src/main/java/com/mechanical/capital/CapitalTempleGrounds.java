package com.mechanical.capital;

import static com.mechanical.capital.CapitalCathedralGrounds.h;
import static com.mechanical.capital.CapitalCathedralGrounds.line;
import static com.mechanical.capital.CapitalCathedralGrounds.noise;
import static com.mechanical.capital.CapitalTempleShape.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Temple's park (docs/capital-plan.md, "Temple: bygget"), pure geometry like {@link CapitalTempleShape}: a low
 * dry-stone wall with two timber gates, gravel ways in from them and earth paths wandering round, the pond with its
 * bridge, stepping stones and pavilion, the rill from the spring through a basin into the pond, a moss garden, a ring
 * of old stones, wayside shrines, the keepers' lodge, the gong pavilion, and the grove. Heights are over the park's
 * ground block (0). What is the park is asked of a {@link Land}.
 */
final class CapitalTempleGrounds {
    interface Land {
        /** Whether (x, z) is the Temple's own ground. */
        boolean plot(int x, int z);
    }

    record Piece(String name, int x0, int z0, int x1, int z1, Consumer<CapitalTempleGrounds> build) {}

    /** The box the park lies in. */
    static final int X0 = 284, Z0 = -473, X1 = 502, Z1 = -206;
    /** Plants (a of PLANT): the double ones take b 1 for their upper half. */
    static final int SHORT = 0, FERN = 1, TALL = 2, LARGE_FERN = 3, DAISY = 4, LILY_VALLEY = 5, BLUET = 6, BUSH = 7, DANDELION = 8, TULIP = 9;

    /** The gravel ways from the two gates to the circle, and the earth paths. */
    static final double[][] GRAVELS = curved(new double[][] {{288, -345, 312, -344, 340, -337, 372, -331}, {400, -433, 399, -405, 397, -380, 397, -355}});
    static final double[][] EARTHS = curved(new double[][] {
            {372, -331, 356, -316, 336, -292, 345, -263, 374, -249, 394, -247}, // through the grove to the old stones
            {397, -282, 399, -268, 404, -258}, // from the hall's south door
            {416, -246, 440, -257, 463, -282, 470, -315, 460, -346, 441, -372, 426, -393, 410, -408, 400, -414}, // east, by the moss garden, to the north way
            {330, -340, 338, -355}, {338, -369, 342, -380, 330, -391, 310, -389, 299, -372, 302, -353, 312, -344}, // over the bridge and round the pond
            {350, -334, 350, -347}, {350, -365, 351, -374, 342, -380}, // to the stepping stones and on
            {322, -390, 322, -384}, // to the boardwalk
            {391, -394, 398, -394}, // the lodge's door
            {433, -368, 441, -371}}); // the gong
    /** The stepping flags through the moss garden, and its raked gravel: x, z, half its width and depth. */
    static final double[][] GARDEN_WAY = curved(new double[][] {{443, -316, 449, -319, 453, -314, 458, -318, 464, -315}});
    static final double[][] BEDS = {{452, -325, 5.5, 4.2, 451, -326}, {456, -309, 4.6, 3.6, 457, -309}}; // x, z, half widths; the stones' moss island in it

    /** The ways as curves: each run of points drawn through with a spline, six steps to a span. */
    private static double[][] curved(double[][] ways) {
        double[][] out = new double[ways.length][];
        for (int w = 0; w < ways.length; w++) {
            double[] p = ways[w];
            int n = p.length / 2;
            if (n < 3) {
                out[w] = p;
                continue;
            }
            double[] q = new double[((n - 1) * 6 + 1) * 2];
            for (int i = 0; i < n - 1; i++)
                for (int k = 0; k < 6; k++) {
                    double t = k / 6.0;
                    for (int c = 0; c < 2; c++) {
                        double p0 = p[Math.max(i - 1, 0) * 2 + c], p1 = p[i * 2 + c], p2 = p[(i + 1) * 2 + c], p3 = p[Math.min(i + 2, n - 1) * 2 + c];
                        q[(i * 6 + k) * 2 + c] = 0.5 * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (3 * p1 - p0 - 3 * p2 + p3) * t * t * t);
                    }
                }
            q[q.length - 2] = p[p.length - 2];
            q[q.length - 1] = p[p.length - 1];
            out[w] = q;
        }
        return out;
    }
    /** The rill's course from where it comes out under the plinth to the pond, and its basin. */
    static final int[][] RILL = {{373, -338}, {367, -338}, {367, -341}, {361, -341}, {361, -347}, {358, -347}, {358, -352}, {355, -352}};
    static final int[] BASIN = {364, -341}, RING = {405, -246}, PAVILION = {322, -370}, GONG = {428, -368}, LODGE = {378, -398, 390, -389};
    /** Wayside shrines: x, z, the way they face. */
    static final int[][] SHRINES = {{318, -347, S}, {352, -312, E}, {340, -268, E}, {450, -262, W}, {470, -330, W}, {432, -388, S}, {394, -400, E}};

    private final Out out;
    private final Land land;
    private final CapitalTempleShape shape;
    private int[] box;
    private int g;
    /** Writes outside the piece's box (lost in the game), and all writes. */
    int astray, writes;

    CapitalTempleGrounds(Out out, Land land) {
        this.out = out;
        this.land = land;
        shape = new CapitalTempleShape(out);
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("temple park ground", X0, Z0, X1, Z1, CapitalTempleGrounds::ground));
        l.add(new Piece("temple park water", 296, -392, 376, -334, CapitalTempleGrounds::water));
        l.add(new Piece("temple park gates", 284, -440, 408, -338, CapitalTempleGrounds::gates));
        l.add(new Piece("temple park stones", X0, Z0, X1, Z1, CapitalTempleGrounds::stones));
        l.add(new Piece("temple keepers lodge", LODGE[0] - 4, LODGE[1] - 4, LODGE[2] + 4, LODGE[3] + 4, t -> {
            CapitalTempleShape s = t.shape;
            s.hall(LODGE[0], LODGE[1], LODGE[2], LODGE[3], new int[][] {{LODGE[2], -394, E}}, E);
            for (int z = -397; z <= -393; z += 2) { // three sleeping mats, heads to the west wall
                s.furn(379, 2, z, "sleeping_mat", N, 0);
                s.furn(380, 2, z, "sleeping_mat", N, 1);
            }
            s.furn(379, 2, -390, "chest", E);
            s.furn(384, 2, -397, "hearth", S);
            s.row(385, 2, -390, "table", N, 2);
            s.furn(385, 3, -390, "tea_set", N, 0);
            s.furn(385, 2, -391, "stool", N);
            s.furn(386, 2, -391, "stool", N);
            s.furn(382, 3, -397, "jar_shelf", S);
            s.furn(387, 2, -397, "herb_rack", S);
            s.furn(388, 2, -397, "scroll_shelf", S);
            s.furn(382, 2, -390, "low_table", N);
            s.furn(391, 2, -392, "garden_tools", E); // on the verandah
            s.furn(391, 2, -397, "bucket", E);
            s.furn(391, 2, -390, "bonsai", E);
        }));
        l.add(new Piece("temple gong pavilion", GONG[0] - 4, GONG[1] - 4, GONG[0] + 4, GONG[1] + 4, t -> {
            t.pavilion(GONG[0], GONG[1], false);
            t.shape.tall(GONG[0], 1, GONG[1], "gong", S);
            t.shape.furn(GONG[0] + 1, 1, GONG[1] - 1, "incense_burner", S);
            t.shape.furn(GONG[0], 5, GONG[1], "hanging_lamp", N);
        }));
        l.add(new Piece("temple park trees", X0, Z0, X1, Z1, CapitalTempleGrounds::trees));
        return l;
    }

    void run(Piece p, int ground) {
        box = new int[] {p.x0(), p.z0(), p.x1(), p.z1()};
        g = ground;
        shape.frame(box, ground);
        p.build().accept(this);
        writes += shape.writes;
    }

    private void put(int x, int y, int z, int code) {
        if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) {
            astray++;
            return;
        }
        writes++;
        out.put(x, g + y, z, code);
    }

    private void plant(int x, int y, int z, int kind) {
        put(x, y + 1, z, c(PLANT, kind));
        if (kind == TALL || kind == LARGE_FERN) put(x, y + 2, z, c(PLANT, kind, 1));
    }

    // ------------------------------------------------------------------------------------------------ where things are

    /** The pond: under 1 it is water, under 0.55 two deep. A big lobe, a small one, a neck between them. */
    static double pond(int x, int z) {
        double a = Math.hypot((x - 322) / 14.0, (z + 370) / 13.0), b = Math.hypot((x - 350) / 8.0, (z + 356) / 7.0), n = line(x, z, 334, -364, 343, -360) / 2.6;
        return Math.min(Math.min(a, b), n) + (noise(x, z, 6, 51) - 0.5) * 0.16;
    }

    static boolean basin(int x, int z) {
        return Math.hypot(x - BASIN[0], z - BASIN[1]) <= 2.2;
    }

    /** Whether water stands at (x, z) in the park. */
    static boolean wet(int x, int z) {
        return pond(x, z) <= 1 || basin(x, z);
    }

    /** The rill's cells in order, each a step along x or z from the last. */
    static List<int[]> rill() {
        List<int[]> l = new ArrayList<>();
        for (int i = 0; i + 1 < RILL.length; i++) {
            int x = RILL[i][0], z = RILL[i][1];
            while (x != RILL[i + 1][0] || z != RILL[i + 1][1]) {
                l.add(new int[] {x, z});
                x += Integer.signum(RILL[i + 1][0] - x);
                z += Integer.signum(RILL[i + 1][1] - z);
            }
        }
        l.add(RILL[RILL.length - 1]);
        return l;
    }

    private static boolean in(int x, int z, int[] b, int m) {
        return x >= b[0] - m && x <= b[2] + m && z >= b[1] - m && z <= b[3] + m;
    }

    /** Whether something built stands within m of (x, z): the temple, a hall, a pavilion, the old stones, a shrine, a gate. */
    static boolean built(int x, int z, int m) {
        if (Math.hypot(x - CX, z - CZ) <= EAVE + m || in(x, z, HALL, m + 4) || in(x, z, BATH, m + 4) || in(x, z, LODGE, m + 4)) return true;
        if (Math.max(Math.abs(x - GONG[0]), Math.abs(z - GONG[1])) <= 3 + m || Math.max(Math.abs(x - PAVILION[0]), Math.abs(z - PAVILION[1])) <= 3 + m) return true;
        if (Math.hypot(x - RING[0], z - RING[1]) <= 10 + m || in(x, z, new int[] {336, -368, 340, -356}, m)) return true;
        for (int[] s : SHRINES) if (Math.abs(x - s[0]) <= m && Math.abs(z - s[1]) <= m) return true;
        return false;
    }

    private static double way(double[][] ways, int x, int z) {
        double d = 1e9;
        for (double[] w : ways) d = Math.min(d, line(x, z, w));
        return d;
    }

    /** The west gate's way through the wall (the bridge's street) and the north gate's. */
    static boolean gate(int x, int z) {
        return x <= 293 && z >= -347 && z <= -343 || z <= -426 && x >= 398 && x <= 402;
    }

    private boolean rim(int x, int z) {
        return !land.plot(x + 1, z) || !land.plot(x - 1, z) || !land.plot(x, z + 1) || !land.plot(x, z - 1);
    }

    /** The moss garden east of the circle: 1 at its edge. */
    static double mossGarden(int x, int z) {
        return Math.hypot((x - 453) / 10.5, (z + 317) / 15.0) * (1 + 0.2 * Math.sin(Math.atan2(z + 317, x - 453) * 3 + 1)) + (noise(x, z, 8, 52) - 0.5) * 0.3;
    }

    // ------------------------------------------------------------------------------------------------ the ground

    /** The trees: x, z, wood, bole, crown. One to a cell of nine by its place alone; what and how big by where it stands. */
    static List<int[]> treeList(Land land) {
        List<int[]> l = new ArrayList<>();
        for (int cx = X0 / 9; cx <= X1 / 9; cx++)
            for (int cz = Z0 / 9 - 1; cz <= Z1 / 9; cz++) {
                int x = cx * 9 + (int) (h(cx, cz, 61) * 9), z = cz * 9 + (int) (h(cx, cz, 62) * 9);
                double pick = h(cx, cz, 63), size = h(cx, cz, 64), p = pond(x, z), moss = mossGarden(x, z);
                boolean grove = x < 388 && z > -322; // the sacred grove, south-west
                if (moss < 1.02 || pick > (grove ? 0.72 : moss < 1.3 ? 0.62 : 0.5)) continue; // none in the garden, small ones crowding round it
                boolean ok = true;
                for (int dx = -4; dx <= 4 && ok; dx++)
                    for (int dz = -4; dz <= 4 && ok; dz++) ok = land.plot(x + dx, z + dz);
                if (!ok || built(x, z, 5) || p <= 1.12 || way(GRAVELS, x, z) < 4 || way(EARTHS, x, z) < 3) continue;
                for (int[] c : rill()) if (Math.abs(c[0] - x) + Math.abs(c[1] - z) < 5) ok = false;
                if (!ok) continue;
                int wood = p < 1.7 ? (size < 0.6 ? WILLOW : ALDER) : moss < 1.3 ? (size < 0.5 ? ROWAN : HAZEL) : grove ? (size < 0.6 ? BEECH : CHESTNUT)
                        : new int[] {BEECH, ASH, LINDEN, PINE, ROWAN, CHESTNUT, HAZEL, LINDEN}[(int) (size * 8)];
                boolean small = wood == ROWAN || wood == HAZEL;
                int bole = small ? 3 + (int) (pick * 9) % 2 : wood == WILLOW ? 5 : wood == PINE ? 11 + (int) (size * 40) % 4 : grove ? 9 + (int) (size * 50) % 5 : 6 + (int) (size * 30) % 4;
                int crown = small ? 3 : wood == WILLOW ? 5 : wood == PINE ? 4 : grove ? 6 + (int) (pick * 20) % 3 : 5 + (int) (pick * 20) % 2;
                l.add(new int[] {x, z, wood, bole, crown});
            }
        return l;
    }

    /**
     * The park's floor, a cell at a time: the wall on its rim, the ways, the pond's bed and shore, the moss garden, the
     * clearing of the old stones, needles and moss under the trees, and the low plants of the turf. The turf itself is the town's.
     */
    private void ground() {
        List<int[]> trees = treeList(land);
        java.util.Set<Long> rill = new java.util.HashSet<>();
        for (int[] c : rill()) rill.add((long) c[0] << 32 | c[1] & 0xFFFFFFFFL);
        for (int x = box[0]; x <= box[2]; x++)
            for (int z = box[1]; z <= box[3]; z++) {
                if (!land.plot(x, z) || built(x, z, 0) && Math.hypot(x - RING[0], z - RING[1]) > 10) continue;
                double n = h(x, z, 21);
                if (rim(x, z)) {
                    if (gate(x, z)) put(x, 0, z, GRAVEL);
                    else {
                        put(x, 1, z, n < 0.4 ? MOSSY : STONE);
                        put(x, 2, z, c(SLAB, 0));
                        if (n > 0.8) put(x, 3, z, CARPET);
                    }
                    continue;
                }
                double p = pond(x, z);
                if (wet(x, z)) continue; // the water's own piece
                if (rill.contains((long) x << 32 | z & 0xFFFFFFFFL)) continue;
                double dg = way(GRAVELS, x, z), de = way(EARTHS, x, z), dc = Math.hypot(x - CX, z - CZ);
                if (dg <= 1.5) { // three wide, and no wider or narrower anywhere: the curve is all its edge shows
                    put(x, 0, z, GRAVEL);
                    continue;
                }
                if (de <= 1.25) {
                    put(x, 0, z, EARTH);
                    continue;
                }
                if (dg > 2.3 && dg <= 3.2 && dc > EAVE + 1 && dc < EAVE + 24 && noise(x, z, 6, 39) < 0.72) { // clipped shrubs along the two ways in, with gaps
                    shape.furn(x, 1, z, "shrub", line(x, z, GRAVELS[1]) < line(x, z, GRAVELS[0]) ? E : N, n < 0.5 ? 2 : n < 0.8 ? 0 : 1);
                    continue;
                }
                if (Math.hypot(x - RING[0], z - RING[1]) <= 10 + noise(x, z, 5, 33) * 2) { // the clearing: last year's leaves and moss, nothing tall
                    double patch = noise(x, z, 4, 37);
                    put(x, 0, z, patch < 0.5 ? LITTER : patch < 0.72 ? MOSS : GRASS);
                    if (n > 0.93) plant(x, 0, z, FERN);
                    continue;
                }
                if (p <= 1.28) { // the shore: wet stones and moss, reeds at the water, tall grass and fern behind them
                    if (n < 0.3) put(x, 0, z, n < 0.1 ? COARSE : MOSS);
                    if (p <= 1.1 && n > 0.35 && noise(x, z, 5, 44) > 0.48) shape.furn(x, 1, z, "reeds", (int) (n * 40) % 4, n > 0.7 ? 1 : 0);
                    else if (n > 0.45) plant(x, 0, z, n > 0.85 ? LARGE_FERN : n > 0.62 ? TALL : FERN);
                    continue;
                }
                double moss = mossGarden(x, z);
                if (moss <= 1) { // the garden: cushion moss, raked gravel in three beds, flags a stride apart winding through
                    boolean raked = false; // two beds of raked gravel, their edges soft, an island of moss round the stones in each
                    for (double[] r : BEDS) raked |= Math.hypot((x - r[0]) / r[2], (z - r[1]) / r[3]) + (noise(x, z, 4, 54) - 0.5) * 0.22 <= 1 && Math.hypot(x - r[4], z - r[5]) > 1.5;
                    if (way(GARDEN_WAY, x, z) <= 0.5 && (x & 1) == 0) put(x, 0, z, c(PAVE, 1));
                    else if (raked && moss < 0.92) put(x, 0, z, RAKED);
                    else {
                        put(x, 0, z, c(GMOSS, noise(x, z, 3, 53) < 0.45 ? 1 : 0));
                        if (n > 0.95 && way(GARDEN_WAY, x, z) > 1.5) plant(x, 0, z, FERN);
                    }
                    continue;
                }
                double near = 99;
                for (int[] t : trees) near = Math.min(near, Math.hypot(x - t[0], z - t[1]) - (t[4] >= 6 ? 0.7 : 0));
                boolean dark = x < 388 && z > -322;
                if (near <= 2.2 + noise(x, z, 3, 38) * 1.6) put(x, 0, z, noise(x, z, 4, 37) < 0.55 ? LITTER : MOSS);
                else if (noise(x, z, 9, 35) > (dark ? 0.6 : 0.74)) put(x, 0, z, dark && n < 0.4 ? LITTER : MOSS);
                if (near < 0.8) continue;
                double f = h(x, z, 22), meadow = noise(x, z, 13, 36), drift = noise(x, z, 10, 40);
                if (!dark && meadow > 0.6) { // a flower meadow: one kind to a patch, grass between
                    double kind = noise(x, z, 6, 41);
                    if (f < 0.3) plant(x, 0, z, kind < 0.3 ? DAISY : kind < 0.45 ? LILY_VALLEY : kind < 0.6 ? BLUET : kind < 0.8 ? DANDELION : TULIP);
                    else if (f < 0.46) plant(x, 0, z, f < 0.34 ? TALL : SHORT);
                } else if (drift > (dark ? 0.42 : 0.68)) { // a drift of fern under the trees
                    if (f < 0.34) plant(x, 0, z, f < 0.07 ? LARGE_FERN : FERN);
                    else if (f < 0.42) plant(x, 0, z, SHORT);
                } else if (f < 0.12) plant(x, 0, z, SHORT);
                else if (f < 0.15) plant(x, 0, z, TALL);
                else if (f > 0.99) plant(x, 0, z, BUSH);
            }
        // the garden's stones and shrubs, set by hand in groups of uneven size
        for (int[] b : new int[][] {{451, -326, 2}, {452, -327, 1}, {450, -325, 0}, {455, -323, 0}, {457, -309, 2}, {458, -308, 3}, {456, -310, 0}, {453, -309, 1}, // a group in each bed, a stone alone off it
                {460, -321, 2}, {461, -322, 0}, {445, -314, 3}, {447, -312, 1}, {462, -313, 2}, {463, -314, 0}})
            shape.furn(b[0], 1, b[1], "boulder", (b[0] + b[1]) & 3, b[2]);
        for (int[] b : new int[][] {{446, -310, 1}, {447, -309, 0}, {463, -326, 1}, {462, -327, 0}, {455, -303, 1}, {450, -332, 0}, {460, -306, 0}}) shape.furn(b[0], 1, b[1], "shrub", N, b[2]);
        shape.tall(455, 1, -316, "stone_lantern", W);
        shape.tall(446, 1, -320, "stone_lantern", E);
        shape.furn(461, 1, -317, "bird_bath", W);
        shape.furn(451, 1, -306, "bench", S);
        // lanterns: by hand at the turnings, then along every way, a side each in turn
        List<int[]> lit = new ArrayList<>();
        for (int[] l : new int[][] {{372, -327}, {372, -335}, {393, -356}, {401, -356}, {330, -347}, {352, -340}, {398, -420}, {394, -276}, {350, -300}, {360, -256}, {430, -251},
                {463, -298}, {447, -360}, {418, -402}, {306, -385}, {345, -384}, {323, -386}}) lantern(l[0], l[1], lit, trees);
        lanterns(GRAVELS, 13, lit, trees);
        lanterns(EARTHS, 17, lit, trees);
        for (int[] l : new int[][] {{334, -333, S}, {395, -388, E}, {304, -362, E}, {347, -288, E}, {386, -251, S}, {452, -272, W}, {462, -338, W}, {420, -398, S}})
            if (open(l[0], l[1], trees)) shape.furn(l[0], 1, l[1], "bench", l[2]);
        for (int[] l : new int[][] {{352, -286, 3, N}, {362, -270, 2, E}, {340, -300, 3, E}, {372, -262, 2, N}, {446, -380, 3, N}, {310, -402, 2, N}, {476, -290, 3, E}, {366, -306, 2, N}, {330, -322, 3, E}}) {
            boolean ok = true; // fallen logs, mossed over
            for (int i = 0; i < l[2]; i++) ok &= open(l[0] + (l[3] == N ? i : 0), l[1] + (l[3] == E ? i : 0), trees);
            if (ok) shape.row(l[0], 1, l[1], "fallen_log", l[3], l[2]);
        }
        shape.furn(395, 1, -386, "bird_bath", S);
    }

    /** Whether (x, z) is open turf: the park's, dry, off the ways and the rill, nothing built or growing on it. */
    private boolean open(int x, int z, List<int[]> trees) {
        if (!land.plot(x, z) || rim(x, z) || pond(x, z) <= 1.12 || basin(x, z) || built(x, z, 1) || way(GRAVELS, x, z) <= 1.6 || way(EARTHS, x, z) <= 1.4 || mossGarden(x, z) <= 1) return false;
        for (int[] c : rill()) if (Math.abs(c[0] - x) + Math.abs(c[1] - z) < 2) return false;
        for (int[] t : trees) if (Math.hypot(x - t[0], z - t[1]) < 3) return false;
        return true;
    }

    private void lantern(int x, int z, List<int[]> lit, List<int[]> trees) {
        if (!open(x, z, trees)) return;
        for (int[] q : lit) if (Math.abs(q[0] - x) + Math.abs(q[1] - z) < 8) return;
        lit.add(new int[] {x, z});
        shape.tall(x, 1, z, "stone_lantern", N);
    }

    private void lanterns(double[][] ways, double every, List<int[]> lit, List<int[]> trees) {
        for (double[] w : ways) {
            double run = every / 2;
            int side = 1;
            for (int i = 0; i + 3 < w.length; i += 2) {
                double dx = w[i + 2] - w[i], dz = w[i + 3] - w[i + 1], len = Math.hypot(dx, dz);
                run += len;
                if (len == 0 || run < every) continue;
                run = 0;
                lantern((int) Math.round(w[i] - dz / len * 2.7 * side), (int) Math.round(w[i + 1] + dx / len * 2.7 * side), lit, trees);
                side = -side;
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ water

    /**
     * The pond (its bed, lilies), the basin and the rill in its cut channel, the low stone arch over the neck, the
     * stepping stones over the small lobe, and the pavilion on its piles with its boardwalk from the north shore.
     */
    private void water() {
        for (int x = box[0]; x <= box[2]; x++)
            for (int z = box[1]; z <= box[3]; z++) {
                if (!land.plot(x, z)) continue;
                double p = pond(x, z), n = h(x, z, 41);
                if (p <= 1) {
                    boolean deep = p < 0.55 && pond(x + 1, z) < 0.9 && pond(x - 1, z) < 0.9 && pond(x, z + 1) < 0.9 && pond(x, z - 1) < 0.9;
                    put(x, 1, z, AIR);
                    put(x, 0, z, WATER);
                    put(x, -1, z, deep ? WATER : n < 0.5 ? COARSE : GRAVEL);
                    put(x, -2, z, COARSE);
                    if (p > 0.35 && n > 0.965) put(x, 1, z, LILY);
                } else if (Math.hypot(x - BASIN[0], z - BASIN[1]) <= 3.3) {
                    boolean in = basin(x, z);
                    put(x, 1, z, AIR);
                    put(x, 0, z, in ? WATER : n < 0.4 ? MOSSY : DRESSED);
                    put(x, -1, z, DRESSED);
                }
            }
        List<int[]> rill = rill();
        int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int i = 0; i < rill.size(); i++) {
            int[] c = rill.get(i);
            if (wet(c[0], c[1])) continue;
            int mask = i == 0 ? 2 : 0; // it comes out from under the plinth, east of its first stone
            for (int f = 0; f < 4; f++) {
                int nx = c[0] + dirs[f][0], nz = c[1] + dirs[f][1];
                boolean joins = wet(nx, nz);
                for (int j = Math.max(0, i - 1); j <= Math.min(rill.size() - 1, i + 1); j += 2) joins |= rill.get(j)[0] == nx && rill.get(j)[1] == nz;
                if (joins) mask |= 1 << f;
            }
            put(c[0], 1, c[1], AIR);
            put(c[0], 0, c[1], c(CHANNEL, mask));
        }
        shape.furn(373, 1, -338, "spout", W); // the spring falls out of the plinth's face into its channel
        // the bridge: one low arch a block thick at its haunches and half a block at its crown, the deck a gentle hump
        // of half steps, a kerb half a block high along each side that runs out on the banks; its feet set in them
        int[] rise = {4, 4, 4, 3, 2, 1, 0}, under = {3, 3, 2, 1, 0, 0, 0}; // by cells from the crown: the deck's top and the arch's soffit, in half blocks over the bank
        for (int z = -368; z <= -356; z++) {
            int i = Math.abs(z + 362), bank = z < -362 ? N : S; // bank: the way down off it
            for (int x = 336; x <= 340; x++) {
                boolean side = x == 336 || x == 340;
                for (int y = 1; y <= 5; y++) put(x, y, z, AIR);
                if (i >= 5) put(x, 0, z, h(x, z, 43) < 0.4 ? MOSSY : DRESSED);
                if (i == 6) {
                    if (side) put(x, 1, z, c(SLAB, 0)); // the kerb runs out on the bank
                    continue;
                }
                int top = rise[i] + (side ? 1 : 0);
                for (int y = 1; y <= 3; y++) {
                    int lo = Math.max(under[i], 2 * y - 2), hi = Math.min(top, 2 * y);
                    if (hi - lo == 2) put(x, y, z, i == 4 || i == 2 ? c(STAIR, bank, 1) : DRESSED); // the soffit cut back toward the span
                    else if (hi - lo == 1) put(x, y, z, c(SLAB, 0, lo % 2));
                }
            }
        }
        for (int z = -363; z <= -349; z += 2) { // stepping stones, a stride apart, not in a line
            int x = 350 + (Math.floorMod(z, 4) == 1 ? 1 : 0);
            if (pond(x, z) <= 1) put(x, 0, z, c(STEP, 1));
        }
        pavilion(PAVILION[0], PAVILION[1], true);
        for (int z = -384; z <= PAVILION[1] - 3; z++) put(PAVILION[0], 0, z, pond(PAVILION[0], z) <= 1 ? c(PLANK_SLAB, 1, 1) : EARTH);
        shape.furn(PAVILION[0], 1, PAVILION[1] + 1, "mat", S);
        shape.furn(PAVILION[0] - 1, 1, PAVILION[1], "mat", S);
        shape.furn(PAVILION[0] + 1, 1, PAVILION[1] - 1, "low_table", S);
        shape.furn(PAVILION[0] + 1, 2, PAVILION[1] - 1, "tea_set", S, 1);
        shape.furn(PAVILION[0], 5, PAVILION[1], "hanging_lamp", N);
    }

    /**
     * An open pavilion five square round (x, z): four carved posts, a ring of beams on braces, a low pyramid of bronze
     * sheets with a bronze knob. On the water its floor is boards on piles, on land flags in a kerb level with the turf.
     */
    private void pavilion(int x, int z, boolean water) {
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                int m = Math.max(Math.abs(dx), Math.abs(dz)), half = 9 + (3 - m);
                put(x + dx, half / 2, z + dz, m == 0 ? ROOF : c(ROOF_SLAB, 0, half & 1));
                if (m == 3) continue;
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                for (int y = 1; y <= 3; y++) put(x + dx, y, z + dz, corner ? c(POST, y - 1) : AIR);
                if (m == 2) put(x + dx, 4, z + dz, corner ? c(TIMBER, 2) : c(TIMBER, Math.abs(dz) == 2 ? 0 : 1));
                if (water) {
                    put(x + dx, 0, z + dz, corner ? c(TIMBER, 2) : c(PLANK_SLAB, 1, 1));
                    if (corner) put(x + dx, -1, z + dz, c(TIMBER, 2));
                } else put(x + dx, 0, z + dz, m == 2 ? DRESSED : c(PAVE, m == 0 ? 2 : 0));
            }
        for (int s = -1; s <= 1; s += 2) { // a brace each way from every post, under the beams
            put(x + s, 3, z - 2, c(BRACKET, s < 0 ? E : W));
            put(x + s, 3, z + 2, c(BRACKET, s < 0 ? E : W));
            put(x - 2, 3, z + s, c(BRACKET, s < 0 ? S : N));
            put(x + 2, 3, z + s, c(BRACKET, s < 0 ? S : N));
        }
        shape.furn(x, 7, z, "finial", N);
    }

    // ------------------------------------------------------------------------------------------------ gates, stones

    /** A timber gate over a way through the wall: two posts, a beam across on braces, a little roof; the sigil on a stone at each foot. */
    private void gateway(int x, int z, boolean alongX) {
        int ax = alongX ? 1 : 0, az = 1 - ax;
        for (int s = -3; s <= 3; s++) {
            int px = x + ax * s, pz = z + az * s;
            if (Math.abs(s) == 3) {
                put(px, 1, pz, SIGIL);
                for (int y = 2; y <= 4; y++) put(px, y, pz, c(POST, y == 2 ? 0 : y == 4 ? 2 : 1));
            } else {
                for (int y = 1; y <= 4; y++) put(px, y, pz, AIR);
                if (Math.abs(s) == 2) put(px, 4, pz, c(BRACKET, alongX ? (s < 0 ? E : W) : s < 0 ? S : N));
            }
            put(px, 5, pz, c(TIMBER, alongX ? 0 : 1));
        }
        for (int s = -4; s <= 4; s++)
            for (int t = -1; t <= 1; t++) put(x + ax * s + az * t, 6, z + az * s + ax * t, t == 0 ? ROOF : c(ROOF_SLAB, 0));
        put(x + ax * 4, 5, z + az * 4, c(SLAB, 0, 1)); // the beam's ends carry the roof's
        put(x - ax * 4, 5, z - az * 4, c(SLAB, 0, 1));
    }

    private void gates() {
        gateway(288, -345, false);
        gateway(400, -430, true);
        for (int x : new int[] {397, 403}) // the wall carried in from the park's slanting edge to the north gate's posts
            for (int z = -431; land.plot(x, z) && !rim(x, z); z--) {
                put(x, 1, z, h(x, z, 21) < 0.4 ? MOSSY : STONE);
                put(x, 2, z, c(SLAB, 0));
            }
        shape.tall(292, 1, -349, "carved_stone", E);
        shape.tall(396, 1, -427, "carved_stone", S);
    }

    /** A standing stone on the ground block at y: n blocks tall. */
    private void monolith(int x, int y, int z, int n) {
        for (int i = 1; i <= n; i++) put(x, y + i, z, c(MONOLITH, i == n ? 2 : i == 1 ? 0 : 1));
    }

    /** The ring of nine old stones with a flat stone in its middle; the shrines by the paths; lone standing stones; boulders. */
    private void stones() {
        for (int k = 0; k < 9; k++) {
            double a = k * 6.283 / 9 + 0.2;
            int x = RING[0] + (int) Math.round(Math.cos(a) * 8), z = RING[1] + (int) Math.round(Math.sin(a) * 8);
            monolith(x, 0, z, k % 4 == 1 ? 2 : k % 3 == 0 ? 4 : 3);
        }
        shape.furn(RING[0], 1, RING[1], "offering_stone", S);
        shape.furn(RING[0] + 1, 1, RING[1] - 1, "incense_burner", S);
        shape.row(RING[0] - 1, 1, RING[1] - 5, "prayer_ribbons", S, 3);
        int[] f = {0, -1, 1, 0, 0, 1, -1, 0};
        for (int[] s : SHRINES) { // a wayside shrine, a stone for gifts before it
            shape.tall(s[0], 1, s[1], "shrine", s[2]);
            shape.furn(s[0] + f[s[2] * 2], 1, s[1] + f[s[2] * 2 + 1], "offering_stone", s[2]);
        }
        for (int[] m : new int[][] {{316, -338, 3}, {376, -344, 2}, {410, -372, 3}, {444, -300, 2}, {366, -280, 4}, {428, -282, 3}, {480, -300, 3}, {336, -402, 2}}) monolith(m[0], 0, m[1], m[2]);
        for (int[] b : new int[][] {{362, -343, 1}, {366, -344, 3}, {356, -349, 2}, {309, -360, 2}, {334, -384, 1}, {343, -350, 0}, {300, -366, 3}, {310, -361, 0}, {333, -385, 2}})
            shape.furn(b[0], 1, b[1], "boulder", (b[0] + b[1]) & 3, b[2]); // boulders by the water
        shape.furn(364, 1, -345, "sigil_stone", N); // the basin's stone, and the dipper by it
        shape.furn(367, 1, -344, "dipper_stand", W);
    }

    // ------------------------------------------------------------------------------------------------ trees

    private void trees() {
        for (int[] t : treeList(land)) shape.tree(t[0], 0, t[1], t[2], t[3], t[4], t[0] * 31 + t[1]);
    }
}
