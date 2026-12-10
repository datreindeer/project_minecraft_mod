package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The sewers and the Thieves' Market as pure geometry (docs/capital-plan.md, "Sewers: bygget" and "Thieves' market:
 * bygget"): every block as a plan position, a height over the level-0 ground block and a material code of
 * {@link CapitalCraftsShape}'s (and their own, from {@link #BRICKS} on). No game types; {@link CapitalSewers} turns the
 * codes into blocks.
 * <p>
 * The main drain runs north-south under the east of the city (x 135) from a corner junction behind the north outfall to
 * the south junction behind the south outfall, dropping five blocks at the weir where the city steps down; a branch goes on
 * from the south junction west and then south under the slum's side of the city, stepping down twice, to the watch room
 * of the Thieves' Market, the old cistern under the slum. A passage from the market's back door climbs to the cellar
 * under the gin shop, whose trapdoor behind the counter is the hidden way in from the street. Each tunnel is a brick or
 * stone vault over a channel of water with a walkway either side; junctions are vaulted chambers with footbridges and
 * sluices, iron grates let the street's light down here and there.
 * <p>
 * Everything is built once into one model and handed out to the pieces by where it was made (like the catacombs).
 */
final class CapitalSewersShape {
    /** Their furniture beyond the kit's (numbered on after the catacombs', see {@link CapitalCraftsShape#MORE}). */
    static final String[] F_SET = {"sewers_lantern", "sewers_sluice_gate", "sewers_sluice_wheel", "sewers_street_grate", "sewers_grate_light", "sewers_rat", "sewers_drip",
            "sewers_tosher_gear", "thieves_fence_stall", "thieves_forger_desk", "thieves_lockpick_board", "thieves_poison_shelf", "thieves_curtain", "thieves_dice_table",
            "thieves_hanging_cloth", "thieves_master_chair"};

    // own materials, numbered on after the catacombs' (91..107)
    /** Bricks (a: 0 bricks, 1 mud bricks); stone bricks (a: 0 plain, 1 mossy, 2 cracked, 3 chiseled). */
    static final int BRICKS = 108, SBRICK = 109;
    /** Stone brick stairs (a facing, b top, c 1 mossy), brick stairs (a facing, b top), stone brick slab (a top). */
    static final int SBSTAIR = 110, BKSTAIR = 111, SBSLAB = 112;
    /** Cobble and the like (a: 0 cobblestone, 1 mossy cobblestone, 2 andesite, 3 polished andesite); a channel's bed (a: 0 mud, 1 gravel). */
    static final int COBB = 113, BED = 114;
    /** Water (a: its level, 0 a source, 1..7 flowing, 8 falling); a ladder (a facing); an open spruce trapdoor (a facing). */
    static final int FLOW = 115, LADDER = 116, HATCH = 117;
    /** The ground round it all (a: 0 stone with andesite and gravel in it, 1 damp); brick slab (a top). */
    static final int SROCK = 120, BKSLAB = 119;
    /** The others' materials used here. */
    static final int GRAVEL = CapitalBarracksShape.GRAVEL, BARS = CapitalPrisonShape.BARS;

    /** The plan level its heights are counted from. */
    static final int LEVEL = 0;
    private static final int SOUTH = CapitalCraftsShape.S;

    /** The grates up to the street: plan x, z, the tunnel's crown under them (shaft's foot), the street's ground block. */
    static final int[][] GRATES = {{135, -161, 9, 14}, {135, 70, 4, 6}, {90, 95, 4, 6}, {90, 226, 2, 4}, {90, 318, -2, 0}};
    /** The outfalls' headwalls (x0, z0, x1, z1, their top) and the culverts behind them (x0, z0, x1, z1), where the work comes up to the bank. */
    static final int[][] HEADWALLS = {{186, -230, 192, -220, 16}, {153, 27, 159, 41, 8}};
    static final int[][] CULVERTS = {{141, -229, 192, -221}, {140, 30, 159, 38}};
    /** The gin shop's cellar under its taproom, and the trapdoor in the taproom's floor (plan x, z). */
    static final int GX0 = 104, GX1 = 110, GZ0 = 411, GZ1 = 417, HX = 107, HZ = 412;
    /** The market hall (inside), its floor, the cell one stands in. */
    static final int MX0 = 62, MX1 = 98, MZ0 = 336, MZ1 = 362, MF = -12, MS = -11;
    /** The pillars' lines. */
    static final int[] PX = {68, 74, 80, 86, 92}, PZ = {342, 349, 356};

    private CapitalSewersShape() {}

    // ------------------------------------------------------------------------------------------------ the model

    /** A cell written: where, what, by which piece. */
    record Cell(int x, int y, int z, int code, int piece) {}

    /** The pieces, in build order: the names the parts carry ("sewers ..." and "thieves ...", rebuilt apart). */
    static final String[] PIECES = {"sewers north outfall", "sewers north junction", "sewers main drain north", "sewers weir", "sewers main drain middle", "sewers tosher's den",
            "sewers main drain south", "sewers south junction", "sewers south outfall", "sewers east branch", "sewers long branch", "sewers deep branch",
            "thieves watch room", "thieves market hall", "thieves passage"};
    static final int P_NOUT = 0, P_NJ = 1, P_MAIN1 = 2, P_WEIR = 3, P_MAIN2 = 4, P_DEN = 5, P_MAIN3 = 6, P_SJ = 7, P_SOUT = 8, P_EAST = 9, P_LONG = 10, P_DEEP = 11,
            P_WATCH = 12, P_HALL = 13, P_PASS = 14;

    private static final class Model {
        final Map<Long, Cell> cells = new LinkedHashMap<>();
        final java.util.Set<Long> hollow = new java.util.HashSet<>();
        final List<List<Spot>> spots = new ArrayList<>();
        int cur;

        Model() {
            for (int i = 0; i < PIECES.length; i++) spots.add(new ArrayList<>());
        }

        static long key(int x, int y, int z) {
            return ((long) (x + 4096) << 40) | ((long) (y + 4096) << 20) | (z + 524288);
        }

        boolean hollow(int x, int y, int z) {
            return hollow.contains(key(x, y, z));
        }

        Integer at(int x, int y, int z) {
            Cell c = cells.get(key(x, y, z));
            return c == null ? null : c.code();
        }

        boolean is(int x, int y, int z, int mat) {
            Integer c = at(x, y, z);
            return c != null && (c & 255) == mat;
        }

        void put(int x, int y, int z, int code) {
            long k = key(x, y, z);
            cells.put(k, new Cell(x, y, z, code, cur));
            if (code == AIR) hollow.add(k);
            else hollow.remove(k);
        }

        /** Ground where nothing is yet. */
        void rock(int x, int y, int z) {
            long k = key(x, y, z);
            if (!cells.containsKey(k)) cells.put(k, new Cell(x, y, z, c(SROCK, y <= -6 ? 1 : 0), cur));
        }

        /** A space hollowed out, with a cell of ground round it where nothing else is. */
        void space(int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) put(x, y, z, AIR);
            for (int x = x0 - 1; x <= x1 + 1; x++)
                for (int y = y0 - 1; y <= y1 + 1; y++)
                    for (int z = z0 - 1; z <= z1 + 1; z++) if (!hollow(x, y, z)) rock(x, y, z);
        }

        void set(String what, int x, int y, int z, int f, int part, int hold) {
            put(x, y, z, furn(what, f, part));
            spots.get(cur).add(new Spot(what, x, y, z, f, part, hold));
        }

        /** A piece of two cells along the wall it backs on, p0 where the model's west end lies, p1 at its east end. */
        void pair(String what, int x, int y, int z, int f, int p0, int p1, int hold) {
            boolean alongX = f == N || f == SOUTH, lowFirst = f == N || f == E;
            int x2 = alongX ? x + 1 : x, z2 = alongX ? z : z + 1;
            set(what, x, y, z, f, lowFirst ? p0 : p1, hold);
            set(what, x2, y, z2, f, lowFirst ? p1 : p0, hold);
        }

        /** A run of n cells from (x, z) along x (or z) of a piece with end parts: 1 the model's west end, 2 the middle, 3 its east end, 0 alone. */
        void run(String what, int x, int y, int z, int n, int f, int hold, boolean alongZ) {
            boolean lowFirst = f == N || f == E;
            for (int i = 0; i < n; i++) {
                int k = lowFirst ? i : n - 1 - i;
                set(what, alongZ ? x : x + i, y, alongZ ? z + i : z, f, n == 1 ? 0 : k == 0 ? 1 : k == n - 1 ? 3 : 2, hold);
            }
        }

