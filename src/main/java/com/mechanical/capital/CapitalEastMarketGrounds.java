package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalEastMarketShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * What lies round the East Craft Market's buildings (docs/capital-plan.md, "East Craft Market: bygget"), pure geometry
 * like {@link CapitalEastMarketShape}: the cobbled place with its mossy rim, trodden lanes from every street mouth to the
 * market roof, booths two and two under awnings, the well place on the west, the wagon yard on the north-east, the goods
 * landed on the south-east, trees in sett pits and lamps.
 */
final class CapitalEastMarketGrounds {
    /** The square of the plan (its cells, kind "square"): per row from Z0, the first and last x. */
    static final int SZ0 = -96;
    private static final int[] ROWS = {332, 338, 325, 347, 321, 351, 316, 353, 313, 355, 309, 357, 307, 359, 304, 361, 302, 363, 299, 365, 297, 366, 295, 368, 294, 369,
            292, 371, 291, 372, 290, 373, 288, 375, 287, 376, 287, 377, 286, 378, 285, 379, 284, 380, 284, 381, 283, 382, 283, 383, 282, 384, 282, 385, 282, 386, 282, 387, 281,
            387, 281, 388, 281, 388, 281, 389, 281, 389, 281, 390, 280, 390, 280, 391, 280, 391, 280, 391, 280, 391, 281, 391, 281, 391, 281, 391, 281, 391, 281, 391, 281, 391,
            281, 391, 281, 391, 281, 391, 281, 391, 281, 390, 282, 390, 282, 390, 282, 390, 282, 389, 283, 389, 283, 389, 283, 388, 283, 388, 284, 387, 284, 387, 284, 386, 285,
            386, 285, 385, 286, 385, 286, 384, 287, 383, 287, 383, 288, 382, 288, 382, 289, 381, 289, 380, 290, 379, 290, 379, 291, 378, 292, 377, 293, 376, 294, 375, 296, 374,
            297, 373, 299, 372, 300, 371, 303, 369, 305, 368, 309, 366, 312, 365, 318, 362, 323, 358, 328, 352};
    /** The plot over all, and the two workshops' grounds taken from the houses south of the square. */
    static final int X0 = 280, X1 = 391, Z0 = SZ0, Z1 = -3;
    static final int[][] YARDS = {{316, -16, 328, -3}, {342, -16, 354, -3}};
    /** The lanes: from each street mouth in to the market (x0, z0, x1, z1), the cross route along the roof's south side. */
    static final int[][] LANES = {{336, -97, 336, -63}, {336, -3, 336, -44}, {280, -42, 391, -42}, {293, -84, 309, -63}, {371, -84, 366, -70}, {378, -78, 366, -70},
            {366, -70, 364, -63}, {377, -20, 366, -41}, {295, -18, 305, -22}, {305, -22, 306, -41}};
    /** The well on the west place, the trees (x, z, wood: 0 linden, 1 chestnut). */
    static final int WELL_X = 293, WELL_Z = -53;
    static final int[][] TREES = {{322, -90, 0}, {350, -90, 1}, {288, -64, 0}, {288, -45, 1}, {295, -37, 0}, {380, -37, 1}, {311, -21, 0}, {363, -21, 1}, {301, -82, 1}};
    static final int LINDEN = 0, CHESTNUT = 1;

    private CapitalEastMarketGrounds() {}

    static boolean square(int x, int z) {
        int i = z - SZ0;
        return i >= 0 && i < ROWS.length / 2 && x >= ROWS[2 * i] && x <= ROWS[2 * i + 1];
    }

    static boolean plot(int x, int z) {
        if (square(x, z)) return true;
        for (int[] y : YARDS) if (x >= y[0] && x <= y[2] && z >= y[1] && z <= y[3]) return true;
        return false;
    }

