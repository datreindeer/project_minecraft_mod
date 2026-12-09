package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Market Hall's buildings as pure geometry (docs/capital-plan.md, "Market Hall: bygget"): every block as a plan
 * position, a height over the plot's ground block and a material code. No game types, so it is run and drawn outside the
 * game; {@link CapitalMarket} turns the codes into blocks, {@link CapitalMarketGrounds} lays what lies round the hall.
 * <p>
 * A long basilica hall east to west, twelve bays of six: open round-arched arcades to the streets on both long sides,
 * aisles under lean-to roofs of oak shingles, a nave on round columns with a timber-framed clerestory over the aisles,
 * a tall shingle roof on open trusses with a louvred lantern along its ridge, and two coped stone gables, the west one
 * with the market clock. Inside: the stalls by trade along the nave, the market reeve's office and the weighmaster's
 * great balance in the middle, a tavern corner and the stores at the east end.
 */
final class CapitalMarketShape {
    interface Out {
        void put(int x, int y, int z, int code);
    }

    record Piece(String name, int x0, int z0, int x1, int z1, Consumer<CapitalMarketShape> build) {}

    /** A piece of the furniture where it is set: what (without "castle_"), the cell, the way its front looks, its part, what holds it. */
    record Spot(String what, int x, int y, int z, int facing, int part, int hold) {}

    /** What holds a piece: the floor under it, the wall behind it, what is over it, or nothing the tests ask for (a post's upper length, a hood between posts). */
    static final int STANDS = 0, LEANS = 1, HUNG = 2, FREE = 3;

    // materials; a code is material | a << 8 | b << 12 | c << 16
    static final int AIR = 0, ASHLAR = 1, DRESSED = 2, SLAB = 3, STAIR = 4, STRING = 5, COLUMN = 6, ARCH = 7, RAKE = 8, FINIAL = 9, SHINGLE = 10, SH_SLAB = 11, SH_STAIR = 12,
            BEAM = 13, PLANKS = 14, PLANK_SLAB = 15, PLANK_STAIR = 16, PLASTER = 17, LOUVRE = 18, BRACKET = 19, GLASS = 20, FLAG = 21, COBBLE = 22, FAN = 23, PALE = 24, DARK = 25,
            RED = 26, LOG = 27, LEAF = 28, COARSE = 29, FURN = 30;
    /** Facings: 0 north, 1 east, 2 south, 3 west. */
    static final int N = 0, E = 1, S = 2, W = 3;
    static final int[][] DIR = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    /** An arch stone's kind (b of ARCH): of the five-wide round arch its crown, shoulder and haunch; of the three-wide one its haunch, shoulder and crown. */
    static final int CROWN = 0, SHOULDER = 1, HAUNCH = 2, WHAUNCH = 3, WSHOULDER = 4, WCROWN = 5;
    /** The furniture (a FURN code is FURN | index << 8 | facing << 16 | part << 18): the street set's, the square's booths, then the market's own. */
    static final String[] F_SET = {"street_lamp_post", "street_wall_lantern", "street_bench", "street_pump", "street_trough", "street_notice_board", "street_crates", "street_barrels",
            "street_sacks", "street_handcart", "street_hitching_post", "street_woodpile", "street_planter", "square_stall_produce", "square_stall_bread", "square_awning_madder",
            "square_awning_lantern_madder", "square_awning_ochre", "square_awning_lantern_ochre",
            "market_counter_meat", "market_counter_fish", "market_counter_bread", "market_counter_cheese", "market_counter_spice", "market_counter_greens", "market_meat_rail",
            "market_ice_tub", "market_bread_rack", "market_cheese_shelf", "market_spice_shelf", "market_produce_stand", "market_block", "market_sign", "market_sign_b",
            "market_stall_post", "market_canopy", "market_lamp_standard", "market_lantern", "market_wall_lantern", "market_weigh_beam", "market_weigh_table", "market_reeve_desk",
            "market_shelf", "market_strongbox", "market_tavern_counter", "market_keg_rack", "market_grill", "market_trestle", "market_stool", "market_cart", "market_sack_barrow",
            "market_wall_awning", "market_hay_rack", "market_clock_0", "market_clock_1", "market_clock_2", "market_clock_3", "market_clock_4", "market_clock_5",
            "market_clock_6", "market_wagon", "market_hoist", "market_bell"};

    /** The hall: its gables (x), its outer walls and the nave's arcade lines (z), its middle line. */
    static final int HX0 = -274, HX1 = -202, HZ0 = 168, HZ1 = 196, AZ0 = 174, AZ1 = 190, HZC = 182;
    /** The outer walls' cornice (the aisles' eaves), the clerestory's sill and plate. */
    static final int EAVE = 9, SILL = 16, PLATE = 22;
    /** The lantern on the ridge, from bay line to bay line. */
    static final int LX0 = HX0 + 18, LX1 = HX1 - 18;
    /** The stall rows: back, keeper and counter rows of the north row (the south row is the same turned about HZC); the walk between. */
    static final int BACK = 175, KEEP = 176, COUNTER = 177;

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

