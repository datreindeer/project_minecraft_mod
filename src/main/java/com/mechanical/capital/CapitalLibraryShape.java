package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Library's buildings as pure geometry (docs/capital-plan.md, "Library: bygget"): every block as a plan position, a
 * height over the plot's ground block and a material code. No game types, so it is run and drawn outside the game;
 * {@link CapitalLibrary} turns the codes into blocks, {@link CapitalLibraryGrounds} lays what lies round the buildings.
 * <p>
 * A long reading hall east to west (eleven bays of six), three storeys high inside with timber galleries on two levels
 * round an open middle, under one slate roof on timber trusses; a gabled frontispiece in the middle of its south side
 * with an arcaded loggia below and a glazed bay with an oriel above; two lower wings north of it on either side of a
 * raised court; and an eight-sided stair turret at its south-east corner with an observatory lantern on top.
 */
final class CapitalLibraryShape {
    interface Out {
        void put(int x, int y, int z, int code);
    }

    record Piece(String name, int x0, int z0, int x1, int z1, Consumer<CapitalLibraryShape> build) {}

    /** A piece of the furniture (castle_library_*) where it is set: what, the cell, the way its front looks, its part, what holds it. */
    record Spot(String what, int x, int y, int z, int facing, int part, int hold) {}

    /** What holds a piece: the floor under it, the wall behind it, what is over it, or nothing the tests ask for (a string under a stair, a door's leaf). */
    static final int STANDS = 0, LEANS = 1, HUNG = 2, FREE = 3;

    // materials; a code is material | a << 8 | b << 12 | c << 16
    static final int AIR = 0, ASHLAR = 1, BRICK = 2, DRESSED = 3, SLAB = 4, STAIR = 5, POST = 6, STRING = 7, CORNICE = 8, SIGIL = 9, SLATE = 10, SLATE_SLAB = 11, SLATE_STAIR = 12,
            COPPER = 13, COPPER_SLAB = 14, GLASS = 15, HEAD = 16, ARCH = 17, RAKE = 18, PIER = 19, COLUMN = 20, BEAM = 21, PLANKS = 22, PLANK_SLAB = 23, PLANK_STAIR = 24, PARQUET = 25,
            PAVE = 26, SHELF = 27, PANEL = 28, RAIL = 29, BRACKET = 30, FINIAL = 31, ARMILLARY = 32, WEATHER = 33, LIGHT = 34, GRASS = 35, DIRT = 36, COARSE = 37, GRAVEL = 38, LOG = 39,
            LEAF = 40, PLANT = 41, FURN = 42, PLINTH = 43;
    /** Facings (a of stairs, heads, rakes, shelves): 0 north, 1 east, 2 south, 3 west. */
    static final int N = 0, E = 1, S = 2, W = 3;
    /** The kinds of an arch's or a window head's stones (b): of the five-wide round arch its crown, shoulder and haunch; of the three-wide one its haunch, shoulder and crown. */
    static final int CROWN = 0, SHOULDER = 1, HAUNCH = 2, WHAUNCH = 3, WSHOULDER = 4, WCROWN = 5;
    /** The street furniture that already exists (a FURN code is FURN | index << 8 | facing << 16 | part << 18). */
    static final String[] F_SET = {"street_bollard", "street_lamp_post", "street_bench", "library_chandelier", "library_chain", "library_hanging_lamp", "library_pier_lamp",
            "library_wall_lantern", "library_lamp_standard", "library_reading_table", "library_reading_table_lamp", "library_reading_bench", "library_alcove_desk", "library_stool",
            "library_chair", "library_armchair", "library_ladder", "library_librarian_desk", "library_catalogue", "library_card_index", "library_book_trolley", "library_book_pile",
            "library_lectern", "library_globe", "library_great_globe", "library_clock", "library_bust", "library_runner", "library_rug", "library_window_seat", "library_notice_board",
            "library_stair_string", "library_stair_rail", "library_landing_rail", "library_newel", "library_landing_post", "library_door", "library_strongroom_door", "library_gate", "library_map_table",
            "library_scroll_rack", "library_wall_map", "library_lecture_bench", "library_lecture_desk", "library_slate_board", "library_scribe_desk", "library_ink_shelf",
            "library_binding_press", "library_sewing_frame", "library_paper_stack", "library_glue_pot", "library_study_desk", "library_glazed_case", "library_chest", "library_strongbox",
            "library_chained_book", "library_telescope", "library_armillary", "library_garden_bench", "library_statue", "library_sundial", "library_herb_label", "library_urn",
            "library_bee_skep"};

    /** The middle line; the hall's outer walls and ridge line; its floor, galleries, top course and cornice. */
    static final int AX = 55, HX0 = 22, HX1 = 88, HZ0 = -182, HZ1 = -160, HZC = -171;
    static final int F = 3, G1 = 9, G2 = 15, TOP = 21, CORN = 22;
    /** The frontispiece (outer walls); the wings (outer walls, west and east; they run south to the hall's north wall), their top course and cornice. */
    static final int PX0 = 46, PX1 = 64, PZ0 = -159, PZ1 = -155;
    static final int WX0 = 28, WX1 = 40, EX0 = 70, EX1 = 82, WZ0 = -205, WTOP = 13, WCORN = 14;
    /** The turret's middle and its lantern's floor. */
    static final int TX = 92, TZ = -163, LANTERN = 33;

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

    /** A number in [0, 1) of a place alone, so every run agrees. */
    static double h(int x, int z, int salt) {
        long v = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        v ^= v >>> 29;
        v *= 0xBF58476D1CE4E5B9L;
        v ^= v >>> 32;
        return (v & 0xFFFFFF) / (double) 0x1000000;
    }

    private final Out out;
    private int[] box;
    private int g;
    /** Writes outside the piece's box (lost in the game), and all writes. */
    int astray, writes;
    /** The places this piece kept for furniture. */
    final List<Spot> spots = new ArrayList<>();

