package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Order Hall's house as pure geometry (docs/capital-plan.md, "Order Hall: bygget"): every block as a plan position, a
 * height over the plot's ground block and a material code. No game types, so it is run and drawn outside the game;
 * {@link CapitalOrders} turns the codes into blocks, {@link CapitalOrdersGrounds} lays what lies round the house.
 * <p>
 * A guild hall: an ironstone ground storey with buff dressings and round-arched windows, a black-and-white timber storey
 * over it, a steep green-tiled roof with a belfry on the ridge, the north gable jettied toward the Great Square with the
 * great door and the city's order seal. Inside, the hall of guild booths open to its roof trusses, the great order board,
 * the pickup counter and store, the hall master's office, the couriers' room and the guild chamber on the gallery.
 */
final class CapitalOrdersShape {
    interface Out {
        void put(int x, int y, int z, int code);
    }

    record Piece(String name, int x0, int z0, int x1, int z1, Consumer<CapitalOrdersShape> build) {}

    /** A piece of the furniture where it is set: what (without "castle_"), the cell, the way its front looks, its part, what holds it. */
    record Spot(String what, int x, int y, int z, int facing, int part, int hold) {}

    /** What holds a piece: the floor under it, the wall behind it, what is over it, or nothing the tests ask for. */
    static final int STANDS = 0, LEANS = 1, HUNG = 2, FREE = 3;

    // materials; a code is material | a << 8 | b << 12 | c << 16 | d << 20
    static final int AIR = 0, STONE = 1, DRESSED = 2, SLAB = 3, STAIR = 4, ARCH = 5, FRAME = 6, BEAM = 7, PLASTER = 8, FLOOR = 9, PLANKS = 10, PSLAB = 11,
            TILE = 12, TSTAIR = 13, TSLAB = 14, GLASS = 15, CASE = 16, LOUVRE = 17, FINIAL = 18, FLAG = 19, COBBLE = 20, LOG = 21, LEAF = 22, COARSE = 23, FURN = 24, BARGE = 25;
    /** Facings: 0 north, 1 east, 2 south, 3 west. */
    static final int N = 0, E = 1, S = 2, W = 3;
    static final int[][] DIR = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    /** A beam's axis (a of BEAM). */
    static final int AX = 0, AY = 1, AZ = 2;
    /** An arch stone's kind (b of ARCH), as the Bank's. */
    static final int CROWN = 0, SHOULDER = 1, HAUNCH = 2, WHAUNCH = 3, WSHOULDER = 4, WCROWN = 5;
    /** The furniture (a FURN code is FURN | index << 8 | facing << 16 | part << 18): the hall's own, then the craft wares and the street's. */
    static final String[] F_SET = {"order_booth_post", "order_booth_canopy", "order_booth_sign", "order_booth_sign_b", "order_booth_sign_c", "order_booth_screen",
            "order_counter", "order_stool", "order_shield", "order_shield_b", "order_shield_c", "order_banner", "order_board", "order_board_b", "order_board_c",
            "order_board_d", "order_pickup_counter", "order_parcel_shelf", "order_parcels", "order_sealing_desk", "order_ledger_shelf", "order_master_desk",
            "order_master_chair", "order_chair", "order_bench", "order_chandelier", "order_lantern", "order_hanging_lantern", "order_courier_cart",
            "order_notice_post", "order_pigeonholes", "order_satchels", "order_mail_sacks", "order_seal", "order_seal_b", "order_seal_c", "order_roof_boards",
            "order_brace", "order_chamber_table", "order_rail", "order_door", "order_chest",
            "craft_bar_rack", "craft_anvil", "craft_tool_rack", "craft_grindstone", "craft_barrel_new", "craft_hoop_rack", "craft_plank_stack", "craft_sawhorse",
            "craft_cloth_bolts", "craft_wool_baskets", "craft_skein_rack", "craft_dye_vat", "craft_pot_shelf", "craft_pots", "craft_candle_shelf", "craft_candle_rack",
            "craft_glass_shelf", "craft_cullet", "craft_boot_rack", "craft_cobbler_bench", "craft_key_board", "craft_lock_bench",
            "street_lamp_post", "street_planter", "street_handcart", "street_trough", "street_hitching_post", "street_crates", "street_barrels", "market_bell"};