    /** The bay line k (0 the west gable, 12 the east). */
    static int bay(int k) {
        return HX0 + 6 * k;
    }

    /** The aisles' lean-to roof over z (its stairs' row), -1 off them. */
    static int aisleRoof(int z) {
        return z >= HZ0 - 1 && z < AZ0 ? EAVE + z - (HZ0 - 1) : z > AZ1 && z <= HZ1 + 1 ? EAVE + HZ1 + 1 - z : -1;
    }

    /** The nave's roof over z: 22 at the eaves over the plate's outer face, 23 on the plate, 31 at the ridge; -1 off it. */
    static int naveRoof(int z) {
        return z < AZ0 - 1 || z > AZ1 + 1 ? -1 : PLATE + 1 + Math.min(z - AZ0, AZ1 - z);
    }

    /** The lantern's roof over z: 32 at its eaves, 35 at its ridge; -1 off it. */
    static int lanternRoof(int z) {
        return z < HZC - 3 || z > HZC + 3 ? -1 : naveRoof(HZC) + 4 - Math.abs(z - HZC);
    }

    private final Out out;
    private int[] box;
    private int g;
    /** Writes outside the piece's box (lost in the game), and all writes. */
    int astray, writes;
    /** The places this piece set furniture. */
    final List<Spot> spots = new ArrayList<>();

