package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Arena's house as pure geometry (docs/capital-plan.md, "Arena: bygget"): every block as a plan position, a height
 * over the plot's ground block and a material code. No game types, so it is run and drawn outside the game;
 * {@link CapitalArena} turns the codes into blocks, {@link CapitalArenaGrounds} lays what lies round the house.
 * <p>
 * A round amphitheatre round the corner between cells at plan (-425, 245): the sand r < 24, the podium wall to r 26.5,
 * eight tiers two deep and one high to r 42.5 with an oak bench along each one's front, the outer wall of three storeys
 * of arches to r 44.5 ({@link CapitalArenaFacade}, a quarter turned four times). Everything round is cut of curve stones
 * ({@link CapitalCurve}): a block cut by one upright plane, so no curve steps. Inside the wall the two ambulatories with
 * four stairs between them; three vomitoria up to the second tier; the fighters' gates north and south with their rooms
 * under the stands; the royal box on the west axis under its canopy; the triumphal main gate east toward the forecourt.
 */
final class CapitalArenaShape {
    interface Out {
        void put(int x, int y, int z, int code);
    }

    record Piece(String name, int x0, int z0, int x1, int z1, Consumer<CapitalArenaShape> build) {}

    /** A piece of the furniture where it is set: what (without "castle_"), the cell, the way its front looks, its part, what holds it. */
    record Spot(String what, int x, int y, int z, int facing, int part, int hold) {}

    /** What holds a piece: the floor under it, the wall behind it, what is over it, or nothing the tests ask for. */
    static final int STANDS = 0, LEANS = 1, HUNG = 2, FREE = 3;

    // materials; a code is material | a << 8 | ...; a curve stone CURVE | facing << 8 | angle << 10 | fill << 14 | profile << 18 | dressed << 20
    static final int AIR = 0, TRAV = 1, DRESSED = 2, SLAB = 3, STAIR = 4, ARCH = 5, CURVE = 6, BENCH = 7, SAND = 8, PAVE = 9, FLAG = 10, COBBLE = 11,
            COARSE = 12, LOG = 13, LEAF = 14, FURN = 15;
    /** Facings: 0 north, 1 east, 2 south, 3 west. */
    static final int N = 0, E = 1, S = 2, W = 3;
    static final int[][] DIR = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    /** An arch stone's kind (b of ARCH): the four-wide arch's springer and the stone over it, its crown, the two-wide arch's stone. */
    static final int SPRINGER = 0, HAUNCH = 1, CROWN = 2, SMALL = 3;
    /** The furniture (a FURN code is FURN | index << 8 | facing << 16 | part << 18): the wall's sliced stones first (index = their number), then the rest. */
    static final String[] F_SET = furniture();

    private static String[] furniture() {
        String[] own = {"arena_canopy", "arena_canopy_post", "arena_throne", "arena_royal_chair", "arena_royal_drape", "arena_box_rail", "arena_gate_a", "arena_gate_b",
                "arena_herald_stand", "arena_tally", "arena_tally_b", "arena_mast", "arena_banner", "arena_bet_counter", "arena_odds_board", "arena_booth_roof",
                "arena_booth_post", "arena_food_counter", "arena_notice", "arena_brazier", "arena_lantern", "arena_wall_lantern", "arena_bench", "arena_cot", "arena_rake",
                "arena_sand_cart", "arena_lance_rack", "arena_shields",
                "melee_weapon_rack", "melee_armour_stand", "melee_grindstone", "melee_arms_chest", "melee_surgeon_table", "melee_bandage_shelf", "melee_water_barrel",
                "melee_pell", "melee_stool", "street_lamp_post", "street_bench", "street_barrels", "street_crates", "street_trough"};
        String[] all = new String[CapitalArenaFacade.PIECES + own.length];
        for (int i = 0; i < CapitalArenaFacade.PIECES; i++) all[i] = "arena_facade_" + i;
        System.arraycopy(own, 0, all, CapitalArenaFacade.PIECES, own.length);
        return all;
    }

    /** The middle: the corner between cells at plan (CX, CZ); radii are to a cell's middle. */
    static final int CX = -425, CZ = 245;
    static final double SAND_R = 24, POD_R = 26.5, AMB_R = 38.5, WALL_IN = 42.5, WALL_OUT = 44.5;
    /** Heights: the podium's top, the upper ambulatory's floor, the top tier's top. */
    static final int POD = 5, UP = 7, TOPTIER = 13;
    /** The royal box: x from its back wall's inner face to its front, z between its side walls. */
    static final int BX0 = -462, BX1 = -450, BZ0 = 239, BZ1 = 250;
    /** The main gate's block (x, z) and its passage. */
    static final int GX0 = -383, GX1 = -376, GZ0 = 237, GZ1 = 252;
    /** The fighters' passages (x) and the rooms under the stands beside them: x of west and east rooms, z of north and south ones. */
    static final int PX0 = -427, PX1 = -424, RW0 = -437, RW1 = -429, RE0 = -422, RE1 = -414, RN0 = 210, RN1 = 217, RS0 = 272, RS1 = 279;

    static double rc(int x, int z) {
        return Math.hypot(x + 0.5 - CX, z + 0.5 - CZ);
    }

    static double th(int x, int z) {
        return Math.atan2(z + 0.5 - CZ, x + 0.5 - CX);
    }

    /** The front of tier k (1..8; 9: the wall's inner face). */
    static double tierR(int k) {
        return POD_R + 2 * (k - 1);
    }

