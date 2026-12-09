package com.mechanical.capital;

import static com.mechanical.capital.CapitalLibraryShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * What lies round the Library (docs/capital-plan.md, "Library: bygget"), as pure geometry like {@link CapitalLibraryShape}:
 * the paved forecourt before the steps with its statue plinth and two limes, the raised scholars' court between the
 * wings (a cloister walk on three sides, a garth with a sundial, two physic beds and one tree, a screen wall with a
 * gate), the walled garden behind it with gravel walks, and the two walled side yards.
 */
final class CapitalLibraryGrounds {
    private CapitalLibraryGrounds() {}

    /** The plot's box, and the garden's and the court's inner sides. */
    static final int X0 = 15, X1 = 98, Z0 = -229, Z1 = -125;
    static final int GX0 = 34, GX1 = 82, GZ0 = -226, GZ1 = -206;
    static final int CX0 = 41, CX1 = 69, CZ0 = -205, CZ1 = -183;
    /** Plants (a of PLANT); the rose is two high (b 1 its upper half). */
    static final int SHORT = 0, FERN = 1, ALLIUM = 2, LILY = 3, DAISY = 4, BLUET = 5, BUSH = 6, ROSE = 7, TULIP = 8, CORNFLOWER = 9;
    /** Woods (a log's b, a leaf's a); a log's a: 0 upright, 1 along x, 2 along z; c 1: bark all round. */
    static final int LINDEN = 0, CHESTNUT = 1, ROWAN = 2, HAZEL = 3;