    /** How far (x, z) lies from the plot's edge, up to 4. */
    static int edge(int x, int z) {
        for (int r = 0; r < 4; r++)
            for (int d = -r; d <= r; d++)
                if (!plot(x + d, z - r) || !plot(x + d, z + r) || !plot(x - r, z + d) || !plot(x + r, z + d)) return r;
        return 4;
    }

    /** How far (x, z) lies from the nearest lane's line. */
    static double lane(int x, int z) {
        double best = 99;
        for (int[] l : LANES) {
            double dx = l[2] - l[0], dz = l[3] - l[1], t = Math.max(0, Math.min(1, ((x - l[0]) * dx + (z - l[1]) * dz) / (dx * dx + dz * dz)));
            best = Math.min(best, Math.hypot(x - l[0] - dx * t, z - l[1] - dz * t));
        }
        return best;
    }

    static boolean underRoof(int x, int z) {
        return x >= RX0 && x <= RX1 && z >= ROOF_N && z <= ROOF_S;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("eastmarket paving", X0, Z0, X1, Z1, CapitalEastMarketGrounds::paving));
        l.add(new Piece("eastmarket booths", X0, Z0, X1, -30, CapitalEastMarketGrounds::booths));
        l.add(new Piece("eastmarket well place", X0, -80, RX0 - 1, -30, CapitalEastMarketGrounds::west));
        l.add(new Piece("eastmarket wagon yard", 356, -86, X1, -58, CapitalEastMarketGrounds::wagons));
        l.add(new Piece("eastmarket south", X0, -41, X1, Z1, CapitalEastMarketGrounds::south));
        l.add(new Piece("eastmarket trees", X0, Z0, X1, Z1, CapitalEastMarketGrounds::trees));
        return l;
    }

    // ------------------------------------------------------------------------------------------------ the ground

    /** The ground at (x, z): every edge broken by a little noise, so no line runs straight but the roof's and the walk's. */
    static int pave(int x, int z) {
        double n = h(x, z, 61), m = h(x, z, 67), ln = lane(x, z);
        if (underRoof(x, z)) return c(FLAG, Math.abs(z - HZC) <= 2 || x < HX0 || x > HX1 ? 2 : 1);
        for (int[] t : TREES) {
            int d = Math.max(Math.abs(x - t[0]), Math.abs(z - t[1]));
            if (d <= 1) return SETT; // the pit's ring of setts
        }
        double wd = Math.hypot(x - WELL_X, z - WELL_Z);
        if (wd <= 2.4 || wd <= 3.4 && n < 0.45) return c(FLAG, wd < 1.5 ? 1 : 0);
        if (x >= WALK_X0 - 1 && x <= WALK_X1 + 1 && Math.abs(z - WALK_Z) <= 1) return m < 0.12 ? COARSE : TROD; // the rope walk's track
        if (x >= WALK_X0 && x <= WALK_X1 && Math.abs(z - WALK_Z) == 2 && n < 0.4) return n < 0.15 ? COARSE : TROD;
        if (ln <= 1.1 + (n - 0.5) * 1.2) return m < 0.14 ? MUD : m > 0.9 ? COARSE : TROD; // a lane, its edge ragged
        if (ln <= 2.4 && n < 0.3) return m < 0.5 ? COARSE : TROD; // where it frays into the cobbles
        if (edge(x, z) == 0) return c(COBBLE, 0); // the mossy rim along the houses
        return c(COBBLE, ln < 3.5 ? 2 : 1);
    }

    private static void paving(CapitalCraftsShape s) {
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) if (plot(x, z)) s.put(x, 0, z, pave(x, z));
    }

    // ------------------------------------------------------------------------------------------------ helpers

    static void lamp(CapitalCraftsShape s, int x, int z) {
        s.set("street_lamp_post", x, 1, z, N, 0, STANDS);
        s.set("street_lamp_post", x, 2, z, N, 1, FREE);
        s.set("street_lamp_post", x, 3, z, N, 1, FREE);
        s.set("street_lamp_post", x, 4, z, N, 2, FREE);
    }

    static void tall(CapitalCraftsShape s, String what, int x, int y, int z, int facing, int hold) {
        s.set(what, x, y, z, facing, 0, hold);
        s.set(what, x, y + 1, z, facing, 1, hold == LEANS ? LEANS : FREE);
    }

    /** A wagon of three cells, its pole in (x, z) looking {@code facing}, its bed and back wheels behind. */
    static void wagon(CapitalCraftsShape s, int x, int z, int facing) {
        for (int i = 0; i < 3; i++) s.set("market_wagon", x - DIR[facing][0] * i, 1, z - DIR[facing][1] * i, facing, i, STANDS);
    }

    /** A cart of two cells, its shafts in (x, z) looking {@code facing} and its bed behind; load 0 crates and greens, 1 sacks and barrels. */
    static void cart(CapitalCraftsShape s, int x, int z, int facing, int load) {
        s.set("market_cart", x, 1, z, facing, 2 * load, STANDS);
        s.set("market_cart", x - DIR[facing][0], 1, z - DIR[facing][1], facing, 2 * load + 1, STANDS);
    }

    private static final String[] WARES = {"cloth", "pots", "cloth", "produce"}, CLOTHS = {"madder", "ochre", "moss"}, GOODS = {"street_barrels", "street_crates", "street_sacks", "eastmarket_bales"};

    /** A booth three cells wide from (x, z) toward +x, its front looking {@code facing}: the table with its wares, the awning over it with its lantern. */
    static void booth(CapitalCraftsShape s, int x, int z, int facing, int n) {
        CapitalEastMarketShape.run(s, "square_stall_" + WARES[n % 4], x, 1, z, 3, facing, STANDS, false);
        String cloth = CLOTHS[(n + n / 3) % 3];
        boolean lowFirst = facing == N || facing == E;
        s.set("square_awning_" + cloth, x, 2, z, facing, lowFirst ? 1 : 3, STANDS);
        s.set("square_awning_lantern_" + cloth, x + 1, 2, z, facing, 0, STANDS);
        s.set("square_awning_" + cloth, x + 2, 2, z, facing, lowFirst ? 3 : 1, STANDS);
    }

    /** Whether a booth from (x, z) with its seller's row behind it keeps off the lanes, the plot's rim and the roof's eaves. */
    static boolean boothFits(int x, int z, int facing) {
        int back = facing == N ? 1 : -1;
        for (int bx = x - 1; bx <= x + 3; bx++)
            for (int bz = Math.min(z - back, z + back); bz <= Math.max(z - back, z + back); bz++)
                if (edge(bx, bz) < 2 || lane(bx, bz) < 2.6 || underRoof(bx, bz) || Math.abs(bx - WELL_X) <= 4 && Math.abs(bz - WELL_Z) <= 4) return false;
        for (int[] t : TREES) if (Math.abs(t[0] - x - 1) <= 3 && Math.abs(t[1] - z) <= 2) return false;
        if (x + 3 >= 355 && z <= -58) return false; // the wagon yard
        return true;
    }

    /** The booth rows: north of the roof two pairs back to back and a single row, south of the cross route one pair. Each (x, z, facing). */
    static List<int[]> boothList() {
        List<int[]> l = new ArrayList<>();
        int[][] rows = {{-67, S}, {-70, N}, {-77, S}, {-80, N}, {-87, S}, {-37, N}, {-34, S}};
        for (int[] r : rows)
            for (int x = 296 + (r[0] & 1) * 3; x <= 372; x += 6) {
                if (r[0] > -42 && (x > 362 || Math.abs(x + 1 - WALK_X0) < 3)) continue; // the harbour goods' corner
                if (r[0] > -42 && r[0] < -30 && x < WALK_X0) continue;
                if (boothFits(x, r[0], r[1])) l.add(new int[] {x, r[0], r[1]});
            }
        return l;
    }

    // ------------------------------------------------------------------------------------------------ the booths

    private static void booths(CapitalCraftsShape s) {
        List<int[]> l = boothList();
        for (int n = 0; n < l.size(); n++) booth(s, l.get(n)[0], l.get(n)[1], l.get(n)[2], n);
        // goods between the pairs, in the gap east of a booth where the seller's row runs on
        for (int n = 0; n < l.size(); n++) {
            int[] b = l.get(n);
            int gx = b[0] + 3, back = b[2] == N ? 1 : -1;
            if (n % 2 == 0 && free(l, gx, b[1]) && lane(gx, b[1]) > 2.6) s.set(GOODS[n % 4], gx, 1, b[1], b[2], n % 3, STANDS);
            else if (n % 3 == 1 && free(l, gx, b[1] + back) && lane(gx, b[1] + back) > 2.6) s.set(GOODS[(n + 1) % 4], gx, 1, b[1] + back, b[2], (n + 1) % 3, STANDS);
        }
        // the lamps down the aisles, a hand cart and a sack barrow in two of them, a signpost at the north mouth
        for (int[] at : new int[][] {{333, -73}, {339, -73}, {333, -84}, {339, -63}, {316, -73}, {356, -73}, {333, -40}, {339, -33}, {320, -31}, {352, -31}})
            if (free(l, at[0], at[1])) lamp(s, at[0], at[1]);
        if (free(l, 310, -74)) cart(s, 310, -74, E, 0);
        if (free(l, 350, -83)) s.set("market_sack_barrow", 350, 1, -83, W, 0, STANDS);
        tall(s, "street_signpost", 339, 1, -92, W, STANDS);
        // lamp standards down the booth rows' aisles, so the rows are lit at night and not only their awnings
        for (int[] at : new int[][] {{305, -73}, {324, -73}, {347, -73}, {318, -64}, {330, -64}, {342, -64}, {354, -64}, {312, -83}, {326, -83}, {346, -83}, {316, -40}, {350, -40}, {326, -31}})
            if (free(l, at[0], at[1])) for (int i = 0; i < 3; i++) s.set("market_lamp_standard", at[0], 1 + i, at[1], N, i, i == 0 ? STANDS : FREE);
        lamp(s, 298, -84); // where the north-west lane comes in
    }

    /** Whether no booth, its seller's row or a neighbour's goods takes (x, z). */
    static boolean free(List<int[]> booths, int x, int z) {
        for (int[] b : booths) {
            int back = b[2] == N ? 1 : -1;
            if (x >= b[0] - 1 && x <= b[0] + 3 && z >= Math.min(b[1], b[1] + back) - (b[2] == N ? 1 : 0) && z <= Math.max(b[1], b[1] + back) + (b[2] == S ? 1 : 0)) return false;
        }
        return plot(x, z) && edge(x, z) >= 2 && lane(x, z) > 2.2;
    }

    // ------------------------------------------------------------------------------------------------ the well place

    /** The west place: the well in its ring of flags, benches round it, a trough, carts left there, lamps, a notice board for the market's tolls. */
    private static void west(CapitalCraftsShape s) {
        tall(s, "street_well", WELL_X, 1, WELL_Z, E, STANDS);
        s.set("street_bench", WELL_X - 3, 1, WELL_Z - 1, E, 0, STANDS);
        s.set("street_bench", WELL_X - 3, 1, WELL_Z + 1, E, 0, STANDS);
        s.set("street_bench", WELL_X + 3, 1, WELL_Z + 3, W, 0, STANDS);
        CapitalEastMarketShape.run(s, "street_trough", WELL_X + 1, 1, WELL_Z - 4, 2, S, STANDS, false);
        s.set("street_sacks", WELL_X + 5, 1, WELL_Z - 6, S, 1, STANDS);
        lamp(s, WELL_X + 4, WELL_Z + 4);
        lamp(s, WELL_X - 2, WELL_Z - 5);
        lamp(s, 302, -47);
        lamp(s, 300, -63);
        cart(s, 302, -58, S, 1);
        cart(s, 286, -49, N, 0);
        tall(s, "street_notice_board", 306, 1, -51, W, STANDS);
        s.set("street_handcart", 298, 1, -45, E, 0, STANDS);
        // north of the well, toward the north-west lane: a cart unloading pots and baskets, a bench under the linden, a lamp
        cart(s, 291, -72, N, 0);
        s.set("craft_pots", 293, 1, -74, E, 1, STANDS);
        s.set("eastmarket_goods", 293, 1, -73, E, 0, STANDS);
        s.set("street_bench", 288, 1, -61, N, 0, STANDS);
        lamp(s, 294, -66);
    }

    // ------------------------------------------------------------------------------------------------ the wagon yard

    /** The north-east yard: wagons drawn up with their poles to the lanes, carts, hay racks and troughs for the horses, hitching rails, sacks waiting at the weighhouse. */
    private static void wagons(CapitalCraftsShape s) {
        wagon(s, 375, -66, W);
        wagon(s, 372, -62, W);
        wagon(s, 358, -80, E);
        cart(s, 362, -68, S, 1);
        cart(s, 376, -72, N, 0);
        cart(s, 360, -65, E, 1);
        s.set("market_hay_rack", 381, 1, -68, W, 0, STANDS);
        s.set("market_hay_rack", 381, 1, -64, W, 0, STANDS);
        CapitalEastMarketShape.run(s, "street_trough", 381, 1, -67, 3, W, STANDS, true);
        CapitalEastMarketShape.run(s, "street_hitching_post", 357, 1, -75, 3, S, STANDS, false);
        for (int i = 0; i < 3; i++) s.set(GOODS[i], 366 + i, 1, -59, S, i, STANDS);
        s.set("market_sack_barrow", 369, 1, -60, S, 0, STANDS);
        lamp(s, 368, -76);
        lamp(s, 378, -60);
        // what the wagons brought, unloaded beside their beds; harness on pegs along the weighhouse's side, a yoke, a trough by the third wagon
        s.set("eastmarket_bales", 376, 1, -65, S, 0, STANDS);
        s.set("eastmarket_bales", 377, 1, -65, S, 2, STANDS);
        s.set("street_sacks", 376, 1, -67, N, 1, STANDS);
        s.set("street_crates", 377, 1, -67, N, 0, STANDS);
        s.set("street_crates", 373, 1, -63, S, 1, STANDS);
        s.set("street_sacks", 374, 1, -63, S, 2, STANDS);
        s.set("eastmarket_bales", 356, 1, -81, N, 1, STANDS);
        s.set("street_crates", 357, 1, -81, N, 2, STANDS);
        s.set("street_sacks", 356, 1, -79, S, 0, STANDS);
        CapitalEastMarketShape.run(s, "street_trough", 360, 1, -82, 2, S, STANDS, false);
        for (int x = 371; x <= 375; x += 2) s.set("saddle_rack", x, 2, -58, N, 0, LEANS);
        s.set("square_yoke", 373, 1, -59, N, 0, STANDS);
    }

    // ------------------------------------------------------------------------------------------------ the south

    /** South of the cross route: the goods landed from the harbour on the south-east, an unloading wagon, the shops' wares out of doors, lamps. */
    private static void south(CapitalCraftsShape s) {
        wagon(s, 382, -30, N);
        for (int z = -40; z <= -34; z++)
            if (z != -36) s.set(GOODS[Math.floorMod(z, 4)], 384, 1, z, W, Math.floorMod(z, 3), STANDS);
        for (int z = -39; z <= -35; z += 2) s.set(GOODS[Math.floorMod(z + 1, 4)], 383, 1, z, W, Math.floorMod(z + 1, 3), STANDS);
        s.set("market_sack_barrow", 379, 1, -33, E, 0, STANDS);
        lamp(s, 378, -35); // over the dockers at the landed goods
        cart(s, 373, -24, W, 1);
        CapitalEastMarketShape.run(s, "eastmarket_bales", 369, 1, -22, 3, N, STANDS, false);
        s.set("square_scales", 376, 1, -27, W, 0, STANDS);
        // the turner's and furrier's wares before their yards, the ropemaker's coils beside the walk
        tall(s, "craft_plank_stack", 317, 1, -10, W, LEANS);
        s.set("street_woodpile", 319, 1, -17, N, 0, STANDS);
        s.set("street_woodpile", 320, 1, -17, N, 1, STANDS);
        tall(s, "craft_hide_frame", 353, 1, -16, N, STANDS);
        tall(s, "eastmarket_fur_rack", 343, 1, -17, N, STANDS);
        s.set("eastmarket_goods", 303, 1, -31, N, 1, STANDS);
        s.set("eastmarket_goods", 304, 1, -31, N, 1, STANDS);
        s.set("street_bench", 311, 1, -24, S, 0, STANDS);
        s.set("street_bench", 361, 1, -24, S, 0, STANDS);
        lamp(s, 330, -18);
        lamp(s, 342, -24);
        lamp(s, 373, -42 + 3);
        lamp(s, 290, -39);
        s.set("street_pump", 357, 1, -19, W, 0, STANDS);
    }

    // ------------------------------------------------------------------------------------------------ the trees

    private static void clump(List<int[]> leaves, int x, int y, int z, double rx, double ry, int wood, int salt) {
        int R = (int) Math.ceil(rx), H = (int) Math.ceil(ry);
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++)
                for (int dy = -H; dy <= H; dy++)
                    if (dx * dx / (rx * rx) + dz * dz / (rx * rx) + dy * dy / (ry * ry) + (h(x + dx * 7 + dy * 3, z + dz * 5 - dy, salt) - 0.5) * 0.5 <= 1) leaves.add(new int[] {x + dx, y + dy, z + dz, wood});
    }

    /** A market tree in its sett pit, as the Square's: a bole going into the pit, four boughs rising into a full crown. */
    private static void trees(CapitalCraftsShape s) {
        for (int k = 0; k < TREES.length; k++) {
            int x = TREES[k][0], z = TREES[k][1], wood = TREES[k][2], t = 5 + k % 2, salt = 300 + k * 17;
            double r = 3.2 + (k * 7 % 4) * 0.2;
            List<int[]> leaves = new ArrayList<>(), logs = new ArrayList<>();
            int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
            for (int dy = 0; dy <= t + 2; dy++) logs.add(new int[] {x, dy, z, 0, 0});
            for (int i = 0; i < 4; i++) {
                int d = (i + salt) & 3, px = x, py = t + i % 2, pz = z, len = 1 + i % 2;
                for (int q = 1; q <= len; q++) {
                    px += dirs[d][0];
                    pz += dirs[d][1];
                    logs.add(new int[] {px, py, pz, dirs[d][0] != 0 ? 1 : 2, 1});
                    if (q >= 2) logs.add(new int[] {px, ++py, pz, 0, 1});
                }
                clump(leaves, px, py + 1, pz, r * 0.8, r * 0.6, wood, salt + i);
            }
            clump(leaves, x, t + 2, z, r * 0.75, r * 0.5, wood, salt + 9);
            clump(leaves, x, t + 3 + (int) (r * 0.5), z, r * 0.6, r * 0.45, wood, salt + 11);
            for (int[] p : leaves) if (p[1] >= 3) s.put(p[0], p[1], p[2], c(LEAF, p[3]));
            for (int[] p : logs) s.put(p[0], p[1], p[2], c(LOG, p[3], wood) | p[4] << 16);
        }
    }
}