    /** The tier a radius lies on (0: in front of the first). */
    static int tier(double r) {
        return r < POD_R ? 0 : Math.min(8, (int) Math.floor((r - POD_R) / 2) + 1);
    }

    static int c(int mat, int a) {
        return mat | a << 8;
    }

    static int c(int mat, int a, int b) {
        return mat | a << 8 | b << 12;
    }

    static int furn(String id, int facing, int part) {
        for (int i = 0; i < F_SET.length; i++) if (F_SET[i].equals(id)) return FURN | i << 8 | facing << 16 | part << 18;
        throw new IllegalArgumentException("no such piece: " + id);
    }

    static int curveCode(int q, int a, int f, int prof, boolean dressed) {
        return CURVE | q << 8 | a << 10 | f << 14 | prof << 18 | (dressed ? 1 : 0) << 20;
    }

    /**
     * The stone at (x, z) of a round face of radius r0: solid inside the disc ({@code inside}) or outside it, of TRAV or
     * DRESSED (with a profile); -1 if the cell holds none of it.
     */
    static int curve(int x, int z, double r0, boolean inside, int mat, int prof) {
        double r = rc(x, z), t = th(x, z);
        int p = mat == DRESSED ? prof : 0;
        int[] q = CapitalCurve.quantize(inside ? t : t + Math.PI, inside ? r0 - r : r - r0, p, false);
        if (q[2] <= 0) return -1;
        if (q[2] >= CapitalCurve.FILLS) return mat;
        return curveCode(q[0], q[1], q[2], p, mat == DRESSED);
    }

    /** A straight face of the pale stone looking {@code th} (radians, 0 east, plan coordinates), its plane s from the cell's middle, with a profile: the mouldings of the arcades on the gates. */
    static int flat(double th, double s, int prof) {
        int[] q = CapitalCurve.quantize(th, s, prof, false);
        return q[2] >= CapitalCurve.FILLS ? DRESSED : curveCode(q[0], q[1], q[2], prof, true);
    }

    static final double EAST = 0, SOUTH = Math.PI / 2, WEST = Math.PI, NORTH = 3 * Math.PI / 2;

    /** The oak bench along tier k's front at (x, z) (its front 0.15 behind the riser); -1 if none. */
    static int bench(int x, int z, int k) {
        double r = rc(x, z), t = th(x, z), s = r - (tierR(k) + 0.15);
        int[] q = CapitalCurve.quantize(t + Math.PI, s, 0, true);
        if (q[2] <= 0 || q[2] >= CapitalCurve.FILLS) return -1; // the band wholly before or behind the cell
        return BENCH | q[0] << 8 | q[1] << 10 | q[2] << 14;
    }

    /** A number in [0, 1) of a place alone, so every run agrees. */
    static double h(int x, int z, int salt) {
        long v = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        v ^= v >>> 29;
        v *= 0xBF58476D1CE4E5B9L;
        v ^= v >>> 32;
        return (v & 0xFFFFFF) / (double) 0x1000000;
    }

    /** Smooth noise in [0, 1): h on a grid of {@code cell}, blended between, for patches with soft ragged edges. */
    static double noise(int x, int z, int cell, int salt) {
        int gx = Math.floorDiv(x, cell), gz = Math.floorDiv(z, cell);
        double fx = (Math.floorMod(x, cell) + 0.5) / cell, fz = (Math.floorMod(z, cell) + 0.5) / cell;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = h(gx, gz, salt), b = h(gx + 1, gz, salt), c = h(gx, gz + 1, salt), d = h(gx + 1, gz + 1, salt);
        return (a * (1 - fx) + b * fx) * (1 - fz) + (c * (1 - fx) + d * fx) * fz;
    }

    private final Out out;
    private int[] box;
    private int g;
    /** Writes outside the piece's box (lost in the game), and all writes. */
    int astray, writes;
    /** The places this piece set furniture. */
    final List<Spot> spots = new ArrayList<>();