    /** Whether plan (x, z) is the Library's ground: its buildings, forecourt, court, garden and yards, and the paved neck down to the well square. */
    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= -206 && z <= -129 || x >= 32 && x <= 84 && z >= Z0 && z <= -207 || x >= 47 && x <= 63 && z >= -128 && z <= Z1;
    }

    /** Whether a building, the court or the steps stand at (x, z): the grounds leave it to them. */
    static boolean built(int x, int z) {
        return x >= HX0 && x <= HX1 && z >= HZ0 && z <= HZ1 || x >= PX0 - 1 && x <= PX1 + 1 && z > HZ1 && z <= PZ1 + 3
                || (x >= WX0 - 1 && x <= WX1 + 1 || x >= EX0 - 1 && x <= EX1 + 1) && z >= WZ0 && z < HZ0 || x >= CX0 && x <= CX1 && z >= CZ0 && z <= CZ1
                || shell(x - TX, z - TZ) || z == HZ1 + 1 && (x - HX0) % 6 == 0 && x >= HX0 && x <= HX1 || z == HZ0 - 1 && (x == HX0 || x == HX1);
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("library forecourt", X0, PZ0, X1, Z1, CapitalLibraryGrounds::forecourt));
        l.add(new Piece("library side yards", X0, -206, X1, -152, CapitalLibraryGrounds::yards));
        l.add(new Piece("library garden", 32, Z0, 84, GZ1, CapitalLibraryGrounds::garden));
        l.add(new Piece("library court", CX0, -208, CX1, CZ1, CapitalLibraryGrounds::court));
        l.add(new Piece("library trees", X0 - 3, Z0 - 3, X1 + 3, Z1 + 3, CapitalLibraryGrounds::trees)); // a crown may hang out over the wall
        return l;
    }

    private static void plant(CapitalLibraryShape s, int x, int y, int z, int kind) {
        s.put(x, y + 1, z, c(PLANT, kind));
        if (kind == ROSE) s.put(x, y + 2, z, c(PLANT, kind, 1));
    }

    /** Turf with a tuft here and there. */
    private static void lawn(CapitalLibraryShape s, int x, int y, int z) {
        s.put(x, y, z, GRASS);
        if (h(x, z, 16) < 0.1) plant(s, x, y, z, SHORT);
    }

    /** A length of garden wall on the ground block at y: {@code high} courses of brick under a stone coping, or a pier of ashlar under a cap. */
    private static void wall(CapitalLibraryShape s, int x, int y, int z, int high, boolean pier) {
        s.fill(x, y + 1, z, x, y + high + (pier ? 1 : 0), z, pier ? ASHLAR : BRICK);
        s.put(x, y + high + (pier ? 2 : 1), z, c(SLAB, 0));
    }

    private static void lamp(CapitalLibraryShape s, int x, int y, int z) {
        s.tall("lamp_standard", x, y + 1, z, N, 3, STANDS);
    }

    /** A gate's two leaves, open, in the cells either side of a way through a wall along x. */
    private static void gate(CapitalLibraryShape s, int west, int east, int y, int z) {
        s.leaf("gate", west, y, z, W, 0, 1);
        s.leaf("gate", east, y, z, E, 0, 1);
    }

    // ------------------------------------------------------------------------------------------------ the forecourt

    private static boolean paved(int x, int z) {
        return x >= HX0 && x <= HX1 && z > HZ1 && z <= -130 || x >= 47 && x <= 63 && z >= -130 && z <= Z1;
    }

    /**
     * The forecourt: flags the hall's whole width from its wall down to a low wall, a worn way up the middle
     * from the neck that joins it to the well square, a kerb of cut stone where it meets turf, the statue's plinth,
     * two limes in stone surrounds, a lamp at each corner; a strip of lawn behind a low wall on either side.
     */
    private static void forecourt(CapitalLibraryShape s) {
        for (int x = X0; x <= X1; x++)
            for (int z = PZ0; z <= Z1; z++) {
                if (!plot(x, z) || built(x, z)) continue;
                if (paved(x, z)) {
                    boolean kerb = false;
                    for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) kerb |= !paved(x + d[0], z + d[1]) && !built(x + d[0], z + d[1]) && !(z + d[1] > Z1);
                    boolean band = z == -151 || (x == AX - 5 || x == AX + 5) && z > -151;
                    s.put(x, 0, z, kerb || band ? DRESSED : c(PAVE, Math.abs(x - AX) < 5 && h(x, z, 3) < 0.55 ? 1 : Math.floorMod(x - AX, 4) == 2 && Math.floorMod(z, 4) == 0 ? 2 : 0));
                    continue;
                }
                if (z < -151) continue; // the side yards'
                lawn(s, x, 0, z);
                boolean edge = x == X0 || x == X1 || z == -129;
                if (edge) wall(s, x, 0, z, x == 46 || x == 64 ? 2 : 1, x == 46 || x == 64 || (x == X0 || x == X1) && z == -140 || z == -129 && Math.floorMod(x - 46, 6) == 0);
                else if (h(x, z, 21) < 0.06) plant(s, x, 0, z, DAISY);
            }
        for (int x = AX - 6; x <= AX + 6; x += 3) s.put(x, 1, -126, furn("street_bollard", N, 0)); // across the way in from the square
        // the statue's plinth on a step, in the middle
        for (int x = AX - 2; x <= AX + 2; x++)
            for (int z = -143; z <= -139; z++) s.put(x, 1, z, Math.max(Math.abs(x - AX), Math.abs(z + 141)) == 2 ? c(SLAB, 0) : DRESSED);
        s.put(AX, 2, -141, DRESSED);
        s.put(AX, 3, -141, c(PIER, 2));
        s.tall("statue", AX, 4, -141, S, 3, STANDS);
        for (int tx : new int[] {36, 74}) { // the limes' surrounds: a kerb half a block high round a square of earth, a seat on each side
            for (int x = tx - 2; x <= tx + 2; x++)
                for (int z = -143; z <= -139; z++) {
                    boolean ring = Math.max(Math.abs(x - tx), Math.abs(z + 141)) == 2;
                    s.put(x, 0, z, ring ? DRESSED : COARSE);
                    if (ring) s.put(x, 1, z, c(SLAB, 0));
                    else if (x != tx || z != -141) plant(s, x, 0, z, h(x, z, 22) < 0.5 ? FERN : SHORT);
                }
            s.run("garden_bench", tx - 1, 1, -145, 3, true, N, STANDS);
            s.run("garden_bench", tx - 1, 1, -137, 3, true, S, STANDS);
            s.run("garden_bench", tx - 4, 1, -142, 3, false, W, STANDS);
            s.run("garden_bench", tx + 4, 1, -142, 3, false, E, STANDS);
        }
        for (int x : new int[] {HX0 + 2, HX1 - 2}) {
            lamp(s, x, 0, -149);
            lamp(s, x, 0, -132);
        }
        for (int x : new int[] {AX - 5, AX + 5}) { // and round the statue, at the foot of the steps
            lamp(s, x, 0, -145);
            lamp(s, x, 0, -137);
        }
        for (int x : new int[] {AX - 16, AX + 16}) lamp(s, x, 0, -151);
        s.run("garden_bench", AX - 13, 1, -150, 3, true, S, STANDS);
        s.run("garden_bench", AX + 11, 1, -150, 3, true, S, STANDS);
        s.set("urn", AX - 5, 1, -150, S);
        s.set("urn", AX + 5, 1, -150, S);
    }

    // ------------------------------------------------------------------------------------------------ the side yards

    private static boolean yardWall(int x, int z) {
        return x == X0 && z <= -152 || x == X1 && z <= -152 || z == -206 && (x <= 32 || x >= 84) || z == -152 && (x <= 21 || x >= 89) || (x == 21 || x == 89) && z >= -159 && z <= -152;
    }

    /** The two yards beside the hall and the wings: turf behind a brick wall with stone piers, a gate to the forecourt in each. */
    private static void yards(CapitalLibraryShape s) {
        for (int x = X0; x <= X1; x++)
            for (int z = -206; z <= -152; z++) {
                if (built(x, z) || x > 32 && x < 84 && z == -206) continue;
                if (x > 21 && x < 89 && z > HZ1) continue; // the forecourt's
                if (x > WX0 - 1 && x < EX1 + 1 && z < HZ0) continue;
                lawn(s, x, 0, z);
                if (!yardWall(x, z)) {
                    if (h(x, z, 23) < 0.05) plant(s, x, 0, z, h(x, z, 24) < 0.5 ? DAISY : BLUET);
                    continue;
                }
                boolean gate = z == -152 && (x == 18 || x == 19 || x == 93 || x == 94);
                if (gate) {
                    s.put(x, 0, z, DRESSED);
                    continue;
                }
                boolean corner = (x == X0 || x == X1 || x == 21 || x == 89) && (z == -206 || z == -152) || (x == 21 || x == 89) && z == -159;
                boolean post = z == -152 && (x == 17 || x == 20 || x == 92 || x == 95);
                wall(s, x, 0, z, 2, corner || post || (x == X0 || x == X1) && Math.floorMod(z, 6) == 0 || z == -206 && Math.floorMod(x - AX, 6) == 0);
            }
        gate(s, 18, 19, 1, -152);
        gate(s, 93, 94, 1, -152);
    }

    // ------------------------------------------------------------------------------------------------ the garden

    /** The garden's walks: the long one up the middle from the court's steps to the north gate, a round where it crosses the lawn, and an oval round the lawn. How far (x, z) lies from the nearest. */
    static double walkAt(int x, int z) {
        double best = Math.abs(x - AX) - 1.5; // three wide
        best = Math.min(best, Math.hypot(x - AX, z + 216) - 3.4);
        for (int k = 0; k < 240; k++) {
            double a = k * Math.PI / 120;
            best = Math.min(best, Math.hypot(x - (AX + 18.5 * Math.cos(a)), z - (-216 + 6.6 * Math.sin(a))) - 1.3);
        }
        return best;
    }

    /**
     * The walled garden behind the court: brick walls with ashlar piers and a gate north toward the Cathedral, gravel
     * walks that fray into the turf, borders of flowers under the walls and under the court's terrace.
     */
    private static void garden(CapitalLibraryShape s) {
        for (int x = 32; x <= 84; x++)
            for (int z = Z0; z <= GZ1; z++) {
                if (x >= CX0 + 12 && x <= CX1 - 12 && z >= -208) continue; // the court's steps
                boolean west = x == GX0 - 1, east = x == GX1 + 1, north = z == GZ0 - 1, in = x >= GX0 && x <= GX1 && z >= GZ0;
                if ((west || east) && z >= GZ0 - 1 || north && x >= GX0 - 1 && x <= GX1 + 1) {
                    s.put(x, 0, z, DRESSED);
                    boolean gate = north && Math.abs(x - AX) <= 1;
                    if (gate) continue;
                    if (north && Math.abs(x - AX) == 2) { // the gate's piers
                        s.fill(x, 1, z, x, 5, z, ASHLAR);
                        s.put(x, 6, z, FINIAL);
                        continue;
                    }
                    wall(s, x, 0, z, 3, (west || east) && (north || Math.floorMod(z - GZ0 + 1, 6) == 0 || z == GZ1) || north && Math.floorMod(x - AX - 2, 6) == 0);
                    continue;
                }
                if (!in) {
                    lawn(s, x, 0, z);
                    continue;
                }
                double w = walkAt(x, z);
                boolean border = z <= GZ0 + 1 || x == GX0 || x == GX1 || z == GZ1;
                if (w <= 0) s.put(x, 0, z, GRAVEL);
                else if (border && w > 1) {
                    s.put(x, 0, z, COARSE);
                    double r = h(x, z, 25);
                    int bed = (int) (h(x / 5, z / 5, 26) * 4); // one sort a patch
                    if (z == GZ1) plant(s, x, 0, z, r < 0.6 ? FERN : BUSH);
                    else if (z == GZ0 || x == GX0 || x == GX1) plant(s, x, 0, z, r < 0.55 ? ROSE : BUSH);
                    else if (r < 0.85) plant(s, x, 0, z, new int[] {ALLIUM, TULIP, CORNFLOWER, LILY}[bed]);
                } else {
                    lawn(s, x, 0, z);
                    if (w > 2.5 && h(x, z, 27) < 0.035) plant(s, x, 0, z, DAISY);
                }
            }
        s.put(AX, 1, -216, DRESSED);
        s.set("urn", AX, 2, -216, S);
        s.run("garden_bench", AX - 9, 1, -208, 3, true, N, STANDS);
        s.run("garden_bench", AX + 7, 1, -208, 3, true, N, STANDS);
        s.run("garden_bench", AX - 12, 1, -217, 3, false, E, STANDS);
        s.run("garden_bench", AX + 12, 1, -217, 3, false, W, STANDS);
        gate(s, AX - 1, AX + 1, 1, GZ0 - 1);
        for (int x : new int[] {GX0 + 2, GX0 + 4, GX1 - 3}) {
            s.put(x, 0, GZ0 + 3, GRASS);
            s.set("bee_skep", x, 1, GZ0 + 3, S);
        }
        for (int[] at : new int[][] {{AX - 3, -209}, {AX + 3, -209}, {AX - 6, -224}, {AX + 6, -224}, {GX0 + 3, -216}, {GX1 - 3, -216}}) {
            s.put(at[0], 0, at[1], DRESSED);
            lamp(s, at[0], 0, at[1]);
        }
    }

    // ------------------------------------------------------------------------------------------------ the court

    /** Where the arcade's line has something standing on it, along its length t from a corner: 0 an opening's side, 1 its middle, 2 a column, 3 a pier. South: t from the middle line. */
    private static int southLine(int x) {
        int t = Math.abs(x - AX);
        return t >= 10 ? 3 : t % 4 == 2 ? 2 : t % 4 == 0 ? 1 : 0;
    }

    private static int sideLine(int z) {
        int t = -187 - z; // 0 at the first cell north of the corner pier
        return t >= 16 ? 3 : t % 4 == 3 ? 2 : t % 4 == 1 ? 1 : 0;
    }

    /** The cloister roof's height over (x, z) in half blocks, 0 where there is none: a lean-to rising to the hall and to each wing. */
    private static int leanTo(int x, int z) {
        int best = 0;
        if (z >= CZ1 - 4) best = Math.max(best, 16 + Math.max(0, z - (CZ1 - 3)));
        if (x <= CX0 + 4) best = Math.max(best, 16 + Math.max(0, CX0 + 3 - x));
        if (x >= CX1 - 4) best = Math.max(best, 16 + Math.max(0, x - (CX1 - 3)));
        return best;
    }

    /**
     * The scholars' court, raised to the hall's floor: a paved walk on three sides behind an arcade of small columns
     * and round arches under a lean-to slate roof, a garth with two gravel walks crossing at the sundial, two physic
     * beds in stone kerbs, turf and one tree; north a screen wall with a gate and three steps down to the garden.
     */
    private static void court(CapitalLibraryShape s) {
        for (int x = CX0; x <= CX1; x++)
            for (int z = CZ0; z <= CZ1; z++) {
                boolean screen = z == CZ0, garth = x >= CX0 + 4 && x <= CX1 - 4 && z > CZ0 && z <= CZ1 - 4;
                boolean line = !screen && (z == CZ1 - 3 && x >= CX0 + 3 && x <= CX1 - 3 || (x == CX0 + 3 || x == CX1 - 3) && z <= CZ1 - 3);
                if (screen) s.base(x, z);
                else s.fill(x, 1, z, x, F - 1, z, DIRT);
                int roof = screen ? 0 : leanTo(x, z);
                if (roof > 0) s.put(x, roof / 2, z, c(SLATE_SLAB, 0, roof & 1));
                if (screen) { // the wall to the garden: a gate between two piers, the walks' ends closed up to their roofs
                    int t = Math.abs(x - AX);
                    if (t <= 1) continue;
                    if (t >= 10) s.fill(x, F + 1, z, x, G1, z, ASHLAR);
                    else if (t == 2) {
                        s.fill(x, F + 1, z, x, F + 5, z, ASHLAR);
                        s.put(x, F + 6, z, FINIAL);
                    } else {
                        s.fill(x, F + 1, z, x, F + 3, z, t == 8 ? ASHLAR : BRICK);
                        s.put(x, F + 4, z, t == 8 ? ASHLAR : c(SLAB, 0));
                        if (t == 8) s.put(x, F + 5, z, c(SLAB, 0));
                    }
                } else if (line) {
                    s.put(x, F, z, DRESSED);
                    int what = z == CZ1 - 3 ? southLine(x) : sideLine(z);
                    boolean alongX = z == CZ1 - 3;
                    if (what == 3) s.fill(x, F + 1, z, x, F + 4, z, ASHLAR);
                    else if (what == 2) {
                        s.put(x, F + 1, z, c(COLUMN, 0));
                        s.put(x, F + 2, z, c(COLUMN, 2));
                        s.fill(x, F + 3, z, x, F + 4, z, DRESSED);
                    } else if (what == 1) s.window(x, F + 1, z, alongX, 2, false);
                } else if (!garth) s.put(x, F, z, c(PAVE, h(x, z, 4) < 0.35 ? 1 : 0));
                else {
                    int dx = x - AX, dz = z + 196;
                    boolean bed = Math.abs(dx) >= 3 && Math.abs(dx) <= 9 && dz >= 3 && dz <= 8, kerb = bed && (Math.abs(dx) == 3 || Math.abs(dx) == 9 || dz == 3 || dz == 8);
                    if (Math.abs(dx) <= 1 || Math.abs(dz) <= 1 || Math.hypot(dx, dz) <= 3.6) s.put(x, F, z, GRAVEL);
                    else if (kerb) s.put(x, F, z, DRESSED);
                    else if (bed) {
                        s.put(x, F, z, COARSE);
                        if (Math.floorMod(dx, 2) == 0) plant(s, x, F, z, new int[] {ALLIUM, LILY, FERN, BLUET}[dz - 4]); // rows of one herb each
                    } else lawn(s, x, F, z);
                }
            }
        s.put(AX, F + 1, -196, c(PIER, 2));
        s.set("sundial", AX, F + 2, -196, S);
        for (int i = 0; i < 3; i++) // the steps down to the garden, between two blocks
            for (int x = AX - 2; x <= AX + 2; x++) {
                boolean cheek = Math.abs(x - AX) == 2;
                if (cheek && i > 0) continue;
                s.fill(x, 1, CZ0 - 1 - i, x, cheek ? F + 1 : F - i - 1, CZ0 - 1 - i, DRESSED);
                if (!cheek) s.put(x, F - i, CZ0 - 1 - i, c(STAIR, S));
            }
        // lanterns on the walls of the walk: either side of the hall's door, by each wing's door and at the walk's north ends
        for (int x : new int[] {AX - 3, AX + 3, CX0 + 1, CX1 - 1}) s.set("wall_lantern", x, F + 3, CZ1, N, 0, LEANS);
        for (int z : new int[] {-198, -193, -204}) {
            s.set("wall_lantern", CX0, F + 3, z, E, 0, LEANS);
            s.set("wall_lantern", CX1, F + 3, z, W, 0, LEANS);
        }
        s.run("garden_bench", AX - 7, F + 1, CZ1, 3, true, N, STANDS);
        s.run("garden_bench", AX + 5, F + 1, CZ1, 3, true, N, STANDS);
        s.run("garden_bench", CX0, F + 1, -202, 3, false, E, STANDS);
        s.run("garden_bench", CX1, F + 1, -202, 3, false, W, STANDS);
        gate(s, AX - 1, AX + 1, F + 1, CZ0);
        s.set("herb_label", AX - 6, F + 1, -193, S);
        s.set("herb_label", AX + 6, F + 1, -193, S);
        s.set("bee_skep", AX - 9, F + 1, -201, S);
        s.set("urn", AX + 8, F + 1, -201, S);
    }

    // ------------------------------------------------------------------------------------------------ trees

    /** A clump of leaves round (x, y, z), rx to a side and ry high, its edge broken. */
    private static void clump(List<int[]> leaves, int x, int y, int z, double rx, double ry, int wood, int salt) {
        int R = (int) Math.ceil(rx), H = (int) Math.ceil(ry);
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++)
                for (int dy = -H; dy <= H; dy++)
                    if (dx * dx / (rx * rx) + dz * dz / (rx * rx) + dy * dy / (ry * ry) + (h(x + dx * 7 + dy * 3, z + dz * 5 - dy, salt) - 0.5) * 0.5 <= 1) leaves.add(new int[] {x + dx, y + dy, z + dz, wood});
    }

    /**
     * A tree on the ground block at y: a bole {@code t} high with flaring roots (two cells thick below for a big one),
     * boughs that leave it one cell out and one up at a time (each cell on a face of the last), and a full crown: a
     * clump at each bough's end, one in the middle and one over the top.
     */
    static void tree(CapitalLibraryShape s, int x, int y, int z, int wood, int t, double r, int salt) {
        List<int[]> leaves = new ArrayList<>(), logs = new ArrayList<>(); // the leaves go in first, so wood is never hidden under a write of leaves
        boolean big = r >= 4;
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int dy = 1; dy <= t + 2; dy++) logs.add(new int[] {x, y + dy, z, 0, 0});
        for (int i = 0; i < 4; i++) { // roots: a flare a side, some two high
            double v = h(x + i, z - i, salt + 7);
            if (v < (big ? 0.9 : 0.5)) for (int dy = 1; dy <= (big && v < 0.4 ? 2 : 1); dy++) logs.add(new int[] {x + dirs[i][0], y + dy, z + dirs[i][1], 0, 1});
        }
        if (big) for (int dy = 1; dy <= t / 2; dy++) logs.add(new int[] {x + dirs[salt & 3][0], y + dy, z + dirs[salt & 3][1], 0, 1});
        int limbs = big ? 5 : 4;
        for (int i = 0; i < limbs; i++) {
            // a small tree's boughs are short and leave high, inside its crown: no bare ladder of bark under it
            int d = (i + salt) & 3, px = x, py = big ? y + t - 2 + i % 3 : y + t + i % 2, pz = z, len = big ? (int) Math.round(r * 0.55) + (h(x + i, z, salt + 3) < 0.5 ? 1 : 0) : 1 + i % 2;
            int side = i >= 4 ? 1 : 0; // a fifth bough bends aside
            for (int k = 1; k <= len; k++) {
                if (side != 0 && k == 2) {
                    px += dirs[(d + 1) & 3][0];
                    pz += dirs[(d + 1) & 3][1];
                    logs.add(new int[] {px, py, pz, dirs[(d + 1) & 3][0] != 0 ? 1 : 2, 1});
                }
                px += dirs[d][0];
                pz += dirs[d][1];
                logs.add(new int[] {px, py, pz, dirs[d][0] != 0 ? 1 : 2, 1});
                if (k >= 2) {
                    py++;
                    logs.add(new int[] {px, py, pz, 0, 1});
                }
            }
            clump(leaves, px, py + 1, pz, r * (big ? 0.62 : 0.8), r * (big ? 0.5 : 0.6), wood, salt + i);
        }
        clump(leaves, x, y + t + 2, z, r * 0.75, r * 0.5, wood, salt + 9);
        clump(leaves, x, y + t + 3 + (int) (r * 0.5), z, r * 0.6, r * 0.45, wood, salt + 11);
        for (int[] p : leaves) s.put(p[0], p[1], p[2], c(LEAF, p[3]));
        for (int[] p : logs) s.put(p[0], p[1], p[2], c(LOG, p[3], wood) | p[4] << 16);
    }

    /** The places of the trees: x, the ground block's height, z, wood, the bole's height, the crown's half width (tenths). */
    static final int[][] TREES = {{36, 0, -141, LINDEN, 6, 45}, {74, 0, -141, LINDEN, 7, 48}, {39, 0, -222, ROWAN, 4, 30}, {77, 0, -222, HAZEL, 3, 28},
            {40, 0, -210, HAZEL, 3, 28}, {76, 0, -210, ROWAN, 4, 30}, {18, 0, -172, LINDEN, 6, 42}, {19, 0, -195, CHESTNUT, 5, 38}, {94, 0, -180, LINDEN, 6, 42}, {93, 0, -197, ROWAN, 4, 30}};

    /**
     * The court's lime: a straight bole two by two, bark all round, flaring at the foot, seven high; four short boughs
     * inside a full round crown, which keeps clear of the walks' roofs.
     */
    private static void lime(CapitalLibraryShape s, int x, int y, int z) {
        List<int[]> leaves = new ArrayList<>();
        clump(leaves, x, y + 10, z, 5.2, 3.4, LINDEN, 301);
        clump(leaves, x + 1, y + 12, z + 1, 3.6, 2.8, LINDEN, 302);
        int[][] out = {{-3, -2}, {3, -1}, {-2, 3}, {3, 3}};
        for (int i = 0; i < 4; i++) clump(leaves, x + out[i][0], y + 9 + i % 2, z + out[i][1], 3.1, 2.4, LINDEN, 303 + i);
        for (int[] p : leaves) if (!(p[0] >= CX0 && p[0] <= CX1 && p[2] >= CZ0 && p[2] <= CZ1 && leanTo(p[0], p[2]) > 0 && p[1] <= G1 + 2)) s.put(p[0], p[1], p[2], c(LEAF, p[3]));
        for (int dx = 0; dx < 2; dx++)
            for (int dz = 0; dz < 2; dz++) {
                for (int dy = 1; dy <= 9; dy++) s.put(x + dx, y + dy, z + dz, c(LOG, 0, LINDEN) | 1 << 16);
                s.put(x + (dx == 0 ? -1 : 2), y + 1, z + dz, c(LOG, 0, LINDEN) | 1 << 16); // the flare of the roots
                s.put(x + dx, y + 1, z + (dz == 0 ? -1 : 2), c(LOG, 0, LINDEN) | 1 << 16);
            }
        s.put(x - 1, y + 2, z, c(LOG, 0, LINDEN) | 1 << 16);
        s.put(x + 1, y + 2, z + 2, c(LOG, 0, LINDEN) | 1 << 16);
        int[][] bough = {{-1, 0, 1}, {2, 1, 1}, {0, -1, 2}, {1, 2, 2}};
        for (int[] b : bough)
            for (int k = 0; k < 2; k++) {
                int bx = x + b[0] + (b[2] == 1 ? (b[0] < 0 ? -k : k) : 0), bz = z + b[1] + (b[2] == 2 ? (b[1] < 0 ? -k : k) : 0);
                s.put(bx, y + 8 + k, bz, c(LOG, b[2], LINDEN) | 1 << 16);
            }
    }

    private static void trees(CapitalLibraryShape s) {
        lime(s, 60, F, -202);
        for (int i = 0; i < TREES.length; i++) tree(s, TREES[i][0], TREES[i][1], TREES[i][2], TREES[i][3], TREES[i][4], TREES[i][5] / 10.0, 40 + i * 13);
    }
}
