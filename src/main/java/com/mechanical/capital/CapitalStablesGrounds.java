package com.mechanical.capital;

import static com.mechanical.capital.CapitalBarracksShape.GRASS;
import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalPrisonShape.run;
import static com.mechanical.capital.CapitalPrisonShape.stack;
import static com.mechanical.capital.CapitalStablesShape.*;

import java.util.List;

/**
 * What lies round the stables' buildings (docs/capital-plan.md, "Stables: bygget"), pure geometry like
 * {@link CapitalStablesShape}: the ground (flags at the street arch, the cobbled court worn along the carriage way, the
 * trodden west court, the yards on the street either side of the tower, the paddock's earth with its worn lunging ring, the
 * horse market's trodden ground and straw, turf along the fences and the plot's edge); and what stands in them: the pump
 * and troughs, the hay cart under the hoist, the dovecote, the midden in its pen, grooms' kit; on the street the hitching
 * rail, the trough and the mounting block; the shoeing shed against the tower; the paddock's rails and the ring's post; the
 * market's pens, the dealer's stand, benches, a tree; lamps everywhere.
 */
final class CapitalStablesGrounds {
    private CapitalStablesGrounds() {}

    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1;
    }

    static List<Piece> pieces() {
        return List.of(new Piece("stables ground", X0, Z0, X1, Z1, CapitalStablesGrounds::paving));
    }

    static List<Piece> outside() {
        return List.of(new Piece("stables court", X0, Z0, X1, Z1, CapitalStablesGrounds::court), new Piece("stables yards", -501, Z0, X1, 181, CapitalStablesGrounds::yards),
                new Piece("stables paddock", X0, 180, X1, Z1, CapitalStablesGrounds::paddock));
    }

    /** The court between the ranges and the west court (x), the paddock's north fence and the market's west fence. */
    static final int KX0 = -529, KX1 = -500, KZ0 = 161, KZ1 = 171, WX0 = -538, FZ = 182, MX = -516;
    /** The lunging ring's middle and radius. */
    static final double RX = -529, RZ = 187.5, RR = 4.2;

    static double ring(int x, int z) {
        return Math.hypot(x - RX, z - RZ);
    }

    /** The ground at (x, z). */
    static int ground(int x, int z) {
        double n = h(x, z, 501), m = CapitalBarracksGrounds.noise(x, z, 4, 502), g = CapitalBarracksGrounds.noise(x, z, 5, 503);
        if (x >= TX1 + 1 && z >= PZ0 - 2 && z <= PZ1 + 2) return c(FLAG, z >= PZ0 && z <= PZ1 || n < 0.5 ? 2 : 1); // the street's threshold before the arch
        if (x >= KX0 && x <= KX1 && z >= KZ0 && z <= KZ1) { // the court: cobbles, worn along the carriage way, flags at the doors
            if (z == KZ0 && (x == -505 || x == -517 || x == -518 || x == -529) || z == KZ1 && (x == -512 || x >= -506 && x <= -503)) return c(FLAG, 2);
            boolean way = z >= PZ0 && z <= PZ1 || x <= -516 && z >= PZ1;
            return c(COBBLE, way ? 2 : n < 0.3 ? 0 : 1);
        }
        boolean fringe = x <= X0 + 1 || z == Z0 || z == Z1 || x == X1 && (z < TZ0 || z > TZ1);
        if (z <= 159 && x >= -500) { // the yard north of the tower, on the street
            if (fringe || x <= -499 && z <= 152) return n < 0.35 ? COARSE : GRASS;
            if (x >= -490) return c(COBBLE, n < 0.4 ? 1 : 2);
            return g > 0.62 ? GRASS : m < 0.3 ? COARSE : TROD;
        }
        if (z >= 171 && z <= 181 && x >= -499) { // the shoeing yard south of the tower
            if (z <= 174 && x >= TX0 + 1 && x <= TX1 - 1) return c(FLAG, n < 0.5 ? 1 : 0);
            if (fringe || z == 181 && x < -492) return n < 0.35 ? COARSE : GRASS;
            return x >= -491 || z <= 176 ? c(COBBLE, n < 0.5 ? 1 : 2) : n < 0.3 ? COARSE : TROD;
        }
        if (x >= WX0 && x < KX0 && z >= KZ0 && z < FZ) { // the west court: trodden, cobbles fraying out of the court
            if (x >= KX0 - 2 && z <= KZ1 && n < 0.7) return c(COBBLE, 0);
            if (x == WX0 || fringe) return n < 0.4 ? COARSE : GRASS;
            if (z >= 178 && x >= -534 && x <= -528) return c(FLAG, 1); // the gate into the paddock
            return m < 0.25 ? COARSE : g > 0.7 ? GRASS : TROD;
        }
        if (z >= FZ) { // the paddock and the horse market
            if (fringe) return n < 0.3 ? COARSE : GRASS;
            if (x <= MX) {
                double r = ring(x, z);
                if (Math.abs(r - RR) < 0.85 || Math.abs(r - RR) < 1.25 && n > 0.45) return n < 0.08 ? COARSE : TROD;
                if (r < RR) return g > 0.3 || n < 0.6 ? GRASS : COARSE;
                if (z == FZ || z == Z1 - 1 || x == X0 + 2 || x == MX) return n < 0.3 ? COARSE : GRASS;
                return g > 0.5 ? GRASS : m < 0.3 ? COARSE : TROD;
            }
            if (x == MX + 1 || z == FZ && n < 0.5) return n < 0.3 ? COARSE : GRASS;
            if (x >= -491 && z <= 191) return c(COBBLE, n < 0.5 ? 0 : 1); // the hitching line by the street
            if (m < 0.2 && n < 0.5) return MUD;
            return g > 0.78 ? GRASS : m < 0.32 ? COARSE : TROD;
        }
        return n < 0.35 ? COARSE : g > 0.4 ? GRASS : TROD; // behind the ranges, the verges
    }

    private static void paving(CapitalCraftsShape s) {
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) s.put(x, 0, z, ground(x, z));
    }

    /** A street lamp, four cells high. */
    static void lamp(CapitalCraftsShape s, int x, int z) {
        stack(s, "street_lamp_post", x, 1, z, N, 0, 1, 1, 2);
    }

    /** Straw strewn on the ground at (x, z), one of three lies. */
    static void straw(CapitalCraftsShape s, int x, int z) {
        s.set("prison_straw", x, 1, z, N, Math.floorMod(x * 7 + z * 3, 3), FREE);
    }

    /**
     * A timber fence round (x0, z0)..(x1, z1) (the castle's paddock way): rails, corner posts, a hung gate at each (gx, gz)
     * given, open where {@code gap} says.
     */
    static void fence(CapitalCraftsShape s, int x0, int z0, int x1, int z1, int[][] gates, java.util.function.BiPredicate<Integer, Integer> gap) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean ew = z == z0 || z == z1, ns = x == x0 || x == x1;
                if (!ew && !ns || gap.test(x, z)) continue;
                boolean gate = false;
                for (int[] g : gates) gate |= g[0] == x && g[1] == z;
                if (gate) s.set("rail_corner", x, 1, z, ns ? E : N, 1, STANDS);
                else if (ew && ns) s.set("rail_corner", x, 1, z, x == x0 ? (z == z0 ? W : S) : z == z0 ? N : E, 0, STANDS);
                else s.set("rail", x, 1, z, ns ? E : N, 2, STANDS);
            }
    }

    /**
     * The court: the pump and its troughs at the stable range's west end, the hay cart under the hoist, the dovecote on its
     * post, the mounting block by the inner arch, grooms' kit, a barrow; lamps. The west court: the midden in its pen with a
     * low wall behind it, a woodpile, a hay stook, the gate to the paddock.
     */
    private static void court(CapitalCraftsShape s) {
        for (int[] l : new int[][] {{-502, 169}, {-514, 162}, {-526, 169}, {-536, 172}, {-531, 179}}) lamp(s, l[0], l[1]);
        s.set("street_pump", -527, 1, KZ0 + 1, S, 0, STANDS);
        run(s, "street_trough", -526, 1, KZ0 + 1, 2, true, S, STANDS);
        s.set("market_cart", -523, 1, KZ0 + 1, W, 2, STANDS); // the hay cart under the hoist, its shafts down
        s.set("market_cart", -522, 1, KZ0 + 1, W, 3, STANDS);
        s.set("hay", -524, 1, KZ0, S, 1, STANDS);
        stack(s, "dovecote", -512, 1, 168, S, 0, 1);
        s.set("mounting_block", -501, 1, 168, W, 0, STANDS);
        s.set("stables_grooming", -516, 1, 168, N, 0, STANDS);
        s.set("stables_grooming", -508, 1, 169, N, 0, STANDS);
        s.set("street_hitching_post", -520, 1, 170, N, 1, STANDS);
        s.set("street_hitching_post", -519, 1, 170, N, 3, STANDS);
        s.set("wheelbarrow", -530, 1, 165, E, 0, STANDS);
        // the midden in its pen at the north-west corner, a low wall behind and beside it
        CapitalInnGrounds.wall(s, WX0, 161, WX0, 165);
        for (int x = -537; x <= -534; x++) s.set("stables_manure", x, 1, 162, S, x == -536 ? 0 : 1, STANDS);
        for (int z = 167; z <= 170; z++) s.set("street_woodpile", -537, 1, z, E, z - 167, STANDS);
        s.set("hay", -536, 1, 175, N, 3, STANDS);
        s.set("street_barrels", -537, 1, 177, E, 0, STANDS);
        straw(s, -533, 168);
        straw(s, -531, 173);
    }

    /**
     * The yards on the street: north of the tower the hitching rail along the street, the trough, the mounting block, a
     * bench against the stable range's gable and a linden; south of it the shoeing shed, a clean lean-to of tiles against the
     * tower on oak posts with a fascia beam, the stocks under it, the farrier's board on the tower's wall, the tub and a
     * second anvil, a grindstone; lamps.
     */
    private static void yards(CapitalCraftsShape s) {
        run(s, "street_hitching_post", X1 - 1, 1, 151, 4, false, E, STANDS);
        run(s, "street_trough", X1 - 1, 1, 156, 2, false, E, STANDS);
        s.set("mounting_block", -489, 1, 158, E, 0, STANDS);
        run(s, "street_bench", -500, 1, 153, 2, false, E, STANDS);
        s.set("market_wall_lantern", -500, 3, 156, E, 0, LEANS); // on the stable range's gable
        s.set("market_wall_lantern", -499, 3, 177, E, 0, LEANS); // on the coach range's
        CapitalInnGrounds.tree(s, -494, 154, 0, 4, 3.0, 23);
        lamp(s, X1, 157); // clear of the walk round the tower to the arch guard
        lamp(s, X1, 172);
        lamp(s, -497, 151);
        // the shoeing shed against the tower's south wall
        int x0 = TX0 + 1, x1 = TX1 - 1;
        for (int x = x0; x <= x1; x++) {
            s.put(x, 3, 175, c(BEAM, 1));
            for (int k = 0; k <= 4; k++) s.put(x, 4 + k, 175 - k, c(TSTAIR, UMBER, N, 0));
        }
        for (int x : new int[] {x0, -492, x1}) for (int y = 1; y <= 2; y++) s.put(x, y, 175, c(BEAM, 0));
        s.set("stables_shoeing_stocks", -495, 1, 173, N, 0, STANDS);
        s.set("stables_shoeing_stocks", -494, 1, 173, N, 1, STANDS);
        s.set("stables_horseshoe_board", -490, 2, 171, S, 0, LEANS);
        s.set("craft_tool_rack", -496, 2, 171, S, 0, LEANS);
        s.set("craft_anvil", -490, 1, 173, W, 0, STANDS);
        s.set("craft_quench_tub", -489, 1, 172, N, 0, STANDS);
        s.set("market_lantern", -493, 5, 173, N, 1, HUNG);
        s.set("market_lantern", -489, 5, 173, N, 1, HUNG);
        s.set("craft_grindstone", -497, 1, 178, E, 0, STANDS);
        s.set("street_barrels", -499, 1, 180, E, 0, STANDS);
        s.set("stables_grooming", -492, 1, 177, N, 0, STANDS);
    }

    /**
     * The paddock and the horse market: the paddock's rails with a gate from the west court and one to the market, the
     * lunging ring worn round its post, a hay stook, a trough, an old chestnut in the corner; the market's two pens with
     * straw and hay, the dealer's stand under its awning with saddles laid out, benches for the buyers, the hitching rail
     * and a mounting block by the street, lamps.
     */
    private static void paddock(CapitalCraftsShape s) {
        // the paddock: rails, its gates, the ring's post, a stook, a trough, the chestnut
        fence(s, X0 + 2, FZ, MX, Z1 - 1, new int[][] {{-531, FZ}, {MX, 188}}, (x, z) -> false);
        stack(s, "melee_ring_post", (int) RX, 1, 187, N, 2);
        s.set("hay", -521, 1, 191, N, 3, STANDS);
        run(s, "trough", -538, 1, 184, 2, true, S, STANDS);
        CapitalInnGrounds.tree(s, -537, 190, 2, 4, 2.6, 41);
        lamp(s, -524, FZ + 1);
        lamp(s, -519, 191);
        straw(s, -527, 191);
        // the horse market: two pens of rails with straw, hay and a trough in each
        for (int[] p : new int[][] {{-513, 186, -507, 192}, {-497, 186, -491, 192}}) {
            int gx = (p[0] + p[2]) / 2;
            fence(s, p[0], p[1], p[2], p[3], new int[][] {{gx, p[1]}}, (x, z) -> false);
            run(s, "trough", p[0] + 1, 1, p[3] - 1, 2, true, N, STANDS);
            s.set("hay", p[2] - 1, 1, p[3] - 1, N, 0, STANDS);
            straw(s, gx, p[1] + 2);
            straw(s, gx + 1, p[1] + 4);
            straw(s, p[0] + 1, p[1] + 2);
        }
        // the dealer's stand: posts, its striped awning, the counter of saddles and tack, the slate of prices, a stool
        for (int x : new int[] {-505, -500}) stack(s, "arena_booth_post", x, 1, 184, N, 0, 1, 2);
        run(s, "arena_booth_roof", -505, 4, 184, 6, true, S, FREE);
        run(s, "eastmarket_stall_leather", -504, 1, 184, 4, true, S, STANDS);
        s.set("inn_slate", -500, 2, 185, S, 0, LEANS);
        s.set("stables_saddle_horse", -502, 1, 186, S, 0, STANDS);
        s.set("market_stool", -501, 1, 183, S, 0, STANDS);
        // benches for the buyers, the hitching rail and the block by the street, straw about
        run(s, "street_bench", -510, 1, 183, 2, true, S, STANDS);
        run(s, "street_hitching_post", X1 - 1, 1, 184, 5, false, E, STANDS);
        s.set("mounting_block", -489, 1, 191, E, 0, STANDS);
        run(s, "street_trough", -494, 1, 183, 2, true, S, STANDS);
        for (int[] q : new int[][] {{-499, 189}, {-503, 191}, {-488, 189}, {-514, 184}}) straw(s, q[0], q[1]);
        lamp(s, -506, 188);
        lamp(s, -498, 183);
        lamp(s, -489, 186);
        lamp(s, -515, 192);
    }
}
