package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalNoblesShape.*;

import java.util.List;

/**
 * What lies round the noble quarter's mansions (docs/capital-plan.md, "Noble quarter: bygget"), pure geometry like
 * {@link CapitalNoblesShape}: the ground (the square's pale paving banded with setts round the fountain and along its
 * edges, fraying to trodden ground where it meets the street; the lane between the two northern houses); and what stands on
 * the square: the fountain in its basin, the founder's statue on its plinth at the west end, the lime avenue, benches
 * under the limes, lamp posts, flower beds, a sedan chair and a hired carriage waiting.
 */
final class CapitalNoblesGrounds {
    private CapitalNoblesGrounds() {}

    /** The fountain's middle on the square, the statue's. */
    static final int FX = -505, FZ = -250, TX = -525;

    /** The square's east end at row z: it follows the street as that slants east. */
    static int squareEnd(int z) {
        return SX1 + (z - SZ0) / 6;
    }

    static boolean square(int x, int z) {
        return z >= SZ0 && z <= SZ1 && x >= SX0 && x <= squareEnd(z);
    }

    static boolean plot(int x, int z) {
        return z >= Z0 && z < SZ0 && x >= X0 && x <= -485 || square(x, z) || z > SZ1 && z <= Z1 && x >= -526 && x <= -479;
    }

    static List<Piece> pieces() {
        return List.of(new Piece("nobles ground", X0, Z0, X1, Z1, CapitalNoblesGrounds::paving));
    }

    static List<Piece> outside() {
        return List.of(new Piece("nobles square", SX0, SZ0, X1, SZ1, CapitalNoblesGrounds::furnish));
    }

    /** The lime avenue's two rows and the trees in them: clear of the gates, the fountain and the statue. */
    static final int[] ROWS = {-256, -244};

    static boolean tree(int x, int z) {
        int[] gates = z == ROWS[0] ? new int[] {-521, -496} : new int[] {-514, -490};
        for (int g : gates) if (Math.abs(x - g) < 4) return false;
        return Math.hypot(x - FX, z - FZ) >= 6.5 && Math.abs(x - TX) >= 5 && x <= squareEnd(z) - 3;
    }

    static double basin(int x, int z) {
        return Math.hypot(x - FX, z - FZ);
    }

    /** The ground at (x, z). */
    static int ground(int x, int z) {
        double n = h(x, z, 611);
        if (square(x, z)) {
            int end = squareEnd(z);
            if (x >= end - 1 && n < (x == end ? 0.75 : 0.4)) return n < 0.2 ? COARSE : TROD; // fraying into the street
            int tx = Math.round((x + 520) / 5f) * 5 - 520;
            for (int r : ROWS)
                if (Math.abs(z - r) <= 1) return Math.abs(x - tx) <= 1 && tree(tx, r) ? (n < 0.2 ? COARSE : GRASS) : LGRAVEL; // the limes' gravel walk, a plat of turf round each
            double b = basin(x, z);
            if (b < 4.3) return b < 3.2 ? WATER : c(NDR, 0);
            // the compass round the fountain: a red ring, a dark one, eight points out to a dark outer ring
            if (b < 5.6) return SQRED;
            if (b < 6.4 || b >= 9.0 && b < 9.8) return SETT;
            int dx = x - FX, dz = z - FZ;
            if (b < 9.0) return dx == 0 || dz == 0 ? SETT : Math.abs(dx) == Math.abs(dz) ? SQRED : PALE;
            // the border: a dark band and a red one inside it; worn flags along the edges and before the gates
            int edge = Math.min(Math.min(z - SZ0, SZ1 - z), x - SX0);
            if (edge == 0) return SETT;
            if (edge == 1) return SQRED;
            for (int g : new int[] {-521, -496, -514, -490}) if (Math.abs(x - g) <= 1 && edge <= 3) return c(FLAG, 2);
            if (edge <= 3 && n < 0.3) return c(FLAG, 1);
            if (z == FZ || Math.floorMod(x - FX, 6) == 0) return SETT; // the inlaid lines
            return PALE;
        }
        if (x == LANE && z < SZ0) return n < 0.3 ? COARSE : z <= Z0 + 1 || n > 0.8 ? GRASS : TROD; // the lane between the northern houses
        return GRASS; // under the mansions' pieces, which lay their own
    }