    /** The house's outer walls, its middle line; heights: the floor, the stone storey's band, the gallery's floor, the wall plate, the ridge. */
    static final int X0 = -128, X1 = -106, Z0 = 176, Z1 = 206, XC = -117;
    static final int FL = 1, BAND = 7, GF = 7, PLATE = 12, RIDGE = 23;
    /** The booths: the first one's north cell, the cells of the west row (back, clerk, counter) and the east row. */
    static final int BZ = 177, WB = -127, WK = -126, WC = -125, EB = -107, EK = -108, EC = -109;
    /** The screen across the hall's south end, the partitions behind it (office | store | couriers). */
    static final int SZ = 198, PW = -122, PE = -112;
    /** The trusses' rows: on the piers, every fourth row. */
    static final int[] TRUSS = {180, 184, 188, 192, 196, 200, 204};
    /** The guilds by booth: west row north to south, then east row; their mark (the craft signs' index). */
    static final int[] GUILD = {0, 1, 2, 3, 4, 7, 5, 6, 8, 9};
    static final String[] GUILD_NAME = {"smith", "cooper", "joiner", "weaver", "dyer", "potter", "chandler", "glassblower", "cobbler", "locksmith"};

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

    /** Whether (x, z) is inside the house's outer walls. */
    static boolean inside(int x, int z) {
        return x > X0 && x < X1 && z > Z0 && z < Z1;
    }

    /** The roof's tile row over x: the height of its stair (the ridge cell at XC). */
    static int roofY(int x) {
        return x < XC ? PLATE + (x - (X0 - 1)) : x > XC ? PLATE + ((X1 + 1) - x) : RIDGE;
    }

    private final Out out;
    private int[] box;
    private int g;
    /** Writes outside the piece's box (lost in the game), and all writes. */
    int astray, writes;
    /** The places this piece set furniture. */
    final List<Spot> spots = new ArrayList<>();

    CapitalOrdersShape(Out out) {
        this.out = out;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("order shell", X0 - 1, Z0 - 2, X1 + 1, Z1 + 1, CapitalOrdersShape::shell));
        l.add(new Piece("order fronts", X0 - 1, Z0 - 2, X1 + 1, Z1 + 1, CapitalOrdersShape::fronts));
        l.add(new Piece("order roof", X0 - 1, Z0 - 3, X1 + 1, Z1 + 2, CapitalOrdersShape::roof));
        l.add(new Piece("order trusses", X0, Z0, X1, Z1, CapitalOrdersShape::trusses));
        l.add(new Piece("order booths", X0, Z0, X1, Z1, CapitalOrdersShape::booths));
        l.add(new Piece("order hall", X0, Z0, X1, Z1, CapitalOrdersShape::hall));
        l.add(new Piece("order rooms", X0, Z0, X1, Z1, CapitalOrdersShape::rooms));
        l.add(new Piece("order gallery", X0, Z0, X1, Z1, CapitalOrdersShape::gallery));
        l.add(new Piece("order lights", X0 - 1, Z0 - 2, X1 + 1, Z1 + 1, CapitalOrdersShape::lights));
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

    /** The city's order seal, 3 x 3, its middle at (x, z) and bottom row at y, on the wall behind it. */
    void seal(int x, int y, int z, int facing) {
        int[] q = col(x, z, facing, -1);
        cells(new String[] {"order_seal", "order_seal_b", "order_seal_c"}, 3, 3, q[0], y, q[1], facing, LEANS);
    }

    /** A chandelier at y hung by its chain from what is over {@code top - 1}. */
    void chandelier(int x, int y, int z, int top) {
        int[] parts = new int[top - y];
        parts[0] = 1;
        tall("order_chandelier", x, y, z, N, HUNG, parts);
    }

    // ------------------------------------------------------------------------------------------------ openings

    /** The head of a round arch five wide through a wall along x (or z), its middle at (x, z). */
    void arch5(int x, int y, int z, boolean alongX) {
        int lo = alongX ? W : N, hi = alongX ? E : S, dx = alongX ? 1 : 0, dz = 1 - dx;
        put(x - 2 * dx, y, z - 2 * dz, c(ARCH, lo, HAUNCH));
        put(x + 2 * dx, y, z + 2 * dz, c(ARCH, hi, HAUNCH));
        for (int t = -1; t <= 1; t++) put(x + dx * t, y, z + dz * t, AIR);
        put(x - dx, y + 1, z - dz, c(ARCH, lo, SHOULDER));
        put(x, y + 1, z, c(ARCH, lo, CROWN));
        put(x + dx, y + 1, z + dz, c(ARCH, hi, SHOULDER));
    }

    /** A round-headed opening three wide, its middle at (x, z): {@code rows} rows of the pane from y, then its head. */
    void window(int x, int y, int z, boolean alongX, int rows, int pane) {
        int lo = alongX ? W : N, hi = alongX ? E : S, dx = alongX ? 1 : 0, dz = 1 - dx;
        for (int r = 0; r < rows; r++)
            for (int t = -1; t <= 1; t++) put(x + dx * t, y + r, z + dz * t, pane);
        put(x - dx, y + rows, z - dz, c(ARCH, lo, WHAUNCH));
        put(x, y + rows, z, pane);
        put(x + dx, y + rows, z + dz, c(ARCH, hi, WHAUNCH));
        put(x - dx, y + rows + 1, z - dz, c(ARCH, lo, WSHOULDER));
        put(x, y + rows + 1, z, c(ARCH, lo, WCROWN));
        put(x + dx, y + rows + 1, z + dz, c(ARCH, hi, WSHOULDER));
    }

