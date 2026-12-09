package com.mechanical.capital;

import static com.mechanical.capital.CapitalArenaShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * What lies round the Arena (docs/capital-plan.md, "Arena: bygget"), as pure geometry like {@link CapitalArenaShape}:
 * the lane of travertine flags round the wall with its lamps, the forecourt east toward the Craft Streets' cross street
 * with the bet taker's booth, two food stalls, the tournament's notice, a linden and a line of lamps; the King's court
 * west toward the street with his masts; the fighters' yards north and south (sand, pells, a trough, the sand barrow).
 */
final class CapitalArenaGrounds {
    /** The plot's bounds. */
    static final int GX0 = -476, GX1 = -364, GZ0 = 184, GZ1 = 306;
    /** The forecourt, the King's court, the yards (x). */
    static final int FX0 = -384, FZ0 = 226, FZ1 = 252, KX1 = -470, KZ0 = 236, KZ1 = 254, YX0 = -441, YX1 = -409;

    private CapitalArenaGrounds() {}

    static boolean forecourt(int x, int z) {
        return x >= FX0 && x <= GX1 && z >= FZ0 && z <= FZ1;
    }

    static boolean court(int x, int z) {
        return x >= GX0 && x <= KX1 && z >= KZ0 && z <= KZ1;
    }

    static boolean yard(int x, int z) {
        return x >= YX0 && x <= YX1 && (z >= GZ0 && z <= 199 || z >= 290 && z <= GZ1);
    }

