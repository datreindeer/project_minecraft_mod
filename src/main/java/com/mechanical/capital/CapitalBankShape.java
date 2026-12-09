package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Bank's house as pure geometry (docs/capital-plan.md, "Bank: bygget"): every block as a plan position, a height over
 * the plot's ground block and a material code. No game types, so it is run and drawn outside the game; {@link CapitalBank}
 * turns the codes into blocks, {@link CapitalBankGrounds} lays what lies round the house.
 * <p>
 * A square block of granite, rusticated below and smooth above, under a balustrade with urns; a portico of four fluted
 * columns before the east front; the banking hall in the middle under a low lead roof with a pediment to the street and
 * a glazed lantern; round it the exchange, the guard room, two stairs, the counting room, the receiving room, the records
 * room, the boardroom and the director's rooms; under it the vault behind its round door.
 */
final class CapitalBankShape {
    interface Out {
        void put(int x, int y, int z, int code);
    }

    record Piece(String name, int x0, int z0, int x1, int z1, Consumer<CapitalBankShape> build) {}

    /** A piece of the furniture where it is set: what (without "castle_"), the cell, the way its front looks, its part, what holds it. */
    record Spot(String what, int x, int y, int z, int facing, int part, int hold) {}

    /** What holds a piece: the floor under it, the wall behind it, what is over it, or nothing the tests ask for. */
    static final int STANDS = 0, LEANS = 1, HUNG = 2, FREE = 3;

    // materials; a code is material | a << 8 | b << 12 | c << 16
    static final int AIR = 0, RUSTIC = 1, STONE = 2, DRESSED = 3, SLAB = 4, STAIR = 5, CORNICE = 6, COLUMN = 7, ARCH = 8, RAKE = 9, LEAD = 10, LEAD_SLAB = 11,
            SLOPE = 12, MARBLE = 13, CEIL = 14, PANEL = 15, GRILLE = 16, GLASS = 17, PAVE = 18, FLAG = 19, COBBLE = 20, FAN = 21, LOG = 22, LEAF = 23, COARSE = 24, FURN = 25;
    /** Facings: 0 north, 1 east, 2 south, 3 west. */
    static final int N = 0, E = 1, S = 2, W = 3;
    static final int[][] DIR = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    /** An arch stone's kind (b of ARCH): of the five-wide round arch its crown, shoulder and haunch; of the three-wide one its haunch, shoulder and crown. */
    static final int CROWN = 0, SHOULDER = 1, HAUNCH = 2, WHAUNCH = 3, WSHOULDER = 4, WCROWN = 5;
    /** The furniture (a FURN code is FURN | index << 8 | facing << 16 | part << 18): the Bank's own, then a few of the street's. */
    static final String[] F_SET = {"bank_counter", "bank_grille", "bank_counter_gate", "bank_changer_table", "bank_chair", "bank_director_chair", "bank_bench",
            "bank_rate_board", "bank_desk", "bank_director_desk", "bank_ledger_shelf", "bank_records_table", "bank_cabinet", "bank_chandelier", "bank_sconce",
            "bank_lamp_standard", "bank_bollard", "bank_urn", "bank_balustrade", "bank_door", "bank_device", "bank_device_b", "bank_swag", "bank_vault_ring",
            "bank_vault_ring_b", "bank_vault_leaf", "bank_vault_leaf_b", "bank_vault_leaf_c", "bank_coin_chest", "bank_bar_stack", "bank_strongbox", "bank_deposit_wall",
            "bank_strong_cart", "bank_rack", "bank_guard_desk", "bank_council_table", "bank_stair_rail", "bank_planter", "bank_writing_desk",
            "bank_portrait", "bank_portrait_b", "bank_charter", "bank_charter_b", "bank_fireplace", "bank_fireplace_b", "bank_wainscot", "bank_rug",
            "street_crates", "street_hitching_post", "street_trough"};

    /** The house's outer walls; the hall's walls (its west wall is the west range's east wall); the inner walls of the north and south ranges. */
    static final int X0 = -156, X1 = -130, Z0 = 47, Z1 = 77, ZC = 62, XW = -148, HZ0 = 55, HZ1 = 69, XS = -142, XG = -136;
    /** Heights: the ground floor's floor, the upper floor, the ceilings, the main cornice, the vault's floor. */
    static final int FL = 2, UP = 12, TOP = 22, CORN = 23, VF = -6;
    /** The portico: its depth (x), its columns (z), the column row (x). */
    static final int PX0 = -129, PX1 = -125;
    static final int[] COLS = {55, 59, 65, 69};
    /** The vault stair's well: x, the top step's z (y 1) down to the foot (z, y VF). */
    static final int SX0 = -155, SX1 = -153, SZTOP = 65, SZFOOT = 58;
    /** The vault: its door in the hall's west wall line (z of the ring's middle), the vault room, the strong rooms. */
    static final int RZ = 52, VX0 = -147, VX1 = -136, VZ0 = 48, VZ1 = 56;
    /** The lantern's opening in the hall's ceiling. */
    static final int LX0 = -143, LX1 = -135, LZ0 = 59, LZ1 = 65;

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

    /** Whether (x, z) is inside the house's outer walls (walls not counted). */
    static boolean inside(int x, int z) {
        return x > X0 && x < X1 && z > Z0 && z < Z1;
    }

    /** Whether (x, z) is in the banking hall (walls not counted). */
    static boolean hall(int x, int z) {
        return x > XW && x < X1 && z > HZ0 && z < HZ1;
    }

    /** The hall roof's surface over z: its half slope's row y and kind, or the ridge (kind 2, a slab at y); null off it. */
    static int[] roof(int z) {
        if (z < HZ0 || z > HZ1) return null;
        int d = Math.min(z - HZ0, HZ1 - z);
        return d == 7 ? new int[] {CORN + 1 + 3, 2} : new int[] {CORN + 1 + d / 2, d % 2};
    }

    private final Out out;
    private int[] box;
    private int g;
    /** Writes outside the piece's box (lost in the game), and all writes. */
    int astray, writes;
    /** The places this piece set furniture. */
    final List<Spot> spots = new ArrayList<>();

