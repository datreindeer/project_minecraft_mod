package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The heart of the noble quarter as pure geometry (docs/capital-plan.md, "Noble quarter: bygget"): every block as a plan
 * position, a height over the plot's ground block and a material code of {@link CapitalCraftsShape}'s or this class's own.
 * No game types, so it is run and checked outside the game; {@link CapitalNobles} turns the codes into blocks,
 * {@link CapitalNoblesGrounds} lays the square and the ground and sets what stands on the square.
 * <p>
 * Four town palaces face each other in pairs across the quiet square on the plan's street at (-505, -250), each the house
 * of a family with its own colours and arms: Varne (crimson and gold, the stag; white ashlar, green slate, corner turret),
 * Ashcombe (green and silver, the oak; brick with stone dressings, umber tiles, an oriel), Morlaix (black and gold,
 * the tower; white ashlar, black slate, scrolled gables, a stair tower, an oriel) and Sorel (violet and silver, the rose;
 * white ashlar, a wide hipped roof of red tiles with dormers). Each mansion, from the square back: the screen wall of
 * piers and railings with the carriage gate between tall slim piers under a wrought-iron overthrow with the family's arms; the paved cour d'honneur with the kitchen wing on
 * one side; the house on its plinth, two storeys and an attic under a gabled roof with a frontispiece, dormers and end
 * chimneys (on the ground floor the stair hall with its flight rising to the landing, the salon and the dining hall; upstairs
 * the library, the lord's bedchamber, the solar or music room and the lady's bedchamber); behind it the walled garden with
 * its terrace, knots of clipped box round a fountain, a pergola, topiary, and an orangery or a pavilion against the back
 * wall.
 */
final class CapitalNoblesShape {
    /** The quarter's furniture beyond the kit sets before it (numbered on after them, see {@link CapitalCraftsShape#MORE}). */
    static final String[] F_SET = {"nobles_arms", "nobles_banner", "nobles_canopy_bed", "nobles_canopy_bed_b", "nobles_harpsichord", "nobles_sedan_chair",
            "nobles_orange_tub", "nobles_cone", "nobles_cone_b", "nobles_hedge", "nobles_pergola", "nobles_gate", "nobles_railing", "nobles_chair", "nobles_topiary",
            "nobles_gate_pier", "nobles_overthrow", "nobles_overthrow_arms", "market_wall_lantern",
            "fireplace", "chandelier", "candelabra", "tapestry", "bank_portrait", "bank_portrait_b", "bank_sconce", "library_armchair", "side_table", "chess_table",
            "table", "tableware", "wine_rack", "cabinet", "bookcase", "library_ladder", "library_globe", "desk", "chair", "wardrobe", "washstand", "mirror",
            "screen", "bathtub", "harp", "music_stand", "spinning_wheel", "library_window_seat", "bread_oven", "spit", "cooking_pot", "larder", "hanging_food",
            "worktable", "keg", "garden_bench", "urn", "statue", "lamp_post", "fountain", "sundial", "bird_bath", "trellis", "flower_bed", "wheelbarrow",
            "stables_carriage", "mounting_block", "inn_settle", "lantern", "library_stool", "library_book_pile", "beehive"};

    // own materials, numbered on after the kit's (the gaol's bars are 54)
    static final int NASH = 60, NDR = 61, NDSLAB = 62, NDSTAIR = 63, LBRICK = 64, LSLATE = 65, LSSLAB = 66, LSSTAIR = 67, CSLATE = 68, CSSLAB = 69, CSSTAIR = 70,
            LEAD = 71, NFINIAL = 72, PARQ = 73, PANEL = 74, MARBLE = 75, WATER = 76, LGRAVEL = 77, FLOWER = 78, SQRED = 79, COLUMN = 80;
    static final int GRASS = CapitalBarracksShape.GRASS;
    /** The flowers of {@link #FLOWER}'s kinds (see {@link CapitalNobles}) and each family's two: Varne's red, Ashcombe's white, Morlaix's gold, Sorel's violet. */
    static final int[][] FLOWERS = {{0, 5}, {1, 4}, {2, 6}, {3, 4}};
    /** The roofs: green-grey slate, black slate, umber tiles, red tiles. */
    static final int R_SLATE = 0, R_BLACK = 1, R_UMBER = 2, R_RED = 3;
    /** The ends of the roof: coped gables like a pediment, hipped (no gables), scrolled gables. */
    static final int G_COPED = 0, G_HIP = 1, G_SCROLLED = 2;

    /** The plot's box. */
    static final int X0 = -533, X1 = -478, Z0 = -296, Z1 = -204;
    /** The square: its west end, its east end at the north edge (it follows the street as it slants east), its rows. */
    static final int SX0 = -529, SX1 = -482, SZ0 = -259, SZ1 = -241;
    /** The lane between the two mansions north of the square. */
    static final int LANE = -508;

    /**
     * A family's house: who, its arms (0 Varne .. 3 Sorel), the origin (local u 0, v 0 at the square) and turn (0: its front
     * looks north, the plot runs south; 2: looks south), its width (odd), brick or ashlar, roof, gables, a corner turret
     * (copper capped or slate), an oriel, a stair tower, the kitchen wing on the left (low u), an orangery (else a pavilion).
     */
    record Family(String key, String name, int arms, int ox, int oz, int rot, int w, boolean brick, int roof, int gable, int turret, boolean oriel,
                  boolean tower, boolean wingLeft, boolean orangery) {
        int c() {
            return (w - 1) / 2;
        }

        /** Whether local u is on the side away from the neighbour (the side wall gets windows). */
        boolean outerLow() {
            return this == VARNE ? false : this == ASHCOMBE ? true : this == MORLAIX;
        }

        int x(int u, int v) {
            return rot == 0 ? ox + u : ox - u;
        }

        int z(int u, int v) {
            return rot == 0 ? oz + v : oz - v;
        }

        int f(int f) {
            return (f + rot) & 3;
        }

        int[] box() {
            int ax = x(0, 0), bx = x(w - 1, 0), az = z(0, 0), bz = z(0, D - 1);
            return new int[] {Math.min(ax, bx), Math.min(az, bz), Math.max(ax, bx), Math.max(az, bz)};
        }
    }

    /** The depth of a mansion's plot from the square. */
    static final int D = 37;
    /** Local depths: the screen and gate's face, the wing, the house's front and back walls, the garden's back wall. */
    static final int GF = 1, WV0 = 3, WV1 = 11, HV0 = 12, HV1 = 25, BV = 36;
    /** Heights: the house's floor, the upper floor, the attic floor (the upper rooms' ceiling), the eaves. */
    static final int F0 = 1, F1 = 7, F2 = 12, EAVE = 13;

    // turret: 0 none, 1 slate cap, 2 copper cap
    static final Family VARNE = new Family("varne", "Varne", 0, -509, -260, 2, 25, false, R_SLATE, G_COPED, 1, false, false, true, true);
    static final Family ASHCOMBE = new Family("ashcombe", "Ashcombe", 1, -485, -260, 2, 23, true, R_UMBER, G_COPED, 0, true, false, false, false);
    static final Family MORLAIX = new Family("morlaix", "Morlaix", 2, -526, -240, 0, 25, false, R_BLACK, G_SCROLLED, 0, true, true, false, true);
    static final Family SOREL = new Family("sorel", "Sorel", 3, -501, -240, 0, 23, false, R_RED, G_HIP, 0, false, false, true, false);
    static final List<Family> FAMILIES = List.of(VARNE, ASHCOMBE, MORLAIX, SOREL);

