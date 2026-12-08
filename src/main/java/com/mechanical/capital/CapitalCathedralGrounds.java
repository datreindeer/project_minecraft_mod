package com.mechanical.capital;

import static com.mechanical.capital.CapitalCathedralShape.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Cathedral's close (docs/capital-plan.md, "Cathedral: bygget"), as pure geometry like {@link CapitalCathedralShape}:
 * the parvis before the front, the cloister with its west range and chapter house, the sacristy, the upper churchyard,
 * the lower graveyard under the terrace wall, the canons' walk round the chevet and the edges where the close meets the
 * town. Heights are over the Cathedral's ground (its top block is 0; the lower graveyard's is {@link #LOW}).
 * What the town has round the close is asked of a {@link Land}, so the whole can be run and drawn outside the game.
 */
final class CapitalCathedralGrounds {
    /** The town at a plan block, as the plan and the houses have it. */
    interface Land {
        /** Whether (x, z) is the Cathedral's own ground. */
        boolean plot(int x, int z);

        /** The plan's level there (24 the church's, 14 the lower town's), -1 outside the wall. */
        int level(int x, int z);

        /** Whether it is unpaved land no house stands on and no way crosses: a yard, turf. */
        boolean open(int x, int z);
    }

    record Piece(String name, int x0, int z0, int x1, int z1, Consumer<CapitalCathedralGrounds> build) {}

    /** A place kept for a piece of the furniture set (scripts/castle_furniture_cathedral.py's ids; open_grave: a pit to dig): what, where over the ground, the way it faces. */
    record Spot(String what, int x, int y, int z, int facing) {}

    /** The lower graveyard's top ground block. */
    static final int LOW = -10;
    /** Plants (a of PLANT): the double ones take b 1 for their upper half. */
    static final int SHORT = 0, FERN = 1, TALL = 2, LARGE_FERN = 3, DAISY = 4, POPPY = 5, CORNFLOWER = 6, ALLIUM = 7, BLUET = 8, LILY = 9, TULIP = 10, BUSH = 11, ROSE = 12;

    private final Out out;
    private final Land land;
    private int[] box;
    private int g;
    /** Writes outside the piece's box (lost in the game), and all writes. */
    int astray, writes;
    /** The places this piece kept for furniture. */
    final List<Spot> spots = new ArrayList<>();

    CapitalCathedralGrounds(Out out, Land land) {
        this.out = out;
        this.land = land;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("cathedral parvis", -17, -327, 112, -286, CapitalCathedralGrounds::parvis));
        l.add(new Piece("cathedral west close", -17, -482, 20, -299, CapitalCathedralGrounds::close));
        l.add(new Piece("cathedral cloister", 1, -433, 31, -386, CapitalCathedralGrounds::cloister));
        l.add(new Piece("cathedral west range", -13, -432, 1, -380, CapitalCathedralGrounds::range));
        l.add(new Piece("cathedral chapter house", 2, -387, 26, -358, CapitalCathedralGrounds::chapterHouse));
        l.add(new Piece("cathedral sacristy", 89, -499, 115, -481, CapitalCathedralGrounds::sacristy));
        l.add(new Piece("cathedral upper churchyard", 89, -434, 122, -327, CapitalCathedralGrounds::churchyard));
        l.add(new Piece("cathedral graveyard", 122, -501, 182, -353, CapitalCathedralGrounds::graveyard));
        l.add(new Piece("cathedral graveyard walls", 122, -501, 182, -330, CapitalCathedralGrounds::graveyardWalls));
        l.add(new Piece("cathedral canons walk", -16, -556, 121, -479, CapitalCathedralGrounds::canons));
        l.add(new Piece("cathedral precinct", 60, -353, 122, -286, CapitalCathedralGrounds::precinct));
        return l;
    }

    /** Runs one piece into the sink; y is given over {@code ground}, the Cathedral's top ground block. */
    void run(Piece p, int ground) {
        box = new int[] {p.x0(), p.z0(), p.x1(), p.z1()};
        g = ground;
        p.build().accept(this);
    }

    private void put(int x, int y, int z, int code) {
        if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) {
            astray++;
            return;
        }
        writes++;
        out.put(x, g + y, z, code);
    }

    private void fill(int x0, int y0, int z0, int x1, int y1, int z1, int code) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                for (int y = y0; y <= y1; y++) put(x, y, z, code);
    }

    private void spot(String what, int x, int y, int z, int facing) {
        spots.add(new Spot(what, x, y, z, facing));
    }

    // ------------------------------------------------------------------------------------------------ chance

    /** A number in [0, 1) of a place alone, so every run agrees. */
    static double h(int x, int z, int salt) {
        long v = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        v ^= v >>> 29;
        v *= 0xBF58476D1CE4E5B9L;
        v ^= v >>> 32;
        return (v & 0xFFFFFF) / (double) 0x1000000;
    }

    /** Smooth chance in [0, 1): patches {@code cell} blocks across. */
    static double noise(int x, int z, double cell, int salt) {
        double fx = x / cell, fz = z / cell;
        int x0 = (int) Math.floor(fx), z0 = (int) Math.floor(fz);
        double tx = fx - x0, tz = fz - z0;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        return (h(x0, z0, salt) * (1 - tx) + h(x0 + 1, z0, salt) * tx) * (1 - tz) + (h(x0, z0 + 1, salt) * (1 - tx) + h(x0 + 1, z0 + 1, salt) * tx) * tz;
    }

    /** How far (x, z) lies from the line through the points p (x, z pairs). */
    static double line(double x, double z, double... p) {
        double best = 1e9;
        for (int i = 0; i + 3 < p.length; i += 2) {
            double ex = p[i + 2] - p[i], ez = p[i + 3] - p[i + 1], l = ex * ex + ez * ez;
            double t = l == 0 ? 0 : Math.max(0, Math.min(1, ((x - p[i]) * ex + (z - p[i + 1]) * ez) / l));
            best = Math.min(best, Math.hypot(x - p[i] - ex * t, z - p[i + 1] - ez * t));
        }
        return best;
    }

    /** Whether (x, z) is the church's own level of the close. */
    private boolean high(int x, int z) {
        return land.plot(x, z) && land.level(x, z) == 24;
    }

    // ------------------------------------------------------------------------------------------------ small things

    /** A plant on the ground block at y; the tall ones with their upper half. */
    private void plant(int x, int y, int z, int kind) {
        put(x, y + 1, z, c(PLANT, kind));
        if (kind == TALL || kind == LARGE_FERN || kind == ROSE) put(x, y + 2, z, c(PLANT, kind, 1));
    }

    private static final int[] WILD = {SHORT, SHORT, SHORT, TALL, FERN, TALL, LARGE_FERN, DAISY, POPPY, CORNFLOWER, BUSH, SHORT}, HERBS = {FERN, ALLIUM, BLUET, LILY, DAISY, BUSH, ALLIUM, LILY},
            MEADOW = {DAISY, POPPY, CORNFLOWER, ALLIUM, BLUET, TULIP};

    /** A street lamp standing on the ground block at y. */
    private void lamp(int x, int y, int z) {
        for (int i = 0; i < 4; i++) put(x, y + 1 + i, z, c(LAMP, 0, i == 0 ? 0 : i == 3 ? 3 : 1));
    }

    /**
     * A gravel walk's cell d from its middle line, half {@code w} wide: the walk swells and narrows slowly along its way,
     * never by a lone cell (the gravel block frays its own edge into the soil beside it). Whether it took the cell.
     */
    private boolean walk(int x, int y, int z, double d, double w) {
        if (d > w + noise(x, z, 7, 31) * 0.8) return false; // only ever wider: a slanting walk stays joined side to side
        put(x, y, z, GRAVEL);
        return true;
    }

    /**
     * A length of low wall on the ground block at y: a course of ashlar, a coping, an iron railing along {@code axis};
     * or a pier of cut stone under a cap.
     */
    private void lowWall(int x, int y, int z, int axis, boolean pier, boolean tall) {
        put(x, y, z, TRIM);
        if (pier) {
            for (int i = 1; i <= (tall ? 4 : 3); i++) put(x, y + i, z, TRIM);
            put(x, y + (tall ? 5 : 4), z, c(SLAB, 0));
            return;
        }
        put(x, y + 1, z, WALL);
        put(x, y + 2, z, TRIM);
        put(x, y + 3, z, c(RAILING, axis));
    }

    /** A stone cross on a stepped base on the ground block at y: the preaching cross, the graveyard's high cross. */
    private void highCross(int x, int y, int z, int shaft) {
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                int m = Math.max(Math.abs(dx), Math.abs(dz));
                put(x + dx, y, z + dz, TRIM);
                if (m == 2) put(x + dx, y + 1, z + dz, Math.abs(dx) == Math.abs(dz) ? c(DARK_SLAB, 0) : c(DARK_STAIR, Math.abs(dx) == 2 ? (dx < 0 ? E : W) : dz < 0 ? S : N));
                else {
                    put(x + dx, y + 1, z + dz, DARK);
                    if (m == 1) put(x + dx, y + 2, z + dz, Math.abs(dx) == Math.abs(dz) ? c(SLAB, 0) : c(STAIR, dx != 0 ? (dx < 0 ? E : W) : dz < 0 ? S : N));
                }
            }
        put(x, y + 2, z, TRIM);
        put(x, y + 3, z, c(PIER, 0));
        for (int i = 4; i < 4 + shaft; i++) put(x, y + i, z, c(PIER, 1));
        int t = y + 4 + shaft;
        put(x, t, z, c(PIER, 2));
        put(x, t + 1, z, TRIM);
        put(x, t + 2, z, TRIM);
        put(x - 1, t + 2, z, c(SLAB, 0, 1));
        put(x + 1, t + 2, z, c(SLAB, 0, 1));
        put(x, t + 3, z, POST);
        put(x, t + 4, z, FINIAL);
    }

    // ------------------------------------------------------------------------------------------------ trees

    private void leaf(int x, int y, int z, int code) {
        put(x, y, z, code);
    }

    /** A yew on the ground block at y: old, broad and dark, on two or three leaning stems; its crown {@code r} blocks to a side. */
    private void yew(int x, int y, int z, double r, int salt) {
        int R = (int) Math.ceil(r) + 1;
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++)
                for (int dy = 2; dy <= 3 + r * 1.3; dy++) {
                    double v = (dy - 2 - r * 0.5) / (r * 0.8), d = Math.hypot(dx, dz) / r;
                    if (d * d + v * v + (h(x + dx * 7 + dy, z + dz * 5 - dy, salt + 3) - 0.5) * 0.4 <= 1) leaf(x + dx, y + dy, z + dz, YEW_LEAF);
                }
        int stems = 2 + (int) (h(x, z, salt) * 2);
        for (int s = 0; s < stems; s++) {
            double a = (h(x + s, z, salt + 1) + s) * 6.283 / stems, lean = 0.3 + h(x, z + s, salt + 2) * 0.3;
            int n = (int) (2 + r * 0.8);
            for (int i = 1; i <= n; i++)
                put(x + (int) Math.round(Math.cos(a) * (0.4 + lean * (i - 1))), y + i, z + (int) Math.round(Math.sin(a) * (0.4 + lean * (i - 1))), c(YEW_LOG, 0, 1));
        }
        put(x, y + 1, z, c(YEW_LOG, 0));
        put(x, y + 2, z, c(YEW_LOG, 0, 1));
    }

    /** A yew grown as a column, {@code n} high: the walk's dark exclamation marks. */
    private void spire(int x, int y, int z, int n) {
        for (int dy = 2; dy <= n; dy++) {
            int rr = dy >= n - 1 ? 0 : dy >= n - 3 || dy == 2 ? 1 : 2;
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) if (Math.abs(dx) + Math.abs(dz) <= rr) leaf(x + dx, y + dy, z + dz, YEW_LEAF);
        }
        for (int dy = 1; dy <= n - 2; dy++) put(x, y + dy, z, c(YEW_LOG, 0));
    }

    /** A pollarded lime: a short stout trunk, a knuckled head, a tight round crown. */
    private void lime(int x, int y, int z, int salt) {
        int t = 4 + (int) (h(x, z, salt) * 2);
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                for (int dy = t; dy <= t + 5; dy++) {
                    double v = (dy - t - 2.2) / 2.3, d = Math.hypot(dx, dz) / 2.7;
                    if (d * d + v * v + (h(x + dx * 3 + dy, z + dz * 7 + dy, salt + 5) - 0.5) * 0.45 <= 1) leaf(x + dx, y + dy, z + dz, LIME_LEAF);
                }
        for (int dy = 1; dy <= t; dy++) put(x, y + dy, z, c(LIME_LOG, 0));
        put(x, y + t + 1, z, c(LIME_LOG, 0, 1));
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (h(x + d[0], z + d[1], salt + 6) < 0.6) put(x + d[0], y + t + 1, z + d[1], c(LIME_LOG, d[0] != 0 ? 1 : 2, 1));
    }

    /** An old tree leaning the way (dx, dz): a bent bole, a thin crown, a dead limb. */
    private void leaner(int x, int y, int z, int dx, int dz, int salt) {
        int tx = x + dx * 3, tz = z + dz * 3, ty = y + 8;
        for (int[] b : new int[][] {{0, 0, 0}, {dx * 2, dz * 2, -1}, {-dz * 2, dx * 2, 1}})
            for (int ex = -3; ex <= 3; ex++)
                for (int ez = -3; ez <= 3; ez++)
                    for (int ey = -2; ey <= 2; ey++)
                        if (ex * ex + ez * ez + ey * ey * 1.6 + (h(tx + ex * 3 + ey, tz + ez * 5 + b[2], salt) - 0.5) * 3 <= 5.5) leaf(tx + b[0] + ex, ty + b[2] + ey, tz + b[1] + ez, LIME_LEAF);
        for (int i = 1; i <= 7; i++) put(x + dx * (i / 2), y + i, z + dz * (i / 2), c(LIME_LOG, 0, i > 1 ? 1 : 0));
        put(x - dx, y + 5, z - dz, c(LIME_LOG, dx != 0 ? 1 : 2, 1)); // the dead limb, pointing back
        put(x - dx * 2, y + 6, z - dz * 2, c(LIME_LOG, dx != 0 ? 1 : 2, 1));
    }

    /** A raised bed five square round (x, z): a kerb of cut stone, earth and low plants within; the tree is the caller's. */
    private void bed(int x, int y, int z, int salt) {
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                put(x + dx, y, z + dz, edge ? TRIM : DIRT);
                put(x + dx, y + 1, z + dz, edge ? TRIM : h(x + dx, z + dz, salt) < 0.3 ? PODZOL : h(x + dx, z + dz, salt) < 0.5 ? MOSS : GRASS);
                if (edge && Math.abs(dx) == Math.abs(dz)) put(x + dx, y + 2, z + dz, c(SLAB, 0));
                if (!edge && (dx != 0 || dz != 0) && h(x + dx, z + dz, salt + 1) < 0.7) put(x + dx, y + 2, z + dz, c(PLANT, HERBS[(int) (h(x + dx, z + dz, salt + 2) * HERBS.length)]));
            }
    }

    // ------------------------------------------------------------------------------------------------ the parvis

    /** The limes' beds on the parvis: the middles of its paved fields. */
    private static final int[][] BEDS = {{18, -302}, {28, -302}, {38, -302}, {48, -302}, {72, -302}, {82, -302}, {18, -312}, {28, -312}, {92, -312}, {102, -312}};

    /**
     * The parvis before the front, from the steps to the street: a processional way on the axis banded in black with a
     * crimson stone in each band, either side fields of ivory flags in black borders, a worn lozenge in each; pollarded
     * limes in kerbed beds in two rows, a preaching cross west of the way, lamps and benches. Its edge to the street is a
     * black border with bollards (the way itself stays open); the street beyond is the town's.
     */
    private void parvis() {
        for (int x = -16; x <= 112; x++)
            for (int z = -326; z <= -286; z++) {
                if (!high(x, z) || x < 13 || z <= -319 && x >= 18 && x <= 102) continue;
                boolean rim = !high(x + 1, z) || !high(x - 1, z) || !high(x, z + 1) || !high(x, z - 1);
                int dx = Math.abs(x - AX), code;
                if (rim || x == 13) code = c(PAVE, 1);
                else if (dx <= 6) code = Math.floorMod(z, 5) == 2 && dx <= 5 ? (dx == 0 ? c(FLOOR, 2) : c(PAVE, 1)) : c(PAVE, 0);
                else {
                    int u = Math.floorMod(dx - 7, 10), v = Math.floorMod(z + 317, 10), m = Math.abs(u - 5) + Math.abs(v - 5);
                    code = u == 0 || v == 0 || m == 0 ? c(PAVE, 1) : m <= 2 ? c(PAVE, 2) : c(PAVE, h(x, z, 11) < 0.12 ? 2 : 0);
                }
                put(x, 0, z, code);
                if (rim && !drop(x, z) && dx > 6 && Math.floorMod(x + z * 2, 4) == 0) put(x, 1, z, c(BOLLARD, 0));
            }
        for (int[] b : BEDS) {
            if (!roomy(b[0], b[1], 3)) continue;
            bed(b[0], 0, b[1], 41);
            lime(b[0], 1, b[1], 42);
            if (b[1] == -302 && roomy(b[0], b[1] + 4, 1)) put(b[0], 1, b[1] + 3, c(BENCH, S));
            if (b[1] == -312) put(b[0], 1, b[1] + 3, c(BENCH, S));
        }
        highCross(48, 0, -312, 4);
        spot("kneeler", 48, 1, -309, N);
        for (int[] p : new int[][] {{53, -307}, {67, -307}, {53, -297}, {67, -297}, {33, -317}, {87, -317}, {13, -307}, {97, -307}}) if (roomy(p[0], p[1], 1)) lamp(p[0], 0, p[1]);
    }

    /** Whether the close's ground is whole {@code r} round (x, z). */
    private boolean roomy(int x, int z, int r) {
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) if (!high(x + dx, z + dz)) return false;
        return true;
    }

    /** Whether the lower town lies under (x, z)'s side: the close's edge is a drop there, not a street's kerb. */
    private boolean drop(int x, int z) {
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (!land.plot(x + d[0], z + d[1]) && land.level(x + d[0], z + d[1]) == 14) return true;
        return false;
    }

    // ------------------------------------------------------------------------------------------------ the west close

    /**
     * The close's west side, from the transept's forecourt to the parvis: a flagged footway along the main street's kerb,
     * the forecourt before the west portal paved in the parvis's stones, a low railed wall from the west range south
     * with a gate, and within it a lawn of pollarded limes with a gravel walk to the parvis and herb beds under the
     * chapter house.
     */
    private void close() {
        double[] path = {-11, -346, 1, -345, 11, -332, 13, -321};
        for (int x = -16; x <= 19; x++)
            for (int z = -480; z <= -300; z++) {
                if (!high(x, z)) continue;
                boolean forecourt = z >= -478 && z <= -434 && x >= -11 && x <= -1;
                if (x <= -12 && !(z < -478)) { // the footway
                    put(x, 0, z, c(FLAG, h(x, z, 12) < 0.2 ? 2 : h(x, z, 12) < 0.7 ? 1 : 0));
                    continue;
                }
                if (forecourt) {
                    boolean edge = x == -11 || z == -478 || z == -434, way = Math.abs(z - CZ) <= 4;
                    put(x, 0, z, edge || Math.abs(z - CZ) == 4 ? c(PAVE, 1) : way ? c(PAVE, 0) : Math.floorMod(x + z, 6) == 0 || Math.floorMod(x - z, 6) == 0 ? c(PAVE, 2) : c(PAVE, 0));
                    continue;
                }
                if (z < -380 || x < -11 || z > -327 && x >= 13) continue; // the range, the cloister and the parvis are their own
                if (x == -11 && z <= -331) { // the precinct wall
                    boolean gate = Math.abs(z + 346) <= 1;
                    if (gate) put(x, 0, z, c(PAVE, 1));
                    else lowWall(x, 0, z, 1, Math.abs(z + 346) == 2 || z == -331 || Math.floorMod(z, 7) == 0, Math.abs(z + 346) == 2);
                    continue;
                }
                if (Math.hypot(x - 14, z + 370) < 12 || x >= 19 && z >= -353) continue; // the chapter house, the tower
                if (!high(x + 1, z) || !high(x - 1, z) || !high(x, z + 1) || !high(x, z - 1)) { // the lawn's kerb where it meets the street
                    put(x, 0, z, TRIM);
                    continue;
                }
                double d = line(x, z, path);
                if (walk(x, 0, z, d, 1.2)) continue;
                if (x >= 4 && x <= 17 && z >= -357 && z <= -354 && x != 10 && x != 11) { // the herb beds
                    boolean edge = x == 4 || x == 9 || x == 12 || x == 17 || z == -357 || z == -354;
                    put(x, 0, z, edge ? TRIM : h(x, z, 13) < 0.5 ? PODZOL : COARSE);
                    if (edge) put(x, 1, z, c(SLAB, 0));
                    else if (h(x, z, 14) < 0.85) put(x, 1, z, c(PLANT, HERBS[(int) (h(x, z, 15) * HERBS.length)]));
                    continue;
                }
                lawn(x, 0, z, 0.05);
            }
        for (int[] t : new int[][] {{-6, -374}, {-6, -363}, {-6, -353}, {-6, -338}, {-5, -326}, {3, -316}, {-6, -312}, {4, -305}, {9, -344}})
            if (roomy(t[0], t[1], 2)) lime(t[0], 0, t[1], 43);
        lamp(-9, 0, -462);
        lamp(-9, 0, -450);
        lamp(-10, 0, -349);
        put(-6, 1, -476, c(BENCH, S));
        put(-6, 1, -436, c(BENCH, N));
        put(-1, 1, -340, c(BENCH, W));
    }

    /** A lawn's cell: now and then a tuft, in patches a flower of the meadow. The turf itself is the town's. */
    private void lawn(int x, int y, int z, double tufts) {
        double r = h(x, z, 16);
        if (noise(x, z, 9, 17) > 0.72 && r < 0.3) put(x, y + 1, z, c(PLANT, MEADOW[(int) (noise(x, z, 30, 18) * MEADOW.length)]));
        else if (r < tufts) put(x, y + 1, z, c(PLANT, SHORT));
    }

    // ------------------------------------------------------------------------------------------------ the cloister

    private static final int CX0 = 5, CX1 = 23, CZ0 = -426, CZ1 = -392;

    /** The transept's and the nave's buttresses the cloister's back walls run into. */
    private static boolean tipN(int x) {
        return x >= 6 && x <= 8 || x >= 16 && x <= 18 || x >= 26 && x <= 28;
    }

    private static boolean tipE(int z) {
        return Math.floorMod(z + 424, 10) <= 2;
    }

    /**
     * The cloister south of the west transept: four walks round a garth, each an arcade of narrow pointed lights on
     * colonnettes over a dwarf wall, a buttressed pier at every third, under a lean-to of slates that rises to the walk's
     * back wall (the transept's buttresses north, the nave's east, the west range). Joists under the slates, wall
     * lanterns, the floor flagged. In the garth a gravel cross from four triple doorways to a roofed well, herb beds in
     * three quarters and a yew in the fourth. A door from the nave's fifth chapel comes down into the east walk.
     */
    private void cloister() {
        yew(19, 0, -418, 3, 51);
        for (int x = 1; x <= 27; x++)
            for (int z = -431; z <= -387; z++) {
                boolean garth = x > CX0 && x < CX1 && z > CZ0 && z < CZ1, line = !garth && x >= CX0 && x <= CX1 && z >= CZ0 && z <= CZ1;
                boolean back = z == -431 || x == 27 || z == -387, tip = z == -431 && tipN(x) || x == 27 && tipE(z);
                int d = Math.max(Math.max(6 - x, x - 22), Math.max(-425 - z, z + 393)), H = 13 + d;
                if (garth) {
                    garth(x, z);
                    if (d == 0) put(x, 6, z, c(SLATE_SLAB, 0)); // the eaves hang a block out
                    continue;
                }
                if (tip) continue;
                if (back) {
                    boolean door = x == 27 && z >= -398 && z <= -396 || z == -387 && x >= 13 && x <= 15;
                    put(x, 0, z, door ? c(PAVE, 1) : WALL);
                    for (int y = 1; y <= (H - 3) / 2; y++) put(x, y, z, door && y <= 3 ? AIR : WALL);
                } else if (line) continue; // the arcade stands after the garth is laid
                else {
                    put(x, 0, z, c(PAVE, h(x, z, 21) < 0.3 ? 2 : 0));
                    for (int y = 1; y <= 5; y++) put(x, y, z, AIR);
                }
                put(x, H % 2 == 0 ? H / 2 - 1 : (H - 1) / 2, z, H % 2 == 0 ? SLATE : c(SLATE_SLAB, 0));
            }
        for (int x = CX0; x <= CX1; x++)
            for (int z = CZ0; z <= CZ1; z++)
                if (x == CX0 || x == CX1 || z == CZ0 || z == CZ1) {
                    arcade(x, z);
                    put(x, 6, z, SLATE);
                }
        for (int k = 0; k <= 18; k += 2) { // joists over the north and south walks, lanterns on their back walls
            for (int z = -430; z <= -427; z++) put(CX0 + k, 5, z, c(BEAM, 1));
            for (int z = -391; z <= -388; z++) put(CX0 + k, 5, z, c(BEAM, 1));
            if (k % 6 == 0 && k > 0 && k < 18) {
                put(CX0 + k, 4, -430, c(LANTERN, S));
                put(CX0 + k, 4, -388, c(LANTERN, N));
            }
        }
        for (int k = 0; k <= 34; k += 2) {
            for (int x = 1; x <= 4; x++) put(x, 5, CZ0 + k, c(BEAM, 0));
            for (int x = 24; x <= 26; x++) put(x, 5, CZ0 + k, c(BEAM, 0));
            if (k % 8 == 4 && !tipE(CZ0 + k + 1)) put(26, 4, CZ0 + k + 1, c(LANTERN, W));
            if (k % 8 == 4) put(1, 4, CZ0 + k + 1, c(LANTERN, E));
        }
        // the door from the nave's chapel: through the window's foot, two steps down into the pocket between the buttresses
        for (int z = -398; z <= -396; z++) {
            for (int x = 30; x <= 31; x++) for (int y = 3; y <= 6; y++) put(x, y, z, AIR);
            put(31, 7, z, TRIM);
            put(29, 1, z, WALL);
            put(29, 2, z, c(DARK_STAIR, E));
            put(28, 1, z, c(DARK_STAIR, E));
        }
        for (int z = -401; z <= -395; z++) for (int x = 28; x <= 29; x++) put(x, 0, z, c(PAVE, 2));
        for (int[] s : new int[][] {{3, -430, S}, {10, -430, S}, {20, -430, S}, {26, -417, W}, {26, -409, W}, {26, -389, W}, {8, -388, N}, {20, -388, N}}) spot("cloister_bench", s[0], 1, s[1], s[2]);
        spot("stoup", 26, 1, -399, W);
    }

    /** One cell of the arcade's line: a pier, a colonnette or a light. */
    private void arcade(int x, int z) {
        boolean alongX = z == CZ0 || z == CZ1;
        int k = alongX ? x - CX0 : z - CZ0, n = alongX ? 18 : 34, e = Math.min(k, n - k), mid = n / 2;
        boolean corner = (x == CX0 || x == CX1) && (z == CZ0 || z == CZ1), heavy = corner || e % 6 == 0 && e <= 12, post = k % 2 == 0, door = Math.abs(k - mid) <= 2;
        put(x, 0, z, door && !post ? c(PAVE, 1) : TRIM);
        if (heavy) {
            for (int y = 1; y <= 4; y++) put(x, y, z, TRIM);
            if (!corner) { // its buttress, in the garth
                int bx = x + (alongX ? 0 : x == CX0 ? 1 : -1), bz = z + (alongX ? (z == CZ0 ? 1 : -1) : 0), face = alongX ? (z == CZ0 ? N : S) : x == CX0 ? W : E;
                put(bx, 0, bz, TRIM);
                put(bx, 1, bz, TRIM);
                put(bx, 2, bz, TRIM);
                put(bx, 3, bz, c(WEATHER, face));
            }
        } else if (post) {
            put(x, 1, z, door ? POST : TRIM);
            put(x, 2, z, POST);
            put(x, 3, z, POST);
            put(x, 4, z, TRIM);
        } else {
            put(x, 1, z, door ? AIR : TRIM);
            put(x, 2, z, AIR);
            put(x, 3, z, AIR);
            put(x, 4, z, c(ARCH, alongX ? E : N, 3));
        }
        put(x, 5, z, BAND);
    }

    private void garth(int x, int z) {
        int cx = 14, cz = -409, dx = Math.abs(x - cx), dz = Math.abs(z - cz);
        if (dx <= 1 && dz <= 1) { // the well: a kerb round the water, four posts, a little roof of slates
            boolean mid = dx == 0 && dz == 0, corner = dx == 1 && dz == 1;
            put(x, 0, z, mid ? WATER : TRIM);
            put(x, 1, z, mid ? WATER : corner ? TRIM : c(STAIR, dx == 1 ? (x < cx ? E : W) : z < cz ? S : N));
            if (corner) for (int y = 2; y <= 3; y++) put(x, y, z, POST);
            put(x, 4, z, mid ? SLATE : c(SLATE_SLAB, 0));
            if (mid) put(x, 5, z, c(PINNACLE, 0, 1));
            return;
        }
        if (dx <= 1 || dz <= 1 || Math.hypot(dx, dz) <= 3.4) {
            put(x, 0, z, GRAVEL);
            return;
        }
        boolean bedX = x >= 7 && x <= 11 || x >= 17 && x <= 21, north = z >= -423 && z <= -414, south = z >= -404 && z <= -395;
        if (bedX && (south || north && x <= 11)) {
            boolean edge = x == 7 || x == 11 || x == 17 || x == 21 || z == -423 || z == -414 || z == -404 || z == -395;
            put(x, 0, z, edge ? TRIM : h(x, z, 23) < 0.5 ? PODZOL : COARSE);
            if (edge) put(x, 1, z, c(SLAB, 0));
            else if (h(x, z, 24) < 0.85) put(x, 1, z, c(PLANT, HERBS[(int) (noise(x, z, 2.5, 25) * HERBS.length)]));
            return;
        }
        if (Math.hypot(x - 19, z + 418) > 1.5) lawn(x, 0, z, 0.04);
    }

    // ------------------------------------------------------------------------------------------------ the west range

    private static final int RX0 = -11, RX1 = 0, RZ0 = -431, RZ1 = -381;

    /**
     * The west range between the cloister and the main street: two floors of ashlar on a black plinth under a steep
     * slate roof between coped gables, buttressed to the street. Below, from the north: the refectory (z -430..-409), the
     * slype through from the street's door to the cloister's (z -407..-405), a parlour (z -403..-392) and the stair's
     * hall (z -390..-382); above, one dormitory under the open roof with an oriel to the street. Shells and floors only.
     */
    private void range() {
        for (int x = RX0; x <= RX1; x++)
            for (int z = RZ0; z <= RZ1; z++) {
                boolean edge = x == RX0 || x == RX1 || z == RZ0 || z == RZ1, slype = z >= -407 && z <= -405, cross = z == -408 || z == -404 || z == -391;
                boolean stair = x >= -10 && x <= -9 && z >= -388 && z <= -383;
                if (edge) {
                    put(x, 0, z, WALL);
                    for (int y = 1; y <= 13; y++) put(x, y, z, y == 1 ? DARK : y == 7 && x != RX1 ? BAND : WALL);
                    continue;
                }
                put(x, 0, z, slype ? c(FLOOR, (x + z) & 1) : c(PAVE, h(x, z, 26) < 0.35 ? 2 : 0));
                for (int y = 1; y <= 6; y++) put(x, y, z, cross && !(y <= 3 && (x == -6 || x == -5)) ? WALL : y == 6 && Math.floorMod(z, 3) == 0 && !stair ? c(BEAM, 0) : AIR);
                put(x, 7, z, stair ? AIR : cross ? WALL : PLANKS);
                for (int y = 8; y <= 13; y++) put(x, y, z, y == 13 && Math.floorMod(z - RZ0, 6) == 3 ? c(BEAM, 0) : AIR);
                if ((x == -8 || x == -3) && Math.floorMod(z, 5) == 0) {
                    if (!cross) put(x, 5, z, LIGHT);
                    put(x, 11, z, LIGHT);
                }
            }
        for (int i = 0; i <= 5; i++) // the stair up along the west wall
            for (int x = -10; x <= -9; x++) {
                for (int y = 1; y <= i; y++) put(x, y, -383 - i, WALL);
                put(x, 1 + i, -383 - i, c(STAIR, N));
            }
        // the roof: stairs of slate to a ridge, the gables' verges of cut stone
        for (int z = RZ0; z <= RZ1; z++)
            for (int t = 0; t <= 6; t++) {
                boolean verge = z == RZ0 || z == RZ1;
                put(RX0 - 1 + t, 13 + t, z, c(verge ? STAIR : SLATE_STAIR, E));
                put(RX1 + 1 - t, 13 + t, z, c(verge ? STAIR : SLATE_STAIR, W));
                if (verge) for (int y = 14; y < 13 + t; y++) {
                    put(RX0 - 1 + t, y, z, WALL);
                    put(RX1 + 1 - t, y, z, WALL);
                }
            }
        for (int z : new int[] {RZ0, RZ1}) {
            put(-6, 20, z, c(PINNACLE, 0, 0));
            put(-6, 21, z, c(PINNACLE, 0, 1));
            for (int x = -6; x <= -5; x++) { // the gable's two lights
                for (int y = 9; y <= 12; y++) put(x, y, z, c(IVORY, 0));
                put(x, 13, z, c(TRACERY, 0, 7));
            }
        }
        for (int x = -6; x <= -5; x++) {
            for (int y = 3; y <= 4; y++) put(x, y, RZ1, c(IVORY, 0));
            put(x, 5, RZ1, c(TRACERY, 0, 7));
        }
        // the street front: buttresses, lancets below, two-light windows above, the oriel, the door
        for (int z = RZ0; z <= RZ1; z++) {
            int k = z - RZ0;
            boolean butt = k % 10 == 0, doorway = z >= -408 && z <= -404, oriel = z >= -421 && z <= -416;
            if (butt) {
                put(RX0 - 1, 0, z, TRIM);
                for (int y = 1; y <= 8; y++) put(RX0 - 1, y, z, y == 1 ? DARK : WALL);
                put(RX0 - 1, 9, z, c(WEATHER, E));
            }
            if (k % 4 == 2 && !doorway && !butt && k > 2 && k < 48) {
                for (int y = 3; y <= 4; y++) put(RX0, y, z, c(IVORY, 1));
                put(RX0, 5, z, c(TRACERY, 1, 7));
            }
            if ((k % 8 == 3 || k % 8 == 4) && !oriel && k > 2 && k < 48) {
                for (int y = 9; y <= 11; y++) put(RX0, y, z, c(y == 11 ? AMBER : IVORY, 1));
                put(RX0, 12, z, c(TRACERY, 1, 7));
            }
            if (k % 4 == 2 && k > 2 && k < 48 && (z < -408 || z > -404)) { // small lights over the cloister's roof
                put(RX1, 11, z, c(IVORY, 1));
                put(RX1, 12, z, c(TRACERY, 1, 7));
            }
        }
        for (int z = -420; z <= -417; z++) { // the oriel on its corbels, under the eaves
            boolean end = z == -420 || z == -417;
            put(RX0 - 1, 6, z, c(STAIR, E, 1));
            put(RX0 - 1, 7, z, TRIM);
            put(RX0 - 1, 8, z, TRIM);
            for (int y = 9; y <= 10; y++) put(RX0 - 1, y, z, end ? TRIM : c(y == 10 ? AMBER : IVORY, 1));
            put(RX0 - 1, 11, z, end ? TRIM : c(TRACERY, 1, 7));
            put(RX0 - 1, 12, z, TRIM);
            if (!end) for (int y = 8; y <= 11; y++) put(RX0, y, z, AIR);
        }
        for (int x : new int[] {RX0, RX1}) // the slype's two doors: shouldered heads under a lintel
            for (int z = -407; z <= -405; z++) {
                for (int y = 1; y <= 3; y++) put(x, y, z, AIR);
                put(x, 0, z, c(PAVE, 1));
                put(x, 4, z, z == -407 ? c(STAIR, N, 1) : z == -405 ? c(STAIR, S, 1) : AIR);
                put(x, 5, z, TRIM);
            }
        for (int z : new int[] {-407, -405}) for (int y = 1; y <= 3; y++) put(RX0 + 1, y, z, c(DOOR, 0, y == 2 ? 1 : 0)); // the street door's leaves stand open
        put(RX0 - 1, 3, -409, c(LANTERN, W));
        put(RX0 - 1, 3, -403, c(LANTERN, W));
        spot("refectory_table", -6, 1, -420, N);
        spot("bench", -8, 1, -420, E);
        spot("bench", -4, 1, -420, W);
        spot("lectern", -5, 1, -428, S);
        spot("scriptorium_desk", -3, 1, -398, W);
        spot("cloister_bench", -8, 1, -398, E);
        for (int z = -428; z <= -394; z += 4) {
            spot("cot", -9, 8, z, E);
            spot("cot", -2, 8, z, W);
        }
    }

    // ------------------------------------------------------------------------------------------------ the chapter house

    private static final int HX = 14, HZ0 = -370;

    /** The chapter house's measure: 9 to the middle of a main face, its corners cut. */
    private static double chap(int dx, int dz) {
        return Math.max(Math.max(Math.abs(dx), Math.abs(dz)), (Math.abs(dx) + Math.abs(dz)) * 9.0 / 14);
    }

    /**
     * The chapter house south of the cloister: eight-sided, a black plinth, tall three-light windows in its east, south
     * and west faces with a lancet either side, a buttress at each corner, a string course and a pointed roof of slates to
     * a finial 32 up; within, tiles round a middle pier and ribs out to the walls. A short passage under its own little
     * roof joins it to the south walk. The canons' seats go round the walls (furniture).
     */
    private void chapterHouse() {
        for (int dx = -11; dx <= 11; dx++)
            for (int dz = -11; dz <= 11; dz++) {
                int x = HX + dx, z = HZ0 + dz, ax = Math.abs(dx), az = Math.abs(dz);
                double m = chap(dx, dz);
                if (m > 10.7) continue;
                if (m <= 8) {
                    boolean mid = dx == 0 && dz == 0;
                    put(x, 0, z, m > 6.5 && m <= 7.5 ? c(FLOOR, 2) : c(FLOOR, (dx + dz) & 1));
                    for (int y = 1; y <= 13; y++) put(x, y, z, mid ? (y == 1 ? c(PIER, 0) : y <= 10 ? c(PIER, 1) : y == 11 ? c(PIER, 2) : RIB) : y == 12 && (dx == 0 || dz == 0 || ax == az) ? RIB : AIR);
                    if (ax == 4 && az == 4) put(x, 6, z, LIGHT);
                } else if (m <= 9) {
                    put(x, 0, z, WALL);
                    for (int y = 1; y <= 14; y++) put(x, y, z, y == 1 ? DARK : y == 13 ? BAND : WALL);
                    boolean face = ax == 9 || az == 9;
                    int t = ax == 9 ? az : ax, axis = ax == 9 ? 1 : 0;
                    if (face && dz != -9 && t <= 1) { // the great window's three lights
                        for (int y = 4; y <= 10; y++) put(x, y, z, c((y - 4) % 4 == 3 ? IVORY : (y + t) % 5 == 0 ? AMBER : CRIMSON, axis));
                        put(x, 11, z, c(TRACERY, axis, 7));
                    } else if (face && dz != -9 && t == 4) {
                        for (int y = 5; y <= 8; y++) put(x, y, z, c(y == 8 ? AMBER : IVORY, axis));
                        put(x, 9, z, c(TRACERY, axis, 7));
                    } else if (dz == -9 && ax <= 1) { // the door from the passage
                        for (int y = 1; y <= 3; y++) put(x, y, z, AIR);
                        put(x, 0, z, c(PAVE, 1));
                        put(x, 4, z, dx == -1 ? c(STAIR, W, 1) : dx == 1 ? c(STAIR, E, 1) : AIR);
                    }
                } else if (ax == 10 && az == 6 || ax == 6 && az == 10) { // a buttress at each corner
                    put(x, 0, z, TRIM);
                    for (int y = 1; y <= 9; y++) put(x, y, z, y == 1 ? DARK : WALL);
                    put(x, 10, z, c(WEATHER, ax == 10 ? (dx > 0 ? W : E) : dz > 0 ? N : S));
                }
                for (int y = 14; y <= 33; y++) { // the roof: a shell of slates drawn in to a point
                    double r = 10.6 - (y - 14) * 0.56;
                    if (m <= r && m > r - 1.4) put(x, y, z, y == 14 ? BAND : SLATE);
                }
            }
        put(HX, 33, HZ0, FINIAL);
        for (int z = -386; z <= -380; z++) // the passage
            for (int x = 12; x <= 16; x++) {
                boolean side = x == 12 || x == 16;
                put(x, 0, z, side ? WALL : c(PAVE, 0));
                for (int y = 1; y <= 4; y++) put(x, y, z, !side ? AIR : y == 1 ? DARK : z == -383 && y == 3 ? c(IVORY, 1) : WALL);
                int e = Math.min(x - 12, 16 - x);
                put(x, 5 + Math.min(e, 1), z, e == 2 ? c(SLATE_SLAB, 0, 1) : c(SLATE_STAIR, x < 14 ? E : W));
                if (e == 1) put(x, 5, z, AIR);
            }
        for (int x = 13; x <= 15; x++) put(x, 4, -387, x == 13 ? c(STAIR, W, 1) : x == 15 ? c(STAIR, E, 1) : AIR);
        for (int a = 0; a < 8; a++) { // the canons' seats round the walls, the dean's facing the door
            double th = a * Math.PI / 4;
            if (a != 6) spot(a == 2 ? "cathedra" : "cloister_bench", HX + (int) Math.round(Math.cos(th) * 7), 1, HZ0 + (int) Math.round(Math.sin(th) * 7), a == 0 ? W : a == 4 ? E : a < 4 ? N : S);
        }
        spot("lectern", HX, 1, HZ0 + 3, N);
    }

    // ------------------------------------------------------------------------------------------------ the sacristy

    private static final int SX0 = 94, SX1 = 112, SZ0 = -497, SZ1 = -482;

    /**
     * The sacristy in the angle of choir and east transept: a low house of ashlar joined to the choir's aisle by a
     * vestibule between two buttresses, its floor at the church's; the vestry below (z -496..-483, presses along the north
     * wall), the treasury above up a stair along the south wall, a slate roof between coped gables, and a door with two
     * steps down to the yard under the terrace wall.
     */
    private void sacristy() {
        for (int x = SX0; x <= SX1; x++)
            for (int z = SZ0; z <= SZ1; z++) {
                boolean edge = x == SX0 || x == SX1 || z == SZ0 || z == SZ1, stair = z == -483 && x >= 97 && x <= 102;
                put(x, 0, z, WALL);
                if (edge) {
                    for (int y = 1; y <= 14; y++) put(x, y, z, y <= 2 ? DARK : y == 9 && z != SZ1 ? BAND : WALL);
                    continue;
                }
                put(x, 1, z, WALL);
                put(x, 2, z, c(FLOOR, (x + z) & 1));
                for (int y = 3; y <= 8; y++) put(x, y, z, y == 8 && Math.floorMod(x, 3) == 0 && !stair ? c(BEAM, 1) : AIR);
                put(x, 9, z, stair ? AIR : PLANKS);
                for (int y = 10; y <= 14; y++) put(x, y, z, AIR);
                if (z == -490 && (x == 98 || x == 103 || x == 108)) {
                    put(x, 6, z, LIGHT);
                    put(x, 12, z, LIGHT);
                }
            }
        for (int i = 0; i <= 5; i++) {
            for (int y = 3; y < 3 + i; y++) put(97 + i, y, -483, WALL);
            put(97 + i, 3 + i, -483, c(STAIR, E));
        }
        for (int x = SX0; x <= SX1; x++) // the roof
            for (int t = 0; t <= 8; t++) {
                boolean verge = x == SX0 || x == SX1;
                for (int s = 0; s < 2; s++) {
                    int z = s == 0 ? SZ0 - 1 + t : SZ1 + 1 - t;
                    if (s == 1 && t == 0 && (x <= 94 || x >= 102 && x <= 104 || x >= 112)) continue; // the transept's buttresses stand there
                    put(x, 14 + t, z, c(verge ? STAIR : SLATE_STAIR, s == 0 ? S : N));
                    if (verge) for (int y = 15; y < 14 + t; y++) put(x, y, z, WALL);
                }
            }
        put(SX1, 23, -490, c(PINNACLE, 0, 0));
        put(SX1, 24, -490, c(PINNACLE, 0, 1));
        for (int x : new int[] {97, 101, 105, 109}) { // the north wall's lancets, a buttress between
            for (int y = 5; y <= 6; y++) put(x, y, SZ0, c(IVORY, 0));
            put(x, 7, SZ0, c(TRACERY, 0, 7));
            put(x, 12, SZ0, c(AMBER, 0));
            put(x, 13, SZ0, c(TRACERY, 0, 7));
        }
        for (int x : new int[] {99, 107, 112}) {
            put(x, 0, SZ0 - 1, TRIM);
            for (int y = 1; y <= 9; y++) put(x, y, SZ0 - 1, y <= 2 ? DARK : WALL);
            put(x, 10, SZ0 - 1, c(WEATHER, S));
        }
        for (int z = -490; z <= -489; z++) { // the east gable: the yard door under a pointed head, two lights over it
            for (int y = 3; y <= 5; y++) put(SX1, y, z, AIR);
            put(SX1, 6, z, c(ARCH, z == -490 ? N : S, 0));
            put(SX1 + 1, 1, z, WALL);
            put(SX1 + 1, 2, z, c(DARK_STAIR, W));
            put(SX1 + 2, 1, z, c(DARK_STAIR, W));
            for (int y = 11; y <= 14; y++) put(SX1, y, z, c(y % 3 == 0 ? AMBER : IVORY, 1));
            put(SX1, 15, z, c(TRACERY, 1, 7));
        }
        put(SX1 + 1, 5, -492, c(LANTERN, E));
        // the vestibule between the choir's buttress and the transept, and the doors through the two walls
        for (int x = 91; x <= 93; x++)
            for (int z = -487; z <= -482; z++) {
                boolean wall = z == -482;
                put(x, 0, z, WALL);
                put(x, 1, z, WALL);
                put(x, 2, z, wall ? DARK : c(FLOOR, (x + z) & 1));
                for (int y = 3; y <= 7; y++) put(x, y, z, wall ? WALL : AIR);
                put(x, 8, z, c(SLATE_SLAB, 0));
            }
        for (int z = -485; z <= -484; z++) {
            for (int y = 3; y <= 5; y++) {
                put(89, y, z, AIR);
                put(90, y, z, AIR);
                put(SX0, y, z, AIR);
            }
            put(89, 6, z, TRIM);
            put(SX0, 6, z, c(ARCH, z == -485 ? N : S, 0));
        }
        put(92, 5, -486, LIGHT);
        for (int x = 96; x <= 110; x += 3) spot(x % 2 == 0 ? "vestment_press" : "chalice_cupboard", x, 3, -496, S);
        spot("alms_box", 110, 3, -484, N);
        spot("reliquary", 104, 10, -490, E);
    }

    // ------------------------------------------------------------------------------------------------ the upper churchyard

    private static final int[][] YEWS = {{98, -417, 4}, {114, -384, 4}, {100, -366, 3}, {113, -345, 3}};
    private static final int[][] TOMBS = {{97, -407}, {101, -389}, {112, -401}, {116, -420}, {111, -362}, {115, -369}};

    /**
     * The old churchyard between the nave, the east transept and the terrace wall: its turf gone to moss and leaf mould,
     * a gravel walk from the transept round the east tower to the parvis and another from the nave's east door, four
     * yews, table tombs of stone, and footings for the old headstones in loose rows, their heads to the west.
     */
    private void churchyard() {
        double[] main = {107, -430, 109, -400, 105, -372, 108, -350, 106, -333, 105, -326}, door = {93, -397, 100, -397, 108, -401};
        for (int[] t : YEWS) yew(t[0], 0, t[1], t[2], 61);
        for (int x = 91; x <= 120; x++)
            for (int z = -431; z <= -327; z++) {
                if (!high(x, z) || x < (z >= -353 ? 103 : 94) && !(x == 93 && z >= -398 && z <= -396) || z == -431 && tipS(x) || drop(x, z)) continue; // the drop's rim is the precinct's
                double d = Math.min(line(x, z, main), line(x, z, door));
                if (walk(x, 0, z, d, d == line(x, z, main) ? 1.3 : 1.0)) continue;
                if (stone(x, z)) continue;
                double n = noise(x, z, 6, 62), r = h(x, z, 63);
                if (n > 0.4 && shaded(x, z)) { // bare earth only where a yew's shade keeps the grass off: the rest is turf
                    put(x, 0, z, EARTH);
                    continue;
                }
                boolean edge = x >= 118 || x <= 95;
                if (r < (edge ? 0.4 : 0.12)) plant(x, 0, z, WILD[(int) (h(x, z, 64) * WILD.length)]);
            }
        for (int[] t : TOMBS) { // table tombs: a chest of cut stone under a black ledger
            for (int i = 0; i <= 1; i++) {
                put(t[0] + i, 0, t[1], TRIM);
                put(t[0] + i, 1, t[1], TRIM);
                put(t[0] + i, 2, t[1], c(DARK_SLAB, 0));
            }
            spot("table_tomb", t[0], 1, t[1], S);
        }
        for (int z = -425; z <= -334; z += 5) // the old stones
            for (int x = 96; x <= 117; x += 3) {
                int hx = x + (int) (h(x, z, 65) * 3) - 1, hz = z + (int) (h(x, z, 66) * 3) - 1;
                if (h(x, z, 67) < 0.3 || !roomy(hx, hz, 1) || hx < (hz >= -353 ? 104 : 95) || stone(hx, hz) || stone(hx + 1, hz) || Math.min(line(hx, hz, main), line(hx, hz, door)) < 2.6) continue;
                put(hx, 0, hz, TRIM);
                put(hx, 1, hz, c(SLAB, 0));
                spot("headstone", hx, 1, hz, W);
            }
        for (int z = -398; z <= -396; z++) { // the nave's east door
            for (int x = 89; x <= 90; x++) for (int y = 3; y <= 6; y++) put(x, y, z, AIR);
            put(89, 7, z, TRIM);
            put(91, 1, z, WALL);
            put(91, 2, z, c(DARK_STAIR, W));
            put(92, 1, z, c(DARK_STAIR, W));
        }
        put(104, 1, -399, c(BENCH, S));
        spot("grave_lantern", 103, 1, -373, W);
    }

    private static boolean shaded(int x, int z) {
        for (int[] t : YEWS) if (Math.hypot(x - t[0], z - t[1]) < t[2] * 0.75) return true;
        return false;
    }

    private static boolean tipS(int x) {
        return x >= 92 && x <= 94 || x >= 102 && x <= 104 || x >= 112 && x <= 114;
    }

    /** Whether a yew's bole or a tomb stands at (x, z) of the upper churchyard. */
    private static boolean stone(int x, int z) {
        for (int[] t : YEWS) if (Math.hypot(x - t[0], z - t[1]) < 2.2) return true;
        for (int[] t : TOMBS) if (z >= t[1] - 1 && z <= t[1] + 1 && x >= t[0] - 1 && x <= t[0] + 2) return true;
        return false;
    }

    // ------------------------------------------------------------------------------------------------ the lower graveyard

    static final int GX0 = 123, GX1 = 181, GZ0 = -500, GZ1 = -354, LYCH = 160, CROSS_Z = -427;
    private static final double[][] WALKS = {{LYCH, GZ1, LYCH, GZ0 + 1}, {127, CROSS_Z, GX1, CROSS_Z}, {124, -437, 133, CROSS_Z}, {124, -475, 142, -477, LYCH, -470}, {133, -476, 133, -491},
            {133, -484, 131, -484}, {133, -494, 131, -494}, {LYCH, -361, 134, -361}};
    private static final double[] WIDE = {1.6, 1.6, 1.1, 1.1, 1.0, 0.8, 0.8, 1.0};
    private static final int[][] LOW_YEWS = {{150, -438, 5}, {137, -456, 4}, {172, -466, 4}, {140, -399, 4}, {172, -392, 3}, {147, -489, 3}, {173, -414, 3}, {130, -377, 3}};
    private static final int[][] LEANERS = {{177, -449, -1, 0}, {128, -406, 1, 0}, {169, -494, 0, 1}, {176, -360, -1, 0}};

    /** How far (x, z) of the lower graveyard lies outside its nearest walk (under 0 on it). */
    private static double walkAt(int x, int z) {
        double best = Math.hypot(x - LYCH, z - CROSS_Z) - 4.6; // the round before the high cross
        for (int i = 0; i < WALKS.length; i++) best = Math.min(best, line(x, z, WALKS[i]) - WIDE[i]);
        return best;
    }

    /** Whether a mausoleum, the hut or its lean-to takes (x, z) (with a block round them). */
    private static boolean lowBuilt(int x, int z) {
        return x <= 130 && z >= -498 && z <= -480 || x <= 132 && z >= -368 && z <= -356;
    }

    private static boolean lowTree(int x, int z, double more) {
        for (int[] t : LOW_YEWS) if (Math.hypot(x - t[0], z - t[1]) < t[2] * 0.6 + more) return true;
        for (int[] t : LEANERS) if (Math.hypot(x - t[0], z - t[1]) < 1.5 + more) return true;
        return false;
    }

    /**
     * The lower graveyard's ground under the terrace wall: gravel walks in a cross from the lych gate and the perron's
     * foot, a round before the high cross where they meet, branches to the mausolea and the gravedigger's hut; graves in
     * rows every fourth block, heads to the west, each a mound of fresh earth, of leaf mould or long gone to moss, a
     * footing for its headstone, a ledger of stone on one in eight; an open grave; the paupers' corner in the south-east;
     * yews, a few old leaning trees, and long grass and flowers thick along the walls.
     */
    private void graveyard() {
        for (int[] t : LOW_YEWS) yew(t[0], LOW, t[1], t[2], 71);
        for (int[] t : LEANERS) leaner(t[0], LOW, t[1], t[2], t[3], 72);
        for (int x = GX0 + 1; x < GX1; x++)
            for (int z = GZ0 + 1; z < GZ1; z++) {
                if (lowBuilt(x, z)) continue;
                if (x <= 126 && Math.abs(z - CZ) <= 17) continue; // the perron
                if (walkAt(x, z) <= noise(x, z, 7, 31) * 0.8) {
                    put(x, LOW, z, GRAVEL);
                    continue;
                }
                if (lowTree(x, z, 0)) continue;
                int k = Math.floorMod(x - 126, 4), hx = x - k;
                boolean row = Math.floorMod(z - GZ0, 4) == 2 && k <= 2 && grave(hx, z);
                if (row) {
                    boolean pauper = hx >= 164 && z >= -374, open = hx == 142 && z == -382;
                    double age = noise(hx, z, 14, 73), r = h(hx, z, 74);
                    if (open) {
                        if (k > 0) {
                            put(x, LOW, z, AIR);
                            put(x, LOW - 1, z, AIR);
                            put(x, LOW - 2, z, COARSE);
                        } else spot("open_grave", x + 1, LOW - 1, z, W);
                        continue;
                    }
                    if (r < 0.13 && !pauper) { // a ledger of stone over the whole grave
                        put(x, LOW + 1, z, c(r < 0.05 ? DARK_SLAB : SLAB, 0));
                        if (k == 0) spot("ledger", x, LOW + 1, z, W);
                        continue;
                    }
                    if (k == 0) {
                        if (pauper) spot("grave_marker", x, LOW + 1, z, W);
                        else {
                            put(x, LOW, z, TRIM);
                            put(x, LOW + 1, z, c(SLAB, 0));
                            spot(r < 0.25 ? "grave_cross" : "headstone", x, LOW + 1, z, W);
                        }
                        continue;
                    }
                    put(x, LOW, z, age > 0.8 || pauper ? EARTH : GRASS); // old graves are turf again: no moss squares
                    if (age <= 0.62 && h(x, z, 75) < 0.08) plant(x, LOW, z, MEADOW[(int) (h(x, z, 76) * MEADOW.length)]);
                    continue;
                }
                int edge = Math.min(Math.min(x - GX0, GX1 - x), Math.min(z - GZ0, GZ1 - z));
                double r = h(x, z, 77), old = noise(x, z, 7, 78);
                if (old > 0.78) put(x, LOW, z, EARTH);
                if (r < (edge <= 3 ? 0.5 : edge <= 6 ? 0.22 : 0.07)) plant(x, LOW, z, edge <= 4 && r < 0.03 ? ROSE : WILD[(int) (h(x, z, 79) * WILD.length)]);
                else if (edge > 4 && noise(x, z, 9, 80) > 0.8 && r < 0.3) plant(x, LOW, z, MEADOW[(int) (noise(x, z, 30, 81) * MEADOW.length)]);
            }
        put(LYCH - 5, LOW + 1, CROSS_Z - 5, c(BENCH, S));
        put(LYCH + 5, LOW + 1, CROSS_Z - 5, c(BENCH, S));
        spot("street_bench", 150, LOW + 1, -434, S);
        spot("bier", 144, LOW + 1, -380, N);
        spot("bier", 135, LOW + 1, -363, E);
    }

    /** Whether a grave lies with its head at (hx, z): room for its three blocks clear of walks, trees, houses and the high cross. */
    private static boolean grave(int hx, int z) {
        if (hx < 126 || hx + 2 > 178 || z < -497 || z > -357 || h(hx, z, 82) >= 0.8 && !(hx == 142 && z == -382)) return false;
        for (int i = -1; i <= 3; i++) if (walkAt(hx + i, z) < 1.3 || lowBuilt(hx + i, z) || lowTree(hx + i, z, 1.2) || hx + i <= 128 && Math.abs(z - CZ) <= 19) return false;
        return true;
    }

    /**
     * What is built on the lower graveyard: its wall on three sides (ashlar, a coping, an iron railing, a capped pier
     * every sixth block), the lych gate in the south wall with its slate roof on oak posts, a bench either side and its
     * leaves standing open, and the trodden way from it down to the street; a small gate in the east wall; the high cross
     * where the walks meet; a mausoleum and the charnel house against the terrace wall; the gravedigger's hut with its
     * tool lean-to in the south-west corner.
     */
    private void graveyardWalls() {
        for (int x = GX0; x <= GX1; x++)
            for (int z : new int[] {GZ0, GZ1}) {
                if (z == GZ1 && Math.abs(x - LYCH) <= 3) continue;
                boolean jamb = z == GZ1 && Math.abs(x - LYCH) == 4;
                lowWall(x, LOW, z, 0, jamb || x == GX1 || x == GX0 || Math.floorMod(x - LYCH, 6) == 4, jamb);
            }
        for (int z = GZ0 + 1; z < GZ1; z++) {
            int dz = Math.abs(z - CROSS_Z);
            if (dz <= 1) {
                put(GX1, LOW, z, c(PAVE, 1));
                continue;
            }
            lowWall(GX1, LOW, z, 1, dz == 2 || Math.floorMod(z - CROSS_Z, 6) == 2, dz == 2);
            if (dz == 2) {
                put(GX1, LOW + 5, z, TRIM);
                put(GX1, LOW + 6, z, c(PINNACLE, 0, 1));
                for (int y = 1; y <= 2; y++) put(GX1 - 1, LOW + y, z, c(RAILING, 0)); // the gate's leaves, open inward
            }
        }
        lychGate();
        highCross(LYCH, LOW, CROSS_Z, 6);
        spot("kneeler", LYCH, LOW + 1, CROSS_Z + 3, N);
        mausoleum(-494, false);
        mausoleum(-484, true);
        hut();
    }

    private void lychGate() {
        int b = LOW;
        for (int x = LYCH - 4; x <= LYCH + 4; x++)
            for (int z = GZ1 - 3; z <= GZ1 + 3; z++) {
                int ax = Math.abs(x - LYCH), dz = Math.abs(z - GZ1);
                if (dz <= 2 && ax <= 3) {
                    put(x, b, z, ax == 3 ? TRIM : c(PAVE, ax == 2 ? 1 : 2));
                    if (ax == 3) {
                        put(x, b + 1, z, WALL);
                        boolean post = dz % 2 == 0;
                        for (int y = 2; y <= 4; y++) put(x, b + y, z, post ? c(BEAM, 0, 1) : AIR);
                        put(x, b + 5, z, c(BEAM, 1));
                    } else {
                        for (int y = 1; y <= 5; y++) put(x, b + y, z, AIR);
                        if (dz == 2) put(x, b + 5, z, c(BEAM, 0));
                        if (dz == 2 && ax == 0) {
                            put(x, b + 6, z, c(BEAM, 0, 1));
                            put(x, b + 7, z, c(BEAM, 0, 1));
                        }
                        if (ax == 2 && dz == 1) put(x, b + 1, z, c(BENCH, x < LYCH ? E : W));
                        if (ax == 1 && dz == 0) for (int y = 1; y <= 2; y++) put(x, b + y, z, c(RAILING, 1)); // the leaves, open
                    }
                }
                if (ax == 0) put(x, b + 8, z, SLATE);
                else put(x, b + 9 - ax, z, c(SLATE_STAIR, x < LYCH ? E : W));
            }
        put(LYCH, b + 9, GZ1 - 3, c(PINNACLE, 0, 1));
        put(LYCH, b + 9, GZ1 + 3, c(PINNACLE, 0, 1));
        put(LYCH - 3, b + 3, GZ1 + 3, c(LANTERN, S));
        for (int z = GZ1 + 3; z <= GZ1 + 24; z++) // the way down to the street, trodden into the block's yard
            for (int x = LYCH - 2; x <= LYCH + 2; x++) {
                if (land.plot(x, z) || land.level(x, z) != 14 || !land.open(x, z)) continue;
                double d = Math.abs(x - LYCH - Math.sin(z / 4.0) * 0.6);
                if (d < 1.1 + noise(x, z, 7, 91) * 0.8) put(x, b, z, TRODDEN);
            }
    }

    /** A tomb house seven square against the terrace wall, its door to the east at z: a pedimented front, a grille in a pointed doorway; the charnel house has barred lights in its sides. */
    private void mausoleum(int z0, boolean charnel) {
        int b = LOW, x0 = 124, x1 = 130;
        for (int x = x0; x <= x1; x++)
            for (int dz = -3; dz <= 3; dz++) {
                int z = z0 + dz;
                boolean edge = x == x0 || x == x1 || Math.abs(dz) == 3, corner = (x == x0 || x == x1) && Math.abs(dz) == 3;
                put(x, b, z, edge ? WALL : (x + z) % 2 == 0 ? DARK : TRIM);
                for (int y = 1; y <= 6; y++) put(x, b + y, z, !edge ? AIR : y == 1 ? DARK : corner ? TRIM : y == 6 ? BAND : WALL);
                if (x == x1 && dz == 0) {
                    for (int y = 1; y <= 3; y++) put(x, b + y, z, c(RAILING, 1));
                    put(x, b + 4, z, c(ARCH, N, 3));
                }
                if (charnel && Math.abs(dz) == 3 && (x == 126 || x == 128)) for (int y = 3; y <= 4; y++) put(x, b + y, z, c(RAILING, 0));
                if (x == 127 && dz == 0) put(x, b + 4, z, LIGHT);
            }
        for (int x = x0 - 1; x <= x1 + 1; x++)
            for (int t = 0; t <= 4; t++) {
                boolean verge = x == x1 + 1, front = x == x1;
                if (x < x0) continue;
                if (t == 4) {
                    put(x, b + 10, z0, verge ? TRIM : SLATE);
                    put(x, b + 11, z0, verge ? c(PINNACLE, 0, 1) : c(SLATE_SLAB, 0));
                    continue;
                }
                put(x, b + 7 + t, z0 - 4 + t, c(verge ? STAIR : SLATE_STAIR, S));
                put(x, b + 7 + t, z0 + 4 - t, c(verge ? STAIR : SLATE_STAIR, N));
                if (front) for (int dz = -3 + t; dz <= 3 - t; dz++) put(x, b + 7 + t, z0 + dz, WALL);
            }
        put(x1, b + 8, z0, DARK);
        for (int x = 126; x <= 127; x++) { // the tomb chest
            put(x, b + 1, z0, TRIM);
            put(x, b + 2, z0, c(DARK_SLAB, 0));
        }
        spot(charnel ? "figure" : "tomb_effigy", 126, b + 1, z0, E);
    }

    private void hut() {
        int b = LOW, x0 = 125, x1 = 132, z0 = -364, z1 = -357;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean edge = x == x0 || x == x1 || z == z0 || z == z1, corner = (x == x0 || x == x1) && (z == z0 || z == z1);
                put(x, b, z, edge ? WALL : PLANKS);
                for (int y = 1; y <= 4; y++) put(x, b + y, z, !edge ? AIR : y == 1 ? WALL : corner || y == 4 ? c(BEAM, x == x0 || x == x1 ? 1 : 0, corner ? 1 : 0) : PLANKS);
                if (x == 128 && z == -361) put(x, b + 3, z, LIGHT);
            }
        for (int y = 1; y <= 2; y++) put(x1, b + y, -361, AIR);
        put(x1, b + 2, -359, c(IVORY, 1));
        put(128, b + 2, z1, c(IVORY, 0));
        for (int z = z0 - 1; z <= z1 + 1; z++)
            for (int t = 0; t <= 4; t++) {
                boolean gable = z == z0 || z == z1;
                put(x0 - 1 + t, b + 4 + t, z, c(SLATE_STAIR, E));
                put(x1 + 1 - t, b + 4 + t, z, c(SLATE_STAIR, W));
                if (gable) for (int y = 5; y < 4 + t; y++) {
                    put(x0 - 1 + t, b + y, z, PLANKS);
                    put(x1 + 1 - t, b + y, z, PLANKS);
                }
            }
        for (int y = 1; y <= 9; y++) put(x0 + 1, b + y, z1 - 1, y == 9 ? c(SLAB, 0) : WALL); // the chimney
        for (int x = x0; x <= 130; x++) // the tool lean-to on the north side
            for (int z = z0 - 3; z <= z0 - 1; z++) {
                put(x, b, z, COARSE);
                int e = z - (z0 - 3);
                put(x, b + 3 + (e == 2 ? 1 : 0), z, c(SLATE_SLAB, 0, e == 1 ? 1 : 0));
                if (e == 0 && (x == x0 || x == 130)) for (int y = 1; y <= 2; y++) put(x, b + y, z, c(BEAM, 0, 1));
            }
        put(127, b + 1, z0 - 2, c(BARROW, S));
        spot("tool_rack", 129, b + 1, z0 - 1, N);
        put(x1 + 1, b + 3, -363, c(LANTERN, E));
    }

    // ------------------------------------------------------------------------------------------------ the canons' walk

    /** The city wall's line north of the close, by x (its corners (-200, -600), (40, -572), (150, -540)). */
    static double wallZ(int x) {
        return x < 40 ? -572 + (x - 40) * 28.0 / 240 : -572 + (x - 40) * 32.0 / 110;
    }

    /** The walk's middle line: from the transept's forecourt round the chevet, 48.5 from its centre, to the sacristy's door. */
    private static final double[] ROUND = round();

    private static double[] round() {
        List<double[]> p = new ArrayList<>(List.of(new double[] {-8, -478}, new double[] {-7, -484}, new double[] {4, -492}));
        for (int a = 0; a <= 36; a++) p.add(new double[] {AX - Math.cos(a * Math.PI / 36) * 48.5, HZ - Math.sin(a * Math.PI / 36) * 48.5});
        p.addAll(List.of(new double[] {113, -501.5}, new double[] {116.5, -498}, new double[] {116.5, -489.5}, new double[] {115, -489.5}));
        double[] o = new double[p.size() * 2];
        for (int i = 0; i < p.size(); i++) {
            o[i * 2] = p.get(i)[0];
            o[i * 2 + 1] = p.get(i)[1];
        }
        return o;
    }

    /**
     * North of the church: a gravel walk round the chevet from the west transept's forecourt to the sacristy's door, a
     * low kerb on its outer side, column yews on the buttress lines between the radiating chapels, lamps and seats on its
     * inner side, a few yews and limes on the lawn beyond; a low wall where the lawn meets the main street. Nothing within
     * 14 blocks of the city wall.
     */
    private void canons() {
        for (int k = 1; k <= 6; k++) spire(AX - (int) Math.round(Math.cos(k * Math.PI / 7) * 43.5), 0, HZ - (int) Math.round(Math.sin(k * Math.PI / 7) * 43.5), 8 + k % 2);
        for (int[] t : new int[][] {{16, -534, 3}, {35, -549, 3}, {104, -533, 2}, {-2, -496, 3}})
            if (roomy(t[0], t[1], 3) && t[1] - t[2] >= wallZ(t[0]) + 15) yew(t[0], 0, t[1], t[2], 95);
        for (int[] t : new int[][] {{4, -509}, {10, -521}, {117, -510}, {116, -527}}) if (roomy(t[0], t[1], 3)) lime(t[0], 0, t[1], 96);
        for (int x = -16; x <= 120; x++)
            for (int z = -556; z <= -479; z++) {
                if (!high(x, z) || z < wallZ(x) + 15 || x >= 119) continue;
                double d = line(x, z, ROUND), r = Math.hypot(x - AX, z - HZ);
                if (walk(x, 0, z, d, 1.5)) continue;
                boolean street = !high(x - 1, z) || !high(x, z - 1) || !high(x + 1, z);
                if (street && z < -479 && !drop(x, z) && x < 60) { // the low wall to the main street
                    put(x, 0, z, TRIM);
                    put(x, 1, z, WALL);
                    put(x, 2, z, c(SLAB, 0));
                    continue;
                }
                if (z <= -500 && r > 50.4 && r <= 51.4 && Math.floorMod((int) (Math.atan2(HZ - z, AX - x) * 60), 9) != 0) { // the kerb
                    put(x, 0, z, TRIM);
                    put(x, 1, z, c(SLAB, 0));
                    continue;
                }
                if (z <= -483 && (r > 45 || x < 20) && !(x >= 91 && z >= -500)) lawn(x, 0, z, 0.05);
            }
        for (double a : new double[] {12, 64, 116, 168}) lamp(AX - (int) Math.round(Math.cos(Math.toRadians(a)) * 46), 0, HZ - (int) Math.round(Math.sin(Math.toRadians(a)) * 46));
        for (double a : new double[] {38, 142}) put(AX - (int) Math.round(Math.cos(Math.toRadians(a)) * 46), 1, HZ - (int) Math.round(Math.sin(Math.toRadians(a)) * 46), c(BENCH, N));
        lamp(118, 0, -493);
    }

    // ------------------------------------------------------------------------------------------------ the precinct's edge

    /**
     * The close's edge over the lower town south of the terrace wall, where the town's retaining wall carries it: a
     * coping, an iron railing along each straight run and a capped pier at every turn, down to the street stair's own
     * side wall.
     */
    private void precinct() {
        for (int x = 60; x <= 121; x++)
            for (int z = -352; z <= -286; z++) {
                if (!high(x, z) || !drop(x, z) || x == 121 && z <= -350) continue;
                boolean ew = !high(x + 1, z) || !high(x - 1, z), ns = !high(x, z + 1) || !high(x, z - 1);
                put(x, 1, z, TRIM);
                if (ew && ns) {
                    put(x, 2, z, TRIM);
                    put(x, 3, z, c(SLAB, 0));
                } else put(x, 2, z, c(RAILING, ew ? 1 : 0));
            }
    }
}
