package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * What lies between the Craft Streets' houses (docs/capital-plan.md, "Craft Streets: bygget"), as pure geometry like
 * {@link CapitalCraftsShape}: Craft Street's trodden road between gutters of setts and cobbled aprons under the jetties, the
 * well where Weavers' Lane (north) and Dyers' Lane (south) cross it, the guild hall's forecourt at the head, cloth and
 * washing hung across, lamps, and what each trade puts out of doors.
 */
final class CapitalCraftsGrounds {
    /** The plot's main body (the street, its two rows and the guild hall), and the lanes' strips out to the plan's streets. */
    static final int X0 = -373, X1 = -304, Z0 = 254, Z1 = 285, SX0 = -339, SX1 = -333, NZ0 = 240, SZ1 = 294;
    /** The head's forecourt before the guild hall, the street's east mouth. */
    static final int HX0 = -360, HX1 = -358;

    private CapitalCraftsGrounds() {}

    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1 || x >= SX0 && x <= SX1 && z >= NZ0 && z <= SZ1;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("crafts paving", X0, NZ0, X1, SZ1, CapitalCraftsGrounds::paving));
        l.add(new Piece("crafts street", X0, Z0, X1, Z1, CapitalCraftsGrounds::street));
        l.add(new Piece("crafts weavers lane", SX0, NZ0, SX1, Z0 + 12, CapitalCraftsGrounds::weavers));
        l.add(new Piece("crafts dyers lane", SX0, Z1 - 12, SX1, SZ1, CapitalCraftsGrounds::dyers));
        l.add(new Piece("crafts lines", X0, Z0, X1, Z1, CapitalCraftsGrounds::lines));
        return l;
    }

    /** The ground at (x, z): every edge broken by a little noise. */
    static int pave(int x, int z) {
        double n = h(x, z, 41), m = h(x, z, 43);
        boolean lane = x >= SX0 && x <= SX1;
        if (z < Z0 || z > Z1) { // the lanes out to the streets
            if (x >= LX0 && x <= LX1) return m < 0.18 ? COARSE : m < 0.26 ? MUD : TROD;
            return n < 0.45 ? c(COBBLE, 2) : n < 0.7 ? COARSE : TROD;
        }
        if (x < HX0) return n < 0.3 ? COARSE : n < 0.4 ? MUD : TROD; // round the guild hall
        if (x <= HX1) return Math.abs(z - (RZ0 + RZ1) / 2) <= 2 ? (m < 0.08 ? FLAG : PALE) : c(FLAG, m < 0.2 ? 1 : 0); // the forecourt
        if (lane && (z < NF - 0 || z > SF)) { // the lanes between the rows
            if (x >= LX0 && x <= LX1) return m < 0.2 ? COARSE : TROD;
            return n < 0.5 ? c(COBBLE, 2) : COARSE;
        }
        double wd = Math.hypot(x - (LX0 + LX1) / 2, z - (RZ0 + RZ1) / 2);
        if (wd <= 2.3 || wd <= 3.3 && n < 0.45) return c(FLAG, wd < 1 ? 0 : 1); // one ring of flags round the well, its edge ragged
        if (lane && z >= RZ0 - 1 && z <= RZ1 + 1) return m < 0.2 ? MUD : TROD; // the crossing beyond it: trodden earth
        if (z >= RZ0 && z <= RZ1) { // the road: trodden earth, cobbles fraying in at its sides, mud in the ruts
            int e = Math.min(z - RZ0, RZ1 - z);
            if (e == 0 && n < 0.35) return c(COBBLE, 1);
            if ((z == RZ0 + 1 || z == RZ1 - 1) && m < 0.22) return MUD;
            return m > 0.86 ? COARSE : TROD;
        }
        if (z == RZ0 - 1 || z == RZ1 + 1) return lane ? c(COBBLE, 1) : SETT; // the gutters
        if (z < Z0 + 1 || z > Z1 - 1) return n < 0.5 ? MUD : COARSE; // behind the rows
        return c(COBBLE, n < 0.25 ? 0 : 1); // the aprons under the jetties
    }

    private static void paving(CapitalCraftsShape s) {
        for (int x = X0; x <= X1; x++) for (int z = NZ0; z <= SZ1; z++) if (plot(x, z)) s.put(x, 0, z, pave(x, z));
    }

    private static void lamp(CapitalCraftsShape s, int x, int z) {
        s.set("street_lamp_post", x, 1, z, N, 0, STANDS);
        s.set("street_lamp_post", x, 2, z, N, 1, FREE);
        s.set("street_lamp_post", x, 3, z, N, 1, FREE);
        s.set("street_lamp_post", x, 4, z, N, 2, FREE);
    }

    private static void tall(CapitalCraftsShape s, String what, int x, int y, int z, int facing, int hold) {
        s.set(what, x, y, z, facing, 0, hold);
        s.set(what, x, y + 1, z, facing, 1, hold == LEANS ? LEANS : FREE);
    }

    /** The street: the well at the crossing, lamps, the forecourt's board, bollards and planters, and each trade's goods out of doors. */
    private static void street(CapitalCraftsShape s) {
        int lx = (LX0 + LX1) / 2, rz = (RZ0 + RZ1) / 2;
        tall(s, "street_well", lx, 1, rz, E, STANDS);
        s.set("street_bench", lx - 2, 1, RZ0 - 1, S, 0, STANDS);
        s.set("street_bench", lx + 2, 1, RZ1 + 1, N, 0, STANDS);
        lamp(s, SX0, RZ1 + 2);
        lamp(s, SX1, RZ0 - 2);
        lamp(s, HX1, RZ0 - 3);
        lamp(s, HX1, RZ1 + 3);
        lamp(s, -306, RZ0 - 1);
        lamp(s, -306, RZ1 + 1);
        // the forecourt: bollards with chains along its edge where the road comes in, planters by the guild's door
        for (int z : new int[] {RZ0 - 2, RZ1 + 2}) s.set("street_bollard", HX1 + 1, 1, z, N, 0, STANDS);
        s.set("street_planter", GX + 1, 1, GZ0 + GW / 2 - 2, E, 0, STANDS);
        s.set("street_planter", GX + 1, 1, GZ0 + GW / 2 + 2, E, 1, STANDS);
        s.set("street_bench", HX0, 1, GZ0 + 2, E, 0, STANDS);
        s.set("street_bench", HX0, 1, GZ0 + GW - 2, E, 0, STANDS);
        // the guild's notice board by the lane, against the chandler's wall
        tall(s, "street_notice_board", SX1, 1, NF - 2, W, LEANS);
        // out of doors, by trade: the cooper's barrels, the joiner's cart of planks, the potter's pots, the smith's coal and the locksmith's cart
        House cooper = house("cooper"), joiner = house("joiner"), potter = house("potter"), smith = house("blacksmith"), dyer = house("dyer"), lock = house("locksmith");
        for (int i = 0; i < 3; i++) s.set("street_barrels", cooper.xa() + 2 + i, 1, NF + 1, S, i, STANDS);
        s.set("street_barrels", cooper.xa() + 3, 1, NF + 2, S, 1, STANDS);
        s.set("street_handcart", joiner.xa() + 4, 1, RZ1 - 1, E, 1, STANDS);
        s.set("street_crates", joiner.xa() + 2, 1, SF - 1, N, 2, STANDS);
        s.set("craft_pots", potter.xa() + 2, 1, SF - 1, N, 1, STANDS);
        s.set("craft_pots", potter.xa() + 7, 1, SF - 1, N, 3, STANDS);
        s.set("craft_pots", potter.xa() + 8, 1, SF - 2, N, 0, STANDS);
        s.set("street_sacks", smith.xa() + 1, 1, NF + 1, S, 2, STANDS);
        s.set("street_woodpile", smith.xa() + 2, 1, NF + 1, S, 0, STANDS);
        s.set("market_cart", lock.xa() + 5, 1, RZ1, E, 0, STANDS);
        s.set("market_cart", lock.xa() + 4, 1, RZ1, E, 1, STANDS);
        s.set("street_crates", lock.xa() + 3, 1, RZ0, E, 0, STANDS);
        s.set("craft_dye_vat", dyer.xa() + 7, 1, SF - 1, N, 3, STANDS);
        // rain barrels at the posts, cellar hatches before two fronts
        for (House hs : new House[] {house("weaver"), house("glassblower"), house("joiner"), house("cobbler")}) {
            int[] q = at(hs, hs.w() - 1, -1);
            tall(s, "street_gutter_barrel", q[0], 1, q[1], face(hs, N), LEANS);
        }
        for (House hs : new House[] {house("chandler"), house("locksmith")}) {
            int[] q = at(hs, hs.w() - 3, -1);
            s.set("street_cellar_hatch", q[0], 1, q[1], face(hs, N), 0, STANDS);
        }
    }

    /** Weavers' Lane, north to the street: lines of new cloth between posts, the spinner's wheel, baskets, a bench, a hand cart. */
    private static void weavers(CapitalCraftsShape s) {
        for (int z : new int[] {NZ0 + 4, NZ0 + 9}) {
            for (int x : new int[] {SX0, SX1}) {
                s.set("craft_line_post", x, 1, z, N, 0, STANDS);
                s.set("craft_line_post", x, 2, z, N, 1, FREE);
                s.set("craft_line_post", x, 3, z, N, 1, FREE);
                s.set("craft_line_post", x, 4, z, N, 2, FREE); // the line over a walker's head
            }
            for (int x = SX0 + 1; x < SX1; x++) s.set("craft_cloth_line", x, 4, z, N, z == NZ0 + 4 ? 1 + (x & 1) : (x % 3 == 0 ? 3 : 1), FREE);
        }
        s.set("craft_spinning_wheel", SX0, 1, NZ0 + 11, E, 0, STANDS);
        s.set("craft_wool_baskets", SX0, 1, NZ0 + 12, E, 0, STANDS);
        s.set("street_bench", SX1, 1, NZ0 + 7, W, 0, STANDS);
        s.set("street_handcart", SX1, 1, NZ0 + 2, N, 0, STANDS);
        lamp(s, SX0, NZ0 + 7);
    }

    /** Dyers' Lane, south to the street: vats along both sides, hides laced in frames, the tanner's beam, dyed cloth drying, the pump. */
    private static void dyers(CapitalCraftsShape s) {
        int z0 = Z1 + 1;
        for (int i = 0; i < 4; i++) {
            s.set("craft_dye_vat", SX0, 1, z0 + i * 2, E, i, STANDS);
            s.set("craft_dye_vat", SX1, 1, z0 + 1 + i * 2, W, 3 - i, STANDS);
        }
        for (int z : new int[] {z0 + 1, z0 + 5}) tall(s, "craft_hide_frame", SX0, 1, z, E, STANDS);
        tall(s, "craft_hide_frame", SX1, 1, z0 + 6, W, STANDS);
        s.set("craft_fleshing_beam", SX1, 1, z0 + 2, W, 0, STANDS);
        s.set("street_pump", SX1, 1, z0 + 8, W, 0, STANDS);
        s.set("street_trough", SX1, 1, z0 + 4, W, 0, STANDS);
        for (int z : new int[] {Z1 - 9, Z1 - 4}) { // between the rows' backs: dyed cloth on lines between posts
            for (int x : new int[] {SX0, SX1}) {
                s.set("craft_line_post", x, 1, z, N, 0, STANDS);
                s.set("craft_line_post", x, 2, z, N, 1, FREE);
                s.set("craft_line_post", x, 3, z, N, 1, FREE);
                s.set("craft_line_post", x, 4, z, N, 2, FREE); // the line over a walker's head
            }
            for (int x = SX0 + 1; x < SX1; x++) s.set("craft_cloth_line", x, 4, z, N, 1 + Math.floorMod(x + z, 3), FREE);
        }
        lamp(s, SX0, z0 + 8);
    }

    /** Cloth and washing across Craft Street from jetty to jetty, at the first storey's sills. */
    private static void lines(CapitalCraftsShape s) {
        int[][] at = {{-352, 0}, {-344, 0}, {-327, 1}, {-318, 1}, {-309, 1}};
        for (int[] a : at)
            for (int z = NF + 2; z <= SF - 2; z++) {
                int i = z - NF - 2;
                int part = a[1] == 0 ? (i % 3 == 1 ? 0 : 1 + Math.floorMod(i + a[0], 3)) : (i % 2 == 1 ? 3 : Math.floorMod(i + a[0], 3));
                s.set(a[1] == 0 ? "craft_cloth_line" : "craft_washing_line", a[0], 7, z, E, part, FREE);
            }
    }
}
