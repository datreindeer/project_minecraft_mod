package com.mechanical.capital;

import static com.mechanical.capital.CapitalMarketShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * What lies round the Market Hall (docs/capital-plan.md, "Market Hall: bygget"), as pure geometry like
 * {@link CapitalMarketShape}: the forecourt toward the street on the west with its booths, pump and trees, the north
 * promenade under its limes, Market Lane along the south side where the carts come in from the street, and the walled
 * back yard at the east end where they unload at the cart door.
 */
final class CapitalMarketGrounds {
    /** The plot: forecourt, promenade, lane, yard and the hall. */
    static final int X0 = -297, X1 = -177, Z0 = 155, Z1 = 213;
    /** The lane's kerb (its road south of it), the yard's west wall line. */
    static final int KERB = 202, YX = HX1 + 1;
    static final int LINDEN = 0, CHESTNUT = 1;

    private CapitalMarketGrounds() {}

    /** Whether plan (x, z) is the Market Hall's ground. */
    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1 && !(x == X0 && z <= Z0 + 3); // the street's stair foot at the north-west corner stays the street's
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("market paving", X0, Z0, X1, Z1, CapitalMarketGrounds::paving));
        l.add(new Piece("market forecourt", X0, Z0, HX0 - 1, Z1, CapitalMarketGrounds::forecourt));
        l.add(new Piece("market promenade", HX0, Z0, HX1, HZ0 - 1, CapitalMarketGrounds::promenade));
        l.add(new Piece("market lane", HX0, HZ1 + 1, X1, Z1, CapitalMarketGrounds::lane));
        l.add(new Piece("market yard", HX1 + 1, Z0, X1, KERB, CapitalMarketGrounds::yard));
        return l;
    }

    /** The paving at (x, z) outside the hall: pale bands from the street to the doors, fan setts in the forecourt, flags on the walks, setts on the lane and in the yard; every edge broken. */
    static int pave(int x, int z) {
        double n = h(x, z, 31) - 0.5, m = h(x, z, 37);
        if (x < HX0) { // the forecourt
            if (z > KERB + (n > 0.3 ? 1 : 0)) return c(COBBLE, x < X0 + 2 ? 2 : 1);
            for (int b : new int[] {HZC, HZC - 5, HZC + 5}) {
                double w = b == HZC ? 2.2 : 1.2;
                if (Math.abs(z - b) + n * 1.2 < w + (x > HX0 - 4 ? 0.6 : 0)) return m < 0.04 ? RED : PALE;
            }
            if (Math.abs(z - (HZ0 + AZ0) / 2) + n < 2.4 || Math.abs(z - (AZ1 + HZ1) / 2) + n < 2.4) return c(FLAG, 2);
            return c(FAN, x < X0 + 3 + n * 2 ? 2 : 1);
        }
        if (x > HX1) { // the yard: setts, worn along the carts' way to the door
            if (z > KERB + (n > 0.3 ? 1 : 0)) return c(COBBLE, 2);
            return Math.abs(z - HZC) + n * 2 < 4 || z > KERB - 6 + n * 2 ? c(FAN, 2) : c(COBBLE, z < Z0 + 2 || x > X1 - 2 ? 0 : 1);
        }
        if (z < HZ0) return c(FLAG, z > HZ0 - 3 + n ? 2 : z < Z0 + 2 + n ? 0 : 1); // the promenade
        if (z > KERB + (n > 0.3 ? 1 : 0)) return c(COBBLE, z > Z1 - 2 + n ? 1 : 2); // the lane's road
        if (z == KERB || z == KERB + 1 && n > 0.3) return DARK; // its kerb
        return c(FLAG, 2);
    }

    private static void paving(CapitalMarketShape s) {
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                if (x >= HX0 && x <= HX1 && z >= HZ0 && z <= HZ1) continue;
                if (!plot(x, z)) continue; // the hall lays its own floor
                s.put(x, 0, z, pave(x, z));
            }
    }

    /** A street lamp four cells high from the ground block at y 0. */
    private static void lamp(CapitalMarketShape s, int x, int z, boolean pair) {
        s.tall("street_lamp_post", x, 1, z, N, STANDS, 0, 1, 1, pair ? 3 : 2);
    }

    /** A tree in its paved pit. */
    private static void pit(CapitalMarketShape s, int x, int z, int wood, int salt) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) s.put(x + dx, 0, z + dz, dx == 0 && dz == 0 ? COARSE : PALE);
        tree(s, x, 0, z, wood, 5, 3.4, salt);
    }

    /** A booth of three cells from (x, z) along z, its front looking {@code facing}: the table with its wares, the awning over it with the lantern in its middle. */
    private static void booth(CapitalMarketShape s, int x, int z, int facing, String wares, String cloth) {
        s.run("square_stall_" + wares, x, 1, z, 3, facing, STANDS);
        boolean lowFirst = facing == N || facing == E;
        s.set("square_awning_" + cloth, x, 2, z, facing, lowFirst ? 1 : 3, STANDS);
        s.set("square_awning_lantern_" + cloth, x, 2, z + 1, facing, 0, STANDS);
        s.set("square_awning_" + cloth, x, 2, z + 2, facing, lowFirst ? 3 : 1, STANDS);
    }

    /** A booth of three cells from (x, z) along x, its front looking {@code facing} (north or south). */
    private static void boothX(CapitalMarketShape s, int x, int z, int facing, String wares, String cloth) {
        s.run("square_stall_" + wares, x, 1, z, 3, facing, STANDS);
        boolean lowFirst = facing == N || facing == E;
        s.set("square_awning_" + cloth, x, 2, z, facing, lowFirst ? 1 : 3, STANDS);
        s.set("square_awning_lantern_" + cloth, x + 1, 2, z, facing, 0, STANDS);
        s.set("square_awning_" + cloth, x + 2, 2, z, facing, lowFirst ? 3 : 1, STANDS);
    }

    /** A wagon of three cells, its pole in (x, z) looking {@code facing}, its bed and back wheels behind. */
    static void wagon(CapitalMarketShape s, int x, int z, int facing) {
        for (int i = 0; i < 3; i++) s.set("market_wagon", x - DIR[facing][0] * i, 1, z - DIR[facing][1] * i, facing, i, STANDS);
    }

    /** A cart of two cells, its shafts in (x, z) looking {@code facing} and its bed behind; load 0 crates and greens, 1 sacks and barrels. */
    static void cart(CapitalMarketShape s, int x, int z, int facing, int load) {
        s.set("market_cart", x, 1, z, facing, 2 * load, STANDS);
        s.set("market_cart", x - DIR[facing][0], 1, z - DIR[facing][1], facing, 2 * load + 1, STANDS);
    }

    /** The forecourt: two limes, lamps where the street comes in and by the hall, a pump and trough, two booths, carts and goods by the side doors, awnings over them. */
    private static void forecourt(CapitalMarketShape s) {
        pit(s, -288, 168, LINDEN, 11);
        pit(s, -288, 196, LINDEN, 23);
        for (int z : new int[] {HZC - 4, HZC + 4}) lamp(s, X0 + 1, z, true);
        for (int z : new int[] {HZ0 + 1, HZ1 - 1}) lamp(s, HX0 - 4, z, false);
        lamp(s, X0 + 2, KERB + 2, false);
        s.set("street_pump", -292, 1, 160, E);
        s.run("street_trough", -291, 1, 158, 3, S, STANDS);
        booth(s, -284, 158, W, "produce", "madder");
        booth(s, -284, 204 - 7, W, "bread", "ochre");
        s.set("street_handcart", -293, 1, 172, E, 0, STANDS);
        s.set("street_handcart", -280, 1, 201, N, 1, STANDS);
        cart(s, -289, 208, E, 0);
        for (int z : new int[] {HZC - 5, HZC + 5}) s.run("market_wall_awning", HX0 - 1, 7, z - 1, 3, W, LEANS);
        s.set("street_sacks", HX0 - 1, 1, AZ0 + 1, W, 0, STANDS);
        s.set("street_crates", HX0 - 1, 1, HZC - 3, W, 1, STANDS);
        s.set("street_barrels", HX0 - 1, 1, HZC + 3, W, 2, STANDS);
        s.set("street_sacks", HX0 - 1, 1, AZ1 - 1, W, 2, STANDS);
        s.set("street_crates", HX0 - 2, 1, AZ0 + 1, W, 0, STANDS);
        s.set("street_planter", HX0 - 2, 1, HZ0 - 1, W, 1, STANDS);
        // booths either side of the way in from the street, benches and lamps by the doors: the forecourt is a market already
        boothX(s, -295, HZC - 7, S, "produce", "madder");
        boothX(s, -287, HZC - 7, S, "bread", "ochre");
        boothX(s, -295, HZC + 7, N, "produce", "ochre");
        boothX(s, -287, HZC + 7, N, "bread", "madder");
        s.run("street_bench", -282, 1, HZC - 4, 2, S, STANDS);
        s.run("street_bench", -282, 1, HZC + 4, 2, N, STANDS);
        for (int z : new int[] {HZC - 4, HZC + 4}) s.tall("market_lamp_standard", HX0 - 3, 1, z, N, STANDS, 0, 1, 2);
        s.set("street_planter", HX0 - 2, 1, HZ1 + 1, W, 2, STANDS);
    }

    /** The north promenade: limes in a row in their pits, benches between them, lamps, a cart and goods at a few arch mouths. */
    private static void promenade(CapitalMarketShape s) {
        for (int k = 0; k < 6; k++) {
            int x = bay(2 * k + 1);
            pit(s, x, Z0 + 5, k % 3 == 1 ? CHESTNUT : LINDEN, 40 + k * 7);
            if (k < 5) s.run("street_bench", x + 5, 1, Z0 + 5, 3, S, STANDS);
            if (k % 2 == 0) lamp(s, x + 6, HZ0 - 4, false);
        }
        s.set("street_handcart", bay(4) + 3, 1, HZ0 - 3, W, 0, STANDS);
        cart(s, bay(8) + 2, HZ0 - 4, W, 1);
        for (int k : new int[] {1, 3, 9, 10}) {
            s.set("street_crates", bay(k) + 1, 1, HZ0 - 2, N, k % 3, STANDS);
            s.set("street_barrels", bay(k) + 5, 1, HZ0 - 2, N, (k + 1) % 3, STANDS);
        }
    }

    /** Market Lane: the walk along the hall with lamps on its kerb, carts standing on the road, goods at the arches. */
    private static void lane(CapitalMarketShape s) {
        for (int k = 1; k < 12; k += 3) lamp(s, bay(k), KERB - 1, true);
        cart(s, bay(3) + 2, KERB + 4, W, 1);
        cart(s, bay(8) + 4, KERB + 5, E, 0);
        s.set("street_handcart", bay(6) + 1, 1, HZ1 + 3, W, 1, STANDS);
        for (int k : new int[] {2, 4, 7, 11}) {
            s.set("street_sacks", bay(k) + 1, 1, HZ1 + 2, S, k % 3, STANDS);
            s.set("street_crates", bay(k) + 5, 1, HZ1 + 2, S, (k + 2) % 3, STANDS);
        }
    }

    /**
     * The back yard: a wall north and east with a gate to the promenade, a lean-to shed of shingles on slim posts along
     * the north wall with wood, hay and goods under it, two carts backed up to the cart door, stacks along the east
     * wall, a trough and hitching posts, lamps, awnings over the gable's side doors.
     */
    private static void yard(CapitalMarketShape s) {
        for (int x = YX; x <= X1; x++) wall(s, x, Z0, x == YX || x == X1 || (x - YX) % 6 == 0);
        for (int z = Z0 + 1; z <= KERB - 1; z++) wall(s, X1, z, (z - Z0) % 6 == 0 || z == KERB - 1);
        for (int z = Z0 + 1; z < HZ0; z++) if (z < Z0 + 5 || z > Z0 + 7) wall(s, YX, z, z == Z0 + 4 || z == Z0 + 8);
        // the shed: the north wall carried up behind it, a pent roof on four posts
        for (int x = YX + 2; x <= X1 - 2; x++) {
            s.fill(x, 4, Z0, x, 5, Z0, ASHLAR);
            s.put(x, 6, Z0, c(SLAB, 0));
            s.put(x, 6, Z0 + 1, c(SH_STAIR, N));
            s.put(x, 5, Z0 + 2, c(SH_STAIR, N));
            s.put(x, 4, Z0 + 3, c(SH_STAIR, N));
            s.put(x, 4, Z0 + 4, c(SH_SLAB, 0));
            s.put(x, 3, Z0 + 3, c(PLANK_STAIR, N, 1));
        }
        for (int x = YX + 2; x <= X1 - 2; x += 6) s.tall("market_stall_post", x, 1, Z0 + 4, S, STANDS, 0, 1, 2);
        s.set("street_woodpile", YX + 3, 1, Z0 + 1, S, 0, STANDS);
        s.set("street_woodpile", YX + 4, 1, Z0 + 1, S, 1, STANDS);
        s.set("market_hay_rack", YX + 9, 1, Z0 + 1, S, 0, LEANS);
        s.set("market_hay_rack", YX + 10, 1, Z0 + 1, S, 0, LEANS);
        for (int x = YX + 13; x <= X1 - 3; x++) s.set(x % 3 == 0 ? "street_barrels" : x % 3 == 1 ? "street_crates" : "street_sacks", x, 1, Z0 + 1, S, x & 1, STANDS);
        s.set("market_sack_barrow", YX + 6, 1, Z0 + 2, S);
        // the loading dock before the cart door, a hoist on it, goods waiting; the carts backed up to it, their shafts to the east
        s.fill(YX, 1, HZC - 3, YX + 1, 1, HZC + 3, PLANKS);
        s.tall("market_hoist", YX + 1, 2, HZC + 3, E, STANDS, 0, 1, 2);
        s.set("street_sacks", YX + 1, 2, HZC - 3, E, 0, STANDS);
        s.set("street_crates", YX, 2, HZC - 3, E, 1, STANDS);
        s.set("street_barrels", YX, 2, HZC + 3, E, 0, STANDS);
        // two wagons in from the lane, goods stacked round them, more barrels and sacks
        wagon(s, YX + 9, HZC - 6, W);
        wagon(s, YX + 9, HZC + 7, W);
        for (int z = HZC - 7; z <= HZC - 5; z++) s.set(z == HZC - 6 ? "street_barrels" : "street_crates", YX + 13, 1, z, W, z & 1, STANDS);
        for (int z = HZC + 6; z <= HZC + 8; z++) s.set(z == HZC + 7 ? "street_sacks" : "street_barrels", YX + 13, 1, z, W, z % 3, STANDS);
        s.set("street_sacks", YX + 6, 1, HZC, E, 1, STANDS);
        s.set("street_crates", YX + 6, 1, HZC + 1, E, 2, STANDS);
        for (int z : new int[] {HZC - 7, HZC + 8}) s.tall("market_lamp_standard", YX + 6, 1, z, N, STANDS, 0, 1, 2);
        cart(s, YX + 3, HZC - 3, E, 0);
        cart(s, YX + 3, HZC + 3, E, 1);
        s.set("street_crates", YX + 1, 1, HZC - 4, E, 0, STANDS);
        s.set("street_crates", YX + 1, 1, HZC + 4, E, 1, STANDS);
        s.set("street_sacks", YX + 2, 1, HZC + 5, E, 2, STANDS);
        // the east wall: stacks, a trough, hitching posts
        for (int z = HZ0; z <= HZ0 + 6; z++) s.set(z % 3 == 0 ? "street_crates" : z % 3 == 1 ? "street_barrels" : "street_sacks", X1 - 1, 1, z, W, z % 3, STANDS);
        s.run("street_trough", X1 - 1, 1, HZC - 1, 3, W, STANDS);
        for (int z : new int[] {HZC - 3, HZC + 3}) s.set("street_hitching_post", X1 - 2, 1, z, W);
        for (int z = HZ1 - 6; z <= HZ1; z++) s.set(z % 2 == 0 ? "street_barrels" : "street_crates", X1 - 1, 1, z, W, z % 3, STANDS);
        for (int z : new int[] {HZC - 5, HZC + 5}) s.run("market_wall_awning", HX1 + 1, 7, z - 1, 3, E, LEANS);
        lamp(s, YX + 10, HZ0 + 2, false);
        lamp(s, YX + 10, HZ1 - 2, false);
        lamp(s, X1 - 2, KERB - 2, true);
        s.set("street_wall_lantern", YX + 1, 4, Z0 + 4, E, 0, LEANS);
    }

    /** The yard's wall: a dressed course, two of stone, a coping slab; its piers a course higher. */
    private static void wall(CapitalMarketShape s, int x, int z, boolean pier) {
        s.put(x, 1, z, DRESSED);
        s.fill(x, 2, z, x, pier ? 4 : 3, z, ASHLAR);
        s.put(x, pier ? 5 : 4, z, c(SLAB, 0));
    }

    // ------------------------------------------------------------------------------------------------ trees

    private static void clump(List<int[]> leaves, int x, int y, int z, double rx, double ry, int wood, int salt) {
        int R = (int) Math.ceil(rx), H = (int) Math.ceil(ry);
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++)
                for (int dy = -H; dy <= H; dy++)
                    if (dx * dx / (rx * rx) + dz * dz / (rx * rx) + dy * dy / (ry * ry) + (h(x + dx * 7 + dy * 3, z + dz * 5 - dy, salt) - 0.5) * 0.5 <= 1) leaves.add(new int[] {x + dx, y + dy, z + dz, wood});
    }

    /** A street tree as the Great Square's: a bole going straight into its pit, four short boughs inside the crown, a full crown. */
    static void tree(CapitalMarketShape s, int x, int y, int z, int wood, int t, double r, int salt) {
        List<int[]> leaves = new ArrayList<>(), logs = new ArrayList<>();
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int dy = 1; dy <= t + 2; dy++) logs.add(new int[] {x, y + dy, z, 0, 0});
        for (int i = 0; i < 4; i++) {
            int d = (i + salt) & 3, px = x, py = y + t + i % 2, pz = z, len = 1 + i % 2;
            for (int k = 1; k <= len; k++) {
                px += dirs[d][0];
                pz += dirs[d][1];
                logs.add(new int[] {px, py, pz, dirs[d][0] != 0 ? 1 : 2, 1});
                if (k >= 2) {
                    py++;
                    logs.add(new int[] {px, py, pz, 0, 1});
                }
            }
            clump(leaves, px, py + 1, pz, r * 0.8, r * 0.6, wood, salt + i);
        }
        clump(leaves, x, y + t + 2, z, r * 0.75, r * 0.5, wood, salt + 9);
        clump(leaves, x, y + t + 3 + (int) (r * 0.5), z, r * 0.6, r * 0.45, wood, salt + 11);
        for (int[] p : leaves) s.put(p[0], p[1], p[2], c(LEAF, p[3]));
        for (int[] p : logs) s.put(p[0], p[1], p[2], c(LOG, p[3], wood) | p[4] << 16);
    }
}