    CapitalBankShape(Out out) {
        this.out = out;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("bank shell", X0 - 1, Z0 - 1, PX1 + 2, Z1 + 1, CapitalBankShape::shell));
        l.add(new Piece("bank front", X0 - 1, Z0 - 1, PX1 + 2, Z1 + 1, CapitalBankShape::front));
        l.add(new Piece("bank roof", X0 - 1, Z0 - 1, PX1 + 1, Z1 + 1, CapitalBankShape::roofs));
        l.add(new Piece("bank vault", X0 - 1, Z0 - 1, X1, Z1, CapitalBankShape::vault));
        l.add(new Piece("bank hall", XW, HZ0, X1, HZ1, CapitalBankShape::hallRoom));
        l.add(new Piece("bank rooms", X0, Z0, X1, Z1, CapitalBankShape::rooms));
        l.add(new Piece("bank upper floor", X0, Z0, X1, Z1, CapitalBankShape::upper));
        l.add(new Piece("bank lights", X0 - 1, Z0 - 1, PX1 + 1, Z1 + 1, CapitalBankShape::lights));
        return l;
    }

    /** Runs one piece into the sink; y is given over {@code ground}, the plot's ground block. */
    void run(Piece p, int ground) {
        box = new int[] {p.x0(), p.z0(), p.x1(), p.z1()};
        g = ground;
        p.build().accept(this);
    }

    private final java.util.Map<Long, Integer> last = new java.util.HashMap<>();

    /** What this piece last wrote at a cell, -1 nothing. */
    int s0(int x, int y, int z) {
        return last.getOrDefault(((long) x << 40) ^ ((long) (y & 0xFFFFF) << 20) ^ (z & 0xFFFFFL), -1);
    }

    void put(int x, int y, int z, int code) {
        if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) {
            astray++;
            return;
        }
        last.put(((long) x << 40) ^ ((long) (y & 0xFFFFF) << 20) ^ (z & 0xFFFFFL), code);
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

    /** A pedal for a long chain: a chandelier at y, its chain up to the ceiling under {@code top}. */
    void chandelier(int x, int y, int z, int top) {
        if (beam(x, top - 1, z)) top--; // hung from the beam
        int[] parts = new int[top - y];
        parts[0] = 1;
        tall("bank_chandelier", x, y, z, N, HUNG, parts);
    }

    // ------------------------------------------------------------------------------------------------ openings

    /** The head of a round arch five wide through a wall along x (or z), its middle at (x, z): the haunches in row y, the shoulders and crown over them. */
    void arch5(int x, int y, int z, boolean alongX) {
        int lo = alongX ? W : N, hi = alongX ? E : S, dx = alongX ? 1 : 0, dz = 1 - dx;
        put(x - 2 * dx, y, z - 2 * dz, c(ARCH, lo, HAUNCH));
        put(x + 2 * dx, y, z + 2 * dz, c(ARCH, hi, HAUNCH));
        for (int t = -1; t <= 1; t++) put(x + dx * t, y, z + dz * t, AIR);
        put(x - dx, y + 1, z - dz, c(ARCH, lo, SHOULDER));
        put(x, y + 1, z, c(ARCH, lo, CROWN));
        put(x + dx, y + 1, z + dz, c(ARCH, hi, SHOULDER));
    }

    /** An opening five wide from y0, {@code rows} open rows and the arch over them. */
    void door5(int x, int y0, int z, boolean alongX, int rows) {
        int dx = alongX ? 1 : 0, dz = 1 - dx;
        for (int t = -2; t <= 2; t++) fill(x + dx * t, y0, z + dz * t, x + dx * t, y0 + rows - 1, z + dz * t, AIR);
        arch5(x, y0 + rows, z, alongX);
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

    /** A door one wide through a wall, two rows from the floor at y. */
    void doorway(int x, int y, int z) {
        fill(x, y, z, x, y + 1, z, AIR);
    }

    static int glass(boolean alongX) {
        return c(GLASS, alongX ? 0 : 1);
    }

    // ------------------------------------------------------------------------------------------------ the shell

    /** The outer face's cell one out of wall cell (x, z), and the way the wall looks there; null at a corner. */
    static int[] outward(int x, int z) {
        boolean wx = x == X0 || x == X1, wz = z == Z0 || z == Z1;
        if (wx && wz) return null;
        if (z == Z0) return new int[] {x, z - 1, N};
        if (z == Z1) return new int[] {x, z + 1, S};
        if (x == X0) return new int[] {x - 1, z, W};
        return new int[] {x + 1, z, E};
    }

    /**
     * The walls: rusticated granite to the band on the upper floor's line, smooth granite over it to the frieze and the
     * cornice, a chamfered plinth; inside, the hall's walls and the ranges' cross walls in smooth stone with a walnut dado
     * round the hall; the floors and ceilings; doors between the rooms.
     */
    private void shell() {
        // floors: solid under the ground floor, the floors themselves, the upper floor and the ceilings
        for (int x = X0 + 1; x < X1; x++)
            for (int z = Z0 + 1; z < Z1; z++) {
                fill(x, 0, z, x, 1, z, DRESSED);
                boolean marble = hall(x, z) || x >= -141 && x <= -137 && z < HZ0;
                put(x, FL, z, marble ? c(MARBLE, floor(x, z)) : CEIL);
                if (!hall(x, z)) put(x, UP, z, CEIL);
                put(x, TOP, z, CEIL);
            }
        // the outer walls
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                if (x != X0 && x != X1 && z != Z0 && z != Z1) continue;
                fill(x, 0, z, x, UP - 1, z, RUSTIC);
                put(x, 1, z, DRESSED);
                put(x, UP, z, CORNICE);
                fill(x, UP + 1, z, x, TOP - 1, z, STONE);
                put(x, TOP, z, DRESSED);
                put(x, CORN, z, CORNICE);
                int[] o = outward(x, z);
                if (o == null) {
                    for (int[] d : new int[][] {{x == X0 ? -1 : 1, 0}, {0, z == Z0 ? -1 : 1}, {x == X0 ? -1 : 1, z == Z0 ? -1 : 1}}) { // the corners' plinth, band and cornice turn round
                        put(x + d[0], 1, z + d[1], DRESSED);
                        put(x + d[0], UP, z + d[1], DRESSED);
                        put(x + d[0], CORN, z + d[1], DRESSED);
                    }
                    continue;
                }
                int back = (o[2] + 2) % 4;
                put(o[0], 1, o[1], c(STAIR, back, 0));        // the chamfered plinth
                put(o[0], UP, o[1], c(STAIR, back, 1));       // the band
                put(o[0], CORN, o[1], c(STAIR, back, 1));     // the cornice
            }
        // the hall's walls and the ranges' cross walls, smooth granite, the hall's with a walnut dado and a band at the upper floor's line
        for (int x = XW; x < X1; x++)
            for (int z : new int[] {HZ0, HZ1}) wall(x, z, true);
        for (int z = HZ0; z <= HZ1; z++) wall(XW, z, true);
        for (int x = X0 + 1; x < XW; x++)
            for (int z : new int[] {HZ0, HZ1}) wall(x, z, false);
        for (int z = Z0 + 1; z < HZ0; z++) {
            inner(XS, z, FL + 1, UP - 1, true);   // stair room | exchange
            inner(XG, z, FL + 1, UP - 1, true);   // exchange | guard room
        }
        for (int z = Z0 + 1; z < HZ0; z++) inner(XW, z, FL + 1, TOP - 1, true);
        for (int z = HZ1 + 1; z < Z1; z++) {
            inner(XW, z, FL + 1, TOP - 1, true);
            inner(XS, z, UP + 1, TOP - 1, true);   // the secretary | the director's room
        }
        // doors: ground floor, then upper floor
        door5(-139, FL + 1, HZ0, true, 6);                // the exchange's arch to the hall
        fill(-147, FL + 1, HZ0, -146, FL + 3, HZ0, AIR);  // to the stair up, three high for the first step
        doorway(-133, FL + 1, HZ0);                       // to the guard room
        doorway(-146, FL + 1, HZ1);                       // to the counting room
        doorway(XW, FL + 1, 67);                          // the clerks' way to the vault stair
        doorway(-151, FL + 1, HZ0);                       // stair hall | guards' room
        doorway(-151, FL + 1, HZ1);                       // stair hall | receiving room
        doorway(XW, FL + 1, 73);                          // receiving room | counting room
        doorway(XW, UP + 1, 51);                          // records | records annex
        doorway(-151, UP + 1, HZ0);                       // annex | boardroom
        doorway(-151, UP + 1, HZ1);                       // boardroom | anteroom
        doorway(XW, UP + 1, 73);                          // anteroom | secretary
        doorway(XS, UP + 1, 73);                          // secretary | director
        // the stair up: two flights round a spine wall, a landing at the north wall
        for (int z = 50; z <= 54; z++) {
            int top = FL + 1 + (54 - z);
            fill(-147, FL + 1, z, -146, top, z, DRESSED);
            fill(-145, FL + 1, z, -145, UP - 1, z, STONE);
        }
        fill(-147, FL + 1, 48, -143, FL + 5, 49, DRESSED);
        for (int z = 50; z <= 53; z++) {
            fill(-144, FL + 1, z, -143, FL + 6 + (z - 50), z, DRESSED);
            fill(-144, UP, z, -143, UP, z, AIR);
        }
        fill(-144, FL + 1, 54, -143, UP - 1, 54, DRESSED);
        hallWalls();
    }

    /** The pilasters' places on the hall's long walls (x) and its west wall (z). */
    static final int[] PIL_X = {-146, -142, -136, -132}, PIL_Z = {58, 66};

    /**
     * The hall's walls over the dado: fluted pilasters on consoles in the bays' rhythm under a projecting cornice, a blind
     * arch with a walnut panel in each side bay, and in the middle bays the founder's portrait (north), the charter (south).
     */
    private void hallWalls() {
        for (int z : new int[] {HZ0, HZ1}) {
            int in = z == HZ0 ? 1 : -1, back = z == HZ0 ? N : S;
            for (int x : new int[] {-144, -134}) window(x, UP + 3, z, true, 4, PANEL);
            for (int x = XW + 1; x < X1; x++) put(x, TOP - 1, z + in, c(STAIR, back, 1));
            for (int x : PIL_X) hallPilaster(x, z + in, back);
        }
        window(XW, UP + 3, ZC, false, 4, PANEL);
        for (int z = HZ0 + 2; z <= HZ1 - 2; z++) put(XW + 1, TOP - 1, z, c(STAIR, W, 1));
        for (int z : PIL_Z) hallPilaster(XW + 1, z, W);
        picture("bank_portrait", -138, UP + 4, HZ0 + 1, S);
        picture("bank_charter", -140, UP + 4, HZ1 - 1, N);
    }

    /** A fluted pilaster standing on a console against a wall of the hall, its capital under the cornice. */
    private void hallPilaster(int x, int z, int back) {
        put(x, UP + 1, z, c(STAIR, back, 1));
        fill(x, UP + 2, z, x, TOP - 3, z, c(COLUMN, 1));
        put(x, TOP - 2, z, c(COLUMN, 2));
    }

    /** A picture three wide and two high from its column 0 at (x, z), its bottom row at y, looking {@code facing}. */
    void picture(String what, int x, int y, int z, int facing) {
        for (int r = 0; r < 2; r++)
            for (int cc = 0; cc < 3; cc++) {
                int[] q = col(x, z, facing, cc);
                int i = r * 3 + cc;
                set(i < 4 ? what : what + "_b", q[0], y + r, q[1], facing, i % 4, LEANS);
            }
    }

    /** A rug over the floor at y from (x0, z0) to (x1, z1): corners, edges, the field. */
    void rug(int x0, int z0, int x1, int z1, int y) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean w = x == x0, e = x == x1, n = z == z0, so = z == z1;
                int part = (w || e) && (n || so) ? 2 : w || e || n || so ? 1 : 0;
                int f = part == 2 ? (n ? (w ? N : E) : (e ? S : W)) : n ? N : e ? E : so ? S : w ? W : N;
                set("bank_rug", x, y, z, f, part, STANDS);
            }
    }

    /** Whether a walnut beam crosses under the ceiling at (x, y, z): every third row, in the rooms only (not the hall, the walls or the stair). */
    static boolean beam(int x, int y, int z) {
        if (y != UP - 1 && y != TOP - 1 || !inside(x, z) || hall(x, z) || x == XW || x == XS || x == XG || z == HZ0 || z == HZ1) return false;
        if (y == UP - 1 && x >= -147 && x <= -143 && z < HZ0) return false;
        return Math.floorMod(x, 3) == (y == UP - 1 ? 2 : 0);
    }

    private void beams(int y) {
        for (int x = X0 + 1; x < X1; x++)
            for (int z = Z0 + 1; z < Z1; z++)
                if (beam(x, y, z)) put(x, y, z, PANEL);
    }

    /** The marble at a floor cell: one pale field, a grey border with its inlaid line and a dark band inside it, a dark lozenge round the
     * hall's middle under the lantern with a grey stone at its heart, a grey line along the front of the counter. */
    static int floor(int x, int z) {
        if (edge(x, z)) return 2;
        if (!hall(x, z)) return 0;
        if (x == XW + 2 || x == X1 - 2 || z == HZ0 + 2 || z == HZ1 - 2) return 1;
        if (x == -142 && z > HZ0 + 2 && z < HZ1 - 2) return 2;
        int d = Math.abs(x + 137) + Math.abs(z - ZC);
        return d == 0 ? 2 : d == 2 ? 1 : 0;
    }

    /** Whether a floor cell lies on the marble's border: next to a wall of the hall or of the exchange. */
    static boolean edge(int x, int z) {
        if (hall(x, z)) return x == XW + 1 || x == X1 - 1 || z == HZ0 + 1 || z == HZ1 - 1;
        return x == -141 || x == -137 || z == Z0 + 1;
    }

    /** An inner wall cell from the floor to the ceiling; round the hall with a walnut dado and a band at the upper floor's line. */
    private void wall(int x, int z, boolean hall) {
        inner(x, z, FL + 1, TOP - 1, !hall);
        if (hall) put(x, UP, z, CORNICE);
    }

    /** An inner wall cell from y0 to y1: smooth granite with a walnut dado on each floor and a cornice under each ceiling, so no room has a bare wall. */
    private void inner(int x, int z, int y0, int y1, boolean full) {
        fill(x, y0, z, x, y1, z, STONE);
        for (int y = Math.max(y0, UP + 1); full && y <= Math.min(y1, TOP - 2); y++) put(x, y, z, PANEL); // the upper rooms panelled to the frieze
        for (int y : new int[] {FL + 1, FL + 2, UP + 1, UP + 2}) if (y >= y0 && y <= y1) put(x, y, z, PANEL);
        for (int y : new int[] {UP - 1, TOP - 1}) if (y >= y0 && y <= y1) put(x, y, z, CORNICE);
    }

    // ------------------------------------------------------------------------------------------------ the fronts

    /**
     * The four fronts' openings and their dressings: small barred windows high in the rusticated storey on a sill under a
     * lintel, tall round-headed windows above with a sill and a hood, pilasters between the bays; the portico with its
     * steps, columns, entablature and balcony; the great door; the side door to the yard.
     */
    private void front() {
        // north and south: four bays, pilasters on the piers
        for (int z : new int[] {Z0, Z1}) {
            int o = z == Z0 ? -1 : 1, back = z == Z0 ? S : N;
            for (int x : new int[] {-152, -146, -140, -134}) {
                if (z == Z1 && x == -152) sideDoor(x);
                else low(x, z, o, true, back);
                high(x, z, o, true, back);
            }
            for (int x : new int[] {-155, -149, -143, -137, -131}) pilaster(x, z + o, back);
        }
        // west: four bays
        for (int z : new int[] {53, 59, 65, 71}) {
            low(X0, z, -1, false, E);
            high(X0, z, -1, false, E);
        }
        for (int z : new int[] {49, 56, 62, 68, 75}) pilaster(X0 - 1, z, E);
        // east: a bay either side of the portico, two between its columns, the great door and the window over it
        for (int z : new int[] {51, 73}) {
            low(X1, z, 1, false, W);
            high(X1, z, 1, false, W);
        }
        for (int z : new int[] {57, 67}) {
            low(X1, z, 1, false, W);
            high(X1, z, 1, false, W);
        }
        high(X1, ZC, 1, false, W);
        for (int z : new int[] {48, 55, 59, 65, 69, 76}) pilaster(X1 + 1, z, W);
        door5(X1, FL + 1, ZC, false, 6);
        for (int z = ZC - 3; z <= ZC + 3; z++) put(X1 + 1, FL + 9, z, c(STAIR, W, 1)); // a label over the door's arch, under the portico's ceiling
        portico();
    }

    /** A small barred window high in the rusticated storey: a dressed sill and lintel, the grille between. */
    private void low(int x, int z, int o, boolean alongX, int back) {
        int dx = alongX ? 1 : 0, dz = 1 - dx;
        for (int t = -1; t <= 1; t++) {
            int px = x + dx * t, pz = z + dz * t;
            put(px, FL + 5, pz, DRESSED);
            fill(px, FL + 6, pz, px, FL + 7, pz, c(GRILLE, alongX ? 0 : 1));
            put(px, FL + 8, pz, DRESSED);
            put(alongX ? px : px + o, FL + 5, alongX ? pz + o : pz, c(SLAB, 0, 1));
        }
        put(alongX ? x : x + o, FL + 8, alongX ? z + o : z, c(STAIR, back, 1)); // the keystone stands out
    }

    /** A tall round-headed window in the smooth storey: a sill slab out, the glass, the arch, a hood moulding over it. */
    private void high(int x, int z, int o, boolean alongX, int back) {
        int dx = alongX ? 1 : 0, dz = 1 - dx;
        window(x, UP + 3, z, alongX, 4, glass(alongX));
        for (int t = -1; t <= 1; t++) {
            int px = x + dx * t, pz = z + dz * t;
            put(alongX ? px : px + o, UP + 2, alongX ? pz + o : pz, c(SLAB, 0, 1));
            put(alongX ? px : px + o, UP + 9, alongX ? pz + o : pz, c(STAIR, back, 1));
        }
    }

    /** A pilaster one out of the smooth storey at (x, z): a dressed base, the shaft, a capital under the frieze. */
    private void pilaster(int x, int z, int back) {
        put(x, UP + 1, z, DRESSED);
        fill(x, UP + 2, z, x, TOP - 2, z, STONE);
        put(x, TOP - 1, z, CORNICE);
        put(x, TOP, z, DRESSED);
    }

    /** The side door to the yard, three wide, round-headed, with two steps down to the yard. */
    private void sideDoor(int x) {
        for (int t = -1; t <= 1; t++) fill(x + t, FL + 1, Z1, x + t, FL + 4, Z1, AIR);
        put(x - 1, FL + 5, Z1, c(ARCH, W, WHAUNCH));
        put(x, FL + 5, Z1, AIR);
        put(x + 1, FL + 5, Z1, c(ARCH, E, WHAUNCH));
        put(x - 1, FL + 6, Z1, c(ARCH, W, WSHOULDER));
        put(x, FL + 6, Z1, c(ARCH, W, WCROWN));
        put(x + 1, FL + 6, Z1, c(ARCH, E, WSHOULDER));
        for (int t = -1; t <= 1; t++) {
            put(x + t, FL, Z1, DRESSED);
            put(x + t, 1, Z1 + 1, DRESSED);
            put(x + t, FL + 7, Z1 + 1, c(STAIR, N, 1));
        }
        for (int t : new int[] {-2, 2}) { // the door's dressed jambs stand out
            fill(x + t, FL - 1, Z1 + 1, x + t, FL + 6, Z1 + 1, DRESSED);
            put(x + t, FL + 7, Z1 + 1, CORNICE);
        }
    }

    /** The portico: two steps, a floor, four fluted columns, the entablature, its flat roof a balcony with a balustrade and urns. */
    private void portico() {
        for (int z = COLS[0] - 1; z <= COLS[3] + 1; z++) {
            put(PX1 + 2, 1, z, c(SLAB, 0, 0));
            put(PX1 + 1, 1, z, DRESSED);
        }
        for (int x = PX0; x <= PX1; x++)
            for (int z = COLS[0]; z <= COLS[3]; z++) {
                fill(x, 0, z, x, 1, z, DRESSED);
                put(x, FL, z, c(MARBLE, x == PX0 || x == PX1 || z == COLS[0] || z == COLS[3] ? 2 : 0));
                put(x, UP, z, DRESSED);
                boolean rim = x == PX1 || z == COLS[0] || z == COLS[3];
                if (rim) put(x, UP - 1, z, DRESSED);
            }
        for (int z : COLS) {
            put(PX1, FL + 1, z, c(COLUMN, 0));
            fill(PX1, FL + 2, z, PX1, UP - 3, z, c(COLUMN, 1));
            put(PX1, UP - 2, z, c(COLUMN, 2));
            put(X1 + 1, FL + 1, z, DRESSED);     // an anta on the wall behind each column
            fill(X1 + 1, FL + 2, z, X1 + 1, UP - 2, z, DRESSED);
        }
        for (int z = COLS[0] - 1; z <= COLS[3] + 1; z++) put(PX1 + 1, UP, z, c(STAIR, W, 1));
        for (int x = PX0; x <= PX1; x++) {
            put(x, UP, COLS[0] - 1, c(STAIR, S, 1));
            put(x, UP, COLS[3] + 1, c(STAIR, N, 1));
        }
        // the balcony's balustrade, piers over the columns with urns
        for (int z : COLS) {
            put(PX1, UP + 1, z, DRESSED);
            set("bank_urn", PX1, UP + 2, z, E);
        }
        run("bank_balustrade", PX1, UP + 1, COLS[0] + 1, 3, E, STANDS);
        run("bank_balustrade", PX1, UP + 1, COLS[1] + 1, 5, E, STANDS);
        run("bank_balustrade", PX1, UP + 1, COLS[2] + 1, 3, E, STANDS);
        run("bank_balustrade", PX0, UP + 1, COLS[0], PX1 - PX0, N, STANDS);
        run("bank_balustrade", PX0, UP + 1, COLS[3], PX1 - PX0, S, STANDS);
    }

    // ------------------------------------------------------------------------------------------------ the roofs

    /**
     * The roofline: a balustrade on the cornice with piers and urns; flat lead over the ranges; the hall's low lead roof
     * in half slopes, a pediment over the street with the coin and scales and two swags, a plain gable to the west; the
     * glazed lantern on its ridge; two chimneys.
     */
    private void roofs() {
        // the ranges' flat lead
        for (int x = X0 + 1; x < X1; x++)
            for (int z = Z0 + 1; z < Z1; z++)
                if (!(x >= XW && z >= HZ0 && z <= HZ1)) put(x, CORN, z, LEAD);
        // the balustrade: piers on the corners and over the pilasters, urns on them, runs between looking out
        int[] nsPiers = {X0, -149, -143, -137, X1};
        for (int z : new int[] {Z0, Z1}) {
            for (int i = 0; i < nsPiers.length; i++) {
                pier(nsPiers[i], z);
                if (i > 0) run("bank_balustrade", nsPiers[i - 1] + 1, CORN + 1, z, nsPiers[i] - nsPiers[i - 1] - 1, z == Z0 ? N : S, STANDS);
            }
        }
        int[] wPiers = {Z0, 56, 62, 68, Z1};
        for (int i = 0; i < wPiers.length; i++) {
            pier(X0, wPiers[i]);
            if (i > 0) run("bank_balustrade", X0, CORN + 1, wPiers[i - 1] + 1, wPiers[i] - wPiers[i - 1] - 1, W, STANDS);
        }
        for (int[] seg : new int[][] {{Z0, HZ0 - 1}, {HZ1 + 1, Z1}}) {
            pier(X1, seg[0]);
            pier(X1, seg[1]);
            run("bank_balustrade", X1, CORN + 1, seg[0] + 1, seg[1] - seg[0] - 1, E, STANDS);
        }
        // the hall's roof: half slopes of lead from the cornice's line to a ridge east-west, the lantern standing on it
        for (int x = XW; x < X1; x++)
            for (int z = HZ0; z <= HZ1; z++) {
                if (x >= LX0 - 1 && x <= LX1 + 1 && z >= LZ0 - 1 && z <= LZ1 + 1) continue;
                int[] r = roof(z);
                put(x, r[0], z, r[1] == 2 ? c(LEAD_SLAB, 0, 0) : c(SLOPE, z < ZC ? N : S, r[1]));
            }
        // the gables: the pediment at the front, the plain gable to the west; their faces fill under the coping
        for (int x : new int[] {XW, X1}) {
            int over = x == X1 ? 1 : -1, back = x == X1 ? W : E;
            for (int z = HZ0; z <= HZ1; z++) {
                int[] r = roof(z);
                fill(x, CORN + 1, z, x, r[0] - 1, z, STONE);
                put(x, r[0], z, r[1] == 2 ? c(SLAB, 0, 0) : c(RAKE, z < ZC ? N : S, r[1]));
            }
            if (x == XW) { // a round vent in the west gable's middle, and the coping's foot
                put(x + over, CORN + 1, ZC, c(STAIR, back, 1));
                continue;
            }
        }
        // the pediment's device and its swags, carved and gilt, standing on the cornice
        for (int cc = 0; cc < 3; cc++)
            for (int r = 0; r < 2; r++) {
                int[] q = col(X1 + 1, ZC - 1, E, cc);
                int i = r * 3 + cc;
                set(i < 4 ? "bank_device" : "bank_device_b", q[0], CORN + 1 + r, q[1], E, i % 4, LEANS);
            }
        for (int z0 : new int[] {ZC - 5, ZC + 3})
            for (int cc = 0; cc < 3; cc++) {
                int[] q = col(X1 + 1, z0, E, cc);
                set("bank_swag", q[0], CORN + 1, q[1], E, cc, LEANS);
            }
        // the lantern: a stone curb up through the roof, glass in dressed posts, its own little roof of half slopes
        for (int x = LX0 - 1; x <= LX1 + 1; x++)
            for (int z = LZ0 - 1; z <= LZ1 + 1; z++) {
                boolean rim = x == LX0 - 1 || x == LX1 + 1 || z == LZ0 - 1 || z == LZ1 + 1;
                if (rim) {
                    fill(x, CORN, z, x, CORN + 3, z, STONE);
                    put(x, CORN + 4, z, CORNICE);
                    boolean post = (x == LX0 - 1 || x == LX1 + 1) && (z == LZ0 - 1 || z == LZ1 + 1 || z == ZC) || (z == LZ0 - 1 || z == LZ1 + 1) && (x - LX0 + 1) % 3 == 0;
                    fill(x, CORN + 5, z, x, CORN + 7, z, post ? DRESSED : glass(z == LZ0 - 1 || z == LZ1 + 1));
                    put(x, CORN + 8, z, CORNICE);
                }
                int d = Math.min(z - (LZ0 - 1), LZ1 + 1 - z), y = CORN + 9 + d / 2;
                put(x, y, z, d == 4 ? c(LEAD_SLAB, 0, 0) : c(SLOPE, z < ZC ? N : S, d % 2));
                if (x == LX0 - 1 || x == LX1 + 1) fill(x, CORN + 9, z, x, y - 1, z, STONE);
            }
        fill(LX0, TOP, LZ0, LX1, TOP, LZ1, AIR); // the hall's ceiling open under the lantern, framed by a cornice
        for (int x = LX0 - 1; x <= LX1 + 1; x++)
            for (int z = LZ0 - 1; z <= LZ1 + 1; z++)
                if (x == LX0 - 1 || x == LX1 + 1 || z == LZ0 - 1 || z == LZ1 + 1) put(x, TOP, z, CORNICE);
        // two chimneys on the west range
        for (int z : new int[] {50, 74}) {
            fill(-153, CORN + 1, z, -151, CORN + 4, z, STONE);
            fill(-153, CORN + 5, z, -151, CORN + 5, z, CORNICE);
            put(-153, CORN + 6, z, c(SLAB, 0, 0));
            put(-151, CORN + 6, z, c(SLAB, 0, 0));
        }
    }

    /** A balustrade's pier on the cornice with an urn on it. */
    private void pier(int x, int z) {
        put(x, CORN + 1, z, DRESSED);
        set("bank_urn", x, CORN + 2, z, N);
    }

    // ------------------------------------------------------------------------------------------------ the vault

    /**
     * Under the house: the vault stair down its well from the west range, the antechamber with the vault guard's desk,
     * the round vault door (its frame through the wall, its leaf swung back against the antechamber's wall), the vault
     * with safe-deposit walls, chests of coin and stacks of bars, and two strong rooms at its east end.
     */
    private void vault() {
        fill(X0, VF - 1, Z0, VX1 + 1, 1, HZ1 - 1, RUSTIC);
        // the antechamber, the vault, the strong rooms
        room(SX0, Z0 + 1, -149, SZFOOT - 1);
        room(VX0, VZ0, -141, VZ1);
        room(-139, VZ0, VX1, 51);
        room(-139, 53, VX1, VZ1);
        for (int z : new int[] {50, 54}) doorway(-140, VF + 1, z);
        // the stair: eight steps down the well, open to the stair hall's ceiling; a bronze rail round the well on the floor above
        for (int z = SZFOOT; z <= SZTOP; z++) {
            int top = FL - 1 - (SZTOP - z);
            fill(SX0, VF, z, SX1, top, z, DRESSED);
            fill(SX0, top + 1, z, SX1, UP - 1, z, AIR);
        }
        fill(SX0, VF + 1, SZFOOT - 1, SX1, VF + 4, SZFOOT - 1, AIR);
        run("bank_stair_rail", SX1 + 1, FL + 1, SZFOOT, SZTOP - SZFOOT + 1, E, STANDS);
        run("bank_stair_rail", SX0, FL + 1, SZFOOT - 1, SX1 - SX0 + 1, S, STANDS);
        // the vault door: the frame through the wall, the leaf against the antechamber's wall south of it
        int[] ring = {0, 2, 6, 8};
        for (int r = 0; r < 3; r++)
            for (int cc = 0; cc < 3; cc++) {
                int i = r * 3 + cc, y = VF + 1 + r;
                int[] q = col(XW, RZ + 1, W, cc);
                int k = java.util.Arrays.binarySearch(ring, i);
                if (i == 4) put(q[0], y, q[1], AIR);
                else if (k >= 0) set("bank_vault_ring", q[0], y, q[1], W, k, FREE);
                else set("bank_vault_ring_b", q[0], y, q[1], W, i == 1 ? 0 : i == 3 ? 1 : i == 5 ? 2 : 3, FREE);
                int[] l = col(XW - 1, RZ + 4, W, cc);
                set(i < 4 ? "bank_vault_leaf" : i < 8 ? "bank_vault_leaf_b" : "bank_vault_leaf_c", l[0], y, l[1], W, i % 4, LEANS);
            }
        // the antechamber: the vault guard's desk, strongboxes waiting to go in, a bench
        set("bank_guard_desk", -150, VF + 1, 49, E);
        for (int z = 49; z <= 50; z++) set("bank_strongbox", SX0, VF + 1, z, E);
        set("bank_coin_chest", SX0, VF + 1, 51, E, 1, STANDS);
        run("bank_bench", SX0, VF + 1, 53, 2, E, STANDS);
        // the vault: safe-deposit walls along both long walls, chests and bars in two rows, a counting table
        for (int x = VX0; x <= -141; x++) {
            if (x != -147) tall("bank_deposit_wall", x, VF + 1, VZ0, S, STANDS, 0, 1);
            tall("bank_deposit_wall", x, VF + 1, VZ1, N, STANDS, 0, 1);
        }
        for (int x = -146; x <= -142; x += 2) {
            set("bank_coin_chest", x, VF + 1, 50, S, (x + 146) / 2 % 3, STANDS);
            set("bank_bar_stack", x, VF + 1, 54, N, (x + 146) / 2 % 3, STANDS);
        }
        run("bank_records_table", -145, VF + 1, RZ, 3, N, STANDS);
        // the strong rooms: bars in the north one, chests and strongboxes in the south one
        for (int x = -139; x <= VX1; x++) {
            set("bank_bar_stack", x, VF + 1, VZ0, S, (x + 139) % 3, STANDS);
            set(x % 2 == 0 ? "bank_coin_chest" : "bank_strongbox", x, VF + 1, VZ1, N, 2, STANDS);
        }
        set("bank_bar_stack", VX1, VF + 1, 50, W, 0, STANDS);
        set("bank_strongbox", VX1, VF + 1, 54, W);
    }

    /**
     * Walnut wainscot two high against the outer walls of every room on both floors, where the wall stands whole behind it
     * and nothing else is set: what the other pieces build is run here first to know.
     */
    private void wainscot() {
        java.util.Map<Long, Integer> built = new java.util.HashMap<>();
        for (Piece p : pieces())
            if (!p.name().equals("bank lights")) {
                CapitalBankShape sh = new CapitalBankShape((x, y, z, code) -> built.put(key(x, y, z), code));
                sh.run(p, 0);
            }
        for (int x = X0 + 1; x < X1; x++)
            for (int z = Z0 + 1; z < Z1; z++) {
                int f = z == Z0 + 1 ? S : z == Z1 - 1 ? N : x == X0 + 1 ? E : x == X1 - 1 ? W : -1;
                if (f < 0) continue;
                for (int y0 : new int[] {FL + 1, UP + 1})
                    for (int k = 0; k < 2; k++) {
                        int y = y0 + k, bx = x - DIR[f][0], bz = z - DIR[f][1];
                        Integer at = built.get(key(x, y, z)), wall = built.get(key(bx, y, bz));
                        if (at != null && at != AIR || s0(x, y, z) != -1 || wall == null || (wall & 255) != RUSTIC && (wall & 255) != STONE) continue;
                        set("bank_wainscot", x, y, z, f, k, LEANS);
                    }
            }
    }

    private static long key(int x, int y, int z) {
        return ((long) x << 40) ^ ((long) (y & 0xFFFFF) << 20) ^ (z & 0xFFFFFL);
    }

    /** A room of the vault carved out: open from the floor up to under the ceiling, a grey marble floor, a dressed ceiling. */
    private void room(int x0, int z0, int x1, int z1) {
        fill(x0, VF + 1, z0, x1, -1, z1, AIR);
        fill(x0, VF, z0, x1, VF, z1, c(MARBLE, 2));
        fill(x0, 0, z0, x1, 0, z1, DRESSED);
    }

    // ------------------------------------------------------------------------------------------------ the hall

    /**
     * The banking hall: the counter on x -143 with its brass grille, three clerks' windows and the gate; the clerks' desks
     * and ledgers behind it; before it a bench under the exchange-rate board, a writing desk, planters, lamp standards; the
     * bronze doors folded back inside the great door.
     */
    private void hallRoom() {
        int xc = -143, y = FL + 1;
        run("bank_counter", xc, y, 56, 9, E, STANDS);
        set("bank_counter_gate", xc, y, 65, E, 0, STANDS);
        run("bank_counter", xc, y, 66, 3, E, STANDS);
        for (int z = 56; z <= 64; z++) set("bank_grille", xc, y + 1, z, E, z == 56 ? 1 : z == 64 ? 3 : z == 58 || z == 61 ? 0 : 2, STANDS);
        for (int z = 66; z <= 68; z++) set("bank_grille", xc, y + 1, z, E, z == 66 ? 1 : z == 68 ? 3 : 0, STANDS);
        // behind the counter: desks on the west wall with their chairs, a ledger shelf, a strongbox
        run("bank_desk", XW + 1, y, 58, 4, E, STANDS);
        for (int z : new int[] {59, 61}) set("bank_chair", XW + 2, y, z, W);
        tall("bank_ledger_shelf", XW + 1, y, 63, E, STANDS, 0, 1);
        tall("bank_ledger_shelf", XW + 1, y, 64, E, STANDS, 0, 1);
        set("bank_strongbox", XW + 1, y, 56, E);
        set("bank_strongbox", XW + 1, y, 57, E);
        // the public side
        run("bank_bench", -140, y, HZ1 - 1, 5, N, STANDS);
        for (int x = -139; x <= -138; x++) set("bank_rate_board", x, y + 3, HZ1 - 1, N, x == -139 ? 1 : 0, LEANS);
        set("bank_writing_desk", -134, y, HZ1 - 1, N);
        set("bank_writing_desk", -136, y, HZ0 + 1, S);
        for (int z : new int[] {HZ0 + 1, HZ1 - 1}) set("bank_planter", X1 - 1, y, z, W);
        set("bank_planter", -141, y, HZ0 + 1, S);
        for (int z : new int[] {58, 66}) tall("bank_lamp_standard", -137, y, z, N, STANDS, 0, 1, 2);
        // the great door's bronze leaves folded back against the wall
        for (int z : new int[] {58, 59, 65, 66})
            for (int k = 0; k < 6; k++) set("bank_door", X1 - 1, y + k, z, W, k == 0 ? 0 : k == 5 ? 2 : 1, LEANS);
    }

    // ------------------------------------------------------------------------------------------------ the ground floor's rooms

    /** The exchange, the guard room, the counting room, the stair hall, the receiving room and the guards' room. */
    private void rooms() {
        int y = FL + 1;
        beams(UP - 1);
        // the exchange: two money-changers' tables under the rate board, benches along its sides
        run("bank_changer_table", -141, y, Z0 + 2, 2, S, STANDS);
        run("bank_changer_table", -138, y, Z0 + 2, 2, S, STANDS);
        for (int x = -140; x <= -139; x++) set("bank_rate_board", x, y + 3, Z0 + 1, S, x == -140 ? 1 : 0, LEANS);
        run("bank_bench", -141, y, 52, 2, E, STANDS);
        run("bank_bench", -137, y, 52, 2, W, STANDS);
        // the guard room: the sentry's desk at its door, the halberd rack, a bench
        set("bank_guard_desk", -132, y, 53, S);
        tall("bank_rack", X1 - 1, y, 49, W, STANDS, 0, 1);
        tall("bank_rack", X1 - 1, y, 50, W, STANDS, 0, 1);
        run("bank_bench", XG + 1, y, 49, 3, E, STANDS);
        // the counting room: tellers' desks along the south wall, a counting table, strongboxes and coin chests, a ledger shelf
        for (int x0 : new int[] {-146, -141, -136}) {
            run("bank_desk", x0, y, Z1 - 1, 4, N, STANDS);
            set("bank_chair", x0 + 1, y, Z1 - 2, S);
            set("bank_chair", x0 + 3, y, Z1 - 2, S);
        }
        run("bank_changer_table", -140, y, 72, 4, N, STANDS);
        for (int x = -136; x <= -134; x++) set(x == -135 ? "bank_coin_chest" : "bank_strongbox", x, y, HZ1 + 1, S, x == -135 ? 0 : 0, STANDS);
        tall("bank_ledger_shelf", X1 - 1, y, 75, W, STANDS, 0, 1);
        tall("bank_ledger_shelf", X1 - 1, y, 76, W, STANDS, 0, 1);
        set("bank_cabinet", X1 - 1, y, 71, W, 0, STANDS);
        set("bank_cabinet", X1 - 1, y + 1, 71, W, 1, FREE);
        // the stair hall: a bench and the vault guard's strongbox by the stair head
        run("bank_bench", -149, y, 58, 3, W, STANDS);
        set("bank_strongbox", -149, y, 62, W);
        // the receiving room: the weighing table, strongboxes in from the cart, the sentry's desk by the side door
        set("bank_changer_table", SX0, y, 75, E, 1, STANDS);
        for (int z = 71; z <= 72; z++) set("bank_strongbox", SX0, y, z, E);
        set("bank_strongbox", -154, y, 71, E);
        set("bank_guard_desk", -149, y, 76, W);
        tall("bank_deposit_wall", -149, y, 70, S, STANDS, 0, 1);
        // the guards' room: their table and benches, the rack
        run("bank_records_table", -153, y, 51, 3, S, STANDS);
        run("bank_bench", -153, y, 50, 3, S, STANDS);
        run("bank_bench", -153, y, 52, 3, N, STANDS);
        tall("bank_rack", SX0, y, 54, E, STANDS, 0, 1);
    }

    // ------------------------------------------------------------------------------------------------ the upper floor

    /** The records room and its annex, the boardroom, the anteroom, the secretary and the director's room. */
    private void upper() {
        int y = UP + 1;
        beams(TOP - 1);
        // the records room: ledger shelves under the windows' sills, the long table, the ledger keeper's desk, the rail round the stair's well
        for (int x = -138; x <= -131; x++) if (x < -135 || x > -133) tall("bank_ledger_shelf", x, y, Z0 + 1, S, STANDS, 0, 1);
        for (int x : new int[] {-147, -146}) tall("bank_ledger_shelf", x, y, Z0 + 1, S, STANDS, 0, 1);
        for (int x = -141; x <= -131; x++)
            if (x != -139 && x != -133 && x != -134 && x != -132) {
                tall("bank_ledger_shelf", x, y, HZ0 - 1, N, STANDS, 0, 1);
                if (x != -137 && x != -131) tall("bank_ledger_shelf", x, y + 2, HZ0 - 1, N, STANDS, 0, 1); // stacked to the frieze's height on the blind wall
            }
        run("bank_records_table", -140, y, 51, 5, S, STANDS);
        for (int x : new int[] {-139, -137}) set("bank_chair", x, y, 50, S);
        set("bank_chair", -138, y, 52, N);
        run("bank_desk", X1 - 1, y, 49, 2, W, STANDS);
        run("bank_stair_rail", -145, y, 50, 4, E, STANDS);
        run("bank_stair_rail", -142, y, 50, 4, W, STANDS);
        run("bank_stair_rail", -144, y, 49, 2, N, STANDS);
        // the annex: more shelves, a table
        for (int z = 48; z <= 51; z++) tall("bank_ledger_shelf", SX0, y, z, E, STANDS, 0, 1);
        for (int x = -150; x <= -149; x++) tall("bank_ledger_shelf", x, y, Z0 + 1, S, STANDS, 0, 1);
        run("bank_records_table", -152, y, 53, 2, N, STANDS);
        // the boardroom: the long table with chairs both sides, the director's chair at its head, a cabinet
        run("bank_council_table", -152, y, 58, 9, E, STANDS);
        for (int z = 58; z <= 66; z += 2) {
            set("bank_chair", -153, y, z, E);
            set("bank_chair", -151, y, z + 1 > 66 ? z : z + 1, W);
        }
        set("bank_director_chair", -152, y, 67, N);
        tall("bank_cabinet", SX0, y, 59, E, STANDS, 0, 1);
        chimneypiece(SX0, y, 61, E);
        picture("bank_charter", SX0, UP + 4, 61, E);
        set("bank_planter", SX0, y, 57, E);
        set("bank_planter", SX0, y, 67, E);
        // the anteroom: a bench for those waiting on the director, a planter
        run("bank_bench", SX0, y, 71, 3, E, STANDS);
        set("bank_planter", SX0, y, 76, E);
        set("bank_writing_desk", -150, y, 76, N);
        // the secretary: her desk against the south wall, a shelf of ledgers
        run("bank_desk", -146, y, Z1 - 1, 3, N, STANDS);
        set("bank_chair", -145, y, Z1 - 2, S);
        tall("bank_ledger_shelf", XW + 1, y, 71, E, STANDS, 0, 1);
        tall("bank_ledger_shelf", XW + 1, y, 70, E, STANDS, 0, 1);
        // the director's room: the desk looking to the door, his chair, chairs for visitors, the coin cabinets, a planter
        run("bank_director_desk", -135, y, 72, 3, W, STANDS);
        set("bank_director_chair", -134, y, 73, W);
        for (int z : new int[] {72, 74}) set("bank_chair", -137, y, z, E);
        for (int z : new int[] {70, 76}) tall("bank_cabinet", X1 - 1, y, z, W, STANDS, 0, 1);
        set("bank_planter", XS + 1, y, HZ1 + 1, E);
        set("bank_planter", XS + 1, y, Z1 - 1, E);
        set("bank_strongbox", -131, y, 75, W);
        chimneypiece(-136, y, HZ1 + 1, S);
        picture("bank_portrait", -136, UP + 4, HZ1 + 1, S);
        for (int x : new int[] {-140, -139, -134, -133, -132}) {
            tall("bank_ledger_shelf", x, y, HZ1 + 1, S, STANDS, 0, 1);
            tall("bank_ledger_shelf", x, y + 2, HZ1 + 1, S, STANDS, 0, 1);
        }
        rug(-140, 72, -138, 74, y);
    }

    /** The chimneypiece, three wide and two high, from its column 0 at (x, z) on the floor at y, looking {@code facing}. */
    private void chimneypiece(int x, int y, int z, int facing) {
        for (int r = 0; r < 2; r++)
            for (int cc = 0; cc < 3; cc++) {
                int[] q = col(x, z, facing, cc);
                int i = r * 3 + cc;
                set(i < 4 ? "bank_fireplace" : "bank_fireplace_b", q[0], y + r, q[1], facing, i % 4, r == 0 ? STANDS : LEANS);
            }
    }

    // ------------------------------------------------------------------------------------------------ light

    /** Sconces on the walls of every room at about head height, chandeliers under the ceilings, sconces in the portico. */
    private void lights() {
        int y = FL + 3, u = UP + 3, v = VF + 3;
        // the hall: sconces round its walls, two chandeliers low on long chains
        for (int x : new int[] {-145, -140, -135, -132}) {
            if (x != -140) set("bank_sconce", x, y, HZ0 + 1, S, 0, LEANS);
            set("bank_sconce", x, y, HZ1 - 1, N, 0, LEANS);
        }
        set("bank_sconce", -142, y, HZ0 + 1, S, 0, LEANS);
        for (int z : new int[] {57, 62, 66}) set("bank_sconce", XW + 1, y, z, E, 0, LEANS);
        for (int z : new int[] {57, 67}) set("bank_sconce", X1 - 1, y, z, W, 0, LEANS);
        for (int z : new int[] {58, 66}) chandelier(-139, FL + 6, z, TOP);
        chandelier(-145, FL + 6, ZC, TOP);
        chandelier(-133, FL + 6, ZC, TOP);
        // the ground floor's rooms
        set("bank_sconce", -141, y, 53, E, 0, LEANS);
        set("bank_sconce", -141, y, 50, E, 0, LEANS);
        set("bank_sconce", -137, y, 50, W, 0, LEANS);
        set("bank_sconce", -133, y, Z0 + 1, S, 0, LEANS);
        set("bank_sconce", -131, y, 53, W, 0, LEANS);
        set("bank_sconce", -146, y + 1, Z0 + 1, S, 0, LEANS);
        set("bank_sconce", -143, y + 5, 54, N, 0, LEANS);
        for (int x : new int[] {-145, -139, -133}) set("bank_sconce", x, y, HZ1 + 1, S, 0, LEANS);
        for (int x : new int[] {-143, -137, -131}) chandelier(x, FL + 5, 73, UP);
        for (int z : new int[] {57, 62, 67}) set("bank_sconce", -149, y, z, W, 0, LEANS);
        set("bank_sconce", SX0, y, 67, E, 0, LEANS);
        set("bank_sconce", -149, y, 72, W, 0, LEANS);
        set("bank_sconce", SX0, y, 73, E, 0, LEANS);
        chandelier(-152, FL + 5, 73, UP);
        set("bank_sconce", -149, y, 49, W, 0, LEANS);
        set("bank_sconce", SX0, y, 49, E, 0, LEANS);
        chandelier(-152, FL + 5, 51, UP);
        set("bank_sconce", SX0, y, 57, E, 0, LEANS);
        set("bank_sconce", -152, y, 54, N, 0, LEANS);
        // the stair up
        set("bank_sconce", -144, FL + 8, Z0 + 1, S, 0, LEANS);
        set("bank_sconce", -146, FL + 6, 52, W, 0, LEANS);
        // the upper floor
        for (int x : new int[] {-144, -138, -132}) chandelier(x, UP + 4, 51, TOP);
        for (int x : new int[] {-147, -137, -131}) set("bank_sconce", x, u, HZ0 - 1, N, 0, LEANS);
        set("bank_sconce", SX0, u, 53, E, 0, LEANS);
        chandelier(-152, UP + 4, 50, TOP);
        for (int z : new int[] {60, 64}) chandelier(-152, UP + 4, z, TOP);
        set("bank_sconce", -149, u, 57, W, 0, LEANS);
        set("bank_sconce", -149, u, 67, W, 0, LEANS);
        chandelier(-152, UP + 4, 73, TOP);
        chandelier(-145, UP + 4, 73, TOP);
        chandelier(-136, UP + 4, 73, TOP);
        set("bank_sconce", -141, u, 72, E, 0, LEANS);
        set("bank_sconce", -131, u, 71, W, 0, LEANS);
        set("bank_sconce", -131, u, 75, W, 0, LEANS);
        // the vault: sconces round every room, a lamp hung in the vault's middle
        set("bank_sconce", -149, v, 49, W, 0, LEANS);
        set("bank_sconce", SX0, v, 55, E, 0, LEANS);
        set("bank_sconce", SX0, v, 50, E, 0, LEANS);
        set("bank_sconce", -149, v, 57, W, 0, LEANS);
        set("bank_sconce", -152, VF + 4, SZFOOT + 3, W, 0, LEANS);
        for (int z : new int[] {49, 55}) set("bank_sconce", -141, v, z, W, 0, LEANS);
        set("bank_sconce", VX0, v, 49, E, 0, LEANS);
        set("bank_sconce", VX0, v, 55, E, 0, LEANS);
        for (int x : new int[] {-145, -142}) set("bank_chandelier", x, -1, RZ, N, 1, HUNG);
        set("bank_sconce", VX1, v, 49, W, 0, LEANS);
        set("bank_sconce", VX1, v, 55, W, 0, LEANS);
        // more light where the first round left the floor dim
        tall("bank_lamp_standard", -142, FL + 1, 64, N, STANDS, 0, 1, 2);
        set("bank_sconce", -155, FL + 1, 64, E, 0, LEANS);
        set("bank_sconce", -147, y, 75, E, 0, LEANS);
        set("bank_sconce", -131, y, 73, W, 0, LEANS);
        for (int z : new int[] {57, 67}) set("bank_sconce", SX0, u, z, E, 0, LEANS);
        set("bank_sconce", -149, u, 53, W, 0, LEANS);
        set("bank_sconce", -149, u, 75, W, 0, LEANS);
        set("bank_sconce", SX0, u, 70, E, 0, LEANS);
        set("bank_sconce", SX0, v, 52, E, 0, LEANS);
        for (int x : new int[] {-141, -135}) set("bank_sconce", x, UP + 2, Z0 + 1, S, 0, LEANS);
        set("bank_sconce", -139, UP + 2, Z1 - 1, N, 0, LEANS);
        // the hall's upper walls: a sconce on each pilaster and between the east windows, so they glow at night
        for (int x : PIL_X) {
            set("bank_sconce", x, UP + 4, HZ0 + 2, S, 0, LEANS);
            set("bank_sconce", x, UP + 4, HZ1 - 2, N, 0, LEANS);
        }
        for (int z : PIL_Z) set("bank_sconce", XW + 2, UP + 4, z, E, 0, LEANS);
        for (int z : new int[] {59, 65}) set("bank_sconce", X1 - 1, UP + 4, z, W, 0, LEANS);
        set("bank_sconce", X1 - 1, u, 49, W, 0, LEANS);
        // the portico: a lamp hung from its ceiling, lanterns on the antae
        chandelier(PX0 + 2, FL + 7, ZC, UP);
        for (int z : new int[] {COLS[1], COLS[2]}) set("bank_sconce", X1 + 2, FL + 4, z, E, 0, LEANS);
        wainscot();
        // the portico, either side of the great door
        for (int z : new int[] {ZC - 4, ZC + 4}) set("bank_sconce", X1 + 1, FL + 4, z, E, 0, LEANS);
    }
}
