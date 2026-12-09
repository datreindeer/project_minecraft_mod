package com.mechanical.capital;

import static com.mechanical.capital.CapitalOrdersShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * What lies round the Order Hall (docs/capital-plan.md, "Order Hall: bygget"), as pure geometry like
 * {@link CapitalOrdersShape}: the forecourt toward the Great Square with its pale band to the great door, the notice post,
 * benches and lamps; the couriers' yard east of the hall with the handcart at their door; the lanes west and south.
 */
final class CapitalOrdersGrounds {
    /** The plot's bounds: west, north, south, and its east edge as far as the square and the streets leave it ({@link #east}). */
    static final int GX0 = -134, GX1 = -88, GZ0 = 166, GZ1 = 209;
    /** Per row from GZ0: the first plan x east of the plot (the Great Square's edge, then the house land up to GX1). */
    private static final int[] EDGE = {-121, -120, -119, -118, -117, -115, -98, -98, -98, -98, -98, -98, -98, -98, -98, -97, -94, -91};

    private CapitalOrdersGrounds() {}

    /** The last plan x of the plot on row z. */
    static int east(int z) {
        int i = z - GZ0;
        return i >= 0 && i < EDGE.length ? EDGE[i] - 1 : GX1;
    }

    static boolean plot(int x, int z) {
        return x >= GX0 && z >= GZ0 && z <= GZ1 && x <= east(z);
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("order paving", GX0, GZ0, GX1, GZ1, CapitalOrdersGrounds::paving));
        l.add(new Piece("order forecourt", GX0, GZ0, GX1, Z0 - 1, CapitalOrdersGrounds::forecourt));
        l.add(new Piece("order yard", X1 + 1, Z0, GX1, GZ1, CapitalOrdersGrounds::yard));
        l.add(new Piece("order lanes", GX0, Z0, GX1, GZ1, CapitalOrdersGrounds::lanes));
        return l;
    }

    /** The ground at (x, z): a pale band from the square to the great door, flags before the front, cobbles round the house and in the yard; edges ragged. */
    static int pave(int x, int z) {
        double n = h(x, z, 91), m = h(x, z, 93);
        if (inside(x, z) || x >= X0 && x <= X1 && z >= Z0 && z <= Z1) return STONE;
        int e = east(z) - x; // how far in from the square or the street
        if (z < Z0) { // the forecourt
            int d = Math.abs(x - XC);
            if (d <= 2 || d == 3 && n < 0.55 || d == 4 && n < 0.15) return c(FLOOR, z == Z0 - 1 || d == 2 && z % 3 == 0 ? 1 : 0);
            if (e <= 0 || e == 1 && n < 0.5) return c(COBBLE, 2);
            return n < 0.12 ? c(COBBLE, 1) : c(FLAG, z > Z0 - 4 || m < 0.5 ? 1 : 2);
        }
        if (x > X1) { // the couriers' yard: cobbles, worn bare where the cart turns, a flagged path along the hall
            if (x <= X1 + 2) return n < 0.2 ? c(COBBLE, 1) : c(FLAG, 1);
            double dc = Math.hypot(x + 102, z - 200);
            if (dc < 4 && m < 0.35 || m < 0.06) return COARSE;
            return c(COBBLE, e <= 1 ? 2 : n < 0.6 ? 1 : 2);
        }
        return n < 0.1 ? COARSE : c(COBBLE, n < 0.6 ? 1 : 2); // the lanes
    }

    private static void paving(CapitalOrdersShape s) {
        for (int x = GX0; x <= GX1; x++) for (int z = GZ0; z <= GZ1; z++) if (plot(x, z)) s.put(x, 0, z, pave(x, z));
    }

    /** A street lamp post four cells high at (x, z). */
    static void lamp(CapitalOrdersShape s, int x, int z) {
        s.tall("street_lamp_post", x, 1, z, N, STANDS, 0, 1, 1, 2);
    }

    /** A linden: its trunk in a pit of dark flags, a round crown. */
    private static void linden(CapitalOrdersShape s, int x, int z) {
        for (int[] d : DIR) s.put(x + d[0], 0, z + d[1], c(FLOOR, 1));
        s.put(x, 0, z, COARSE);
        s.fill(x, 1, z, x, 4, z, LOG);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                for (int y = 4; y <= 7; y++) {
                    double r = Math.sqrt(dx * dx + dz * dz + (y - 5.5) * (y - 5.5) * 1.6);
                    if ((dx != 0 || dz != 0 || y > 4) && r <= 2.6 - h(x + dx, z + dz * 7 + y, 97) * 0.6) s.put(x + dx, y, z + dz, LEAF);
                }
    }

    /** The forecourt: lamps in a line either side of the band, the notice post, benches under the front, planters at the door. */
    private static void forecourt(CapitalOrdersShape s) {
        for (int x : new int[] {XC - 6, XC + 6}) lamp(s, x, 172);
        lamp(s, -131, 172);
        lamp(s, -103, 173);
        s.tall("order_notice_post", -125, 1, 171, N, STANDS, 0, 1);
        run2(s, "order_bench", -127, 174, 3, N);
        run2(s, "order_bench", -109, 174, 3, N);
        for (int x : new int[] {XC - 4, XC + 4}) s.set("street_planter", x, 1, Z0 - 1, N, 1, STANDS);
        s.set("street_barrels", -101, 1, 174, N, 1, STANDS);
    }

    private static void run2(CapitalOrdersShape s, String what, int x, int z, int n, int facing) {
        s.run(what, x, 1, z, n, facing, STANDS);
    }

    /**
     * The couriers' yard: the handcart at their door with sacks and parcels round it, a second cart waiting, a trough and a
     * hitching post, crates, two lindens, lamps in a line.
     */
    private static void yard(CapitalOrdersShape s) {
        s.set("order_courier_cart", -103, 1, 200, E, 0, STANDS);
        s.set("order_courier_cart", -102, 1, 200, E, 1, STANDS);
        s.set("order_mail_sacks", -104, 1, 202, E);
        s.set("order_parcels", -104, 1, 198, E, 0, STANDS);
        s.set("order_parcels", -103, 1, 198, S, 2, STANDS);
        s.set("street_handcart", -100, 1, 186, S, 1, STANDS);
        s.set("street_trough", -96, 1, 206, N, 0, STANDS);
        s.set("street_hitching_post", -98, 1, 206, N, 0, STANDS);
        s.set("street_crates", -104, 1, 190, E, 0, STANDS);
        s.set("street_crates", -104, 1, 191, E, 2, STANDS);
        s.set("street_barrels", -104, 1, 204, E, 0, STANDS);
        linden(s, -95, 184);
        linden(s, -95, 196);
        for (int z : new int[] {180, 190, 202}) lamp(s, -100, z);
    }

    /** The lanes: a lamp at each end of the west lane, one in the south lane, crates by the south wall. */
    private static void lanes(CapitalOrdersShape s) {
        lamp(s, -131, 186);
        lamp(s, -131, 200);
        lamp(s, -112, 208);
        s.set("street_crates", -127, 1, 207, N, 1, STANDS);
    }
}
