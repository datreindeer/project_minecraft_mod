package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalInnShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * What lies round the four inns' houses (docs/capital-plan.md, "Inns: bygget"), pure geometry like
 * {@link CapitalInnShape}: each inn's plot, its forecourt on the street with the drinkers' tables, the hitching posts and
 * lamps, and behind it the life of the place: the alehouse's yard of barrels, nets and washing, the coaching inn's walled
 * yard with its wagons, pump and stables, the fighters' horse yard with its ring, the merchants' garden with its pear trees.
 */
final class CapitalInnGrounds {
    /** Each inn's plot as plan boxes (x0, z0, x1, z1). */
    static final int[][][] PLOTS = {
            {{33, 228, 52, 257}, {53, 240, 55, 257}},
            {{-88, 402, -53, 427}, {-86, 428, -55, 442}},
            {{-542, 219, -505, 244}},
            {{433, -118, 469, -93}}};

    private CapitalInnGrounds() {}

    /** Which inn's plot (x, z) lies on (the index into {@link CapitalInnShape#INNS}), or -1. */
    static int inn(int x, int z) {
        for (int i = 0; i < PLOTS.length; i++) for (int[] b : PLOTS[i]) if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) return i;
        return -1;
    }

    static boolean plot(int x, int z) {
        return inn(x, z) >= 0;
    }

    /** Each inn's plot over all (x0, z0, x1, z1). */
    static int[] bounds(int i) {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int[] p : PLOTS[i]) {
            b[0] = Math.min(b[0], p[0]);
            b[1] = Math.min(b[1], p[1]);
            b[2] = Math.max(b[2], p[2]);
            b[3] = Math.max(b[3], p[3]);
        }
        return b;
    }

    /** How far (x, z) lies from its plot's edge, up to 3. */
    static int edge(int x, int z) {
        for (int r = 0; r < 3; r++)
            for (int d = -r; d <= r; d++)
                if (!plot(x + d, z - r) || !plot(x + d, z + r) || !plot(x - r, z + d) || !plot(x + r, z + d)) return r;
        return 3;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        for (int i = 0; i < PLOTS.length; i++) {
            int[] b = bounds(i);
            int n = i;
            l.add(new Piece("inns " + INNS.get(i).key() + " ground", b[0], b[1], b[2], b[3], s -> paving(s, n)));
        }
        return l;
    }

    /** What stands round each house, after it: one piece per inn. */
    static List<Piece> outside() {
        List<Piece> l = new ArrayList<>();
        int[] b = bounds(0);
        l.add(new Piece("inns anchor yard", b[0], b[1], b[2], b[3], CapitalInnGrounds::anchor));
        b = bounds(1);
        l.add(new Piece("inns coach yard", b[0], b[1], b[2], b[3], CapitalInnGrounds::coach));
        b = bounds(2);
        l.add(new Piece("inns swords yard", b[0], b[1], b[2], b[3], CapitalInnGrounds::swords));
        b = bounds(3);
        l.add(new Piece("inns pear garden", b[0], b[1], b[2], b[3], CapitalInnGrounds::pear));
        return l;
    }

    // ------------------------------------------------------------------------------------------------ the ground

    /** Distance from (x, z) to the segment (ax, az)-(bx, bz). */
    static double seg(int x, int z, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az, t = Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz)));
        return Math.hypot(x - ax - dx * t, z - az - dz * t);
    }

    /** The ground at (x, z) of inn i, or -1 to leave it as it lies (the garden's lawns). */
    static int pave(int i, int x, int z) {
        double n = h(x, z, 71), m = h(x, z, 73);
        int e = edge(x, z);
        switch (i) {
            case 0 -> { // the Salt Anchor: cobbles before it, a flagged way in to the door, trodden yards round it
                if (x <= 37 && z >= 231 && z <= 254) {
                    if (seg(x, z, 33, 243, 37, 243) <= 0.6 + (n - 0.5) * 0.6) return c(FLAG, 1);
                    return e == 0 && n < 0.4 ? TROD : c(COBBLE, x >= 36 ? 2 : 1);
                }
                if (x >= 52 && Math.abs(z - 246) <= 1 + (n < 0.3 ? 1 : 0)) return c(FLAG, 1); // the back door's step
                if (m < 0.1) return MUD;
                return n < 0.22 ? COARSE : TROD;
            }
            case 1 -> { // the Coach and Horses: cobbles out front and in the yard, wheel ruts through the arch to the stables, flags round the pump and before the stalls
                boolean rut = (Math.abs(x + 72) <= 0 || Math.abs(x + 68) <= 0) && z >= 411 && (n > 0.15 || z > 425);
                if (z >= 439) return rut && n > 0.3 ? TROD : c(COBBLE, 2);
                if (rut) return m < 0.25 ? MUD : TROD;
                if (Math.hypot(x + 65, z - 416) <= 2.3 + (n - 0.5) * 0.8) return c(FLAG, 1);
                if (z >= 410 && z <= 411 && x >= -83 && x <= -60) return c(FLAG, n < 0.2 ? 0 : 1);
                if (x >= -58 && z <= 408 && n < 0.7) return n < 0.35 ? COARSE : TROD; // by the dung heap
                return e == 0 && n < 0.3 ? TROD : c(COBBLE, Math.abs(x + 70) <= 4 ? 2 : 1);
            }
            case 2 -> { // the Crossed Swords: cobbles on the lane, a flagged way in; trodden earth and sand in the horse yard, worn round the ring
                if (x >= -510) {
                    if (seg(x, z, -505, 235, -510, 235) <= 0.6 + (n - 0.5) * 0.6) return c(FLAG, 1);
                    return e == 0 && n < 0.35 ? TROD : c(COBBLE, x >= -508 ? 2 : 1);
                }
                if (x >= -534 && x <= -533 && z >= 225 && z <= 237) return c(FLAG, n < 0.25 ? 0 : 1);
                if (Math.max(Math.abs(x + 529), Math.abs(z - 232)) <= 2) return m < 0.3 ? COARSE : TROD;
                if (m < 0.08) return MUD;
                return n < 0.3 ? COARSE : TROD;
            }
            default -> { // the Golden Pear: flags before it and on the garden's paths; lawns left as they grow
                if (x <= 435) return c(FLAG, e == 0 && n < 0.3 ? 2 : 0);
                if (x <= 449) return z >= -96 ? c(FLAG, 0) : n < 0.3 ? COARSE : TROD;
                boolean path = Math.abs(z + 95) <= 1 && x <= 467 || Math.abs(x - 459) <= 1 && z >= -116 || Math.abs(z + 103) <= 0 && x <= 457 || Math.hypot(x - 459, z + 105) <= 2.8;
                if (path) return c(FLAG, (x * 3 + z) % 7 == 0 ? 1 : 0);
                if (Math.abs(z + 95) == 2 && n < 0.25 || Math.abs(x - 459) == 2 && n < 0.25) return COARSE; // the path's edge frays into the lawn
                return -1;
            }
        }
    }

    private static void paving(CapitalCraftsShape s, int i) {
        int[] b = bounds(i);
        for (int x = b[0]; x <= b[2]; x++)
            for (int z = b[1]; z <= b[3]; z++) {
                if (inn(x, z) != i) continue;
                int code = pave(i, x, z);
                if (code >= 0) s.put(x, 0, z, code);
            }
    }

    // ------------------------------------------------------------------------------------------------ helpers

    static void lamp(CapitalCraftsShape s, int x, int z) {
        CapitalEastMarketGrounds.lamp(s, x, z);
    }

    static void one(CapitalCraftsShape s, String what, int x, int z, int f) {
        s.set(what, x, 1, z, f, 0, STANDS);
    }

    static void tall(CapitalCraftsShape s, String what, int x, int z, int f) {
        CapitalEastMarketGrounds.tall(s, what, x, 1, z, f, STANDS);
    }

    static void run(CapitalCraftsShape s, String what, int x, int z, int n, int f, boolean alongZ) {
        CapitalEastMarketShape.run(s, what, x, 1, z, n, f, STANDS, alongZ);
    }

    /** A washing line from post (x0, z) to post (x1, z) (or along z), the line over a walker's head. */
    static void washing(CapitalCraftsShape s, int x0, int z0, int x1, int z1) {
        for (int[] p : new int[][] {{x0, z0}, {x1, z1}}) {
            s.set("craft_line_post", p[0], 1, p[1], N, 0, STANDS);
            s.set("craft_line_post", p[0], 2, p[1], N, 1, FREE);
            s.set("craft_line_post", p[0], 3, p[1], N, 1, FREE);
            s.set("craft_line_post", p[0], 4, p[1], N, 2, FREE);
        }
        boolean alongX = z0 == z1;
        for (int t = 1; t < (alongX ? x1 - x0 : z1 - z0); t++) s.set("craft_washing_line", alongX ? x0 + t : x0, 4, alongX ? z0 : z0 + t, alongX ? N : E, Math.floorMod(t + x0 + z0, 4), FREE);
    }

    /** A low yard wall of ashlar coped from (x0, z0) to (x1, z1), straight along x or z. */
    static void wall(CapitalCraftsShape s, int x0, int z0, int x1, int z1) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                s.put(x, 1, z, c(ASHLAR, (x + z) % 3 == 0 ? 1 : 0));
                s.put(x, 2, z, COPING);
            }
    }

    /** A tree of wood (0 linden, 1 pear, 2 chestnut) at (x, z), t blocks of bole under a crown of radius r. */
    static void tree(CapitalCraftsShape s, int x, int z, int wood, int t, double r, int salt) {
        List<int[]> leaves = new ArrayList<>(), logs = new ArrayList<>();
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int dy = 1; dy <= t + 1; dy++) logs.add(new int[] {x, dy, z, 0, 0});
        for (int i = 0; i < 4; i++) {
            int d = (i + salt) & 3, px = x + dirs[d][0], py = t - 1 + i % 2, pz = z + dirs[d][1];
            logs.add(new int[] {px, py, pz, dirs[d][0] != 0 ? 1 : 2, 1});
            clump(leaves, px, py + 1, pz, r * 0.75, r * 0.55, salt + i);
        }
        clump(leaves, x, t + 1, z, r * 0.8, r * 0.55, salt + 9);
        clump(leaves, x, t + 2, z, r * 0.55, r * 0.45, salt + 11);
        for (int[] p : leaves) if (p[1] >= 3) s.put(p[0], p[1], p[2], c(TLEAF, wood));
        for (int[] p : logs) s.put(p[0], p[1], p[2], c(TLOG, p[3], wood) | p[4] << 16);
    }

    private static void clump(List<int[]> leaves, int x, int y, int z, double rx, double ry, int salt) {
        int R = (int) Math.ceil(rx), H = (int) Math.ceil(ry);
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++)
                for (int dy = -H; dy <= H; dy++)
                    if (dx * dx / (rx * rx) + dz * dz / (rx * rx) + dy * dy / (ry * ry) + (h(x + dx * 7 + dy * 3, z + dz * 5 - dy, salt) - 0.5) * 0.5 <= 1) leaves.add(new int[] {x + dx, y + dy, z + dz});
    }

    // ------------------------------------------------------------------------------------------------ the Salt Anchor

    /** Before it the drinkers' trestles and barrel tops under the lamps; north the stacked barrels, crates, nets drying and a cart; south the washing, the woodpile, the pump; behind, the cellar hatch and kegs come up from the harbour. */
    private static void anchor(CapitalCraftsShape s) {
        for (int z : new int[] {236, 248}) {
            run(s, "market_trestle", 34, z, 2, E, true);
            run(s, "street_bench", 33, z, 2, E, true);
            run(s, "street_bench", 35, z, 2, W, true);
            s.set("tableware", 34, 2, z, E, 1, STANDS);
            s.set("tableware", 34, 2, z + 1, E, 3, STANDS);
        }
        one(s, "street_barrels", 36, 240, N);
        one(s, "street_barrels", 36, 246, N);
        run(s, "street_bench", 37, 237, 2, W, true);
        lamp(s, 34, 232);
        lamp(s, 34, 253);
        // north: barrels, crates and nets
        for (int x = 40; x <= 44; x++) s.set(x == 43 ? "street_crates" : "street_barrels", x, 1, 231, S, x % 4, STANDS);
        s.set("street_barrels", 41, 2, 231, S, 1, STANDS);
        for (int x = 46; x <= 49; x++) tall(s, "eastmarket_net_rack", x, 229, S);
        CapitalEastMarketGrounds.cart(s, 38, 229, W, 1);
        one(s, "street_handcart", 51, 230, S);
        // south: washing between two posts, the woodpile, the pump and trough, the privy
        washing(s, 39, 255, 46, 255);
        run(s, "street_woodpile", 48, 253, 2, S, false);
        one(s, "street_pump", 35, 256, E);
        run(s, "street_trough", 36, 256, 2, N, false);
        one(s, "privy", 51, 256, N);
        // behind: the cellar hatch at the back wall, kegs on a cart, barrels
        s.set("street_cellar_hatch", 52, 1, 249, E, 0, LEANS);
        CapitalEastMarketGrounds.cart(s, 54, 253, S, 1);
        for (int z = 241; z <= 243; z++) s.set("street_barrels", 54, 1, z, W, z % 4, STANDS);
        one(s, "street_crates", 55, 241, W);
        one(s, "street_sacks", 53, 241, W);
        one(s, "street_gutter_barrel", 52, 238, E);
        lamp(s, 55, 247);
    }

    // ------------------------------------------------------------------------------------------------ the Coach and Horses

    /** Out front the mounting block, hitching posts and trough by the arch's lamps; in the walled yard the pump and trough, the coach and a wagon, carts, hay, the woodpile, lamps. */
    private static void coach(CapitalCraftsShape s) {
        lamp(s, -66, 441);
        lamp(s, -74, 441);
        one(s, "mounting_block", -61, 441, S);
        run(s, "street_hitching_post", -84, 441, 3, S, false);
        run(s, "street_trough", -58, 441, 2, S, false);
        run(s, "street_bench", -64, 439, 2, S, false);
        // the yard's walls: west, east and north (behind the stables)
        wall(s, -88, 402, -88, 424);
        wall(s, -53, 402, -53, 424);
        wall(s, -87, 402, -54, 402);
        // the pump and its trough, the mounting block, the hitching rail
        one(s, "street_pump", -65, 416, S);
        run(s, "trough", -64, 416, 3, S, false);
        one(s, "mounting_block", -67, 411, E);
        run(s, "street_hitching_post", -54, 412, 3, W, true);
        // the coach and a wagon drawn up on the west side, carts on the east
        CapitalEastMarketGrounds.wagon(s, -77, 415, E);
        CapitalEastMarketGrounds.wagon(s, -77, 420, E);
        CapitalEastMarketGrounds.cart(s, -57, 418, N, 1);
        CapitalEastMarketGrounds.cart(s, -58, 422, N, 0);
        // hay and the dung heap by the stables' east end, the woodpile on the west wall
        s.set("hay", -56, 1, 404, N, 0, STANDS);
        s.set("hay", -55, 1, 405, N, 1, STANDS);
        s.set("hay", -56, 1, 406, N, 2, STANDS);
        s.set("hay", -55, 1, 404, N, 3, STANDS);
        s.set("hay", -55, 2, 404, N, 1, STANDS);
        run(s, "street_woodpile", -87, 406, 3, E, true);
        one(s, "wheelbarrow", -60, 412, S);
        // by the kitchen and store doors: barrels, crates, sacks
        one(s, "street_barrels", -72, 424, N);
        one(s, "street_barrels", -73, 423, N);
        one(s, "street_crates", -76, 424, N);
        one(s, "street_sacks", -84, 424, N);
        one(s, "street_barrels", -80, 423, N);
        lamp(s, -62, 421);
        lamp(s, -81, 411);
        lamp(s, -57, 410);
        lamp(s, -86, 420);
    }

    // ------------------------------------------------------------------------------------------------ the Crossed Swords

    /** On the lane hitching posts, the trough and the mounting block for the horsemen; behind, the horse yard with its sparring ring, pells, the water barrel, hay and the stable shed. */
    private static void swords(CapitalCraftsShape s) {
        run(s, "street_hitching_post", -506, 222, 3, E, true);
        run(s, "street_hitching_post", -506, 239, 3, E, true);
        run(s, "street_trough", -506, 228, 2, E, true);
        one(s, "mounting_block", -507, 231, E);
        run(s, "street_bench", -510, 237, 2, E, true);
        lamp(s, -506, 220);
        lamp(s, -506, 243);
        lamp(s, -506, 233);
        // the ring
        int cx = -529, cz = 232, hh = 3;
        int[][] at = {{-hh, -hh}, {hh, -hh}, {hh, hh}, {-hh, hh}};
        for (int k = 0; k < 4; k++) s.set("melee_ring_corner", cx + at[k][0], 1, cz + at[k][1], k, 0, STANDS);
        for (int side = 0; side < 4; side++) {
            boolean alongX = side == N || side == S;
            for (int t = -hh + 1; t < hh; t++) {
                int x = alongX ? cx + t : cx + DIR[side][0] * hh, z = alongX ? cz + DIR[side][1] * hh : cz + t;
                if (side == E && (t == 0 || t == 1)) continue; // the way in, toward the house
                if (t % 2 != 0) s.set("melee_ring_rope", x, 1, z, alongX ? N : E, 0, STANDS);
                else s.set("melee_ring_post", x, 1, z, alongX ? N : E, 2, STANDS);
            }
        }
        tall(s, "melee_pell", -528, 222, E);
        tall(s, "melee_pell", -531, 242, E);
        one(s, "melee_water_barrel", -526, 227, E);
        run(s, "trough", -534, 222, 2, E, true);
        s.set("hay", -534, 1, 240, E, 0, STANDS);
        s.set("hay", -534, 1, 241, E, 2, STANDS);
        s.set("hay", -533, 1, 241, E, 1, STANDS);
        one(s, "street_barrels", -525, 238, W);
        one(s, "street_crates", -525, 239, W);
        lamp(s, -527, 220);
        lamp(s, -527, 243);
        lamp(s, -540, 241);
        lamp(s, -534, 232);
        lamp(s, -524, 236);
    }

    // ------------------------------------------------------------------------------------------------ the Golden Pear

    /** Before it planters and lamps on the flags; behind, the walled garden: paths to a round place with the well, four pear trees, flower beds and a trellis arbour, benches, tables set out under the trees, beehives, the bird bath and the sundial. */
    private static void pear(CapitalCraftsShape s) {
        for (int z : new int[] {-115, -112, -102, -99}) one(s, "street_planter", 434, z, W);
        lamp(s, 434, -117);
        lamp(s, 434, -94);
        lamp(s, 434, -106);
        run(s, "street_bench", 435, -101, 2, W, true);
        // the garden's walls
        wall(s, 469, -118, 469, -93);
        wall(s, 450, -118, 468, -118);
        wall(s, 450, -93, 468, -93);
        // the round place: the well, benches round it looking in
        s.set("well", 459, 1, -105, N, 0, STANDS);
        s.set("well", 459, 2, -105, N, 1, FREE);
        run(s, "garden_bench", 458, -109, 3, S, false);
        run(s, "garden_bench", 463, -106, 3, W, true);
        // the pear trees, flower beds along the paths, the trellis arbour on the north wall
        int[][] trees = {{454, -112}, {464, -112}, {454, -99}, {464, -99}};
        for (int k = 0; k < trees.length; k++) tree(s, trees[k][0], trees[k][1], 1, 4, 2.8, 400 + k * 13);
        for (int x = 451; x <= 466; x++) {
            if (Math.abs(x - 459) <= 2) continue;
            s.set("flower_bed", x, 1, -97, N, x % 4, STANDS);
            if (x >= 452 && x <= 465 && (x <= 457 || x >= 461)) s.set("flower_bed", x, 1, -116, N, (x + 2) % 4, STANDS);
        }
        for (int z = -115; z <= -98; z++) if (Math.abs(z + 103) > 1 && Math.abs(z + 95) > 2) s.set("flower_bed", 468, 1, z, W, (z & 3), STANDS);
        for (int x = 452; x <= 457; x++) s.set("trellis", x, 1, -117, S, x % 4, LEANS);
        for (int x = 461; x <= 466; x++) s.set("trellis", x, 1, -117, S, x % 4, LEANS);
        // tables set out under the trees by the kitchen door, chairs round them
        for (int[] t : new int[][] {{453, -108}, {453, -105}}) {
            s.set("table", t[0], 1, t[1], N, 0, STANDS);
            s.set("tableware", t[0], 2, t[1], N, t[1] == -108 ? 1 : 2, STANDS);
            s.set("chair", t[0] - 1, 1, t[1], E, 0, STANDS);
            s.set("chair", t[0] + 1, 1, t[1], W, 0, STANDS);
        }
        // beehives in the far corner, the bird bath and the sundial, an urn at the path's end
        for (int z = -116; z <= -114; z += 2) one(s, "beehive", 467, z, W);
        one(s, "bird_bath", 462, -101, N);
        one(s, "sundial", 456, -101, N);
        one(s, "urn", 467, -95, W);
        one(s, "wheelbarrow", 451, -116, E);
        lamp(s, 457, -96);
        lamp(s, 461, -114);
        lamp(s, 466, -104);
    }
}