    CapitalMarketShape(Out out) {
        this.out = out;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("market hall", HX0 - 2, HZ0 - 2, HX1 + 2, HZ1 + 2, CapitalMarketShape::hall));
        l.add(new Piece("market roof", HX0, HZ0 - 1, HX1, HZ1 + 1, CapitalMarketShape::roof));
        l.add(new Piece("market timbers", HX0 + 1, HZ0 + 1, HX1 - 1, HZ1 - 1, CapitalMarketShape::timbers));
        l.add(new Piece("market stalls", HX0 + 1, HZ0 + 1, HX1 - 1, HZ1 - 1, CapitalMarketShape::stalls));
        l.add(new Piece("market middle", HX0 + 1, HZ0 + 1, HX1 - 1, HZ1 - 1, CapitalMarketShape::middle));
        l.add(new Piece("market lights", HX0 - 1, HZ0, HX1 + 1, HZ1, CapitalMarketShape::lights));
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
        return last.getOrDefault(((long) x << 40) ^ ((long) y << 20) ^ (z & 0xFFFFFL), -1);
    }

    void put(int x, int y, int z, int code) {
        if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) {
            astray++;
            return;
        }
        last.put(((long) x << 40) ^ ((long) y << 20) ^ (z & 0xFFFFFL), code);
        writes++;
        out.put(x, g + y, z, code);
    }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, int code) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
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

    /**
     * A run of n cells from (x, z) toward +x (or +z), its front looking {@code facing}: the piece's own west end (part 1)
     * lies at the low end when it looks north or east. Along x it looks north or south, along z east or west.
     */
    void run(String what, int x, int y, int z, int n, int facing, int hold) {
        boolean alongX = facing == N || facing == S, lowFirst = facing == N || facing == E;
        for (int i = 0; i < n; i++)
            set(what, alongX ? x + i : x, y, alongX ? z : z + i, facing, n == 1 ? 0 : i == 0 ? (lowFirst ? 1 : 3) : i == n - 1 ? (lowFirst ? 3 : 1) : 2, hold);
    }

    /** The cell of the model's column p (0 its west end) of a piece three wide whose middle is (x, z), looking {@code facing}. */
    static int[] across(int x, int z, int facing, int p) {
        boolean alongX = facing == N || facing == S, lowFirst = facing == N || facing == E;
        int t = lowFirst ? p - 1 : 1 - p;
        return new int[] {alongX ? x + t : x, alongX ? z : z + t};
    }

    // ------------------------------------------------------------------------------------------------ openings

    /** The head of a round arch five wide through a wall along x (or z), its middle at (x, z): the haunches in row y, the shoulders and crown over them; open under them. */
    void arch5(int x, int y, int z, boolean alongX) {
        int lo = alongX ? W : N, hi = alongX ? E : S, dx = alongX ? 1 : 0, dz = 1 - dx;
        put(x - 2 * dx, y, z - 2 * dz, c(ARCH, lo, HAUNCH));
        put(x + 2 * dx, y, z + 2 * dz, c(ARCH, hi, HAUNCH));
        for (int t = -1; t <= 1; t++) put(x + dx * t, y, z + dz * t, AIR);
        put(x - dx, y + 1, z - dz, c(ARCH, lo, SHOULDER));
        put(x, y + 1, z, c(ARCH, lo, CROWN));
        put(x + dx, y + 1, z + dz, c(ARCH, hi, SHOULDER));
    }

    /** An opening five wide, {@code rows} open rows from y 1 and the arch over them. */
    void door5(int x, int z, boolean alongX, int rows) {
        int dx = alongX ? 1 : 0, dz = 1 - dx;
        for (int t = -2; t <= 2; t++) fill(x + dx * t, 1, z + dz * t, x + dx * t, rows, z + dz * t, AIR);
        arch5(x, rows + 1, z, alongX);
    }

    /** A round-headed opening three wide, its middle at (x, z): {@code rows} rows from y, then its head; glazed or open. */
    void window(int x, int y, int z, boolean alongX, int rows, boolean glazed) {
        int lo = alongX ? W : N, hi = alongX ? E : S, dx = alongX ? 1 : 0, dz = 1 - dx;
        int pane = glazed ? c(GLASS, alongX ? 0 : 1) : AIR;
        for (int r = 0; r < rows; r++)
            for (int t = -1; t <= 1; t++) put(x + dx * t, y + r, z + dz * t, pane);
        put(x - dx, y + rows, z - dz, c(ARCH, lo, WHAUNCH));
        put(x, y + rows, z, pane);
        put(x + dx, y + rows, z + dz, c(ARCH, hi, WHAUNCH));
        put(x - dx, y + rows + 1, z - dz, c(ARCH, lo, WSHOULDER));
        put(x, y + rows + 1, z, c(ARCH, lo, WCROWN));
        put(x + dx, y + rows + 1, z + dz, c(ARCH, hi, WSHOULDER));
    }

    // ------------------------------------------------------------------------------------------------ the hall

    /** The outer walls' open arcades, the nave's columns and arches, the clerestory, the two gables. */
    private void hall() {
        // the long walls: a pier on every bay line with its pilaster, a round arch five wide between, the cornice
        for (int side = 0; side < 2; side++) {
            int z = side == 0 ? HZ0 : HZ1, out = side == 0 ? -1 : 1;
            for (int x = HX0 + 1; x < HX1; x++) {
                fill(x, 1, z, x, EAVE - 1, z, ASHLAR);
                put(x, 1, z, DRESSED);
                put(x, EAVE, z, STRING);
                if ((x - HX0) % 6 == 0) { // the pilaster, under the eaves' stair: a set-off course halfway, a dressed cap
                    put(x, 1, z + out, DRESSED);
                    fill(x, 2, z + out, x, EAVE - 2, z + out, ASHLAR);
                    put(x, 5, z + out, DRESSED);
                    put(x, EAVE - 1, z + out, DRESSED);
                } else put(x, EAVE - 1, z + out, c(STAIR, side == 0 ? S : N, 1)); // the cornice under the aisle's eaves
                put(x, SILL, side == 0 ? AZ0 - 1 : AZ1 + 1, c(STAIR, side == 0 ? S : N, 1)); // a string course over the aisle roof, under the clerestory
                put(x, PLATE - 1, side == 0 ? AZ0 - 1 : AZ1 + 1, c(STAIR, side == 0 ? S : N, 1)); // the cornice under the nave's eaves
            }
            for (int k = 0; k < 12; k++) door5(bay(k) + 3, z, true, 4);
        }
        // the nave's arcades: round columns on the bay lines, arches over them, the wall up to the clerestory; the clerestory in timber
        for (int z : new int[] {AZ0, AZ1})
            for (int x = HX0 + 1; x < HX1; x++) {
                boolean line = (x - HX0) % 6 == 0, post = (x - HX0) % 3 == 0;
                if (line) for (int y = 1; y <= 7; y++) put(x, y, z, c(COLUMN, y == 1 ? 0 : y == 7 ? 2 : 1));
                fill(x, 8, z, x, SILL - 1, z, ASHLAR);
                put(x, SILL, z, c(BEAM, 1));
                for (int y = SILL + 1; y < PLATE - 1; y++) put(x, y, z, post ? c(BEAM, 0) : c(GLASS, 0));
                put(x, PLATE - 1, z, post ? c(BEAM, 0) : PLASTER);
                put(x, PLATE, z, c(BEAM, 1));
            }
        for (int k = 0; k < 12; k++)
            for (int z : new int[] {AZ0, AZ1}) arch5(bay(k) + 3, 8, z, true);
        gableEnd(HX0, W);
        gableEnd(HX1, E);
    }

    /** A coped gable over the end wall at x on the nave's line, sloping from lo to hi (the roof's eaves), its string at y. */
    private void gable(int x, int lo, int hi, int y, int face) {
        int mid = (lo + hi) / 2, out = face == W ? -1 : 1, back = face == W ? E : W, top = y + mid - lo;
        for (int z = lo; z <= hi; z++) {
            int d = Math.min(z - lo, hi - z), low = z < mid ? N : S;
            if (d == 0) continue; // over the aisles' roofs: the buttresses' caps stand at its feet
            put(x, y, z, STRING);
            fill(x, y + 1, z, x, y + d, z, ASHLAR);
            if (Math.abs(z - mid) > 1) {
                put(x, y + d + 1, z, c(RAKE, low));
                put(x + out, y + d, z, c(STAIR, back, 1)); // the corbel table under the raking cornice
            }
        }
        // the bell-cote: two dressed piers, the bell between them under a coped head with a finial
        for (int z = mid - 1; z <= mid + 1; z += 2) {
            fill(x, top - 1, z, x, top + 2, z, DRESSED);
            put(x + out, top - 1, z, c(STAIR, back, 1));
        }
        fill(x, top + 1, mid, x, top + 2, mid, AIR);
        set("market_bell", x, top + 2, mid, face, 0, HUNG);
        fill(x, top + 3, mid - 1, x, top + 3, mid + 1, DRESSED);
        put(x, top + 4, mid - 1, c(RAKE, N));
        put(x, top + 4, mid + 1, c(RAKE, S));
        put(x, top + 4, mid, FINIAL);
    }

    /** A moulded label over an arch head through the end wall, standing out one: the head's stones again, a dripstone over them. */
    private void archivolt(int x, int out, int back, int z, int y, int half, boolean label) {
        for (int t = -half; t <= half; t++)
            for (int dy = 0; dy <= 1; dy++) {
                int code = s0(x, y + dy, z + t);
                if ((code & 255) == ARCH && code >= 0) put(x + out, y + dy, z + t, code);
            }
        if (!label) return;
        put(x + out, y + 1, z - half, c(STAIR, back, 1));
        put(x + out, y + 1, z + half, c(STAIR, back, 1));
        for (int t = -half + 1; t <= half - 1; t++) put(x + out, y + 2, z + t, c(STAIR, back, 1));
    }

    /**
     * An end wall at x, its face looking {@code face}: stone to the roofs, the nave's coped gable and the aisles' raking
     * half gables, buttresses on the arcade lines and the corners; the great door, two side doors, the aisles' arches,
     * three windows over the door, a louvred vent in the gable; the west one with the clock on a dressed panel.
     */
    private void gableEnd(int x, int face) {
        int out = face == W ? -1 : 1;
        for (int z = HZ0; z <= HZ1; z++) {
            int top = z < AZ0 || z > AZ1 ? aisleRoof(z) : PLATE - 1;
            fill(x, 1, z, x, top, z, ASHLAR);
            put(x, 1, z, DRESSED);
            if (z < AZ0 || z > AZ1) put(x, top + 1, z, c(RAKE, z < AZ0 ? N : S));
            if (z >= AZ0 && z <= AZ1) put(x, EAVE, z, STRING);
        }
        for (int z : new int[] {HZ0 - 1, HZ1 + 1}) { // the aisles' kneelers on pilasters
            put(x, 1, z, DRESSED);
            fill(x, 2, z, x, EAVE - 2, z, ASHLAR);
            put(x, EAVE - 1, z, c(STAIR, z < HZC ? S : N, 1));
            put(x, EAVE, z, DRESSED);
            put(x, EAVE + 1, z, c(RAKE, z < HZC ? N : S));
        }
        gable(x, AZ0 - 1, AZ1 + 1, PLATE, face);
        int back = face == W ? E : W;
        for (int z : new int[] {AZ0, AZ1}) { // buttresses on the arcade lines, to the clerestory's plate, and at the corners
            put(x + out, 1, z, DRESSED);
            fill(x + out, 2, z, x + out, PLATE - 2, z, ASHLAR);
            put(x + out, PLATE - 1, z, c(STAIR, face == W ? E : W));
        }
        for (int z : new int[] {HZ0, HZ1}) {
            put(x + out, 1, z, DRESSED);
            fill(x + out, 2, z, x + out, EAVE - 1, z, ASHLAR);
            put(x + out, EAVE, z, c(STAIR, face == W ? E : W));
        }
        door5(x, HZC, false, 6); // the great door, the cart door at the east; their heads and the windows' and side doors' moulded
        archivolt(x, out, back, HZC, 7, 2, true);
        for (int z : new int[] {HZC - 5, HZC + 5}) {
            window(x, 1, z, false, 4, false);
            archivolt(x, out, back, z, 5, 1, false);
        }
        for (int z : new int[] {(HZ0 + AZ0) / 2, (AZ1 + HZ1) / 2}) {
            door5(x, z, false, 4);
            archivolt(x, out, back, z, 5, 2, true);
        }
        for (int z = AZ0 + 1; z < AZ1; z++) put(x + out, EAVE, z, c(STAIR, back, 1)); // the string course at the eaves, standing out
        for (int z : new int[] {HZC - 6, HZC + 6}) { // two windows over the door, either side of the clock
            fill(x, 10, z - 1, x, 10, z + 1, DRESSED);
            window(x, 11, z, false, 2, true);
        }
        for (int z = AZ0 + 1; z < AZ1; z++) put(x, SILL, z, STRING);
        // the clock, seven across, on a dressed panel framed by a moulding, a corbelled ledge under it and a hood over it
        fill(x, 14, HZC - 4, x, PLATE, HZC + 4, DRESSED);
        for (int z : new int[] {HZC - 5, HZC + 5}) fill(x, 15, z, x, PLATE, z, STRING);
        for (int z = HZC - 3; z <= HZC + 3; z++) {
            put(x + out, 14, z, c(STAIR, back, 1));
            put(x + out, PLATE, z, c(STAIR, back, 0));
        }
        for (int r = 0; r < 5; r++)
            for (int p = 0; p < 5; p++) {
                int i = r * 5 + p;
                set("market_clock_" + i / 4, x + out, 16 + r, face == W ? HZC + 2 - p : HZC - 2 + p, face, i % 4, LEANS);
            }
        // the upper field: an arched triple window, the louvred vent over it
        window(x, PLATE + 1, HZC, false, 2, true);
        for (int z : new int[] {HZC - 4, HZC + 4}) window(x, PLATE + 1, z, false, 1, true);
        fill(x, PLATE + 5, HZC - 1, x, PLATE + 5, HZC + 1, c(SLAB, 0, 1));
        fill(x, PLATE + 6, HZC - 1, x, PLATE + 7, HZC + 1, LOUVRE);
    }

    // ------------------------------------------------------------------------------------------------ the roofs

    /** The aisles' lean-to roofs and the nave's tall roof in shingles, boards under them, the ridge capped; the lantern on the ridge. */
    private void roof() {
        for (int x = HX0 + 1; x < HX1; x++) {
            boolean lantern = x >= LX0 && x <= LX1;
            for (int z = HZ0 - 1; z <= HZ1 + 1; z++) {
                int a = aisleRoof(z);
                if (a >= 0) {
                    int face = z < HZC ? S : N;
                    put(x, a, z, c(SH_STAIR, face));
                    if (z > HZ0 && z < HZ1) put(x, a - 1, z, c(PLANK_STAIR, face, 1));
                }
                int n = naveRoof(z);
                if (n < 0) continue;
                if (z == HZC) {
                    if (lantern) continue;
                    put(x, n, z, SHINGLE);
                    put(x, n + 1, z, c(SH_SLAB, 0));
                    continue;
                }
                if (lantern && Math.abs(z - HZC) <= 1) continue; // open under the lantern
                int face = z < HZC ? S : N;
                put(x, n, z, c(SH_STAIR, face));
                if (z > AZ0 && z < AZ1) put(x, n - 1, z, c(PLANK_STAIR, face, 1));
            }
        }
        // the lantern: louvred sides on the roof, its own little roof with a capped ridge, louvred ends under its gables
        int sill = naveRoof(HZC - 2) + 1;
        for (int x = LX0 - 1; x <= LX1 + 1; x++)
            for (int z = HZC - 3; z <= HZC + 3; z++) {
                int r = lanternRoof(z);
                if (z == HZC) {
                    put(x, r, z, SHINGLE);
                    put(x, r + 1, z, c(SH_SLAB, 0));
                } else put(x, r, z, c(SH_STAIR, z < HZC ? S : N));
                if (x >= LX0 && x <= LX1 && Math.abs(z - HZC) == 2) {
                    boolean post = (x - LX0) % 6 == 0;
                    fill(x, sill, z, x, r - 1, z, post ? c(BEAM, 0) : LOUVRE);
                }
                if (x >= LX0 && x <= LX1 && Math.abs(z - HZC) < 2) put(x, r - 1, z, c(PLANK_STAIR, z < HZC ? S : z > HZC ? N : S, 1));
            }
        for (int x : new int[] {LX0, LX1})
            for (int z = HZC - 1; z <= HZC + 1; z++) {
                fill(x, sill, z, x, sill + 2, z, LOUVRE);
                fill(x, sill + 3, z, x, lanternRoof(z) - 1, z, PLASTER);
            }
    }

    /** The open trusses on every bay line: tie beam on knee braces, collar and purlins, king post and ridge piece; the lantern's ties; the aisles' cross beams. */
    private void timbers() {
        int collar = naveRoof(HZC - 4) - 1, ridge = naveRoof(HZC) - 1, sill = naveRoof(HZC - 2) + 1;
        for (int k = 1; k < 12; k++) {
            int x = bay(k);
            boolean lantern = x >= LX0 && x <= LX1;
            for (int z = AZ0 + 1; z < AZ1; z++) put(x, PLATE, z, c(BEAM, 2));
            put(x, PLATE - 1, AZ0 + 1, c(BRACKET, S));
            put(x, PLATE - 1, AZ1 - 1, c(BRACKET, N));
            for (int z = HZC - 4; z <= HZC + 4; z++) put(x, collar, z, c(BEAM, 2));
            fill(x, PLATE + 1, HZC, x, lantern ? collar - 1 : ridge - 1, HZC, c(BEAM, 0));
            put(x, collar - 1, HZC - 1, c(BRACKET, N));
            put(x, collar - 1, HZC + 1, c(BRACKET, S));
            if (lantern) for (int z = HZC - 1; z <= HZC + 1; z++) put(x, lanternRoof(HZC - 2) - 1, z, c(BEAM, 2));
            for (int side = 0; side < 2; side++) { // the aisle's cross beam from the outer pier to the arcade wall, on knee braces
                int z0 = side == 0 ? HZ0 + 1 : AZ1 + 1, z1 = side == 0 ? AZ0 - 1 : HZ1 - 1;
                for (int z = z0; z <= z1; z++) put(x, EAVE - 1, z, c(BEAM, 2));
                put(x, EAVE - 2, z0, c(BRACKET, S));
                put(x, EAVE - 2, z1, c(BRACKET, N));
            }
        }
        for (int x = HX0 + 1; x < HX1; x++) {
            for (int z : new int[] {HZC - 4, HZC + 4}) put(x, collar, z, c(BEAM, 1));
            if (x < LX0 || x > LX1) put(x, ridge, HZC, c(BEAM, 1));
        }
        for (int x = LX0; x <= LX1; x++) for (int z : new int[] {HZC - 2, HZC + 2}) put(x, sill - 1, z, c(BEAM, 1)); // the lantern's sills over the opening
    }

    // ------------------------------------------------------------------------------------------------ the floor and the stalls

    /** The floor: the walk's pale band and its worn flags, the stalls' flags, setts in the aisles; then the stall bays by trade. */
    private void stalls() {
        for (int x = HX0 + 1; x < HX1; x++)
            for (int z = HZ0 + 1; z < HZ1; z++) {
                int dz = Math.abs(z - HZC);
                put(x, 0, z, dz <= 1 ? (h(x, z, 3) < 0.06 ? RED : PALE) : dz <= 4 ? c(FLAG, 2) : dz <= 8 ? c(FLAG, 1) : c(COBBLE, 2));
            }
        // the trades, two bays each, the north row's front looking south and the south row's north; the walk between
        String[][] trades = {{"meat", "bread"}, {"fish", "cheese"}, null, {"spice", "greens"}, {"greens", null}};
        for (int t = 0; t < trades.length; t++) {
            if (trades[t] == null) continue;
            for (int side = 0; side < 2; side++) {
                String trade = trades[t][side];
                if (trade == null) continue;
                for (int b = 0; b < 2; b++) bay(1 + 2 * t + b, side == 1, trade, b, t == 4);
            }
        }
        tavern();
        stores();
        entrance();
        aisles();
    }

    /** The row z for a stall's back, keeper or counter row on the north (or the south) side. */
    static int row(int north, boolean south) {
        return south ? 2 * HZC - north : north;
    }

    /** The stall posts on a bay's two lines, the hood over its counter with a lantern in its middle, and the sign on the hood; front looking f. */
    private void frame(int k, boolean south, int signPart, String sign) {
        int f = south ? N : S, zc = row(COUNTER, south), x0 = bay(k);
        for (int x : new int[] {x0, x0 + 6}) tall("market_stall_post", x, 1, zc, f, STANDS, 0, 1, 2);
        boolean lowFirst = f == N;
        for (int i = 1; i <= 5; i++) set("market_canopy", x0 + i, 3, zc, f, i == 3 ? 0 : i == 1 ? (lowFirst ? 1 : 3) : i == 5 ? (lowFirst ? 3 : 1) : 2, FREE);
        if (sign != null) set(sign, x0 + 3, 4, zc, f, signPart, STANDS);
        for (int x : new int[] {x0, x0 + 6}) // a lantern on the post toward the walk; the shared posts once, the row's last at its east end
            if (x == x0 || k == 10 || k == 4 && !south) set("market_wall_lantern", x, 2, zc + (south ? -1 : 1), f, 0, LEANS);
    }

    /**
     * One stall bay: posts, hood and sign; a counter of four with the way behind it at the fifth cell (by the pair's middle post); behind the
     * keeper, the trade's racks. {@code b} the bay's place in its pair (0 west).
     */
    private void bay(int k, boolean south, String trade, int b, boolean fruit) {
        int f = south ? N : S, x0 = bay(k), zb = row(BACK, south), zc = row(COUNTER, south);
        int sp = switch (trade) {
            case "meat" -> 0;
            case "fish" -> 1;
            case "bread" -> 2;
            case "cheese" -> 3;
            case "spice" -> 4;
            default -> 5;
        };
        frame(k, south, sp & 3, sp < 4 ? "market_sign" : "market_sign_b");
        run("market_counter_" + trade, b == 0 ? x0 + 1 : x0 + 2, 1, zc, 4, f, STANDS);
        for (int x = x0 + 1; x <= x0 + 5; x++) {
            int i = x - x0;
            switch (trade) {
                case "meat" -> {
                    if (i <= 3) tall("market_meat_rail", x, 1, zb, f, STANDS, 0, 1);
                    else set(i == 4 ? "market_block" : "street_barrels", x, 1, zb, f, i == 4 ? 0 : 1, STANDS);
                }
                case "fish" -> set(i % 2 == 1 ? "market_ice_tub" : i == 2 ? "street_barrels" : "street_crates", x, 1, zb, f, i % 2 == 1 ? 0 : i == 2 ? 0 : 2, STANDS);
                case "bread" -> {
                    if (i <= 4) tall("market_bread_rack", x, 1, zb, f, STANDS, 0, 1);
                    else set("street_sacks", x, 1, zb, f, 1, STANDS);
                }
                case "cheese" -> {
                    if (i <= 4) tall("market_cheese_shelf", x, 1, zb, f, STANDS, 0, 1);
                    else set("street_barrels", x, 1, zb, f, 2, STANDS);
                }
                case "spice" -> {
                    if (i <= 3) tall("market_spice_shelf", x, 1, zb, f, STANDS, 0, 1);
                    else set("street_sacks", x, 1, zb, f, i & 1, STANDS);
                }
                default -> set(i == 5 ? "street_crates" : "market_produce_stand", x, 1, zb, f, i == 5 ? 1 : (i + (fruit ? 1 : 0)) & 1, STANDS);
            }
        }
    }

    /** The tavern corner, south bays 9 and 10: its counter of two runs with the keeper's way between, kegs and the grill behind, the hood and the ale sign. */
    private void tavern() {
        for (int k = 9; k <= 10; k++) {
            int x0 = bay(k), zb = row(BACK, true), zc = row(COUNTER, true);
            frame(k, true, 2, k == 9 ? "market_sign_b" : null);
            run("market_tavern_counter", k == 9 ? x0 + 1 : x0 + 2, 1, zc, 4, N, STANDS);
            for (int x = x0 + 1; x <= x0 + 5; x++) {
                int i = x - x0;
                if (k == 10 && i == 3) set("market_grill", x, 1, zb, N);
                else if (i == 2 || i == 4) set("market_keg_rack", x, 1, zb, N);
                else set(i == 1 ? "market_shelf" : "street_barrels", x, 1, zb, N, i == 1 ? 0 : 1, STANDS);
                if (i == 1) set("market_shelf", x, 2, zb, N, 1, FREE);
            }
        }
    }

    /** The stores in the east bay, north and south: board screens two high with a door, shelves, crates, barrels and sacks. */
    private void stores() {
        int x0 = bay(11);
        for (int side = 0; side < 2; side++) {
            boolean south = side == 1;
            int zb = row(BACK, south), zk = row(KEEP, south), zc = row(COUNTER, south), f = south ? N : S;
            for (int x = x0 + 1; x < HX1; x++) if (x != x0 + 3) fill(x, 1, zc, x, 2, zc, PLANKS);
            for (int z : new int[] {zb, zk}) fill(x0, 1, z, x0, 2, z, PLANKS);
            for (int x = x0 + 1; x < HX1; x++) {
                int i = x - x0;
                if (i == 1 || i == 2) tall("market_shelf", x, 1, zb, f, STANDS, 0, 1);
                else set(i == 3 ? "street_sacks" : i == 4 ? "street_crates" : "street_barrels", x, 1, zb, f, i % 3, STANDS);
                if (i == 5) set("street_crates", x, 1, zk, f, 2, STANDS);
            }
        }
    }

    /** The west bay inside the great door: notices on the gable's inner face, benches, the porters' sack barrows and goods. */
    private void entrance() {
        int x = HX0 + 1;
        for (int side = 0; side < 2; side++) {
            boolean south = side == 1;
            int z = row(BACK, south), f = south ? N : S;
            tall("street_notice_board", x, 1, z, E, LEANS, 0, 1);
            run("street_bench", x + 1, 1, z, 2, f, STANDS);
            if (south) {
                set("street_sacks", x + 3, 1, z, f, 0, STANDS);
                set("street_crates", x + 4, 1, z, f, 1, STANDS);
            } else {
                set("market_sack_barrow", x + 3, 1, z, f);
                set("market_sack_barrow", x + 4, 1, z, f);
            }
        }
    }

    /** The aisles: goods stacked under the arcade's arches behind each trade, ice and blocks, and the tavern's tables and benches in the south aisle. */
    private void aisles() {
        for (int k = 0; k < 12; k++) {
            int x0 = bay(k);
            for (int side = 0; side < 2; side++) {
                boolean south = side == 1;
                int z = south ? AZ1 + 1 : AZ0 - 1, f = south ? S : N;
                if (south && (k == 9 || k == 10)) { // the tavern's tables
                    int zt = (AZ1 + HZ1) / 2;
                    run("market_trestle", x0 + 2, 1, zt, 3, N, STANDS);
                    run("street_bench", x0 + 2, 1, zt - 1, 3, S, STANDS);
                    run("street_bench", x0 + 2, 1, zt + 1, 3, N, STANDS);
                    continue;
                }
                if (k == 0 || k == 5 || k == 6) continue; // the ways in and the middle stay clear
                String[] goods = switch (k) {
                    case 1, 2 -> south ? new String[] {"street_sacks", "street_crates"} : new String[] {"market_block", "street_barrels"};
                    case 3, 4 -> south ? new String[] {"street_crates", "street_barrels"} : new String[] {"market_ice_tub", "street_crates"};
                    case 11 -> new String[] {"street_crates", "street_barrels"};
                    default -> new String[] {"street_crates", "street_sacks"};
                };
                set(goods[0], x0 + 2, 1, z, f, goods[0].startsWith("market") ? 0 : k % 3, STANDS);
                set(goods[1], x0 + 4, 1, z, f, goods[1].startsWith("market") ? 0 : (k + 1) % 3, STANDS);
            }
        }
    }

    /** The middle under the lantern: the market reeve's board office in the north row, the weighmaster's table and great balance in the south. */
    private void middle() {
        int x0 = bay(5), x1 = bay(7);
        // the office: board walls two high, a door at its west end, the desk under a window in its front, a board ceiling; the corner posts stand
        for (int x = x0; x <= x1; x++)
            for (int z = BACK; z <= COUNTER; z++) {
                boolean corner = z == COUNTER && (x == x0 || x == x1), wall = x == x0 || x == x1 || z == COUNTER;
                if (corner) continue;
                if (wall && !(z == COUNTER && x == x0 + 1)) fill(x, 1, z, x, 2, z, PLANKS);
                put(x, 3, z, c(PLANK_SLAB, 0, 0));
            }
        for (int x = x0 + 5; x <= x0 + 7; x++) put(x, 2, COUNTER, AIR); // the window over the desk
        run("market_reeve_desk", x0 + 5, 1, COUNTER, 3, S, STANDS);
        for (int x = x0 + 2; x <= x0 + 4; x++) tall("market_shelf", x, 1, BACK, S, STANDS, 0, 1);
        for (int x = x0 + 8; x <= x0 + 10; x++) tall("market_shelf", x, 1, BACK, S, STANDS, 0, 1);
        set("market_strongbox", x0 + 6, 1, BACK, S);
        set("market_stool", x0 + 5, 1, KEEP, S);
        // the weighmaster: the great balance in its frame, his table with the weights, sacks waiting their turn; the hood and the scales' sign over it
        int zb = row(BACK, true), zc = row(COUNTER, true), xm = bay(6);
        for (int k = 5; k <= 6; k++) frame(k, true, 3, k == 5 ? "market_sign_b" : null);
        tall("market_weigh_beam", xm, 1, zc, N, STANDS, 0, 1);
        spots.removeIf(s -> s.what().equals("market_stall_post") && s.x() == xm && s.z() == zc && s.part() < 2); // the balance stands on the middle post's line, under its head
        run("market_weigh_table", xm - 4, 1, zc, 3, N, STANDS);
        set("street_sacks", xm + 2, 1, zc, N, 0, STANDS);
        set("street_sacks", xm + 3, 1, zc, N, 2, STANDS);
        set("street_crates", xm + 4, 1, zc, N, 0, STANDS);
        for (int x = x0 + 2; x <= x0 + 3; x++) tall("market_shelf", x, 1, zb, N, STANDS, 0, 1);
        set("street_barrels", x1 - 2, 1, zb, N, 0, STANDS);
        set("street_crates", x1 - 3, 1, zb, N, 1, STANDS);
    }

    // ------------------------------------------------------------------------------------------------ light

    /**
     * The hall's lamps: a lantern on a chain in every arch of the nave's arcades, a lantern on a bracket on every outer
     * pier's inner face, lamp standards down the walk's middle on the bay lines, lanterns on the gables outside; the hoods'
     * lanterns are set with the stalls, two inside the office.
     */
    private void lights() {
        for (int k = 0; k < 12; k++)
            for (int z : new int[] {AZ0, AZ1}) tall("market_lantern", bay(k) + 3, 6, z, N, HUNG, 1, 0, 0);
        for (int k = 1; k < 12; k++) {
            set("market_wall_lantern", bay(k), 3, HZ0 + 1, S, 0, LEANS);
            set("market_wall_lantern", bay(k), 3, HZ1 - 1, N, 0, LEANS);
            if (k < 5 || k > 7) set("market_wall_lantern", bay(k), 4, AZ0 + 1, S, 0, LEANS); // on the arcade's columns, facing the walk (the office's ceiling covers the middle)
            set("market_wall_lantern", bay(k), 4, AZ1 - 1, N, 0, LEANS);
        }
        for (int z : new int[] {AZ0 + 1, AZ1 - 1, HZC - 3, HZC + 3}) { // inside the gables, over the notices and the stores, and by the great doors
            set("market_wall_lantern", HX0 + 1, 3, z, E, 0, LEANS);
            set("market_wall_lantern", HX1 - 1, 3, z, W, 0, LEANS);
        }
        set("market_wall_lantern", bay(5) + 1, 2, KEEP, E, 0, LEANS); // in the office, on its end walls
        for (int k = 5; k <= 6; k++) set("market_wall_lantern", bay(k) + 3, 2, COUNTER + 1, S, 0, LEANS); // on its front, either side of the window
        set("market_wall_lantern", bay(7) - 1, 2, KEEP, W, 0, LEANS);
        for (int z : new int[] {HZC - 3, HZC + 3}) { // outside, either side of the great doors
            set("market_wall_lantern", HX0 - 1, 4, z, W, 0, LEANS);
            set("market_wall_lantern", HX1 + 1, 4, z, E, 0, LEANS);
        }
    }
}
