package com.mechanical.capital;

import static com.mechanical.capital.CapitalBarracksShape.*;
import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * What lies round the barracks' houses (docs/capital-plan.md, "Barracks: bygget"), pure geometry like
 * {@link CapitalBarracksShape}: the plot, the trodden lane from the south street to the gate with its stone threshold, the
 * drill yard of trodden earth (coarse patches, weeds at the foot of the walls, mud round the trough), flags before every door;
 * and what stands in the yard: the flag mast on its plinth, the pells, dummies and quintain, the archery range with its butts
 * along the south wall, the trough and pump by the stables, wood, carts and stores, benches, lamps.
 */
final class CapitalBarracksGrounds {
    private CapitalBarracksGrounds() {}

    static boolean lane(int x, int z) {
        return x >= LANE_X0 && x < X0 && z >= LZ0 && z <= LZ1;
    }

    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1 || lane(x, z);
    }

    static List<Piece> pieces() {
        return List.of(new Piece("barracks ground", LANE_X0, Z0, X1, Z1, CapitalBarracksGrounds::paving));
    }

    static List<Piece> outside() {
        return List.of(new Piece("barracks yard", LANE_X0, Z0, X1, Z1, CapitalBarracksGrounds::yard));
    }

    /** Smooth noise in [0, 1): h on a grid of {@code cell}, blended between, for patches with soft ragged edges. */
    static double noise(int x, int z, int cell, int salt) {
        int gx = Math.floorDiv(x, cell), gz = Math.floorDiv(z, cell);
        double fx = (Math.floorMod(x, cell) + 0.5) / cell, fz = (Math.floorMod(z, cell) + 0.5) / cell;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = h(gx, gz, salt), b = h(gx + 1, gz, salt), c = h(gx, gz + 1, salt), d = h(gx + 1, gz + 1, salt);
        return (a * (1 - fx) + b * fx) * (1 - fz) + (c * (1 - fx) + d * fx) * fz;
    }

    /** The ground at (x, z): the lane trodden down its middle with ragged verges, flags at the gate, the yard trodden, turf and weeds at the walls. */
    static int ground(int x, int z) {
        double n = h(x, z, 301), m = noise(x, z, 4, 302);
        if (lane(x, z)) {
            int d = Math.abs(z - (LZ0 + LZ1) / 2);
            if (x >= X0 - 3 && d <= 2) return c(FLAG, x >= X0 - 1 || n < 0.5 ? 2 : 1); // the threshold before the arch
            if (d <= 1 || d == 2 && n < 0.65 - 0.3 * m) return n < 0.08 ? COARSE : TROD;
            return n < 0.4 ? COARSE : GRASS;
        }
        if (x == X0 || x == X1 || z == Z0 || z == Z1) return n < 0.3 ? COARSE : GRASS; // the verge outside the wall
        if (x >= GX1 + 1 && x <= GX1 + 4 && z >= PZ0 - 1 && z <= PZ1 + 1) return c(FLAG, x == GX1 + 1 || n < 0.4 ? 2 : 1); // the threshold inside the gate
        if (x >= 120 && x <= 128 && z >= 495 && z <= 500 && m > 0.35) return MUD; // trodden wet round the trough
        int e = Math.min(Math.min(x - SQ[0], SQ[2] - x), Math.min(z - SQ[1], SQ[3] - z)); // in from the drill square's edge
        if (e >= 2 || e == 1 && n > 0.25 || e == 0 && n > 0.55 || e == -1 && n > 0.88) return c(FLAG, e >= 4 ? (n < 0.6 ? 0 : 1) : e >= 2 ? 1 : 2); // its edge frays into the earth
        int p = path(x, z);
        if (p == 0 || p == 1 && n > 0.3) return n < 0.07 ? c(COBBLE, 2) : GRAVEL; // the gravel ways from the gate to the doors
        if (p == 1 || p == 2 && n < 0.25) return COARSE;
        int dw = Math.min(Math.min(x - WX0, WX1 - x), Math.min(z - WZ0, WZ1 - z)); // out from the yard wall
        double g = noise(x, z, 5, 303);
        if (dw <= 1) return n < 0.3 ? COARSE : GRASS; // turf and weeds at the wall's foot, fraying out into the yard
        if (dw == 2) return g > 0.35 ? GRASS : n < 0.4 ? COARSE : TROD;
        if (dw <= 4 && g > 0.55 + 0.1 * dw - 0.3 * n) return dw == 4 && n < 0.5 ? COARSE : GRASS;
        if (g > 0.8 && n < 0.8) return GRASS; // worn tufts where few feet go
        if (m < 0.2 && n < 0.7 || n < 0.04) return COARSE;
        return TROD;
    }

    /** The drill square of flags round the mast: x0, z0, x1, z1. */
    static final int[] SQ = {80, 477, 100, 490};

    /** The gravel ways, each a line x0, z0, x1, z1 (straight along x or z): from the gate to the armoury, and to every door off it. */
    static final int[][] PATHS = {{54, 492, 121, 492}, {80, 470, 80, 476}, {108, 470, 108, 491}, {109, 471, 123, 471}, {121, 476, 121, 492}, {118, 493, 118, 496},
            {59, 492, 59, 493}, {84, 493, 84, 498}};

    /** How far (x, z) lies off the nearest gravel way's middle line (99 if far). */
    static int path(int x, int z) {
        int best = 99;
        for (int[] l : PATHS) {
            int dx = x < Math.min(l[0], l[2]) ? Math.min(l[0], l[2]) - x : x > Math.max(l[0], l[2]) ? x - Math.max(l[0], l[2]) : 0;
            int dz = z < Math.min(l[1], l[3]) ? Math.min(l[1], l[3]) - z : z > Math.max(l[1], l[3]) ? z - Math.max(l[1], l[3]) : 0;
            best = Math.min(best, Math.max(dx, dz));
        }
        return best;
    }

    private static void paving(CapitalCraftsShape s) {
        for (int x = LANE_X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) if (plot(x, z)) s.put(x, 0, z, ground(x, z));
    }

    /** A piece of n parts stacked from y (each its own part), the first standing, the rest held by it. */
    static void stack(CapitalCraftsShape s, String what, int x, int y, int z, int f, int... parts) {
        for (int i = 0; i < parts.length; i++) s.set(what, x, y + i, z, f, parts[i], i == 0 ? STANDS : FREE);
    }

    /** A run of n cells from (x, z) along x or z, its ends as the models have them for the facing. */
    static void run(CapitalCraftsShape s, String what, int x, int y, int z, int n, boolean alongX, int f) {
        boolean lowFirst = f == N || f == E;
        for (int i = 0; i < n; i++) {
            int k = lowFirst ? i : n - 1 - i;
            s.set(what, alongX ? x + i : x, y, alongX ? z : z + i, f, n == 1 ? 0 : k == 0 ? 1 : k == n - 1 ? 3 : 2, STANDS);
        }
    }

    /** The street lamps: round the drill yard, by the gate, the range and the trough, and along the lane. */
    static final int[][] LAMPS = {{53, 474}, {53, 497}, {55, 481}, {65, 484}, {78, 474}, {78, 491}, {89, 480}, {94, 490}, {104, 483}, {108, 474},
            {114, 492}, {119, 484}, {121, 495}, {76, 498}, {84, 505}, {22, LZ0}, {34, LZ1}};

    /** Flags before a house's door at its local column (the cell out of the front). */
    private static void step(CapitalCraftsShape s, Bldg b, int lx) {
        int[] q = b.at(lx, -1);
        s.put(q[0], 0, q[1], c(FLAG, 1));
        q = b.at(lx, -2);
        s.put(q[0], 0, q[1], c(FLAG, 0));
    }

    private static void yard(CapitalCraftsShape s) {
        for (int[] l : LAMPS) stack(s, "street_lamp_post", l[0], 1, l[1], N, 0, 1, 1, 2);
        for (int lx : new int[] {11}) step(s, BARRACK, lx);
        for (int lx : new int[] {3, 17, 18}) step(s, MESS, lx);
        for (int lx : new int[] {6, 7, 15, 16, 17}) step(s, ARMOURY, lx);
        step(s, HQ, 3);
        step(s, STABLES, 22);
        // the flag mast on its plinth of flags with a step round it
        for (int x = 85; x <= 87; x++)
            for (int z = 483; z <= 485; z++) {
                s.put(x, 0, z, c(FLAG, 1));
                if (x != 86 || z != 484) s.put(x, 1, z, c(CSLAB, 0, 0));
            }
        stack(s, "barracks_mast", 86, 1, 484, N, 0, 1, 1, 1, 1, 2, 3);
        // the pells, the dummies and the quintain along the yard's north-west, a water barrel and a weapon stand by them
        for (int x : new int[] {58, 61, 64}) stack(s, "melee_pell", x, 1, 478, S, 0, 1);
        for (int x : new int[] {67, 70}) stack(s, "melee_training_dummy", x, 1, 478, S, 0, 1);
        stack(s, "quintain", 75, 1, 479, S, 0, 1);
        s.set("melee_water_barrel", 56, 1, 478, S, 0, STANDS);
        s.set("weapon_stand", 73, 1, 482, S, 0, STANDS);
        // the archery range along the south wall between the headquarters and the stables: the line, the butts, straw behind them, the bow rack
        run(s, "archery_line_post", 78, 1, 499, 7, false, E);
        for (int z : new int[] {500, 503}) s.set("archery_butt", 92, 1, z, W, 0, STANDS);
        for (int z = 499; z <= 504; z++) s.set("archery_straw_bale", 93, 1, z, W, 0, STANDS);
        s.set("archery_bow_rack", 72, 1, 500, E, 0, LEANS);
        s.set("archery_bow_rack", 72, 2, 500, E, 1, LEANS);
        s.set("arrow_barrel", 77, 1, 500, E, 0, STANDS);
        s.set("arrow_barrel", 77, 1, 504, E, 0, STANDS);
        // water and work by the stables and the kitchen
        run(s, "street_trough", 122, 1, 497, 3, true, N);
        s.set("street_pump", 126, 1, 497, N, 0, STANDS);
        s.set("hay", 122, 1, 501, W, 0, STANDS);
        s.set("hay", 122, 1, 502, W, 1, STANDS);
        s.set("mounting_block", 95, 1, 498, N, 0, STANDS);
        s.set("street_woodpile", 127, 1, 470, S, 0, STANDS);
        s.set("street_woodpile", 128, 1, 470, S, 1, STANDS);
        s.set("street_crates", 121, 1, 476, S, 0, STANDS);
        s.set("street_barrels", 121, 1, 478, S, 1, STANDS);
        s.set("street_barrels", 116, 1, 469, S, 0, STANDS);
        // a bench under the barrack block's jetty, the notice board inside the gate
        run(s, "street_bench", 60, 1, 469, 2, true, S);
        stack(s, "street_notice_board", 51, 1, 487, E, 0, 1);
        shed(s);
        // round the drill square: weapon stands at its corners, spear racks, barrels and crates of kit
        s.set("weapon_stand", 81, 1, 478, S, 0, STANDS);
        s.set("weapon_stand", 99, 1, 478, S, 0, STANDS);
        for (int z : new int[] {486, 488}) stack(s, "melee_spear_rack", 80, 1, z, E, 0, 1);
        s.set("street_barrels", 102, 1, 480, W, 0, STANDS);
        s.set("arrow_barrel", 102, 1, 481, W, 0, STANDS);
        s.set("street_crates", 103, 1, 480, W, 1, STANDS);
        // east of the square: dummies to practise on, a brazier, a bench, a stand of arms
        for (int x : new int[] {104, 113}) stack(s, "melee_training_dummy", x, 1, 485, W, 0, 1);
        s.set("melee_brazier", 111, 1, 481, N, 0, STANDS);
        run(s, "street_bench", 103, 1, 476, 2, true, S);
        s.set("weapon_stand", 112, 1, 477, S, 0, STANDS);
        // a cart being loaded for a post: crates and barrels beside it, sacks on the ground
        s.set("street_handcart", 112, 1, 489, W, 0, STANDS);
        s.set("street_crates", 113, 1, 488, S, 0, STANDS);
        s.set("street_crates", 113, 2, 488, S, 1, STANDS);
        s.set("street_barrels", 114, 1, 489, W, 1, STANDS);
        // hay for the stables, the kit of the range, an arms chest by the sparring ground
        s.set("hay", 100, 1, 495, N, 0, STANDS);
        s.set("hay", 101, 1, 495, N, 1, STANDS);
        s.set("street_barrels", 110, 1, 495, N, 0, STANDS);
        s.set("weapon_stand", 70, 1, 489, S, 0, STANDS);
        s.set("melee_arms_chest", 73, 1, 487, W, 0, STANDS);
        s.set("arrow_barrel", 88, 1, 496, N, 0, STANDS);
    }

    /**
     * The training shed against the west wall: a lean-to of red tiles on oak posts, its back the wall; under it the racks of
     * practice arms, chests with shields hung over them, spears, an armour stand, a whetstone on its bench, two lanterns.
     */
    private static void shed(CapitalCraftsShape s) {
        int z0 = 469, z1 = 482;
        for (int z = z0; z <= z1; z++) {
            s.put(47, 3, z, c(TSTAIR, RED, W, 0)); // the eave
            s.put(46, 3, z, c(TILE, RED));
            s.put(46, 4, z, c(TSTAIR, RED, W, 0));
            s.put(45, 4, z, c(TILE, RED));
            s.put(44, 4, z, c(TILE, RED));
            s.put(45, 5, z, c(TSTAIR, RED, W, 0));
            s.put(44, 5, z, c(TSLAB, RED, 0));
        }
        for (int z : new int[] {z0, 473, 478, z1}) for (int y = 1; y <= 2; y++) s.put(47, y, z, c(BEAM, 0));
        stack(s, "weapon_rack", 44, 1, 470, E, 0, 1);
        stack(s, "weapon_rack", 44, 1, 471, E, 0, 1);
        for (int z : new int[] {473, 474}) {
            s.set("melee_arms_chest", 44, 1, z, E, 0, STANDS);
            s.set("melee_shield_wall", 44, 2, z, E, 0, LEANS);
        }
        for (int z : new int[] {476, 477}) stack(s, "melee_spear_rack", 44, 1, z, E, 0, 1);
        stack(s, "melee_armour_stand", 44, 1, 480, E, 0, 1);
        s.set("melee_grindstone", 46, 1, 475, W, 0, STANDS);
        run(s, "street_bench", 46, 1, 479, 2, false, W);
        for (int z : new int[] {472, 479}) s.set("market_lantern", 45, 3, z, N, 1, HUNG);
    }
}