    static int glass(boolean alongX) {
        return c(GLASS, alongX ? 0 : 1);
    }

    /** A frame block: bay pattern p, its u along the wall and v down from the plate, the wall along x or z. */
    static int frame(int p, int u, int v, boolean alongX) {
        return FRAME | p << 8 | Math.floorMod(u, 4) << 12 | Math.floorMod(v, 4) << 16 | (alongX ? 0 : 1) << 20;
    }

    /** A leaded casement looking {@code out}, lit from within or not, its upper or lower half. */
    static int casement(int out, boolean lit, boolean upper) {
        return CASE | out << 8 | (lit ? 1 : 0) << 12 | (upper ? 1 : 0) << 16;
    }

    // ------------------------------------------------------------------------------------------------ the shell

    /** The frame's bay pattern in a wall along z (by its row) or along x (by its column): window bays, quatrefoils and herringbone. */
    static int sideBay(int z) {
        int b = Math.floorDiv(z - Z0, 4);
        return b % 2 == 0 ? 1 : b % 4 == 1 ? 0 : 2;
    }

    static int gableBay(int x) {
        int b = Math.floorDiv(x + 125, 4); // bays from the post at x -125: -1 (-128..-126) .. 4 (-109..-106)
        return b == 0 || b == 3 ? 1 : 0;
    }