    static boolean plot(int x, int z) {
        return rc(x, z) <= 49 || forecourt(x, z) || court(x, z) || yard(x, z);
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("arena paving", GX0, GZ0, GX1, GZ1, CapitalArenaGrounds::paving));
        l.add(new Piece("arena forecourt", FX0, FZ0, GX1, FZ1, CapitalArenaGrounds::forecourt));
        l.add(new Piece("arena court", GX0, KZ0, KX1, KZ1, CapitalArenaGrounds::court));
        l.add(new Piece("arena lane", GX0, GZ0, GX1, GZ1, CapitalArenaGrounds::lane));
        l.add(new Piece("arena yards", YX0, GZ0, YX1, GZ1, CapitalArenaGrounds::yards));
        return l;
    }

    /** The ground at (x, z) outside the wall: the forecourt's flags with a pale band to the gate, the court's dark setts, sand in the yards, flags in the lane; edges ragged. */
    static int pave(int x, int z) {
        double r = rc(x, z), n = h(x, z, 91), m = noise(x, z, 3, 92);
        if (forecourt(x, z) && r > WALL_OUT) {
            double d = Math.abs(z + 0.5 - CZ);
            if (d <= 2.5 || d <= 3.5 && n < 0.5) return c(PAVE, 2);
            if (x >= GX1 - 1 && m < 0.55 || x == GX1) return c(COBBLE, 2); // into the cross street's cobbles
            return c(PAVE, 0);
        }
        if (court(x, z) && r > WALL_OUT) {
            double d = Math.abs(z + 0.5 - CZ);
            return c(PAVE, d <= 2 || d <= 3 && n < 0.5 ? 2 : 1);
        }
        if (yard(x, z) && r > 47 + 2 * m) return n < 0.1 ? COARSE : c(SAND, m < 0.3 ? 0 : 1);
        if (r > 48 - m) return c(PAVE, 1); // the lane's border of dark setts
        return c(PAVE, 0);
    }

    private static void paving(CapitalArenaShape s) {
        for (int x = GX0; x <= GX1; x++) for (int z = GZ0; z <= GZ1; z++) if (plot(x, z)) s.put(x, 0, z, rc(x, z) < WALL_IN + 0.75 ? TRAV : pave(x, z));
    }

    /** A street lamp post four cells high at (x, z). */
    static void lamp(CapitalArenaShape s, int x, int z) {
        s.tall("street_lamp_post", x, 1, z, N, STANDS, 0, 1, 1, 2);
    }

    /** A linden: its trunk in a pit of setts, a round crown. */
    static void linden(CapitalArenaShape s, int x, int z) {
        for (int[] d : DIR) s.put(x + d[0], 0, z + d[1], c(PAVE, 1));
        s.put(x, 0, z, COARSE);
        s.fill(x, 1, z, x, 4, z, LOG);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                for (int y = 4; y <= 7; y++) {
                    double r = Math.sqrt(dx * dx + dz * dz + (y - 5.5) * (y - 5.5) * 1.6);
                    if ((dx != 0 || dz != 0 || y > 4) && r <= 2.6 - h(x + dx, z + dz * 7 + y, 97) * 0.6) s.put(x + dx, y, z + dz, LEAF);
                }
    }

    /**
     * The forecourt before the main gate: the bet taker's booth (a stone booth with the odds chalked on its back wall, the
     * counter, a striped roof), two food stalls under striped roofs, the notice of the next tournament, a bench, a linden,
     * lamps in a line either side of the band.
     */
    private static void forecourt(CapitalArenaShape s) {
        // the bet taker's booth, its back to the north
        for (int x = -375; x <= -370; x++) s.fill(x, 1, 227, x, 3, 227, DRESSED);
        for (int x : new int[] {-375, -370}) s.fill(x, 1, 228, x, 3, 228, DRESSED);
        s.run("arena_bet_counter", -374, 1, 229, 4, S, STANDS);
        s.cells(new String[] {"arena_odds_board"}, 2, 1, -372, 2, 228, S, LEANS);
        s.run("arena_booth_roof", -375, 4, 228, 6, S, FREE);
        s.set("arena_wall_lantern", -374, 3, 228, S, 0, LEANS);
        // the food stalls, their backs to the south
        for (int x0 : new int[] {-375, -369}) {
            for (int x : new int[] {x0, x0 + 4}) s.tall("arena_booth_post", x, 1, 251, N, STANDS, 0, 1, 2);
            s.run("arena_booth_roof", x0, 4, 251, 5, N, FREE);
            s.run("arena_food_counter", x0 + 1, 1, 250, 3, N, STANDS);
        }
        s.cells(new String[] {"arena_notice"}, 2, 2, -369, 1, 238, S, STANDS);
        s.run("street_bench", -368, 1, 234, 3, S, STANDS);
        linden(s, -366, 230);
        for (int x : new int[] {-373, -367}) {
            lamp(s, x, 240);
            lamp(s, x, 248);
        }
    }

    /** The King's court west of the wall: his masts and two lamps either side of the band to the royal entrance. */
    private static void court(CapitalArenaShape s) {
        for (int z : new int[] {241, 248}) s.tall("arena_mast", -474, 1, z, z < 245 ? W : E, STANDS, 0, 1, 1, 3);
        for (int z : new int[] {238, 251}) lamp(s, -474, z);
    }

    /** The lamps round the lane, between the gates. */
    private static void lane(CapitalArenaShape s) {
        for (int k = 0; k < 12; k++) {
            double a = Math.toRadians(15 + 30 * k);
            int x = (int) Math.floor(CX + 47 * Math.cos(a)), z = (int) Math.floor(CZ + 47 * Math.sin(a));
            if (forecourt(x, z) || court(x, z)) continue;
            lamp(s, x, z);
        }
    }

    /** The fighters' yards: pells, a trough and water, the sand barrow, a lance rack, lamps; a linden in the south one. */
    private static void yards(CapitalArenaShape s) {
        for (int side = 0; side < 2; side++) {
            int zf = side == 0 ? 190 : 299, zb = side == 0 ? 193 : 296, f = side == 0 ? S : N;
            for (int x : new int[] {-434, -417}) s.tall("melee_pell", x, 1, zf, f, STANDS, 0, 1);
            s.set("melee_water_barrel", -438, 1, zb, f);
            s.set("street_trough", -437, 1, side == 0 ? 187 : 302, E, 0, STANDS);
            s.set("arena_sand_cart", -413, 1, zb, W);
            s.tall("arena_lance_rack", -421, 1, side == 0 ? 187 : 302, f, STANDS, 0, 1);
            for (int x : new int[] {-439, -411}) lamp(s, x, side == 0 ? 191 : 298);
        }
        linden(s, -426, 301);
    }
}
