package com.mechanical.capital;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The Cathedral's stone, as pure geometry (docs/capital-plan.md, "Cathedral: bygget"): every block of the shell as a
 * plan position, a height over the Cathedral's ground and a material code. No game types, so the whole building can be
 * run and drawn outside the game; {@link CapitalCathedral} turns the codes into blocks.
 * <p>
 * The long axis runs north along x = 60. A central vessel is built in slices across it ({@link #central}): bays of ten,
 * a pier on the first three blocks of each, the arcade, a triforium band, the clerestory, a rib vault and the steep
 * roof. Its sides ({@link #side}) are an aisle under a lean-to roof and either a row of gabled chapels between the
 * buttress walls (nave, choir) or a windowed wall (transept), each buttress carried up as a pier with a pinnacle and a
 * flyer over the aisle. Nave, choir and both transept arms are the same slices in four {@link Frame}s.
 */
final class CapitalCathedralShape {
    interface Out {
        void put(int x, int y, int z, int code);
    }

    /** A piece of the shell and the plan box it writes in. */
    record Piece(String name, int x0, int z0, int x1, int z1, Consumer<CapitalCathedralShape> build) {}

    // materials; a code is material | a << 8 | b << 12
    static final int AIR = 0, WALL = 1, TRIM = 2, BAND = 3, DARK = 4, SLATE = 5, FLOOR = 6, SIGIL = 7, SLAB = 8, STAIR = 9, POST = 10, DARK_SLAB = 11, DARK_STAIR = 12,
            SLATE_SLAB = 13, SLATE_STAIR = 14, TRACERY = 15, CRIMSON = 16, IVORY = 17, AMBER = 18, PIER = 19, RIB = 20, BOSS = 21, PINNACLE = 22, GARGOYLE = 23, LOUVRE = 24,
            FINIAL = 25, RAILING = 26, LIGHT = 27, LADDER = 28, BEAM = 29, DOOR = 30, ARCH = 31, WEATHER = 32;
    // the grounds' (CapitalCathedralGrounds): earth, paving, trees (a log's a: 0 upright, 1 along x, 2 along z; b 1: bark all round), plants (a: which), street furniture
    static final int GRASS = 33, DIRT = 34, COARSE = 35, PODZOL = 36, MOSS = 37, GRAVEL = 38, PAVE = 39, FLAG = 40, TRODDEN = 41, YEW_LOG = 42, YEW_LEAF = 43, LIME_LOG = 44,
            LIME_LEAF = 45, PLANT = 46, WATER = 47, PLANKS = 48, BENCH = 49, LAMP = 50, LANTERN = 51, BOLLARD = 52, BARROW = 53, EARTH = 54;
    /** Facings (a of stairs, gargoyles, ladders): 0 north, 1 east, 2 south, 3 west. Axes (a of panes): 0 along x, 1 along z. */
    static final int N = 0, E = 1, S = 2, W = 3;
    /** The axis, the crossing's middle, the chevet's centre. */
    static final int AX = 60, CZ = -456, HZ = -500;

    /** a: a facing, an axis, the pier's part (0 base, 1 shaft, 2 capital) or the floor's kind (0 ivory, 1 black, 2 crimson). */
    static int c(int mat, int a) {
        return mat | a << 8;
    }

    /** b: stairs upside down, a slab in the upper half, a pinnacle's upper half, the tracery's part (0 mullion, 1 and 2 an arch's two sides, 3 quatrefoil, 4 transom, 5 and 6 the diagonals, 7 a light's pointed head). */
    static int c(int mat, int a, int b) {
        return mat | a << 8 | b << 12;
    }

    private final Out out;
    private int[] box;
    /** Writes outside the piece's box (lost in the game), and all writes. */
    int astray, writes;

    CapitalCathedralShape(Out out) {
        this.out = out;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("cathedral terrace wall", 119, -546, 124, -349, CapitalCathedralShape::terrace));
        for (int k = 0; k < 3; k++) {
            int u0 = k * 30, u1 = k == 2 ? 89 : u0 + 29;
            l.add(new Piece("cathedral nave " + (k + 1), 26, -352 - u1, 94, -352 - u0, s -> s.vessel(NAVE, u0, u1, 82, 9, 4)));
        }
        l.add(new Piece("cathedral choir", 26, -500, 94, -471, s -> s.vessel(CHOIR, 0, 29, 22, 9, 4)));
        l.add(new Piece("cathedral transept west", 6, -483, 45, -429, s -> s.vessel(WEST, 0, 39, 39, 6, 0)));
        l.add(new Piece("cathedral transept east", 75, -483, 114, -429, s -> s.vessel(EAST, 0, 39, 39, 6, 0)));
        l.add(new Piece("cathedral west gable", -4, -480, 6, -432, s -> s.gable(WEST, false)));
        l.add(new Piece("cathedral east gable", 114, -480, 124, -432, s -> s.gable(EAST, true)));
        l.add(new Piece("cathedral perron", 122, CZ - 18, 127, CZ + 18, CapitalCathedralShape::perron));
        l.add(new Piece("cathedral crossing", 46, -470, 74, -442, CapitalCathedralShape::crossing));
        l.add(new Piece("cathedral fleche", 54, -462, 66, -450, CapitalCathedralShape::fleche));
        l.add(new Piece("cathedral apse", 44, -516, 76, -501, s -> s.chevet(0)));
        l.add(new Piece("cathedral ambulatory", 31, -528, 89, -501, s -> s.chevet(1)));
        l.add(new Piece("cathedral chapels", 21, -545, 99, -501, s -> s.chevet(2)));
        l.add(new Piece("cathedral front", 49, -351, 71, -324, CapitalCathedralShape::front));
        l.add(new Piece("cathedral west tower", 20, -352, 49, -323, s -> s.tower(-1)));
        l.add(new Piece("cathedral east tower", 71, -352, 100, -323, s -> s.tower(1)));
        l.add(new Piece("cathedral west spire", 22, -353, 50, -325, s -> s.spire(-1)));
        l.add(new Piece("cathedral east spire", 70, -353, 98, -325, s -> s.spire(1)));
        l.add(new Piece("cathedral steps", 18, -326, 102, -318, CapitalCathedralShape::steps));
        l.add(new Piece("cathedral crypt", 37, -501, 83, -440, CapitalCathedralShape::crypt));
        return l;
    }

    /** Runs one piece into the sink; y is given over {@code ground}, the Cathedral's top ground block. */
    void run(Piece p, int ground) {
        box = new int[] {p.x0(), p.z0(), p.x1(), p.z1()};
        g = ground;
        over = Whole.DRESSING;
        p.build().accept(this);
        for (Map.Entry<Long, Integer> e : over.entrySet()) {
            int x = (int) (e.getKey() >> 40) - 512, y = (int) (e.getKey() >> 20 & 0xFFFFF) - 512, z = (int) (e.getKey() & 0xFFFFF) - 4096;
            if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) continue;
            writes++;
            out.put(x, g + y, z, e.getValue());
        }
    }

    private int g;
    /** What stands at a cell whatever a piece writes there (the dressing), or null while the bare shell is being laid out. */
    private Map<Long, Integer> over;

    private static long key(int x, int y, int z) {
        return (long) (x + 512) << 40 | (long) (y + 512) << 20 | z + 4096;
    }

    private void put(int x, int y, int z, int code) {
        if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) {
            astray++;
            return;
        }
        writes++;
        if (over != null) code = over.getOrDefault(key(x, y, z), code);
        out.put(x, g + y, z, code);
    }

    /**
     * The dressing, worked out once over the whole bare shell (so it is the same whichever piece is built first): the
     * plinth's cap (a dressed chamfer over the two dark courses, which stand flush with the wall)
     * and an upside-down stair under every stepped soffit three clear of a floor (vault webs, arches, flyers), so curves
     * read as curves.
     */
    private static final class Whole {
        static final Map<Long, Integer> DRESSING = dressing();

        private static Map<Long, Integer> dressing() {
            Map<Long, Integer> cells = new HashMap<>(), add = new HashMap<>();
            CapitalCathedralShape bare = new CapitalCathedralShape((x, y, z, code) -> cells.put(key(x, y, z), code));
            for (Piece p : pieces()) {
                bare.box = new int[] {p.x0(), p.z0(), p.x1(), p.z1()};
                p.build().accept(bare);
            }
            int[][] dirs = {{0, -1, N}, {1, 0, E}, {0, 1, S}, {-1, 0, W}};
            for (Map.Entry<Long, Integer> e : cells.entrySet()) {
                int x = (int) (e.getKey() >> 40) - 512, y = (int) (e.getKey() >> 20 & 0xFFFFF) - 512, z = (int) (e.getKey() & 0xFFFFF) - 4096, mat = e.getValue() & 255;
                if (mat == DARK && y == 2 && (cells.getOrDefault(key(x, 3, z), 0) & 255) == WALL) { // the plinth's cap: a chamfer on a straight face, a plain block on a corner
                    int open = 0, way = 0;
                    for (int[] d : dirs)
                        if (empty(cells, x + d[0], 3, z + d[1], false) && empty(cells, x + d[0], 2, z + d[1], false)) {
                            open++;
                            way = d[2];
                        }
                    add.put(key(x, 3, z), open == 1 && solid(cells, x + dirs[(way + 2) % 4][0], 3, z + dirs[(way + 2) % 4][1]) ? c(STAIR, (way + 2) % 4) : TRIM);
                }
                if (y < 6 || mat != WALL && mat != TRIM && mat != RIB && mat != BAND && mat != BOSS) continue;
                if (!empty(cells, x, y - 1, z, false) || !empty(cells, x, y - 2, z, true) || !empty(cells, x, y - 3, z, true)) continue;
                for (int[] d : dirs) // a soffit's step: the stair's back to the lower stone, open on the other side
                    if (solid(cells, x + d[0], y - 1, z + d[1]) && !solid(cells, x - d[0], y - 1, z - d[1])) {
                        add.put(key(x, y - 1, z), c(STAIR, d[2], 1));
                        break;
                    }
            }
            return add;
        }

        private static boolean empty(Map<Long, Integer> cells, int x, int y, int z, boolean lit) {
            int v = cells.getOrDefault(key(x, y, z), AIR) & 255;
            return v == AIR || lit && v == LIGHT;
        }

        private static boolean solid(Map<Long, Integer> cells, int x, int y, int z) {
            int v = cells.getOrDefault(key(x, y, z), AIR) & 255;
            return v == WALL || v == TRIM || v == RIB || v == BAND || v == BOSS || v == PIER || v == DARK;
        }
    }

    private void fill(int x0, int y0, int z0, int x1, int y1, int z1, int code) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                for (int y = y0; y <= y1; y++) put(x, y, z, code);
    }

    // ------------------------------------------------------------------------------------------------ frames

    /** A vessel's own coordinates: u along it from (ox, oz), v across it (to the right of u), and its facings in the world's. */
    static final class Frame {
        final int ox, oz, ux, uz, vx, vz;

        Frame(int ox, int oz, int ux, int uz) {
            this.ox = ox;
            this.oz = oz;
            this.ux = ux;
            this.uz = uz;
            vx = -uz;
            vz = ux;
        }

        int x(int u, int v) {
            return ox + ux * u + vx * v;
        }

        int z(int u, int v) {
            return oz + uz * u + vz * v;
        }

        /** The world's facing of a local one: 0 along u, 1 along v, 2 and 3 against them. */
        int dir(int local) {
            int dx = local == 0 ? ux : local == 1 ? vx : local == 2 ? -ux : -vx, dz = local == 0 ? uz : local == 1 ? vz : local == 2 ? -uz : -vz;
            return dz < 0 ? N : dx > 0 ? E : dz > 0 ? S : W;
        }

        /** The axis of a pane standing in a wall that runs along u; along v. */
        int axisU() {
            return ux != 0 ? 0 : 1;
        }

        int axisV() {
            return 1 - axisU();
        }

        /** Whether u runs against the world's axis (a tracery's left and right change places). */
        boolean flipU() {
            return ux + uz < 0;
        }

        boolean flipV() {
            return vx + vz < 0;
        }
    }

    /** The nave from the towers north to the crossing, the choir from the chevet's chord south to it, the transept's arms from their gables in. */
    static final Frame NAVE = new Frame(AX, -352, 0, -1), CHOIR = new Frame(AX, HZ, 0, 1), WEST = new Frame(6, CZ, 1, 0), EAST = new Frame(114, CZ, -1, 0);

    private void p(Frame f, int u, int v, int y, int code) {
        put(f.x(u, v), y, f.z(u, v), code);
    }

    // ------------------------------------------------------------------------------------------------ curves

    /** A pointed arch's height over its springing, d from its middle: half span s, rising {@code rise} at the middle; under 0 outside it. */
    static double arc(double d, double s, double rise) {
        if (d >= s) return -1;
        if (rise <= s) return rise * Math.sqrt(1 - d * d / (s * s));
        double c = (rise * rise - s * s) / (2 * s), r = s + c;
        return Math.sqrt(r * r - (d + c) * (d + c));
    }

    /** The high roofs' top block, a from the ridge (eaves at 14, ridge 80 over the ground). */
    static int roofY(int a) {
        return 62 + (int) Math.round((14 - a) * 1.3);
    }

    /**
     * What fills light i of n in a window from y0 whose column i ends at {@code top}: leaded glass in crimson fields with an
     * ivory band every sixth row and an amber pane in each field; from {@code spring} up stone tracery (the lights' own
     * heads, a quatrefoil under the point, amber eyes between).
     */
    private static int glaze(int i, int n, int y, int y0, int top, int spring, int axis, boolean flip) {
        int mid = n / 2, left = flip ? 2 : 1, right = flip ? 1 : 2;
        if (y == top) return c(TRACERY, axis, n == 1 || n % 2 == 1 && i == mid ? 7 : i < mid ? left : right);
        if (n >= 5 && i == mid) return c(TRACERY, axis, y == top - 1 ? 3 : 0);
        if (n >= 3 && i == mid && y == top - 1) return c(TRACERY, axis, 3);
        if (n >= 5 && y == spring) return c(TRACERY, axis, (i < mid ? i : i - mid - 1) % 2 == 0 ? left : right);
        if (y > spring) return c(AMBER, axis);
        int row = (y - y0) % 6;
        return c(row == 5 ? IVORY : row == 2 && (i + (y - y0) / 6) % n == mid ? AMBER : CRIMSON, axis);
    }

    // ------------------------------------------------------------------------------------------------ the vessels

    /** The slices u0..u1 of the vessel in f: its middle, and its sides as far as {@code sides} (aisles {@code aisle} wide, chapels {@code chapel} deep or a plain wall). */
    private void vessel(Frame f, int u0, int u1, int sides, int aisle, int chapel) {
        boolean arm = chapel == 0;
        for (int u = u0; u <= u1; u++) {
            central(f, u, true);
            for (int s = -1; s <= 1; s += 2) {
                if (u > sides) continue;
                // the nave's and the choir's last pier line stands in the transept's wall; the arms' inner bays open to the aisles beyond
                int mode = arm ? (u >= 23 ? INNER : FULL) : u >= sides - 2 ? CLOSE : FULL;
                side(f, u, s, aisle, chapel, mode, arm ? u == 11 || u == 21 : u > 1 && u < sides - 2);
            }
        }
    }

    private static final int FULL = 0, CLOSE = 1, INNER = 2;

    private static int floorKind(int lu, int a) {
        if (a <= 11) return a == 11 || lu == 1 ? 2 : (lu / 2 + a / 2) % 2;
        if (a <= 14) return 1;
        return (lu + a) % 4 == 0 ? 1 : 0;
    }

    /**
     * The central vessel's slice at u, |v| up to 15: the floor, a pier on the first three of each ten with its shaft up to
     * the vault, the arcade's pointed arch on the rest, the triforium's three openings a bay, the clerestory's window of
     * two lights under tracery, the cornice and its balustrade, the rib vault (a transverse rib on each pier line, the
     * diagonals where the two tunnels meet, a boss) and the roof with its cresting.
     */
    private void central(Frame f, int u, boolean arcade) {
        int lu = Math.floorMod(u, 10), dl = lu - 6, dv = Math.floorMod(u - 1, 10) - 5, ad = Math.abs(dl);
        boolean pier = lu <= 2;
        for (int v = -15; v <= 15; v++) {
            int a = Math.abs(v);
            if (a <= 14) {
                p(f, u, v, 1, WALL);
                p(f, u, v, 2, c(FLOOR, floorKind(lu, a)));
            }
            if (a <= 11) {
                double ha = 44 + arc(a, 11.5, 14), hb = dv == -5 ? 0 : 50 + arc(Math.abs(dv), 5, 8);
                int cy = (int) Math.floor(Math.max(ha, hb)) + 1;
                boolean rib = dv == -5 || Math.abs(ha - hb) < 0.75;
                if (rib && dv != -5 && a > 0) p(f, u, v, cy - 1, RIB);
                p(f, u, v, cy, a == 0 && dv == 0 ? BOSS : rib ? RIB : WALL);
                if (a == 0) { // the ridge rib fills the vault's crease, a boss on it in every bay, lit from under
                    p(f, u, v, cy - 1, dv == 0 ? BOSS : RIB);
                    if (lu == 1 || lu == 6) p(f, u, v, 55, LIGHT);
                }
                for (int y = cy + 1; y <= 59; y++) p(f, u, v, y, WALL);
                if (a == 11 && lu == 1) // the vaulting shaft from the floor: an attached shaft of the pier's own stone, ringed, a capital under the vault
                    for (int y = 3; y < cy; y++) p(f, u, v, y, y == 10 || y == 17 || y == 30 ? BAND : c(PIER, y == 3 ? 0 : y == 43 ? 2 : 1));
                if (a == 11 && (lu == 0 || lu == 2)) { // the pier's base and capital stand out round it
                    p(f, u, v, 3, c(STAIR, f.dir(v > 0 ? 1 : 3)));
                    p(f, u, v, 17, c(STAIR, f.dir(v > 0 ? 1 : 3), 1));
                }
                if ((a == 0 || a == 7) && (lu == 1 || lu == 6)) for (int y = 8; y <= 50; y += 14) p(f, u, v, y, LIGHT); // up the whole height: no black band under the vault
                if ((a == 0 || a == 8) && lu == 6) p(f, u, v, 62, LIGHT);
            } else if (a <= 14 && arcade) wallColumn(f, u, v, lu, dl, ad, pier);
            else if (a == 15 && pier) { // the same toward the aisle
                p(f, u, v, 3, c(STAIR, f.dir(v > 0 ? 3 : 1)));
                p(f, u, v, 17, c(STAIR, f.dir(v > 0 ? 3 : 1), 1));
            }
            roofColumn(f, u, v, true);
        }
    }

    /** One column of the wall between the vessel and its aisle. */
    private void wallColumn(Frame f, int u, int v, int lu, int dl, int ad, boolean pier) {
        int a = Math.abs(v), axis = f.axisU();
        if (pier) for (int y = 3; y <= 29; y++) p(f, u, v, y, y == 10 ? BAND : y <= 17 ? c(PIER, y == 3 ? 0 : y == 17 ? 2 : 1) : WALL);
        else {
            int top = 17 + (int) arc(ad, 3.5, 7);
            if (ad == 3) { // the base and capital on the pier's sides in the arcade
                p(f, u, v, 3, c(STAIR, f.dir(lu == 3 ? 2 : 0)));
                p(f, u, v, 17, c(STAIR, f.dir(lu == 3 ? 2 : 0), 1));
            }
            p(f, u, v, top + 1, TRIM);
            for (int y = top + 2; y <= 29; y++) p(f, u, v, y, y == 26 && a == 12 ? TRIM : WALL);
        }
        for (int y = 30; y <= 37; y++) { // the triforium: a colonnette between each two openings, the wall behind them
            int s = WALL;
            if (a == 12) {
                if (y == 30 || y == 37) s = TRIM;
                else if (!pier) s = lu % 2 == 1 ? (y == 36 ? TRIM : POST) : -1;
            } else if (a == 13 && !pier && y > 30 && y < 37) s = -1; // a passage two deep behind the colonnettes
            if (s >= 0) p(f, u, v, y, s);
        }
        int wtop = ad == 0 ? 57 : ad == 1 ? 56 : 54;
        for (int y = 38; y <= 61; y++) {
            int s = y == 38 || y == 61 ? TRIM : y == 59 && a == 14 ? BAND : WALL;
            if (!pier && ad <= 2 && y >= 39 && y <= wtop) s = a == 13 ? glaze(lu - 4, 5, y, 39, wtop, 52, axis, f.flipU()) : -1;
            else if (!pier && y >= 39 && (ad == 3 && y <= 54 || ad <= 2 && y == wtop + 1)) s = TRIM;
            if (s >= 0) p(f, u, v, y, s);
        }
    }

    /** One column of the high roof over the slice at u: slates up to the ridge and its iron cresting; at 15 the cornice on its corbels and the balustrade, a pinnacle on each pier line. */
    private void roofColumn(Frame f, int u, int v, boolean crest) {
        int a = Math.abs(v), lu = Math.floorMod(u, 10), in = f.dir(v > 0 ? 3 : 1);
        if (a > 15) return;
        if (a == 15) {
            p(f, u, v, 60, c(STAIR, in, 1));
            p(f, u, v, 61, TRIM);
            if (lu == 1) {
                p(f, u, v, 62, TRIM);
                p(f, u, v, 63, PINNACLE);
                p(f, u, v, 64, c(PINNACLE, 0, 1));
            } else {
                p(f, u, v, 62, POST);
                p(f, u, v, 63, SLAB);
            }
            return;
        }
        int top = roofY(a);
        for (int y = a == 14 ? 62 : Math.min(top, roofY(a + 1) + 1); y < top; y++) p(f, u, v, y, SLATE);
        p(f, u, v, top, a == 0 ? SLATE : c(SLATE_STAIR, in));
        if (a != 0 || !crest) return;
        if (lu == 1) {
            p(f, u, v, 81, TRIM);
            p(f, u, v, 82, FINIAL);
        } else p(f, u, v, 81, c(RAILING, f.axisU()));
    }

    /**
     * One side of the slice at u (s the side): the aisle under its vault and its lean-to roof; then with chapels the
     * screen line's arch, the chapel under its own gabled roof with a window of two lights in its end, and on each pier
     * line the wall between two chapels; without them the aisle's own windowed wall. On a pier line the wall goes on up
     * as a buttress pier under a pinnacle, set off twice outside, and ({@code flyer}) a flying buttress springs from it
     * over the aisle to the clerestory.
     */
    private void side(Frame f, int u, int s, int A, int C, int mode, boolean flyer) {
        int lu = Math.floorMod(u, 10), dl = lu - 6, ad = Math.abs(dl), dv = Math.floorMod(u - 1, 10) - 5, aw = 15 + A;
        boolean pier = lu <= 2, chapels = C > 0;
        int outer = chapels ? aw : aw + 1, w0 = chapels ? aw + C + 1 : aw, w1 = w0 + 1; // the lean-to's foot; the outer wall's two skins
        int outDir = f.dir(s > 0 ? 1 : 3), inDir = f.dir(s > 0 ? 3 : 1), axis = f.axisU();
        double mid = (15 + aw - 1) / 2.0;
        // the aisle
        for (int a = 15; a <= outer; a++) {
            if (mode == INNER && a == outer) continue; // no eave hangs out over the nave's chapels: the roof ends on the wall
            int v = s * a;
            boolean wall = a >= aw; // under the lean-to's foot: the screen line or the plain wall, set below
            if (!wall) {
                p(f, u, v, 1, WALL);
                p(f, u, v, 2, c(FLOOR, a == aw - 1 && chapels ? 2 : floorKind(lu, a)));
                double ha = 17 + arc(Math.abs(a - mid), A / 2.0, 9), hb = dv == -5 ? 0 : 17 + arc(Math.abs(dv), 5, 9);
                int cy = (int) Math.floor(Math.max(ha, hb)) + 1;
                boolean rib = dv == -5 || Math.abs(ha - hb) < 0.75;
                for (int y = cy; y <= 27; y++) p(f, u, v, y, y == cy && rib ? RIB : WALL);
                if (a == (int) mid && (lu == 1 || lu == 6)) p(f, u, v, 8, LIGHT);
                if (a == (int) mid && lu == 6) p(f, u, v, 20, LIGHT);
            }
            boolean end = mode == CLOSE && lu == 2 && !wall; // the lean-to's end against the transept is walled
            if (a == 15) { // over the low roof, under the clerestory's sill: a blind arcade of two pointed panels a bay between slim shafts
                boolean shaft = lu == 3 || lu == 6 || lu == 9;
                for (int y = 28; y <= 37; y++) {
                    int st = y < 32 ? (end ? WALL : SLATE) : y == 32 ? TRIM : pier ? WALL : shaft ? (y == 37 ? TRIM : POST) : y == 37 ? c(STAIR, f.dir(lu == 4 || lu == 7 ? 2 : 0), 1) : -1;
                    if (st >= 0) p(f, u, v, y, st);
                }
                p(f, u, v, 38, c(STAIR, inDir));
                continue;
            }
            int hh = leanHalves(a, outer), ly = 28 + hh / 2;
            for (int y = 28; y < ly; y++) p(f, u, v, y, end ? WALL : SLATE);
            p(f, u, v, ly, end ? WALL : hh % 2 == 0 ? c(SLATE_SLAB, 0) : SLATE);
        }
        if (mode == FULL && (chapels || !pier)) { // the lean-to's foot: a gutter course, balusters and a rail
            p(f, u, s * outer, 28, TRIM);
            if (lu % 2 == 1) p(f, u, s * outer, 29, POST);
            p(f, u, s * outer, 30, SLAB);
        }
        if (mode == INNER) { // and the same gutter course and rail on that wall
            p(f, u, s * aw, 28, TRIM);
            if (lu % 2 == 1) p(f, u, s * aw, 29, POST);
            p(f, u, s * aw, 30, SLAB);
        }
        if (flyer && lu == 1) flyer(f, u, s, chapels ? aw + 2 : aw - 1, inDir);
        if (mode == INNER) { // the transept's inner skin against the nave's or the choir's side: a blank wall, the aisle's arch through it
            boolean pass = u >= 31;
            int v = s * aw;
            p(f, u, v, 1, WALL);
            p(f, u, v, 2, pass ? c(FLOOR, 2) : WALL);
            int top = pass ? 17 + (int) arc(Math.abs(u - 35), 4.5, 7) : 2;
            for (int y = top + 1; y <= 27; y++) p(f, u, v, y, pass && y == top + 1 ? TRIM : WALL);
            return;
        }
        if (chapels) {
            int v = s * aw; // the screen line
            for (int y = -2; y <= 1; y++) p(f, u, v, y, WALL);
            if (pier) for (int y = 2; y <= 27; y++) p(f, u, v, y, y == 27 ? TRIM : WALL);
            else {
                int top = 10 + (int) arc(ad, 3.5, 6.5);
                p(f, u, v, 2, c(FLOOR, 2));
                p(f, u, v, top + 1, TRIM);
                for (int y = top + 2; y <= 27; y++) { // an oculus over the chapel's ridge lights the aisle
                    boolean eye = ad <= 1 && y >= 23 && y <= 25;
                    p(f, u, v, y, y == 27 ? TRIM : eye ? (ad == 0 && y == 24 ? c(TRACERY, axis, 3) : TRIM) : WALL);
                }
            }
            for (int a = aw + 1; a <= aw + C; a++) {
                v = s * a;
                if (pier) continue; // the buttress wall, below
                p(f, u, v, 1, WALL);
                p(f, u, v, 2, c(FLOOR, (lu + a) % 2));
                for (int y = 10 + (int) Math.floor(arc(ad, 3.5, 6.9)) + 1; y <= 17; y++) p(f, u, v, y, WALL); // closed under the ridge too
                chapelRoof(f, u, v, dl);
                if (a == aw + 2 && dl == 0) p(f, u, v, 7, LIGHT);
            }
        }
        // the outer wall
        if (!pier && mode == FULL) for (int a = w0; a <= w1; a++) {
            int v = s * a, sill = chapels ? 5 : 6, wtop = (chapels ? 16 : 23) - (ad == 0 ? 0 : ad == 1 ? 1 : 3), eave = chapels ? 18 : 27;
            for (int y = -2; y <= eave; y++) {
                int st = y == eave ? (a == w1 ? BAND : TRIM) : a == w1 && (y == 1 || y == 2) ? DARK : WALL;
                if (ad <= 2 && y >= sill && y <= wtop) st = a == w0 ? glaze(lu - 4, 5, y, sill, wtop, wtop - 3, axis, f.flipU()) : -1;
                else if (y >= sill - 1 && (ad == 3 && y <= wtop || ad <= 2 && (y == wtop + 1 || y == sill - 1))) st = TRIM;
                if (st >= 0) p(f, u, v, y, st);
            }
            if (!chapels) continue;
            int gy = 18 + 4 - ad; // the chapel's gable, coped, a point on its apex
            for (int y = 19; y <= gy; y++) p(f, u, v, y, WALL);
            p(f, u, v, gy + 1, dl == 0 ? TRIM : c(STAIR, f.dir(dl < 0 ? 0 : 2)));
            if (dl == 0 && a == w1) {
                p(f, u, v, gy + 2, PINNACLE);
                p(f, u, v, gy + 3, c(PINNACLE, 0, 1));
            }
        }
        if (pier && mode != INNER) buttress(f, u, s, lu, chapels ? aw + 1 : aw, w1, mode == FULL, chapels, outDir, inDir);
    }

    /** The low lean-to roof's height at a in half blocks over 28, its foot at {@code outer}: it rises four to the wall's foot at 16, a half block a row (slab, block, slab: the lead's rolls). */
    private static int leanHalves(int a, int outer) {
        return (int) Math.round(Math.min(4, (outer - a) * 4.0 / (outer - 16)) * 2);
    }

    /** The lean-to roof's top block at a. */
    private static int leanY(int a, int outer) {
        return 28 + leanHalves(a, outer) / 2;
    }

    /** A chapel's own roof over (u, v): two slopes along the nave from a ridge at its middle. */
    private void chapelRoof(Frame f, int u, int v, int dl) {
        int top = 18 + 4 - Math.abs(dl);
        for (int y = 18; y < top; y++) p(f, u, v, y, SLATE);
        p(f, u, v, top, dl == 0 ? SLATE : c(SLATE_STAIR, f.dir(dl < 0 ? 0 : 2)));
    }

    /**
     * The buttress on the pier line u (three wide) from a0 out to the wall's outer skin w1 and beyond: its wall between
     * two chapels, the pier over the roofs with a band, a pyramid course, a shaft and a pinnacle, two set-offs outside
     * and a gargoyle under the upper one. {@code high} false: it stops under the eaves (a wall stands against it).
     */
    private void buttress(Frame f, int u, int s, int lu, int a0, int w1, boolean high, boolean chapels, int outDir, int inDir) {
        int p0 = chapels ? w1 - 3 : w1 - 1, p1 = w1 + 1, eave = chapels ? 18 : 27; // the pier's depth
        for (int a = a0; a <= w1 + 3; a++) {
            int v = s * a, top = !high ? (a > w1 ? -3 : eave + (chapels ? 1 : 0)) : a == w1 + 3 ? 11 : a == w1 + 2 ? 24 : a >= p0 ? 37 : eave + 1;
            boolean face = a >= w1 && (lu == 0 || lu == 2);
            for (int y = -2; y <= top; y++)
                p(f, u, v, y, (y == 1 || y == 2) && a > w1 ? DARK : y == 30 && a >= p0 ? BAND : face && y % 2 == 0 || y == top && top > 30 ? TRIM : WALL);
            if (top < 0) continue;
            if (!high || a < p0) {
                if (chapels && a < p0 || !high) p(f, u, v, top + 1, c(SLATE_SLAB, 0)); // the valley between two chapels' roofs
                continue;
            }
            if (a > p1) {
                p(f, u, v, top + 1, c(WEATHER, inDir));
                if (lu == 1 && a == w1 + 2) p(f, u, s * (a + 1), 23, c(GARGOYLE, outDir));
                continue;
            }
            // the pier's head: a pyramid course round a shaft, the pinnacle on it
            int pm = (p0 + p1) / 2;
            boolean core = lu == 1 && a == pm;
            p(f, u, v, 38, core ? TRIM : c(STAIR, lu == 1 ? (a < pm ? outDir : inDir) : f.dir(lu == 0 ? 0 : 2)));
            if (!core) continue;
            p(f, u, v, 39, TRIM);
            p(f, u, v, 40, BAND);
            p(f, u, v, 41, PINNACLE);
            p(f, u, v, 42, c(PINNACLE, 0, 1));
        }
    }

    /** A flying buttress on the pier line u from the pier's inner face at a1 up to the clerestory at 50, one block thick: a raking top under a coping, an arched soffit; and the strip it lands on, up to the cornice. */
    private void flyer(Frame f, int u, int s, int a1, int inDir) {
        for (int y = 37; y <= 59; y++) p(f, u, s * 15, y, y == 48 || y == 59 ? TRIM : WALL);
        int span = a1 - 15, k = Math.max(1, Math.round(11f / span)); // an even rake: a block a row over the chapels, two over the transept's narrow aisle
        for (int a = 16; a <= a1; a++) {
            double t = (a - 15) / (double) span;
            int top = 48 - k * (a - 15), under = (int) Math.floor(45 - 19 * (1 - Math.sqrt(Math.max(0, 1 - t * t * 0.92))));
            for (int y = Math.min(under, top - k); y < top; y++) p(f, u, s * a, y, TRIM);
            p(f, u, s * a, top, c(STAIR, inDir));
        }
    }

    // ------------------------------------------------------------------------------------------------ the crossing

    private static boolean crossingPier(int ax, int az) {
        return ax >= 10 && az >= 10;
    }

    /**
     * The crossing: four piers five square carried up into the corner where the clerestory walls meet, a great arch
     * between each two, a vault of eight cells with the sigil in the floor under its boss, and the two roofs crossing over it.
     */
    private void crossing() {
        for (int x = AX - 14; x <= AX + 14; x++)
            for (int z = CZ - 14; z <= CZ + 14; z++) {
                int dx = x - AX, dz = z - CZ, ax = Math.abs(dx), az = Math.abs(dz), r = Math.max(ax, az);
                put(x, 1, z, WALL);
                put(x, 2, z, ax == 0 && az == 0 ? SIGIL : c(FLOOR, r == 9 || r == 2 ? 2 : crossingPier(ax, az) ? 1 : (ax + az) % 2));
                if (crossingPier(ax, az)) {
                    for (int y = 3; y <= 61; y++) put(x, y, z, y <= 43 ? c(PIER, y == 3 ? 0 : y == 43 ? 2 : 1) : y == 61 ? TRIM : WALL);
                } else if (r >= 10) { // an arch between two piers
                    int top = 44 + (int) arc(Math.min(ax, az), 9.5, 13.5);
                    for (int y = top + 1; y <= 61; y++) put(x, y, z, y == top + 1 || (r == 10 || r == 14) && y == top + 2 ? RIB : y == 61 ? TRIM : WALL);
                } else {
                    double ha = 46 + arc(ax, 9.5, 14), hb = 46 + arc(az, 9.5, 14);
                    int cy = (int) Math.floor(Math.max(ha, hb)) + 1;
                    boolean rib = ax == az || ax == 0 || az == 0;
                    put(x, cy, z, r == 0 ? BOSS : rib ? RIB : WALL);
                    if (rib && r > 0) put(x, cy - 1, z, RIB);
                    for (int y = cy + 1; y <= 61; y++) put(x, y, z, WALL);
                    if (ax % 6 == 0 && az % 6 == 0) for (int y = 8; y <= 50; y += 14) put(x, y, z, LIGHT);
                }
                // the roofs: whichever stands higher here
                int rx = roofY(ax), rz = roofY(az), top = Math.max(rx, rz);
                boolean alongZ = rx >= rz; // under the nave's slope
                for (int y = Math.max(62, top - 1); y < top; y++) put(x, y, z, SLATE);
                put(x, top, z, ax == 0 || az == 0 || ax == az ? SLATE : c(SLATE_STAIR, alongZ ? (dx > 0 ? W : E) : (dz > 0 ? N : S)));
                if ((ax == 0 || az == 0) && r > 4) put(x, 81, z, r % 5 == 0 ? TRIM : c(RAILING, ax == 0 ? 1 : 0));
                if ((ax == 0 || az == 0) && r > 4 && r % 5 == 0) put(x, 82, z, FINIAL);
                if (ax % 7 == 0 && az % 7 == 0) put(x, 63, z, LIGHT);
            }
    }

    private static double oct(int dx, int dz) {
        int ax = Math.abs(dx), az = Math.abs(dz);
        return Math.max(Math.max(ax, az), (ax + az) * 0.7071);
    }

    /** The flèche on the roofs' crossing: an eight-sided foot of black stone and slate, an open stage of eight posts, a cornice, and a slate spire to a gilded point 115 over the ground. */
    private void fleche() {
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = -5; dz <= 5; dz++) {
                double o = oct(dx, dz);
                int x = AX + dx, z = CZ + dz;
                for (int y = 78; y <= 114; y++) {
                    if (y <= 83) {
                        if (o <= 3.6 && o > 2.4 && y > Math.max(roofY(Math.abs(dx)), roofY(Math.abs(dz)))) put(x, y, z, y == 83 ? DARK : SLATE);
                    } else if (y <= 89) {
                        boolean corner = o <= 3.6 && o > 2.4 && (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz)) && Math.abs(dx) + Math.abs(dz) > 2;
                        if (corner) put(x, y, z, DARK);
                        else if (o <= 3.6 && o > 2.4 && y == 89) put(x, y, z, c(STAIR, 0, 1));
                    } else if (y == 90) {
                        if (o <= 4.4) put(x, y, z, o > 3.6 ? c(DARK_SLAB, 0, 1) : DARK);
                    } else {
                        double r = 3.7 * (1 - (y - 91) / 23.5);
                        if (o <= Math.max(r, 0.4)) put(x, y, z, SLATE);
                    }
                }
                if (dx == 0 && dz == 0) put(x, 115, z, FINIAL);
                if (Math.abs(dx) == 3 && Math.abs(dz) == 3) {
                    put(x, 91, z, PINNACLE);
                    put(x, 92, z, c(PINNACLE, 0, 1));
                }
            }
    }

    // ------------------------------------------------------------------------------------------------ the transept's gables

    /**
     * A transept arm's end, six deep before the arm's first pier line: the gable wall between two stair turrets under
     * slate cones, its portal of two orders under a gablet, a band of niches, the rose under a blind arcade, and the
     * gable with an oculus and a cross; behind it the vault's last stretch and the roof; the aisles' end walls set back
     * beside the turrets. {@code east}: it stands on the terrace wall, which is carried out under it as a landing.
     */
    private void gable(Frame f, boolean east) {
        int foot = east ? -12 : -2, out = f.dir(2), in = f.dir(0), axis = f.axisV();
        for (int u = -9; u <= 0; u++)
            for (int v = -24; v <= 24; v++) {
                int e = u + 6, a = Math.abs(v), side = f.dir(v > 0 ? 1 : 3), mid = f.dir(v > 0 ? 3 : 1);
                double t = Math.hypot(e - 3, a - 13);
                if (t <= 3.7) { // a stair turret
                    boolean shell = t > 2.2;
                    for (int y = foot; y <= 66; y++) {
                        boolean slit = shell && y > 6 && y % 9 >= 5 && y % 9 <= 7 && (e == 0 && a == 13 || e == 3 && a == 16) && y < 60;
                        if (shell) put(f.x(u, v), y, f.z(u, v), slit ? c(IVORY, e == 0 ? axis : 1 - axis) : y == 30 || y == 61 ? BAND : y == 1 || y == 2 ? DARK : y == 66 ? TRIM : WALL);
                        else if (y <= 2 || y == 66) p(f, u, v, y, WALL);
                        else if (e == 3 && a == 13 && y % 8 == 5) p(f, u, v, y, LIGHT);
                    }
                    for (int y = 67; y <= 77; y++) if (t <= 4.2 * (1 - (y - 67) / 11.5)) p(f, u, v, y, SLATE);
                    if (e == 3 && a == 13) p(f, u, v, 78, FINIAL);
                    continue;
                }
                if (u == 0) continue; // the arm's own first slice
                if (e < 0) { // before the face: steps to the portal, or the landing on the terrace wall
                    if (east) {
                        if (a > 22) continue;
                        int top = e == -3 ? -5 : 2;
                        for (int y = foot; y <= top; y++) p(f, u, v, y, y == top && top == 2 ? (a <= 5 ? DARK : TRIM) : y == 0 && e == -2 ? BAND : WALL);
                        if (e == -3) p(f, u, v, top + 1, c(STAIR, in));
                        else if (e == -2 || a == 22) {
                            p(f, u, v, 3, POST);
                            p(f, u, v, 4, SLAB);
                        }
                    } else if (a <= 7 && e >= -2) {
                        for (int y = -1; y <= 1 + e; y++) p(f, u, v, y, WALL);
                        p(f, u, v, 3 + e, c(DARK_STAIR, in));
                    }
                    if (e == -1) portalGable(f, u, v, 7, 27, mid);
                    continue;
                }
                if (a >= 15) { // an aisle's end wall, set back four, a lancet in it
                    if (a > 22 || e < 4) continue;
                    int ly = leanY(Math.min(a, 21), 22), da = Math.abs(a - 18);
                    for (int y = foot; y <= ly; y++) {
                        int s = y == 1 || y == 2 ? (e == 4 ? DARK : WALL) : WALL;
                        if (da <= 1 && y >= 7 && y <= 20 - da) s = e == 5 ? glaze(a - 17, 3, y, 7, 20 - da, 17, axis, false) : -1;
                        else if (y >= 6 && (da == 2 && y <= 19 || da <= 1 && (y == 6 || y == 21 - da))) s = TRIM;
                        if (s >= 0) p(f, u, v, y, s);
                    }
                    p(f, u, v, ly + 1, c(STAIR, mid));
                    continue;
                }
                if (e >= 2) { // behind the gable wall: the vault's last stretch and the roof
                    p(f, u, v, 1, WALL);
                    p(f, u, v, 2, c(FLOOR, a >= 11 ? 2 : (e + a) % 2));
                    if (a <= 11) {
                        int cy = (int) Math.floor(44 + arc(a, 11.5, 14)) + 1;
                        for (int y = cy; y <= 59; y++) p(f, u, v, y, y == cy && e == 2 ? RIB : WALL);
                        if (a == 0) p(f, u, v, cy - 1, RIB);
                        if (a == 4 && e <= 4) for (int y = 3; y <= 10; y++) p(f, u, v, y, c(DOOR, f.axisU(), (y - 3) % 3 == 1 ? 1 : 0));
                        if (a % 7 == 0 && e == 3) p(f, u, v, 8, LIGHT);
                    } else for (int y = 3; y <= 61; y++) p(f, u, v, y, WALL);
                    roofColumn(f, u, v, e > 2);
                    continue;
                }
                if (a > 11) continue;
                gableWall(f, u, v, e, foot, axis, mid);
            }
    }

    /** One column of a transept gable's wall (e 0 its outer skin, 1 its inner). */
    private void gableWall(Frame f, int u, int v, int e, int foot, int axis, int mid) {
        int a = Math.abs(v), gy = 63 + (int) ((14 - a) * 1.3);
        double hs = e == 0 ? 5.5 : 3.5;
        int ptop = a < hs ? 11 + (int) arc(a, hs, e == 0 ? 8 : 6) : -99;
        for (int y = foot; y <= gy; y++) {
            int s = y == 1 || y == 2 ? (e == 0 && a > 5 ? DARK : WALL) : WALL;
            double rose = Math.hypot(v, y - 46), eye = Math.hypot(v, y - 70);
            if (y >= 3 && y <= ptop) { // the portal: an outer order with a shaft in each jamb, the door under a lintel and a carved tympanum
                if (e == 0) s = a == 5 && y <= 11 ? (y == 3 || y == 11 ? TRIM : POST) : y > 11 ? archPiece(a, y, ptop, Math.max(11, a + 1 < hs ? 11 + (int) arc(a + 1, hs, 8) : 11), (mid + 2) % 4) : -1;
                else s = y <= 10 ? -1 : y == 11 ? TRIM : BAND;
            } else if (e == 0 && a == 0 && y == 23) s = BOSS; // the one carving in the gable's field
            else if (y == 28 || y == 35 || y == 56 || y == 61) s = e == 0 ? BAND : WALL;
            else if (e == 0 && (y >= 29 && y <= 34 || y >= 57 && y <= 60) && a <= 10) s = a % 2 == 1 ? (y == 34 || y == 60 ? TRIM : POST) : -1; // niches
            else if (rose <= 9.6) s = e == 0 ? (rose > 8.5 ? TRIM : -1) : roseCell(v, y - 46, 8.5, axis, f.flipV());
            else if (y > 61 && eye <= 2.6) s = e == 0 ? (eye > 1.6 ? TRIM : -1) : roseCell(v, y - 70, 1.6, axis, f.flipV());
            if (s >= 0) p(f, u, v, y, s);
        }
        p(f, u, v, gy + 1, a == 0 ? TRIM : c(STAIR, mid));
        if (a == 0 && e == 0) cross(f.x(u, v), gy + 2, f.z(u, v), axis);
    }

    /**
     * A portal's gable, standing a block before the wall at v: a pilaster under a pinnacle at {@code half} from the
     * middle, and between the two a raking coping of stairs up to {@code apex}, every second step a block with a
     * crocket, a finial on the point. The wall behind is its flat field.
     */
    private void portalGable(Frame f, int u, int v, int half, int apex, int mid) {
        portalGable(f, u, v, half, apex, mid, 0);
    }

    private void portalGable(Frame f, int u, int v, int half, int apex, int mid, int v0) {
        int a = Math.abs(v - v0), foot = apex - half;
        if (a > half) return;
        if (a == half) {
            for (int y = 3; y < foot; y++) p(f, u, v, y, TRIM);
            p(f, u, v, foot, PINNACLE);
            p(f, u, v, foot + 1, c(PINNACLE, 0, 1));
        } else if (a == 0) {
            p(f, u, v, apex, TRIM);
            p(f, u, v, apex + 1, FINIAL);
        } else if (a % 2 == 0 && a < half - 1) {
            p(f, u, v, apex - a, TRIM);
            p(f, u, v, apex - a + 1, c(PINNACLE, 0, 1));
        } else p(f, u, v, apex - a, a % 2 == 0 ? TRIM : c(STAIR, mid));
    }

    /**
     * The voussoir (or -1: open) at y in column a of a pointed arch's head, the column's opening ending at {@code top},
     * the next column outward's at {@code lo} (the springing, beyond the opening): the curve runs through the steps'
     * lower corners, a haunch piece on a step of one, a steep pair on a step of two or more, a pointed piece on the
     * middle. {@code side}: toward the jamb. b: 0 haunch, 1 and 2 the steep pair's lower and upper, 3 the point.
     */
    private static int archPiece(int a, int y, int top, int lo, int side) {
        int s = top - lo, i = y - lo;
        if (i < 1 || s < 1) return -1;
        if (a == 0) return i == s ? c(ARCH, side, 3) : -1;
        if (s == 1) return c(ARCH, side, 0);
        return i == s ? c(ARCH, side, 2) : i == s - 1 ? c(ARCH, side, 1) : -1;
    }

    /** A stone cross on a gable's point, its arms along the gable. */
    private void cross(int x, int y, int z, int axis) {
        put(x, y, z, POST);
        put(x, y + 1, z, TRIM);
        for (int k = -1; k <= 1; k += 2) put(x + (axis == 0 ? k : 0), y + 1, z + (axis == 0 ? 0 : k), c(SLAB, 0, 1));
        put(x, y + 2, z, FINIAL);
    }

    /**
     * A rose window's cell (h across, k up from its middle, the glass within r): a quatrefoil in the eye, twelve stone
     * spokes, a ring of quatrefoils half way out; amber in the heart, crimson fields, ivory and crimson by turns at the rim.
     */
    private static int roseCell(int h, int k, double r, int axis, boolean flip) {
        double d = Math.hypot(h, k), ang = Math.atan2(k, h), sector = ang / (Math.PI / 6), off = Math.abs(sector - Math.round(sector)) * (Math.PI / 6) * d;
        if (d > r) return TRIM;
        if (d < 0.5) return c(TRACERY, axis, 3);
        int spoke = (int) Math.floorMod(Math.round(sector), 6); // the spoke's lie: 0 level, 3 upright, the rest slanting
        if (off < 0.5 && d > 1.2 && r > 3) return c(TRACERY, axis, spoke == 0 ? 4 : spoke == 3 ? 0 : (spoke < 3) != flip ? 5 : 6);
        if (r > 3 && Math.abs(d - r * 0.55) < 0.6) return c(TRACERY, axis, 3);
        if (r <= 3) return c(TRACERY, axis, h == 0 ? 0 : k == 0 ? 4 : (h * k > 0) != flip ? 5 : 6);
        return c(d < r * 0.4 ? AMBER : d < r * 0.78 ? CRIMSON : (int) Math.floor(sector + 0.5) % 2 == 0 ? IVORY : CRIMSON, axis);
    }

    // ------------------------------------------------------------------------------------------------ the chevet

    /** The chevet's bays: seven round the half circle. */
    private static final double BAY = Math.PI / 7;

    /**
     * The chevet north of the choir, by rings round (60, -500). Ring 0: the apse within the hemicycle's six round piers,
     * their stilted arcade, the triforium, a window to each bay, the half-cone roof. Ring 1: the ambulatory under its
     * ring vault and lean-to roof, its outer wall with an arch to each chapel, and on each pier line a pier over the
     * roofs. Ring 2: the seven chapels (six round under cones, the Chapel of the First Light straight and deep under
     * its own gable), the outer buttresses between them and the flyers in two flights.
     */
    private void chevet(int ring) {
        for (int x = 21; x <= 99; x++)
            for (int z = -545; z <= HZ - 1; z++) {
                double dx = x - AX, dz = HZ - z, r = Math.hypot(dx, dz), th = Math.atan2(dz, dx);
                int b = Math.min(6, (int) (th / BAY));
                double tc = th - (b + 0.5) * BAY, frac = Math.abs(tc) / (BAY / 2), lat = r * Math.abs(tc);
                int line = (int) Math.round(th / BAY); // the nearest pier line: 1..6 the hemicycle's own
                double off = r * Math.abs(th - line * BAY);
                boolean onLine = line >= 1 && line <= 6 && off < 1.55;
                int axis = Math.abs(dx) > dz ? 1 : 0;
                int in = Math.abs(dx) > dz ? (dx > 0 ? W : E) : S;
                if (ring == 0 && r <= 14.5) apse(x, z, r, frac, onLine, off, axis, in, dx < 0);
                if (ring == 0 && r > 14.5 && r <= 15.5) { // the cornice and its balustrade
                    put(x, 60, z, c(STAIR, in, 1));
                    put(x, 61, z, TRIM);
                    put(x, 62, z, onLine && off < 0.6 ? TRIM : POST);
                    put(x, 63, z, onLine && off < 0.6 ? PINNACLE : SLAB);
                    if (onLine && off < 0.6) put(x, 64, z, c(PINNACLE, 0, 1));
                }
                if (ring == 1 && r > 14.5 && r <= 26.5) ambulatory(x, z, r, frac, lat, onLine, off, axis, in, b);
                if (ring == 1 && r > 26.5 && r <= 28.4 && onLine) pierHead(x, z, off < 0.6 && r < 27.6, in);
                if (ring == 2 && r > 26.5) chapels(x, z, r, th, b, onLine, off, line, in);
            }
        if (ring == 2) for (int line = 1; line <= 6; line++) radialFlyers(line * BAY);
        if (ring == 0) {
            put(AX, 81, HZ - 1, TRIM);
            put(AX, 82, HZ - 1, FINIAL);
        }
    }

    private void apse(int x, int z, double r, double frac, boolean onLine, double off, int axis, int in, boolean flip) {
        put(x, 1, z, WALL);
        put(x, 2, z, c(FLOOR, r > 10.5 && r <= 11.5 ? 2 : r > 11.5 ? 1 : ((x + z) & 1)));
        int ri = (int) Math.round(r);
        if (r <= 11.5) {
            double ha = 44 + arc(r, 11.5, 14), hb = frac >= 0.93 ? 0 : 50 + arc(frac * 5, 5, 8);
            int cy = (int) Math.floor(Math.max(ha, hb)) + 1;
            boolean rib = off < 0.6 || Math.abs(ha - hb) < 0.6;
            put(x, cy, z, r < 0.5 ? BOSS : rib ? RIB : WALL);
            for (int y = cy + 1; y <= 59; y++) put(x, y, z, WALL);
            if (onLine && off < 0.6 && ri == 11) for (int y = 3; y < cy; y++) put(x, y, z, y == 3 ? DARK : y == 17 || y == 43 ? TRIM : POST);
            if (x % 6 == 0 && z % 6 == 0) for (int y = 8; y <= (r < 6 ? 50 : 36); y += 14) put(x, y, z, LIGHT);
            if (x % 7 == 0 && z % 7 == 0) put(x, 62, z, LIGHT);
        } else if (onLine) {
            for (int y = 3; y <= 61; y++) put(x, y, z, y <= 17 ? c(PIER, y == 3 ? 0 : y == 17 ? 2 : 1) : y == 30 || y == 37 || y == 38 || y == 61 ? TRIM : y == 59 && ri >= 14 ? BAND : WALL);
        } else {
            int top = 17 + (int) arc(frac * 3.5, 3.5, 7), wtop = 57 - (int) Math.round(frac * 4);
            put(x, top + 1, z, TRIM);
            for (int y = top + 2; y <= 61; y++) {
                int s = y == 30 || y == 37 || y == 38 || y == 61 ? TRIM : y == 59 && ri >= 14 ? BAND : WALL;
                if (y > 30 && y < 37 && ri <= 12) s = y == 36 ? TRIM : -1; // the triforium's recess
                if (y >= 39 && y <= wtop) s = ri == 13 ? (y == wtop ? c(TRACERY, axis, frac < 0.3 ? 7 : (Math.abs(x - AX) > 0 && (x > AX) != (axis == 1) ? 1 : 2)) : glaze(0, 1, y, 39, 99, 99, axis, flip)) : -1;
                else if (y == wtop + 1 && y > 39) s = TRIM;
                if (s >= 0) put(x, y, z, s);
            }
        }
        // the half cone
        int a = (int) Math.round(r), top = roofY(Math.min(14, a));
        for (int y = a >= 14 ? 62 : Math.min(top, roofY(a + 1)); y < top; y++) put(x, y, z, SLATE);
        put(x, top, z, r < 0.8 ? SLATE : c(SLATE_STAIR, in));
    }

    private void ambulatory(int x, int z, double r, double frac, double lat, boolean onLine, double off, int axis, int in, int b) {
        boolean wall = r > 24.5;
        put(x, 1, z, WALL);
        if (!wall) {
            put(x, 2, z, c(FLOOR, r > 23.5 || r <= 15.5 ? 2 : (x + z) % 4 == 0 ? 1 : 0));
            double ha = 17 + arc(Math.abs(r - 19.5), 5, 9), hb = frac >= 0.9 ? 0 : 17 + arc(frac * 5, 5, 9);
            int cy = (int) Math.floor(Math.max(ha, hb)) + 1;
            for (int y = cy; y <= 27; y++) put(x, y, z, y == cy && (frac >= 0.9 || Math.abs(ha - hb) < 0.6) ? RIB : WALL);
            if (x % 5 == 0 && z % 5 == 0) put(x, 8, z, LIGHT);
            if (x % 5 == 0 && z % 5 == 0 && cy > 21) put(x, 20, z, LIGHT);
        } else {
            boolean axial = b == 3;
            double la = axial ? Math.abs(x - AX) : lat; // the Chapel of the First Light's arch is square to the axis
            int top = la < 3.5 && !onLine ? 10 + (int) arc(la, 3.5, 6.5) : 0;
            for (int y = -2; y <= 27; y++) {
                if (y >= 2 && y <= top) {
                    if (y == 2) put(x, y, z, c(FLOOR, 2));
                    continue;
                }
                put(x, y, z, y == top + 1 && top > 0 ? TRIM : y == 27 ? (r > 25.5 ? BAND : TRIM) : WALL);
            }
        }
        if (r <= 15.5) { // over the low roof, under the clerestory's sill: the blind arcade, a slim shaft in each bay's middle
            for (int y = 28; y <= 37; y++) {
                int s = y < 32 ? SLATE : y == 32 || y == 37 ? TRIM : onLine ? WALL : lat < 0.6 ? POST : -1;
                if (s >= 0) put(x, y, z, s);
            }
            put(x, 38, z, c(STAIR, in));
            return;
        }
        int hh = (int) Math.round(Math.min(4, (26.5 - r) * 4 / 10.0) * 2), ly = 28 + hh / 2; // the low roof, a half block a row like the aisles'
        for (int y = 28; y < ly; y++) put(x, y, z, SLATE);
        if (!(onLine && r > 24.5)) put(x, ly, z, hh % 2 == 0 ? c(SLATE_SLAB, 0) : SLATE);
        if (onLine && r > 24.5) pierHead(x, z, off < 0.6 && r > 25.2 && r < 26.2, in); // the pier between two flights of flyers
    }

    /** A pier over the ambulatory's wall on a pier line, 44 over the ground, a pinnacle on its middle. */
    private void pierHead(int x, int z, boolean core, int in) {
        for (int y = 28; y <= 44; y++) put(x, y, z, y == 36 ? BAND : y == 44 ? TRIM : WALL);
        if (!core) {
            put(x, 45, z, c(WEATHER, in));
            return;
        }
        put(x, 45, z, TRIM);
        put(x, 46, z, BAND);
        put(x, 47, z, PINNACLE);
        put(x, 48, z, c(PINNACLE, 0, 1));
    }

    /** The six round chapels' middles lie 30 from the chevet's centre, their walls 7.5 from those. */
    private static final double CHAPEL_AT = 30, CHAPEL_R = 7.5;

    private void chapels(int x, int z, double r, double th, int b, boolean onLine, double off, int line, int in) {
        int axis, out;
        if (b == 3 || Math.abs(x - AX) <= 5 && z < HZ - 26) { // the Chapel of the First Light: x 55..65 north to -542
            int a = Math.abs(x - AX);
            if (a > 5 || z < -542) {
                if (a <= 7 && a >= 6 && (z == -542 || z == -534 || z == -543 && a == 6)) axialButtress(x, z, a);
                else if (b == 3 && r <= 36.5 && a > 7) outerButtress(x, z, r, onLine, off, in);
                return;
            }
            boolean wall = a >= 4 || z <= -541;
            put(x, 1, z, WALL);
            int ridge = 19 + (int) Math.round((5 - a) * 1.2);
            if (!wall) {
                put(x, 2, z, c(FLOOR, a == 3 ? 2 : (x + z) & 1));
                for (int y = 10 + (int) Math.floor(arc(a, 3.5, 7)) + 1; y <= 18; y++) put(x, y, z, WALL);
                if (a == 0 && z % 5 == 0) put(x, 7, z, LIGHT);
            } else {
                boolean end = z <= -541, lancet = !end && (z == -531 || z == -532 || z == -537 || z == -538);
                int wtop = end ? 17 - (a == 0 ? 0 : a == 1 ? 1 : 3) : 15;
                for (int y = -2; y <= (end ? ridge : 18); y++) {
                    int s = y == 18 ? (a == 5 || z == -542 ? BAND : TRIM) : (y == 1 || y == 2) && (a == 5 || z == -542) ? DARK : WALL;
                    if (end && a <= 2 && y >= 5 && y <= wtop) s = z == -541 ? glaze(x - AX + 2, 5, y, 5, wtop, 13, 0, false) : -1;
                    else if (end && a <= 3 && y >= 4 && (a == 3 && y <= 14 || y == wtop + 1 || y == 4)) s = TRIM;
                    else if (lancet && y >= 6 && y <= wtop) s = a == 4 ? (y == wtop ? c(TRACERY, 1, z % 2 == 0 ? 1 : 2) : c((y - 6) % 6 == 5 ? IVORY : CRIMSON, 1)) : -1;
                    else if (!end && y >= 5 && y <= wtop + 1 && (lancet || z == -530 || z == -533 || z == -536 || z == -539)) s = TRIM;
                    if (s >= 0) put(x, y, z, s);
                }
                if (end) {
                    put(x, ridge + 1, z, a == 0 ? TRIM : c(STAIR, x < AX ? E : W));
                    if (a == 0 && z == -542) cross(x, ridge + 2, z, 0);
                    return;
                }
            }
            for (int y = Math.max(19, ridge - 1); y < ridge; y++) put(x, y, z, SLATE);
            put(x, ridge, z, a == 0 ? SLATE : c(SLATE_STAIR, x < AX ? E : W));
            return;
        }
        double tc = (b + 0.5) * BAY, cx = AX + CHAPEL_AT * Math.cos(tc), cz = HZ - CHAPEL_AT * Math.sin(tc), d = Math.hypot(x - cx, z - cz);
        // five flat faces round its end (a half octagon), each measured from its own middle; behind them it is round and stands in the ambulatory's wall
        double wx = x - cx, wz = z - cz;
        double[] g = chapelGauge(wx, wz, tc);
        double dp = g[0], al = Math.abs(g[1]);
        boolean faced = g[2] > 0, angle = faced && al > dp * 0.4142 - 0.5; // on the angle between two faces
        axis = Math.abs(wx) > Math.abs(wz) ? 1 : 0;
        out = Math.abs(wx) > Math.abs(wz) ? (wx > 0 ? E : W) : (wz > 0 ? S : N);
        if (dp > CHAPEL_R || onLine && r > 30) {
            if (!(onLine && r > 30) && angle && dp <= 9.4) { // a slim buttress on every angle: two weathered set-offs, dying into the wall under the parapet's string
                int top = dp <= 8.5 ? 15 : 5; // the outer set-off is a low spur: the window's face stays wider than the buttress is deep
                for (int y = -2; y <= top; y++) put(x, y, z, y == 1 || y == 2 ? DARK : WALL);
                put(x, top + 1, z, c(WEATHER, (out + 2) % 4));
            } else if (r <= 36.5) outerButtress(x, z, r, onLine, off, in);
            return;
        }
        put(x, 1, z, WALL);
        boolean inner = dp <= 6.5;
        if (dp <= 5.5) {
            put(x, 2, z, c(FLOOR, dp > 4.5 ? 2 : (x + z) & 1));
            for (int y = 10 + (int) Math.floor(Math.max(0, arc(d, 5.5, 7))) + 1; y <= 18; y++) put(x, y, z, WALL);
            if (d < 0.8) put(x, 7, z, LIGHT);
        } else {
            // a window of three lights under tracery in each face; over the string a pierced parapet, a pinnacle on each angle
            boolean light = al < 1.5, jamb = al < 2.5;
            int wtop = al < 0.5 ? 16 : 15, li = (int) Math.round(g[1]) + 1;
            for (int y = -2; y <= 18; y++) {
                int s = y == 18 ? (inner ? TRIM : BAND) : (y == 1 || y == 2) && !inner ? DARK : WALL;
                if (light && y >= 5 && y <= wtop) s = inner ? glaze(li, 3, y, 5, wtop, 13, axis, false) : -1;
                else if (jamb && y >= 4 && y <= wtop + 1) s = TRIM;
                if (s >= 0) put(x, y, z, s);
            }
            if (!inner && faced) {
                if (!angle) put(x, 19, z, c(RAILING, axis));
                else {
                    put(x, 19, z, TRIM);
                    if (dp > 7 || al > dp * 0.4142) {
                        put(x, 20, z, PINNACLE);
                        put(x, 21, z, c(PINNACLE, 0, 1));
                    }
                }
            }
        }
        // its roof behind the parapet: hipped, one plane to each face from the eaves up to a point against the ambulatory's wall
        if (inner) {
            double ax = AX + 27 * Math.cos(tc) - cx, az = HZ - 27 * Math.sin(tc) - cz, px = wx - ax, pz = wz - az, t = 1;
            if (Math.hypot(px, pz) < 0.3) t = 0;
            else for (double k = 1; k < 40; k += 0.02) // how far out from the point toward the eaves this is
                if (chapelGauge(ax + px * k, az + pz * k, tc)[0] > 6.5) {
                    t = 1 / k;
                    break;
                }
            int hh = (int) Math.round(7.5 * (1 - t) * 2), top = 19 + hh / 2;
            for (int y = 19; y < top; y++) put(x, y, z, SLATE);
            put(x, top, z, hh % 2 == 0 ? c(SLATE_SLAB, 0) : SLATE);
        }
    }

    /** A round chapel's measure at (wx, wz) from its middle, tc its own axis: the distance out square to the nearest of its five faces (or from the middle, behind them), the distance along that face from its middle, and whether a face is meant (1) at all. */
    private static double[] chapelGauge(double wx, double wz, double tc) {
        double d = Math.hypot(wx, wz), ang = Math.atan2(-wz, wx) - tc;
        while (ang > Math.PI) ang -= 2 * Math.PI;
        while (ang < -Math.PI) ang += 2 * Math.PI;
        boolean faced = Math.abs(ang) <= Math.PI * 5 / 8;
        double wn = Math.max(-2, Math.min(2, Math.round(ang / (Math.PI / 4)))) * (Math.PI / 4);
        return new double[] {faced ? d * Math.cos(ang - wn) : d, faced ? d * Math.sin(ang - wn) : 9, faced ? 1 : 0};
    }

    /** The buttress between two chapels on a pier line: out to 36 from the centre, set off twice, a pier with a pinnacle within. */
    private void outerButtress(int x, int z, double r, boolean onLine, double off, int in) {
        if (!onLine || r < 28.4) return;
        int top = r > 35 ? 10 : r > 33.4 ? 22 : 33;
        for (int y = -2; y <= top; y++) put(x, y, z, y == 1 || y == 2 ? DARK : y == 27 ? BAND : y == top && top == 33 ? TRIM : WALL);
        boolean core = top == 33 && off < 0.6 && r > 30.2 && r < 31.4;
        if (!core) {
            put(x, top + 1, z, c(WEATHER, in));
            return;
        }
        put(x, 34, z, TRIM);
        put(x, 35, z, BAND);
        put(x, 36, z, PINNACLE);
        put(x, 37, z, c(PINNACLE, 0, 1));
    }

    /** A small buttress on the Chapel of the First Light's side or corner. */
    private void axialButtress(int x, int z, int a) {
        int top = a == 7 ? 9 : 16;
        for (int y = -2; y <= top; y++) put(x, y, z, y == 1 || y == 2 ? DARK : WALL);
        put(x, top + 1, z, c(WEATHER, z == -543 ? S : x < AX ? E : W));
    }

    /** The flyers on the pier line at angle th: from the outer buttress to the ambulatory's pier, and from that to the clerestory. */
    private void radialFlyers(double th) {
        double cos = Math.cos(th), sin = Math.sin(th);
        int in = Math.abs(cos) > sin ? (cos > 0 ? W : E) : S, lx = Integer.MIN_VALUE, lz = 0;
        for (double r = 15; r <= 30.4; r += 0.25) {
            int x = (int) Math.round(AX + r * cos), z = (int) Math.round(HZ - r * sin);
            if (x == lx && z == lz) continue;
            lx = x;
            lz = z;
            if (r < 15.6) { // the strip it lands on
                for (int y = 37; y <= 59; y++) put(x, y, z, y == 50 || y == 59 ? TRIM : WALL);
                continue;
            }
            boolean upper = r < 25;
            if (r >= 24.6 && r <= 28.4) continue; // the pier between
            double t = upper ? (r - 15) / 9.6 : (r - 28.4) / 2.0;
            int top = upper ? 50 - (int) Math.round(t * 8) : 40 - (int) Math.round(t * 6);
            int under = upper ? (int) Math.floor(47 - 14 * (1 - Math.sqrt(Math.max(0, 1 - t * t * 0.9)))) : top - 2;
            for (int y = Math.min(under, top - 1); y < top; y++) put(x, y, z, TRIM);
            put(x, top, z, c(STAIR, in));
        }
    }

    // ------------------------------------------------------------------------------------------------ the south front

    /** The front's frame: u north from the towers' south face, v east from the axis. */
    private static final Frame FRONT = new Frame(AX, -327, 0, -1);

    /**
     * Between the towers: the front wall four thick and set two back from them, the great portal in four orders with a
     * shaft in each jamb, its doors either side of a trumeau under a lintel and the sigil in the tympanum, a gablet
     * before it on two pilasters; the gallery of niches, the rose in a pointed recess, and the gable with its oculus and
     * cross; behind it the nave's first stretch under the same vault and roof.
     */
    private void front() {
        Frame f = FRONT;
        for (int u = 0; u <= 24; u++)
            for (int v = -11; v <= 11; v++) {
                int a = Math.abs(v), mid = f.dir(v > 0 ? 3 : 1);
                p(f, u, v, 1, WALL);
                if (u <= 1) { // the porch before the wall
                    p(f, u, v, 2, a <= 7 ? DARK : TRIM);
                    if (u == 1) portalGable(f, u, v, 9, 29, mid);
                    continue;
                }
                p(f, u, v, 2, c(FLOOR, u <= 5 ? 1 : floorKind(Math.floorMod(u + 4, 10), a)));
                if (u <= 5) {
                    frontWall(f, u, v, u - 2, mid);
                    if (u >= 4) roofColumn(f, u, v, true);
                    continue;
                }
                // within: the vault on to the wall, a rib every nine
                double ha = 44 + arc(a, 11.5, 14);
                int cy = (int) Math.floor(ha) + 1;
                for (int y = cy; y <= 59; y++) p(f, u, v, y, y == cy && (u - 6) % 9 == 0 ? RIB : WALL);
                if (a == 0) p(f, u, v, cy - 1, RIB);
                if (a == 5 && u <= 9) for (int y = 3; y <= 11; y++) p(f, u, v, y, c(DOOR, f.axisU(), (y - 3) % 3 == 1 ? 1 : 0)); // the great doors stand open against the wall
                if ((a == 0 || a == 7) && u % 5 == 0) p(f, u, v, 8, LIGHT);
                if (a % 8 == 0 && u % 6 == 0) p(f, u, v, 62, LIGHT);
                roofColumn(f, u, v, true);
            }
    }

    /** One column of the front wall, k its skin from the face (0) inward (3, the doors' plane). */
    private void frontWall(Frame f, int u, int v, int k, int mid) {
        int a = Math.abs(v), axis = f.axisV(), gy = 63 + (int) ((14 - a) * 1.3);
        double hs = 7.5 - k;
        int crown = k == 3 ? 21 : 24 - k, ptop = a < hs ? 12 + (int) arc(a, hs, crown - 12) : -99, rtop = a < 10.5 ? 48 + (int) arc(a, 10.5, 11) : -99;
        for (int y = -2; y <= (k <= 1 ? gy : 61); y++) {
            int s = y == 1 || y == 2 ? (k == 0 && a > 7 ? DARK : y == 2 ? c(FLOOR, 1) : WALL) : WALL;
            double rose = Math.hypot(v, y - 47), eye = Math.hypot(v, y - 70);
            if (y >= 3 && y <= ptop) {
                if (k < 3) s = a == (int) hs && y <= 12 ? (y == 3 || y == 12 ? TRIM : POST)
                        : y > 12 ? archPiece(a, y, ptop, Math.max(12, a + 1 < hs ? 12 + (int) arc(a + 1, hs, crown - 12) : 12), (mid + 2) % 4) : -1;
else s = y <= 11 ? (a == 0 ? c(PIER, y == 3 ? 0 : y == 11 ? 2 : 1) : -1) : tympanum(a, y - 12, true);
            } else if (k == 0 && a == 0 && y == 27) s = BOSS; // the one carving in the gable's field
            else if (y == 30 || y == 37 || y == 61) s = k == 0 ? BAND : WALL;
            else if (k == 0 && y >= 31 && y <= 36) s = a <= 1 ? TRIM : a % 2 == 1 ? (y == 36 ? TRIM : POST) : -1; // the gallery of niches
            else if (k == 0 && y >= 62 && y <= 66 && a <= 9) s = a % 2 == 1 ? (y == 66 ? TRIM : POST) : -1; // the gable's own arcade
            else if (y >= 38 && y <= rtop) { // the rose in its recess
                if (k == 0) s = -1;
                else if (rose <= 9.6) s = k == 1 ? roseCell(v, y - 47, 8.5, axis, f.flipV()) : rose <= 8.5 ? -1 : WALL;
                else if (k == 1 && y > 52 && a <= 2) s = c(TRACERY, axis, 3);
            } else if (y >= 38 && y == rtop + 1 && k == 0) s = TRIM;
            else if (y > 61 && eye <= 2.6) s = k == 0 ? (eye > 1.6 ? TRIM : -1) : roseCell(v, y - 70, 1.6, axis, f.flipV());
            if (s >= 0) p(f, u, v, y, s);
        }
        if (k > 1) return;
        p(f, u, v, gy + 1, a == 0 ? TRIM : c(STAIR, mid));
        if (a == 0 && k == 0) { // the cross on the point, to be read from the forecourt: a stepped foot, a shaft seven high, arms two out, gilt on top
            p(f, u, v, gy + 2, TRIM);
            p(f, u, v, gy + 3, BAND);
            for (int y = gy + 4; y <= gy + 10; y++) p(f, u, v, y, TRIM);
            p(f, u, v, gy + 11, FINIAL);
        }
        if (a == 1 && k == 0) p(f, u, v, 81, TRIM);
        if ((a == 1 || a == 2) && k == 0) p(f, u, v, 89, TRIM);
    }

    /**
     * A portal's carved tympanum at a from its middle, row r over the lintel (0): a frieze of leaves, a dark shadowed
     * band, standing figures in relief either side of the faith's sign ({@code great}) or a rosette, leaves again.
     */
    private static int tympanum(int a, int r, boolean great) {
        if (r == 0) return TRIM;
        if (r == 1 || r == 6) return c(PIER, 2);
        if (r == 2) return DARK;
        if (r > 6) return BAND;
        if (a == 0 && r == 4) return great ? SIGIL : BOSS;
        if (a <= 1) return BAND;
        return a % 2 == 0 ? c(PIER, r == 5 ? 2 : 1) : TRIM;
    }

    /** The world's x of a tower's own p (0..24 from its west face). */
    private static int towerX(int side) {
        return side < 0 ? 24 : 72;
    }

    /**
     * A tower of the front (side -1 west, 1 east), 25 square with walls three thick: the portal stage with a side portal
     * of three orders under a gablet, the gallery of niches, the stage of the paired lancets, the belfry with two tall
     * louvred openings in every face; buttresses three wide on the two outer corners and beside the great portal, set
     * off at every stage under a pinnacle; arches within to the aisle and to the nave. Floors at 31 and 62, a ladder up.
     */
    private void tower(int side) {
        int x0 = towerX(side), inner = side < 0 ? 3 : 2; // faces: 0 south, 1 north, 2 west, 3 east
        for (int pp = -3; pp <= 27; pp++)
            for (int q = -3; q <= 24; q++) {
                int x = x0 + pp, z = -327 - q, ep = Math.min(pp, 24 - pp), eq = Math.min(q, 24 - q), e = Math.min(ep, eq);
                if (e < 0) {
                    towerButtress(x, z, pp, q, side);
                    if (q == -1) portalGable(FRONT, -1, x - AX, 6, 26, pp < 12 ? E : W, x0 + 12 - AX); // the side portal's gable a block before the face
                    continue;
                }
                if (e >= 3) { // within
                    put(x, 1, z, WALL);
                    put(x, 2, z, c(FLOOR, e == 3 ? 2 : (pp + q) & 1));
                    if ((pp == 9 || pp == 15) && q <= 5) for (int y = 3; y <= 10; y++) put(x, y, z, c(DOOR, 1, (y - 3) % 3 == 1 ? 1 : 0)); // the door's two leaves stand open
                    boolean hole = pp == 4 && q == 4;
                    for (int y : new int[] {31, 62, 88}) put(x, y, z, hole ? c(LADDER, E) : y == 88 ? TRIM : c(BEAM, (pp % 4 == 0) ? 1 : 0));
                    if (hole) for (int y = 3; y <= 88; y++) put(x, y, z, c(LADDER, E));
                    if (pp % 6 == 0 && q % 6 == 0) for (int y : new int[] {8, 20, 36, 50, 67, 80}) put(x, y, z, LIGHT);
                    continue;
                }
                boolean corner = ep < 3 && eq < 3;
                int k = corner ? -1 : eq < ep ? (q < 12 ? 0 : 1) : (pp < 12 ? 2 : 3), t = k < 2 ? pp : q, axis = k < 2 ? 0 : 1;
                boolean outside = k == 0 || k == (side < 0 ? 2 : 3); // the faces to the forecourt and to the side: the others stand against the church below the roofs
                for (int y = -2; y <= 88; y++) {
                    int s = y == 30 || y == 37 || y == 61 || y == 88 ? (e == 0 ? BAND : WALL) : (y == 1 || y == 2) && e == 0 && (outside || corner) ? DARK
                            : corner && e == 0 && (y % 4 < 2) ? TRIM : WALL;
                    if (!corner) {
                        int o = towerOpening(k, t, e, y, axis, side, outside, k == inner);
                        if (o == -1) continue;
                        if (o > 0) s = o;
                    }
                    put(x, y, z, s);
                }
                // the parapet: a turret on each corner, a balustrade between
                if (corner) {
                    boolean core = ep == 1 && eq == 1;
                    for (int y = 89; y <= 94; y++) put(x, y, z, y == 93 ? BAND : y == 94 ? TRIM : core || y % 2 == 1 ? WALL : TRIM);
                    int tin = ep == 1 ? (eq == 0 ? (q < 12 ? N : S) : (q < 12 ? S : N)) : ep == 0 ? (pp < 12 ? E : W) : (pp < 12 ? W : E);
                    put(x, 95, z, core ? TRIM : c(STAIR, tin));
                    if (core) {
                        for (int y = 96; y <= 99; y++) put(x, y, z, y == 97 ? BAND : TRIM);
                        put(x, 100, z, BAND);
                        put(x, 101, z, PINNACLE);
                        put(x, 102, z, c(PINNACLE, 0, 1));
                    }
                } else if (e == 0) {
                    put(x, 89, z, t % 6 == 0 ? TRIM : POST);
                    put(x, 90, z, t % 6 == 0 ? TRIM : SLAB);
                }
            }
    }

    /**
     * What a tower's wall has at t along face k, skin e from outside, at y: -1 an opening (nothing built), 0 the wall
     * itself, else the block that stands there.
     */
    private int towerOpening(int k, int t, int e, int y, int axis, int side, boolean outside, boolean inner) {
        int tau = Math.abs(t - 12);
        if (y <= 29) {
            if (k == 0) { // the side portal
                double hs = 4.5 - e; // three orders, the innermost the pointed doorway itself
                int rise = e == 2 ? 6 : 8 - e, ptop = tau < hs ? 10 + (int) arc(tau, hs, rise) : -99;
                if (y >= 3 && y <= ptop) {
                    if (e < 2 && tau == (int) hs && y <= 10) return y == 3 || y == 10 ? TRIM : POST;
                    return y > 10 ? archPiece(tau, y, ptop, Math.max(10, tau + 1 < hs ? 10 + (int) arc(tau + 1, hs, rise) : 10), t < 12 ? W : E) : -1;
                }
                return e == 0 && tau == 0 && y == 22 ? BOSS : 0; // the one carving in the gable's field
            }
            if (k == 1 || inner) { // an arch to the aisle, and to the nave's first bay
                // the arch to the aisle is as wide as the aisle, so the side door looks into it and not at a wall
                int mid = k == 1 ? (side < 0 ? 17 : 7) : 12, half = k == 1 ? 4 : 3, d = Math.abs(t - mid), top = d <= half ? 17 + (int) arc(d, half + 0.5, 7) : -99;
                return y >= 3 && y <= top ? -1 : y == top + 1 && y > 3 ? TRIM : 0;
            }
            if (tau <= 1 && y >= 8 && y <= 22 - tau) return e == 1 ? glaze(t - 11, 3, y, 8, 22 - tau, 19, axis, false) : -1;
            return tau <= 2 && y >= 7 && y <= 23 - (tau == 2 ? 1 : 0) && (tau == 2 || y == 7 || y == 23 - tau) ? TRIM : 0;
        }
        int d = Math.min(Math.abs(t - 8), Math.abs(t - 16)), i = Math.abs(t - 8) <= 1 ? t - 7 : t - 15;
        if (y >= 31 && y <= 36) return outside && e == 0 && t >= 3 && t <= 21 ? (t % 2 == 1 ? (y == 36 ? TRIM : POST) : -1) : 0;
        if (y >= 38 && y <= 60) {
            if (!outside && y < 62) return 0; // against the nave's wall and roofs
            if (d <= 1 && y >= 40 && y <= 56 - d) return e == 1 ? glaze(i, 3, y, 40, 56 - d, 53, axis, false) : -1;
            if (d <= 2 && y >= 39 && y <= 57 && (d == 2 || y == 39 || y == 57 - d)) return TRIM;
            return e == 0 && y >= 58 && t >= 3 && t <= 21 ? (t % 2 == 1 ? (y == 60 ? TRIM : POST) : -1) : 0;
        }
        if (y >= 63 && y <= 87) { // the belfry
            if (d <= 1 && y >= 65 && y <= 84 - d) return e == 1 ? c(LOUVRE, axis) : -1;
            if (d <= 2 && y >= 64 && y <= 85 && (d == 2 || y == 64 || y == 85 - d)) return TRIM;
            if (e == 0 && (y == 86 && d <= 1 || y == 87 && d == 0)) return TRIM;
        }
        return 0;
    }

    /** A tower's buttresses, in the ring three wide round it: three out below the gallery, two to the belfry's foot, one to its head. */
    private void towerButtress(int x, int z, int pp, int q, int side) {
        boolean south = q < 0 && (pp <= 2 || pp >= 22) && pp >= 0 && pp <= 24, west = pp < 0 && side < 0 && (q <= 2 || q >= 22) && q >= 0,
                east = pp > 24 && side > 0 && (q <= 2 || q >= 22) && q >= 0;
        if (!south && !west && !east) {
            boolean ring = pp >= -1 && pp <= 25 && q >= -1 && q <= 25 && q <= 24;
            if (ring && (q == -1 || pp == -1 && side < 0 || pp == 25 && side > 0)) put(x, 88, z, c(STAIR, q == -1 ? N : pp < 0 ? E : W, 1)); // the parapet's corbel course
            return;
        }
        int j = south ? -q : west ? -pp : pp - 24, along = south ? pp : q, m = along <= 2 ? along : along - 22, top = j == 3 ? 30 : j == 2 ? 61 : 86;
        int back = south ? N : west ? E : W;
        for (int y = -2; y <= top; y++)
            put(x, y, z, y == 1 || y == 2 ? DARK : (y == 30 || y == 37 || y == 61) && j == (y <= 30 ? 3 : y <= 61 ? 2 : 1) ? BAND : m != 1 && y % 4 < 2 ? TRIM : WALL);
        if (m != 1) {
            put(x, top + 1, z, c(WEATHER, back));
            return;
        }
        put(x, top + 1, z, TRIM);
        put(x, top + 2, z, PINNACLE);
        put(x, top + 3, z, c(PINNACLE, 0, 1));
    }

    /** A tower's spire: eight sides of slate from within the parapet to a gilded point 135 over the ground, a louvred gabled light in each main face. */
    private void spire(int side) {
        int cx = towerX(side) + 12, cz = -339;
        for (int dx = -12; dx <= 12; dx++)
            for (int dz = -12; dz <= 12; dz++) {
                double o = oct(dx, dz);
                for (int y = 89; y <= 134; y++) {
                    double r = Math.max(0.4, 10.5 * (1 - (y - 89) / 45.0));
                    if (o <= r && o > r - 1.3) put(cx + dx, y, cz + dz, SLATE);
                }
                if (dx == 0 && dz == 0) put(cx, 135, cz, FINIAL);
                if (dx % 6 == 0 && dz % 6 == 0 && o < 8) put(cx + dx, 90, cz + dz, LIGHT);
                // the lights: a stone front on each main face, a little roof back to the spire
                int ax = Math.abs(dx), az = Math.abs(dz), w = Math.min(ax, az), d = Math.max(ax, az);
                if (w > 1 || d < 7 || d > 10) continue;
                int axis = ax > az ? 1 : 0, face = ax > az ? (dx > 0 ? W : E) : (dz > 0 ? N : S);
                for (int y = 91; y <= 97; y++) {
                    double r = 10.5 * (1 - (y - 89) / 45.0);
                    if (d <= r) continue;
                    if (d == 10) put(cx + dx, y, cz + dz, y <= 95 ? (w == 1 || y == 91 || y == 95 ? TRIM : c(LOUVRE, axis)) : y == 96 && w == 0 ? TRIM : y == 96 ? c(STAIR, ax > az ? (dz > 0 ? N : S) : (dx > 0 ? W : E)) : w == 0 ? c(SLAB, 0) : AIR);
                    else if (y == 95 + (w == 0 ? 1 : 0)) put(cx + dx, y, cz + dz, w == 0 ? SLATE : c(SLATE_STAIR, ax > az ? (dz > 0 ? N : S) : (dx > 0 ? W : E)));
                }
            }
    }

    /** The podium before the front, two blocks up under the towers' buttresses, and three broad steps of black stone down from it on three sides. */
    private void steps() {
        for (int x = 18; x <= 102; x++)
            for (int z = -326; z <= -318; z++) {
                int dz = z + 322, dx = Math.max(0, Math.max(21 - x, x - 99)), d = Math.max(dz, dx); // steps out from the podium's edge
                boolean tower = x >= 24 && x <= 96 && z <= -324 && (x <= 26 || x >= 46 && x <= 48 || x >= 72 && x <= 74 || x >= 94) || x < 21 && z > -325 && dz > 0 || x > 99 && z > -325 && dz > 0;
                if (x >= 21 && x <= 99 && z <= -324 && tower) continue; // a buttress stands here
                if (d <= 0) {
                    put(x, 1, z, WALL);
                    put(x, 2, z, Math.abs(x - AX) <= 7 ? DARK : TRIM);
                } else if (d <= 2 && dx <= 2 && dz <= 2) {
                    int face = dz >= dx ? N : x < AX ? E : W;
                    if (d == 1) put(x, 1, z, WALL);
                    put(x, 3 - d, z, c(DARK_STAIR, face));
                } else if (d == 3 && dx <= 3 && dz <= 3) put(x, 1, z, c(DARK_SLAB, 0));
            }
    }

    // ------------------------------------------------------------------------------------------------ below

    /**
     * The crypt under choir and crossing: three aisles on low piers under groin vaults, eight below the church's ground,
     * a flight down to it from each choir aisle through the arcade's second bay, railed above, and in its south wall the
     * grilled blind arch that the catacombs will open behind.
     */
    private void crypt() {
        for (int x = 48; x <= 72; x++)
            for (int z = HZ - 1; z <= -441; z++) {
                boolean wall = x == 48 || x == 72 || z == HZ - 1 || z == -441;
                int dx = Math.abs(Math.floorMod(x - 49, 8) - 3), dz = Math.floorMod(z + 446, 6) - 3;
                boolean pier = (x == 56 || x == 64) && dz == -3;
                put(x, -8, z, wall ? WALL : (x + z) % 2 == 0 ? TRIM : DARK);
                if (wall || pier) {
                    for (int y = -7; y <= 0; y++) put(x, y, z, pier && y <= -4 ? c(PIER, y == -7 ? 0 : y == -4 ? 2 : 1) : WALL);
                    continue;
                }
                double ha = x == 56 || x == 64 ? 0 : -4 + arc(dx, 3.5, 4.4), hb = dz == -3 ? 0 : -4 + arc(Math.abs(dz), 3, 4.4);
                int cy = (int) Math.floor(Math.max(ha, hb)) + 1;
                for (int y = -7; y < cy; y++) put(x, y, z, AIR);
                for (int y = cy; y <= 0; y++) put(x, y, z, y == cy && (dz == -3 || x == 56 || x == 64) ? RIB : WALL);
                if (x % 4 == 0 && z % 4 == 0) put(x, -5, z, LIGHT);
            }
        for (int x = 59; x <= 61; x++) { // the blind arch
            for (int y = -7; y <= -5 + (x == 60 ? 1 : 0); y++) put(x, y, -441, c(RAILING, 0));
            put(x, -4 + (x == 60 ? 1 : 0), -441, TRIM);
        }
        for (int side = -1; side <= 1; side += 2) // the flights
            for (int i = 0; i <= 10; i++) {
                int x = AX + side * (22 - i), y = 2 - i;
                for (int z = -484; z <= -481; z++) {
                    boolean flank = z == -484 || z == -481;
                    if (i == 10) { // the door through the crypt's wall
                        if (!flank) for (int yy = -7; yy <= -5; yy++) put(x, yy, z, AIR);
                        if (!flank) put(x, 3, z, c(RAILING, 1));
                        continue;
                    }
                    if (flank) {
                        for (int yy = y - 1; yy <= 1; yy++) put(x, yy, z, WALL);
                        put(x, 3, z, c(RAILING, 0));
                        continue;
                    }
                    put(x, y - 1, z, WALL);
                    put(x, y, z, c(DARK_STAIR, side < 0 ? W : E));
                    for (int yy = y + 1; yy <= 2; yy++) put(x, yy, z, AIR);
                    if (i == 9) for (int yy = y + 1; yy <= -4; yy++) put(x, yy, z, AIR);
                }
            }
    }

    /**
     * The perron before the east portal: a platform out from the landing on the terrace wall, and from it a flight of
     * twelve steps down along the wall to either side, to the lower graveyard ten below; a balustrade on the open side.
     */
    private void perron() {
        for (int z = CZ - 17; z <= CZ + 17; z++) {
            int a = Math.abs(z - CZ), i = a - 6, top = i < 0 ? 2 : 2 - i; // the platform, then the steps
            if (i > 11) continue;
            for (int x = 122; x <= 126; x++) {
                if (x == 122 && a > 3) continue; // the landing's own parapet stands
                for (int y = -12; y < top; y++) put(x, y, z, WALL);
                if (x == 126) { // the open side: the wall carried a course over the tread, a post and rail on it
                    boolean newel = a == 6 || a == 17 || a == 0; // black kerb and iron rail, so the flights read against the pale wall
                    put(x, top, z, DARK);
                    put(x, top + 1, z, newel ? TRIM : c(RAILING, 1));
                    if (newel) put(x, top + 2, z, c(SLAB, 0));
                    if (i >= 0 && top - 1 >= -12) put(x, top - 1, z, DARK);
                    continue;
                }
                put(x, top, z, i < 0 ? (x == 122 ? DARK : (x + z) % 2 == 0 ? TRIM : DARK) : c(DARK_STAIR, z > CZ ? N : S));
                for (int y = top + 1; y <= 5; y++) put(x, y, z, AIR); // the gap in the landing's parapet, the way down clear of the wall's batter
            }
        }
    }

    /** The terrace wall along the churchyard's fall (x 121), ten high, of the Cathedral's stone: battered at its foot, a buttress every tenth block, a band under its coping, a railing on it and a spout in each bay. */
    private void terrace() {
        for (int z = -545; z <= -350; z++) {
            if (z >= CZ - 22 && z <= CZ + 22) continue; // the east gable's landing stands here
            boolean butt = Math.floorMod(z, 10) <= 1;
            for (int y = -12; y <= 1; y++) put(121, y, z, y == 0 ? BAND : y == 1 ? TRIM : WALL);
            put(121, 2, z, butt ? TRIM : c(RAILING, 1)); // the churchyard's edge: an iron railing between the buttresses' capped heads
            if (butt) put(121, 3, z, SLAB);
            if (Math.floorMod(z, 10) == 6) put(122, -1, z, c(GARGOYLE, E)); // a drain spout in each bay
            for (int y = -12; y <= (butt ? -1 : -6); y++) put(122, y, z, WALL);
            put(122, butt ? 0 : -5, z, c(STAIR, W));
            if (butt) {
                for (int y = -12; y <= -6; y++) put(123, y, z, WALL);
                put(123, -5, z, c(STAIR, W));
            }
        }
    }
}