    /**
     * The walls: an ironstone storey on a dressed plinth with quoins and a band, the black-and-white frame over it to the
     * plate, posts at the corners; the floor; the gables (the north one jettied a block toward the square).
     */
    private void shell() {
        for (int x = X0 + 1; x < X1; x++)
            for (int z = Z0 + 1; z < Z1; z++) {
                put(x, 0, z, STONE);
                put(x, FL, z, c(FLOOR, floor(x, z)));
            }
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                boolean wx = x == X0 || x == X1, wz = z == Z0 || z == Z1;
                if (!wx && !wz) continue;
                boolean corner = wx && wz;
                put(x, 0, z, DRESSED);
                put(x, 1, z, DRESSED);
                fill(x, 2, z, x, BAND - 1, z, STONE);
                put(x, BAND, z, DRESSED);
                // quoins: the corner stone whole, its neighbours along both faces long and short in turn
                boolean nearCorner = (x == X0 + 1 || x == X1 - 1) && wz || (z == Z0 + 1 || z == Z1 - 1) && wx;
                for (int y = 2; y < BAND; y++) if (corner || nearCorner && y % 2 == 0) put(x, y, z, DRESSED);
                if (corner) {
                    fill(x, BAND + 1, z, x, PLATE - 1, z, c(BEAM, AY));
                    for (int[] d : new int[][] {{x == X0 ? -1 : 1, 0}, {0, z == Z0 ? -1 : 1}, {x == X0 ? -1 : 1, z == Z0 ? -1 : 1}}) {
                        put(x + d[0], 1, z + d[1], DRESSED);
                        put(x + d[0], BAND, z + d[1], DRESSED);
                    }
                    continue;
                }
                for (int y = BAND + 1; y < PLATE; y++) put(x, y, z, wz ? frame(gableBay(x), x + 125, PLATE - 1 - y, true) : frame(sideBay(z), z - Z0, PLATE - 1 - y, false));
                int ox = x == X0 ? -1 : x == X1 ? 1 : 0, oz = z == Z0 ? -1 : z == Z1 ? 1 : 0, back = oz < 0 ? S : oz > 0 ? N : ox < 0 ? E : W;
                put(x + ox, 1, z + oz, c(STAIR, back, 0));    // the chamfered plinth
                put(x + ox, BAND, z + oz, c(STAIR, back, 1)); // the band
            }
        // the window bays' casements (u 1..2 of rows v 1..2), half of them lit
        for (int z = Z0 + 1; z < Z1; z++)
            if (sideBay(z) == 1 && Math.floorMod(z - Z0, 4) >= 1 && Math.floorMod(z - Z0, 4) <= 2)
                for (int x : new int[] {X0, X1}) {
                    boolean lit = Math.floorMod(Math.floorDiv(z - Z0, 4) + (x == X0 ? 1 : 0), 2) == 0;
                    put(x, PLATE - 3, z, casement(x == X0 ? W : E, lit, false));
                    put(x, PLATE - 2, z, casement(x == X0 ? W : E, lit, true));
                }
        for (int x = X0 + 1; x < X1; x++)
            if (gableBay(x) == 1 && Math.floorMod(x + 125, 4) >= 1 && Math.floorMod(x + 125, 4) <= 2)
                for (int z : new int[] {Z0, Z1}) {
                    put(x, PLATE - 3, z, casement(z == Z0 ? N : S, true, false));
                    put(x, PLATE - 2, z, casement(z == Z0 ? N : S, true, true));
                }
        // the wall plates on the long walls, the plates on the gable walls
        for (int z = Z0; z <= Z1; z++) {
            put(X0, PLATE, z, c(BEAM, AZ));
            put(X1, PLATE, z, c(BEAM, AZ));
        }
        for (int x = X0 + 1; x < X1; x++) {
            put(x, PLATE, Z0, c(BEAM, AX));
            put(x, PLATE, Z1, c(BEAM, AX));
        }
        gables();
    }

    /**
     * The gables: the north one stands a block out on its bressumer (joist ends under it), the south one flush; each filled
     * with the frame in storeys of four rows up to the roof's rake, window bays in the lowest, herringbone and quatrefoils above.
     */
    private void gables() {
        for (int x = X0 - 1; x <= X1 + 1; x++) put(x, PLATE, Z0 - 1, c(BEAM, AX)); // the bressumer
        for (int x = X0; x <= X1; x += 2) put(x, PLATE - 1, Z0 - 1, c(STAIR, S, 1)); // joist ends, moulded, under it
        for (int x = X0; x <= X1; x++) {
            int top = roofY(x) - 1;
            for (int y = PLATE + 1; y <= top; y++) {
                int band = (y - PLATE - 1) / 4, v = Math.floorMod(PLATE + 4 - y, 4);
                int p = band == 0 ? gableBay(x) : band == 1 ? 2 : 0;
                put(x, y, Z0 - 1, frame(p, x + 125, v, true));
            }
            for (int y = PLATE + 1; y <= top; y++) {
                int band = (y - PLATE - 1) / 4, v = Math.floorMod(PLATE + 4 - y, 4);
                put(x, y, Z1, frame(band == 0 ? 2 : band == 1 ? 0 : 2, x + 125, v, true));
            }
            if (gableBay(x) == 1 && Math.floorMod(x + 125, 4) >= 1 && Math.floorMod(x + 125, 4) <= 2) { // the gable's window pair
                put(x, PLATE + 2, Z0 - 1, casement(N, true, false));
                put(x, PLATE + 3, Z0 - 1, casement(N, true, true));
            }
        }
        // the gable's inner face over the plate of the frame storey is open to the hall: the north wall ends at the plate
    }

    /** The floor at a cell: pale flags in the nave with a dark border, oak boards in the booths and the rooms behind the screen. */
    static int floor(int x, int z) {
        if (z >= SZ) return z == SZ ? 1 : 2;
        if (x < WC + 1 || x > EC - 1) return 2;
        return x == WC + 1 || x == EC - 1 || z == Z0 + 1 || z == SZ - 1 ? 1 : 0;
    }

    // ------------------------------------------------------------------------------------------------ the fronts

    /**
     * The openings and their dressings: a round-arched window in each bay of the long walls high over the booths (a sill
     * under it), the north gable's great door with projecting jambs and a hood, the windows beside it, the order seal over
     * it under the jetty; the couriers' door to the yard; the guilds' shields along the fronts and their banners.
     */
    private void fronts() {
        for (int k = 0; k < 7; k++) {
            int z = Z0 + 2 + 4 * k;
            for (int x : new int[] {X0, X1}) {
                window(x, 4, z, false, 1, glass(false));
                int o = x == X0 ? -1 : 1;
                for (int t = -1; t <= 1; t++) put(x + o, 3, z + t, c(SLAB, 0, 1));
            }
        }
        // the north gable: the great door, five wide, round-headed; dressed jambs standing out, a hood over the arch
        for (int t = -2; t <= 2; t++) fill(XC + t, FL + 1, Z0, XC + t, FL + 4, Z0, AIR);
        for (int t = -2; t <= 2; t++) put(XC + t, FL, Z0, c(FLOOR, 1));
        arch5(XC, FL + 5, Z0, true);
        for (int t : new int[] {-3, 3}) {
            fill(XC + t, 1, Z0 - 1, XC + t, BAND - 1, Z0 - 1, DRESSED);
            put(XC + t, BAND, Z0 - 1, c(STAIR, S, 1));
        }
        for (int t = -2; t <= 2; t++) put(XC + t, BAND, Z0 - 1, c(STAIR, S, 1));
        for (int t = -2; t <= 2; t++) put(XC + t, 1, Z0 - 1, AIR); // the plinth's chamfer stops at the door
        seal(XC, BAND + 2, Z0 - 1, N);
        for (int x : new int[] {-124, -110}) {
            window(x, 3, Z0, true, 2, glass(true));
            for (int t = -1; t <= 1; t++) put(x + t, 2, Z0 - 1, c(SLAB, 0, 1));
        }
        // the south wall: a window for the office and one for the store
        for (int x : new int[] {-125, -117}) window(x, 3, Z1, true, 2, glass(true));
        // the couriers' door to the yard, a step down
        fill(X1, FL + 1, 200, X1, FL + 2, 200, AIR);
        put(X1, FL, 200, c(FLOOR, 2));
        // the guilds' shields: between the east windows, and either side of the great door
        for (int k = 0; k < 7; k++) shield(X1 + 1, 5, Z0 + 4 + 4 * k, E, GUILD[(k + 3) % 10]);
        shield(-121, 5, Z0 - 1, N, GUILD[0]);
        shield(-113, 5, Z0 - 1, N, GUILD[9]);
        shield(-127, 5, Z0 - 1, N, 11);
        shield(-107, 5, Z0 - 1, N, 10);
        // the guild banners at the north corners of the frame storey
        for (int x : new int[] {X0 + 1, X1 - 1}) tall("order_banner", x, BAND + 2, Z0 - 1, N, LEANS, x == X0 + 1 ? 0 : 2, x == X0 + 1 ? 1 : 3);
    }

    /** A guild's shield (its mark i) on the wall behind (x, z). */
    void shield(int x, int y, int z, int facing, int i) {
        set(i < 4 ? "order_shield" : i < 8 ? "order_shield_b" : "order_shield_c", x, y, z, facing, i % 4, LEANS);
    }

    // ------------------------------------------------------------------------------------------------ the roof

    /**
     * The roof: green tile stairs at 45 degrees from the eaves (a block out over the walls) to the ridge, a block out over
     * the gables (two over the jettied north one); the belfry on the ridge over the north bays: tile base, black posts,
     * louvres round a bell, a tile spire and a gilt finial.
     */
    private void roof() {
        for (int z = Z0 - 2; z <= Z1 + 1; z++) {
            for (int x = X0 - 1; x <= X1 + 1; x++) {
                int y = roofY(x);
                if (x == XC) {
                    put(x, y, z, TILE);
                    put(x, y + 1, z, c(TSLAB, 0, 0));
                } else put(x, y, z, c(TSTAIR, x < XC ? E : W, 0));
            }
        }
        // the gables' tarred bargeboards along the rakes, a finial on each apex
        for (int z : new int[] {Z0 - 3, Z1 + 2})
            for (int x = X0 - 1; x <= X1 + 1; x++)
                if (x != XC) put(x, roofY(x), z, c(BARGE, x < XC ? E : W));
        for (int z : new int[] {Z0 - 2, Z1 + 1}) put(XC, RIDGE + 1, z, FINIAL);
        // the belfry
        int bz = 182, by = RIDGE + 1;
        for (int x = XC - 1; x <= XC + 1; x++)
            for (int z = bz - 1; z <= bz + 1; z++) {
                put(x, by, z, TILE);
                boolean post = x != XC && z != bz;
                if (post) fill(x, by + 1, z, x, by + 3, z, c(BEAM, AY));
                else if (x != XC || z != bz) fill(x, by + 1, z, x, by + 3, z, LOUVRE);
                if (x == XC && z == bz) {
                    fill(x, by + 1, z, x, by + 2, z, AIR);
                    put(x, by + 3, z, c(BEAM, AX));
                }
                int f = z < bz ? S : z > bz ? N : x < XC ? E : W;
                put(x, by + 4, z, x == XC && z == bz ? TILE : c(TSTAIR, f, 0));
            }
        set("market_bell", XC, by + 2, bz, N, 0, HUNG);
        put(XC, by + 5, bz, TILE);
        put(XC, by + 6, bz, FINIAL);
    }

    // ------------------------------------------------------------------------------------------------ the trusses

    /**
     * The open roof over the hall: a tie beam on every pier row with a king post to the ridge beam, wall posts on corbels
     * and curved arch braces under the tie beam's ends; the boarded ceiling under the tiles, a common rafter every other
     * row, a principal over each truss.
     */
    private void trusses() {
        for (int z = Z0; z < Z1; z++) {
            boolean truss = java.util.Arrays.binarySearch(TRUSS, z) >= 0;
            for (int x = X0 + 1; x < X1; x++) {
                if (x == XC) continue;
                set("order_roof_boards", x, roofY(x) - 1, z, x < XC ? W : E, truss ? 2 : z % 2 == 0 ? 1 : 0, FREE);
            }
            put(XC, RIDGE - 1, z, c(BEAM, AZ)); // the ridge beam
            if (!truss) continue;
            fill(X0 + 1, PLATE, z, X1 - 1, PLATE, z, c(BEAM, AX));
            fill(XC, PLATE + 1, z, XC, RIDGE - 2, z, c(BEAM, AY));
            for (int s = 0; s < 2; s++) {
                int post = s == 0 ? X0 + 1 : X1 - 1, in = s == 0 ? 1 : -1, f = s == 0 ? E : W;
                put(post, BAND, z, c(STAIR, s == 0 ? W : E, 1));
                fill(post, BAND + 1, z, post, PLATE - 1, z, c(BEAM, AY));
                set("order_brace", post + in, PLATE - 2, z, f, 0, FREE);
                set("order_brace", post + in, PLATE - 1, z, f, 1, FREE);
                set("order_brace", post + 2 * in, PLATE - 1, z, f, 2, FREE);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the booths

    /** The x of booth row cells: back, clerk, counter (west row s 0, east row s 1). */
    static int bx(int s, int k) {
        return s == 0 ? new int[] {WB, WK, WC}[k] : new int[] {EB, EK, EC}[k];
    }

    /**
     * The ten booths, five along each long wall between the piers: the guild's wares against the wall, the clerk's place
     * with a stool, the counter, the hood over it on posts with the guild's sign standing on it, a lantern under the hood,
     * a screen between booths, the guild's shield on the pier.
     */
    private void booths() {
        for (int s = 0; s < 2; s++) {
            int f = s == 0 ? E : W, y = FL + 1;
            for (int k = 0; k < 5; k++) {
                int z0 = BZ + 4 * k, zp = z0 + 3, guild = s * 5 + k, mark = GUILD[guild];
                run("order_counter", bx(s, 2), y, s == 0 ? z0 : z0 + 1, 2, f, STANDS); // the third cell open: the clerk's way in
                set("order_stool", bx(s, 1), y, s == 0 ? z0 : z0 + 2, f);
                wares(guild, bx(s, 0), y, z0, f);
                set(mark < 4 ? "order_booth_sign" : mark < 8 ? "order_booth_sign_b" : "order_booth_sign_c", bx(s, 2), y + 4, z0 + 1, f, mark % 4, STANDS);
                set("order_hanging_lantern", bx(s, 2), y + 2, z0 + 1, f, 0, HUNG);
                tall("order_booth_post", bx(s, 2), y, zp, f, STANDS, 0, 1, 2);
                for (int i = 0; i < 2; i++) tall("order_booth_screen", bx(s, i), y, zp, N, STANDS, 0, 1);
                shield(bx(s, 0), y + 4, zp, f, mark);
            }
            run("order_booth_canopy", bx(s, 2), y + 3, BZ, 20, f, FREE);
        }
    }

    /** A guild's wares against the wall behind its booth (three cells from z0): the Craft Streets' own pieces. */
    private void wares(int guild, int x, int y, int z0, int f) {
        switch (guild) {
            case 0 -> { // smith: bar iron, the anvil under the tool board, the grindstone
                set("craft_bar_rack", x, y, z0, f, 0, LEANS);
                set("craft_anvil", x, y, z0 + 1, f);
                set("craft_tool_rack", x, y + 1, z0 + 1, f, 0, LEANS);
                set("craft_grindstone", x, y, z0 + 2, f);
            }
            case 1 -> { // cooper: barrels, the hoop rack
                set("craft_barrel_new", x, y, z0, f, 1, STANDS);
                set("craft_barrel_new", x, y, z0 + 1, f, 0, STANDS);
                set("craft_hoop_rack", x, y + 1, z0 + 1, f, 0, LEANS);
                set("craft_barrel_new", x, y, z0 + 2, f, 1, STANDS);
            }
            case 2 -> { // joiner: boards leaning, a sawhorse
                tall("craft_plank_stack", x, y, z0, f, STANDS, 0, 1);
                set("craft_sawhorse", x, y, z0 + 1, f);
                tall("craft_plank_stack", x, y, z0 + 2, f, STANDS, 0, 1);
            }
            case 3 -> { // weaver: bolts on shelves, baskets of wool
                tall("craft_cloth_bolts", x, y, z0, f, STANDS, 0, 1);
                set("craft_wool_baskets", x, y, z0 + 1, f);
                tall("craft_cloth_bolts", x, y, z0 + 2, f, STANDS, 0, 1);
            }
            case 4 -> { // dyer: skeins drying, a vat of madder
                tall("craft_skein_rack", x, y, z0, f, STANDS, 0, 1);
                set("craft_dye_vat", x, y, z0 + 1, f, 0, STANDS);
                tall("craft_skein_rack", x, y, z0 + 2, f, STANDS, 0, 1);
            }
            case 5 -> { // potter
                tall("craft_pot_shelf", x, y, z0, f, STANDS, 0, 1);
                set("craft_pots", x, y, z0 + 1, f, 0, STANDS);
                tall("craft_pot_shelf", x, y, z0 + 2, f, STANDS, 0, 1);
            }
            case 6 -> { // chandler
                tall("craft_candle_shelf", x, y, z0, f, STANDS, 0, 1);
                tall("craft_candle_rack", x, y, z0 + 1, f, STANDS, 0, 1);
                tall("craft_candle_shelf", x, y, z0 + 2, f, STANDS, 0, 1);
            }
            case 7 -> { // glassblower
                tall("craft_glass_shelf", x, y, z0, f, STANDS, 0, 1);
                set("craft_cullet", x, y, z0 + 1, f);
                tall("craft_glass_shelf", x, y, z0 + 2, f, STANDS, 0, 1);
            }
            case 8 -> { // cobbler: boots on racks, the bench
                tall("craft_boot_rack", x, y, z0, f, LEANS, 0, 0);
                set("craft_cobbler_bench", x, y, z0 + 1, f);
                tall("craft_boot_rack", x, y, z0 + 2, f, LEANS, 0, 0);
            }
            default -> { // locksmith: key boards, the bench
                tall("craft_key_board", x, y, z0, f, LEANS, 0, 0);
                set("craft_lock_bench", x, y, z0 + 1, f, 0, STANDS);
                tall("craft_key_board", x, y, z0 + 2, f, LEANS, 0, 0);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the hall

    /**
     * The nave: the great order board free-standing in its middle, benches before and behind it, the great door's leaves
     * folded back, the sealing desk and the ledger shelves by the pickup counter, banners high on the north wall.
     */
    private void hall() {
        int y = FL + 1;
        cells(new String[] {"order_board", "order_board_b", "order_board_c", "order_board_d"}, 5, 3, XC - 2, y, 187, N, STANDS);
        for (int x0 : new int[] {-122, -115}) {
            run("order_bench", x0, y, 183, 4, S, STANDS);
            run("order_bench", x0, y, 191, 4, N, STANDS);
        }
        for (int x : new int[] {XC - 4, XC - 3, XC + 3, XC + 4}) tall("order_door", x, y, Z0 + 1, S, LEANS, 0, 1, 2);
        run("order_sealing_desk", -114, y, 195, 3, N, STANDS);
        set("order_chair", -113, y, 196, N);
        for (int x : new int[] {-112, -111}) tall("order_ledger_shelf", x, y, SZ - 1, N, LEANS, 0, 1);
        for (int x : new int[] {-122, -112}) tall("order_banner", x, BAND + 2, Z0 + 1, S, LEANS, x == -122 ? 0 : 2, x == -122 ? 1 : 3);
        set("order_parcels", -123, y, SZ - 1, N, 2, STANDS);
        for (int x : new int[] {-126, -108}) tall("order_banner", x, y + 1, SZ - 1, N, LEANS, x == -126 ? 2 : 0, x == -126 ? 3 : 1); // on the screen's boards
    }

    // ------------------------------------------------------------------------------------------------ behind the screen

    /**
     * The screen of oak boards on black posts across the south end with the pickup counter in it; behind it the hall
     * master's office, the store of finished work and the couriers' room with the stair up to the gallery.
     */
    private void rooms() {
        int y = FL + 1;
        // the screen and the partitions: boards between posts, a head beam
        for (int x = X0 + 1; x < X1; x++) {
            boolean open = x >= -121 && x <= -113;
            if (!open) fill(x, y, SZ, x, GF - 2, SZ, PLANKS);
            put(x, GF - 1, SZ, c(BEAM, AX));
        }
        for (int x : new int[] {PW, PE}) fill(x, y, SZ, x, GF - 2, SZ, c(BEAM, AY));
        for (int z = SZ + 1; z < Z1; z++)
            for (int x : new int[] {PW, PE}) fill(x, y, z, x, GF - 1, z, z == Z1 - 1 || z == SZ + 3 ? c(BEAM, AY) : PLANKS);
        fill(-124, y, SZ, -124, y + 1, SZ, AIR);  // the office door
        fill(-110, y, SZ, -110, y + 1, SZ, AIR);  // the couriers' door
        // the pickup counter, the gap at its east end the storekeeper's way in
        run("order_pickup_counter", -121, y, SZ, 8, N, STANDS);
        // the store: parcel shelves round its walls, parcels and a chest between
        for (int x = -121; x <= -113; x++) tall("order_parcel_shelf", x, y, Z1 - 1, N, STANDS, 0, 1);
        for (int z = SZ + 2; z <= SZ + 5; z++) tall("order_parcel_shelf", -121, y, z, E, STANDS, 0, 1);
        for (int z = SZ + 2; z <= SZ + 5; z++) if (z != SZ + 3) tall("order_parcel_shelf", -113, y, z, W, STANDS, 0, 1);
        set("order_parcels", -119, y, 202, N, 0, STANDS);
        set("order_parcels", -118, y, 202, E, 1, STANDS);
        set("order_parcels", -116, y, 202, S, 3, STANDS);
        set("order_chest", -115, y, 202, N);
        // the hall master's office: his desk facing the door, chairs for callers, ledger shelves, a chest
        run("order_master_desk", -126, y, 202, 3, N, STANDS);
        set("order_master_chair", -126, y, 203, N);
        for (int x : new int[] {-126, -124}) set("order_chair", x, y, 200, S);
        for (int z = 200; z <= 203; z++) tall("order_ledger_shelf", WB, y, z, E, STANDS, 0, 1);
        set("order_chest", WB, y, 205, E);
        set("order_parcels", -123, y, 205, W, 1, STANDS);
        // the couriers' room: pigeonholes, satchels, sacks, a table
        for (int z = 200; z <= 202; z++) tall("order_pigeonholes", -111, y, z, E, STANDS, 0, 1);
        set("order_satchels", EB, y + 1, 202, W, 0, LEANS);
        set("order_mail_sacks", EB, y, SZ + 1, W);
        set("order_mail_sacks", EK, y, SZ + 1, S);
        set("order_chamber_table", -109, y, 202, N, 0, STANDS);
        // the stair up along the south wall, east to west, to the gallery's landing over the store's partition
        for (int i = 0; i < 5; i++) fill(EB - i, y, 204, EB - i, y + i, 205, PLANKS);
        // the gallery's floor over the south rooms, open over the stair
        for (int x = X0 + 1; x < X1; x++)
            for (int z = SZ; z < Z1; z++) if (!(x >= -111 && z >= 204)) put(x, GF, z, PLANKS);
    }

    // ------------------------------------------------------------------------------------------------ the gallery

    /** The guild chamber on the gallery: the long table with chairs, the warden's chair, a chest, ledgers, banners; the rail over the hall and round the stair. */
    private void gallery() {
        int y = GF + 1;
        run("order_rail", X0 + 1, y, SZ, X1 - X0 - 1, N, STANDS);
        run("order_rail", -111, y, 203, 5, S, STANDS);
        run("order_chamber_table", -122, y, 202, 8, N, STANDS);
        for (int x = -121; x <= -116; x += 2) {
            set("order_chair", x, y, 201, S);
            set("order_chair", x + 1, y, 203, N);
        }
        set("order_master_chair", -123, y, 202, E);
        set("order_chest", WB, y, Z1 - 1, N);
        for (int x : new int[] {-126, -125}) tall("order_ledger_shelf", x, y, Z1 - 1, N, STANDS, 0, 1);
        for (int x : new int[] {-120, -114}) tall("order_banner", x, y + 1, Z1 - 1, N, LEANS, x == -120 ? 0 : 2, x == -120 ? 1 : 3);
        seal(XC, y + 1, Z1 - 1, N);
    }

    // ------------------------------------------------------------------------------------------------ light

    /** Chandeliers from the tie beams, lanterns on the walls, hanging lanterns in the rooms under the gallery. */
    private void lights() {
        int y = FL + 1;
        for (int z : new int[] {184, 192}) for (int x : new int[] {-121, XC, -113}) chandelier(x, PLATE - 6, z, PLATE);
        chandelier(XC + 3, PLATE - 6, 188, PLATE);
        chandelier(XC - 3, PLATE - 6, 188, PLATE);
        chandelier(XC, PLATE - 6, 180, PLATE);
        set("order_hanging_lantern", -113, GF - 1, 199, N, 0, HUNG);
        set("order_hanging_lantern", -121, GF - 1, 200, N, 0, HUNG);
        set("order_lantern", WB, y + 2, 204, E, 0, LEANS);
        for (int x : new int[] {-120, -114}) set("order_hanging_lantern", x, GF - 1, 202, N, 0, HUNG);
        set("order_hanging_lantern", -110, GF - 1, 203, N, 0, HUNG);
        set("order_hanging_lantern", -108, GF - 1, 203, N, 0, HUNG);
        chandelier(-113, PLATE - 2, 204, PLATE);
        for (int x : new int[] {-122, -112}) set("order_lantern", x, y + 2, Z0 + 1, S, 0, LEANS);
        for (int x : new int[] {-119, -115}) set("order_lantern", x, GF - 1, SZ - 1, N, 0, LEANS);
        set("order_hanging_lantern", -124, GF - 1, 201, N, 0, HUNG);
        set("order_hanging_lantern", -117, GF - 1, 200, N, 0, HUNG);
        set("order_hanging_lantern", -117, GF - 1, 204, N, 0, HUNG);
        set("order_hanging_lantern", -109, GF - 1, 200, N, 0, HUNG);
        for (int x : new int[] {-118, -112}) chandelier(x, PLATE - 2, 200, PLATE);
        chandelier(-122, PLATE - 2, 204, PLATE);
        set("order_lantern", -127, GF + 3, 199, E, 0, LEANS);
        set("order_lantern", EB, GF + 3, 199, W, 0, LEANS);
        // outside: lanterns either side of the great door and at the couriers' door
        for (int x : new int[] {XC - 4, XC + 4}) set("order_lantern", x, FL + 3, Z0 - 1, N, 0, LEANS);
        set("order_lantern", X1 + 1, FL + 2, 201, E, 0, LEANS);
    }
}