    CapitalLibraryShape(Out out) {
        this.out = out;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("library hall", HX0 - 1, HZ0 - 1, HX1 + 1, PZ1 + 3, CapitalLibraryShape::hall));
        l.add(new Piece("library hall roof", HX0, HZ0 - 1, HX1, PZ1 + 1, CapitalLibraryShape::hallRoof));
        l.add(new Piece("library reading hall", HX0, HZ0, HX1, PZ1 + 1, CapitalLibraryShape::inside));
        l.add(new Piece("library west wing", WX0 - 1, WZ0 - 1, WX1 + 1, HZ0 - 1, s -> s.wing(false)));
        l.add(new Piece("library east wing", EX0 - 1, WZ0 - 1, EX1 + 1, HZ0 - 1, s -> s.wing(true)));
        l.add(new Piece("library turret", TX - 5, TZ - 5, TX + 5, TZ + 5, CapitalLibraryShape::turret));
        return l;
    }

    /** Runs one piece into the sink; y is given over {@code ground}, the plot's top ground block. */
    void run(Piece p, int ground) {
        box = new int[] {p.x0(), p.z0(), p.x1(), p.z1()};
        g = ground;
        mirror = false;
        p.build().accept(this);
    }

    /** Set while the east wing is built: the west wing's numbers turned about the middle line. */
    private boolean mirror;

    void put(int x, int y, int z, int code) {
        if (mirror) {
            x = 2 * AX - x;
            int m = code & 255, a = code >> 8 & 15;
            boolean faced = m == STAIR || m == SLATE_STAIR || m == PLANK_STAIR || m == HEAD || m == ARCH || m == RAKE || m == SHELF || m == BRACKET || m == WEATHER;
            if (faced && (a == E || a == W)) code = code & ~0xF00 | (a == E ? W : E) << 8;
        }
        if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) {
            astray++;
            return;
        }
        writes++;
        out.put(x, g + y, z, code);
    }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, int code) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                for (int y = y0; y <= y1; y++) put(x, y, z, code);
    }

    // ------------------------------------------------------------------------------------------------ furniture

    /** A way as the world has it: east and west change places in the mirrored wing. */
    private int fm(int d) {
        return mirror && (d == E || d == W) ? 4 - d : d;
    }

    /** Sets a piece with its front looking the world's way {@code f} (x is still this piece's own, turned by {@link #put}). */
    private void setW(String what, int x, int y, int z, int f, int part, int hold) {
        put(x, y, z, furn("library_" + what, f, part));
        spots.add(new Spot(what, mirror ? 2 * AX - x : x, y, z, f, part, hold));
    }

    /** Sets a piece of the furniture (castle_library_what), its front looking {@code facing}. */
    void set(String what, int x, int y, int z, int facing, int part, int hold) {
        setW(what, x, y, z, fm(facing), part, hold);
    }

    void set(String what, int x, int y, int z, int facing) {
        set(what, x, y, z, facing, 0, STANDS);
    }

    /** A piece n cells tall from y (part k its k-th cell); what hangs is held by its top. */
    void tall(String what, int x, int y, int z, int facing, int n, int hold) {
        for (int i = 0; i < n; i++) set(what, x, y + i, z, facing, i, hold == LEANS || hold == HUNG ? hold : i == 0 ? hold : FREE);
    }

    /** A lamp standard two cells high: its foot and its head. */
    void tall2(String what, int x, int y, int z) {
        set(what, x, y, z, N, 0, STANDS);
        set(what, x, y + 1, z, N, 2, FREE);
    }

    /** A run of n cells from (x, z) toward +x (or +z): its ends and middles by where they lie in the world. Along x it looks north or south, along z east or west. */
    void run(String what, int x, int y, int z, int n, boolean alongX, int facing, int hold) {
        boolean lowFirst = fm(facing) == N || fm(facing) == E; // the model's west end lies at the low end
        for (int i = 0; i < n; i++) {
            int w = mirror && alongX ? n - 1 - i : i;
            set(what, alongX ? x + i : x, y, alongX ? z : z + i, facing, n == 1 ? 0 : w == 0 ? (lowFirst ? 1 : 3) : w == n - 1 ? (lowFirst ? 3 : 1) : 2, hold);
        }
    }

    /** A piece of two cells (part 0 its west). */
    void pair(String what, int x, int y, int z, boolean alongX, int facing, int hold) {
        boolean lowFirst = fm(facing) == N || fm(facing) == E;
        for (int i = 0; i < 2; i++) set(what, alongX ? x + i : x, y, alongX ? z : z + i, facing, ((mirror && alongX ? 1 - i : i) == 0) == lowFirst ? 0 : 1, hold);
    }

    /** A reading table of three cells, the lamp on its middle. */
    void table(int x, int y, int z, boolean alongX, int facing) {
        boolean lowFirst = fm(facing) == N || fm(facing) == E;
        for (int i = 0; i < 3; i++) {
            int xx = alongX ? x + i : x, zz = alongX ? z : z + i;
            if (i == 1) set("reading_table_lamp", xx, y, zz, facing);
            else set("reading_table", xx, y, zz, facing, ((mirror && alongX ? 2 - i : i) == 0) == lowFirst ? 1 : 3, STANDS);
        }
    }

    /** A rug over the cells (x0, z0)..(x1, z1): its border round it. Not in the mirrored wing. */
    void rug(int x0, int z0, int x1, int z1, int y) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean n = z == z0, so = z == z1, w = x == x0, e = x == x1;
                int part = (n || so) && (w || e) ? 2 : n || so || w || e ? 1 : 0;
                set("rug", x, y, z, part == 2 ? (n && w ? N : n ? E : e ? S : W) : part == 1 ? (n ? N : e ? E : so ? S : W) : N, part, STANDS);
            }
    }

    /** An open leaf (door, strongroom_door, gate) flat against the jamb on the side {@code jamb} of its cell, its parts from y up. */
    void leaf(String what, int x, int y, int z, int jamb, int... parts) {
        for (int i = 0; i < parts.length; i++) setW(what, x, y + i, z, (fm(jamb) + 3) % 4, parts[i], FREE); // the model's leaf is on its east
    }

    /** A level handrail along the side {@code side} of a landing's cell. */
    void rail(int x, int y, int z, int side) {
        setW("landing_rail", x, y, z, (fm(side) + 1) % 4, 1, FREE); // variant 1: the rail on the model's west
    }

    /**
     * An open timber flight: n treads from (x, y, z) climbing toward {@code to}, on the cells lo..hi across it (z for a
     * flight along x, x for one along z); a raking string under each outer side, a handrail over the sides in
     * {@code rails} (1 the low side, 2 the high one).
     */
    void flight(int x, int y, int z, int to, int n, int lo, int hi, int rails) {
        boolean alongX = to == E || to == W;
        int step = to == E || to == S ? 1 : -1, g = (fm(to) + 2) % 4, lowSide = fm(alongX ? N : W), highSide = fm(alongX ? S : E);
        for (int i = 0; i < n; i++)
            for (int a = lo; a <= hi; a++) {
                int xx = alongX ? x + step * i : a, zz = alongX ? a : z + step * i;
                put(xx, y + i, zz, c(PLANK_STAIR, to));
                boolean l = a == lo, h = a == hi, rl = l && (rails & 1) != 0, rh = h && (rails & 2) != 0;
                if (i > 0 && (l || h)) setW("stair_string", xx, y + i - 1, zz, g, l && h ? 0 : (g + 3) % 4 == (l ? lowSide : highSide) ? 1 : 2, FREE);
                if (rl || rh) setW("stair_rail", xx, y + i + 1, zz, g, rl && rh ? 0 : (g + 3) % 4 == (rl ? lowSide : highSide) ? 1 : 2, FREE);
            }
    }

    /** A newel at the foot of a flight that climbs toward {@code to}, in the cell before its first tread, on the rail's line at the cell's side {@code side}. */
    void newel(int x, int y, int z, int to, int side) {
        int g = (fm(to) + 2) % 4;
        setW("newel", x, y, z, g, (g + 3) % 4 == fm(side) ? 1 : 2, STANDS);
    }

    /** The battered plinth's three courses at (x, z). */
    void base(int x, int z) {
        for (int y = 1; y <= F; y++) put(x, y, z, c(PLINTH, y == F ? 2 : y == 1 ? 0 : 1));
    }

    /** A half-round window five wide in a wall along x (or z), its middle at (x, z): the haunches and three lights in row y, the shoulders and crown over them. */
    void lunette(int x, int y, int z, boolean alongX) {
        int lo = alongX ? W : N, hi = alongX ? E : S, dx = alongX ? 1 : 0, dz = 1 - dx;
        put(x - 2 * dx, y, z - 2 * dz, c(HEAD, lo, HAUNCH));
        put(x + 2 * dx, y, z + 2 * dz, c(HEAD, hi, HAUNCH));
        for (int t = -1; t <= 1; t++) put(x + dx * t, y, z + dz * t, pane(x + dx * t, y, z + dz * t, alongX));
        put(x - dx, y + 1, z - dz, c(HEAD, lo, SHOULDER));
        put(x, y + 1, z, c(HEAD, lo, CROWN));
        put(x + dx, y + 1, z + dz, c(HEAD, hi, SHOULDER));
        for (int t : new int[] {-3, 3}) fill(x + dx * t, y, z + dz * t, x + dx * t, y + 1, z + dz * t, DRESSED);
    }

    // ------------------------------------------------------------------------------------------------ openings

    private static int pane(int x, int y, int z, boolean alongX) {
        return c(GLASS, alongX ? 0 : 1, h(x * 31 + y, z * 17 - y, 5) < 0.22 ? 1 : 0);
    }

    /**
     * A round-headed opening three wide through a wall along x (or z), its middle at (x, z): {@code rows} plain rows
     * from y, then the two rows of its head. Glazed with leaded lights, or open (a door, an arcade).
     */
    void window(int x, int y, int z, boolean alongX, int rows, boolean glazed) {
        int head = glazed ? HEAD : ARCH, lo = alongX ? W : N, hi = alongX ? E : S, dx = alongX ? 1 : 0, dz = 1 - dx;
        for (int r = 0; r < rows; r++)
            for (int t = -1; t <= 1; t++) put(x + dx * t, y + r, z + dz * t, glazed ? (r == rows - 1 && t == 0 && rows > 1 ? c(GLASS, alongX ? 0 : 1, 2) : pane(x + dx * t, y + r, z + dz * t, alongX)) : AIR);
        put(x - dx, y + rows, z - dz, c(head, lo, WHAUNCH));
        put(x, y + rows, z, glazed ? pane(x, y + rows, z, alongX) : AIR);
        put(x + dx, y + rows, z + dz, c(head, hi, WHAUNCH));
        put(x - dx, y + rows + 1, z - dz, c(head, lo, WSHOULDER));
        put(x, y + rows + 1, z, c(head, lo, WCROWN));
        put(x + dx, y + rows + 1, z + dz, c(head, hi, WSHOULDER));
    }

    /** The head of a round arch five wide through a wall along x (or z), its middle at (x, z): the haunches in row y, the shoulders and crown in the row over it; open under them. */
    void arch5(int x, int y, int z, boolean alongX) {
        int lo = alongX ? W : N, hi = alongX ? E : S, dx = alongX ? 1 : 0, dz = 1 - dx;
        put(x - 2 * dx, y, z - 2 * dz, c(ARCH, lo, HAUNCH));
        put(x + 2 * dx, y, z + 2 * dz, c(ARCH, hi, HAUNCH));
        for (int t = -1; t <= 1; t++) put(x + dx * t, y, z + dz * t, AIR);
        put(x - dx, y + 1, z - dz, c(ARCH, lo, SHOULDER));
        put(x, y + 1, z, c(ARCH, lo, CROWN));
        put(x + dx, y + 1, z + dz, c(ARCH, hi, SHOULDER));
    }

    /** A tall window of the upper storeys: a sill, four rows of glass, a stone transom where the upper gallery's floor meets it, three rows more and the round head. */
    private void tall(int x, int z, boolean alongX) {
        int dx = alongX ? 1 : 0, dz = 1 - dx;
        for (int t = -1; t <= 1; t++) {
            put(x + dx * t, G1 + 1, z + dz * t, DRESSED);
            for (int y = G1 + 2; y < G2; y++) put(x + dx * t, y, z + dz * t, pane(x + dx * t, y, z + dz * t, alongX));
            put(x + dx * t, G2, z + dz * t, DRESSED);
        }
        window(x, G2 + 1, z, alongX, 3, true);
    }

    /** A ground-storey window: a sill, two rows of glass and the round head. */
    private void low(int x, int z, boolean alongX) {
        int dx = alongX ? 1 : 0, dz = 1 - dx;
        for (int t = -1; t <= 1; t++) put(x + dx * t, F + 1, z + dz * t, DRESSED);
        window(x, F + 2, z, alongX, 2, true);
    }

    /** A coped gable over a wall along x (or z) at the fixed line {@code at}: from {@code lo} to {@code hi} (the kneelers' cells, one out from the wall's ends), the wall's top course at y. */
    private void gable(int at, int lo, int hi, int y, boolean alongX, int sigilAt) {
        int mid = (lo + hi) / 2;
        for (int t = lo; t <= hi; t++) {
            int d = Math.min(t - lo, hi - t), x = alongX ? t : at, z = alongX ? at : t;
            int low = t < mid ? (alongX ? W : N) : alongX ? E : S;
            if (d == 0) { // a kneeler: a corbel, a block, the coping's foot
                put(x, y - 1, z, c(STAIR, (low + 2) % 4, 1));
                put(x, y, z, DRESSED);
                put(x, y + 1, z, c(RAKE, low));
                continue;
            }
            put(x, y, z, STRING);
            for (int yy = y + 1; yy <= y + d; yy++) put(x, yy, z, yy == sigilAt && Math.abs(t - mid) <= 1 ? c(SIGIL, t - mid + 1) : ASHLAR);
            if (t == mid) {
                put(x, y + d + 1, z, c(SLAB, 0));
                put(x, y + d + 2, z, FINIAL);
            } else put(x, y + d + 1, z, c(RAKE, low));
        }
    }

    // ------------------------------------------------------------------------------------------------ the hall

    /** Whether the hall's long wall has a window in bay k (0..10): the ground storey's, the tall one over it. */
    private static boolean lowWindow(boolean south, int k) {
        return south ? k != 5 : k == 0 || k == 3 || k == 4 || k == 6 || k == 7 || k == 10;
    }

    private static boolean tallWindow(boolean south, int k) {
        return south ? k <= 3 || k >= 7 : k == 0 || k >= 3 && k <= 7 || k == 10;
    }

    /** The hall's walls on their plinth, the pilasters, the frontispiece with its loggia, bay and oriel, and the steps. */
    private void hall() {
        for (int x = HX0; x <= HX1; x++)
            for (int z = HZ0; z <= HZ1; z++) {
                boolean ew = x == HX0 || x == HX1, ns = z == HZ0 || z == HZ1;
                if (!ew && !ns) {
                    fill(x, 1, z, x, F - 1, z, BRICK);
                    continue;
                }
                base(x, z);
                boolean quoin = ns && (x - HX0) % 6 == 0;
                for (int y = F + 1; y <= TOP; y++) put(x, y, z, y == G1 && !quoin ? STRING : quoin || y == TOP ? ASHLAR : BRICK);
                if (ns) put(x, CORN, z, CORNICE);
            }
        for (int k = 0; k <= 10; k++) {
            int mid = HX0 + 6 * k + 3;
            for (int side = 0; side < 2; side++) {
                boolean south = side == 1;
                int z = south ? HZ1 : HZ0;
                if (lowWindow(south, k)) low(mid, z, true);
                if (tallWindow(south, k)) tall(mid, z, true);
            }
        }
        window(AX, F + 1, HZ1, true, 3, false); // the great door, and the door to the court
        window(AX, F + 1, HZ0, true, 3, false);
        for (int x : new int[] {WX0 + 3, EX1 - 3}) { // into the wings, below and from the lower gallery
            fill(x, F + 1, HZ0, x, F + 2, HZ0, AIR);
            fill(x, G1 + 1, HZ0, x, G1 + 2, HZ0, AIR);
        }
        for (int x : new int[] {HX0, HX1}) { // the ends: one window each in the middle, a coped gable
            low(x, HZC, false);
            tall(x, HZC, false);
            gable(x, HZ0 - 1, HZ1 + 1, CORN, false, CORN + 6);
            for (int z : new int[] {HZ0 - 1, HZ1 + 1}) { // clasping the corners, up to the kneelers
                base(x, z);
                fill(x, F + 1, z, x, TOP - 1, z, ASHLAR);
            }
        }
        for (int L : new int[] {F, G1, G2}) fill(HX1, L + 1, TZ, HX1, L + 2, TZ, AIR); // the turret's doors
        for (int x = HX0 + 6; x <= HX1 - 6; x += 6) { // a pilaster on every bay line of the south side, clear of the frontispiece
            if (x >= PX0 && x <= PX1) continue;
            base(x, HZ1 + 1);
            fill(x, F + 1, HZ1 + 1, x, TOP - 1, HZ1 + 1, ASHLAR);
            put(x, TOP, HZ1 + 1, c(WEATHER, N));
        }
        frontispiece();
    }

    /**
     * The frontispiece: three arches of a loggia on the ground, the hall's lower gallery carried out over it as a bay
     * open to the hall through three arches of its own, tall windows in its sides and front, the oriel in the middle on
     * a coved corbel, and a coped gable with a small window to the roof.
     */
    private void frontispiece() {
        for (int x = PX0; x <= PX1; x++)
            for (int z = PZ0; z <= PZ1; z++) {
                boolean wall = x == PX0 || x == PX1 || z == PZ1;
                fill(x, 1, z, x, F - 1, z, BRICK);
                put(x, F, z, c(PAVE, (x + z & 3) == 0 ? 1 : 0));
                if (wall) base(x, z);
                if (!wall) {
                    put(x, G1, z, (x - PX0) % 6 == 0 ? c(BEAM, 1) : PLANKS);
                    continue;
                }
                boolean pier = (x - PX0) % 6 == 0 && z == PZ1 || z == PZ0 && x != AX || z == PZ1 && (x == PX0 || x == PX1);
                for (int y = F + 1; y <= TOP; y++) put(x, y, z, y == G1 ? STRING : pier || y == TOP || y < G1 ? ASHLAR : BRICK);
                put(x, CORN, z, z == PZ1 ? STRING : CORNICE);
            }
        for (int k = 0; k < 3; k++) { // the loggia's arches; the bay's windows either side of the oriel
            int mid = PX0 + 3 + 6 * k;
            fill(mid - 2, F + 1, PZ1, mid + 2, F + 3, PZ1, AIR);
            arch5(mid, F + 4, PZ1, true);
            if (k != 1) tall(mid, PZ1, true);
        }
        for (int x : new int[] {PX0, PX1}) { // its side arches behind a balustrade, the bay's side windows
            fill(x, F + 1, PZ0 + 1, x, F + 3, PZ1 - 1, AIR);
            window(x, F + 2, PZ0 + 2, false, 2, false);
            for (int z = PZ0 + 1; z < PZ1; z++) put(x, F + 1, z, c(RAIL, 1));
            tall(x, PZ0 + 2, false);
        }
        // the hall's wall opened to the bay: three arches from the lower gallery up, on two piers
        for (int k = 4; k <= 6; k++) {
            int mid = HX0 + 6 * k + 3;
            fill(mid - 2, G1 + 1, HZ1, mid + 2, G2 + 3, HZ1, AIR);
            arch5(mid, G2 + 4, HZ1, true);
            for (int x = mid - 2; x <= mid + 2; x++) put(x, G1, HZ1, c(BEAM, 0));
            put(mid - 2, G2 + 5, HZ1, ASHLAR);
            put(mid + 2, G2 + 5, HZ1, ASHLAR);
        }
        for (int x : new int[] {AX - 3, AX + 3})
            for (int y = G1 + 1; y < TOP; y++) put(x, y, HZ1, c(PIER, y == G1 + 1 ? 0 : y == TOP - 1 ? 2 : 1));
        // the oriel: seven wide, one out, on a cove; three lights between stone mullions, a transom, a little roof
        for (int x = AX - 3; x <= AX + 3; x++) {
            boolean end = Math.abs(x - AX) == 3, mullion = Math.abs(x - AX) == 1;
            put(x, G1 - 1, PZ1 + 1, c(STAIR, N, 1));
            put(x, G1, PZ1 + 1, DRESSED);
            for (int y = G1 + 1; y < TOP; y++) put(x, y, PZ1 + 1, y == G2 ? DRESSED : end || mullion ? POST : c(GLASS, 0, y == G2 + 3 && x == AX ? 2 : (x + y) % 3 == 0 ? 1 : 0));
            put(x, TOP, PZ1 + 1, DRESSED);
            put(x, CORN, PZ1 + 1, c(SLATE_STAIR, N));
            if (!end) {
                put(x, G1, PZ1, DRESSED);
                fill(x, G1 + 1, PZ1, x, TOP - 1, PZ1, AIR);
            }
        }
        for (int x = AX - 1; x <= AX + 1; x++) put(x, G1, PZ1 + 1, c(SIGIL, x - AX + 1)); // the carved lintel under the oriel: the open book
        gable(PZ1, PX0 - 1, PX1 + 1, CORN, true, -1);
        // the gable composed: a sill course, a half-round window to the roof in its surround, the open book carved over it
        for (int x = PX0 + 2; x <= PX1 - 2; x++) put(x, CORN + 3, PZ1, STRING);
        lunette(AX, CORN + 4, PZ1, true);
        for (int t = -1; t <= 1; t++) put(AX + t, CORN + 8, PZ1, c(SIGIL, t + 1));
        // the steps: three treads the loggia's whole width between two pedestals
        for (int i = 0; i < 3; i++) {
            int z = PZ1 + 1 + i, y = F - i;
            for (int x = PX0 - (i == 2 ? 1 : 0); x <= PX1 + (i == 2 ? 1 : 0); x++) {
                put(x, y, z, c(STAIR, N));
                fill(x, 1, z, x, y - 1, z, DRESSED);
            }
        }
        for (int x : new int[] {PX0 - 1, PX1 + 1}) { // a pedestal either side, a lamp on it
            fill(x, 1, PZ1 + 1, x, F + 1, PZ1 + 2, DRESSED);
            set("lamp_standard", x, F + 2, PZ1 + 1, S, 0, STANDS);
            set("lamp_standard", x, F + 3, PZ1 + 1, S, 2, FREE);
        }
        // the loggia: lamps under its floor, lanterns by the door and on the front, the notices, a bench, two urns
        for (int k = 0; k < 3; k++) set("hanging_lamp", PX0 + 3 + 6 * k, G1 - 1, PZ0 + 2, N, 0, HUNG);
        for (int x : new int[] {AX - 2, AX + 2}) set("wall_lantern", x, F + 3, PZ0, S, 0, LEANS);
        for (int x : new int[] {AX - 3, AX + 3}) set("wall_lantern", x, F + 3, PZ1 + 1, S, 0, LEANS);
        pair("notice_board", AX - 4, F + 2, PZ0, true, S, LEANS);
        run("garden_bench", AX + 5, F + 1, PZ0, 3, true, S, STANDS);
        set("urn", PX0 + 1, F + 1, PZ1 - 1, S);
        set("urn", PX1 - 1, F + 1, PZ1 - 1, S);
    }

    /** The main roof's height at z (the eaves' row is CORN), -1 off it; the frontispiece's at x. */
    private static int mainRoof(int z) {
        return z < HZ0 - 1 || z > HZ1 + 1 ? -1 : CORN + Math.min(z - HZ0 + 1, HZ1 + 1 - z);
    }

    private static int crossRoof(int x, int z) {
        return x < PX0 - 1 || x > PX1 + 1 || z >= PZ1 || z < HZC ? -1 : CORN + Math.min(x - PX0 + 1, PX1 + 1 - x);
    }

    /** One slate roof over the hall with a copper ridge roll, the frontispiece's roof running into it; boards under the slates, as the hall sees them. */
    private void hallRoof() {
        for (int x = HX0 + 1; x < HX1; x++)
            for (int z = HZ0 - 1; z < PZ1; z++) {
                int m = mainRoof(z), cr = crossRoof(x, z), y = Math.max(m, cr);
                if (y < 0) continue;
                boolean cross = cr > m, ridge = cross ? x == AX : z == HZC;
                int face = cross ? (x < AX ? E : W) : z < HZC ? S : N;
                if (ridge || cr == m) {
                    put(x, y, z, SLATE);
                    if (ridge) put(x, y + 1, z, c(COPPER_SLAB, 0));
                    continue;
                }
                put(x, y, z, c(SLATE_STAIR, face));
                boolean within = cross ? x > PX0 && x < PX1 : z > HZ0 && z < HZ1;
                if (within && y - 1 > CORN) put(x, y - 1, z, c(PLANK_STAIR, face, 1));
            }
    }

    /** What the hall holds: floors, piers, the two galleries with their balustrades and brackets, the bookcase bays, the stairs, the trusses, the lights. */
    private void inside() {
        for (int x = HX0 + 1; x < HX1; x++)
            for (int z = HZ0 + 1; z < HZ1; z++) {
                boolean open = x > WX0 && x < EX1 && z > HZ0 + 5 && z < HZ1 - 5; // the middle, open to the roof
                put(x, F, z, open ? c(PAVE, (x + z & 3) == 0 && (x - z & 3) == 0 ? 2 : Math.abs(z - HZC) <= 1 && h(x, z, 3) < 0.5 ? 1 : 0) : PARQUET);
                if (open) continue;
                boolean edge = x >= WX0 && x <= EX1 && z >= HZ0 + 5 && z <= HZ1 - 5, line = (x - HX0) % 6 == 0;
                boolean alongX = z == HZ0 + 5 || z == HZ1 - 5;
                for (int L : new int[] {G1, G2}) {
                    if (L == G2 && (x == 24 || x == 25) && z >= HZC - 1 && z <= HZC + 3) continue; // the well of the flight from the lower gallery
                    put(x, L, z, edge ? c(BEAM, alongX ? 0 : 1) : line && x > WX0 && x < EX1 ? c(BEAM, 1) : PLANKS);
                    if (edge && !(L == G1 && x == WX0 && (z == HZ0 + 6 || z == HZ0 + 7))) put(x, L + 1, z, c(RAIL, alongX ? 0 : 1));
                }
            }
        for (int x = WX0; x <= EX1; x += 6)
            for (int z : new int[] {HZ0 + 5, HZ1 - 5}) {
                for (int y = F + 1; y <= TOP; y++) put(x, y, z, c(PIER, y == F + 1 ? 0 : y == TOP ? 2 : 1));
                boolean north = z < HZC;
                for (int L : new int[] {G1, G2}) { // knee braces under the galleries' front beams
                    if (x > WX0) put(x - 1, L - 1, z, c(BRACKET, W));
                    if (x < EX1) put(x + 1, L - 1, z, c(BRACKET, E));
                    if (x == WX0 || x == EX1) put(x, L - 1, z + (north ? 1 : -1), c(BRACKET, north ? S : N));
                }
                // the ground storey's bookcases: from the wall out to each pier, books on both faces
                for (int t = 1; t <= 4; t++) shelf(x, F + 1, north ? HZ0 + t : HZ1 - t, E, 4);
                put(x, TOP, z + (north ? 1 : -1), c(BRACKET, north ? S : N)); // and the truss over it
                for (int zz = HZ0 + 1; zz < HZ1; zz++) put(x, CORN, zz, c(BEAM, 1));
                if (north) {
                    for (int y = CORN + 1; y <= CORN + 10; y++) put(x, y, HZC, c(BEAM, 2));
                    for (int zz = HZC - 4; zz <= HZC + 4; zz++) put(x, CORN + 6, zz, c(BEAM, 1));
                }
            }
        for (int x = HX0 + 1; x < HX1; x++) { // the ridge piece and two purlins
            put(x, CORN + 11, HZC, c(BEAM, 0));
            put(x, CORN + 6, HZC - 4, c(BEAM, 0));
            put(x, CORN + 6, HZC + 4, c(BEAM, 0));
        }
        // the galleries' wall cases: three wide on every bay line between the windows, whole walls where a wing or the turret lies behind
        for (int L : new int[] {G1, G2})
            for (int x = HX0 + 1; x < HX1; x++) {
                int i = (x - HX0) % 6, k = (x - HX0) / 6;
                boolean nearLine = i <= 1 || i == 5;
                if (nearLine || !tallWindow(false, k)) if (!(L == G1 && (x == WX0 + 3 || x == EX1 - 3))) shelf(x, L + 1, HZ0 + 1, S, 4);
                if ((nearLine || !tallWindow(true, k)) && (x < PX0 - 1 || x > PX1 + 1)) shelf(x, L + 1, HZ1 - 1, N, 4);
            }
        for (int L : new int[] {F, G1, G2}) // the end walls' cases, clear of the windows and the turret's doors
            for (int z = HZ0 + 2; z <= HZ1 - 2; z++) {
                if (Math.abs(z - HZC) <= 1) continue;
                shelf(HX0 + 1, L + 1, z, E, 4);
                if (Math.abs(z - TZ) > 1) shelf(HX1 - 1, L + 1, z, W, 4);
            }
        // the stairs, open timber: two flights two wide with a landing between from the floor to the west gallery's edge, and two more along the
        // west end from the lower gallery to the upper one; strings under the treads, handrails, the landings on posts
        flight(WX0 + 8, F + 1, 0, W, 3, HZ0 + 6, HZ0 + 7, 3);
        for (int x = WX0 + 4; x <= WX0 + 5; x++)
            for (int z = HZ0 + 6; z <= HZ0 + 7; z++) {
                put(x, F + 3, z, c(PLANK_SLAB, 0, 1));
                if (x == WX0 + 4 && z == HZ0 + 7) tall("landing_post", x, F + 1, z, N, 2, STANDS); // one post at the open corner
                rail(x, F + 4, z, z == HZ0 + 6 ? N : S);
            }
        flight(WX0 + 3, F + 4, 0, W, 3, HZ0 + 6, HZ0 + 7, 3);
        newel(WX0 + 9, F + 1, HZ0 + 6, W, N);
        newel(WX0 + 9, F + 1, HZ0 + 7, W, S);
        newel(25, G1 + 1, HZC - 5, S, E);
        flight(0, G1 + 1, HZC - 4, S, 3, 24, 25, 2);
        for (int x = 24; x <= 25; x++)
            for (int z = HZC - 1; z <= HZC; z++) {
                put(x, G1 + 3, z, c(PLANK_SLAB, 0, 1));
                if (z == HZC && x == 25) tall("landing_post", x, G1 + 1, z, N, 2, STANDS);
                if (x == 25) rail(x, G1 + 4, z, E);
            }
        flight(0, G1 + 4, HZC + 1, S, 3, 24, 25, 2);
        for (int z = HZC - 1; z <= HZC + 3; z++) put(26, G2 + 1, z, c(RAIL, 1));
        for (int x = 24; x <= 25; x++) put(x, G2 + 1, HZC - 2, c(RAIL, 0));
        // the upper gallery's balustrade toward the bay
        for (int x = PX0 + 1; x < PX1; x++) {
            put(x, G2, HZ1, (x - PX0) % 6 == 0 ? c(PIER, 1) : c(BEAM, 0));
            if ((x - PX0) % 6 != 0) put(x, G2 + 1, HZ1, c(RAIL, 0));
        }
        furnish();
    }

    /** The reading hall's furniture: the nave's tables down both sides of the runner, the issue desk and the catalogue in the middle, the alcoves, both galleries, the bay, the lamps. */
    private void furnish() {
        int fy = F + 1, g1 = G1 + 1, g2 = G2 + 1;
        // the nave: a table with its lamp and two benches in every bay on either side of the middle way (the stair has the first two bays of the north side)
        for (int k = 1; k <= 9; k++) {
            if (k == 5) continue;
            int x = HX0 + 6 * k + 2;
            for (int side = k >= 3 ? -1 : 1; side <= 1; side += 2) {
                table(x, fy, HZC + 3 * side, true, side < 0 ? S : N);
                run("reading_bench", x, fy, HZC + 2 * side, 3, true, N, STANDS);
                run("reading_bench", x, fy, HZC + 4 * side, 3, true, N, STANDS);
            }
        }
        run("runner", WX0 + 2, fy, HZC, 22, true, N, STANDS);
        run("runner", AX + 4, fy, HZC, 22, true, N, STANDS);
        run("librarian_desk", AX - 1, fy, HZC, 3, true, S, STANDS);
        set("book_trolley", AX - 1, fy, HZC - 1, S);
        for (int x = AX - 1; x <= AX + 1; x++) { // the catalogue, back to back behind the desk
            tall("catalogue", x, fy, HZC - 4, N, 2, STANDS);
            tall("catalogue", x, fy, HZC - 3, S, 2, STANDS);
        }
        set("card_index", AX - 2, fy, HZC - 3, S);
        set("card_index", AX + 2, fy, HZC - 3, S);
        rug(AX - 2, HZC + 2, AX + 2, HZC + 5, fy);
        tall("clock", AX - 2, fy, HZ1 - 1, N, 2, LEANS);
        set("bust", AX + 2, fy, HZ1 - 1, N, 0, STANDS);
        for (int z : new int[] {HZ0, HZ1}) { // the great door's leaves and the court door's, open
            leaf("door", AX - 1, fy, z, W, 0, 1, 2);
            leaf("door", AX + 1, fy, z, E, 0, 1, 2);
        }
        for (int x : new int[] {WX0 + 3, EX1 - 3})
            for (int y : new int[] {fy, g1}) leaf("door", x, y, HZ0, W, 0, 2);
        // under the stair and in the first bays: a trolley, books waiting to be shelved
        set("book_trolley", WX0 + 10, fy, HZ0 + 5, N);
        set("book_pile", WX0 + 2, fy, HZC - 3, N, 0, STANDS);
        set("book_pile", WX0 + 6, fy, HZC - 3, E, 2, STANDS);
        // the alcoves: a lamp under the gallery, a reader's desk and stool at the wall; a ladder on some of the tall cases
        for (int k = 1; k <= 9; k++) {
            int x = HX0 + 6 * k + 3;
            set("hanging_lamp", x, G1 - 1, HZ0 + 3, N, 0, HUNG);
            set("hanging_lamp", x, G1 - 1, HZ1 - 3, N, 0, HUNG);
            if (k != 5) {
                set("alcove_desk", x, fy, HZ1 - 1, N, 0, LEANS);
                set("stool", x, fy, HZ1 - 2, N);
            }
            if (k != 5 && k != 1 && k != 9 && k != 3) { // the wings' doors, the court's, and a scholar's own corner
                set("alcove_desk", x, fy, HZ0 + 1, S, 0, LEANS);
                set("stool", x, fy, HZ0 + 2, N);
            }
        }
        tall("ladder", WX0 + 19, fy, HZ0 + 3, E, 3, LEANS);
        tall("ladder", WX0 + 43, fy, HZ0 + 3, E, 3, LEANS);
        tall("ladder", WX0 + 7, fy, HZ1 - 3, E, 3, LEANS);
        tall("ladder", WX0 + 49, fy, HZ1 - 3, E, 3, LEANS);
        // the ends under the galleries: window seats, a rug; west the great book on its lectern, east the globe between two armchairs
        for (int x : new int[] {HX0 + 3, HX1 - 3}) {
            run("window_seat", x < AX ? HX0 + 1 : HX1 - 1, fy, HZC - 1, 3, false, x < AX ? E : W, LEANS);
            rug(x - 1, HZC - 1, x + 1, HZC + 1, fy);
            for (int z : new int[] {HZC - 4, HZC + 4})
                for (int y : new int[] {G1 - 1, G2 - 1}) set("hanging_lamp", x < AX && y > G1 ? x + 2 : x, y, z, N, 0, HUNG);
        }
        set("hanging_lamp", HX0 + 5, G2 - 1, HZC, N, 0, HUNG);
        for (int x : new int[] {HX0 + 3, HX1 - 3}) {
            for (int z : new int[] {HZ0 + 2, HZ1 - 2})
                for (int y : new int[] {G1 - 1, G2 - 1}) set("hanging_lamp", x, y, z, N, 0, HUNG);
            set("hanging_lamp", x, G1 - 1, HZC, N, 0, HUNG);
        }
        set("hanging_lamp", HX0 + 1, G2 - 1, HZC, N, 0, HUNG);
        set("hanging_lamp", HX1 - 5, G2 - 1, HZC, N, 0, HUNG);
        set("hanging_lamp", HX1 - 2, G2 - 1, HZC, N, 0, HUNG);
        for (int z : new int[] {HZC - 4, HZC + 4}) set("hanging_lamp", HX0 + 1, G2 - 1, z, N, 0, HUNG); // over the west end's cases, and under the flight to the upper gallery
        set("hanging_lamp", HX0 + 2, G1 + 2, HZC - 1, N, 0, HUNG);
        set("hanging_lamp", HX0 + 2, G1 + 3, HZC + 1, N, 0, HUNG);
        for (int x : new int[] {WX0 + 4, EX1 - 4}) set("wall_lantern", x, F + 3, HZ0 + 1, S, 0, LEANS); // by the wings' doors
        tall2("lamp_standard", WX0 + 7, fy, HZ0 + 5); // under the stair
        tall2("lamp_standard", HX1 - 1, g2, HZC);
        tall2("lamp_standard", HX0 + 2, g2, HZC - 4);
        tall2("lamp_standard", HX0 + 2, g2, HZC + 4);
        tall2("lamp_standard", PX0 + 1, g1, PZ0);
        tall2("lamp_standard", PX1 - 1, g1, PZ0);
        set("lectern", HX0 + 3, fy, HZC - 3, E);
        set("armchair", HX0 + 4, fy, HZC + 3, N);
        set("bust", HX0 + 2, fy, HZC + 5, E, 1, STANDS);
        set("book_pile", HX0 + 4, fy, HZC - 4, N, 1, STANDS);
        set("globe", HX1 - 5, fy, HZC, W);
        set("armchair", HX1 - 3, fy, HZC - 2, S);
        set("armchair", HX1 - 3, fy, HZC + 2, N);
        set("lectern", HX1 - 4, fy, HZC + 5, W);
        set("book_pile", HX1 - 2, fy, HZC + 4, W, 2, STANDS);
        // lamps on the piers: toward the nave over the tables, and on both galleries' walks
        for (int x = WX0; x <= EX1; x += 6) {
            if (x != WX0 + 6) set("pier_lamp", x, F + 3, HZ0 + 6, S, 0, LEANS); // not where the stair climbs past
            set("pier_lamp", x, F + 3, HZ1 - 6, N, 0, LEANS);
            set("pier_lamp", x, G1 + 3, HZ0 + 4, N, 0, LEANS);
            set("pier_lamp", x, G1 + 3, HZ1 - 4, S, 0, LEANS);
            for (int z : new int[] {HZ0 + 2, HZ1 - 2}) { // over the upper gallery's walks, from the trusses' tie beams
                for (int y = G2 + 4; y < CORN; y++) set("chain", x, y, z, N, 0, HUNG);
                set("hanging_lamp", x, G2 + 3, z, N, 0, HUNG);
            }
        }
        for (int z : new int[] {HZ0 + 5, HZ1 - 5}) { // and at the upper gallery's ends
            set("pier_lamp", WX0 - 1, G2 + 3, z, W, 0, LEANS);
            set("pier_lamp", EX1 + 1, G2 + 3, z, E, 0, LEANS);
        }
        // the chandeliers: on long chains from the trusses' tie beams, their rings level with the upper gallery
        for (int x = WX0 + 6; x <= EX1 - 6; x += 6) {
            for (int y = G2 + 3; y < CORN; y++) set("chain", x, y, HZC, N, 0, HUNG);
            tall("chandelier", x, g2, HZC, N, 2, HUNG);
        }
        // the lower gallery: a lamp over the walk in every bay, a runner down both walks, seats and busts at the balustrade, ladders on the wall cases
        run("runner", WX0 + 1, g1, HZ0 + 3, 53, true, N, STANDS);
        run("runner", WX0 + 1, g1, HZ1 - 3, 53, true, N, STANDS);
        for (int k = 1; k <= 9; k++) {
            int x = HX0 + 6 * k + 3;
            set("hanging_lamp", x, G2 - 1, HZ0 + 3, N, 0, HUNG);
            set("hanging_lamp", x, G2 - 1, HZ1 - 3, N, 0, HUNG);
            if (k == 2 || k == 4 || k == 6 || k == 8) {
                set("armchair", x, g1, HZ0 + 4, N);
                set("book_pile", x + 1, g1, HZ0 + 4, N, k / 2 % 4, STANDS);
                set("book_pile", x, g2, HZ0 + 4, N, (k / 2 + 1) % 4, STANDS);
            }
            if (k == 3 || k == 7) {
                set("bust", x, g1, HZ0 + 4, S, k == 3 ? 1 : 2, STANDS);
                tall("ladder", x + 2, g2, HZ0 + 2, S, 3, LEANS);
            }
            if (k == 2 || k == 5 || k == 8) tall("ladder", x - 2, g1, HZ0 + 2, S, 3, LEANS);
            if (k == 5) set("lectern", x, g1, HZ0 + 4, N);
            if (k == 1 || k == 9) {
                set("chair", x, g1, HZ1 - 4, S);
                set("stool", x, g2, HZ1 - 4, N);
            }
            if (k == 2 || k == 8) set("bust", x, g1, HZ1 - 4, N, k == 2 ? 0 : 1, STANDS);
            if (k == 3) {
                set("armchair", x, g1, HZ1 - 4, S);
                set("book_pile", x + 1, g1, HZ1 - 4, S, 3, STANDS);
                set("stool", x, g2, HZ1 - 4, N);
            }
        }
        set("book_trolley", WX0 + 17, g1, HZ0 + 2, W); // by the librarian shelving at the wall case
        run("window_seat", HX1 - 1, g1, HZC - 1, 3, false, W, LEANS);
        set("armchair", HX1 - 4, g1, HZC, E);
        set("globe", HX0 + 15, g2, HZ1 - 4, N);
        set("lectern", HX1 - 15, g2, HZ1 - 4, S);
        set("card_index", HX1 - 3, g2, HZC - 3, W);
        set("armchair", HX1 - 3, g2, HZC, W);
        set("book_pile", HX1 - 3, g2, HZC + 2, W, 0, STANDS);
        // the bay over the loggia: the seat in the oriel, a table with its lamp and three chairs, armchairs at the side windows, lamps on its piers
        run("window_seat", AX - 2, g1, PZ1, 5, true, N, LEANS);
        table(AX - 1, g1, PZ1 - 2, true, S);
        for (int t = -1; t <= 1; t++) set("chair", AX + t, g1, PZ1 - 3, S);
        for (int side = -1; side <= 1; side += 2) {
            set("armchair", AX + 6 * side, g1, PZ1 - 1, N);
            set("book_pile", AX + 7 * side, g1, PZ1 - 1, N, side < 0 ? 1 : 3, STANDS);
            set("bust", AX + 4 * side, g1, PZ1 - 1, N, side < 0 ? 2 : 0, STANDS);
            for (int L : new int[] {G1, G2}) set("pier_lamp", AX + 3 * side, L + 3, HZ1 + 1, S, 0, LEANS);
        }
    }

    /** A bookcase of {@code n} courses standing on the floor cell at y, its front the way {@code facing}: a plinth course, the shelves, a corniced top. */
    void shelf(int x, int y, int z, int facing, int n) {
        for (int i = 0; i < n; i++) put(x, y + i, z, c(SHELF, facing, n == 1 ? 3 : i == 0 ? 1 : i == n - 1 ? 2 : 0));
    }

    // ------------------------------------------------------------------------------------------------ the wings

    /**
     * A wing, in the west one's numbers ({@link #mirror} turns them for the east one): two storeys under the hall's own
     * kind of roof, a coped gable to the north, three windows a side, a stair along the court wall. West: scriptorium
     * and bindery below, the map room above. East: the archive below with the stair down to the vaulted strongroom,
     * the lecture room and the librarian's study above.
     */
    private void wing(boolean east) {
        mirror = east;
        int z1 = HZ0 - 1, mid = (WX0 + WX1) / 2;
        for (int x = WX0; x <= WX1; x++)
            for (int z = WZ0; z <= z1; z++) {
                boolean wall = x == WX0 || x == WX1 || z == WZ0;
                if (!wall) {
                    fill(x, 1, z, x, F - 1, z, BRICK);
                    put(x, F, z, east ? c(PAVE, h(x, z, 8) < 0.3 ? 1 : 0) : PARQUET);
                    put(x, G1, z, Math.floorMod(z, 3) == 0 ? c(BEAM, 0) : PLANKS);
                    continue;
                }
                base(x, z);
                boolean quoin = z == WZ0 && (x == WX0 || x == WX1) || z != WZ0 && (z == -197 || z == -191);
                for (int y = F + 1; y <= WTOP; y++) put(x, y, z, y == G1 && !quoin ? STRING : quoin ? ASHLAR : BRICK);
                if (z != WZ0) put(x, WCORN, z, CORNICE);
            }
        for (int zc : new int[] {-200, -194, -188}) { // the outer side's windows, and the court side's over the cloister's roof
            low(WX0, zc, false);
            for (int x : new int[] {WX0, WX1}) {
                for (int t = -1; t <= 1; t++) put(x, G1 + 1, zc + t, DRESSED);
                window(x, G1 + 2, zc, false, 1, true);
            }
        }
        low(WX1, -201, false); // onto the cloister walk: two windows and the door
        low(WX1, -191, false);
        fill(WX1, F + 1, -196, WX1, F + 2, -196, AIR);
        low(mid, WZ0, true); // the gable end
        for (int t = -1; t <= 1; t++) put(mid + t, G1 + 1, WZ0, DRESSED);
        window(mid, G1 + 2, WZ0, true, 1, true);
        gable(WZ0, WX0 - 1, WX1 + 1, WCORN, true, -1);
        for (int x = WX0; x <= WX1; x++) put(x, WCORN + 1, WZ0, STRING); // the gable composed: a sill course, a half-round light, the open book over it
        window(mid, WCORN + 2, WZ0, true, 0, true);
        for (int t = -1; t <= 1; t++) put(mid + t, WCORN + 5, WZ0, c(SIGIL, t + 1));
        for (int z : new int[] {-197, -191}) { // pilasters on the outer side
            base(WX0 - 1, z);
            fill(WX0 - 1, F + 1, z, WX0 - 1, WTOP - 1, z, ASHLAR);
            put(WX0 - 1, WTOP, z, c(WEATHER, E));
        }
        for (int x = WX0 - 1; x <= WX1 + 1; x++) // the roof, boarded within
            for (int z = WZ0 + 1; z <= z1; z++) {
                int d = Math.min(x - WX0 + 1, WX1 + 1 - x), y = WCORN + d;
                if (x == mid) {
                    put(x, y, z, SLATE);
                    if (z < z1) put(x, y + 1, z, c(COPPER_SLAB, 0));
                    put(x, y - 1, z, c(BEAM, 1));
                    continue;
                }
                put(x, y, z, c(SLATE_STAIR, x < mid ? E : W));
                if (d >= 2) put(x, y - 1, z, c(PLANK_STAIR, x < mid ? E : W, 1));
            }
        for (int z : new int[] {-197, -191}) { // two trusses
            for (int x = WX0 + 1; x < WX1; x++) put(x, WCORN, z, c(BEAM, 0));
            for (int y = WCORN + 1; y < WCORN + 6; y++) put(mid, y, z, c(BEAM, 2));
            put(WX0 + 1, WTOP, z, c(BRACKET, E));
            put(WX1 - 1, WTOP, z, c(BRACKET, W));
        }
        // the stair along the court wall, open timber: two flights two wide with a landing between, its well railed above
        fill(WX1 - 2, G1, -187, WX1 - 1, G1, -186, AIR);
        flight(0, F + 1, -192, S, 3, WX1 - 2, WX1 - 1, 1);
        for (int x = WX1 - 2; x <= WX1 - 1; x++)
            for (int z = -189; z <= -188; z++) {
                put(x, F + 3, z, c(PLANK_SLAB, 0, 1));
                if (z == -188 && x == WX1 - 2) tall("landing_post", x, F + 1, z, N, 2, STANDS);
                if (x == WX1 - 2) rail(x, F + 4, z, W);
            }
        flight(0, F + 4, -187, S, 3, WX1 - 2, WX1 - 1, 1);
        for (int z = -187; z <= -185; z++) put(WX1 - 3, G1 + 1, z, c(RAIL, 1));
        for (int x = WX1 - 2; x <= WX1 - 1; x++) put(x, G1 + 1, -188, c(RAIL, 0));
        newel(WX1 - 2, F + 1, -193, S, W);
        leaf("door", WX1, F + 1, -196, N, 0, 2); // to the cloister walk
        int fy = F + 1, gy = G1 + 1;
        // lamps on the walls between the windows on both floors, over the stair, and down the middle of the ground floor
        for (int z : new int[] {-203, -197, -191, -185}) if (!east || z != -203) set("pier_lamp", WX0 + 1, F + 3, z, E, 0, LEANS);
        for (int z : new int[] {-204, -198, -184}) set("pier_lamp", WX1 - 1, F + 3, z, W, 0, LEANS);
        set("pier_lamp", WX1 - 1, F + 4, -193, W, 0, LEANS);
        set("pier_lamp", WX1 - 1, G1 + 2, -186, W, 0, LEANS);
        for (int z : new int[] {-197, -191}) {
            set("pier_lamp", WX0 + 1, G1 + 4, z, E, 0, LEANS);
            set("pier_lamp", WX1 - 1, G1 + 4, z, W, 0, LEANS);
        }
        for (int x : new int[] {WX0 + 3, WX1 - 3}) set("pier_lamp", x, G1 + 3, WZ0 + 1, S, 0, LEANS);
        for (int x : new int[] {WX0 + 3, WX1 - 4}) set("pier_lamp", x, G1 + 3, -183, N, 0, LEANS);
        for (int z : new int[] {-202, -199, -196, -192, -186}) set("hanging_lamp", mid, G1 - 1, z, N, 0, HUNG);
        if (!east) {
            for (int x = WX0 + 1; x < WX1; x++) // the screen between scriptorium and bindery
                for (int y = F + 1; y < G1; y++) if (Math.abs(x - mid) > 1 || y > F + 3) put(x, y, -194, PANEL);
            // the scriptorium: three writing desks at the west windows, a sorting table, the ink shelf
            for (int k = 0; k < 3; k++) set("scribe_desk", WX0 + 1, fy, -191 + 3 * k, E);
            set("stool", WX0 + 2, fy, -185, N);
            table(mid, fy, -190, false, E);
            set("stool", mid + 1, fy, -189, N);
            set("ink_shelf", WX0 + 1, fy + 1, -183, E, 0, LEANS);
            set("book_pile", mid - 1, fy, -186, N, 2, STANDS);
            // the bindery: the press, the sewing frame, the glue on its stove, paper and hides, a bench
            set("binding_press", WX0 + 2, fy, -200, E);
            set("sewing_frame", mid, fy, -199, N);
            set("paper_stack", WX1 - 2, fy, -203, N);
            set("glue_pot", WX0 + 2, fy, -203, N);
            set("chest", WX0 + 1, fy, -197, E);
            run("reading_table", WX1 - 3, fy, -201, 3, false, W, STANDS);
            set("book_pile", WX1 - 2, fy, -198, N, 0, STANDS);
            // the map room above: two chart tables, racks of rolled maps between the windows, the great globe, the realm's map on the wall
            run("map_table", mid - 1, gy, -200, 3, true, N, STANDS);
            run("map_table", mid - 1, gy, -194, 3, true, S, STANDS);
            set("chair", mid, gy, -193, N);
            for (int z : new int[] {-197, -196, -191, -190}) tall("scroll_rack", WX0 + 1, gy, z, E, 2, LEANS);
            tall("great_globe", mid + 2, gy, -203, N, 2, STANDS);
            for (int i = 0; i < 4; i++) set("wall_map", WX1 - 1, gy + 1 + i % 2, i < 2 ? -196 : -197, W, i, LEANS);
            set("card_index", WX0 + 1, gy, -184, E);
            set("armchair", WX0 + 2, gy, -186, E);
            set("book_pile", mid + 1, gy, -202, N, 2, STANDS);
            for (int z : new int[] {-197, -191}) tall("chandelier", mid, WTOP - 1, z, N, 2, HUNG);
            return;
        }
        // the east wing. The archive: its presses, a table, racks, a chest; the stair down to the strongroom
        for (int z = -203; z <= -198; z++)
            for (int x : new int[] {WX0 + 1, WX0 + 4, WX1 - 4}) if (z != -200) shelf(x, F + 1, z, x == WX0 + 1 ? E : x == WX0 + 4 ? W : E, 4);
        cellar(mid);
        table(WX0 + 2, fy, -190, false, E);
        set("stool", WX0 + 3, fy, -189, N);
        for (int z : new int[] {-197, -196}) tall("scroll_rack", WX0 + 1, fy, z, E, 2, LEANS);
        set("chest", WX0 + 1, fy, -192, E);
        set("card_index", WX0 + 1, fy, -184, E);
        for (int x : new int[] {WX0 + 2, WX1 - 2}) set("hanging_lamp", x, G1 - 1, -203, N, 0, HUNG);
        tall2("lamp_standard", WX1 - 3, fy, -189);
        // above: the lecture room behind its screen, raked in two tiers toward the lecturer's desk and the slate board
        for (int x = WX0 + 1; x < WX1; x++)
            for (int y = G1 + 1; y <= WCORN + Math.min(x - WX0, WX1 - x); y++) if (x != mid || y > G1 + 3) put(x, y, -193, PANEL);
        fill(WX0 + 1, gy, -197, WX1 - 1, gy, -194, PLANKS);
        put(mid, gy, -193, c(PLANK_STAIR, N)); // a step up in the doorway, three down to the floor
        for (int x = mid - 1; x <= mid + 1; x++) put(x, gy, -198, c(PLANK_STAIR, S));
        for (int z : new int[] {-201, -199, -196, -194})
            for (int x : new int[] {WX0 + 1, WX1 - 4}) run("lecture_bench", x, z > -198 ? gy + 1 : gy, z, 4, true, N, STANDS);
        run("slate_board", WX0 + 1, gy, WZ0 + 1, 3, true, S, LEANS);
        set("lecture_desk", mid, gy, -203, S);
        for (int x : new int[] {WX0 + 3, mid, WX1 - 3}) set("hanging_lamp", x, WTOP, -197, N, 0, HUNG);
        // and the librarian's study
        pair("study_desk", WX0 + 3, gy, -188, true, N, STANDS);
        set("chair", WX0 + 3, gy, -187, N);
        for (int z : new int[] {-185, -184}) tall("glazed_case", WX0 + 1, gy, z, E, 2, LEANS);
        set("chest", WX0 + 1, gy, -191, E);
        set("armchair", mid + 1, gy, -190, W);
        tall("clock", mid, gy, -183, N, 2, LEANS);
        set("bust", WX0 + 1, gy, -183, E, 1, STANDS);
        tall("chandelier", mid, WTOP - 1, -191, N, 2, HUNG);
    }

    /**
     * Under the archive: a stair three wide down the wing's middle to a strongroom under one round vault of the loggia's
     * stones, behind a wall with a doorway for its iron door.
     */
    private void cellar(int mid) {
        for (int j = 0; j < 8; j++) { // eight treads from the archive's floor down
            int z = -185 - j, y = F - j;
            for (int x = mid - 2; x <= mid + 2; x++) {
                boolean cheek = Math.abs(x - mid) == 2;
                fill(x, -5, z, x, cheek ? Math.min(F - 1, y + 3) : y - 1, z, BRICK);
                if (cheek) continue;
                put(x, y, z, c(STAIR, S));
                fill(x, y + 1, z, x, Math.min(j >= 1 && j <= 3 ? F : F - 1, y + 3), z, AIR);
                if (y + 4 <= 0) put(x, y + 4, z, BRICK);
            }
        }
        for (int z = -188; z <= -186; z++) {
            put(mid - 2, F + 1, z, c(RAIL, 1));
            put(mid + 2, F + 1, z, c(RAIL, 1));
        }
        for (int x = mid - 1; x <= mid + 1; x++) put(x, F + 1, -189, c(RAIL, 0));
        for (int z = WZ0; z <= -193; z++)
            for (int x = mid - 3; x <= mid + 3; x++) {
                boolean wall = Math.abs(x - mid) == 3 || z == WZ0, door = z == -193;
                fill(x, -5, z, x, 0, z, BRICK);
                if (wall || door && Math.abs(x - mid) > 1) continue;
                put(x, -5, z, c(PAVE, 1));
                fill(x, -4, z, x, door ? -2 : -3, z, AIR);
                if (door) continue;
                int t = x - mid;
                put(x, -2, z, Math.abs(t) == 2 ? c(ARCH, t < 0 ? W : E, HAUNCH) : AIR);
                if (Math.abs(t) < 2) put(x, -1, z, c(ARCH, t <= 0 ? W : E, t == 0 ? CROWN : SHOULDER));
            }
        set("pier_lamp", mid - 1, 2, -189, E, 0, LEANS); // over the stair down
        for (int z : new int[] {-202, -197}) set("hanging_lamp", mid, -2, z, N, 0, HUNG);
        leaf("strongroom_door", mid - 1, -4, -193, W, 0, 1, 2);
        leaf("strongroom_door", mid + 1, -4, -193, E, 0, 1, 2);
        for (int z : new int[] {-203, -200, -197}) {
            set("strongbox", mid - 2, -4, z, E);
            set("strongbox", mid + 2, -4, z, W);
        }
        set("chest", mid - 2, -4, -195, E);
        set("chained_book", mid, -4, WZ0 + 1, S, 0, LEANS);
    }

    // ------------------------------------------------------------------------------------------------ the turret

    /** Whether (dx, dz) from the turret's middle is inside its eight-sided shell; inside its walls. */
    static boolean shell(int dx, int dz) {
        return Math.abs(dx) <= 4 && Math.abs(dz) <= 4 && Math.abs(dx) + Math.abs(dz) <= 6;
    }

    static boolean room(int dx, int dz) {
        return Math.abs(dx) <= 3 && Math.abs(dz) <= 3 && Math.abs(dx) + Math.abs(dz) <= 5;
    }

    /** The stair's twelfth of a turn at (dx, dz), 0 at the west landing. */
    static int twelfth(int dx, int dz) {
        return Math.floorMod((int) Math.round((Math.atan2(dz, dx) - Math.PI) / (Math.PI / 6)), 12);
    }

    /**
     * The stair turret: a stone newel three across, a stair two wide winding round it half a block a twelfth of a turn
     * (so every turn is a storey and every landing lies west, at the hall's doors), slit windows, and on top the
     * observatory: a lantern of eight windows under a low copper cap with an armillary sphere on its point.
     */
    private void turret() {
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = -5; dz <= 5; dz++) {
                int x = TX + dx, z = TZ + dz;
                double rho = Math.max(Math.max(Math.abs(dx), Math.abs(dz)), (Math.abs(dx) + Math.abs(dz)) * 4 / 6.0);
                int ring = (int) Math.ceil(rho - 1e-9);
                if (ring <= 5) { // the cap: a half block up a ring, a whole block and the sphere's stem on the point
                    int half = 5 - ring;
                    if (ring == 0) {
                        put(x, LANTERN + 6 + half / 2, z, COPPER);
                        put(x, LANTERN + 7 + half / 2, z, c(ARMILLARY, 0));
                        put(x, LANTERN + 8 + half / 2, z, c(ARMILLARY, 1));
                    } else put(x, LANTERN + 6 + half / 2, z, c(COPPER_SLAB, 0, half & 1));
                }
                if (!shell(dx, dz)) continue;
                boolean core = Math.abs(dx) <= 1 && Math.abs(dz) <= 1, flat = Math.abs(dx) + Math.abs(dz) <= 5 && (Math.abs(dx) == 4 || Math.abs(dz) == 4);
                if (!room(dx, dz)) {
                    for (int y = 1; y <= LANTERN + 5; y++)
                        put(x, y, z, y <= F ? c(PLINTH, y == F ? 2 : y == 1 ? 0 : 1) : y == G1 || y == CORN || y == LANTERN ? STRING : y == LANTERN + 5 ? CORNICE : ASHLAR);
                    boolean slit = flat && (dx == 0 || dz == 0) && dx != -4;
                    if (slit) for (int L = F; L < LANTERN; L += 6) fill(x, L + 3, z, x, L + 4, z, c(GLASS, dz == 0 ? 1 : 0));
                    continue;
                }
                fill(x, 1, z, x, F - 1, z, BRICK);
                if (core) {
                    fill(x, F, z, x, LANTERN, z, ASHLAR);
                    continue;
                }
                int s = twelfth(dx, dz);
                if (s > 0) fill(x, F, z, x, F + (s - 1) / 2, z, ASHLAR); // the first turn stands on a solid foot
                for (int L = F; L < LANTERN; L += 6) {
                    if (s == 0) put(x, L, z, DRESSED);
                    else if (s % 2 == 1) put(x, L + 1 + s / 2, z, c(SLAB, 0));
                    else put(x, L + s / 2, z, c(SLAB, 0, 1));
                }
                if (s == 0 || s <= 6) put(x, LANTERN, z, DRESSED); // the lantern's floor, open over the last of the stair
            }
        for (int f = 0; f < 4; f++) { // the lantern's windows on the four straight sides; on the four slanting ones a narrow light
            boolean alongX = f % 2 == 0;
            int x = TX + (f == 1 ? 4 : f == 3 ? -4 : 0), z = TZ + (f == 0 ? -4 : f == 2 ? 4 : 0);
            window(x, LANTERN + 1, z, alongX, 2, true);
        }
        for (int[] d : new int[][] {{3, 3}, {3, -3}, {-3, 3}, {-3, -3}}) fill(TX + d[0], LANTERN + 2, TZ + d[1], TX + d[0], LANTERN + 3, TZ + d[1], POST);
        for (int L = F; L < LANTERN; L += 6) { // lamps on the newel, at each landing and half a turn on
            set("pier_lamp", TX - 2, L + 3, TZ, W, 0, LEANS);
            if (L + 7 < LANTERN) set("pier_lamp", TX + 2, L + 7, TZ, E, 0, LEANS);
        }
        for (int L : new int[] {F, G1, G2}) {
            fill(HX1, L + 1, TZ, HX1, L + 2, TZ, AIR);
            leaf("door", HX1, L + 1, TZ, N, 0, 2);
        }
        // the observatory: the telescope on the newel's head, the armillary, a chart table, a stool, a lamp under the cap
        tall("telescope", TX, LANTERN + 1, TZ, N, 2, STANDS);
        set("armillary", TX, LANTERN + 1, TZ - 2, N);
        set("map_table", TX + 2, LANTERN + 1, TZ - 1, N);
        set("stool", TX - 2, LANTERN + 1, TZ - 2, N);
        set("book_pile", TX - 2, LANTERN + 1, TZ - 1, E, 1, STANDS);
        set("hanging_lamp", TX + 1, LANTERN + 7, TZ, N, 0, HUNG);
        set("pier_lamp", TX + 3, LANTERN + 3, TZ + 2, W, 0, LEANS);
        set("pier_lamp", TX - 3, LANTERN + 3, TZ - 2, E, 0, LEANS);
        set("pier_lamp", TX + 2, LANTERN + 3, TZ - 3, S, 0, LEANS);
        set("pier_lamp", TX - 2, LANTERN + 3, TZ + 3, N, 0, LEANS);
        set("pier_lamp", TX + 3, LANTERN - 1, TZ + 1, W, 0, LEANS);
    }
}