    CapitalArenaShape(Out out) {
        this.out = out;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("arena stands", -470, 200, -380, 289, CapitalArenaShape::stands));
        l.add(new Piece("arena wall", -472, 198, -378, 291, CapitalArenaShape::wall));
        l.add(new Piece("arena passages", -470, 200, -380, 289, CapitalArenaShape::passages));
        l.add(new Piece("arena fighters' gates", -440, 198, -410, 291, CapitalArenaShape::gates));
        l.add(new Piece("arena main gate", -386, 236, -374, 253, CapitalArenaShape::mainGate));
        l.add(new Piece("arena royal box", -466, 236, -448, 253, CapitalArenaShape::royalBox));
        l.add(new Piece("arena rooms", -440, 205, -410, 285, CapitalArenaShape::rooms));
        l.add(new Piece("arena sand", -452, 216, -398, 274, CapitalArenaShape::sand));
        l.add(new Piece("arena lights", -470, 200, -380, 289, CapitalArenaShape::lights));
        return l;
    }

    /** Runs one piece into the sink; y is given over {@code ground}, the plot's ground block. */
    void run(Piece p, int ground) {
        box = new int[] {p.x0(), p.z0(), p.x1(), p.z1()};
        g = ground;
        p.build().accept(this);
    }

    void put(int x, int y, int z, int code) {
        if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) {
            astray++;
            return;
        }
        writes++;
        out.put(x, g + y, z, code);
    }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, int code) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
                for (int y = y0; y <= y1; y++) put(x, y, z, code);
    }

    // ------------------------------------------------------------------------------------------------ furniture

    void set(String what, int x, int y, int z, int facing, int part, int hold) {
        put(x, y, z, furn(what, facing, part));
        spots.add(new Spot(what, x, y, z, facing, part, hold));
    }

    void set(String what, int x, int y, int z, int facing) {
        set(what, x, y, z, facing, 0, STANDS);
    }

    /** A piece of several cells one over the other from y, in the parts given; what hangs is held by its top, what leans by its back. */
    void tall(String what, int x, int y, int z, int facing, int hold, int... parts) {
        for (int i = 0; i < parts.length; i++) set(what, x, y + i, z, facing, parts[i], hold == HUNG ? (i == parts.length - 1 ? HUNG : FREE) : hold == LEANS ? LEANS : i == 0 ? hold : FREE);
    }

    /** A run of n cells from (x, z) toward +x (or +z), its front looking {@code facing}: part 1 at the low end when it looks north or east. */
    void run(String what, int x, int y, int z, int n, int facing, int hold) {
        boolean alongX = facing == N || facing == S, lowFirst = facing == N || facing == E;
        for (int i = 0; i < n; i++)
            set(what, alongX ? x + i : x, y, alongX ? z : z + i, facing, n == 1 ? 0 : i == 0 ? (lowFirst ? 1 : 3) : i == n - 1 ? (lowFirst ? 3 : 1) : 2, hold);
    }

    /** The cell of column c (0 the model's west) of a piece several wide whose column 0 is at (x, z), looking {@code facing}. */
    static int[] col(int x, int z, int facing, int c) {
        int[] d = DIR[(facing + 1) % 4];
        return new int[] {x + d[0] * c, z + d[1] * c};
    }

    /** A piece cut in cells w wide and rows high from its column 0 at (x, z), bottom row at y: cell i = r * w + c is part i % 4 of the i / 4-th of the names. */
    void cells(String[] names, int w, int rows, int x, int y, int z, int facing, int hold) {
        for (int r = 0; r < rows; r++)
            for (int cc = 0; cc < w; cc++) {
                int[] q = col(x, z, facing, cc);
                int i = r * w + cc;
                set(names[i / 4], q[0], y + r, q[1], facing, i % 4, hold);
            }
    }

    /** A lantern hung at y from what is over {@code top - 1}, on its chain. */
    void lantern(int x, int y, int z, int top) {
        int[] parts = new int[top - y];
        java.util.Arrays.fill(parts, 1);
        parts[0] = 0;
        tall("arena_lantern", x, y, z, N, HUNG, parts);
    }

    // ------------------------------------------------------------------------------------------------ the stands

    /** The four stairs between the ambulatories: x of their west cell, the first step's z, the way up. */
    static final int[][] STAIRS = {{-387, 241, N}, {-387, 248, S}, {-465, 241, N}, {-465, 248, S}}; // on the inner side: a way past on the outer

    /** Whether (x, z) is on one of the stairs. */
    static boolean stair(int x, int z) {
        for (int[] s : STAIRS)
            if ((x == s[0] || x == s[0] + 1) && (s[2] == N ? z <= s[1] && z > s[1] - 7 : z >= s[1] && z < s[1] + 7)) return true;
        return false;
    }

    /**
     * The sand, the podium and the tiers with their benches, the mass under them, the two ambulatories: each column by its
     * radius; every face round is of curve stones (the podium's front with a plinth and a cornice in the pale stone).
     */
    private void stands() {
        for (int x = -470; x <= -380; x++)
            for (int z = 200; z <= 289; z++) {
                double r = rc(x, z);
                if (r >= WALL_IN + 0.75) continue; // the wall's own
                put(x, 0, z, r < SAND_R + 0.75 ? c(SAND, sandKind(x, z)) : r >= AMB_R - 0.75 ? c(PAVE, 0) : TRAV);
                for (int y = 1; y <= TOPTIER + 1; y++) {
                    int code = standCode(x, y, z, r);
                    if (code >= 0) put(x, y, z, code);
                }
            }
    }

    /** The sand's kind at (x, z): trampled on the fighters' line gate to gate and in the middle, fresh in patches, raked elsewhere. */
    static int sandKind(int x, int z) {
        double n = noise(x, z, 5, 11), r = rc(x, z);
        if (Math.abs(x + 0.5 - CX) < 2 + 3 * n || r < 6 + 5 * noise(x, z, 4, 12)) return 1;
        return noise(x, z, 7, 13) > 0.66 ? 2 : 0;
    }

    /** What the stands put at (x, y, z), r its radius; -1 for nothing. */
    static int standCode(int x, int y, int z, double r) {
        boolean amb = r >= AMB_R + 0.75; // wholly in an ambulatory's width
        boolean ambEdge = r >= AMB_R - 0.75 && !amb;
        if (y <= POD) { // the podium, the mass under the stands, the ground ambulatory
            if (r < SAND_R - 0.75) return -1;
            if (r < SAND_R + 0.75) return curve(x, z, SAND_R, false, y == 1 || y == POD ? DRESSED : TRAV, y == 1 ? CapitalCurve.PLINTH : y == POD ? CapitalCurve.CORNICE : 0);
            if (amb) return AIR;
            if (ambEdge) return Math.max(AIR, curve(x, z, AMB_R, true, TRAV, 0));
            return y == POD && r < POD_R + 0.8 ? DRESSED : TRAV;
        }
        if (y == TOPTIER + 1) return y - 6 >= 1 && r < WALL_IN ? bench(x, z, 8) : -1;
        double front = tierR(y - 5); // the tier whose top is y
        int bench = y - 6 >= 1 ? bench(x, z, y - 6) : -1;
        int stone;
        if (r < front - 0.75) stone = -1;
        else if (r < front + 0.75) stone = curve(x, z, front, false, TRAV, 0);
        else stone = TRAV;
        boolean hollow = y == 6 || y >= 8 && y <= 11; // the ground ambulatory's top row, the upper ambulatory
        if (hollow && amb) return AIR;
        if (hollow && ambEdge) return Math.max(AIR, curve(x, z, AMB_R, true, TRAV, 0)); // the ambulatory's inner wall
        if (y == UP && r >= AMB_R - 0.75) return DRESSED; // the upper ambulatory's floor
        if (stone >= 0) return stone;
        return bench;
    }

    // ------------------------------------------------------------------------------------------------ the wall

    /**
     * The outer wall: the quarter in {@link CapitalArenaFacade} turned four times (a curve stone's facing and a sliced
     * piece's facing turn with it); behind the top tier and the upper ambulatory's ceiling the wall's inner half is whole
     * stone of the floor it meets. The masts stand on the attic over every second bay.
     */
    private void wall() {
        String cells = CapitalArenaFacade.CELLS;
        for (int k = 0; k + 8 <= cells.length(); k += 8) {
            int v = (int) Long.parseLong(cells.substring(k, k + 8), 16);
            int row = v & 31, i = v >> 5 & 63, j = v >> 11 & 63, kind = v >> 17 & 7, pay = v >>> 20;
            for (int t = 0; t < 4; t++) {
                int a = i, b = j;
                for (int s = 0; s < t; s++) {
                    int n = -b - 1;
                    b = a;
                    a = n;
                }
                int x = CX + a, z = CZ + b;
                if (x >= GX0 && x <= GX1 + 1 && z >= GZ0 && z <= GZ1) continue; // the main gate stands there
                double r = rc(x, z);
                int code;
                if ((row == 12 || row == TOPTIER) && r < WALL_IN + 0.75) code = TRAV; // the inner half meets the tier's stone
                else if (row == UP && r < WALL_IN + 0.75) code = DRESSED;
                else code = switch (kind) {
                    case 0 -> TRAV;
                    case 1 -> DRESSED;
                    case 2, 3 -> curveCode(((pay & 3) + t) % 4, pay >> 2 & 15, pay >> 6 & 15, pay >> 10 & 3, kind == 3);
                    default -> furn("arena_facade_" + (pay >> 2), t, pay & 3);
                };
                if ((code & 255) == FURN) spots.add(new Spot("arena_facade_" + (pay >> 2), x, row, z, t, pay & 3, FREE));
                put(x, row, z, code);
            }
        }
        // masts on the attic over every second bay, the tournament's pennant and the King's in turn, flying the same way round
        for (int k = 0; k < 20; k++) {
            double a = Math.toRadians(k * 18);
            int x = (int) Math.floor(CX + 43.5 * Math.cos(a)), z = (int) Math.floor(CZ + 43.5 * Math.sin(a));
            if (x >= GX0 && x <= GX1 + 1 && z >= GZ0 && z <= GZ1) continue;
            int f = Math.floorMod((int) Math.round((a + Math.PI / 2) / (Math.PI / 2)), 4); // the model's east along the round, clockwise
            tall("arena_mast", x, 21, z, f, STANDS, 0, 1, 1, k % 2 == 0 ? 2 : 3);
        }
    }

    // ------------------------------------------------------------------------------------------------ stairs and vomitoria

    /**
     * The four stairs from the ground ambulatory up to the upper one (two wide, seven steps, a hole in the upper floor over
     * the steps where a head needs it), and the three vomitoria (north, south, east): level passages four wide in y 8 from
     * the upper ambulatory to the second tier, roofed under the sixth tier, then open to the sky between low walls.
     */
    private void passages() {
        for (int[] s : STAIRS) {
            int dz = s[2] == N ? -1 : 1;
            for (int i = 0; i < 7; i++)
                for (int x = s[0]; x <= s[0] + 1; x++) {
                    int z = s[1] + dz * i;
                    fill(x, 1, z, x, i, z, TRAV);
                    put(x, i + 1, z, c(STAIR, s[2], 0));
                    if (i >= 3 && i <= 5) put(x, UP, z, AIR); // headroom over the steps
                }
        }
        vomitorium(N);
        vomitorium(S);
        vomitorium(E);
        // the main gate's way on from the ground ambulatory under the stands to the sand, an open gate in the podium
        for (int x = -401; x <= -384; x++)
            for (int z = 242; z <= 247; z++) {
                double r = rc(x, z);
                if (r < SAND_R - 0.5 || r >= AMB_R + 0.75) continue;
                boolean way = z >= 243 && z <= 246;
                if (way) {
                    put(x, 0, z, c(PAVE, 1));
                    fill(x, 1, z, x, 4, z, AIR);
                } else if (r >= POD_R && r < AMB_R - 0.75) put(x, 1, z, DRESSED); // the foot course
            }
        cells(new String[] {"arena_gate_a", "arena_gate_b"}, 2, 4, -399, 1, 243, S, LEANS);
        cells(new String[] {"arena_gate_a", "arena_gate_b"}, 2, 4, -400, 1, 246, N, LEANS);
    }

    /** A vomitorium on the axis toward {@code side} (north, south or east). */
    private void vomitorium(int side) {
        boolean ns = side != E;
        for (int u = -3; u <= 2; u++) // across: -3 and 2 the side walls, -2..1 the way
            for (int t = 28; t <= 40; t++) { // along: distance out from the middle
                int x = ns ? CX + u : CX + t, z = ns ? (side == N ? CZ - 1 - t : CZ + t) : CZ + u;
                double r = rc(x, z);
                boolean way = u >= -2 && u <= 1;
                if (way && r >= tierR(3) - 0.9 && r < AMB_R + 0.75) fill(x, 8, z, x, r < tierR(6) - 0.75 ? 11 : 10, z, AIR); // the fifth tier's bench with it
                if (!way && r >= tierR(3) - 0.25 && r < tierR(7) - 2) { // a low wall stepping down with the tiers: the tier's own stone, a pale coping half a block over it
                    int top = 5 + tier(r);
                    fill(x, 8, z, x, top, z, TRAV);
                    put(x, top + 1, z, c(SLAB, 0, 0));
                    fill(x, top + 2, z, x, 11, z, AIR);
                }
            }
    }

    // ------------------------------------------------------------------------------------------------ the fighters' gates

    /**
     * The fighters' gates north and south: a passage four wide and four high from the wall's arch through the ground
     * ambulatory and under the stands to the sand, a heavy oak gate standing open in the podium; the rooms beside each
     * passage under the stands (carved out of the mass, flagged); the herald's pulpit over the north gate on the podium,
     * the tournament board over the south one.
     */
    private void gates() {
        for (int side = 0; side < 2; side++) {
            int sz = side == 0 ? -1 : 1;
            for (int t = 18; t <= 44; t++) {
                int z = side == 0 ? CZ - 1 - t : CZ + t;
                for (int x = PX0; x <= PX1; x++) {
                    double r = rc(x, z);
                    if (r < SAND_R - 0.5 || r >= WALL_IN) continue;
                    if (r < AMB_R + 0.75) put(x, 0, z, c(PAVE, 1));
                    fill(x, 1, z, x, 4, z, AIR);
                }
            }
            // the gate leaves in the podium, open against the passage's sides
            int z0 = side == 0 ? 219 : 269;
            cells(new String[] {"arena_gate_a", "arena_gate_b"}, 2, 4, PX0, 1, z0, E, LEANS);
            cells(new String[] {"arena_gate_a", "arena_gate_b"}, 2, 4, PX1, 1, z0 + 1, W, LEANS);
            // the rooms
            int z1 = side == 0 ? RN0 : RS0, z2 = side == 0 ? RN1 : RS1;
            for (int[] xs : new int[][] {{RW0, RW1}, {RE0, RE1}}) {
                for (int x = xs[0]; x <= xs[1]; x++)
                    for (int z = z1; z <= z2; z++) {
                        put(x, 0, z, c(PAVE, 0));
                        fill(x, 1, z, x, 4, z, AIR);
                    }
                for (int x = xs[0] - 1; x <= xs[1] + 1; x++) // a dressed course along the walls' foot
                    for (int z = z1 - 1; z <= z2 + 1; z++)
                        if (x < xs[0] || x > xs[1] || z < z1 || z > z2) put(x, 1, z, DRESSED);
                int door = xs[0] == RW0 ? PX0 - 1 : PX1 + 1, dz = (z1 + z2) / 2;
                fill(door, 1, dz, door, 3, dz + 1, AIR);
                put(door, 0, dz, c(PAVE, 1));
                put(door, 0, dz + 1, c(PAVE, 1));
            }
            // the passage's own foot course
            for (int t = 19; t <= 37; t++) {
                int z = side == 0 ? CZ - 1 - t : CZ + t;
                if (Math.abs(z - (z1 + z2) / 2 - 0.5) < 1.5) continue;
                if (rc(PX0 - 1, z) < POD_R) continue;
                put(PX0 - 1, 1, z, DRESSED);
                put(PX1 + 1, 1, z, DRESSED);
            }
        }
        // the herald's pulpit on the podium over the north gate, the board over the south one
        set("arena_herald_stand", -426, POD + 1, 220, S);
        cells(new String[] {"arena_tally", "arena_tally_b"}, 3, 2, -426, POD + 1, 270, N, STANDS);
    }

    // ------------------------------------------------------------------------------------------------ the main gate

    /**
     * The main gate: a triumphal arch standing out of the wall on the east axis, travertine with pale quoins; the great
     * arch four wide in the middle, a blind arch two wide either side with a lance rack in it, a band, the attic with its
     * pale tablet, a cornice, masts on top; the tournament's banners on its piers, lanterns by the great arch.
     */
    private void mainGate() {
        int fx = GX1 + 1; // the cells in front of the face: pilasters, entablature
        for (int x = GX0; x <= GX1; x++)
            for (int z = GZ0; z <= GZ1; z++) {
                boolean front = x == GX1, end = z == GZ0 || z == GZ1, mid = z >= 243 && z <= 246;
                put(x, 0, z, c(PAVE, mid ? 2 : 0));
                for (int y = 1; y <= 11; y++) {
                    int code = TRAV;
                    if ((front || end) && y == 1) code = DRESSED;                          // the plinth course
                    if (end && x == GX1) code = DRESSED;                                    // quoins
                    if (front && (z == 242 || z == 247) && y <= 8) code = DRESSED;        // the great arch's dressed jambs
                    if (y == 11) code = DRESSED;
                    if (mid && y <= 5) code = AIR;
                    put(x, y, z, code);
                }
                if (mid) {
                    boolean north = z <= 244;
                    put(x, 6, z, z == 243 || z == 246 ? c(ARCH, north ? N : S, SPRINGER) : AIR);
                    put(x, 7, z, c(ARCH, north ? N : S, z == 243 || z == 246 ? HAUNCH : CROWN));
                    put(x, 8, z, front ? DRESSED : TRAV);
                }
            }
        for (int z : new int[] {238, 239, 250, 251}) { // the side arches, a block deep
            boolean north = z == 238 || z == 250;
            fill(GX1, 1, z, GX1, 3, z, AIR);
            put(GX1, 4, z, c(ARCH, north ? N : S, SMALL));
            set("arena_lance_rack", GX1, 1, z, E, 0, STANDS);
            set("arena_lance_rack", GX1, 2, z, E, 1, FREE);
        }
        // the order: pilasters on pedestals either side of the great arch and at the ends, the entablature over them, round the ends too
        for (int z : new int[] {GZ0, 241, 248, GZ1}) {
            put(fx, 1, z, DRESSED);                               // the pedestal
            put(fx, 2, z, flat(EAST, 0, CapitalCurve.PLINTH));    // the base
            for (int y = 3; y <= 7; y++) put(fx, y, z, flat(EAST, 0, CapitalCurve.PLAIN));
            put(fx, 8, z, flat(EAST, -0.25, CapitalCurve.CORNICE)); // the capital
        }
        for (int z = GZ0 + 1; z < GZ1; z++) entablature(fx, z, EAST);
        for (int z : new int[] {GZ0, GZ1}) fill(fx, 9, z, fx, 11, z, DRESSED); // its ends, over the end pilasters, block-square (the plot ends a cell south)
        // the attic, set back, with its framed tablet; its cornice; the masts on it
        for (int x = GX0; x <= GX1 - 1; x++)
            for (int z = 239; z <= 250; z++) {
                fill(x, 12, z, x, 16, z, TRAV);
                put(x, 17, z, DRESSED);
            }
        fill(GX1 - 1, 13, 242, GX1 - 1, 15, 247, DRESSED); // the tablet
        for (int z = 241; z <= 248; z++) {
            put(GX1, 12, z, flat(EAST, -0.5 + 3 / 16.0, CapitalCurve.PLAIN));
            put(GX1, 16, z, flat(EAST, -0.5 + 3 / 16.0, CapitalCurve.PLAIN));
        }
        for (int z : new int[] {241, 248}) for (int y = 13; y <= 15; y++) put(GX1, y, z, flat(EAST, -0.5 + 3 / 16.0, CapitalCurve.PLAIN));
        for (int z = 239; z <= 250; z++) put(GX1, 17, z, flat(EAST, -1 / 16.0, CapitalCurve.CORNICE));
        for (int z : new int[] {239, 250}) tall("arena_banner", GX1, 12, z, E, LEANS, 0, 1, 2, 3);
        int k = 0;
        for (int z : new int[] {239, 242, 247, 250}) tall("arena_mast", GX0 + 3, 18, z, E, STANDS, 0, 1, 1, k++ % 2 == 0 ? 2 : 3);
        for (int z : new int[] {240, 249}) tall("arena_banner", fx, 4, z, E, LEANS, 0, 1, 2, 3);
        for (int z : new int[] {242, 247}) set("arena_wall_lantern", fx, 4, z, E, 0, LEANS);
        lantern(-381, 5, 244, 7);
        lantern(-378, 5, 245, 7);
    }

    /** The gates' entablature in the cell (x, z) before a face looking th: architrave, frieze, cornice in y 9..11. */
    private void entablature(int x, int z, double th) {
        put(x, 9, z, flat(th, 0.25, CapitalCurve.PLAIN));
        put(x, 10, z, flat(th, 0.125, CapitalCurve.PLAIN));
        put(x, 11, z, flat(th, -1 / 16.0, CapitalCurve.CORNICE));
    }

    // ------------------------------------------------------------------------------------------------ the royal box

    /**
     * The royal box on the west axis: a stone floor level with the upper ambulatory over the podium and the first tiers,
     * side walls, a back hall under a roof on pillars with a door to the upper ambulatory, the balustrade along its front,
     * two thrones and the court's chairs under the navy canopy on gilded posts, the King's drapes on its walls and over the
     * podium under it.
     */
    private void royalBox() {
        for (int x = BX0; x <= BX1; x++)
            for (int z = BZ0; z <= BZ1; z++) {
                put(x, 6, z, TRAV);
                put(x, UP, z, DRESSED);
                fill(x, 8, z, x, 13, z, AIR);
            }
        // the side walls: the back hall's of travertine between pale pilasters under a cornice; before it a parapet stepping down with the tiers, a pale coping
        for (int z : new int[] {BZ0 - 1, BZ1 + 1}) {
            double out = z < CZ ? NORTH : SOUTH;
            int oz = z < CZ ? z - 1 : z + 1;
            for (int x = BX0; x <= BX1; x++) {
                if (x <= -457) {
                    boolean pilaster = x == BX0 || x == -457 || x == -460;
                    fill(x, 6, z, x, 11, z, pilaster ? DRESSED : TRAV);
                    put(x, 12, z, DRESSED);
                    int under = standCode(x, 12, oz, rc(x, oz));
                    if (under < 0 || under == AIR) put(x, 12, oz, flat(out, -1 / 16.0, CapitalCurve.CORNICE));
                } else {
                    int top = x <= -455 ? 10 : x <= -453 ? 9 : 8;
                    fill(x, 6, z, x, top - 1, z, TRAV);
                    put(x, top, z, DRESSED);
                    fill(x, top + 1, z, x, 12, z, AIR);
                }
            }
        }
        for (int z = BZ0 - 1; z <= BZ1 + 1; z++) fill(BX0 - 1, 8, z, BX0 - 1, 13, z, z >= 244 && z <= 245 ? AIR : TRAV); // the back wall, its door
        for (int z = 244; z <= 245; z++) {
            fill(BX0 - 1, 11, z, BX0 - 1, 13, z, TRAV);
            fill(BX0 - 2, 8, z, BX0 - 2, 10, z, AIR);
            put(BX0 - 2, UP, z, DRESSED);
        }
        for (int x = BX0; x <= -457; x++) for (int z = BZ0; z <= BZ1; z++) put(x, 12, z, DRESSED); // the back hall's roof
        for (int z = BZ0; z <= BZ1; z++) put(-456, 12, z, c(SLAB, 0, 1));
        for (int z = BZ0; z <= BZ1; z++) put(-456, 13, z, AIR);
        // a small attic over the back hall, the King's drape on its face
        for (int x = BX0; x <= -458; x++)
            for (int z = 241; z <= 248; z++) {
                fill(x, 13, z, x, 15, z, TRAV);
                put(x, 16, z, DRESSED);
            }
        for (int z = 241; z <= 248; z++) put(-457, 16, z, flat(EAST, -1 / 16.0, CapitalCurve.CORNICE));
        for (int z : new int[] {243, 246}) tall("arena_royal_drape", -457, 13, z, E, LEANS, 0, 1, 2);
        for (int z : new int[] {BZ0, 242, 247, BZ1}) fill(-457, 8, z, -457, 11, z, DRESSED); // its pillars
        // the balustrade, the thrones and chairs, the canopy on its posts
        run("arena_box_rail", BX1, 8, BZ0, BZ1 - BZ0 + 1, E, STANDS);
        for (int z : new int[] {244, 245}) set("arena_throne", -452, 8, z, E);
        for (int z : new int[] {242, 243, 246, 247}) set("arena_royal_chair", -452, 8, z, E);
        for (int x : new int[] {-451, -452})
            for (int z : new int[] {241, 248}) tall("arena_canopy_post", x, 8, z, E, STANDS, 0, 1, 1);
        run("arena_canopy", -451, 11, 241, 8, E, FREE);
        run("arena_canopy", -452, 11, 241, 8, W, FREE);
        // the King's drapes: on the side walls, in the back hall, and on the podium under the box
        tall("arena_royal_drape", -456, 8, BZ0, S, LEANS, 0, 1, 2);
        tall("arena_royal_drape", -456, 8, BZ1, N, LEANS, 0, 1, 2);
        for (int z : new int[] {241, 248}) tall("arena_royal_drape", BX0, 8, z, E, LEANS, 0, 1, 2);
        for (int z = 243; z <= 246; z++) tall("arena_royal_drape", BX1 + 1, 2, z, E, LEANS, 0, 1, 2);
        // its lights
        lantern(-459, 11, 242, 12);
        lantern(-459, 11, 247, 12);
        set("arena_wall_lantern", -455, 10, BZ0, S, 0, LEANS);
        set("arena_wall_lantern", -455, 10, BZ1, N, 0, LEANS);
        set("arena_wall_lantern", BX0, 11, 244, E, 0, LEANS); // over the door
        set("arena_wall_lantern", -460, 10, BZ0, S, 0, LEANS);
        set("arena_wall_lantern", -460, 10, BZ1, N, 0, LEANS);
        for (int z : new int[] {242, 247}) set("arena_wall_lantern", -456, 10, z, E, 0, LEANS); // on the back hall's pillars
    }

    // ------------------------------------------------------------------------------------------------ the rooms

    /**
     * The rooms under the stands: the fighters' waiting room (benches, a rack of arms, armour, shields, a banner), the
     * armoury (lance racks, a weapon rack, the grindstone, an arms chest, shields), the healer's room (cots, the surgeon's
     * table, shelves of bandages, a water barrel) and the store (the sand barrow, rakes, barrels, crates, spare shields).
     */
    private void rooms() {
        int y = 1;
        // the waiting room, north-west
        run("arena_bench", -436, y, RN0, 5, S, STANDS);
        run("arena_bench", RW0, y, 212, 4, E, STANDS);
        for (int x : new int[] {-436, -434, -432}) set("arena_shields", x, 3, RN0, S, (x + 436) / 2, LEANS);
        for (int x : new int[] {-435, -434}) tall("melee_weapon_rack", x, y, RN1, N, LEANS, 0, 1);
        tall("melee_armour_stand", -432, y, RN1, N, STANDS, 0, 1);
        tall("arena_banner", -430, y, RN1, N, LEANS, 0, 1, 2, 3);
        set("melee_water_barrel", RW1, y, RN0, S);
        for (int z = 211; z <= 216; z++) set("arena_shields", RW0, 3, z, E, z % 3, LEANS);
        for (int x : new int[] {-435, -434, -433}) set("arena_shields", x, 3, RN1, N, (x + 435) % 3, LEANS);
        for (int z : new int[] {211, 216}) tall("melee_weapon_rack", RW1, y, z, W, LEANS, 0, 1);
        tall("melee_armour_stand", -433, y, RN1, N, STANDS, 0, 1);
        set("melee_arms_chest", -436, y, RN1, N);
        set("melee_arms_chest", -431, y, RN1, N);
        set("melee_grindstone", -431, y, 211, S);
        set("melee_stool", -433, y, 215, W);
        // the armoury, north-east
        for (int x = -421; x <= -416; x++) tall("arena_lance_rack", x, y, RN0, S, STANDS, 0, 1);
        for (int z = 212; z <= 215; z++) tall("melee_weapon_rack", RE1, y, z, W, LEANS, 0, 1);
        set("melee_grindstone", -418, y, 214, S);
        set("melee_arms_chest", -421, y, RN1, N);
        set("melee_arms_chest", -420, y, RN1, N);
        for (int x : new int[] {-418, -417, -416}) set("arena_shields", x, 3, RN1, N, (x + 418) % 3, LEANS);
        tall("melee_armour_stand", -415, y, RN1, N, STANDS, 0, 1);
        for (int x : new int[] {-417, -416}) tall("melee_armour_stand", x, y, RN1, N, STANDS, 0, 1);
        for (int z : new int[] {211, 216}) tall("melee_weapon_rack", RE0, y, z, E, LEANS, 0, 1);
        for (int z : new int[] {211, 212, 215, 216}) set("arena_shields", RE0, 3, z, E, z % 3, LEANS);
        run("arena_bench", -419, y, RN1, 2, N, STANDS);
        for (int z : new int[] {211, 216}) set("melee_arms_chest", RE1, y, z, W);
        // the healer's room, south-west
        for (int x : new int[] {-436, -433, -430}) {
            set("arena_cot", x, y, RS1, N, 0, STANDS);
            set("arena_cot", x + 1, y, RS1, N, 1, STANDS);
        }
        set("melee_surgeon_table", -433, y, 275, N);
        set("melee_stool", -435, y, 275, E);
        for (int z : new int[] {274, 276}) set("melee_bandage_shelf", RW0, 2, z, E, 0, LEANS);
        set("melee_water_barrel", RW0, y, RS0, S);
        set("melee_arms_chest", RW1, y, RS0, S);
        // the store, south-east
        set("arena_sand_cart", -420, y, 274, E);
        for (int x : new int[] {-421, -420, -419}) set("arena_rake", x, y, RS1, N, 0, LEANS);
        set("street_barrels", RE1, y, RS1, W, 0, STANDS);
        set("street_barrels", RE1, y, RS1 - 1, W, 1, STANDS);
        set("street_crates", RE1, y, RS0, W, 0, STANDS);
        set("street_crates", RE1 - 1, y, RS0, S, 2, STANDS);
        for (int z : new int[] {275, 276, 277}) set("arena_shields", RE1, 3, z, W, z % 3, LEANS);
        tall("arena_lance_rack", -416, y, RS1, N, STANDS, 0, 1);
    }

    // ------------------------------------------------------------------------------------------------ the sand

    /** On the podium the braziers round the sand (none in the royal box); on the sand the lance racks by the fighters' gates. */
    private void sand() {
        for (int k = 0; k < 12; k++) {
            double a = Math.toRadians(15 + 30 * k);
            int x = (int) Math.floor(CX + 25.4 * Math.cos(a)), z = (int) Math.floor(CZ + 25.4 * Math.sin(a));
            if (x <= -449 && z >= BZ0 - 1 && z <= BZ1 + 1) continue;
            set("arena_brazier", x, POD + 1, z, N);
        }
        for (int k = 0; k < 12; k++) { // tall braziers on pale pedestals round the sand's rim, so the floor is lit by night (none before the gates)
            if (k % 3 == 0) continue;
            double a = Math.toRadians(30 * k);
            int x = (int) Math.floor(CX + 22.3 * Math.cos(a)), z = (int) Math.floor(CZ + 22.3 * Math.sin(a));
            put(x, 1, z, DRESSED);
            set("arena_brazier", x, 2, z, N);
        }
        for (int x : new int[] {-429, -422}) {
            tall("arena_lance_rack", x, 1, 222, S, STANDS, 0, 1);
            tall("arena_lance_rack", x, 1, 267, N, STANDS, 0, 1);
        }
    }

    // ------------------------------------------------------------------------------------------------ light

    /** A lantern in every bay of both ambulatories on its chain; lanterns in the passages and the rooms. */
    private void lights() {
        for (int k = 0; k < 40; k++) {
            double a = Math.toRadians(k * 9);
            int x = (int) Math.floor(CX + 40.5 * Math.cos(a)), z = (int) Math.floor(CZ + 40.5 * Math.sin(a));
            if (stair(x, z) || stair(x, z - 1) || stair(x, z + 1)) continue;
            lantern(x, 3, z, UP);
            lantern(x, 10, z, 12);
        }
        for (int z : new int[] {208, 212, 217, 272, 277, 281}) lantern(z < CZ ? PX0 + 1 : PX1 - 1, 4, z, 5);
        lantern(PX0 + 1, 10, 207, 11); // where the vomitoria meet the upper ambulatory
        lantern(PX1 - 1, 10, 282, 11);
        lantern(-388, 10, 244, 11);
        for (int x : new int[] {-399, -395, -391, -387}) lantern(x, 4, x == -399 ? 245 : 244, 5); // the main gate's way to the sand
        for (int[] xs : new int[][] {{RW0, RW1}, {RE0, RE1}})
            for (int[] zs : new int[][] {{RN0, RN1}, {RS0, RS1}}) {
                lantern(xs[0] + 2, 4, zs[0] + 2, 5);
                lantern(xs[1] - 2, 4, zs[1] - 2, 5);
                lantern(xs[0] + 2, 4, zs[1] - 2, 5);
                lantern(xs[1] - 2, 4, zs[0] + 2, 5);
            }
    }
}