    private CapitalNoblesShape() {}

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        for (Family fam : FAMILIES) {
            int[] b = fam.box();
            l.add(new Piece("nobles " + fam.key(), b[0], b[1], b[2], b[3], s -> new M(s, fam).build()));
        }
        return l;
    }

    // ------------------------------------------------------------------------------------------------ materials

    static int full(int roof) {
        return roof == R_SLATE ? LSLATE : roof == R_BLACK ? CSLATE : c(TILE, roof == R_UMBER ? UMBER : RED);
    }

    static int stair(int roof, int f, boolean top) {
        return roof == R_SLATE ? c(LSSTAIR, f, top ? 1 : 0) : roof == R_BLACK ? c(CSSTAIR, f, top ? 1 : 0) : c(TSTAIR, roof == R_UMBER ? UMBER : RED, f, top ? 1 : 0);
    }

    static int slab(int roof, boolean top) {
        return roof == R_SLATE ? c(LSSLAB, top ? 1 : 0) : roof == R_BLACK ? c(CSSLAB, top ? 1 : 0) : c(TSLAB, roof == R_UMBER ? UMBER : RED, top ? 1 : 0);
    }

    /** A pane of leaded glass, its part varied by place. */
    static int glass(boolean alongX, int x, int y, int z) {
        return c(LEAD, alongX ? 0 : 1, h(x * 31 + y, z * 17 - y, 7) < 0.25 ? 1 : 0);
    }

    // ------------------------------------------------------------------------------------------------ a mansion

    /** One mansion being built: local (u, y, v) to the plan, and what it has written so far. */
    static final class M {
        final CapitalCraftsShape s;
        final Family fam;
        final int w, c, roof;
        final Map<Long, Integer> cells = new HashMap<>();

        M(CapitalCraftsShape s, Family fam) {
            this.s = s;
            this.fam = fam;
            w = fam.w();
            c = fam.c();
            roof = fam.roof();
        }

        int x(int u, int v) {
            return fam.x(u, v);
        }

        int z(int u, int v) {
            return fam.z(u, v);
        }

        int f(int f) {
            return fam.f(f);
        }

        private long key(int u, int y, int v) {
            return (long) u << 40 ^ (long) (y & 0xFFFFF) << 20 ^ (v & 0xFFFFF);
        }

        void p(int u, int y, int v, int code) {
            cells.put(key(u, y, v), code);
            s.put(x(u, v), y, z(u, v), code);
        }

        int at(int u, int y, int v) {
            return cells.getOrDefault(key(u, y, v), -1);
        }

        void fill(int u0, int y0, int v0, int u1, int y1, int v1, int code) {
            for (int u = Math.min(u0, u1); u <= Math.max(u0, u1); u++)
                for (int y = y0; y <= y1; y++)
                    for (int v = Math.min(v0, v1); v <= Math.max(v0, v1); v++) p(u, y, v, code);
        }

        void fp(String what, int u, int y, int v, int facing, int part, int hold) {
            cells.put(key(u, y, v), FURN);
            s.set(what, x(u, v), y, z(u, v), f(facing), part, hold);
        }

        void stack(String what, int u, int y, int v, int facing, int... parts) {
            for (int i = 0; i < parts.length; i++) fp(what, u, y + i, v, facing, parts[i], i == 0 ? STANDS : FREE);
        }

        /** A run of n cells along local u from u0 (or along v from v0), its ends as the model has them for the facing. */
        void run(String what, int u0, int y, int v0, int n, boolean alongU, int facing, int hold) {
            int wf = f(facing);
            boolean lowFirst = wf == N || wf == E;
            int[] xs = new int[n], zs = new int[n];
            for (int i = 0; i < n; i++) {
                xs[i] = x(alongU ? u0 + i : u0, alongU ? v0 : v0 + i);
                zs[i] = z(alongU ? u0 + i : u0, alongU ? v0 : v0 + i);
            }
            int mx = Math.min(xs[0], xs[n - 1]), mz = Math.min(zs[0], zs[n - 1]);
            for (int i = 0; i < n; i++) {
                int rank = alongU ? Math.abs(xs[i] - mx) : Math.abs(zs[i] - mz);
                int k = lowFirst ? rank : n - 1 - rank;
                int u = alongU ? u0 + i : u0, v = alongU ? v0 : v0 + i;
                fp(what, u, y, v, facing, n == 1 ? 0 : k == 0 ? 1 : k == n - 1 ? 3 : 2, hold);
            }
        }

        /** A bed two cells long: its head (part) at (u, v), the foot (part + 1) a cell on toward the way it looks. */
        void bed(int u, int y, int v, int facing) {
            String what = fam.arms() < 2 ? "nobles_canopy_bed" : "nobles_canopy_bed_b";
            int part = (fam.arms() & 1) * 2;
            int[] d = DIR[facing];
            fp(what, u, y, v, facing, part, STANDS);
            fp(what, u + d[0], y, v + d[1], facing, part + 1, STANDS);
        }

        /** A two-cell piece (the harpsichord) along local u from u, parts 0 and 1 as the model has them for the facing. */
        void pairU(String what, int u, int y, int v, int facing) {
            run(what, u, y, v, 2, true, facing, STANDS);
        }

        /** The carved fireplace, three cells along local v centred on (u, v), looking f into the room; the arms over it. */
        void fireplace(int u, int y, int v, int facing) {
            int wf = f(facing);
            int[] ccw = DIR[(wf + 3) & 3];
            for (int k = -1; k <= 1; k++) {
                int wx = x(u, v + k) - x(u, v), wz = z(u, v + k) - z(u, v);
                int part = k == 0 ? 1 : wx == ccw[0] * Math.abs(k) && wz == ccw[1] * Math.abs(k) ? 0 : 2;
                fp("fireplace", u, y, v + k, facing, part, LEANS);
                fp("fireplace", u, y + 1, v + k, facing, 3, LEANS);
            }
            fp("nobles_arms", u, y + 3, v, facing, fam.arms(), LEANS);
        }

        int wall(int y) {
            return fam.brick() ? LBRICK : NASH;
        }

        // -------------------------------------------------------------------------------------- the whole

        void build() {
            house();
            rooms();
            wing();
            gate();
            forecourt();
            garden();
            roof();
            features();
            lights();
        }

        // -------------------------------------------------------------------------------------- the house's shell

        boolean wingAt(int u) {
            return fam.wingLeft() ? u <= 5 : u >= w - 6;
        }

        /** The u of a window at k from the outer wall of the side room on the left (low) or right. */
        int sideU(boolean low, int k) {
            return low ? 1 + k : w - 2 - k;
        }

        void house() {
            for (int u = 0; u < w; u++)
                for (int v = HV0; v <= HV1; v++) {
                    boolean edge = u == 0 || u == w - 1 || v == HV0 || v == HV1, corner = (u == 0 || u == w - 1) && (v == HV0 || v == HV1);
                    p(u, 0, v, c(FLAG, 0));
                    for (int y = 1; y <= F2; y++) {
                        int code;
                        if (edge) code = y == 1 || y == F1 || y == F2 || quoin(u, v) && y % 2 == 0 ? NDR : wall(y);
                        else if (y == F0) code = Math.abs(u - c) <= 2 ? c(MARBLE, (u + v) % 2 == 0 ? 0 : 2) : PARQ;
                        else if (y == F1) code = PARQ;
                        else if (y == F2) code = PANEL;
                        else code = AIR;
                        p(u, y, v, code);
                    }
                }
            // the hall's walls, its void over the flight up to the attic floor, the upper partitions
            for (int v = HV0 + 1; v < HV1; v++)
                for (int y = F0 + 1; y < F2; y++) {
                    p(c - 3, y, v, PANEL);
                    p(c + 3, y, v, PANEL);
                }
            for (int u = c - 2; u <= c + 2; u++) for (int v = HV0 + 1; v <= 21; v++) p(u, F1, v, AIR);
            for (int u = 1; u < w - 1; u++) if (Math.abs(u - c) > 3) for (int y = F1 + 1; y < F2; y++) p(u, y, 18, PANEL);
            // the flight: up the middle of the hall from v 16 to the landing at v 22, panelled under
            for (int i = 0; i < 6; i++)
                for (int u = c - 1; u <= c + 1; u++) {
                    p(u, F0 + 1 + i, 16 + i, c(WSTAIR, f(S), 0, 1));
                    for (int y = F0 + 1; y < F0 + 1 + i; y++) p(u, y, 16 + i, PANEL);
                }
            // doors: the hall to the salon and the dining hall; the landing to the bedchambers; bedchamber to the front room
            for (int u : new int[] {c - 3, c + 3}) {
                door(u, F0 + 1, 14, u < c ? W : E);
                door(u, F1 + 1, 23, u < c ? W : E);
            }
            door(sideU(true, 2), F1 + 1, 18, N);
            door(sideU(false, 2), F1 + 1, 18, N);
            // the front door, the garden door, their steps and surrounds
            door(c, F0 + 1, HV0, N);
            door(c, F0 + 1, HV1, S);
            p(c, 4, HV0, glass(true, x(c, HV0), 4, z(c, HV0)));
            p(c, 4, HV1, glass(true, x(c, HV1), 4, z(c, HV1)));
            for (int u = c - 1; u <= c + 1; u += 2)
                for (int y = 2; y <= 6; y++) {
                    p(u, y, HV0, NDR);
                    p(u, y, HV1, NDR);
                }
            p(c, 5, HV0, NDR);
            p(c, 6, HV0, NDR);
            p(c, 5, HV1, NDR);
            p(c, F0, HV0 - 1, c(NDSTAIR, f(S), 0));
            p(c - 1, F0, HV0 - 1, c(NDSLAB, 0));
            p(c + 1, F0, HV0 - 1, c(NDSLAB, 0));
            p(c, F0, HV1 + 1, c(NDSTAIR, f(N), 0));
            // windows: the front and back, the outer side
            int lw = c - 4; // a side room's width
            for (boolean low : new boolean[] {true, false})
                for (int k : new int[] {1, lw - 2}) {
                    int u = sideU(low, k);
                    for (int v : new int[] {HV0, HV1}) {
                        boolean blocked = v == HV0 && wingAt(u) || v == HV1 && fam.tower() && (fam.outerLow() ? u <= 3 : u >= w - 4);
                        boolean turreted = v == HV0 && fam.turret() > 0 && turretAt(u);
                        if (!blocked) window(u, 3, v, v == HV0 ? N : S, true);
                        if (!blocked && !turreted || v == HV1 && !blocked) window(u, F1 + 1, v, v == HV0 ? N : S, false);
                    }
                }
            for (int u : new int[] {c - 2, c + 2}) {
                window(u, 3, HV0, N, true);
                window(u, 3, HV1, S, true);
            }
            for (int u : new int[] {c - 2, c, c + 2}) {
                window(u, F1 + 1, HV0, N, false);
                window(u, F1 + 1, HV1, S, false);
            }
            int ou = fam.outerLow() ? 0 : w - 1, of = fam.outerLow() ? W : E;
            for (int v : new int[] {15, 22}) {
                window(ou, 3, v, of, true);
                window(ou, F1 + 1, v, of, false);
            }
        }

        /** Whether (u, v) of the house's walls is in a corner's quoins: the corner and the cell either side of it. */
        boolean quoin(int u, int v) {
            boolean endU = u <= 1 || u >= w - 2, endV = v <= HV0 + 1 || v >= HV1 - 1;
            return (u == 0 || u == w - 1) && endV || (v == HV0 || v == HV1) && endU;
        }

        void door(int u, int y, int v, int out) {
            boolean alongU = out == N || out == S;
            p(u, y, v, c(DOOR, f(out), 0, 0));
            p(u, y + 1, v, c(DOOR, f(out), 1, 0));
            if (at(u, y + 2, v) == AIR) p(u, y + 2, v, alongU ? PANEL : PANEL);
        }

        /** A tall window of leaded glass three high (the ground floor's) or two (upstairs) at (u, y.., v) in a wall looking out. */
        void window(int u, int y, int v, int out, boolean tall) {
            boolean alongU = out == N || out == S;
            int n = tall ? 3 : 3;
            for (int i = 0; i < n; i++) p(u, y + i, v, glass(alongU, x(u, v), y + i, z(u, v)));
            int[] d = DIR[out], side = DIR[(out + 1) & 3];
            p(u, y + n, v, NDR); // the lintel and its keystone
            if (u + side[0] >= 0 && u + side[0] < w) p(u + side[0], y + n, v + side[1], NDR);
            if (u - side[0] >= 0 && u - side[0] < w) p(u - side[0], y + n, v - side[1], NDR);
            for (int k = -1; k <= 1; k++) { // the main floor's a little pediment of dressed stairs, the upper's a hood mould
                int uu = u + side[0] * k, vv = v + side[1] * k;
                if (uu < 0 || uu >= w) continue;
                p(uu + d[0], y + n, vv + d[1], k == 0 || y > F1 ? c(NDSLAB, 0) : c(NDSTAIR, f(k < 0 ? (out + 1) & 3 : (out + 3) & 3), 0));
            }
            if (y < F1) p(u + d[0], y - 1, v + d[1], c(NDSLAB, 1)); // a sill
        }

        // -------------------------------------------------------------------------------------- the rooms

        void rooms() {
            boolean salonLow = !fam.wingLeft(); // the salon away from the kitchen
            int lw = c - 4;
            hall();
            salon(salonLow, lw);
            dining(!salonLow, lw);
            library(salonLow, lw);
            bedchamber(salonLow, lw, true);
            solar(!salonLow, lw);
            bedchamber(!salonLow, lw, false);
        }

        /** The k-th cell in from a side room's outer wall. */
        int in(boolean low, int k) {
            return low ? 1 + k : w - 2 - k;
        }

        int inward(boolean low) {
            return low ? E : W;
        }

        int outward(boolean low) {
            return low ? W : E;
        }

        void hall() {
            for (int k : new int[] {13, 15}) {
                fp("bank_portrait", c - 2, 4, k, E, (k + fam.arms()) & 3, LEANS);
                fp("bank_portrait", c + 2, 4, k, W, (k + fam.arms() + 1) & 3, LEANS);
            }
            fp("nobles_banner", c - 2, F1 + 3, 20, E, fam.arms(), LEANS);
            fp("nobles_banner", c + 2, F1 + 3, 20, W, fam.arms(), LEANS);
            fp("chandelier", c, F2 - 1, 15, N, 0, HUNG);
            fp("chandelier", c, F2 - 1, 23, N, 0, HUNG);
            fp("lantern", c, F1 - 1, 23, N, 0, HUNG);
            fp("urn", c - 2, F0 + 1, 24, N, fam.arms(), STANDS);
            fp("urn", c + 2, F0 + 1, 24, N, (fam.arms() + 2) & 3, STANDS);
            fp("rail", c - 2, F1 + 1, 22, N, 2, STANDS);
            fp("rail", c + 2, F1 + 1, 22, N, 2, STANDS);
            fp("library_window_seat", c, F1 + 1, 24, N, 0, STANDS);
        }

        void salon(boolean low, int lw) {
            int fin = inward(low), fout = outward(low), y = F0 + 1;
            fireplace(in(low, 0), y, 19, fin);
            fp("bank_portrait_b", in(low, 0), 4, 14, fin, fam.arms() & 1, LEANS);
            fp("bank_portrait_b", in(low, 0), 4, 24, fin, (fam.arms() + 1) & 1, LEANS);
            for (int v : new int[] {17, 19, 21}) fp("tapestry", in(low, lw - 1), 3, v, fout, (v + fam.arms()) & 3, LEANS);
            for (int v = 18; v <= 20; v++) run("rug", in(low, low ? 1 : 3), y, v, 3, true, N, FREE);
            fp("library_armchair", in(low, 2), y, 17, S, 0, STANDS);
            fp("library_armchair", in(low, 2), y, 21, N, 0, STANDS);
            fp("side_table", in(low, 4), y, 19, fout, fam.arms(), STANDS);
            fp("inn_settle", in(low, 5), y, 19, fout, 0, STANDS);
            fp("chess_table", in(low, 4), y, 23, N, 0, STANDS);
            fp("nobles_chair", in(low, 3), y, 23, fin, fam.arms(), STANDS);
            fp("nobles_chair", in(low, 5), y, 23, fout, fam.arms(), STANDS);
            fp("screen", in(low, lw - 1), y, 23, fout, 0, STANDS);
            fp("candelabra", in(low, 1), y, 13, N, 0, STANDS);
            fp("side_table", in(low, lw - 1), y, 13, fout, (fam.arms() + 2) & 3, STANDS);
            fp("chandelier", in(low, lw / 2), F1 - 1, 16, N, 0, HUNG);
            fp("chandelier", in(low, lw / 2), F1 - 1, 21, N, 0, HUNG);
        }

        void dining(boolean low, int lw) {
            int fin = inward(low), fout = outward(low), y = F0 + 1, t = in(low, lw / 2);
            fireplace(in(low, 0), y, 19, fin);
            run("table", t, y, 15, 8, false, fin, STANDS);
            for (int v = 15; v <= 22; v++) {
                fp("tableware", t, y + 1, v, fin, (v + fam.arms()) & 3, STANDS);
                if (v == 15 || v == 22) continue;
                fp("nobles_chair", t - (low ? 1 : -1), y, v, fin, fam.arms(), STANDS);
                fp("nobles_chair", t + (low ? 1 : -1), y, v, fout, fam.arms(), STANDS);
            }
            fp("nobles_chair", t, y, 14, S, fam.arms(), STANDS);
            fp("nobles_chair", t, y, 23, N, fam.arms(), STANDS);
            fp("wine_rack", in(low, lw - 1), y, 20, fout, 0, STANDS);
            stack("cabinet", in(low, lw - 1), y, 22, fout, 0);
            fp("bank_portrait", in(low, lw - 1), 4, 17, fout, (fam.arms() + 2) & 3, LEANS);
            fp("bank_portrait", in(low, lw - 1), 4, 20, fout, (fam.arms() + 3) & 3, LEANS);
            fp("tapestry", in(low, 0), 3, 14, fin, (fam.arms() + 1) & 3, LEANS);
            fp("tapestry", in(low, 0), 3, 24, fin, (fam.arms() + 2) & 3, LEANS);
            fp("candelabra", in(low, lw - 1), y, 14, N, 0, STANDS);
            fp("chandelier", t, F1 - 1, 16, N, 0, HUNG);
            fp("chandelier", t, F1 - 1, 21, N, 0, HUNG);
        }

        void library(boolean low, int lw) {
            int fin = inward(low), fout = outward(low), y = F1 + 1;
            for (int v = 13; v <= 17; v++) {
                if ((v != 15 || fam.outerLow() != low) && !(v == 13 && fam.turret() > 0)) stack("bookcase", in(low, 0), y, v, fin, 0, 1);
                if (v >= 14) stack("bookcase", in(low, lw - 1), y, v, fout, 0, 1);
            }
            fp("library_ladder", in(low, 1), y, 16, fin, 0, FREE);
            fp("desk", in(low, 3), y, 14, S, 0, STANDS);
            fp("chair", in(low, 3), y, 15, N, 0, STANDS);
            fp("library_globe", in(low, lw - 2), y, 13, N, 0, STANDS);
            fp("library_armchair", in(low, 5), y, 16, N, 0, STANDS);
            fp("library_book_pile", in(low, 4), y, 17, N, 1, FREE);
            fp("candelabra", in(low, 2), y, 13, N, 0, STANDS);
            fp("chandelier", in(low, lw / 2), F2 - 1, 15, N, 0, HUNG);
        }

        void bedchamber(boolean low, int lw, boolean lord) {
            int fin = inward(low), fout = outward(low), y = F1 + 1, mid = in(low, lw / 2);
            bed(mid, y, 24, N);
            fp("side_table", mid - 1, y, 24, N, 2, STANDS);
            fp("side_table", mid + 1, y, 24, N, 3, STANDS);
            fireplace(in(low, 0), y, 20, fin);
            stack("wardrobe", in(low, lw - 1), y, 21, fout, 0, 1);
            fp("washstand", in(low, lw - 1), y, 22, fout, 0, STANDS);
            fp("mirror", in(low, lw - 1), y, 20, fout, 0, STANDS);
            fp("rug", mid - 1, y, 21, N, 1, FREE);
            fp("rug", mid, y, 21, N, 2, FREE);
            fp("rug", mid + 1, y, 21, N, 3, FREE);
            if (lord) {
                fp("library_armchair", in(low, lw - 2), y, 19, fout, 0, STANDS);
                fp("tapestry", in(low, lw - 1), y + 1, 24, fout, fam.arms(), LEANS);
            } else {
                fp("bathtub", in(low, 1), y, 23, S, 0, STANDS);
                fp("bathtub", in(low, 1), y, 24, S, 1, STANDS);
                fp("screen", in(low, 2), y, 22, fin, 0, STANDS);
                fp("tapestry", in(low, lw - 1), y + 1, 24, fout, (fam.arms() + 2) & 3, LEANS);
            }
            fp("chandelier", mid, F2 - 1, 21, N, 0, HUNG);
        }

        void solar(boolean low, int lw) {
            int fin = inward(low), fout = outward(low), y = F1 + 1;
            pairU("nobles_harpsichord", in(low, low ? 2 : 3), y, 15, N);
            fp("library_stool", in(low, low ? 2 : 2), y, 14, S, 0, STANDS);
            fp("harp", in(low, 1), y, 17, fin, 0, STANDS);
            fp("music_stand", in(low, 4), y, 17, N, 0, STANDS);
            fp("music_stand", in(low, 5), y, 17, N, 0, STANDS);
            fp("spinning_wheel", in(low, lw - 1), y, 16, fout, 0, STANDS);
            fp("nobles_chair", in(low, lw - 2), y, 13, S, fam.arms(), STANDS);
            fp("tapestry", in(low, lw - 1), y + 1, 14, fout, (fam.arms() + 3) & 3, LEANS);
            fp("bank_portrait_b", in(low, 0), y + 2, 13, fin, fam.arms() & 1, LEANS);
            fp("chandelier", in(low, lw / 2), F2 - 1, 15, N, 0, HUNG);
        }

        // -------------------------------------------------------------------------------------- the kitchen wing

        void wing() {
            int u0 = fam.wingLeft() ? 0 : w - 6, u1 = u0 + 5;
            int ui0 = u0 + 1, ui1 = u1 - 1, inner = fam.wingLeft() ? u1 : u0, outer = fam.wingLeft() ? u0 : u1;
            int fin = fam.wingLeft() ? E : W, fout = fam.wingLeft() ? W : E;
            for (int u = u0; u <= u1; u++)
                for (int v = WV0; v <= WV1; v++) {
                    boolean edge = u == u0 || u == u1 || v == WV0 || v == WV1;
                    p(u, 0, v, edge ? NDR : c(FLAG, (u + v) % 3 == 0 ? 1 : 0));
                    for (int y = 1; y <= 9; y++) p(u, y, v, edge ? (y == 1 || y == 6 || y == 9 ? NDR : wall(y)) : y == 6 || y == 9 ? c(PLANK, 1) : AIR);
                }
            // the stair along the inner wall up to the servants' rooms, the hole over it
            int su = fam.wingLeft() ? ui1 : ui0;
            for (int i = 0; i < 6; i++) {
                int v = WV0 + 1 + i;
                p(su, 1 + i, v, c(WSTAIR, f(S), 0, 1));
                for (int y = 1; y < 1 + i; y++) p(su, y, v, c(PLANK, 1));
                if (i < 5) p(su, 6, v, AIR);
            }
            door(inner, 1, WV1 - 1, fin);
            p(inner, 3, WV1 - 1, wall(3));
            for (int v : new int[] {5, 8}) {
                for (int y = 2; y <= 3; y++) p(outer, y, v, glass(false, x(outer, v), y, z(outer, v)));
                for (int y = 7; y <= 8; y++) p(outer, y, v, glass(false, x(outer, v), y, z(outer, v)));
            }
            for (int y = 7; y <= 8; y++) p(inner, y, 6, glass(false, x(inner, 6), y, z(inner, 6)));
            for (int y = 2; y <= 3; y++) p(inner, y, 6, glass(false, x(inner, 6), y, z(inner, 6)));
            int mu = fam.wingLeft() ? u0 + 2 : u1 - 2;
            for (int y = 7; y <= 8; y++) p(mu, y, WV0, glass(true, x(mu, WV0), y, z(mu, WV0)));
            // the kitchen: the hearth with the spit and the pot on the outer wall, the oven, the work table, the larder, food hung
            int ku = fam.wingLeft() ? ui0 : ui1, k2 = fam.wingLeft() ? ui0 + 1 : ui1 - 1;
            fp("spit", ku, 1, 7, fin, 0, STANDS);
            fp("cooking_pot", ku, 1, 6, fin, 0, STANDS);
            fp("bread_oven", ku, 1, 9, fin, 0, STANDS);
            for (int v = 6; v <= 8; v++) p(outer, 4, v, BRICK);
            run("worktable", k2, 1, 5, 3, false, fin, STANDS);
            fp("larder", ku, 1, 4, fin, 0, STANDS);
            fp("hanging_food", k2, 5, 8, N, 0, HUNG);
            fp("keg", k2, 1, 10, fout, 0, STANDS);
            fp("lantern", k2 + (fam.wingLeft() ? 0 : 0), 5, 4, N, 0, HUNG);
            fp("lantern", k2, 5, 10, N, 0, HUNG);
            // the servants' rooms upstairs
            fp("cot", ku, 7, 4, S, 0, STANDS);
            fp("cot", ku, 7, 5, S, 1, STANDS);
            fp("cot", ku, 7, 7, S, 0, STANDS);
            fp("cot", ku, 7, 8, S, 1, STANDS);
            fp("washstand", ku, 7, 10, fin, 0, STANDS);
            fp("coffer", k2, 7, 4, S, 0, STANDS);
            stack("wardrobe", k2, 7, 10, N, 0, 1);
            fp("lantern", k2, 8, 6, N, 0, HUNG);
            fp("lantern", ku, 8, 9, N, 0, HUNG);
            hip(u0, WV0, u1, WV1, 10);
            for (int y = 1; y <= 14; y++) p(outer, y, 7, BRICK);
            p(outer, 15, 7, POT);
        }

        /** A hipped roof of the family's over local u0..u1, v0..v1, its eaves at y0, rising a cell a ring. */
        void hip(int u0, int v0, int u1, int v1, int y0) {
            int k = 0;
            for (; u0 + k <= u1 - k && v0 + k <= v1 - k; k++) {
                int au = u0 + k, bu = u1 - k, av = v0 + k, bv = v1 - k, y = y0 + k;
                for (int u = au; u <= bu; u++)
                    for (int v = av; v <= bv; v++) {
                        if (u != au && u != bu && v != av && v != bv) continue;
                        if (au == bu || av == bv) {
                            p(u, y, v, full(roof));
                            p(u, y + 1, v, slab(roof, false));
                            continue;
                        }
                        p(u, y, v, stair(roof, f(v == av ? S : v == bv ? N : u == au ? E : W), false));
                        if (k > 0) p(u, y - 1, v, full(roof));
                    }
            }
            int au = u0 + k - 1, bu = u1 - k + 1, av = v0 + k - 1, bv = v1 - k + 1;
            if (au < bu && av < bv && (bu - au == 1 || bv - av == 1))
                for (int u = au; u <= bu; u++) for (int v = av; v <= bv; v++) p(u, y0 + k, v, slab(roof, false));
        }

        // -------------------------------------------------------------------------------------- the gate and the screen

        void gate() {
            for (int u = 0; u < w; u++) p(u, 0, 0, c(FLAG, u % 3 == 0 ? 2 : 1));
            // the screen: a low plinth with an iron railing on it between slim piers, urns on the end piers
            for (int u = 0; u < w; u++) {
                if (Math.abs(u - c) <= 2) continue;
                boolean end = u == 0 || u == w - 1, pier = end || Math.abs(u - c) % 4 == 2;
                p(u, 0, GF, NDR);
                p(u, 1, GF, NDR);
                if (pier) {
                    fp("nobles_gate_pier", u, 2, GF, N, 1, STANDS);
                    fp("nobles_gate_pier", u, 3, GF, N, 2, FREE);
                } else fp("nobles_railing", u, 2, GF, N, 0, STANDS);
            }
            // the carriage gate: two tall slim piers on their plinths, the leaves swung open, the overthrow with the arms
            for (int u : new int[] {c - 2, c + 2}) {
                p(u, 0, GF, NDR);
                stack("nobles_gate_pier", u, 1, GF, N, 0, 1, 1, 2);
            }
            for (int u = c - 1; u <= c + 1; u++) p(u, 0, GF, c(FLAG, 2));
            fp("nobles_overthrow", c - 1, 3, GF, N, 0, FREE);
            fp("nobles_overthrow_arms", c, 3, GF, N, fam.arms(), FREE);
            fp("nobles_overthrow", c + 1, 3, GF, N, 1, FREE);
            fp("nobles_gate", c - 1, 1, GF + 1, E, 0, FREE);
            fp("nobles_gate", c - 1, 2, GF + 1, E, 1, FREE);
            fp("nobles_gate", c + 1, 1, GF + 1, W, 2, FREE);
            fp("nobles_gate", c + 1, 2, GF + 1, W, 3, FREE);
            for (int u : new int[] {c - 6, c + 6}) stack("lamp_post", u, 1, 0, N, 0, 1, 2); // lamps on the square before the screen
            // the forecourt's side wall opposite the wing
            int su = fam.wingLeft() ? w - 1 : 0;
            for (int v = GF + 1; v < HV0; v++) {
                for (int y = 1; y <= 3; y++) p(su, y, v, y == 1 ? NDR : wall(y));
                p(su, 4, v, c(NDSLAB, 0));
            }
            int wu = fam.wingLeft() ? 0 : w - 1;
            for (int v = GF + 1; v < WV0; v++) {
                for (int y = 1; y <= 3; y++) p(wu, y, v, y == 1 ? NDR : wall(y));
                p(wu, 4, v, c(NDSLAB, 0));
            }
        }

        // -------------------------------------------------------------------------------------- the forecourt

        void forecourt() {
            boolean wl = fam.wingLeft();
            int far = wl ? w - 2 : 1, near = wl ? 6 : w - 7, fin = wl ? W : E; // the side away from the wing, looking into the court
            // the court's flags, worn along the carriage way from the gate to the door
            for (int u = 0; u < w; u++)
                for (int v = GF + 1; v < HV0; v++)
                    if (at(u, 0, v) == -1) p(u, 0, v, c(FLAG, Math.abs(u - c) <= 1 ? 2 : h(x(u, v), z(u, v), 621) < 0.4 ? 1 : 0));
            // lamp posts either side of the portico, trellis and benches along the wall, topiary
            for (int u : new int[] {c - 4, c + 4}) stack("lamp_post", u, 1, HV0 - 2, N, 0, 1, 2);
            for (int v : new int[] {3, 6, 9}) fp("trellis", far, 1, v, fin, (v / 3 + fam.arms()) & 3, LEANS);
            run("garden_bench", far, 1, 4, 2, false, fin, STANDS);
            fp("nobles_topiary", far, 1, HV0 - 2, N, 0, STANDS);
            fp("nobles_topiary", far, 1, GF + 1, N, 0, STANDS);
            fp("nobles_topiary", wl ? near + 1 : near - 1, 1, GF + 1, N, 0, STANDS);
            // the court's middle: a statue of the house's founder on his plinth (or the waiting coach in Varne's)
            if (fam == VARNE) {
                fp("stables_carriage", c + 7, 1, 6, S, 0, STANDS);
                fp("stables_carriage", c + 7, 1, 7, S, 1, STANDS);
                fp("mounting_block", c + 6, 1, 9, W, 0, STANDS);
            } else {
                p(c, 0, 6, NDR);
                p(c, 1, 6, NDR);
                fp("statue", c, 2, 6, N, fam.arms() >= 2 ? 2 : 0, STANDS);
                fp("statue", c, 3, 6, N, fam.arms() >= 2 ? 3 : 1, FREE);
                for (int[] q : new int[][] {{c - 1, 5}, {c + 1, 5}, {c - 1, 7}, {c + 1, 7}}) fp("flower_bed", q[0], 1, q[1], N, (q[0] + q[1] + fam.arms()) & 3, STANDS);
            }
        }

        // -------------------------------------------------------------------------------------- the garden

        void garden() {
            // the ground: the terrace's flags, gravel walks, turf in the knots
            for (int u = 0; u < w; u++)
                for (int v = HV1 + 1; v <= BV; v++) {
                    boolean knot = v >= 29 && v <= 34 && (u >= 2 && u <= c - 5 || u >= c + 5 && u <= w - 3);
                    p(u, 0, v, v <= 27 ? c(FLAG, h(x(u, v), z(u, v), 622) < 0.4 ? 1 : 0) : knot ? GRASS : LGRAVEL);
                }
            // the walls round it, coped
            for (int v = HV1 + 1; v <= BV; v++)
                for (int u : new int[] {0, w - 1}) {
                    for (int y = 1; y <= 3; y++) p(u, y, v, y == 1 ? NDR : wall(y));
                    p(u, 4, v, c(NDSLAB, 0));
                }
            for (int u = 1; u < w - 1; u++) {
                for (int y = 1; y <= 3; y++) p(u, y, BV, y == 1 ? NDR : wall(y));
                p(u, 4, BV, c(NDSLAB, 0));
            }
            // the terrace: urns on its edge
            for (int u : new int[] {3, w - 4}) fp("urn", u, 1, 27, N, (u + fam.arms()) & 3, STANDS);
            // the knots: clipped box round two beds either side of the path, topiary at their corners and in their middles
            int k0 = 2, k1 = c - 5, k2 = c + 5, k3 = w - 3, kv0 = 29, kv1 = 34;
            knot(k0, kv0, k1, kv1);
            knot(k2, kv0, k3, kv1);
            // the fountain where the paths cross
            fp("fountain", c, 1, 29, N, 0, STANDS);
            fp("fountain", c, 2, 29, N, 1, FREE);
            for (int u = c - 1; u <= c + 1; u++)
                for (int v = 28; v <= 30; v++)
                    if (u != c || v != 29) p(u, 1, v, c(NDSLAB, 0));
            // benches either side of the fountain, a sundial or bird bath, lamp posts on the terrace
            fp("garden_bench", c - 3, 1, 29, E, 0, STANDS);
            fp("garden_bench", c + 3, 1, 29, W, 0, STANDS);
            fp(fam.arms() % 2 == 0 ? "sundial" : "bird_bath", c - 3, 1, 31, N, 0, STANDS);
            stack("lamp_post", c - 2, 1, 27, N, 0, 1, 2);
            stack("lamp_post", c + 2, 1, 27, N, 0, 1, 2);
            // the pergola along the side wall away from the stair tower's corner
            boolean pl = fam.wingLeft();
            int pu = pl ? 1 : w - 2;
            for (int v = 27; v <= 35; v++) fp("nobles_pergola", pu, 3, v, E, 1, FREE);
            for (int v : new int[] {27, 31, 35}) stack("nobles_pergola", pu, 1, v, N, 0, 0);
            if (fam.orangery()) orangery();
            else pavilion();
            if (fam.tower()) tower();
            fp("wheelbarrow", pl ? w - 2 : 1, 1, 35, N, 0, STANDS);
            if (fam.arms() % 2 == 1) fp("beehive", pl ? w - 2 : 1, 1, 33, N, 0, STANDS);
        }

        void knot(int u0, int v0, int u1, int v1) {
            for (int u = u0; u <= u1; u++)
                for (int v = v0; v <= v1; v++) {
                    boolean eu = u == u0 || u == u1, ev = v == v0 || v == v1;
                    if (eu && ev) fp("nobles_topiary", u, 1, v, N, 1, STANDS);
                    else if (ev) fp("nobles_hedge", u, 1, v, N, 0, STANDS);
                    else if (eu) fp("nobles_hedge", u, 1, v, E, 0, STANDS);
                }
            int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
            fp("nobles_topiary", mu, 1, mv, N, fam.arms() % 2 == 0 ? 3 : 2, STANDS);
            for (int u = u0 + 1; u < u1; u++) if (u != mu) fp("nobles_hedge", u, 1, mv, N, 0, STANDS);
            // the beds between the box: the family's flowers
            for (int u = u0 + 1; u < u1; u++)
                for (int v = v0 + 1; v < v1; v++)
                    if (v != mv) p(u, 1, v, c(FLOWER, FLOWERS[fam.arms()][Math.floorMod(u * 3 + v, 2)]));
        }

        /** The orangery against the back wall: dressed piers, tall leaded glass between them, the glazed door, a cornice and a balustraded flat roof; orange trees in their tubs inside. */
        void orangery() {
            int a = c - 4, b = c + 4, v0 = 32;
            for (int u = a; u <= b; u++)
                for (int v = v0; v < BV; v++) {
                    boolean edge = u == a || u == b || v == v0;
                    p(u, 0, v, c(FLAG, 0));
                    for (int y = 1; y <= 4; y++) {
                        boolean corner = (u == a || u == b) && (v == v0 || v == BV - 1);
                        p(u, y, v, !edge ? AIR : corner ? NDR : glass(v == v0, x(u, v), y, z(u, v)));
                    }
                    p(u, 5, v, c(NDSLAB, 1));
                }
            door(c, 1, v0, N);
            p(c, 3, v0, glass(true, x(c, v0), 3, z(c, v0)));
            for (int u = a; u <= b; u++) fp("nobles_railing", u, 6, v0, N, (u - a) % 4 == 0 ? 1 : 0, STANDS);
            for (int u = a + 1; u < b; u++) if (u != c) fp("nobles_orange_tub", u, 1, BV - 1, N, 0, STANDS);
            fp("nobles_orange_tub", a + 1, 1, v0 + 1, N, 0, STANDS);
            fp("nobles_orange_tub", b - 1, 1, v0 + 1, N, 0, STANDS);
            run("garden_bench", c - 1, 1, v0 + 2, 3, true, N, STANDS);
            fp("lantern", c, 4, v0 + 1, N, 0, HUNG);
            fp("lantern", c - 2, 4, BV - 1, N, 0, HUNG);
            fp("lantern", c + 2, 4, BV - 1, N, 0, HUNG);
        }

        /** A garden pavilion: four slim stone piers, a hipped roof and a cap over its middle, a bench and a table under it. */
        void pavilion() {
            int a = c - 2, b = c + 2, v0 = 31, v1 = 35;
            for (int u = a; u <= b; u++) for (int v = v0; v <= v1; v++) p(u, 0, v, c(MARBLE, (u + v) % 2 == 0 ? 0 : 2));
            for (int[] q : new int[][] {{a, v0}, {b, v0}, {a, v1}, {b, v1}}) stack("nobles_pergola", q[0], 1, q[1], N, 0, 0, 0);
            for (int u = a; u <= b; u++)
                for (int v = v0; v <= v1; v++) {
                    boolean edge = u == a || u == b || v == v0 || v == v1;
                    if (edge) {
                        int up = v == v0 ? S : v == v1 ? N : u == a ? E : W;
                        p(u, 4, v, (u == a || u == b) && (v == v0 || v == v1) ? NDR : c(NDR, 0));
                        p(u, 5, v, (u == a || u == b) && (v == v0 || v == v1) ? slab(roof, false) : stair(roof, f(up), false));
                    } else p(u, 5, v, full(roof));
                }
            fp(fam.turret() == 2 || fam.roof() == R_UMBER ? "nobles_cone_b" : "nobles_cone", c, 6, 33, N, 0, STANDS);
            fp(fam.turret() == 2 || fam.roof() == R_UMBER ? "nobles_cone_b" : "nobles_cone", c, 7, 33, N, 1, FREE);
            fp(fam.turret() == 2 || fam.roof() == R_UMBER ? "nobles_cone_b" : "nobles_cone", c, 8, 33, N, 2, FREE);
            run("garden_bench", c - 1, 1, v1, 3, true, N, STANDS);
            fp("side_table", c, 1, 33, N, 0, STANDS);
            fp("lantern", c, 4, 33, N, 0, HUNG);
        }

        /** The stair tower in the garden's corner by the house: three across, slit windows, up past the eaves to a slate cone. */
        void tower() {
            boolean low = fam.outerLow();
            int u0 = low ? 0 : w - 3;
            for (int u = u0; u <= u0 + 2; u++)
                for (int v = HV1 + 1; v <= HV1 + 3; v++) {
                    boolean edge = u == u0 || u == u0 + 2 || v == HV1 + 1 || v == HV1 + 3;
                    for (int y = 1; y <= 17; y++) p(u, y, v, !edge ? (y == 17 ? NDR : AIR) : y == 1 || y == 9 || y == 17 || y % 4 == 0 && (u == u0 || u == u0 + 2) && (v == HV1 + 1 || v == HV1 + 3) ? NDR : wall(y));
                }
            int mu = u0 + 1;
            for (int y : new int[] {4, 5, 11, 12}) p(mu, y, HV1 + 3, glass(true, x(mu, HV1 + 3), y, z(mu, HV1 + 3)));
            int su = low ? u0 : u0 + 2;
            for (int y : new int[] {7, 8, 14, 15}) p(su, y, HV1 + 2, glass(false, x(su, HV1 + 2), y, z(su, HV1 + 2)));
            fp("lantern", mu, 16, HV1 + 2, N, 0, HUNG);
            fp("lantern", mu, 8, HV1 + 2, N, 0, HUNG);
            for (int y = 9; y <= 9; y++) p(mu, 9, HV1 + 2, NDR);
            fp("nobles_cone", mu, 18, HV1 + 2, N, 0, STANDS);
            fp("nobles_cone", mu, 19, HV1 + 2, N, 1, FREE);
            fp("nobles_cone", mu, 20, HV1 + 2, N, 2, FREE);
        }

        // -------------------------------------------------------------------------------------- the roof

        /** The height of the roof's stair over local v (the front slope from the eaves at v 11, the back from v 26). */
        static int roofY(int v) {
            return v <= 18 ? EAVE + (v - (HV0 - 1)) : EAVE + (HV1 + 1 - v);
        }

        void roof() {
            boolean hipped = fam.gable() == G_HIP;
            if (hipped) hip(0, HV0 - 1, w - 1, HV1 + 1, EAVE);
            else for (int u = 0; u < w; u++)
                for (int v = HV0 - 1; v <= HV1 + 1; v++) {
                    int y = roofY(v);
                    p(u, y, v, stair(roof, f(v <= 18 ? S : N), false));
                    for (int yy = EAVE; yy < y; yy++) if (v >= HV0 && v <= HV1) p(u, yy, v, full(roof));
                    if (v == 18 || v == 19) p(u, y + 1, v, slab(roof, false));
                }
            // the attic stays empty: hollow under the roof
            if (!hipped) for (int u = 1; u < w - 1; u++) for (int v = HV0 + 1; v < HV1; v++) for (int y = EAVE; y < roofY(v); y++) p(u, y, v, AIR);
            // the cornice: dressed stone under the eaves front and back, modillions
            for (int u = 0; u < w; u++) {
                p(u, EAVE, HV0, NDR);
                p(u, EAVE, HV1, NDR);
                if (u % 2 == 0) {
                    p(u, F2, HV0 - 1, c(NDSTAIR, f(S), 1));
                    p(u, F2, HV1 + 1, c(NDSTAIR, f(N), 1));
                }
            }
            // the gables at either end
            if (!hipped) for (int u : new int[] {0, w - 1}) gable(u);
            // chimneys up the gables over the fireplaces (through the hips, a little in)
            for (int u : hipped ? new int[] {4, w - 5} : new int[] {0, w - 1})
                for (int v = 19; v <= 20; v++) {
                    for (int y = EAVE; y <= roofY(19) + 3; y++) p(u, y, v, fam.brick() ? BRICK : NDR);
                    p(u, roofY(19) + 4, v, POT);
                }
        }

        void gable(int u) {
            int g = fam.gable();
            for (int v = HV0; v <= HV1; v++) {
                int top = roofY(v);
                for (int y = EAVE; y <= top; y++) p(u, y, v, y == EAVE ? NDR : wall(y));
            }
            {
                for (int v = HV0; v <= HV1; v++) {
                    int top = roofY(v);
                    if (v == 18 || v == 19) p(u, top + 1, v, NDR);
                    else p(u, top + 1, v, c(NDSTAIR, f(v < 18 ? S : N), 0));
                }
                p(u, roofY(18) + 2, 18, NFINIAL);
                p(u, EAVE + 2, HV0 - 1, AIR);
                if (g == G_SCROLLED) // the shoulders' volutes and the raised crest
                    for (int v : new int[] {14, 23}) {
                        int top = roofY(v);
                        p(u, top + 1, v, NDR);
                        p(u, top + 2, v, c(NDSTAIR, f(v < 18 ? N : S), 0));
                    }
                if (g == G_SCROLLED) {
                    p(u, roofY(18) + 2, 18, NDR);
                    p(u, roofY(19) + 2, 19, NDR);
                    p(u, roofY(18) + 3, 18, NFINIAL);
                    p(u, roofY(17) + 2, 17, c(NDSTAIR, f(S), 0));
                    p(u, roofY(20) + 2, 20, c(NDSTAIR, f(N), 0));
                }
                p(u, EAVE, HV0 - 1, NDR);
                p(u, EAVE + 1, HV0 - 1, NFINIAL);
                p(u, EAVE, HV1 + 1, NDR);
                p(u, EAVE + 1, HV1 + 1, NFINIAL);
            }
        }

        // -------------------------------------------------------------------------------------- the frontispiece, dormers, turret, oriel, balcony

        void features() {
            frontispiece();
            int lw = c - 4;
            for (int u : new int[] {c - 6, c + 6}) if (!(fam.turret() > 0 && turretAt(u))) dormer(u);
            if (fam.turret() > 0) turret(!fam.wingLeft());
            if (fam.oriel()) oriel(fam.wingLeft() ? sideU(false, lw / 2) : sideU(true, lw / 2));
            portico();
            dress();
        }

        /** The string course at the upper floor and the cornice's slabs between the modillions, front and back, wherever nothing else stands out. */
        void dress() {
            for (int u = 0; u < w; u++)
                for (int v : new int[] {HV0 - 1, HV1 + 1}) {
                    if (at(u, F1, v) == -1) p(u, F1, v, c(NDSLAB, 1));
                    if (at(u, F2, v) == -1) p(u, F2, v, c(NDSLAB, 1));
                }
            for (int u : new int[] {c - 3, c + 3}) fp("market_wall_lantern", u, 4, HV0 - 1, N, 0, LEANS);
        }

        boolean turretAt(int u) {
            boolean low = !fam.wingLeft();
            return low ? u <= 3 : u >= w - 4;
        }

        /** A gable over the centre bay of the front: coped or stepped like the end gables, a window in it, its roof running back into the main roof. */
        void frontispiece() {
            for (int u = c - 3; u <= c + 3; u++) {
                int d = Math.abs(u - c), y = EAVE + (3 - d);
                for (int v = HV0 - 1; v <= HV1 && roofY(v) < y + 1; v++) {
                    for (int yy = roofY(v); yy < y; yy++) p(u, yy, v, full(roof));
                    p(u, y, v, d == 0 ? full(roof) : stair(roof, f(u < c ? E : W), false));
                    if (d == 0) p(u, y + 1, v, slab(roof, false));
                }
                if (d <= 2) for (int yy = EAVE; yy < y; yy++) p(u, yy, HV0, wall(yy));
            }
            p(c, EAVE + 4, HV0 - 1, NFINIAL);
            for (int d = 1; d <= 3; d++)
                for (int sgn = -1; sgn <= 1; sgn += 2) p(c + sgn * d, EAVE + 3 - d, HV0 - 1, c(NDSTAIR, f(sgn < 0 ? E : W), 0));
            p(c, EAVE + 3, HV0 - 1, NDR);
            p(c, EAVE + 1, HV0, glass(true, x(c, HV0), EAVE + 1, z(c, HV0)));
            p(c, EAVE + 2, HV0, glass(true, x(c, HV0), EAVE + 2, z(c, HV0)));
            p(c, EAVE, HV0, NDR);
        }

        /** A dormer on the front slope over local u: dressed cheeks, a leaded window, its own little roof. */
        void dormer(int u) {
            int y0 = roofY(HV0);
            for (int v = HV0 - 1; v <= HV0 + 2; v++)
                for (int uu = u - 1; uu <= u + 1; uu++)
                    for (int y = y0; y <= y0 + 3; y++) if (y > roofY(v) || v >= HV0) p(uu, y, v, y <= roofY(v) && v > HV0 ? full(roof) : AIR);
            for (int y = y0; y <= y0 + 1; y++) {
                p(u - 1, y, HV0, NDR);
                p(u + 1, y, HV0, NDR);
                p(u, y, HV0, glass(true, x(u, HV0), y, z(u, HV0)));
                for (int v = HV0 + 1; v <= HV0 + 2; v++) {
                    p(u - 1, y, v, wall(y));
                    p(u + 1, y, v, wall(y));
                }
            }
            p(u, y0 - 1, HV0, NDR);
            for (int v = HV0 - 1; v <= HV0 + 2; v++) {
                p(u - 1, y0 + 2, v, stair(roof, f(E), false));
                p(u, y0 + 2, v, full(roof));
                p(u + 1, y0 + 2, v, stair(roof, f(W), false));
                p(u, y0 + 3, v, slab(roof, false));
            }
            p(u, y0 + 4, HV0 - 1, NFINIAL);
        }

        /** The corner turret corbelled out over the court at the house's front corner, up past the eaves to its cone. */
        void turret(boolean low) {
            int u0 = low ? 0 : w - 3, v0 = HV0 - 2;
            int mu = u0 + 1, mv = v0 + 1;
            for (int u = u0; u <= u0 + 2; u++)
                for (int v = v0; v <= HV0; v++) {
                    for (int y = F1; y <= EAVE + 2; y++) {
                        boolean centre = u == mu && v == mv;
                        int code;
                        if (centre) code = y == F1 ? PARQ : y == EAVE + 2 ? NDR : AIR;
                        else if (y == F1 || y == EAVE || y == EAVE + 2) code = NDR;
                        else code = wall(y);
                        p(u, y, v, code);
                    }
                    if (v < HV0) {
                        p(u, F1 - 1, v, c(NDSTAIR, f(v == v0 ? N : u == u0 ? (low ? W : E) : low ? E : W), 1));
                        if (v == v0 + 1 && u == mu) p(u, F1 - 1, v, NDR);
                    }
                }
            p(mu, F1 - 2, v0 + 1, c(NDSTAIR, f(N), 1));
            for (int y = F1 + 1; y <= F1 + 2; y++) p(mu, y, HV0, AIR); // into the library
            for (int y = F1 + 1; y <= F1 + 3; y++) {
                p(mu, y, v0, glass(true, x(mu, v0), y, z(mu, v0)));
                p(low ? u0 : u0 + 2, y, mv, glass(false, x(low ? u0 : u0 + 2, mv), y, z(low ? u0 : u0 + 2, mv)));
            }
            fp("lantern", mu, EAVE + 1, mv, N, 0, HUNG);
            // the roof cleared round the cap
            for (int u = u0; u <= u0 + 2; u++) for (int v = v0; v <= HV0 + 1; v++) for (int y = EAVE + 3; y <= EAVE + 6; y++) if (at(u, y, v) != -1 && y >= roofY(v)) p(u, y, v, v <= HV0 ? AIR : at(u, y, v));
            String cap = fam.turret() == 2 ? "nobles_cone_b" : "nobles_cone";
            fp(cap, mu, EAVE + 3, mv, N, 0, STANDS);
            fp(cap, mu, EAVE + 4, mv, N, 1, FREE);
            fp(cap, mu, EAVE + 5, mv, N, 2, FREE);
            fp("chair", mu, F1 + 1, mv, S, 0, STANDS);
        }

        /** An oriel on the upper floor's front over local u: three lights of leaded glass on corbels, capped with a slab and a finial. */
        void oriel(int u) {
            int v = HV0 - 1;
            for (int uu = u - 2; uu <= u + 2; uu++) {
                boolean side = uu == u - 2 || uu == u + 2;
                p(uu, F1, v, NDR);
                p(uu, F1 - 1, v, side ? c(NDSTAIR, f(N), 1) : CapitalCraftsShape.c(CORBEL, f(N)));
                for (int y = F1 + 1; y <= F1 + 3; y++) {
                    p(uu, y, v, side ? NDR : glass(true, x(uu, v), y, z(uu, v)));
                    if (!side) p(uu, y, HV0, AIR);
                }
                p(uu, F1 + 4, v, NDR);
                p(uu, F1 + 5, v, side ? c(NDSLAB, 0) : c(NDSTAIR, f(S), 0));
                if (!side) p(uu, F1, HV0, PARQ);
            }
            p(u, F1 - 2, v, c(NDSTAIR, f(N), 1));
            p(u, F1 + 5, v, NDR);
            p(u, F1 + 6, v, NFINIAL);
        }

        /**
         * The portico before the front door: a platform with steps, two columns carrying an entablature, and over it the
         * balcony with its iron railing before the upper floor's middle window.
         */
        void portico() {
            int v0 = HV0 - 2;
            for (int u = c - 2; u <= c + 2; u++) {
                for (int v = v0; v < HV0; v++) {
                    p(u, 1, v, NDR);
                    for (int y = 2; y <= 5; y++) if (at(u, y, v) != -1 && at(u, y, v) != FURN) p(u, y, v, AIR);
                    p(u, 6, v, NDR);
                    p(u, F1, v, c(NDSLAB, 1));
                }
                if (Math.abs(u - c) <= 1) p(u, 1, v0 - 1, c(NDSTAIR, f(S), 0));
            }
            for (int u : new int[] {c - 2, c + 2}) {
                p(u, 2, v0, c(COLUMN, 0));
                p(u, 3, v0, c(COLUMN, 1));
                p(u, 4, v0, c(COLUMN, 1));
                p(u, 5, v0, c(COLUMN, 2));
            }
            for (int u = c - 2; u <= c + 2; u++) fp("nobles_railing", u, F1 + 1, v0, N, Math.abs(u - c) == 2 ? 1 : 0, STANDS);
            for (int u : new int[] {c - 2, c + 2}) fp("nobles_railing", u, F1 + 1, v0 + 1, E, 0, STANDS);
        }

        // -------------------------------------------------------------------------------------- lights

        /** Sconces round every room's walls, a cell above the heads, wherever a wall stands with room before it. */
        void lights() {
            for (Room r : localRooms()) {
                int y = r.y() + 3;
                for (int u = r.x0(); u <= r.x1(); u++)
                    for (int v = r.z0(); v <= r.z1(); v++) {
                        if (r.y() < 0) continue;
                        if (Math.floorMod(u + v, 3) != 0) continue;
                        for (int fdir = 0; fdir < 4; fdir++) {
                            int[] d = DIR[fdir];
                            int bu = u + d[0], bv = v + d[1];
                            if (bu >= r.x0() && bu <= r.x1() && bv >= r.z0() && bv <= r.z1()) continue;
                            int back = at(bu, y, bv);
                            if (at(u, y, v) != AIR || !(back == NASH || back == LBRICK || back == PANEL || back == NDR)) continue;
                            fp("bank_sconce", u, y, v, (fdir + 2) & 3, 0, LEANS);
                            break;
                        }
                    }
            }
        }

        /** The rooms in local cells (x for u, z for v), y the floor block's height. */
        List<Room> localRooms() {
            List<Room> l = new ArrayList<>();
            boolean salonLow = !fam.wingLeft();
            int lw = c - 4;
            int[] lo = {1, lw}, hi = {w - 1 - lw, w - 2};
            int[] sal = salonLow ? lo : hi, din = salonLow ? hi : lo;
            l.add(new Room("stair hall", c - 2, HV0 + 1, c + 2, HV1 - 1, F0));
            l.add(new Room("salon", sal[0], HV0 + 1, sal[1], HV1 - 1, F0));
            l.add(new Room("dining hall", din[0], HV0 + 1, din[1], HV1 - 1, F0));
            l.add(new Room("landing", c - 2, 22, c + 2, HV1 - 1, F1));
            l.add(new Room("library", sal[0], HV0 + 1, sal[1], 17, F1));
            l.add(new Room("lord's bedchamber", sal[0], 19, sal[1], HV1 - 1, F1));
            l.add(new Room(fam.arms() % 2 == 0 ? "music room" : "lady's solar", din[0], HV0 + 1, din[1], 17, F1));
            l.add(new Room("lady's bedchamber", din[0], 19, din[1], HV1 - 1, F1));
            int u0 = fam.wingLeft() ? 1 : w - 5;
            l.add(new Room("kitchen", u0, WV0 + 1, u0 + 3, WV1 - 1, 0));
            l.add(new Room("servants' rooms", u0, WV0 + 1, u0 + 3, WV1 - 1, 6));
            if (fam.orangery()) l.add(new Room("orangery", c - 3, 33, c + 3, BV - 1, 0));
            return l;
        }
    }

    // ------------------------------------------------------------------------------------------------ rooms, for the tests

    /** A room: its name, its plan box (local in {@link M#localRooms}) and the floor it stands on (y of the floor block). */
    record Room(String name, int x0, int z0, int x1, int z1, int y) {}

    static List<Room> rooms() {
        List<Room> l = new ArrayList<>();
        for (Family fam : FAMILIES) {
            M m = new M(new CapitalCraftsShape((x, y, z, code) -> {}), fam);
            for (Room r : m.localRooms()) {
                int ax = fam.x(r.x0(), r.z0()), bx = fam.x(r.x1(), r.z1()), az = fam.z(r.x0(), r.z0()), bz = fam.z(r.x1(), r.z1());
                l.add(new Room(fam.name() + " " + r.name(), Math.min(ax, bx), Math.min(az, bz), Math.max(ax, bx), Math.max(az, bz), r.y()));
            }
        }
        return l;
    }
}
