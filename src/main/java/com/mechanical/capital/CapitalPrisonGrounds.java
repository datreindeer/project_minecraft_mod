package com.mechanical.capital;

import static com.mechanical.capital.CapitalBarracksShape.GRASS;
import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalPrisonShape.*;

import java.util.List;

/**
 * What lies round the gaol's buildings (docs/capital-plan.md, "Prison: bygget"), pure geometry like
 * {@link CapitalPrisonShape}: the ground (the street's verge outside the curtain with flags before the gate, the narrow
 * flagged court between the gatehouse and the keep, the side courts of trodden earth with turf at the walls, the exercise
 * yard with its ring worn into the ground round the well); and what stands in them: the cart shed and the stores, the
 * warden's planters and the washing lines in the courts; in the yard the well, the pump and trough, the stocks and the
 * pillory on their dais, the gallows platform in the far corner, the guards' shelter with benches and a brazier, lamps.
 */
final class CapitalPrisonGrounds {
    private CapitalPrisonGrounds() {}

    /** The little forecourt across the street from the gate, kept clear of houses so the gate is seen square on. */
    static final int FX0 = -157, FX1 = -139, FZ0 = 444, FZ1 = 451;

    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1 || x >= FX0 && x <= FX1 && z >= FZ0 && z <= FZ1;
    }

    static List<Piece> pieces() {
        return List.of(new Piece("prison ground", X0, Z0, X1, Z1, CapitalPrisonGrounds::paving));
    }

    static List<Piece> outside() {
        return List.of(new Piece("prison courts", X0, Z0, X1, Z1, CapitalPrisonGrounds::courts), new Piece("prison yard", X0, IZ, X1, Z1, CapitalPrisonGrounds::yard),
                new Piece("prison forecourt", FX0, FZ0, FX1, FZ1, CapitalPrisonGrounds::forecourt));
    }

    /** The exercise ring round the well: its middle and half-axes. */
    static final double RX = -126, RZ = 499.5, AX = 21, AZ = 5.2;

    /** How far (x, z) lies out along the ring's ellipse (1 on its line). */
    static double ring(int x, int z) {
        return Math.hypot((x - RX) / AX, (z - RZ) / AZ);
    }

    /** How far (x, z) lies from the nearest wall the courts and the yard run up against (99 if far). */
    static int fromWall(int x, int z) {
        int d = Math.min(Math.min(x - WX0, WX1 - x), Math.min(z - WZ0, WZ1 - z));
        if (z > IZ) d = Math.min(d, z - IZ);
        else if (x < KX0 || x > KX1 || z < KZ0) d = Math.min(d, Math.abs(z - IZ));
        if (z >= KZ0 - 1 && z <= KZ1 + 1) d = Math.min(d, x < KX0 ? KX0 - x : x > KX1 ? x - KX1 : 0);
        if (x >= KX0 - 1 && x <= KX1 + 1) d = Math.min(d, z < KZ0 ? KZ0 - z : z > KZ1 ? z - KZ1 : 0);
        return Math.max(d, 0);
    }

    /** The ground at (x, z). */
    static int ground(int x, int z) {
        double n = h(x, z, 401), m = CapitalBarracksGrounds.noise(x, z, 4, 402), g = CapitalBarracksGrounds.noise(x, z, 5, 403);
        if (x == X0 || x == X1 || z == Z0 || z == Z1) { // the verge outside the curtain, flags before the gate
            if (z == Z0 && x >= PX0 - 3 && x <= PX1 + 3) return c(FLAG, x >= PX0 - 1 && x <= PX1 + 1 || n < 0.5 ? 2 : 1);
            return n < 0.35 ? COARSE : GRASS;
        }
        if (z >= GZ1 + 1 && z < KZ0 && x >= PX0 - 3 && x <= PX1 + 2) return c(FLAG, x >= PX0 - 1 && x <= PX1 || n < 0.4 ? 2 : 1); // gate to keep door
        if (z > IZ) return yardGround(x, z, n, m, g);
        int w = fromWall(x, z);
        int p = path(x, z);
        if (p == 0 || p == 1 && n > 0.45) return n < 0.08 ? COARSE : TROD;
        if (x >= -101 && x <= -89 && z >= 462 && z <= 471) return g > 0.3 || n < 0.5 ? GRASS : COARSE; // the warden's planters stand on turf
        if (w <= 1) return n < 0.35 ? COARSE : GRASS;
        if (w == 2) return g > 0.4 ? GRASS : n < 0.4 ? COARSE : TROD;
        if (g > 0.72 && n < 0.8) return GRASS;
        if (m < 0.22 && n < 0.7 || n < 0.05) return COARSE;
        return TROD;
    }

    /** The yard: flags out of the keep's door to the ring and round the well, the ring worn into bare earth, turf inside it and at the walls. */
    private static int yardGround(int x, int z, double n, double m, double g) {
        int door = CX + 4 * YK + 1;
        if (z <= KZ1 + 4 && Math.abs(x - door) <= 1 + (z == KZ1 + 1 ? 1 : 0)) return c(FLAG, Math.abs(x - door) == 0 || n < 0.5 ? 2 : 1);
        if (x >= -160 && x <= -153 && z >= 495 && z <= 500) return c(FLAG, n < 0.6 ? 1 : 0); // under the stocks' dais
        if (x >= -102 && x <= -93 && z >= 496 && z <= 503) return n < 0.45 ? c(FLAG, 1) : COARSE; // worn flags and packed earth under and round the gallows
        double r = ring(x, z);
        if (r < 0.22) return c(FLAG, r < 0.12 ? 1 : n < 0.5 ? 1 : 0); // round the well
        if (Math.abs(r - 1) < 0.1 || Math.abs(r - 1) < 0.17 && n > 0.35) return n < 0.06 ? COARSE : TROD; // worn round by the walkers
        if (Math.abs(r - 1) < 0.24 && n > 0.6) return COARSE;
        int w = fromWall(x, z);
        if (w <= 1) return n < 0.3 ? COARSE : GRASS;
        if (r < 1) return g > 0.25 || n < 0.6 ? GRASS : COARSE; // the turf inside the ring, few feet cross it
        if (w == 2) return g > 0.35 ? GRASS : n < 0.5 ? COARSE : TROD;
        if (m < 0.25 && n < 0.6) return COARSE;
        return g > 0.7 ? GRASS : TROD;
    }

    /** The ways trodden through the courts, each a line x0, z0, x1, z1: round the keep, to the yard gates, to the cart shed and the stores. */
    static final int[][] PATHS = {{-145, 471, -100, 471}, {-152, 471, -152, 482}, {IGW, 476, IGW, 483}, {-157, 476, -152, 476}, {-125, 464, -125, 471},
            {-100, 471, -100, 483}, {IGE, 476, IGE, 483}, {-100, 476, -95, 476}, {-137, 461, -137, 471}};

    /** How far (x, z) lies off the nearest way's middle line (99 if far). */
    static int path(int x, int z) {
        int best = 99;
        for (int[] l : PATHS) {
            int dx = x < Math.min(l[0], l[2]) ? Math.min(l[0], l[2]) - x : x > Math.max(l[0], l[2]) ? x - Math.max(l[0], l[2]) : 0;
            int dz = z < Math.min(l[1], l[3]) ? Math.min(l[1], l[3]) - z : z > Math.max(l[1], l[3]) ? z - Math.max(l[1], l[3]) : 0;
            best = Math.min(best, Math.max(dx, dz));
        }
        return best;
    }

    /** The forecourt: worn flags fraying into the street's earth at its edges, a mounting block, a lamp, a bench. */
    private static void forecourt(CapitalCraftsShape s) {
        for (int x = FX0; x <= FX1; x++)
            for (int z = FZ0; z <= FZ1; z++) {
                double n = h(x, z, 404);
                int edge = Math.min(Math.min(x - FX0, FX1 - x), z - FZ0);
                s.put(x, 0, z, edge == 0 && n < 0.5 || z == FZ1 && n < 0.3 ? TROD : c(FLAG, Math.abs(x + 148) <= 1 || n < 0.4 ? 2 : n < 0.8 ? 1 : 0));
            }
        s.set("mounting_block", -153, 1, 449, E, 0, STANDS);
        stack(s, "street_lamp_post", -143, 1, 448, N, 0, 1, 1, 2);
        stack(s, "street_lamp_post", -153, 1, 446, N, 0, 1, 1, 2);
        run(s, "street_bench", -147, 1, FZ0, 2, true, S, STANDS);
        s.set("street_barrels", -156, 1, FZ0, S, 0, STANDS);
    }

    private static void paving(CapitalCraftsShape s) {
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) s.put(x, 0, z, ground(x, z));
    }

    /** The street lamps: in the courts and round the yard. */
    static final int[][] LAMPS = {{-160, 472}, {-160, 482}, {-136, 472}, {-112, 472}, {-92, 466}, {-92, 482}, {-104, 462}, {-128, 466},
            {-160, 490}, {-160, 504}, {-146, 494}, {-106, 494}, {-126, 506}, {-92, 490}, {-92, 504}, {-139, 492}, {-113, 492}};

    /**
     * The courts: the cart shed against the north curtain (a lean-to of brown tiles on oak posts, the gaol's cart, hay,
     * wood), the stores by the gatehouse's back, the warden's planters and bench in the north-east corner, washing lines
     * in the east court, barrels and a pump; lamps.
     */
    private static void courts(CapitalCraftsShape s) {
        for (int[] l : LAMPS) if (l[1] < IZ) stack(s, "street_lamp_post", l[0], 1, l[1], N, 0, 1, 1, 2);
        // the cart shed
        int x0 = -134, x1 = -120;
        for (int x = x0; x <= x1; x++) {
            s.put(x, 3, 463, c(TSTAIR, UMBER, N, 0));
            s.put(x, 3, 462, c(TILE, UMBER));
            s.put(x, 4, 462, c(TSTAIR, UMBER, N, 0));
            s.put(x, 4, 461, c(TILE, UMBER));
            s.put(x, 4, 460, c(TILE, UMBER));
            s.put(x, 5, 461, c(TSTAIR, UMBER, N, 0));
            s.put(x, 5, 460, c(TSLAB, UMBER, 0));
        }
        for (int x : new int[] {x0, -127, x1}) for (int y = 1; y <= 2; y++) s.put(x, y, 463, c(BEAM, 0));
        s.set("market_cart", -130, 1, 461, E, 0, STANDS); // the gaol's cart, its shafts down
        s.set("market_cart", -131, 1, 461, E, 1, STANDS);
        s.set("hay", -128, 1, 460, S, 0, STANDS);
        s.set("hay", -128, 1, 461, S, 1, STANDS);
        s.set("street_woodpile", -125, 1, 460, S, 0, STANDS);
        s.set("street_woodpile", -124, 1, 460, S, 1, STANDS);
        s.set("street_woodpile", -123, 1, 460, S, 2, STANDS);
        s.set("street_crates", -121, 1, 460, S, 0, STANDS);
        s.set("street_sacks", -121, 1, 461, S, 0, STANDS);
        s.set("market_lantern", -127, 2, 462, N, 1, HUNG);
        // the stores behind the gatehouse, on its west and east
        s.set("street_barrels", -156, 1, 470, S, 0, STANDS);
        s.set("street_crates", -155, 1, 470, S, 1, STANDS);
        s.set("street_barrels", -140, 1, 470, S, 1, STANDS);
        s.set("street_handcart", -139, 1, 471, W, 0, STANDS);
        // the west court: a woodpile on the curtain, a bench, barrels
        for (int z = 474; z <= 477; z++) s.set("street_woodpile", -164, 1, z, E, z - 474, STANDS);
        run(s, "street_bench", -154, 1, 478, 2, false, W, STANDS);
        s.set("street_barrels", -164, 1, 481, E, 2, STANDS);
        s.set("street_crates", -163, 1, 482, E, 0, STANDS);
        // the warden's planters and bench in the north-east corner, the pump and the trough
        for (int x = -100; x <= -90; x += 2) for (int z : new int[] {463, 467}) s.set("street_planter", x, 1, z, N, (x + z) & 3, STANDS);
        run(s, "street_bench", -96, 1, 470, 2, true, N, STANDS);
        s.set("street_pump", -112, 1, 460, S, 0, STANDS);
        run(s, "street_trough", -111, 1, 460, 2, true, S, STANDS);
        // washing lines in the east court
        for (int z : new int[] {477, 481}) {
            for (int x : new int[] {-101, -89}) {
                s.set("craft_line_post", x, 1, z, N, 0, STANDS);
                s.set("craft_line_post", x, 2, z, N, 1, FREE);
                s.set("craft_line_post", x, 3, z, N, 1, FREE);
                s.set("craft_line_post", x, 4, z, N, 2, FREE);
            }
            for (int x = -100; x <= -90; x++) s.set("craft_washing_line", x, 4, z, N, 1 + Math.floorMod(x + z, 3), FREE);
        }
        s.set("street_barrels", -88, 1, 474, W, 0, STANDS);
    }

    /**
     * The exercise yard: the well in the middle of the worn ring, the pump and trough by the keep's wall, the stocks and the
     * pillory on a dais in the west, the gallows platform in the east corner (timber, steps, two posts and the beam; no rope),
     * the guards' shelter on the south curtain with benches and a brazier, a bench by the door, lamps.
     */
    private static void yard(CapitalCraftsShape s) {
        for (int[] l : LAMPS) if (l[1] > IZ) stack(s, "street_lamp_post", l[0], 1, l[1], N, 0, 1, 1, 2);
        stack(s, "street_well", (int) RX, 1, (int) RZ, N, 0, 1);
        s.set("street_pump", -121, 1, KZ1 + 2, S, 0, STANDS);
        run(s, "street_trough", -120, 1, KZ1 + 2, 2, true, S, STANDS);
        run(s, "street_bench", -131, 1, KZ1 + 2, 2, true, S, STANDS);
        // the dais of the stocks and the pillory: dressed stone a step high, a step along its front
        for (int x = -159; x <= -154; x++) {
            for (int z = 496; z <= 497; z++) s.put(x, 1, z, COPING);
            s.put(x, 1, 498, c(CSTAIR, N, 0));
        }
        s.set("stocks", -158, 2, 496, S, 0, STANDS);
        stack(s, "prison_pillory", -155, 2, 496, S, 0, 1);
        s.set("prison_bucket", -153, 1, 496, S, 0, STANDS);
        // the gallows on its scaffold: a deck of dark boards on corner posts, a skirt of boards round its foot, a rail round
        // the deck, one step up at the back with a rail either side; the slim frame (two posts, the beam, braces), the trap
        int gx0 = -100, gx1 = -96, gz0 = 498, gz1 = 501;
        for (int x = gx0; x <= gx1; x++)
            for (int z = gz0; z <= gz1; z++) {
                boolean rim = x == gx0 || x == gx1 || z == gz0 || z == gz1, corner = (x == gx0 || x == gx1) && (z == gz0 || z == gz1);
                s.put(x, 1, z, corner ? c(BEAM, 0) : rim ? c(PLANK, 1) : AIR);
                s.put(x, 2, z, c(PLANK, 1));
            }
        for (int x = gx0; x <= gx1; x++) s.set("rail", x, 3, gz0, N, 0, STANDS);
        for (int z = gz0 + 1; z <= gz1; z++) {
            s.set("rail", gx0, 3, z, W, 0, STANDS);
            s.set("rail", gx1, 3, z, E, 0, STANDS);
        }
        for (int x : new int[] {gx0 + 1, gx1 - 1}) s.set("rail", x, 3, gz1, S, 0, STANDS);
        s.put(-98, 1, gz1 + 1, c(WSTAIR, N, 0, 1));
        s.set("rail", -99, 1, gz1 + 1, W, 0, STANDS);
        s.set("rail", -97, 1, gz1 + 1, E, 0, STANDS);
        stack(s, "prison_gallows", -99, 3, 500, N, 0, 1, 2);
        stack(s, "prison_gallows", -97, 3, 500, S, 0, 1, 2);
        s.set("prison_gallows", -98, 5, 500, N, 3, FREE);
        s.set("prison_gallows_trap", -98, 3, 500, N, 0, STANDS);
        // the guards' shelter on the south curtain: a clean lean-to of brown tiles on oak posts and a fascia beam, benches, a brazier, a rack
        int sx0 = -144, sx1 = -134;
        for (int x = sx0; x <= sx1; x++) {
            s.put(x, 3, 504, c(BEAM, 1));
            for (int k = 0; k < 4; k++) s.put(x, 4 + k, 504 + k, c(TSTAIR, UMBER, S, 0));
        }
        for (int x : new int[] {sx0, -139, sx1}) for (int y = 1; y <= 2; y++) s.put(x, y, 504, c(BEAM, 0));
        run(s, "street_bench", -143, 1, 507, 2, true, N, STANDS);
        run(s, "street_bench", -137, 1, 507, 2, true, N, STANDS);
        s.set("melee_brazier", -140, 1, 506, N, 0, STANDS);
        s.set("weapon_rack", -135, 1, 507, N, 0, LEANS);
        s.set("weapon_rack", -135, 2, 507, N, 1, LEANS);
        s.set("market_lantern", -141, 4, 505, N, 1, HUNG);
        s.set("market_lantern", -136, 4, 505, N, 1, HUNG);
        s.set("street_barrels", -144, 1, 507, N, 0, STANDS);
        // lanterns on the yard's walls, so the yard reads at night
        for (int x : new int[] {-156, -148, -128, -118, -110, -104, -92}) s.set("market_wall_lantern", x, 3, WZ1 - 1, N, 0, LEANS);
        for (int z : new int[] {490, 500}) {
            s.set("market_wall_lantern", WX0 + 1, 3, z, E, 0, LEANS);
            s.set("market_wall_lantern", WX1 - 1, 3, z, W, 0, LEANS);
        }
        for (int x : new int[] {-162, -153, -100, -90}) s.set("market_wall_lantern", x, 3, IZ + 1, S, 0, LEANS);
    }
}
