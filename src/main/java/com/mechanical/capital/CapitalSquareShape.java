package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Great Square's built things as pure geometry (docs/capital-plan.md, "Great Square: bygget"): every block as a plan
 * position, a height over the square's paving block and a material code. No game types, so it is run and drawn outside
 * the game; {@link CapitalSquare} turns the codes into blocks, {@link CapitalSquareGrounds} lays the paving and what
 * stands on it.
 * <p>
 * The fountain in the middle ({@link CapitalSquareFountain}'s cells, turned into its four quarters), five market arcades
 * on the square's straighter sides (stone columns and round arches before a back wall, under a lean-to slate roof), the
 * herald's dais, the well and the pillory.
 */
final class CapitalSquareShape {
    interface Out {
        void put(int x, int y, int z, int code);
    }

    record Piece(String name, int x0, int z0, int x1, int z1, Consumer<CapitalSquareShape> build) {}

    /** A piece of furniture where it is set: its block (without "castle_"), the cell, the way its front looks, its part, what holds it. */
    record Spot(String what, int x, int y, int z, int facing, int part, int hold) {}

    /** What holds a piece: the floor under it, the wall behind it, or nothing the tests ask for (a bowl over the water, a post's upper length). */
    static final int STANDS = 0, LEANS = 1, FREE = 3;

    // materials; a code is material | a << 8 | b << 12 | c << 16
    /** FLAG, COBBLE and FAN are the city's own paving; a: 0 a quiet edge (mossy), 1 the open field, 2 where everyone walks (worn). */
    static final int AIR = 0, FLAG = 1, COBBLE = 2, FAN = 3, PALE = 4, DARK = 5, RED = 6, ASHLAR = 7, DRESSED = 8, SLAB = 9, COLUMN = 10, ARCH = 11, SLATE_SLAB = 12, BEAM = 13,
            COARSE = 14, LOG = 15, LEAF = 16, FURN = 17, STAIRS = 18, SLATE = 19;
    /** Facings: 0 north, 1 east, 2 south, 3 west. */
    static final int N = 0, E = 1, S = 2, W = 3;
    static final int[][] DIR = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    /** The stones of a three-wide round arch (b of ARCH), as the Library's. */
    static final int WHAUNCH = 3, WSHOULDER = 4, WCROWN = 5;
    /** How far behind an arcade its back may be filled to the houses. */
    static final int BACK = 10;
    /** The furniture (a FURN code is FURN | index << 8 | facing << 16 | part << 18): the street set's, the square's own, then the fountain's pieces. */
    static final String[] F_SET;

    static {
        List<String> f = new ArrayList<>(List.of("street_lamp_post", "street_wall_lantern", "street_bench", "street_well", "street_pump", "street_trough",
                "street_notice_board", "street_crates", "street_barrels", "street_sacks", "street_planter", "street_handcart", "street_stall_counter",
                "square_stall_produce", "square_stall_bread", "square_stall_cloth", "square_stall_pots", "square_awning_madder", "square_awning_ochre", "square_awning_moss", "square_awning_lantern_madder", "square_awning_lantern_ochre", "square_awning_lantern_moss",
                "square_banner_pole", "square_pillory", "square_proclamation_stone", "square_herald_stand", "square_scales", "square_yoke", "square_finial", "square_urn", "square_pavilion_post"));
        for (int i = 0; i < CapitalSquareFountain.PIECES; i++) f.add("square_fountain_" + i);
        for (int i = 0; i < CapitalSquareFountain.TERRACE_PIECES; i++) f.add("square_terrace_" + i);
        F_SET = f.toArray(String[]::new);
    }

    /** The fountain's axis (the middle of this cell); the square's box. */
    static final int CX = -58, CZ = 132, X0 = -134, X1 = 19, Z0 = 74, Z1 = 191;
    /** The arcades: the first cell of the back wall, bays, whether it runs along x (else z), the way in to the square. */
    static final int[][] ARCADES = {{-71, 80, 9, 1, S}, {-92, 182, 4, 1, N}, {-50, 182, 6, 1, N}, {13, 131, 6, 0, W}, {-129, 104, 6, 0, E}};
    /** Where the square is (set by the game's side, or by whoever draws it outside the game): the arcades fill their backs to the houses on it. */
    static CapitalSquareGrounds.Land land = (x, z) -> 0;
    /** The terrace's height (its paving block's top over the square's), and the fountain's pedestal top over the terrace (where the bronze king stands). */
    static final int TERRACE_UP = 2, PEDESTAL = 11;
    /** The dais (its middle), the well and the pillory. */
    static final int[] DAIS = {-116, 114}, WELL = {-104, 151}, PILLORY = {-113, 147};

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
    /** Writes outside the piece's box (lost in the game). */
    int astray;
    /** The places this piece set furniture. */
    final List<Spot> spots = new ArrayList<>();

    CapitalSquareShape(Out out) {
        this.out = out;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("square fountain", CX - 27, CZ - 27, CX + 27, CZ + 27, CapitalSquareShape::fountain));
        for (int i = 0; i < ARCADES.length; i++) {
            int[] a = ARCADES[i];
            int len = a[2] * 4, dx = a[3] == 1 ? 1 : 0, dz = 1 - dx, ix = DIR[a[4]][0], iz = DIR[a[4]][1];
            int xa = a[0] - dx * 2 - ix * BACK, za = a[1] - dz * 2 - iz * BACK, xb = a[0] + dx * (len + 2) + ix * 5, zb = a[1] + dz * (len + 2) + iz * 5;
            l.add(new Piece("square arcade " + new String[] {"north", "south west", "south east", "east", "west"}[i], Math.min(xa, xb), Math.min(za, zb),
                    Math.max(xa, xb), Math.max(za, zb), s -> s.arcade(a)));
        }
        l.add(new Piece("square dais", DAIS[0] - 8, Math.min(DAIS[1] - 8, WELL[1] - 6), WELL[0] + 8, WELL[1] + 6, CapitalSquareShape::civic));
        return l;
    }

    /** Runs one piece into the sink; y is given over {@code ground}, the paving block. */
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

    /** A piece of several cells one over the other from y, in the parts given. */
    void tall(String what, int x, int y, int z, int facing, int... parts) {
        for (int i = 0; i < parts.length; i++) set(what, x, y + i, z, facing, parts[i], i == 0 ? STANDS : FREE);
    }

    /** A lamp post four cells high: foot, two lengths of shaft, the lantern (or two on a cross arm). */
    void lamp(int x, int y, int z, boolean pair) {
        tall("street_lamp_post", x, y, z, N, 0, 1, 1, pair ? 3 : 2);
    }

    /** A banner pole five cells high, its banner madder or ochre. */
    void banner(int x, int y, int z, int facing, boolean ochre) {
        tall("square_banner_pole", x, y, z, facing, 0, 1, 1, 1, ochre ? 3 : 2);
    }

    /**
     * A run of n cells from (x, z) toward +x (or +z), its front looking {@code facing}: the piece's own west end (part 1)
     * lies at the low end when it looks north or east.
     */
    void run(String what, int x, int y, int z, int n, int facing, int hold) {
        boolean alongX = facing == N || facing == S, lowFirst = facing == N || facing == E;
        for (int i = 0; i < n; i++)
            set(what, alongX ? x + i : x, y, alongX ? z : z + i, facing, n == 1 ? 0 : i == 0 ? (lowFirst ? 1 : 3) : i == n - 1 ? (lowFirst ? 3 : 1) : 2, hold);
    }

    // ------------------------------------------------------------------------------------------------ the fountain

    /**
     * The terrace and the fountain on it: each a quarter's cells set four times, each a quarter turn on (a cell east and
     * south of the axis goes south and west, and so round). The terrace's whole cells are the square's pale paving; the
     * bronze king stands on the fountain's pedestal, looking south down the square.
     */
    private void fountain() {
        for (int[] cell : CapitalSquareFountain.TERRACE) {
            int x = cell[1], z = cell[2];
            for (int k = 0; k < 4; k++) {
                if (cell[3] < 0) put(CX + x, 1 + cell[0], CZ + z, PALE);
                else set("square_terrace_" + cell[3], CX + x, 1 + cell[0], CZ + z, k, cell[4], cell[0] == 0 ? STANDS : FREE);
                int t = x;
                x = -z;
                z = t;
            }
        }
        for (int[] cell : CapitalSquareFountain.CELLS) {
            int x = cell[1], z = cell[2];
            for (int k = 0; k < (x == 0 && z == 0 ? 1 : 4); k++) {
                set("square_fountain_" + cell[3], CX + x, 1 + TERRACE_UP + cell[0], CZ + z, k, cell[4], cell[0] == 0 ? STANDS : FREE);
                int t = x;
                x = -z;
                z = t;
            }
        }
        fill(CX, 1, CZ, CX, TERRACE_UP, CZ, PALE); // the axis's own cell, which no quarter holds
        tall("square_finial", CX, 1 + TERRACE_UP + PEDESTAL, CZ, S, 0, 1, 2);
    }

    // ------------------------------------------------------------------------------------------------ the arcades

    /** A round-headed opening three wide, its middle at (x, z), running along x (or z): {@code rows} open rows from y, then the two rows of its head. */
    private void arch(int x, int y, int z, boolean alongX, int rows) {
        int lo = alongX ? W : N, hi = alongX ? E : S, dx = alongX ? 1 : 0, dz = 1 - dx;
        for (int r = 0; r <= rows; r++)
            for (int t = -1; t <= 1; t++) if (r < rows || t == 0) put(x + dx * t, y + r, z + dz * t, AIR);
        put(x - dx, y + rows, z - dz, c(ARCH, lo, WHAUNCH));
        put(x + dx, y + rows, z + dz, c(ARCH, hi, WHAUNCH));
        put(x - dx, y + rows + 1, z - dz, c(ARCH, lo, WSHOULDER));
        put(x, y + rows + 1, z, c(ARCH, lo, WCROWN));
        put(x + dx, y + rows + 1, z + dz, c(ARCH, hi, WSHOULDER));
    }

    /**
     * A market arcade: a back wall of ashlar seven high (carried back to the houses), a walk three wide, a
     * front of columns three high with round arches between them, an arch across each end, tie beams, and one lean-to
     * roof of slate falling half a block a row toward the square, a row out over the front and the ends.
     */
    private void arcade(int[] a) {
        boolean alongX = a[3] == 1;
        int len = a[2] * 4, dx = alongX ? 1 : 0, dz = 1 - dx, in = a[4], ix = DIR[in][0], iz = DIR[in][1];
        // behind it, the back wall carried on to the houses, under its roof carried up (no slot left between them); past
        // its ends the same where the houses come within two
        for (int t = -2; t <= len + 2; t++)
            for (int b = -BACK; b <= 0; b++) {
                int x = a[0] + dx * t + ix * b, z = a[1] + dz * t + iz * b;
                boolean end = t < 0 || t > len;
                if (land.kind(x, z) != 1 || b == 0 && !end) continue;
                if (end) {
                    int o = t < 0 ? -1 : 1;
                    boolean narrow = false;
                    for (int k = 1; k <= 2; k++) narrow |= land.kind(x + dx * o * k, z + dz * o * k) != 1;
                    if (!narrow) continue;
                }
                int roof = Math.min(16 - b, 22);
                fill(x, 1, z, x, roof / 2 - 1, z, ASHLAR);
                put(x, roof / 2, z, (roof & 1) == 1 ? SLATE : c(SLATE_SLAB, 0, 0));
            }
        for (int t = -1; t <= len + 1; t++)
            for (int b = 0; b <= 5; b++) {
                int x = a[0] + dx * t + ix * b, z = a[1] + dz * t + iz * b;
                int roof = 16 - b; // in half blocks over the ground: 8 at the back wall, 5.5 at the eaves
                if (t < 0 || t > len) continue; // no eaves past the end walls: the slabs' ends would stand as teeth
                put(x, roof / 2, z, c(SLATE_SLAB, 0, roof & 1));
                if (b == 5) continue;
                boolean end = t == 0 || t == len, line = t % 4 == 0;
                if (b == 0) {
                    fill(x, 1, z, x, 7, z, ASHLAR);
                } else if (b == 4) {
                    put(x, 0, z, PALE);
                    if (end) fill(x, 1, z, x, 5, z, ASHLAR);
                    else if (line) {
                        for (int k = 0; k < 3; k++) put(x, 1 + k, z, c(COLUMN, k));
                        fill(x, 4, z, x, 5, z, DRESSED);
                    }
                } else {
                    put(x, 0, z, c(FLAG, 2));
                    if (end) fill(x, 1, z, x, b == 3 ? 5 : 6, z, ASHLAR);
                    else if (line) put(x, 5, z, c(BEAM, alongX ? 2 : 1));
                }
            }
        for (int k = 0; k < a[2]; k++) {
            int t = k * 4 + 2;
            arch(a[0] + dx * t + ix * 4, 1, a[1] + dz * t + iz * 4, alongX, 3);
        }
        for (int t : new int[] {0, len}) arch(a[0] + dx * t + ix * 2, 1, a[1] + dz * t + iz * 2, !alongX, 3);
        // a lantern on the back wall at every pier's line, and what the arcade keeps
        for (int k = 1; k < a[2]; k++) set("street_wall_lantern", a[0] + dx * k * 4 + ix, 3, a[1] + dz * k * 4 + iz, in, 0, LEANS);
        for (int k = 0; k < a[2]; k++) {
            int x = a[0] + dx * (k * 4 + 1) + ix, z = a[1] + dz * (k * 4 + 1) + iz, kind = (k + a[0] + a[1]) & 3;
            String[] goods = {"street_barrels", "street_crates", "street_sacks"};
            switch (kind) {
                case 0 -> run("street_bench", x, 1, z, 3, in, STANDS);
                case 1 -> { // a shop's counter, its goods behind it at the wall
                    for (int i = 0; i < 3; i++) {
                        set(goods[i], x + dx * i, 1, z + dz * i, in, (k + i) % 3, STANDS);
                        set("street_stall_counter", x + dx * i + ix, 1, z + dz * i + iz, in, (k * 3 + i) & 3, STANDS);
                    }
                }
                case 2 -> {
                    set(goods[k % 3], x, 1, z, in, k % 3, STANDS);
                    set(goods[(k + 1) % 3], x + dx * 2, 1, z + dz * 2, in, (k + 1) % 3, STANDS);
                    set("street_planter", x + dx, 1, z + dz, in, k & 3, STANDS);
                }
                default -> {
                    if (in == W) set("square_scales", x + dx, 1, z + dz, in); // the east arcade keeps the public scales
                    else tall("street_notice_board", x + dx, 1, z + dz, in, 0, 1);
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the dais, the well, the pillory

    /** The herald's dais (two steps up, the stand, four banner poles, the proclamation stone beside it), the well with pump, trough and yoke, and the pillory. */
    private void civic() {
        int x = DAIS[0], z = DAIS[1];
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                boolean rim = Math.abs(dx) == 3 || Math.abs(dz) == 2, corner = Math.abs(dx) == 3 && Math.abs(dz) == 2;
                put(x + dx, 0, z + dz, PALE);
                put(x + dx, 1, z + dz, rim && !corner ? c(SLAB, 0, 0) : DRESSED);
                if (corner) banner(x + dx, 2, z + dz, E, dz < 0);
            }
        set("square_herald_stand", x + 2, 2, z, E);
        tall("square_proclamation_stone", x, 1, z - 5, S, 0, 1);
        tall("street_notice_board", x + 2, 1, z + 5, E, 0, 1);
        lamp(x - 3, 1, z - 5, false);
        lamp(x - 3, 1, z + 5, false);
        // the well on its flags
        x = WELL[0];
        z = WELL[1];
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) put(x + dx, 0, z + dz, Math.max(Math.abs(dx), Math.abs(dz)) == 2 ? DARK : PALE);
        tall("street_well", x, 1, z, N, 0, 1);
        set("square_yoke", x - 2, 1, z - 1, W);
        set("street_pump", x + 4, 1, z - 2, W);
        run("street_trough", x + 4, 1, z + 1, 3, W, STANDS);
        set("street_barrels", x - 1, 1, z + 3, N, 1, STANDS);
        lamp(x + 3, 1, z + 5, false);
        // the pillory on a step
        x = PILLORY[0];
        z = PILLORY[1];
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                put(x + dx, 0, z + dz, DARK);
                put(x + dx, 1, z + dz, dx == 0 && dz == 0 ? DRESSED : c(SLAB, 0, 0));
            }
        tall("square_pillory", x, 2, z, E, 0, 1);
    }
}