        void fill(int x0, int y0, int z0, int x1, int y1, int z1, int code) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) put(x, y, z, code);
        }

        /** Lines what is still bare ground in a box with a wall's material. */
        void line(int x0, int y0, int z0, int x1, int y1, int z1, int style, int floor) {
            for (int x = x0; x <= x1; x++)
                for (int y = y0; y <= y1; y++)
                    for (int z = z0; z <= z1; z++) if (is(x, y, z, SROCK)) put(x, y, z, wall(style, x, y, z, floor));
        }
    }

    /** Made on first use. */
    private static final class Built {
        static final Model M = build();
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        Model m = Built.M;
        for (int i = 0; i < PIECES.length; i++) {
            int p = i;
            int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (Cell c : m.cells.values())
                if (c.piece() == p) {
                    box[0] = Math.min(box[0], c.x());
                    box[1] = Math.min(box[1], c.z());
                    box[2] = Math.max(box[2], c.x());
                    box[3] = Math.max(box[3], c.z());
                }
            l.add(new Piece(PIECES[i], box[0], box[1], box[2], box[3], s -> {
                for (Cell c : m.cells.values()) if (c.piece() == p) s.put(c.x(), c.y(), c.z(), c.code());
                for (Spot sp : m.spots.get(p)) { // only what still stands where it was set
                    Cell c = m.cells.get(Model.key(sp.x(), sp.y(), sp.z()));
                    if (c != null && c.piece() == p && c.code() == furn(sp.what(), sp.facing(), sp.part())) s.spots.add(sp);
                }
            }));
        }
        return l;
    }

    // ------------------------------------------------------------------------------------------------ materials by style

    /** A wall's block in one of the four styles (0 red brick, 1 old stone brick, 2 brick on a stone footing, 3 rough cobble), mossy low down by the water. */
    static int wall(int style, int x, int y, int z, int floor) {
        double r = h(x * 13 + y, z, 3101 + style);
        boolean low = y <= floor + 1;
        return switch (style) {
            case 0 -> low && r < 0.25 ? c(COBB, 1) : r < 0.06 ? c(BRICKS, 1) : c(BRICKS, 0);
            case 1 -> low && r < 0.45 ? c(SBRICK, 1) : r < 0.16 ? c(SBRICK, 2) : r < 0.24 ? c(SBRICK, 1) : c(SBRICK, 0);
            case 2 -> y <= floor + 1 ? c(SBRICK, r < 0.4 ? 1 : 0) : y == floor + 4 ? c(SBRICK, 0) : r < 0.07 ? c(BRICKS, 1) : c(BRICKS, 0);
            default -> low && r < 0.5 ? c(COBB, 1) : r < 0.3 ? c(COBB, 2) : r < 0.45 ? c(COBB, 1) : c(COBB, 0);
        };
    }

    private static int ribWall(int style) {
        return style == 0 || style == 2 ? c(SBRICK, 0) : style == 1 ? c(SBRICK, 3) : c(SBRICK, 1);
    }

    /** An upside-down vault stair, its foot to the wall (the ribs in stone). */
    private static int stair(int style, int f, boolean rib) {
        if (rib) return c(SBSTAIR, f, 1, style == 3 ? 1 : 0);
        return style == 0 || style == 2 ? c(BKSTAIR, f, 1) : c(SBSTAIR, f, 1, style == 3 ? 1 : 0);
    }

    private static int crown(int style, boolean rib) {
        if (rib) return ribWall(style);
        return style == 0 || style == 2 ? c(BRICKS, 0) : style == 1 ? c(SBRICK, 0) : c(COBB, 0);
    }

    private static int kerb(int style, int x, int z) {
        return style == 3 ? c(COBB, 2) : c(SBRICK, h(x, z, 3111) < 0.2 ? 1 : 0);
    }

    private static int walk(int style, int x, int z) {
        double r = h(x, z, 3112 + style);
        return switch (style) {
            case 0 -> c(COBB, r < 0.3 ? 1 : 0);
            case 1 -> c(SBRICK, r < 0.25 ? 2 : r < 0.4 ? 1 : 0);
            case 2 -> c(COBB, r < 0.2 ? 2 : 3);
            default -> c(COBB, r < 0.35 ? 0 : r < 0.6 ? 2 : 1);
        };
    }

    private static int bed(int x, int z) {
        return c(BED, h(x, z, 3113) < 0.6 ? 0 : 1);
    }

    // ------------------------------------------------------------------------------------------------ the tunnels

    private static int fx(boolean ax, int c, int t, int v) {
        return ax ? t : c + v;
    }

    private static int fz(boolean ax, int c, int t, int v) {
        return ax ? c + v : t;
    }

    /** The facing from a run's middle out to side v. */
    private static int side(boolean ax, int v) {
        return ax ? (v < 0 ? N : SOUTH) : (v < 0 ? W : E);
    }

    /** The facing along a run, to rising t or falling t. */
    private static int along(boolean ax, boolean up) {
        return ax ? (up ? E : W) : (up ? SOUTH : N);
    }

    /**
     * A tunnel from t = a0 to a1 along x (ax) or z, its middle on c: the channel of water three wide sunk a block under the
     * walkways either side, the walls, a vault of two corbelled rings of stairs under the crown (one in a low tunnel), a rib
     * in stone every eighth cell, a footbridge of slabs across the channel every so often.
     */
    private static void tunnel(Model m, boolean ax, int c, int a0, int a1, int F, int style, boolean low) {
        int top = low ? 4 : 5;
        int x0 = fx(ax, c, a0, -3), z0 = fz(ax, c, a0, -3), x1 = fx(ax, c, a1, 3), z1 = fz(ax, c, a1, 3);
        m.space(Math.min(x0, x1), F + 1, Math.min(z0, z1), Math.max(x0, x1), F + top, Math.max(z0, z1));
        for (int t = a0; t <= a1; t++) {
            boolean rib = Math.floorMod(t, 8) == 0;
            for (int v = -4; v <= 4; v++) {
                int x = fx(ax, c, t, v), z = fz(ax, c, t, v), av = Math.abs(v);
                m.rock(x, F - 3, z);
                if (av == 4) for (int y = F - 2; y <= F + top; y++) m.put(x, y, z, rib && y > F ? ribWall(style) : wall(style, x, y, z, F));
                else if (av >= 2) {
                    m.put(x, F, z, av == 2 ? kerb(style, x, z) : walk(style, x, z));
                    m.put(x, F - 1, z, wall(style, x, F - 1, z, F));
                    m.put(x, F - 2, z, wall(style, x, F - 2, z, F));
                } else {
                    m.put(x, F, z, AIR);
                    m.put(x, F - 1, z, c(FLOW, 0));
                    m.put(x, F - 2, z, bed(x, z));
                }
            }
            for (int s : new int[] {-1, 1}) {
                int f = side(ax, s);
                m.put(fx(ax, c, t, 3 * s), F + 4, fz(ax, c, t, 3 * s), stair(style, f, rib));
                if (!low) {
                    m.put(fx(ax, c, t, 3 * s), F + 5, fz(ax, c, t, 3 * s), crown(style, rib));
                    m.put(fx(ax, c, t, 2 * s), F + 5, fz(ax, c, t, 2 * s), stair(style, f, rib));
                }
            }
            for (int v = low ? -3 : -2; v <= (low ? 3 : 2); v++) m.put(fx(ax, c, t, v), F + top + 1, fz(ax, c, t, v), crown(style, rib));
            if (Math.floorMod(t - a0, 24) == 12 && a1 - t >= 4) // a footbridge
                for (int v = -1; v <= 1; v++) m.put(fx(ax, c, t, v), F, fz(ax, c, t, v), c(SBSLAB, 1));
        }
    }

    /**
     * A tunnel's furnishing: a lantern hung under the crown every eighth cell, small arched drains in the walls, slime and
     * drips from the vault over the channel, rats along the walls.
     */
    private static void dress(Model m, boolean ax, int c, int a0, int a1, int F, int style, boolean low, int salt) {
        int top = low ? 4 : 5;
        for (int t = a0; t <= a1; t++) {
            int k = t - a0;
            if (k % 8 == 4 && m.hollow(fx(ax, c, t, 0), F + top, fz(ax, c, t, 0)) && !m.hollow(fx(ax, c, t, 0), F + top + 1, fz(ax, c, t, 0)))
                m.set("sewers_lantern", fx(ax, c, t, 0), F + top, fz(ax, c, t, 0), N, 0, HUNG);
            if (k % 11 == 7 && t > a0 + 1 && t < a1 - 1) { // a side drain, a small arch in the wall
                int s = ((t / 11) & 1) == 0 ? 1 : -1, x = fx(ax, c, t, 4 * s), z = fz(ax, c, t, 4 * s);
                if (!m.hollow(x, F + 1, z) && !m.hollow(fx(ax, c, t - 1, 4 * s), F + 2, fz(ax, c, t - 1, 4 * s))) {
                    m.put(x, F + 1, z, c(SBSLAB, 0)); // its lip
                    m.put(x, F + 2, z, AIR);
                    m.space(fx(ax, c, t, 5 * s), F + 1, fz(ax, c, t, 5 * s), fx(ax, c, t, 5 * s), F + 1, fz(ax, c, t, 5 * s));
                    m.put(fx(ax, c, t - 1, 4 * s), F + 2, fz(ax, c, t - 1, 4 * s), stair(style, along(ax, false), false));
                    m.put(fx(ax, c, t + 1, 4 * s), F + 2, fz(ax, c, t + 1, 4 * s), stair(style, along(ax, true), false));
                    m.put(x, F, z, c(COBB, 1));
                    m.put(fx(ax, c, t, 3 * s), F, fz(ax, c, t, 3 * s), c(COBB, 1));
                    m.set("sewers_drip", x, F + 2, z, side(ax, -s), 1, HUNG);
                }
            }
            double r = h(t, c, salt);
            int dv = r < 0.5 ? -1 : 1;
            if (k % 5 == 2 && r < 0.75 && !low && m.hollow(fx(ax, c, t, dv), F + 5, fz(ax, c, t, dv)))
                m.set("sewers_drip", fx(ax, c, t, dv), F + 5, fz(ax, c, t, dv), N, (t & 1), HUNG);
            int rv = h(t, c, salt + 1) < 0.5 ? -3 : 3;
            if (k % 9 == 3 && h(t, c, salt + 2) < 0.7 && m.hollow(fx(ax, c, t, rv), F + 1, fz(ax, c, t, rv)) && !m.hollow(fx(ax, c, t, rv), F, fz(ax, c, t, rv)))
                m.set("sewers_rat", fx(ax, c, t, rv), F + 1, fz(ax, c, t, rv), (int) (h(t, c, salt + 3) * 4), (int) (h(t, c, salt + 4) * 4), STANDS);
        }
    }

    /** A grate up to the street over a tunnel's middle: a lined shaft from the crown, the grate in the street, the light falling down the shaft and into the tunnel. */
    private static void grate(Model m, int x, int z, int foot, int ground, int tunnelTop) {
        m.space(x, foot, z, x, ground - 1, z);
        m.line(x - 1, foot, z - 1, x + 1, ground - 1, z + 1, 1, foot);
        m.set("sewers_street_grate", x, ground, z, N, 0, FREE);
        for (int y = tunnelTop; y <= ground - 1; y++) if (m.hollow(x, y, z)) m.set("sewers_grate_light", x, y, z, N, 0, FREE);
    }

    /** The vault over a chamber: n rings of upside-down stairs along its edges, each a cell further in, their feet to the wall. */
    private static void rings(Model m, int x0, int z0, int x1, int z1, int y, int n, int style) {
        for (int k = 0; k < n; k++) {
            int a0 = x0 + k, a1 = x1 - k, b0 = z0 + k, b1 = z1 - k;
            if (a0 > a1 || b0 > b1) break;
            for (int x = a0; x <= a1; x++)
                for (int z = b0; z <= b1; z++) {
                    boolean edge = x == a0 || x == a1 || z == b0 || z == b1;
                    if (!edge || !m.hollow(x, y + k, z)) continue;
                    int f = z == b0 ? N : z == b1 ? SOUTH : x == a0 ? W : E;
                    Integer over = m.at(x, y + k + 1, z);
                    if (k == n - 1 && over != null && over == AIR) continue;
                    m.put(x, y + k, z, stair(style, f, false));
                }
        }
    }

    /**
     * A junction: a square vaulted chamber (inside within r of the middle) where the channels of the arms meet, polished
     * stone round its edge, footbridges across each arm's channel, a lantern hung from the vault and four on the walls; a
     * sluice gate and its wheel on one arm's channel at the chamber's edge.
     */
    private static void junction(Model m, int cx, int cz, int F, int r, int top, int arms, int style, int sluice) {
        m.space(cx - r, F + 1, cz - r, cx + r, F + top, cz + r);
        for (int x = cx - r; x <= cx + r; x++)
            for (int z = cz - r; z <= cz + r; z++) {
                int dx = x - cx, dz = z - cz;
                boolean chan = Math.abs(dx) <= 1 && Math.abs(dz) <= 1 || Math.abs(dx) <= 1 && (arms & (1 << (dz < 0 ? N : SOUTH))) != 0
                        || Math.abs(dz) <= 1 && (arms & (1 << (dx > 0 ? E : W))) != 0;
                m.rock(x, F - 3, z);
                if (chan) {
                    m.put(x, F, z, AIR);
                    m.put(x, F - 1, z, c(FLOW, 0));
                    m.put(x, F - 2, z, bed(x, z));
                } else {
                    boolean border = Math.max(Math.abs(dx), Math.abs(dz)) == r;
                    double q = h(x, z, 3121);
                    m.put(x, F, z, border ? c(COBB, 3) : c(SBRICK, q < 0.2 ? 2 : q < 0.3 ? 1 : 0));
                    m.put(x, F - 1, z, c(SBRICK, 0));
                    m.put(x, F - 2, z, c(SBRICK, 0));
                }
            }
        m.line(cx - r - 1, F - 2, cz - r - 1, cx + r + 1, F + top + 1, cz + r + 1, style, F);
        rings(m, cx - r, cz - r, cx + r, cz + r, F + top - 1, 2, style);
        for (int d = 0; d < 4; d++) { // footbridges three out along each arm
            if ((arms & (1 << d)) == 0) continue;
            for (int v = -1; v <= 1; v++) {
                int x = d == E ? cx + 3 : d == W ? cx - 3 : cx + v, z = d == N ? cz - 3 : d == SOUTH ? cz + 3 : cz + v;
                m.put(x, F, z, c(SBSLAB, 1));
            }
        }
        // the lanterns: one hung over the crossing, four on the side walls
        m.set("sewers_lantern", cx, F + top, cz, N, 0, HUNG);
        for (int s : new int[] {-1, 1}) {
            m.set("sewers_lantern", cx - r, F + 3, cz + 4 * s, E, 1, LEANS);
            m.set("sewers_lantern", cx + r, F + 3, cz + 4 * s, W, 1, LEANS);
        }
        if (sluice >= 0) { // the gate across the arm's channel at the chamber's edge, its wheel on the walkway beside it
            boolean ew = sluice == E || sluice == W;
            int ex = sluice == E ? cx + r : sluice == W ? cx - r : cx, ez = sluice == N ? cz - r : sluice == SOUTH ? cz + r : cz;
            for (int v = -1; v <= 1; v++) m.set("sewers_sluice_gate", ew ? ex : ex + v, F, ew ? ez + v : ez, ew ? E : N, v + 1, FREE);
            if (ew) m.set("sewers_sluice_wheel", ex, F + 1, ez + 2, N, 0, STANDS);
            else m.set("sewers_sluice_wheel", ex + 2, F + 1, ez, W, 0, STANDS);
        }
        // slime from the vault, rats on the floor
        for (int[] p : new int[][] {{-2, -2}, {2, 3}, {-3, 2}}) {
            if (m.hollow(cx + p[0], F + top - 1, cz + p[1]) && !m.hollow(cx + p[0], F + top, cz + p[1]))
                m.set("sewers_drip", cx + p[0], F + top - 1, cz + p[1], N, 0, HUNG);
        }
        int rx = cx + r - 1, rz = cz - r + 1;
        if (!m.hollow(rx, F, rz) && m.hollow(rx, F + 1, rz)) m.set("sewers_rat", rx, F + 1, rz, W, 2, STANDS);
    }

    /**
     * A weir chamber along z (its middle on x = c): the upper channel runs in at Fu, falls the height to the lower one at
     * Fl as a waterfall three wide, the walkways stepping down beside it; a footbridge over each channel, a sluice on the
     * upper one, the vault high over the lower end.
     */
    private static void weir(Model m, int c, int zA, int zB, int Fu, int Fl, int ceil, int style, boolean sluice) {
        int n = Fu - Fl, zFall = zA + 4;
        m.space(c - 4, Fl + 1, zA, c + 4, ceil, zB);
        for (int z = zA; z <= zB; z++)
            for (int v = -4; v <= 4; v++) {
                int x = c + v, av = Math.abs(v);
                int fy = z < zFall ? Fu : z < zFall + n ? Fu - 1 - (z - zFall) : Fl;
                m.rock(x, Fl - 3, z);
                if (av <= 1) {
                    if (z < zFall) {
                        m.put(x, Fu, z, AIR);
                        m.put(x, Fu - 1, z, c(FLOW, 0));
                        m.put(x, Fu - 2, z, bed(x, z));
                        for (int y = Fl - 2; y < Fu - 2; y++) m.put(x, y, z, wall(style, x, y, z, Fl));
                    } else {
                        m.put(x, Fl, z, AIR);
                        m.put(x, Fl - 1, z, c(FLOW, 0));
                        m.put(x, Fl - 2, z, bed(x, z));
                        if (z == zFall) {
                            m.put(x, Fu - 1, z, c(FLOW, 1));
                            for (int y = Fl; y <= Fu - 2; y++) m.put(x, y, z, c(FLOW, 8));
                        }
                    }
                } else {
                    boolean step = z >= zFall && z < zFall + n;
                    m.put(x, fy, z, step ? c(SBSTAIR, N, 0, 0) : av == 2 ? kerb(style, x, z) : walk(style, x, z));
                    for (int y = Fl - 2; y < fy; y++) m.put(x, y, z, wall(style, x, y, z, Fl));
                }
            }
        m.line(c - 5, Fl - 2, zA - 1, c + 5, ceil + 1, zB + 1, style, Fl);
        rings(m, c - 4, zA, c + 4, zB, ceil - 1, 2, style);
        for (int v = -1; v <= 1; v++) {
            m.put(c + v, Fu, zA + 1, c(SBSLAB, 1));
            m.put(c + v, Fl, zB - 1, c(SBSLAB, 1));
        }
        for (int s : new int[] {-1, 1}) {
            m.set("sewers_lantern", c + 4 * s, Fu + 3, zA + 2, s < 0 ? E : W, 1, LEANS);
            m.set("sewers_lantern", c + 4 * s, Fl + 3, zB - 2, s < 0 ? E : W, 1, LEANS);
        }
        m.set("sewers_lantern", c, ceil, zFall + 2, N, 0, HUNG);
        if (sluice) {
            for (int v = -1; v <= 1; v++) m.set("sewers_sluice_gate", c + v, Fu, zA + 2, N, v + 1, FREE);
            m.set("sewers_sluice_wheel", c + 2, Fu + 1, zA + 2, W, 0, STANDS);
        }
        m.set("sewers_drip", c - 3, ceil - 1, zFall + 1, N, 1, HUNG);
        m.set("sewers_drip", c + 3, ceil - 1, zB - 3, N, 0, HUNG);
    }

    // ------------------------------------------------------------------------------------------------ the build

    private static Model build() {
        Model m = new Model();
        // the main drain from the north junction to the south, the culverts out to the outfalls
        m.cur = P_NJ;
        junction(m, 135, -225, 3, 5, 7, 1 << E | 1 << SOUTH, 0, E);
        m.cur = P_NOUT;
        tunnel(m, true, -225, 141, 185, 3, 0, false);
        m.cur = P_MAIN1;
        tunnel(m, false, 135, -219, -132, 3, 1, false);
        m.cur = P_WEIR;
        weir(m, 135, -131, -119, 3, -2, 8, 2, true);
        m.cur = P_MAIN2;
        tunnel(m, false, 135, -118, -51, -2, 2, false);
        m.cur = P_DEN;
        junction(m, 135, -45, -2, 5, 5, 1 << N | 1 << SOUTH | 1 << W, 1, -1);
        tunnel(m, true, -45, 119, 129, -2, 3, true);
        m.cur = P_MAIN3;
        tunnel(m, false, 135, -39, 28, -2, 1, false);
        m.cur = P_SJ;
        junction(m, 135, 34, -2, 5, 5, 1 << N | 1 << E | 1 << SOUTH, 1, -1);
        m.cur = P_SOUT;
        tunnel(m, true, 34, 141, 152, 0, 0, true);
        m.cur = P_EAST;
        tunnel(m, false, 135, 40, 64, -2, 0, false);
        junction(m, 135, 70, -2, 5, 5, 1 << N | 1 << W, 0, -1);
        tunnel(m, true, 70, 96, 129, -2, 2, false);
        m.cur = P_LONG;
        junction(m, 90, 70, -2, 5, 5, 1 << E | 1 << SOUTH, 2, SOUTH);
        tunnel(m, false, 90, 76, 158, -2, 1, false);
        weir(m, 90, 159, 171, -2, -4, 3, 1, false);
        m.cur = P_DEEP;
        tunnel(m, false, 90, 172, 269, -4, 3, false);
        weir(m, 90, 270, 282, -4, -8, 1, 3, false);
        tunnel(m, false, 90, 283, 324, -8, 3, false);
        // the outfalls
        m.cur = P_NOUT;
        northOutfall(m);
        m.cur = P_SOUT;
        southOutfall(m);
        // the side places
        m.cur = P_MAIN2;
        shrine(m);
        m.cur = P_DEN;
        den(m);
        m.cur = P_LONG;
        cache(m);
        m.cur = P_DEEP;
        collapsed(m);
        // the Thieves' Market
        m.cur = P_WATCH;
        watchRoom(m);
        m.cur = P_HALL;
        hall(m);
        m.cur = P_PASS;
        passage(m);
        // the tunnels' furnishing, the grates
        m.cur = P_NOUT;
        dress(m, true, -225, 141, 185, 3, 0, false, 3201);
        m.cur = P_MAIN1;
        dress(m, false, 135, -219, -132, 3, 1, false, 3202);
        m.cur = P_MAIN2;
        dress(m, false, 135, -118, -51, -2, 2, false, 3203);
        m.cur = P_DEN;
        dress(m, true, -45, 119, 129, -2, 3, true, 3204);
        m.cur = P_MAIN3;
        dress(m, false, 135, -39, 28, -2, 1, false, 3205);
        m.cur = P_SOUT;
        dress(m, true, 34, 142, 152, 0, 0, true, 3206);
        m.cur = P_EAST;
        dress(m, false, 135, 40, 64, -2, 0, false, 3207);
        dress(m, true, 70, 96, 129, -2, 2, false, 3208);
        m.cur = P_LONG;
        dress(m, false, 90, 76, 158, -2, 1, false, 3209);
        m.cur = P_DEEP;
        dress(m, false, 90, 172, 269, -4, 3, false, 3210);
        dress(m, false, 90, 283, 324, -8, 3, false, 3211);
        int[] owner = {P_MAIN1, P_EAST, P_LONG, P_DEEP, P_DEEP};
        for (int i = 0; i < GRATES.length; i++) {
            int[] g = GRATES[i];
            m.cur = owner[i];
            if (i == 1) { // the junction's hung lantern gives way to the grate's light
                m.put(g[0], g[2] - 1, g[1], AIR);
                m.spots.get(m.cur).removeIf(sp -> sp.x() == g[0] && sp.z() == g[1] && sp.what().equals("sewers_lantern"));
            }
            grate(m, g[0], g[1], g[2], g[3], g[2] - 4);
        }
        m.cur = P_LONG; // the tosher wading the long drain: his gear on the walkway
        m.set("sewers_tosher_gear", 93, -1, 123, W, 0, STANDS);
        m.set("sewers_tosher_gear", 93, -1, 119, W, 2, STANDS);
        m.set("sewers_rat", 87, -1, 74, E, 1, STANDS);
        m.set("sewers_rat", 94, -1, 66, W, 3, STANDS);
        return m;
    }

    // ------------------------------------------------------------------------------------------------ the outfalls

    /**
     * The north outfall: a headwall of big stone blocks stood out from the embankment into the river, the culvert's mouth
     * a round arch in it with a ring of chiseled voussoirs and the city's arms on its keystone; a portcullis grate down
     * across the mouth, the channel spilling out under it and falling to the river; a string course, a parapet at the
     * quay's level, a lamp at each end.
     */
    private static void northOutfall(Model m) {
        int c = -225, F = 3, face = 191;
        for (int x = 186; x <= face; x++)
            for (int z = -230; z <= -220; z++)
                for (int y = -5; y <= 14; y++) {
                    double r = h(x * 7 + y, z, 3301);
                    m.put(x, y, z, y <= 1 && r < 0.5 ? c(SBRICK, 1) : r < 0.15 ? c(SBRICK, 2) : c(SBRICK, 0));
                }
        // the mouth through it: the channel and its ledges, an arch over
        for (int x = 186; x <= face; x++) {
            for (int v = -2; v <= 2; v++) {
                int z = c + v;
                if (Math.abs(v) <= 1) {
                    m.put(x, F, z, AIR);
                    m.put(x, F - 1, z, c(FLOW, 0));
                    m.put(x, F - 2, z, bed(x, z));
                } else m.put(x, F, z, c(SBRICK, 1));
                for (int y = F + 1; y <= F + 3; y++) m.put(x, y, z, AIR);
                if (Math.abs(v) <= 1) m.put(x, F + 4, z, AIR);
                else m.put(x, F + 4, z, c(SBSTAIR, side(true, v), 1, 0));
            }
        }
        // the ring of voussoirs, the keystone and the arms on it
        for (int y = F; y <= F + 4; y++) for (int s : new int[] {-1, 1}) m.put(face, y, c + 3 * s, c(SBRICK, 3));
        for (int v = -2; v <= 2; v++) m.put(face, F + 5, c + v, c(SBRICK, 3));
        m.put(face, F + 6, c, c(SBRICK, 3));
        m.set("nobles_arms", face + 1, F + 6, c, E, 0, LEANS);
        // the portcullis down across the mouth: its spiked foot in the channel, iron bars over
        for (int v = -2; v <= 2; v++) for (int y = F + 1; y <= (Math.abs(v) <= 1 ? F + 4 : F + 3); y++) m.put(189, y, c + v, c(BARS, E));
        for (int v = -1; v <= 1; v++) m.set("barracks_portcullis", 189, F, c + v, E, v + 2, HUNG);
        // the fall into the river
        for (int v = -1; v <= 1; v++) {
            m.put(face + 1, F - 1, c + v, c(FLOW, 1));
            for (int y = 0; y <= F - 2; y++) m.put(face + 1, y, c + v, c(FLOW, 8));
        }
        // the string course, the parapet and its coping, the lamps
        for (int z = -230; z <= -220; z++) {
            if (Math.abs(z - c) > 3) m.put(face + 1, 11, z, c(SBSTAIR, W, 1, 0));
            if (Math.abs(z - c) > 1) m.put(face + 1, 0, z, c(SBSTAIR, W, 0, 1));
            m.put(face, 15, z, c(SBRICK, 0));
            m.put(face, 16, z, c(SBSLAB, 0));
        }
        for (int x = 186; x < face; x++) {
            m.put(x, 15, -230, c(SBRICK, 0));
            m.put(x, 15, -220, c(SBRICK, 0));
        }
        for (int z : new int[] {-229, -221}) {
            m.set("street_lamp_post", 190, 15, z, N, 0, STANDS);
            m.set("street_lamp_post", 190, 16, z, N, 1, FREE);
            m.set("street_lamp_post", 190, 17, z, N, 1, FREE);
            m.set("street_lamp_post", 190, 18, z, N, 2, FREE);
        }
        m.set("sewers_drip", face, F + 4, c, N, 0, HUNG);
    }

    /**
     * The south outfall: a lower headwall at the slum's quay, the culvert's mouth under a smaller arch with the arms on
     * it, its portcullis; a spout either side pouring a stream from the street drains into the river; inside, the
     * culvert steps down to the south junction at a little cascade, a sluice gate holding the river back.
     */
    private static void southOutfall(Model m) {
        int c = 34, F = 0, face = 158;
        for (int x = 153; x <= face; x++)
            for (int z = 27; z <= 41; z++)
                for (int y = -5; y <= 6; y++) {
                    double r = h(x * 7 + y, z, 3302);
                    m.put(x, y, z, y <= -1 && r < 0.6 ? c(SBRICK, 1) : r < 0.15 ? c(SBRICK, 2) : c(SBRICK, 0));
                }
        for (int x = 153; x <= face; x++)
            for (int v = -2; v <= 2; v++) {
                int z = c + v;
                if (Math.abs(v) <= 1) {
                    m.put(x, F, z, AIR);
                    m.put(x, F - 1, z, c(FLOW, 0));
                    m.put(x, F - 2, z, bed(x, z));
                } else m.put(x, F, z, c(SBRICK, 1));
                for (int y = F + 1; y <= F + 2; y++) m.put(x, y, z, AIR);
                m.put(x, F + 3, z, Math.abs(v) <= 1 ? AIR : c(SBSTAIR, side(true, v), 1, 0));
            }
        for (int y = F; y <= F + 3; y++) for (int s : new int[] {-1, 1}) m.put(face, y, c + 3 * s, c(SBRICK, 3));
        for (int v = -2; v <= 2; v++) m.put(face, F + 4, c + v, c(SBRICK, 3));
        m.set("nobles_arms", face + 1, F + 5, c, E, 1, LEANS);
        m.set("sewers_lantern", 154, F + 2, c - 2, SOUTH, 1, LEANS);
        for (int v = -2; v <= 2; v++) for (int y = F + 1; y <= (Math.abs(v) <= 1 ? F + 3 : F + 2); y++) m.put(157, y, c + v, c(BARS, E));
        for (int v = -1; v <= 1; v++) m.set("barracks_portcullis", 157, F, c + v, E, v + 2, HUNG);
        // the spouts
        for (int z : new int[] {29, 39}) {
            m.put(face, 3, z, c(FLOW, 0));
            m.put(face + 1, 3, z, c(FLOW, 1));
            for (int y = -1 + 1; y <= 2; y++) m.put(face + 1, y, z, c(FLOW, 8));
            m.put(face, 4, z, c(SBRICK, 3));
            m.put(face + 1, 4, z, c(SBSTAIR, W, 1, 0));
        }
        for (int z = 27; z <= 41; z++) {
            m.put(face, 7, z, c(SBRICK, 0));
            m.put(face, 8, z, c(SBSLAB, 0));
        }
        for (int x = 153; x < face; x++) {
            m.put(x, 7, 27, c(SBRICK, 0));
            m.put(x, 7, 41, c(SBRICK, 0));
        }
        // the cascade where the culvert steps down into the junction: the walkway a stair lower, the stream falling two
        int x = 141;
        for (int v = -3; v <= 3; v++) {
            int z = c + v;
            if (Math.abs(v) >= 2) {
                m.put(x, F, z, AIR);
                m.put(x, F - 1, z, c(SBSTAIR, E, 0, 0));
                for (int y = F - 4; y <= F - 2; y++) m.put(x, y, z, wall(0, x, y, z, F - 2));
            } else {
                m.put(x, F - 1, z, c(FLOW, 1));
                m.put(x, F - 2, z, c(FLOW, 8));
                m.put(x, F - 3, z, c(FLOW, 0));
                m.put(x, F - 4, z, bed(x, z));
            }
            m.rock(x, F - 5, z);
        }
        for (int s : new int[] {-1, 1}) for (int y = F - 4; y < F; y++) m.put(x, y, c + 4 * s, wall(0, x, y, c + 4 * s, F - 2));
        // the sluice holding the river back, its wheel
        for (int v = -1; v <= 1; v++) m.set("sewers_sluice_gate", 147, F, c + v, E, v + 1, FREE);
        m.set("sewers_sluice_wheel", 147, F + 1, c + 2, N, 0, STANDS);
    }

    // ------------------------------------------------------------------------------------------------ the side places

    /** A shrine in a niche of the main drain's wall: a little saint over a candle the sewer-men keep lit. */
    private static void shrine(Model m) {
        int z = -85, F = -2;
        m.put(139, F + 1, z, AIR);
        m.put(139, F + 2, z, AIR);
        m.put(139, F + 3, z, c(SBRICK, 3));
        m.put(139, F + 1, z - 1, c(SBRICK, 3));
        m.put(139, F + 1, z + 1, c(SBRICK, 3));
        m.put(139, F + 2, z - 1, c(SBSTAIR, N, 1, 0));
        m.put(139, F + 2, z + 1, c(SBSTAIR, SOUTH, 1, 0));
        m.put(140, F + 1, z, c(SBRICK, 0));
        m.put(140, F + 2, z, c(SBRICK, 0));
        m.put(139, F, z, c(SBRICK, 3));
        m.set("slum_shrine", 139, F + 2, z, W, 0, LEANS);
        m.set("slum_candle", 139, F + 1, z, W, 0, STANDS);
    }

    /** The toshers' den off the middle junction: a dry vault with their pallets, a hearth, the day's finds being sorted. */
    private static void den(Model m) {
        int F = -2;
        m.space(110, F + 1, -49, 118, F + 4, -41);
        for (int x = 110; x <= 118; x++)
            for (int z = -49; z <= -41; z++) {
                m.put(x, F, z, c(COBB, h(x, z, 3401) < 0.3 ? 1 : h(x, z, 3402) < 0.5 ? 0 : 2));
                m.put(x, F - 1, z, c(COBB, 0));
                m.rock(x, F - 2, z);
            }
        m.line(109, F - 1, -50, 119, F + 5, -40, 3, F);
        rings(m, 110, -49, 118, -41, F + 4, 1, 3);
        m.set("sewers_tosher_gear", 112, F + 1, -46, E, 0, STANDS);
        m.set("sewers_tosher_gear", 110, F + 1, -43, E, 1, LEANS);
        m.set("sewers_tosher_gear", 112, F + 1, -44, E, 2, STANDS);
        m.set("slum_hearth", 114, F + 1, -49, SOUTH, 0, LEANS);
        m.set("slum_pallet", 117, F + 1, -48, W, 0, STANDS);
        m.set("slum_pallet", 117, F + 1, -46, W, 1, STANDS);
        m.set("slum_rag_pile", 118, F + 1, -42, W, 2, FREE);
        m.set("slum_crate_table", 110, F + 1, -48, E, 0, STANDS);
        m.set("slum_candle", 110, F + 2, -48, E, 0, STANDS);
        m.set("street_sacks", 113, F + 1, -41, N, 1, STANDS);
        m.set("street_barrels", 110, F + 1, -41, E, 2, STANDS);
        m.set("market_stool", 113, F + 1, -47, N, 0, STANDS);
        m.set("sewers_rat", 116, F + 1, -42, N, 0, STANDS);
        m.set("sewers_lantern", 114, F + 4, -45, N, 0, HUNG);
    }

    /** The smugglers' cache behind a gap in the long drain's wall: crates, kegs and sacks out of the rain. */
    private static void cache(Model m) {
        int F = -2;
        m.space(95, F + 1, 132, 99, F + 3, 138);
        for (int z = 134; z <= 136; z++) for (int y = F + 1; y <= F + 2; y++) m.put(94, y, z, AIR);
        for (int z = 134; z <= 136; z++) m.put(94, F, z, c(COBB, 0));
        for (int x = 95; x <= 99; x++) for (int z = 132; z <= 138; z++) {
            m.put(x, F, z, c(COBB, h(x, z, 3411) < 0.3 ? 2 : 0));
            m.rock(x, F - 1, z);
        }
        m.line(94, F, 131, 100, F + 4, 139, 1, F);
        m.put(94, F + 3, 134, c(BEAM, 2));
        m.put(94, F + 3, 135, c(BEAM, 2));
        m.put(94, F + 3, 136, c(BEAM, 2));
        m.set("street_crates", 99, F + 1, 132, W, 0, STANDS);
        m.set("street_crates", 99, F + 2, 132, W, 3, STANDS);
        m.set("street_crates", 98, F + 1, 132, SOUTH, 1, STANDS);
        m.set("street_barrels", 99, F + 1, 134, W, 1, STANDS);
        m.set("keg", 99, F + 1, 136, W, 2, STANDS);
        m.set("street_sacks", 99, F + 1, 138, W, 0, STANDS);
        m.set("street_sacks", 97, F + 1, 138, N, 2, STANDS);
        m.set("market_strongbox", 95, F + 1, 138, N, 0, STANDS);
        m.set("slum_crate_table", 96, F + 1, 132, SOUTH, 1, STANDS);
        m.set("slum_candle", 96, F + 2, 132, SOUTH, 0, STANDS);
    }

    /** A side passage off the deep drain that has fallen in: rough walls, a prop that did not hold, rubble to the roof. */
    private static void collapsed(Model m) {
        int F = -4;
        for (int y = F + 1; y <= F + 3; y++) for (int z = 244; z <= 246; z++) m.put(86, y, z, AIR);
        m.space(80, F + 1, 244, 85, F + 3, 246);
        for (int x = 80; x <= 86; x++) for (int z = 244; z <= 246; z++) {
            m.put(x, F, z, c(COBB, h(x, z, 3421) < 0.4 ? 1 : 2));
            m.rock(x, F - 1, z);
        }
        m.put(86, F + 4, 245, c(BEAM, 1));
        for (int x = 80; x <= 82; x++)
            for (int z = 244; z <= 246; z++) {
                int hgt = F + 3 - (x - 80) - (h(x, z, 3422) < 0.5 ? 1 : 0);
                for (int y = F + 1; y <= hgt; y++) m.put(x, y, z, h(x * 31 + y, z, 3423) < 0.4 ? GRAVEL : c(COBB, h(x, y, 3424) < 0.5 ? 0 : 1));
            }
        m.set("catacombs_rubble", 83, F + 1, 245, E, 1, STANDS);
        m.set("catacombs_rubble", 84, F + 1, 244, SOUTH, 2, STANDS);
        m.set("slum_prop_beam", 85, F + 1, 246, N, 0, LEANS);
        m.set("prison_rushlight", 85, F + 2, 244, SOUTH, 0, LEANS);
    }

    // ------------------------------------------------------------------------------------------------ the Thieves' Market

    /** The watch room at the deep drain's end, where the guild's man sits at the way into the market; the stair down to the hall. */
    private static void watchRoom(Model m) {
        int F = -8;
        m.space(87, F + 1, 325, 93, -3, 331);
        for (int x = 87; x <= 93; x++)
            for (int z = 325; z <= 331; z++) {
                m.put(x, F, z, c(SBRICK, h(x, z, 3501) < 0.25 ? 2 : 0));
                m.put(x, F - 1, z, c(SBRICK, 0));
                m.rock(x, F - 2, z);
            }
        // the stair down south to the hall
        for (int k = 0; k <= 3; k++) {
            int z = 332 + k;
            m.space(89, F - k, z, 91, -5, z);
            for (int x = 89; x <= 91; x++) {
                m.put(x, F - 1 - k, z, k == 3 ? c(SBRICK, 0) : c(SBSTAIR, N, 0, 0));
                for (int y = MF - 1; y < F - 1 - k; y++) m.put(x, y, z, c(SBRICK, 0));
            }
        }
        m.line(86, F - 1, 324, 94, -2, 336, 1, F);
        rings(m, 87, 325, 93, 331, -3, 1, 1);
        m.set("guard_table", 87, F + 1, 328, E, 0, STANDS);
        m.set("stool", 87, F + 1, 327, E, 0, STANDS);
        m.set("melee_brazier", 93, F + 1, 326, W, 0, STANDS);
        m.set("street_barrels", 93, F + 1, 330, W, 0, STANDS);
        m.set("craft_key_board", 87, F + 3, 330, E, 0, LEANS);
        m.set("market_wall_lantern", 87, F + 3, 326, E, 0, LEANS);
        m.set("market_wall_lantern", 91, -6, 333, W, 0, LEANS);
        for (int v = -1; v <= 1; v++) m.set("sewers_sluice_gate", 90 + v, F, 324, N, v + 1, FREE); // the channel's head, its sluice shut
        m.set("sewers_sluice_wheel", 92, F + 1, 324, W, 0, STANDS);
    }

    /** The cell's arch fill: d cells from the nearer springer on a span (6 or 5 cells) between pillars, at the hall's vault heights. */
    private static void archCell(Model m, int x, int z, int d, int fToSpringer) {
        if (d == 1) {
            m.put(x, -5, z, c(SBSTAIR, fToSpringer, 1, 0));
            m.put(x, -4, z, c(SBRICK, 0));
            m.put(x, -3, z, c(SBRICK, 0));
        } else if (d == 2) {
            m.put(x, -4, z, c(SBSTAIR, fToSpringer, 1, 0));
            m.put(x, -3, z, c(SBRICK, 0));
        } else m.put(x, -3, z, c(SBRICK, 0));
    }

    /**
     * The market hall: an old cistern of stone, fifteen pillars carrying arches under a flat vault; the guild master's
     * raised dais at the west end behind a red curtain, his chair, braziers, strongboxes and banners; the poisoner's,
     * the lockpick maker's, the forger's and the smugglers' places along the north wall; a row of fences' stalls; the dice
     * den in the south-east corner under hanging cloths; stores in the south-west; lanterns on the pillars and walls.
     */
    private static void hall(Model m) {
        m.space(MX0, MS, MZ0, MX1, -3, MZ1);
        for (int x = MX0; x <= MX1; x++)
            for (int z = MZ0; z <= MZ1; z++) {
                double r = h(x, z, 3601);
                boolean aisle = z == 345 || z == 346 || z == 352 || z == 353;
                m.put(x, MF, z, aisle ? c(COBB, 3) : c(SBRICK, r < 0.18 ? 2 : r < 0.3 ? 1 : 0));
                m.put(x, MF - 1, z, c(SBRICK, 0));
                m.rock(x, MF - 2, z);
            }
        m.line(MX0 - 1, MF - 1, MZ0 - 1, MX1 + 1, -2, MZ1 + 1, 1, MF);
        for (int x = MX0 - 1; x <= MX1 + 1; x++) for (int z = MZ0 - 1; z <= MZ1 + 1; z++) if (m.is(x, -2, z, SBRICK)) m.put(x, -2, z, c(SBRICK, 0)); // a clean vault
        // the pillars, piers up to the vault, and the arches between them and to the walls
        for (int px : PX)
            for (int pz : PZ) {
                for (int y = MS; y <= -3; y++) m.put(px, y, pz, y == MS || y == -6 ? c(SBRICK, 3) : c(SBRICK, 0));
            }
        int[] xs = {MX0 - 1, 68, 74, 80, 86, 92, MX1 + 1}, zs = {MZ0 - 1, 342, 349, 356, MZ1 + 1};
        for (int pz : PZ)
            for (int i = 0; i + 1 < xs.length; i++)
                for (int x = xs[i] + 1; x < xs[i + 1]; x++) {
                    int dw = x - xs[i], de = xs[i + 1] - x;
                    archCell(m, x, pz, Math.min(dw, de), dw <= de ? W : E);
                }
        for (int px : PX)
            for (int i = 0; i + 1 < zs.length; i++)
                for (int z = zs[i] + 1; z < zs[i + 1]; z++) {
                    int dn = z - zs[i], ds = zs[i + 1] - z;
                    archCell(m, px, z, Math.min(dn, ds), dn <= ds ? N : SOUTH);
                }
        // the dais, a step up, its edge of chiseled stone with stairs in the curtain's gaps
        for (int x = MX0; x <= 67; x++)
            for (int z = 343; z <= 355; z++) {
                boolean gap = x == 67 && (z == 347 || z == 348 || z == 350 || z == 351);
                m.put(x, MS, z, gap ? c(SBSTAIR, W, 0, 0) : x == 67 || z == 343 || z == 355 ? c(SBRICK, 3) : c(COBB, 3));
            }
        // the curtain on a beam between the pillars of x 68
        for (int z = 343; z <= 355; z++) if (z != 349) m.put(68, -9, z, c(BEAM, 2));
        for (int z : new int[] {343, 344, 345, 353, 354, 355}) {
            m.set("thieves_curtain", 68, MS, z, E, 0, FREE);
            m.set("thieves_curtain", 68, MS + 1, z, E, 1, HUNG);
        }
        for (int z : new int[] {346, 352}) {
            m.set("thieves_curtain", 68, MS, z, E, 2, FREE);
            m.set("thieves_curtain", 68, MS + 1, z, E, 3, HUNG);
        }
        // on the dais: the master's chair before the banners, braziers, strongboxes, a rug, candles
        m.set("thieves_master_chair", MX0, -10, 349, E, 0, STANDS);
        m.set("thieves_master_chair", MX0, -9, 349, E, 1, FREE);
        for (int z : new int[] {347, 351}) {
            m.set("barracks_banner", MX0, -9, z, E, 0, LEANS);
            m.set("barracks_banner", MX0, -8, z, E, 1, LEANS);
            m.set("cathedral_candle_stand", MX0, -10, z, E, 0, STANDS);
        }
        m.set("melee_brazier", MX0, -10, 345, E, 0, STANDS);
        m.set("melee_brazier", MX0, -10, 353, E, 0, STANDS);
        m.set("market_strongbox", 64, -10, 344, SOUTH, 0, STANDS);
        m.set("market_strongbox", 65, -10, 354, N, 0, STANDS);
        m.set("market_strongbox", MX0, -10, 354, E, 0, STANDS);
        for (int x = 63; x <= 65; x++) for (int z = 348; z <= 350; z++) m.set("rug", x, -10, z, E, z == 349 ? 1 : 2, STANDS);
        m.set("side_table", 65, -10, 346, E, 0, STANDS);
        m.set("tableware", 65, -9, 346, E, 1, STANDS);
        // the north wall: the poisoner, the lockpick maker, the forger, the smugglers' goods
        for (int x = 63; x <= 66; x++) {
            m.set("thieves_poison_shelf", x, MS, MZ0, SOUTH, 0, LEANS);
            m.set("thieves_poison_shelf", x, MS + 1, MZ0, SOUTH, 1, LEANS);
        }
        m.set("market_trestle", 64, MS, 339, N, 0, STANDS);
        m.set("tableware", 64, MS + 1, 339, N, 3, STANDS);
        m.run("craft_lock_bench", 70, MS, MZ0, 3, SOUTH, STANDS, false);
        m.set("thieves_lockpick_board", 70, MS + 1, MZ0, SOUTH, 0, LEANS);
        m.set("thieves_lockpick_board", 72, MS + 1, MZ0, SOUTH, 1, LEANS);
        m.set("market_stool", 72, MS, 338, N, 0, STANDS);
        m.pair("thieves_forger_desk", 76, MS, MZ0, SOUTH, 0, 1, STANDS);
        m.set("library_book_pile", 78, MS, MZ0, SOUTH, 2, STANDS);
        m.set("craft_key_board", 75, MS + 2, MZ0, SOUTH, 0, LEANS);
        m.set("street_crates", 82, MS, MZ0, SOUTH, 0, STANDS);
        m.set("street_crates", 82, MS + 1, MZ0, SOUTH, 2, STANDS);
        m.set("street_barrels", 83, MS, MZ0, SOUTH, 1, STANDS);
        m.set("street_sacks", 85, MS, MZ0, SOUTH, 2, STANDS);
        m.set("market_keg_rack", 86, MS, MZ0, SOUTH, 0, STANDS);
        m.set("street_crates", 82, MS, 338, SOUTH, 3, STANDS);
        // the north-east corner: a fence's back room of strongboxes
        m.set("market_strongbox", 96, MS, MZ0, SOUTH, 0, STANDS);
        m.set("market_strongbox", 97, MS, MZ0, SOUTH, 0, STANDS);
        m.set("slum_crate_table", MX1, MS, 338, W, 0, STANDS);
        m.set("slum_candle", MX1, MS + 1, 338, W, 0, STANDS);
        m.set("street_crates", MX1, MS, 340, W, 1, STANDS);
        // the fences' stalls along z 343, a gap at each pillar
        int k = 0;
        for (int x = 69; x <= 95; x++) {
            if (x == 74 || x == 80 || x >= 86 && x <= 92) continue;
            m.set("thieves_fence_stall", x, MS, 343, SOUTH, k++ % 4, STANDS);
        }
        // the middle of the floor: goods on trestles and crate tables, sacks
        m.run("market_trestle", 75, MS, 352, 3, N, STANDS, false);
        m.set("tableware", 75, MS + 1, 352, N, 0, STANDS);
        m.set("tableware", 77, MS + 1, 352, N, 2, STANDS);
        m.set("library_book_pile", 76, MS + 1, 352, N, 1, STANDS);
        m.set("slum_crate_table", 83, MS, 350, N, 1, STANDS);
        m.set("slum_candle", 83, MS + 1, 350, N, 0, STANDS);
        m.set("street_sacks", 71, MS, 354, E, 1, STANDS);
        m.set("street_crates", 72, MS, 355, N, 2, STANDS);
        // hanging cloths on beams between the pillars of z 349 and over the dice den
        for (int x = 69; x <= 85; x++) {
            if (x == 74 || x == 80) continue;
            m.put(x, -6, 349, c(BEAM, 1));
            if (h(x, 349, 3602) < 0.7) m.set("thieves_hanging_cloth", x, -7, 349, SOUTH, (int) (h(x, 349, 3603) * 4), HUNG);
        }
        for (int x = 87; x <= MX1; x++) {
            if (x == 92) continue;
            m.put(x, -6, 356, c(BEAM, 1));
            if (h(x, 356, 3604) < 0.8) m.set("thieves_hanging_cloth", x, -7, 356, SOUTH, (int) (h(x, 356, 3605) * 4), HUNG);
        }
        // the dice den
        m.set("thieves_dice_table", 90, MS, 359, N, 0, STANDS);
        m.set("thieves_dice_table", 95, MS, 359, N, 1, STANDS);
        m.set("inn_card_table", 89, MS, 361, N, 0, STANDS);
        m.set("market_stool", 88, MS, 361, E, 0, STANDS);
        m.set("market_stool", 90, MS, 361, W, 0, STANDS);
        m.set("market_stool", 96, MS, 359, W, 0, STANDS);
        m.set("keg", 87, MS, 357, E, 1, STANDS);
        m.set("keg", 87, MS, 358, E, 3, STANDS);
        m.set("inn_slate", MX1, -10, 360, W, 0, LEANS);
        m.set("melee_brazier", 93, MS, 362, N, 0, STANDS);
        // the stores in the south-west
        m.set("street_crates", MX0, MS, 362, E, 0, STANDS);
        m.set("street_crates", MX0, MS + 1, 362, E, 3, STANDS);
        m.set("street_crates", 63, MS, 362, N, 1, STANDS);
        m.set("street_barrels", MX0, MS, 360, E, 2, STANDS);
        m.set("street_barrels", MX0, MS, 359, E, 0, STANDS);
        m.set("market_keg_rack", 65, MS, 362, N, 0, STANDS);
        m.set("street_sacks", 67, MS, 362, N, 1, STANDS);
        m.set("street_sacks", 68, MS, 362, N, 0, STANDS);
        m.set("slum_pallet", 71, MS, 362, N, 2, STANDS);
        m.set("slum_pallet", 72, MS, 362, N, 0, STANDS);
        m.set("market_strongbox", 64, MS, 358, E, 0, STANDS);
        // the lanterns: on the pillars' east and west faces, on the walls
        for (int px : PX)
            for (int pz : PZ) {
                if (px != 68) m.set("market_wall_lantern", px - 1, -9, pz, W, 0, LEANS);
                m.set("market_wall_lantern", px + 1, -9, pz, E, 0, LEANS);
            }
        for (int x : new int[] {68, 87, 94}) m.set("market_wall_lantern", x, -8, MZ0, SOUTH, 0, LEANS);
        for (int x : new int[] {65, 71, 77, 83, 89}) m.set("market_wall_lantern", x, -8, MZ1, N, 0, LEANS);
        for (int z : new int[] {339, 345, 352, 358}) m.set("market_wall_lantern", MX1, -8, z, W, 0, LEANS);
        for (int z : new int[] {339, 359}) m.set("market_wall_lantern", MX0, -8, z, E, 0, LEANS);
        m.set("market_wall_lantern", MX0, -7, 349, E, 0, LEANS);
        // the back door to the passage
        for (int x = 95; x <= 97; x++) for (int y = MS; y <= -9; y++) m.put(x, y, MZ1 + 1, AIR);
        for (int x = 95; x <= 97; x++) m.put(x, MF, MZ1 + 1, c(SBRICK, 3));
        for (int x = 95; x <= 97; x++) m.put(x, -8, MZ1 + 1, c(BEAM, 1));
    }

    /**
     * The passage from the market's back door to the gin shop: a rough tunnel cut through the ground, propped with
     * timber, rushlights on its walls; it climbs a long stair and turns east to the cellar under the gin shop, where a rag
     * hangs over its mouth among the kegs and a ladder goes up to the trapdoor behind the counter.
     */
    private static void passage(Model m) {
        for (int z = MZ1 + 2; z <= 414; z++) {
            int fl = z < 380 ? MF : z <= 385 ? MF + 1 + (z - 380) : -6;
            m.space(95, fl + 1, z, 97, fl + 3, z);
            for (int x = 95; x <= 97; x++) {
                boolean step = z >= 380 && z <= 385;
                m.put(x, fl, z, step ? c(SBSTAIR, SOUTH, 0, 1) : c(COBB, h(x, z, 3701) < 0.3 ? 1 : h(x, z, 3702) < 0.4 ? 2 : 0));
                for (int y = MF - 1; y < fl; y++) m.rock(x, y, z);
            }
            if (Math.floorMod(z, 4) == 2 && z <= 410) { // a timber set: two posts let into the walls, a cap across
                for (int y = fl + 1; y <= fl + 3; y++) {
                    m.put(94, y, z, c(BEAM, 0));
                    m.put(98, y, z, c(BEAM, 0));
                }
                for (int x = 94; x <= 98; x++) m.put(x, fl + 4, z, c(BEAM, 1));
            }
            if (Math.floorMod(z, 8) == 5 && z <= 410) m.set("prison_rushlight", (z / 8 & 1) == 0 ? 95 : 97, fl + 2, z, (z / 8 & 1) == 0 ? E : W, 0, LEANS);
        }
        m.set("street_crates", 95, MF + 1, 371, E, 1, STANDS); // left by the way
        m.set("street_crates", 95, MF + 2, 371, E, 3, STANDS);
        m.set("street_sacks", 97, -5, 399, W, 2, STANDS);
        m.set("street_barrels", 95, -5, 405, E, 0, STANDS);
        // east along to the cellar
        m.space(98, -5, 412, 104, -3, 414);
        for (int x = 98; x <= 104; x++) for (int z = 412; z <= 414; z++) {
            m.put(x, -6, z, c(COBB, h(x, z, 3703) < 0.4 ? 1 : 0));
            m.rock(x, -7, z);
        }
        m.set("prison_rushlight", 101, -4, 412, SOUTH, 0, LEANS);
        // the cellar under the gin shop: a floor of boards, kegs, the ladder and the trapdoor
        m.space(105, -4, 412, 109, -1, 416);
        for (int x = 105; x <= 109; x++) for (int z = 412; z <= 416; z++) {
            m.put(x, -5, z, c(PLANK, 1));
            m.rock(x, -6, z);
        }
        for (int x = 104; x <= 110; x++) for (int z = 411; z <= 417; z++) if (m.at(x, 0, z) != null && m.is(x, 0, z, SROCK)) m.cells.remove(Model.key(x, 0, z)); // the taproom's own floor stays
        for (int x = 105; x <= 109; x++) m.put(x, -1, 417, c(BEAM, 1));
        for (int y = -4; y <= -1; y++) m.put(HX, y, HZ, c(LADDER, SOUTH));
        m.put(HX, 0, HZ, c(HATCH, SOUTH));
        for (int z = 412; z <= 414; z++) {
            m.set("slum_curtain", 104, -5, z, E, 0, FREE);
            m.set("slum_curtain", 104, -4, z, E, 1, FREE);
        }
        // boarded walls on posts, kegs on racks along them, bottles, crates and sacks, two lanterns
        for (int x = 104; x <= 110; x++)
            for (int z = 411; z <= 417; z++)
                for (int y = -4; y <= -1; y++) {
                    if (!m.is(x, y, z, SROCK)) continue;
                    boolean post = (x == 104 || x == 110) && (z == 411 || z == 417) || (x == 104 || x == 110) && z == 415 || (z == 411 || z == 417) && x == 107;
                    m.put(x, y, z, post ? c(BEAM, 0) : c(PLANK, 0));
                }
        m.set("inn_bottle_shelf", 109, -4, 412, SOUTH, 0, LEANS);
        m.set("inn_bottle_shelf", 109, -3, 412, SOUTH, 1, LEANS);
        m.set("wine_rack", 105, -4, 412, SOUTH, 0, LEANS);
        m.set("market_keg_rack", 109, -4, 413, W, 0, STANDS);
        m.set("keg", 109, -3, 413, W, 1, STANDS);
        m.set("slum_crate_table", 109, -4, 414, W, 0, STANDS);
        m.set("slum_candle", 109, -3, 414, W, 0, STANDS);
        m.set("market_keg_rack", 109, -4, 415, W, 0, STANDS);
        m.set("keg", 109, -4, 416, W, 0, STANDS);
        m.set("keg", 109, -3, 416, W, 2, STANDS);
        m.set("keg", 108, -4, 416, N, 3, STANDS);
        m.set("street_sacks", 107, -4, 416, N, 1, STANDS);
        m.set("street_crates", 106, -4, 416, N, 0, STANDS);
        m.set("street_crates", 106, -3, 416, N, 2, STANDS);
        m.set("market_keg_rack", 105, -4, 416, N, 0, STANDS);
        m.set("keg", 105, -3, 416, N, 1, STANDS);
        m.set("street_sacks", 105, -4, 415, E, 2, STANDS);
        m.set("market_wall_lantern", 109, -2, 415, W, 0, LEANS);
        m.set("market_wall_lantern", 106, -2, 416, N, 0, LEANS);
    }

    // ------------------------------------------------------------------------------------------------ people

    /** The sewers' people at their posts: toshers and a sewer-worker, a rat-catcher. */
    static List<CapitalSlumShape.Post> sewerPosts() {
        List<CapitalSlumShape.Post> l = new ArrayList<>();
        l.add(new CapitalSlumShape.Post("tosher sorting the day's finds in the den", 113, -1, -45, W, CitizenRole.SEWERCLEANER, 1));
        l.add(new CapitalSlumShape.Post("sewer-worker at the weir's sluice", 138, 4, -129, W, CitizenRole.SEWERCLEANER, 1));
        l.add(new CapitalSlumShape.Post("rat-catcher at the junction", 93, -1, 73, SOUTH, CitizenRole.RATCATCHER, 0));
        l.add(new CapitalSlumShape.Post("tosher wading the long drain", 93, -1, 121, W, CitizenRole.SEWERCLEANER, 0));
        return l;
    }

    /** The Thieves' Market's people at their posts (no words, no walking). */
    static List<CapitalSlumShape.Post> thievesPosts() {
        List<CapitalSlumShape.Post> l = new ArrayList<>();
        l.add(new CapitalSlumShape.Post("guild master before his chair", 63, -10, 349, E, TownRole.FENCE, 1));
        l.add(new CapitalSlumShape.Post("bodyguard at the dais", 66, -10, 346, E, CitizenRole.MERCENARY, 1));
        l.add(new CapitalSlumShape.Post("bodyguard at the dais", 66, -10, 352, E, CitizenRole.MERCENARY, 0));
        l.add(new CapitalSlumShape.Post("lookout at the stair", 88, MS, 337, SOUTH, TownRole.URCHIN, 0));
        l.add(new CapitalSlumShape.Post("lookout at the back door", 94, MS, 361, W, TownRole.URCHIN, 0));
        l.add(new CapitalSlumShape.Post("fence behind his stall", 70, MS, 342, SOUTH, TownRole.FENCE, 0));
        l.add(new CapitalSlumShape.Post("fence behind her stall", 76, MS, 342, SOUTH, TownRole.FENCE, 2));
        l.add(new CapitalSlumShape.Post("forger at his desk", 77, MS, 337, N, WorkerJob.SCRIBE, 1));
        l.add(new CapitalSlumShape.Post("lockpick maker at his bench", 71, MS, 337, N, WorkerJob.BLACKSMITH, 1));
        l.add(new CapitalSlumShape.Post("poisoner at her shelves", 64, MS, 338, N, WorkerJob.APOTHECARY, 2));
        l.add(new CapitalSlumShape.Post("smuggler by his goods", 84, MS, 337, SOUTH, TownRole.SMUGGLER, 1));
        l.add(new CapitalSlumShape.Post("smuggler in the stores", 75, MS, 360, W, TownRole.SMUGGLER, 0));
        l.add(new CapitalSlumShape.Post("pickpocket in the crowd", 80, MS, 346, SOUTH, TownRole.PICKPOCKET, 0));
        l.add(new CapitalSlumShape.Post("pickpocket in the crowd", 86, MS, 352, W, TownRole.PICKPOCKET, 0));
        l.add(new CapitalSlumShape.Post("dealer at the corner stall", 94, MS, 342, SOUTH, TownRole.DEALER, 0));
        l.add(new CapitalSlumShape.Post("dicer", 89, MS, 359, E, TownRole.DICER, 1));
        l.add(new CapitalSlumShape.Post("dicer", 91, MS, 359, W, TownRole.DICER, 0));
        l.add(new CapitalSlumShape.Post("card player", 95, MS, 358, SOUTH, TownRole.CARDPLAYER, 0));
        l.add(new CapitalSlumShape.Post("bet-taker at the slate", 97, MS, 361, E, TownRole.BETTAKER, 0));
        l.add(new CapitalSlumShape.Post("guild's man in the watch room", 88, -7, 328, N, CitizenRole.MERCENARY, 1));
        return l;
    }
}