    private static void paving(CapitalCraftsShape s) {
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) if (plot(x, z)) s.put(x, 0, z, ground(x, z));
    }

    /**
     * The square: the fountain on its pedestal in the basin, the kerb round it, flower beds at its corners; the founder's
     * statue on its stepped plinth with urns; the limes in their two rows, benches and lamp posts between them; the sedan
     * chair and its bearers' rest by Sorel's gate; a hired carriage by the street.
     */
    private static void furnish(CapitalCraftsShape s) {
        // the fountain: the pedestal, the piece on it, the kerb at the basin's rim
        s.put(FX, 0, FZ, NDR);
        s.set("fountain", FX, 1, FZ, N, 0, STANDS);
        s.set("fountain", FX, 2, FZ, N, 1, FREE);
        for (int x = FX - 5; x <= FX + 5; x++)
            for (int z = FZ - 5; z <= FZ + 5; z++) {
                double b = basin(x, z);
                if (b >= 3.2 && b < 4.3) s.put(x, 1, z, c(NDSLAB, 0));
            }
        for (int[] q : new int[][] {{FX - 5, FZ - 4}, {FX + 5, FZ - 4}, {FX - 5, FZ + 4}, {FX + 5, FZ + 4}}) s.set("flower_bed", q[0], 1, q[1], N, Math.floorMod(q[0] + q[1], 4), STANDS);
        // the statue: a stepped plinth, the founder two cells tall on it, urns at its corners
        for (int x = TX - 1; x <= TX + 1; x++) for (int z = FZ - 1; z <= FZ + 1; z++) s.put(x, 1, z, x == TX && z == FZ ? NDR : c(NDSTAIR, x < TX ? E : x > TX ? W : z < FZ ? S : N, 0));
        for (int x = TX - 1; x <= TX + 1; x += 2) for (int z = FZ - 1; z <= FZ + 1; z += 2) s.put(x, 1, z, NDR);
        s.put(TX, 2, FZ, NDR);
        s.set("statue", TX, 3, FZ, E, 0, STANDS);
        s.set("statue", TX, 4, FZ, E, 1, FREE);
        for (int x = TX - 1; x <= TX + 1; x += 2) for (int z = FZ - 1; z <= FZ + 1; z += 2) s.set("urn", x, 2, z, N, Math.floorMod(x + z, 4), STANDS);
        // the limes, the benches under them looking in, lamp posts
        for (int r : ROWS)
            for (int x = -520; x <= -480; x += 5) if (tree(x, r)) CapitalInnGrounds.tree(s, x, r, 0, 4, 2.3, x * 7 + r);
        for (int x : new int[] {-513, -498, -488}) if (!tree(x, ROWS[0])) s.set("garden_bench", x, 1, ROWS[0] + 1, S, 0, STANDS);
        for (int x : new int[] {-518, -508, -498}) if (!tree(x, ROWS[1])) s.set("garden_bench", x, 1, ROWS[1] - 1, N, 0, STANDS);
        for (int[] l : new int[][] {{-518, ROWS[0]}, {-503, ROWS[0] + 1}, {-493, ROWS[0]}, {-523, ROWS[1]}, {-507, ROWS[1] - 1}, {-493, ROWS[1]}, {SX0 + 1, FZ - 4}, {SX0 + 1, FZ + 4},
                {FX - 7, FZ - 3}, {FX - 7, FZ + 3}, {FX + 7, FZ - 3}, {FX + 7, FZ + 3}})
            CapitalPrisonShape.stack(s, "lamp_post", l[0], 1, l[1], N, 0, 1, 2);
        // the sedan chair resting by Sorel's gate, a hired carriage by the street
        s.set("nobles_sedan_chair", -494, 1, -246, W, 0, STANDS);
        s.set("stables_carriage", -488, 1, -259, S, 0, STANDS);
        s.set("stables_carriage", -488, 1, -258, S, 1, STANDS);
    }
}
