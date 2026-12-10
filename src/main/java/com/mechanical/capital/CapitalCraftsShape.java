package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * The Craft Streets' houses as pure geometry (docs/capital-plan.md, "Craft Streets: bygget"): every block as a plan
 * position, a height over the plot's ground block and a material code. No game types, so it is run and drawn outside the
 * game; {@link CapitalCrafts} turns the codes into blocks, {@link CapitalCraftsGrounds} lays the street, the lanes and
 * what stands in them.
 * <p>
 * Ten workshop houses face each other across Craft Street, five a side, built by hand in the city's own timber frame
 * ({@link CapitalKit}'s blocks and its way of jettying, roofing and framing gables): a ground floor open to the street, its
 * shutters let down as counters and propped up as hoods, the trade inside and spilling out, one or two jettied storeys over
 * it, gables or eaves to the street, dormers and chimneys; each with its hanging sign. The craft guild's hall closes the
 * street's west end.
 */
final class CapitalCraftsShape {
    interface Out {
        void put(int x, int y, int z, int code);
    }

    record Piece(String name, int x0, int z0, int x1, int z1, Consumer<CapitalCraftsShape> build) {}

    /** A piece of the furniture where it is set: what (without "castle_"), the cell, the way its front looks, its part, what holds it. */
    record Spot(String what, int x, int y, int z, int facing, int part, int hold) {}

    static final int STANDS = 0, LEANS = 1, HUNG = 2, FREE = 3;

    // materials; a code is material | a << 8 | b << 12 | c << 16 | d << 20
    static final int AIR = 0, TIMBER = 1, BEAM = 2, CASE = 3, TILE = 4, TSLAB = 5, TSTAIR = 6, PLANK = 7, WSTAIR = 8, COPING = 9, CSTAIR = 10, CSLAB = 11,
            ASHLAR = 12, CORBEL = 13, BRICK = 14, BSTAIR = 15, POT = 16, SHUTTER = 17, DOOR = 18, TROD = 19, COARSE = 20, MUD = 21, COBBLE = 22, FLAG = 23,
            SETT = 24, PALE = 25, FURN = 30;
    static final int N = 0, E = 1, S = 2, W = 3;
    static final int[][] DIR = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    static final int RED = 0, UMBER = 1, SLATE = 2;
    /** The furniture (a FURN code is FURN | index << 8 | facing << 16 | part << 18): the street set's, the market's, then the crafts' own. */
    static final String[] F_SET = {"street_lamp_post", "street_bench", "street_well", "street_trough", "street_notice_board", "street_crates",
            "street_barrels", "street_sacks", "street_handcart", "street_woodpile", "street_planter", "street_gutter_barrel", "street_cellar_hatch", "street_bollard", "street_pump",
            "market_lantern", "market_wall_lantern", "market_shelf", "market_stool", "market_strongbox", "market_cart", "market_trestle",
            "craft_shop_counter", "craft_shop_counter_b", "craft_shop_flap", "craft_sign", "craft_sign_b", "craft_sign_c", "craft_forge", "craft_anvil", "craft_quench_tub",
            "craft_tool_rack", "craft_barrel_new", "craft_hoop_rack", "craft_shaving_horse", "craft_stave_fire", "craft_workbench", "craft_lathe", "craft_plank_stack",
            "craft_sawhorse", "craft_loom", "craft_spinning_wheel", "craft_cloth_bolts", "craft_wool_baskets", "craft_dye_vat", "craft_dye_copper", "craft_skein_rack",
            "craft_candle_rack", "craft_wax_pot", "craft_candle_shelf", "craft_glass_furnace", "craft_marver", "craft_glass_shelf", "craft_potter_wheel", "craft_kiln",
            "craft_pot_shelf", "craft_pots", "craft_cobbler_bench", "craft_boot_rack", "craft_lock_bench", "craft_key_board", "craft_hide_frame", "craft_fleshing_beam",
            "craft_cloth_line", "craft_washing_line", "craft_line_post", "craft_bellows", "craft_coal_bin", "craft_grindstone", "craft_bar_rack", "craft_cullet"};

    /** Craft Street: the north row's fronts, the road, the south row's fronts; the lane across it (its road), the guild hall's front. */
    static final int NF = 264, RZ0 = 267, RZ1 = 271, SF = 274, LX0 = -337, LX1 = -335, GX = -361;
    /** The ground floor's height (its walls y 1..4), a storey's. */
    static final int G = 4, STOREY = 4;
    static final int LEFT = 1, RIGHT = 2, BACK = 4;

    /**
     * A house: its trade, its plan x span, its row (north: its front looks south), timber storeys, a gable to the street or
     * eaves along it, pitch, roof, limewash, a stone ground floor, its jetty, dormers, its door on the right, a seed.
     */
    record House(String trade, int xa, int xb, boolean north, int storeys, boolean gable, int pitch, int roof, int tint, boolean stone, int jetty,
                 boolean dormers, boolean doorRight, int seed) {
        int w() {
            return xb - xa + 1;
        }
    }

    static final int D = 10;
    static final List<House> HOUSES = List.of(
            new House("cooper", -357, -349, true, 2, false, 1, RED, 0, true, 1, true, false, 11),
            new House("weaver", -348, -340, true, 2, true, 2, UMBER, 1, false, 2, false, true, 12),
            new House("chandler", -332, -323, true, 1, false, 2, UMBER, 0, false, 1, false, false, 13),
            new House("glassblower", -322, -314, true, 2, true, 1, RED, 2, true, 1, false, true, 14),
            new House("blacksmith", -313, -305, true, 1, false, 1, UMBER, 3, true, 1, true, false, 15),
            new House("joiner", -357, -349, false, 2, true, 1, UMBER, 3, false, 1, false, false, 21),
            new House("dyer", -348, -340, false, 1, false, 2, RED, 0, true, 1, false, true, 22),
            new House("potter", -332, -323, false, 2, false, 1, RED, 1, true, 2, true, false, 23),
            new House("cobbler", -322, -314, false, 2, true, 2, RED, 0, false, 1, false, true, 24),
            new House("locksmith", -313, -305, false, 2, false, 1, UMBER, 2, false, 1, true, false, 25));

    /** The guild hall at the street's head: fifteen across (z 262..276), eleven deep to the west. */
    static final int GZ0 = 262, GW = 15, GD = 11;

    static int c(int mat, int a) {
        return mat | a << 8;
    }

    static int c(int mat, int a, int b) {
        return mat | a << 8 | b << 12;
    }

    static int c(int mat, int a, int b, int cc) {
        return mat | a << 8 | b << 12 | cc << 16;
    }

    static int furn(String id, int facing, int part) {
        for (int i = 0; i < F_SET.length; i++) if (F_SET[i].equals(id)) return FURN | i << 8 | facing << 16 | part << 18;
        for (int i = 0; i < MORE.length; i++) if (MORE[i].equals(id)) return FURN | (F_SET.length + i & 255) << 8 | facing << 16 | part << 18 | (F_SET.length + i >> 8) << 22;
        throw new IllegalArgumentException("no such piece: " + id);
    }

    /** The pieces other places built with this kit set (the East Craft Market's, then the Inns'), numbered on after F_SET's. */
    static final String[] MORE = java.util.stream.Stream.of(CapitalEastMarketShape.F_SET, CapitalInnShape.F_SET, CapitalBarracksShape.F_SET, CapitalPrisonShape.F_SET, CapitalStablesShape.F_SET, CapitalNoblesShape.F_SET, CapitalSlumShape.F_SET, CapitalForecourtShape.F_SET, CapitalCatacombsShape.F_SET, CapitalSewersShape.F_SET).flatMap(java.util.Arrays::stream).toArray(String[]::new);

    /** The piece of a FURN code. */
    static String piece(int code) {
        int i = (code >> 8 & 255) | (code >> 22 & 3) << 8; // index overflowed 8 bits with the noble quarter
        return i < F_SET.length ? F_SET[i] : MORE[i - F_SET.length];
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
    int astray, writes;
    final List<Spot> spots = new ArrayList<>();

    CapitalCraftsShape(Out out) {
        this.out = out;
    }

    static House house(String trade) {
        for (House hs : HOUSES) if (hs.trade().equals(trade)) return hs;
        throw new IllegalArgumentException(trade);
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        for (House hs : HOUSES)
            l.add(new Piece("crafts " + hs.trade(), hs.xa() - 2, hs.north() ? NF - D - 1 : SF - 4, hs.xb() + 2, hs.north() ? NF + 4 : SF + D + 1, s -> s.build(hs)));
        l.add(new Piece("crafts guild hall", GX - GD - 2, GZ0 - 2, GX + 4, GZ0 + GW + 1, CapitalCraftsShape::guild));
        return l;
    }

    /** What this piece has written so far, by cell: so the inside timbers go only where nothing stands. */
    private final java.util.Map<Long, Integer> cells = new java.util.HashMap<>();

    void run(Piece p, int ground) {
        cells.clear();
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
        cells.put((long) x << 40 ^ (long) y << 20 ^ (z & 0xFFFFF), code);
        out.put(x, g + y, z, code);
    }

    void set(String what, int x, int y, int z, int facing, int part, int hold) {
        put(x, y, z, furn(what, facing, part));
        spots.add(new Spot(what, x, y, z, facing, part, hold));
    }

    // ------------------------------------------------------------------------------------------------ the house's frame

    /** The house being built: its origin, turn (0 front north, 1 east, 2 south), mirror, size. */
    private int ox, oz, rot, w, d;
    private boolean mirror;
    private Random r;

    /** World x, z of the house's local cell (front at lz 0, its storeys jettied to negative lz, the back at d - 1). */
    static int[] at(House hs, int lx, int lz) {
        int w = hs.w(), x = hs.doorRight() ? w - 1 - lx : lx;
        return hs.north() ? new int[] {hs.xb() - x, NF - lz} : new int[] {hs.xa() + x, SF + lz};
    }

    /** A local facing turned to the world's. */
    static int face(House hs, int f) {
        if (hs.doorRight() && (f == E || f == W)) f ^= 2;
        return hs.north() ? (f + 2) & 3 : f;
    }

    int wx(int lx, int lz) {
        int x = mirror ? w - 1 - lx : lx;
        return rot == 0 ? ox + x : rot == 2 ? ox - x : rot == 1 ? ox - lz : ox + lz;
    }

    int wz(int lx, int lz) {
        int x = mirror ? w - 1 - lx : lx;
        return rot == 0 ? oz + lz : rot == 2 ? oz - lz : rot == 1 ? oz + x : oz - x;
    }

    int f(int f) {
        if (mirror && (f == E || f == W)) f ^= 2;
        return (f + rot) & 3;
    }

    /** A local axis (0 y, 1 x, 2 z) turned. */
    private int ax(int a) {
        return (rot & 1) == 1 && a > 0 ? 3 - a : a;
    }

    boolean air(int lx, int y, int lz) {
        return cells.getOrDefault((long) wx(lx, lz) << 40 ^ (long) y << 20 ^ (wz(lx, lz) & 0xFFFFF), AIR) == AIR;
    }

    void p(int lx, int y, int lz, int code) {
        put(wx(lx, lz), y, wz(lx, lz), code);
    }

    void fp(String what, int lx, int y, int lz, int facing, int part, int hold) {
        set(what, wx(lx, lz), y, wz(lx, lz), f(facing), part, hold);
    }

    void fp(String what, int lx, int y, int lz, int facing) {
        fp(what, lx, y, lz, facing, 0, STANDS);
    }

    void tall(String what, int lx, int y, int lz, int facing, int hold) {
        fp(what, lx, y, lz, facing, 0, hold == LEANS ? LEANS : STANDS);
        fp(what, lx, y + 1, lz, facing, 1, hold == LEANS ? LEANS : FREE);
    }

    /** A run of n cells from lx toward +lx, looking local north or south. */
    void runX(String what, int lx, int y, int lz, int n, int facing) {
        boolean lowFirst = f(facing) == N || f(facing) == E; // the model's west end lies where the world's low end is
        boolean worldRising = wx(lx + 1, lz) > wx(lx, lz) || wz(lx + 1, lz) > wz(lx, lz);
        for (int i = 0; i < n; i++) {
            int k = worldRising == lowFirst ? i : n - 1 - i;
            fp(what, lx + i, y, lz, facing, n == 1 ? 0 : k == 0 ? 1 : k == n - 1 ? 3 : 2, STANDS);
        }
    }

    int timber(int tint, int pat, int u, int v, int axis) {
        return TIMBER | tint << 8 | pat << 12 | (Math.floorMod(u, 4) | Math.floorMod(v, 4) << 2) << 16 | (ax(axis) == 2 ? 1 : 0) << 20;
    }

    int beam(int a) {
        return c(BEAM, ax(a));
    }

    int stairW(int facing, boolean top, boolean dark) {
        return c(WSTAIR, f(facing), top ? 1 : 0, dark ? 1 : 0);
    }

    /** Of every nine windows, how many glow at night (the inns' more). */
    int lit = 2;

    int casement(int facing, int seed, boolean upper) {
        return c(CASE, f(facing), upper ? 1 : 0, Math.floorMod(seed * 31 + 7, 9) < lit ? 1 : 0);
    }

    // per house
    private House hs;
    private int tint, E0, zt, zg, sA, sB, tA, tB, p2;
    private boolean ridgeX, dark;

    /** For a house set from outside: the sides a neighbour stands against (null: the Craft Streets' own, see {@link #partyOf}). */
    Integer partyWalls;

    private boolean party(int side) {
        return ((partyWalls != null ? partyWalls : partyOf(hs)) & side) != 0;
    }

    /** Which sides of a house a neighbour stands against (local left is x 0). */
    static int partyOf(House hs) {
        int bits = 0;
        for (House o : HOUSES) {
            if (o == hs || o.north() != hs.north()) continue;
            boolean west = o.xb() == hs.xa() - 1, east = o.xa() == hs.xb() + 1;
            boolean leftIsWest = !hs.north() ^ hs.doorRight(); // the south row runs west to east from local x 0; the north row east to west
            if (west) bits |= leftIsWest ? LEFT : RIGHT;
            if (east) bits |= leftIsWest ? RIGHT : LEFT;
        }
        return bits;
    }

    private int zf(int s) {
        return -Math.min(s + 1, hs.jetty());
    }

    private void begin(House h, int ox, int oz, int rot, boolean mirror, int w, int d) {
        hs = h;
        this.ox = ox;
        this.oz = oz;
        this.rot = rot;
        this.mirror = mirror;
        this.w = w;
        this.d = d;
        r = new Random(h.seed() * 7919L);
        tint = h.tint();
        p2 = h.pitch();
        E0 = 1 + G + STOREY * h.storeys();
        zt = h.storeys() > 0 ? zf(h.storeys() - 1) : 0;
        zg = h.gable() && h.jetty() > 0 && h.storeys() > 0 ? zt - 1 : zt;
        ridgeX = !h.gable();
        if (ridgeX) {
            sA = party(LEFT) ? 0 : -1;
            sB = party(RIGHT) ? w - 1 : w;
            tA = zt - 1;
            tB = d;
        } else {
            sA = zg - 1;
            sB = d;
            tA = party(LEFT) ? 0 : -1;
            tB = party(RIGHT) ? w - 1 : w;
        }
        dark = r.nextBoolean();
    }

    /** The house being built's width and depth (for a trade set from outside, see {@link #workshop(House, int, int, int, Consumer)}). */
    int width() {
        return w;
    }

    int depth() {
        return d;
    }

    /** A trade's inside set from outside this class: then the front is left open for it (no counters, no sign of the Craft Streets'). */
    private Consumer<CapitalCraftsShape> trade;

    /**
     * One of the kit's workshop houses set anywhere: its local origin (x 0 of the front's row, see {@link #wx}), turned
     * (0 front north, 1 east, 2 south, 3 west); the trade's counters, sign and inside come from {@code inside}.
     */
    void workshop(House h, int ox, int oz, int rot, Consumer<CapitalCraftsShape> inside) {
        begin(h, ox, oz, rot, h.doorRight(), h.w(), D);
        frame(false);
        trade = inside;
        workshop();
        trade = null;
    }

    private void build(House h) {
        begin(h, h.north() ? h.xb() : h.xa(), h.north() ? NF : SF, h.north() ? 2 : 0, h.doorRight(), h.w(), D);
        frame(h.trade().equals("blacksmith"));
        workshop();
    }

    /**
     * One of the kit's houses set anywhere as a closed house (no shop front): its frame and a closed ground-floor front,
     * {@code d} deep; then {@code inside} furnishes it (see {@link #workshop(House, int, int, int, Consumer)} for the origin and turn).
     */
    void house(House h, int ox, int oz, int rot, int d, Consumer<CapitalCraftsShape> inside) {
        begin(h, ox, oz, rot, h.doorRight(), h.w(), d);
        frame(false);
        if (h.stone()) {
            for (int y = 1; y <= G; y++) for (int x = 0; x < w; x++) p(x, y, 0, x == 0 || x == w - 1 ? COPING : c(ASHLAR, y == 1 ? 1 : 0));
            for (int x = 2; x < w - 2; x += 4) stoneWindow(x, 0, N);
        } else wallX(0, 0, w - 1, 1, G, pats(w), true, N);
        for (int x = 1; x < w - 1; x++) p(x, 0, 0, COPING);
        inside.accept(this);
    }

    /** The eaves' height of the house being built (the attic floor). */
    int eaves() {
        return E0;
    }

    /** How far forward the top storey stands (negative local z), and the roof's ridge axis (true: along local x). */
    int topFront() {
        return zt;
    }

    boolean ridgeAlongX() {
        return ridgeX;
    }

    /** Ground walls, storeys, roof, dormers, chimney. */
    private void frame(boolean openFront) {
        ground();
        for (int s = 0; s < hs.storeys(); s++) storey(s);
        roof();
        if (hs.dormers() && ridgeX && p2 == 1 && hs.storeys() > 0) dormers();
    }

    void wallX(int z, int x0, int x1, int yb, int hh, int[] pats, boolean windows, int out) {
        for (int x = x0; x <= x1; x++)
            for (int y = yb; y < yb + hh; y++) {
                if (x == x0 || x == x1) {
                    p(x, y, z, beam(0));
                    continue;
                }
                int bay = Math.floorDiv(x - x0, 4), u = Math.floorMod(x - x0, 4), v = yb + hh - 1 - y;
                int pt = pats[Math.min(bay, pats.length - 1)];
                if (pt == 1 && !windows) pt = 0;
                if (pt == 1 && (v == 1 || v == 2) && (u == 1 || u == 2) && x1 - x >= 1) p(x, y, z, casement(out, x - u + z + yb, v == 1));
                else p(x, y, z, timber(tint, pt, u, v, 1));
            }
    }

    void wallZ(int x, int z0, int z1, int yb, int hh, int[] pats, boolean windows, int out) {
        for (int z = z0; z <= z1; z++)
            for (int y = yb; y < yb + hh; y++) {
                if (z == z0 || z == z1) {
                    p(x, y, z, beam(0));
                    continue;
                }
                int bay = Math.floorDiv(z - z0, 4), u = Math.floorMod(z - z0, 4), v = yb + hh - 1 - y;
                int pt = pats[Math.min(bay, pats.length - 1)];
                if (pt == 1 && !windows) pt = 0;
                if (pt == 1 && (v == 1 || v == 2) && (u == 1 || u == 2) && z1 - z >= 1) p(x, y, z, casement(out, x + z - u + yb, v == 1));
                else p(x, y, z, timber(tint, pt, u, v, 2));
            }
    }

    int[] pats(int n) {
        int[] a = new int[n / 4 + 1];
        boolean win = r.nextInt(3) > 0;
        for (int i = 0; i < a.length; i++) {
            a[i] = win ? 1 : r.nextBoolean() ? 0 : 2;
            win = !win || r.nextInt(4) == 0;
        }
        return a;
    }

    /** The ground floor: stone or framed side and back walls, the floor; the front is the workshop's (see {@link #front}). */
    private void ground() {
        for (int y = 1; y <= G; y++)
            for (int x = 1; x < w - 1; x++)
                for (int z = 1; z < d - 1; z++) p(x, y, z, AIR);
        if (hs.stone()) {
            for (int y = 1; y <= G; y++) {
                for (int z = 1; z < d; z++) {
                    p(0, y, z, c(ASHLAR, y == 1 ? 1 : 0));
                    p(w - 1, y, z, c(ASHLAR, y == 1 ? 1 : 0));
                }
                for (int x = 0; x < w; x++) p(x, y, d - 1, c(ASHLAR, y == 1 ? 1 : 0));
            }
            for (int z = 3; z + 1 < d - 2; z += 4) {
                if (!party(LEFT)) stoneWindow(0, z, W);
                if (!party(RIGHT)) stoneWindow(w - 1, z, E);
            }
            for (int x = 2; x < w - 2; x += 4) stoneWindow(x, d - 1, S);
            for (int y = 1; y <= G; y += 2)
                for (int[] q : new int[][] {{0, d - 1, LEFT}, {w - 1, d - 1, RIGHT}})
                    if (!party(q[2])) p(q[0], y, q[1], COPING);
        } else {
            wallX(d - 1, 0, w - 1, 1, G, pats(w), true, S);
            wallZ(0, 0, d - 1, 1, G, pats(d), !party(LEFT), W);
            wallZ(w - 1, 0, d - 1, 1, G, pats(d), !party(RIGHT), E);
        }
        for (int x = 1; x < w - 1; x++) for (int z = 1; z < d - 1; z++) p(x, 0, z, c(PLANK, dark ? 1 : 0));
    }

    void stoneWindow(int x, int z, int out) {
        p(x, 2, z, casement(out, x + z, false));
        p(x, 3, z, casement(out, x + z, true));
    }

    private void storey(int s) {
        int yb = 1 + G + s * STOREY, z0 = zf(s);
        boolean jettied = s == 0 ? z0 < 0 : z0 < zf(s - 1);
        wallX(z0, 0, w - 1, yb, STOREY, pats(w), true, N);
        wallX(d - 1, 0, w - 1, yb, STOREY, pats(w), true, S);
        wallZ(0, z0, d - 1, yb, STOREY, pats(d - z0), !party(LEFT), W);
        wallZ(w - 1, z0, d - 1, yb, STOREY, pats(d - z0), !party(RIGHT), E);
        for (int x = 1; x < w - 1; x++)
            for (int z = z0 + 1; z < d - 1; z++) {
                p(x, yb, z, c(PLANK, dark ? 1 : 0));
                for (int y = yb + 1; y < yb + STOREY; y++) p(x, y, z, AIR);
            }
        if (jettied) // brackets under the posts
            for (int x = 0; x < w; x++)
                if (x == 0 || x == w - 1 || x % 4 == 0) p(x, yb - 1, z0, stairW(S, true, dark));
        if (s == 0 && z0 < -1) for (int x = 1; x < w - 1; x++) p(x, yb, -1, c(PLANK, dark ? 1 : 0)); // the floor out over the first step
    }

    // ------------------------------------------------------------------------------------------------ roof and gables

    private int px(int s, int t) {
        return ridgeX ? s : t;
    }

    private int pz(int s, int t) {
        return ridgeX ? t : s;
    }

    int stairY(int t) {
        int kk = Math.min(t - tA, tB - t);
        return E0 + kk * p2 + (p2 == 2 ? 1 : 0);
    }

    private int roofColour(int x, int y, int z) {
        if (hs.roof() != RED) return hs.roof();
        return h(Math.floorDiv(ridgeX ? x : z, 3) + hs.seed(), Math.floorDiv(y, 2), 5) < 0.05 ? UMBER : RED;
    }

    private void roofStair(int x, int y, int z, int up) {
        p(x, y, z, c(TSTAIR, roofColour(x, y, z), f(up), 0));
    }

    private void roofFull(int x, int y, int z) {
        p(x, y, z, c(TILE, roofColour(x, y, z)));
    }

    private void roofSlab(int x, int y, int z) {
        p(x, y, z, c(TSLAB, roofColour(x, y, z), 0));
    }

    private void roof() {
        int lo = ridgeX ? S : E, hi = ridgeX ? N : W;
        int span = tB - tA + 1;
        for (int s = sA; s <= sB; s++) {
            for (int kk = 0; tA + kk < tB - kk; kk++) {
                int y = E0 + kk * p2 + (p2 == 2 ? 1 : 0);
                for (int side = 0; side < 2; side++) {
                    int t = side == 0 ? tA + kk : tB - kk, x = px(s, t), z = pz(s, t);
                    roofStair(x, y, z, side == 0 ? lo : hi);
                    if (p2 == 2 || kk > 0) roofFull(x, y - 1, z);
                }
            }
            if (span % 2 == 1) {
                int t = tA + span / 2, y = stairY(t) - (p2 == 2 ? 1 : 0);
                roofFull(px(s, t), y, pz(s, t));
                if (p2 == 2) roofFull(px(s, t), y + 1, pz(s, t));
                roofSlab(px(s, t), y + (p2 == 2 ? 2 : 1), pz(s, t));
            } else {
                int t = tA + span / 2 - 1, y = stairY(t) + 1;
                roofSlab(px(s, t), y, pz(s, t));
                roofSlab(px(s, t + 1), y, pz(s, t + 1));
            }
        }
        int a0 = ridgeX ? zt : zg;
        for (int x = 1; x < w - 1; x++) for (int z = a0 + 1; z < d - 1; z++) p(x, E0, z, c(PLANK, dark ? 1 : 0));
        if (ridgeX) {
            for (int gx : new int[] {0, w - 1}) {
                boolean free = !party(gx == 0 ? LEFT : RIGHT);
                int mid = (zt + d - 1) / 2;
                for (int z = zt; z <= d - 1; z++) {
                    int top = stairY(z) - 2;
                    for (int y = E0; y <= top; y++) {
                        int u = Math.floorMod(z - zt, 4), v = 3 - Math.floorMod(y - E0, 4);
                        boolean win = free && (z == mid || z == mid + 1) && y >= E0 + 1 && y <= E0 + 2 && top >= E0 + 3;
                        if (win) p(gx, y, z, casement(gx == 0 ? W : E, mid + gx, y == E0 + 2));
                        else p(gx, y, z, timber(tint, y - E0 < 4 ? 0 : 2, u, v, 2));
                    }
                }
                for (int x = 1; x < w - 1; x++) for (int z = zt + 1; z < d - 1; z++) for (int y = E0 + 1; y <= stairY(z) - 2; y++) p(x, y, z, AIR);
            }
        } else {
            for (int gz : new int[] {zg, d - 1}) {
                int mid = (w - 1) / 2;
                for (int x = 0; x <= w - 1; x++) {
                    int top = stairY(x) - 2;
                    for (int y = E0; y <= top; y++) {
                        int u = Math.floorMod(x, 4), v = 3 - Math.floorMod(y - E0, 4);
                        boolean win = (x == mid || w % 2 == 0 && x == mid + 1) && y >= E0 + 2 && y <= E0 + 3 && top >= E0 + 4;
                        if (win) p(x, y, gz, casement(gz == zg ? N : S, x + gz, y == E0 + 3));
                        else p(x, y, gz, timber(tint, y - E0 < 4 ? 0 : 2, u, v, 1));
                    }
                }
            }
            for (int x = 1; x < w - 1; x++) for (int z = zg + 1; z < d - 1; z++) for (int y = E0 + 1; y <= stairY(x) - 2; y++) p(x, y, z, AIR);
            if (zg < zt) for (int x = 0; x < w; x += 2) p(x, E0 - 1, zg, stairW(S, true, dark));
        }
        if (ridgeX) {
            for (int x = 0; x < w; x += 4) {
                p(x, E0 - 1, tA, stairW(S, true, dark));
                p(x, E0 - 1, tB, stairW(N, true, dark));
            }
        } else {
            for (int z = zt; z < d; z += 4) {
                if (!party(LEFT)) p(tA, E0 - 1, z, stairW(E, true, dark));
                if (!party(RIGHT)) p(tB, E0 - 1, z, stairW(W, true, dark));
            }
        }
    }

    private void dormers() {
        for (int x0 = 2; x0 + 2 <= w - 3; x0 += 5) {
            if (r.nextInt(4) == 0) continue;
            for (int x = x0; x <= x0 + 2; x++) for (int z = zt - 1; z <= zt + 1; z++) for (int y = E0; y <= E0 + 3; y++) p(x, y, z, AIR);
            for (int y = E0; y <= E0 + 1; y++) {
                p(x0, y, zt, beam(0));
                p(x0 + 2, y, zt, beam(0));
                p(x0 + 1, y, zt, casement(N, x0, y == E0 + 1));
                int cheek = timber(tint, 0, 1, y == E0 ? 3 : 2, 2);
                p(x0, y, zt + 1, cheek);
                p(x0 + 2, y, zt + 1, cheek);
            }
            for (int z = zt - 1; z <= zt + 1; z++) {
                roofStair(x0, E0 + 2, z, E);
                roofFull(x0 + 1, E0 + 2, z);
                roofStair(x0 + 2, E0 + 2, z, W);
                roofSlab(x0 + 1, E0 + 3, z);
            }
        }
    }

    /** A brick chimney up from y0 at local (x, z) through the roof, its pot smoking, a stepped shoulder where it leaves the roof. */
    void chimney(int x, int z, int y0) {
        int top = stairY((tA + tB) / 2) + 2;
        for (int y = y0; y < top; y++) p(x, y, z, BRICK);
        p(x, top, z, POT);
        int t = ridgeX ? z : x;
        for (int side = -1; side <= 1; side += 2) {
            int tt = t + side, xx = ridgeX ? x : tt, zz = ridgeX ? tt : z;
            if (tt <= tA || tt >= tB) continue;
            int back = ridgeX ? (side < 0 ? S : N) : (side < 0 ? E : W);
            p(xx, stairY(tt) + 1, zz, c(BSTAIR, f(back), 0));
        }
    }

    // ------------------------------------------------------------------------------------------------ the workshop

    /** The shop front: posts and a bressummer, the opening's counters and hoods (or open), the door; the sign under the jetty; then the trade. */
    private void workshop() {
        String t = hs.trade();
        boolean open = trade != null || t.equals("blacksmith") || t.equals("cooper") || t.equals("joiner");
        int flapPart = hs.seed() % 4;
        for (int y = 1; y <= G; y++) {
            p(0, y, 0, hs.stone() ? COPING : beam(0));
            p(w - 1, y, 0, hs.stone() ? COPING : beam(0));
        }
        for (int x = 1; x < w - 1; x++) {
            p(x, G, 0, beam(1));
            p(x, 0, 0, COPING);
            for (int y = 1; y < G; y++) p(x, y, 0, AIR);
        }
        String[] wares = wares(t);
        for (int x = 1; x < w - 1; x++) {
            boolean door = x == 1;
            if (!open && !door) {
                String wr = wares[(x - 2) % wares.length];
                fp(wr.startsWith("b:") ? "craft_shop_counter_b" : "craft_shop_counter", x, 1, 0, N, Integer.parseInt(wr.substring(2)), STANDS);
            }
            if (!(open && t.equals("blacksmith"))) fp("craft_shop_flap", x, 3, 0, N, door ? 0 : flapPart, HUNG);
        }
        // the sign under the jetty, square to the front; a lantern on the corner post either side
        int sx = w - 3;
        int[] sign = signOf(t);
        if (trade == null) fp(sign[0] == 0 ? "craft_sign" : sign[0] == 1 ? "craft_sign_b" : "craft_sign_c", sx, G, -1, N, sign[1], HUNG);
        fp("market_wall_lantern", 0, 3, -1, N, 0, LEANS);
        if (trade != null) trade.accept(this);
        else switch (t) {
            case "blacksmith" -> smith();
            case "cooper" -> cooper();
            case "joiner" -> joiner();
            case "weaver" -> weaver();
            case "dyer" -> dyer();
            case "chandler" -> chandler();
            case "glassblower" -> glass();
            case "potter" -> potter();
            case "cobbler" -> cobbler();
            default -> locksmith();
        }
        if (hs.stone()) timbersInside();
        if (!t.equals("blacksmith") && !t.equals("glassblower") && !t.equals("potter") && !t.equals("dyer")) chimney(party(RIGHT) ? 2 : w - 3, d - 1, 1); // the house's hearth stack in the back wall
        lamps();
    }

    /** The counter wares per cell along the front (s: the first counter set, b: the second, then the part). */
    private static String[] wares(String t) {
        return switch (t) {
            case "weaver", "dyer" -> new String[] {"s:0", "s:0", "b:3", "s:0"};
            case "chandler" -> new String[] {"s:3", "s:3", "s:0", "s:3"};
            case "glassblower" -> new String[] {"b:1", "b:1", "s:1", "b:1"};
            case "potter" -> new String[] {"s:1", "s:1", "s:1", "s:0"};
            case "cobbler" -> new String[] {"s:2", "b:3", "s:2", "s:2"};
            case "locksmith" -> new String[] {"b:2", "b:0", "b:2", "b:2"};
            default -> new String[] {"b:0"};
        };
    }

    /** The sign block (0 a, 1 b, 2 c) and motif of a trade. */
    static int[] signOf(String t) {
        return switch (t) {
            case "blacksmith" -> new int[] {0, 0};
            case "cooper" -> new int[] {0, 1};
            case "joiner" -> new int[] {0, 2};
            case "weaver" -> new int[] {0, 3};
            case "dyer" -> new int[] {1, 0};
            case "chandler" -> new int[] {1, 1};
            case "glassblower" -> new int[] {1, 2};
            case "potter" -> new int[] {1, 3};
            case "cobbler" -> new int[] {2, 0};
            case "locksmith" -> new int[] {2, 1};
            case "tanner" -> new int[] {2, 2};
            default -> new int[] {2, 3};
        };
    }

    /** Lanterns hung from the ceiling, front and back, and one on each side wall. */
    private void lamps() {
        int cx = w / 2;
        fp("market_lantern", cx, G, 2, N, 1, HUNG);
        fp("market_lantern", w % 2 == 0 ? cx - 1 : cx, G, d - 3, N, 1, HUNG);
    }

    /**
     * A hearth built against the back wall round the fire piece at (cx, d - 2): brick cheeks either side, a corbelled brick
     * lip over its mouth, the shoulders narrowing into the stack.
     */
    private void hearth(int cx) {
        int z = d - 2;
        for (int y = 1; y <= 2; y++) {
            p(cx - 1, y, z, BRICK);
            p(cx + 1, y, z, BRICK);
        }
        for (int x = cx - 1; x <= cx + 1; x++) {
            p(x, 3, z, BRICK);
            p(x, 3, z - 1, c(BSTAIR, f(S), 1));
        }
        p(cx - 1, 4, z, c(BSTAIR, f(E), 0));
        p(cx + 1, 4, z, c(BSTAIR, f(W), 0));
    }

    /** A stone workshop's inside frame: posts at the back corners and mid-walls, wall plates and a tie beam under the ceiling, brackets under the tie; only where nothing stands. */
    private void timbersInside() {
        for (int lz = 1; lz <= d - 2; lz++) for (int x : new int[] {1, w - 2}) if (air(x, G, lz)) p(x, G, lz, beam(2));
        for (int x = 2; x <= w - 3; x++) if (air(x, G, 4)) p(x, G, 4, beam(1));
        for (int x : new int[] {1, w - 2})
            for (int lz : new int[] {4, d - 2}) {
                boolean free = true;
                for (int y = 1; y < G; y++) free &= air(x, y, lz);
                if (!free) continue;
                for (int y = 1; y < G; y++) p(x, y, lz, beam(0));
                int bx = x == 1 ? 2 : w - 3;
                if (lz == 4 && air(bx, G - 1, 4)) p(bx, G - 1, 4, stairW(x == 1 ? W : E, true, dark));
            }
    }

    private void smith() {
        int cx = w / 2;
        for (int x = 1; x < w - 1; x++) for (int z = 1; z < d - 1; z++) p(x, 0, z, TROD);
        for (int z = 1; z <= d - 3; z++) p(2, 0, z, c(FLAG, 1)); // flags from the door to the hearth
        for (int x = 3; x <= cx + 1; x++) p(x, 0, d - 3, c(FLAG, 1));
        tall("craft_forge", cx, 1, d - 2, N, STANDS);
        hearth(cx);
        chimney(cx, d - 2, 3);
        fp("craft_bellows", cx - 2, 1, d - 2, E);
        fp("craft_coal_bin", cx + 2, 1, d - 2, N);
        fp("craft_bar_rack", w - 2, 1, d - 2, N, 0, LEANS);
        fp("street_barrels", 1, 1, d - 2, N, 0, STANDS);
        fp("craft_anvil", cx + 1, 1, 5, E);
        fp("craft_quench_tub", cx - 1, 1, 5, N);
        fp("craft_tool_rack", 1, 2, 3, E, 0, LEANS);
        fp("craft_tool_rack", 1, 2, 5, E, 0, LEANS);
        fp("craft_lock_bench", w - 2, 1, 3, W);
        fp("craft_grindstone", w - 2, 1, 6, W);
        fp("craft_shop_counter_b", w - 2, 1, 0, N, 0, STANDS);
        fp("craft_shop_counter_b", w - 3, 1, 0, N, 0, STANDS);
    }

    private void cooper() {
        fp("craft_barrel_new", 3, 1, 4, N, 0, STANDS);
        fp("craft_barrel_new", 5, 1, 6, N, 1, STANDS);
        fp("craft_stave_fire", 5, 1, 3, N);
        fp("craft_shaving_horse", 2, 1, 7, E);
        fp("craft_hoop_rack", w - 2, 2, 3, W, 0, LEANS);
        fp("craft_hoop_rack", w - 2, 2, 4, W, 0, LEANS);
        tall("craft_plank_stack", 3, 1, d - 2, N, LEANS);
        fp("street_barrels", w - 2, 1, d - 2, N, 0, STANDS);
        fp("street_barrels", w - 3, 1, d - 2, N, 1, STANDS);
        fp("street_barrels", w - 2, 1, d - 3, N, 2, STANDS);
        fp("street_barrels", w - 2, 1, 6, W, 0, STANDS);
        fp("craft_tool_rack", 1, 2, 3, E, 0, LEANS);
        tall("craft_plank_stack", 1, 1, 5, E, LEANS);
    }

    private void joiner() {
        runX("craft_workbench", 2, 1, d - 2, 4, N);
        fp("craft_lathe", w - 2, 1, 5, W);
        fp("craft_sawhorse", 3, 1, 4, E);
        tall("craft_plank_stack", w - 2, 1, d - 2, N, LEANS);
        fp("street_woodpile", w - 2, 1, 2, W, 1, STANDS);
        fp("street_crates", w - 2, 1, 7, W, 0, STANDS);
        tall("craft_plank_stack", 1, 1, 3, E, LEANS);
    }

    private void weaver() {
        fp("craft_loom", 3, 1, 6, N, 0, STANDS);
        fp("craft_loom", 4, 1, 6, N, 1, STANDS);
        fp("craft_spinning_wheel", w - 3, 1, 3, W);
        for (int x = 3; x <= 5; x++) tall("craft_cloth_bolts", x, 1, d - 2, N, STANDS);
        fp("craft_wool_baskets", w - 2, 1, d - 2, N);
        fp("craft_wool_baskets", w - 2, 1, 6, W);
        fp("market_stool", 4, 1, 7, S);
        tall("craft_cloth_bolts", w - 2, 1, 4, W, STANDS);
        tall("craft_cloth_bolts", w - 2, 1, 5, W, STANDS);
        tall("craft_skein_rack", 1, 1, 4, E, STANDS);
        fp("craft_wool_baskets", 1, 1, 7, E);
        fp("craft_wool_baskets", 2, 1, d - 2, N);
    }

    private void dyer() {
        fp("craft_dye_vat", 3, 1, 4, N, 0, STANDS);
        fp("craft_dye_vat", 5, 1, 4, N, 1, STANDS);
        fp("craft_dye_vat", 3, 1, 6, N, 2, STANDS);
        fp("craft_dye_copper", 5, 1, d - 2, N);
        chimney(5, d - 2, 2);
        tall("craft_skein_rack", w - 2, 1, 4, W, STANDS);
        tall("craft_skein_rack", w - 2, 1, 6, W, STANDS);
        tall("craft_cloth_bolts", 2, 1, d - 2, N, STANDS);
        fp("street_barrels", 3, 1, d - 2, N, 2, STANDS);
        for (int x = 1; x < w - 1; x++) for (int z = 1; z < d - 1; z++) p(x, 0, z, c(FLAG, (x + z) % 3 == 0 ? 1 : 0)); // wet work on flags
        tall("craft_cloth_bolts", 1, 1, 3, E, STANDS);
        fp("craft_wool_baskets", 1, 1, 6, E);
    }

    private void chandler() {
        tall("craft_candle_rack", 4, 1, 5, N, STANDS);
        tall("craft_candle_rack", 6, 1, 5, N, STANDS);
        fp("craft_wax_pot", 5, 1, 7, N);
        tall("craft_candle_shelf", 3, 1, d - 2, N, STANDS);
        tall("craft_candle_shelf", 7, 1, d - 2, N, STANDS);
        tall("market_shelf", w - 2, 1, 3, W, STANDS);
        fp("street_crates", w - 2, 1, 5, W, 2, STANDS);
        fp("street_sacks", 2, 1, d - 2, N, 0, STANDS);
    }

    private void glass() {
        tall("craft_glass_furnace", 4, 1, d - 2, N, STANDS);
        hearth(4);
        chimney(4, d - 2, 3);
        tall("craft_glass_shelf", 1, 1, 3, E, STANDS);
        tall("craft_glass_shelf", 1, 1, 5, E, STANDS);
        fp("craft_cullet", 2, 1, d - 2, N);
        fp("craft_cullet", 1, 1, d - 3, E);
        fp("craft_marver", 4, 1, 5, N);
        tall("craft_glass_shelf", w - 2, 1, 3, W, STANDS);
        tall("craft_glass_shelf", w - 2, 1, 5, W, STANDS);
        fp("street_crates", w - 2, 1, d - 2, N, 0, STANDS);
        fp("street_woodpile", 6, 1, d - 2, N, 0, STANDS);
        fp("market_stool", 4, 1, 6, S);
        for (int x = 1; x < w - 1; x++) for (int z = d - 3; z <= d - 2; z++) p(x, 0, z, c(FLAG, 1)); // flags before the furnace
    }

    private void potter() {
        fp("craft_potter_wheel", 3, 1, 4, E);
        fp("craft_potter_wheel", 3, 1, 6, E);
        tall("craft_kiln", 6, 1, d - 2, N, STANDS);
        chimney(6, d - 2, 3);
        tall("craft_pot_shelf", w - 2, 1, 3, W, STANDS);
        tall("craft_pot_shelf", w - 2, 1, 5, W, STANDS);
        fp("craft_pots", 6, 1, 5, N, 0, STANDS);
        fp("craft_pots", 3, 1, d - 2, N, 3, STANDS);
        fp("craft_pots", w - 2, 1, d - 3, W, 2, STANDS);
        for (int x = 1; x < w - 1; x++) for (int z = 1; z < d - 1; z++) p(x, 0, z, c(FLAG, (x * 3 + z) % 4 == 0 ? 1 : 0)); // clay is worked on flags
        tall("craft_pot_shelf", 1, 1, 3, E, STANDS);
        tall("craft_pot_shelf", 1, 1, d - 2, E, STANDS);
    }

    private void cobbler() {
        fp("craft_cobbler_bench", 4, 1, 5, N);
        fp("craft_cobbler_bench", 4, 1, 7, N);
        fp("craft_boot_rack", w - 2, 2, 3, W, 0, LEANS);
        fp("craft_boot_rack", w - 2, 2, 4, W, 0, LEANS);
        fp("craft_boot_rack", w - 2, 2, 5, W, 0, LEANS);
        tall("market_shelf", w - 3, 1, d - 2, N, STANDS);
        fp("street_crates", w - 2, 1, d - 2, N, 1, STANDS);
        fp("market_stool", 3, 1, 4, E);
    }

    private void locksmith() {
        runX("craft_lock_bench", 3, 1, d - 2, 5, N);
        for (int x = 4; x <= 6; x++) fp("craft_key_board", x, 2, d - 2, N, 0, LEANS);
        fp("market_strongbox", w - 2, 1, 6, W);
        tall("market_shelf", w - 2, 1, 3, W, STANDS);
        fp("market_stool", 5, 1, 7, S);
        fp("craft_key_board", w - 2, 2, 5, W, 0, LEANS);
    }

    // ------------------------------------------------------------------------------------------------ the guild hall

    /** The craft guild's hall closing the street: a stone ground floor with a double door, two framed storeys under a steep gable to the street. */
    private void guild() {
        House gh = new House("guild", 0, GW - 1, false, 2, true, 2, RED, 0, true, 1, false, false, 31);
        begin(gh, GX, GZ0, 1, false, GW, GD);
        ground();
        for (int y = 1; y <= G; y++) {
            for (int x = 0; x < w; x++) p(x, y, 0, c(ASHLAR, y == 1 ? 1 : 0));
            p(0, y, 0, COPING);
            p(w - 1, y, 0, COPING);
        }
        int cx = w / 2;
        for (int x = cx - 1; x <= cx + 1; x++) { // the triple door under a dressed head, its step
            p(x, 4, 0, COPING);
            p(x, 0, 0, COPING);
            p(x, 0, -1, c(CSLAB, 0, 0));
        }
        p(cx - 1, 1, 0, c(DOOR, f(N), 0, 0));
        p(cx - 1, 2, 0, c(DOOR, f(N), 1, 0));
        p(cx, 1, 0, c(DOOR, f(N), 0, 1));
        p(cx, 2, 0, c(DOOR, f(N), 1, 1));
        p(cx + 1, 1, 0, c(DOOR, f(N), 0, 1));
        p(cx + 1, 2, 0, c(DOOR, f(N), 1, 1));
        p(cx - 1, 3, 0, c(CSTAIR, f(W), 1));
        p(cx, 3, 0, COPING);
        p(cx + 1, 3, 0, c(CSTAIR, f(E), 1));
        for (int x : new int[] {2, 4, w - 5, w - 3}) stoneWindow(x, 0, N);
        for (int s = 0; s < 2; s++) storey(s);
        roof();
        chimney(2, d - 3, 1);
        chimney(w - 3, d - 3, 1);
        set("craft_sign_c", wx(cx, -1), G, wz(cx, -1), f(N), 3, HUNG);
        for (int x : new int[] {cx - 2, cx + 2}) set("market_wall_lantern", wx(x, -1), 3, wz(x, -1), f(N), 0, LEANS);
        set("street_notice_board", wx(1, -1), 1, wz(1, -1), f(N), 0, LEANS);
        set("street_notice_board", wx(1, -1), 2, wz(1, -1), f(N), 1, LEANS);
        // the hall: the masters' long table with benches either side, the guild's chest and its shelves of rolls, two lanterns
        runX("market_trestle", cx - 2, 1, 6, 4, N);
        runX("street_bench", cx - 2, 1, 5, 4, S);
        runX("street_bench", cx - 2, 1, 7, 4, N);
        tall("market_shelf", 1, 1, d - 2, N, STANDS);
        tall("market_shelf", w - 2, 1, d - 2, N, STANDS);
        fp("market_strongbox", cx, 1, d - 2, N);
        fp("market_lantern", cx, G, 3, N, 1, HUNG);
        fp("market_lantern", cx, G, d - 3, N, 1, HUNG);
    }
}
