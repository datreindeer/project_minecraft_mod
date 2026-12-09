package com.mechanical.capital;

import static com.mechanical.capital.CapitalBankShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * What lies round the Bank's house (docs/capital-plan.md, "Bank: bygget"), as pure geometry like {@link CapitalBankShape}:
 * the granite forecourt down to the castle road with its bollards, lamps and two lindens; the lanes north and west; the
 * walled yard to the south where a strongbox cart is unloaded at the side door.
 */
final class CapitalBankGrounds {
    /** The plot's bounds: west, north, south; its east edge follows the castle road ({@link #east}). */
    static final int GX0 = -164, GZ0 = 43, GZ1 = 83;
    /** The yard: its walls (south z, west x, east x with the gate in it). */
    static final int YZ = 83, YW = -157, YE = -127;

    private CapitalBankGrounds() {}

    /** The last plan x of the plot on row z: the castle road's west edge, which runs south-east past the front. */
    static int east(int z) {
        return z <= 74 ? -114 + Math.floorDiv((z - 50) * 3, 5) - (z >= 65 ? 1 : 0) : -102 - (7 * (z - 75) + 3) / 4; // off the road's ramp from z 65
    }

    static boolean plot(int x, int z) {
        return x >= GX0 && z >= GZ0 && z <= GZ1 && x <= east(z);
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("bank paving", GX0, GZ0, -99, GZ1, CapitalBankGrounds::paving));
        l.add(new Piece("bank forecourt", X1 + 1, GZ0, -99, GZ1, CapitalBankGrounds::forecourt));
        l.add(new Piece("bank lanes", GX0, GZ0, X1, GZ1, CapitalBankGrounds::lanes));
        l.add(new Piece("bank yard", YW, Z1 + 1, YE, YZ, CapitalBankGrounds::yard));
        return l;
    }

    /** The ground at (x, z): granite flags before the front, a pale band to the door, cobbles round the house, the yard's setts; edges ragged. */
    static int pave(int x, int z) {
        double n = h(x, z, 71), m = h(x, z, 73);
        int e = east(z) - x; // how far in from the road
        if (e <= 0) return n < 0.5 ? c(COBBLE, 2) : c(FLAG, 1); // the kerb frays into the road
        if (x > X1 && z >= Z0 - 1 && z <= Z1 + 1) { // the forecourt
            if (Math.abs(z - ZC) <= 2 && x <= PX1 + 9 || Math.abs(z - ZC) == 3 && x <= PX1 + 6 && n < 0.5) return c(PAVE, 0); // the pale band up to the steps
            return e == 1 && n < 0.4 ? c(FLAG, 1) : c(PAVE, 1);
        }
        if (z > Z1 && z < YZ && x > YW && x < YE) return m < 0.12 ? COARSE : c(COBBLE, 1); // the yard
        if (x < X0 - 1 || z < Z0 - 1) return n < 0.12 ? COARSE : c(COBBLE, n < 0.6 ? 1 : 2); // the lanes
        return c(FLAG, 1); // the house's apron
    }

    private static void paving(CapitalBankShape s) {
        for (int x = GX0; x <= -99; x++) for (int z = GZ0; z <= GZ1; z++) if (plot(x, z)) s.put(x, 0, z, pave(x, z));
    }

    /** A bronze lamp standard, three cells high, at (x, z). */
    static void lamp(CapitalBankShape s, int x, int z) {
        s.tall("bank_lamp_standard", x, 1, z, N, STANDS, 0, 1, 2);
    }

    /** A linden in a granite pit: its trunk, a round crown, the pit's kerb. */
    private static void linden(CapitalBankShape s, int x, int z) {
        for (int[] d : DIR) s.put(x + d[0], 0, z + d[1], c(PAVE, 0));
        s.put(x, 0, z, COARSE);
        s.fill(x, 1, z, x, 4, z, LOG);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                for (int y = 4; y <= 7; y++) {
                    double r = Math.sqrt(dx * dx + dz * dz + (y - 5.5) * (y - 5.5) * 1.6);
                    if ((dx != 0 || dz != 0 || y > 4) && r <= 2.6 - h(x + dx, z + dz * 7 + y, 77) * 0.6) s.put(x + dx, y, z + dz, LEAF);
                }
    }

    /** The forecourt: bollards along the road with gaps for the way in, lamp standards either side of the steps and at the corners, two lindens. */
    private static void forecourt(CapitalBankShape s) {
        for (int z = Z0 + 1; z <= Z1 - 1; z += 3) {
            if (Math.abs(z - ZC) <= 4) continue;
            int x = east(z) - 1;
            if (x > X1 + 1) s.set("bank_bollard", x, 1, z, E);
        }
        lamp(s, PX1 + 4, COLS[0] - 1);
        lamp(s, PX1 + 4, COLS[3] + 1);
        lamp(s, X1 + 2, Z0);
        lamp(s, X1 + 2, Z1);
        linden(s, -121, 50);
        linden(s, -117, 74);
    }

    /** The lanes: a lamp at the north-west corner and one at the north-east, crates and a trough by the west wall. */
    private static void lanes(CapitalBankShape s) {
        lamp(s, X0 - 2, Z0 - 2);
        lamp(s, -140, Z0 - 2);
        s.set("street_trough", X0 - 2, 1, 66, E, 0, STANDS);
        s.set("street_crates", X0 - 2, 1, 58, E, 1, STANDS);
    }

    /** The yard: rusticated walls with a coping, gate piers with urns, the strongbox cart at the side door with boxes going in, a trough, a hitching post, crates, a lamp. */
    private static void yard(CapitalBankShape s) {
        for (int x = YW; x <= YE; x++) wall(s, x, YZ);
        for (int z = Z1 + 1; z < YZ; z++) {
            wall(s, YW, z);
            if (z == Z1 + 1 || z == YZ - 1) { // the gate piers
                s.fill(YE, 1, z, YE, 3, z, RUSTIC);
                s.put(YE, 4, z, DRESSED);
                s.set("bank_urn", YE, 5, z, E);
            }
        }
        s.fill(YE, 1, YZ, YE, 3, YZ, RUSTIC);
        s.put(YE, 4, YZ, DRESSED);
        // the cart, its shafts toward the gate, boxes on the cobbles between it and the side door
        s.set("bank_strong_cart", -147, 1, 80, E, 0, STANDS);
        s.set("bank_strong_cart", -148, 1, 80, E, 1, STANDS);
        s.set("bank_strongbox", -150, 1, 79, S);
        s.set("bank_strongbox", -149, 1, 81, S);
        s.set("street_hitching_post", -143, 1, 82, N, 0, STANDS);
        s.set("street_trough", -141, 1, 82, N, 0, STANDS);
        s.set("street_crates", -155, 1, 82, N, 0, STANDS);
        s.set("street_crates", -156, 1, 81, E, 2, STANDS);
        lamp(s, -145, 82); // over the unloading, and one by the side door
        lamp(s, -153, 82);
    }

    /** The yard wall: rusticated to y 2 under a dressed coping slab. */
    private static void wall(CapitalBankShape s, int x, int z) {
        s.fill(x, 1, z, x, 2, z, RUSTIC);
        s.put(x, 3, z, c(SLAB, 0, 0));
    }
}
