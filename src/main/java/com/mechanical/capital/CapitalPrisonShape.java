package com.mechanical.capital;

import static com.mechanical.capital.CapitalBarracksShape.LOOP;
import static com.mechanical.capital.CapitalBarracksShape.MERLON;
import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * The city gaol as pure geometry (docs/capital-plan.md, "Prison: bygget"): every block as a plan position, a height over
 * the plot's ground block and a material code of {@link CapitalCraftsShape}'s (the barracks' loops and merlons, and iron
 * bars of its own). No game types, so it is run and checked outside the game; {@link CapitalPrison} turns the codes into
 * blocks, {@link CapitalPrisonGrounds} lays the courts and the yard and what stands in them.
 * <p>
 * The plan's square at (-125, 484), its north-west corner on the street: a high blank curtain with buttresses and a watch
 * tower at each corner; the gatehouse on the street (the passage with the great studded gate standing open, the gaoler's
 * lodge with its keys and ledger and cot, the guard room, the clerk's room and the warden's office over the gate, machicolations,
 * the bell on the deck, the city's arms over the arch); the keep in the middle, a blank stone block with few small barred
 * windows under a corbelled parapet and a hipped roof: the turnkeys' hall with the stairs, a corridor of eighteen barred cells,
 * the debtors' rooms upstairs, the dungeon under it with the oubliette's grate; the exercise yard walled off behind it.
 */
final class CapitalPrisonShape {
    /** The gaol's furniture beyond the Craft Streets', the East Craft Market's, the inns' and the barracks' (numbered on after them, see {@link CapitalCraftsShape#MORE}). */
    static final String[] F_SET = {"prison_gate_leaf", "prison_straw", "prison_bucket", "prison_chains", "prison_ledger", "prison_rushlight", "prison_grate", "prison_tally",
            "cell_door", "cell_bars", "shackles", "prison_cot", "stocks", "prison_pillory", "prison_gallows", "prison_gallows_trap", "bell", "bookcase", "torch", "shield", "rail", "order_ledger_shelf"};

    /** The gaol's own material (the barracks' are 50..53): iron bars in a window (a: the way the wall faces). */
    static final int BARS = 54;

    /** The plot: the plan's square. */
    static final int X0 = -166, X1 = -85, Z0 = 458, Z1 = 509;
    /** The curtain's ring (a cell thick) and its height (the coping course; merlons one over it). */
    static final int WX0 = -165, WX1 = -86, WZ0 = 459, WZ1 = 508, WALL = 7;
    /** The corner towers: the north-west corner of each 4 x 4 body, the ways its two outer faces look. */
    static final int[][] TOWERS = {{-165, 459, W, N}, {-89, 459, E, N}, {-165, 505, W, S}, {-89, 505, E, S}};
    /** The gatehouse: its box, the passage through it. */
    static final int GX0 = -158, GX1 = -138, GZ0 = 459, GZ1 = 469, PX0 = -149, PX1 = -147;
    /** The keep: its walls' box (the corbelled parapet a cell out of it). */
    static final int KX0 = -150, KX1 = -104, KZ0 = 474, KZ1 = 490;
    /** The keep's rows: the north cells, their bars, the corridor, the south cells' bars, the south cells. */
    static final int NC0 = 475, NB = 480, C0 = 481, C1 = 483, SB = 484, SC1 = 489;
    /** The turnkeys' hall's east wall, the first cell's west column, the cells a row, the south cell that is the passage to the yard. */
    static final int HW = -140, CX = -139, CELLS = 9, YK = 3;
    /** The dungeon under the hall (inside its shell; floor at y -5), the oubliette's grate. */
    static final int DX0 = -148, DX1 = -124, DZ0 = 478, DZ1 = 488, DY = -5, OX = -125, OZ = 485;
    /** The walls closing the yard off from the courts, and their gates (x of the gate's west cell). */
    static final int IZ = 484, IWX = -164, IWX1 = -151, IEX = -103, IEX1 = -87, IGW = -158, IGE = -96;

    private CapitalPrisonShape() {}

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("prison curtain", X0, Z0, X1, Z1, CapitalPrisonShape::curtain));
        l.add(new Piece("prison towers", X0, Z0, X1, Z1, CapitalPrisonShape::towers));
        l.add(new Piece("prison gatehouse", GX0 - 1, Z0, GX1 + 1, GZ1 + 1, CapitalPrisonShape::gatehouse));
        l.add(new Piece("prison keep", KX0 - 1, KZ0 - 2, KX1 + 1, KZ1 + 2, CapitalPrisonShape::keep));
        l.add(new Piece("prison cells", KX0, KZ0, KX1, KZ1, CapitalPrisonShape::cells));
        l.add(new Piece("prison upper floor", KX0, KZ0, KX1, KZ1, CapitalPrisonShape::upper));
        l.add(new Piece("prison dungeon", KX0, KZ0, KX1, KZ1, CapitalPrisonShape::dungeon));
        l.add(new Piece("prison yard walls", X0, IZ - 1, X1, IZ + 1, CapitalPrisonShape::yardWalls));
        return l;
    }

    static void fill(CapitalCraftsShape s, int x0, int y0, int z0, int x1, int y1, int z1, int code) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) s.put(x, y, z, code);
    }

    /** Masonry: mossy at the foot (y at or under {@code foot}), weathered above. */
    static int stone(int y, int foot) {
        return c(ASHLAR, y <= foot ? 1 : 0);
    }

    /** A piece of two or more parts stacked from y, the first standing on what is under it, the rest held by it. */
    static void stack(CapitalCraftsShape s, String what, int x, int y, int z, int f, int... parts) {
        for (int i = 0; i < parts.length; i++) s.set(what, x, y + i, z, f, parts[i], i == 0 ? STANDS : FREE);
    }

    /** A run of n cells from (x, z) along x or z, its ends as the models have them for the facing (the barracks' way). */
    static void run(CapitalCraftsShape s, String what, int x, int y, int z, int n, boolean alongX, int f, int hold) {
        boolean lowFirst = f == N || f == E;
        for (int i = 0; i < n; i++) {
            int k = lowFirst ? i : n - 1 - i;
            s.set(what, alongX ? x + i : x, y, alongX ? z : z + i, f, n == 1 ? 0 : k == 0 ? 1 : k == n - 1 ? 3 : 2, hold);
        }
    }

    /** A bed-like piece two cells long: part 0 at (x, z), part 1 a cell on toward the way it looks. */
    static void pair(CapitalCraftsShape s, String what, int x, int y, int z, int f) {
        s.set(what, x, y, z, f, 0, STANDS);
        s.set(what, x + DIR[f][0], y, z + DIR[f][1], f, 1, STANDS);
    }

    /** A fireplace of three cells along a wall (centre (x, z), looking f into the room), its brick breast in the wall behind. */
    static void fireplace(CapitalCraftsShape s, int x, int y, int z, int f) {
        int[] ccw = DIR[(f + 3) & 3], side = DIR[(f + 1) & 3];
        for (int k = -1; k <= 1; k++) {
            int fx = x + side[0] * k, fz = z + side[1] * k;
            int part = k == 0 ? 1 : (side[0] * k == ccw[0] && side[1] * k == ccw[1]) ? 0 : 2;
            s.set("fireplace", fx, y, fz, f, part, LEANS);
            s.set("fireplace", fx, y + 1, fz, f, 3, LEANS);
            for (int yy = y; yy <= y + 3; yy++) s.put(fx - DIR[f][0], yy, fz - DIR[f][1], BRICK);
        }
    }

    // ------------------------------------------------------------------------------------------------ the curtain and its towers

    static boolean inTower(int x, int z) {
        for (int[] t : TOWERS) if (x >= t[0] && x <= t[0] + 3 && z >= t[1] && z <= t[1] + 3) return true;
        return false;
    }

    static boolean inGatehouse(int x, int z) {
        return x >= GX0 && x <= GX1 && z >= GZ0 && z <= GZ1;
    }

    static boolean ring(int x, int z) {
        return (x == WX0 || x == WX1) && z >= WZ0 && z <= WZ1 || (z == WZ0 || z == WZ1) && x >= WX0 && x <= WX1;
    }

    static int out(int x, int z) {
        return x == WX0 ? W : x == WX1 ? E : z == WZ0 ? N : S;
    }

    /**
     * The curtain: blank ashlar seven high on a mossy plinth, a dressed band at the fourth course, the coping and merlons;
     * outside it a buttress every eight cells with a sloped top. No loop and no window: nothing to see in or out.
     */
    private static void curtain(CapitalCraftsShape s) {
        for (int x = WX0; x <= WX1; x++)
            for (int z = WZ0; z <= WZ1; z++) {
                if (!ring(x, z) || inTower(x, z) || inGatehouse(x, z)) continue;
                int o = out(x, z), a = o == W || o == E ? z - WZ0 : x - WX0, ox = x + DIR[o][0], oz = z + DIR[o][1];
                for (int y = 1; y < WALL; y++) s.put(x, y, z, y == 4 ? COPING : stone(y, 1));
                s.put(x, WALL, z, COPING);
                s.put(x, WALL + 1, z, (x + z) % 2 == 0 ? c(MERLON, o) : AIR);
                int[] t = DIR[(o + 1) & 3];
                boolean nearEnd = false;
                for (int k = -3; k <= 3; k += 6) nearEnd |= inTower(x + k * t[0], z + k * t[1]) || inGatehouse(x + k * t[0], z + k * t[1]);
                if (nearEnd || Math.floorMod(a, 8) != 4) continue;
                s.put(ox, 1, oz, stone(1, 1));
                for (int y = 2; y <= 4; y++) s.put(ox, y, oz, stone(y, 1));
                s.put(ox, 5, oz, c(CSTAIR, o ^ 2, 0));
            }
    }

    /**
     * The corner towers: a 4 x 4 body of ashlar ten high, a loop three high in each outer face, a clasping buttress under the
     * outer corner, a corbel table along both outer faces carrying the parapet a cell out, coping and merlons round it.
     */
    private static void towers(CapitalCraftsShape s) {
        for (int[] t : TOWERS) {
            int bx = t[0], bz = t[1], fx = t[2], fz = t[3];
            int px = fx == W ? bx - 1 : bx + 4, pz = fz == N ? bz - 1 : bz + 4;
            fill(s, bx, 1, bz, bx + 3, 1, bz + 3, stone(1, 1));
            fill(s, bx, 2, bz, bx + 3, 10, bz + 3, stone(2, 1));
            for (int y = 1; y <= 10; y++) s.put(px, y, pz, y % 4 == 0 ? COPING : stone(y, 1));
            for (int z = bz; z <= bz + 3; z++) s.put(px, 10, z, c(CORBEL, fx));
            for (int x = bx; x <= bx + 3; x++) s.put(x, 10, pz, c(CORBEL, fz));
            int x0 = Math.min(bx, px), x1 = Math.max(bx + 3, px), z0 = Math.min(bz, pz), z1 = Math.max(bz + 3, pz);
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++) {
                    s.put(x, 11, z, COPING);
                    boolean edge = x == x0 || x == x1 || z == z0 || z == z1, corner = (x == x0 || x == x1) && (z == z0 || z == z1);
                    if (edge && (corner || (x + z) % 2 == 0)) s.put(x, 12, z, c(MERLON, x == x0 ? W : x == x1 ? E : z == z0 ? N : S));
                }
            for (int y = 5; y <= 7; y++) {
                int part = y == 5 ? 1 : y == 7 ? 3 : 2;
                s.put(fx == W ? bx : bx + 3, y, bz + (fz == N ? 2 : 1), c(LOOP, fx, part));
                s.put(bx + (fx == W ? 2 : 1), y, fz == N ? bz : bz + 3, c(LOOP, fz, part));
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the gatehouse

    /** Iron bars in a window at (x, y0..y1, z) in a wall looking f. */
    static void bars(CapitalCraftsShape s, int x, int y0, int y1, int z, int f) {
        for (int y = y0; y <= y1; y++) s.put(x, y, z, c(BARS, f));
    }

    /**
     * The gatehouse on the street: ashlar ten high, flat-decked behind merlons; the passage through its middle under round
     * shoulders, the great iron-studded gate's leaves standing open against its walls, the inner portcullis drawn up; the
     * gaoler's lodge west of it (ledger desk, keys, cot, brazier, the stair up), the guard room east (table, racks, roster,
     * horn); upstairs the clerk's room over the lodge and the warden's office over the guard room (desk, books, strongbox,
     * fireplace). On the street front clasping buttresses, a pair of buttresses either side of the arch carrying a gallery
     * of machicolations over it, the city's arms over the arch, lanterns either side, the bell in its cote on the deck.
     */
    private static void gatehouse(CapitalCraftsShape s) {
        for (int x = GX0; x <= GX1; x++)
            for (int z = GZ0; z <= GZ1; z++) {
                boolean passage = x >= PX0 && x <= PX1, face = z == GZ0 || z == GZ1, outer = face || x == GX0 || x == GX1;
                boolean pwall = x == PX0 - 1 || x == PX1 + 1;
                s.put(x, 0, z, passage ? c(FLAG, 2) : outer ? COPING : c(FLAG, (x * 3 + z) % 5 == 0 ? 1 : 0));
                for (int y = 1; y <= 10; y++) {
                    int code;
                    if (y == 10) code = COPING;
                    else if (passage) {
                        if (y <= 4) code = face && y == 4 ? (x == PX0 ? c(CSTAIR, W, 1) : x == PX1 ? c(CSTAIR, E, 1) : AIR) : AIR;
                        else if (y == 5) code = face ? COPING : c(PLANK, 1);
                        else code = face ? stone(y, 1) : AIR;
                    } else if (outer) code = y == 5 ? COPING : stone(y, 1);
                    else if (y == 5) code = c(PLANK, 1);
                    else if (pwall && y < 5) code = stone(y, 1);
                    else code = AIR;
                    s.put(x, y, z, code);
                }
            }
        // the doors off the passage into the lodge and the guard room, dressed heads over them
        for (int x : new int[] {PX0 - 1, PX1 + 1}) {
            s.put(x, 1, 465, c(DOOR, x < PX0 ? W : E, 0, 0));
            s.put(x, 2, 465, c(DOOR, x < PX0 ? W : E, 1, 0));
            s.put(x, 3, 465, COPING);
        }
        // the lodge's stair up along its west wall, rising south; under each step its stone; the hole in the floor over it
        for (int i = 0; i < 4; i++) {
            s.put(GX0 + 1, 1 + i, 461 + i, c(WSTAIR, S, 0, 1));
            for (int y = 1; y < 1 + i; y++) s.put(GX0 + 1, y, 461 + i, stone(y, 1));
        }
        s.put(GX0 + 1, 5, 463, AIR);
        s.put(GX0 + 1, 5, 464, AIR);
        run(s, "rail", GX0 + 2, 6, 462, 3, false, W, STANDS);
        // upstairs: the wall between the clerk's room and the warden's office, its door
        for (int z = GZ0 + 1; z < GZ1; z++) for (int y = 6; y <= 9; y++) s.put(-148, y, z, z == 466 && y <= 7 ? c(DOOR, E, y - 6, 0) : y == 8 && z == 466 ? COPING : stone(y, 0));
        // barred slits to the street and the court, two high upstairs
        for (int x : new int[] {-155, -153, -143, -141}) {
            bars(s, x, 2, 3, GZ0, N);
            bars(s, x, 7, 8, GZ0, N);
        }
        for (int x : new int[] {-154, -142}) {
            bars(s, x, 2, 3, GZ1, S);
            bars(s, x, 7, 8, GZ1, S);
        }
        for (int[] sd : new int[][] {{GX0, W}, {GX1, E}}) {
            bars(s, sd[0], 3, 3, 466, sd[1]);
            bars(s, sd[0], 7, 8, 464, sd[1]);
        }
        // the street front: clasping buttresses, the arch's buttresses, the machicolations over the arch
        for (int x : new int[] {GX0, GX1}) for (int y = 1; y <= 10; y++) s.put(x, y, GZ0 - 1, y % 3 == 0 ? COPING : stone(y, 1));
        for (int x : new int[] {PX0 - 2, PX1 + 2}) {
            for (int y = 1; y <= 7; y++) s.put(x, y, GZ0 - 1, stone(y, 1));
            s.put(x, 8, GZ0 - 1, c(CSTAIR, S, 0));
        }
        for (int x = PX0 - 4; x <= PX1 + 4; x++) {
            s.put(x, 9, GZ0 - 1, c(CORBEL, N));
            s.put(x, 10, GZ0 - 1, COPING);
            if ((x & 1) == 0 || x == PX0 - 4 || x == PX1 + 4) s.put(x, 11, GZ0 - 1, c(MERLON, N));
        }
        // the deck's merlons all round
        for (int x = GX0; x <= GX1; x++)
            for (int z = GZ0; z <= GZ1; z++) {
                boolean edge = x == GX0 || x == GX1 || z == GZ0 || z == GZ1, corner = (x == GX0 || x == GX1) && (z == GZ0 || z == GZ1);
                if (edge && (corner || (x + z) % 2 == 1) && !(z == GZ0 && x >= PX0 - 4 && x <= PX1 + 4)) s.put(x, 11, z, c(MERLON, x == GX0 ? W : x == GX1 ? E : z == GZ0 ? N : S));
            }
        // the bell in its cote on the deck over the arch: two stone piers, a coping cap
        for (int x : new int[] {PX0 - 1, PX1 + 1}) for (int y = 11; y <= 13; y++) s.put(x, y, GZ0 + 1, COPING);
        for (int x = PX0 - 1; x <= PX1 + 1; x++) for (int z = GZ0; z <= GZ0 + 2; z++) s.put(x, 14, z, c(CSLAB, 0, 0));
        stack(s, "bell", -148, 11, GZ0 + 1, N, 0, 1);
        // the gate's leaves open against the passage walls, the inner portcullis drawn up under the inner arch
        for (int p = 0; p < 3; p++) {
            s.set("prison_gate_leaf", PX0, 1 + p, GZ0 + 1, E, p, LEANS);
            s.set("prison_gate_leaf", PX1, 1 + p, GZ0 + 1, W, p, LEANS);
        }
        for (int x = PX0; x <= PX1; x++) s.set("barracks_portcullis", x, 4, GZ1 - 1, N, x == PX0 ? 1 : x == PX1 ? 3 : 2, HUNG);
        s.set("market_lantern", -148, 4, 464, N, 1, HUNG);
        for (int x : new int[] {PX0 - 1, PX1 + 1}) {
            s.set("market_wall_lantern", x, 3, GZ0 - 1, N, 0, LEANS);
            s.set("market_wall_lantern", x, 3, GZ1 + 1, S, 0, LEANS);
        }
        s.set("shield", -148, 6, GZ0 - 1, N, 0, LEANS);
        for (int x : new int[] {PX0 - 1, PX1 + 1}) s.set("market_lantern", x, 8, GZ0 - 1, N, 1, HUNG); // under the machicolations
        stack(s, "street_notice_board", -153, 1, GZ0 - 1, N, 0, 1);
        // the gaoler's lodge: the ledger desk and his chair, the keys on the wall, his cot, the arms chest, the brazier, irons
        s.set("prison_ledger", -153, 1, 461, S, 0, STANDS);
        s.set("chair", -153, 1, 462, N, 0, STANDS);
        s.set("craft_key_board", -151, 2, 461, W, 0, LEANS);
        s.set("craft_key_board", -151, 2, 462, W, 0, LEANS);
        pair(s, "cot", -155, 1, 468, W);
        s.set("melee_arms_chest", -153, 1, 468, N, 0, STANDS);
        s.set("melee_brazier", -152, 1, 466, N, 0, STANDS);
        s.set("shackles", -157, 2, 467, E, 0, LEANS);
        s.set("weapon_rack", -151, 1, 467, W, 0, LEANS);
        s.set("weapon_rack", -151, 2, 467, W, 1, LEANS);
        s.set("street_bench", -156, 1, 460, S, 0, STANDS);
        s.set("market_lantern", -154, 4, 462, N, 1, HUNG);
        s.set("market_lantern", -154, 4, 467, N, 1, HUNG);
        // the guard room: the table and stools, racks, the roster and the horn, the brazier, a bench
        s.set("guard_table", -142, 1, 464, N, 0, STANDS);
        s.set("stool", -143, 1, 464, E, 0, STANDS);
        s.set("stool", -141, 1, 464, W, 0, STANDS);
        s.set("tableware", -142, 2, 464, N, 2, STANDS);
        s.set("weapon_rack", -139, 1, 461, W, 0, LEANS);
        s.set("weapon_rack", -139, 2, 461, W, 1, LEANS);
        stack(s, "melee_spear_rack", -139, 1, 462, W, 0, 1);
        s.set("barracks_roster", -139, 2, 466, W, 0, LEANS);
        s.set("signal_horn", -139, 1, 467, W, 0, STANDS);
        s.set("melee_brazier", -144, 1, 467, N, 0, STANDS);
        s.set("barracks_kit_pegs", -145, 2, 461, E, 0, LEANS);
        s.set("barracks_kit_pegs", -145, 2, 462, E, 1, LEANS);
        run(s, "street_bench", -142, 1, 468, 2, true, N, STANDS);
        s.set("market_lantern", -142, 4, 462, N, 1, HUNG);
        s.set("market_lantern", -142, 4, 467, N, 1, HUNG);
        // the clerk's room upstairs: his desk, the shelves of the rolls, the chest of warrants, a table, lanterns
        s.set("desk", -153, 6, 461, S, 0, STANDS);
        s.set("chair", -153, 6, 462, N, 0, STANDS);
        stack(s, "order_ledger_shelf", -155, 6, 460, S, 0, 1);
        stack(s, "order_ledger_shelf", -151, 6, 460, S, 0, 1);
        stack(s, "market_shelf", -149, 6, 468, N, 0, 1);
        s.set("library_chest", -152, 6, 468, N, 0, STANDS);
        s.set("side_table", -153, 6, 466, N, 0, STANDS);
        s.set("stool", -154, 6, 466, E, 0, STANDS);
        for (int[] q : new int[][] {{-155, 462}, {-151, 462}, {-155, 467}, {-151, 467}}) s.set("market_lantern", q[0], 9, q[1], N, 1, HUNG);
        // the warden's office: his desk and chair facing the door, the fireplace, books, the strongbox, the keys, a rug, lanterns
        s.set("desk", -141, 6, 464, W, 0, STANDS);
        s.set("chair", -140, 6, 464, W, 0, STANDS);
        fireplace(s, -139, 6, 467, W);
        for (int y = 1; y <= 11; y++) s.put(-137, y, 467, y == 5 ? c(BSTAIR, E, 1) : BRICK); // the stack up the outside of the wall, a brick drip at the floor
        s.put(-137, 12, 467, POT);
        stack(s, "bookcase", -146, 6, 460, S, 0, 1);
        stack(s, "bookcase", -145, 6, 460, S, 0, 1);
        s.set("market_strongbox", -146, 6, 468, N, 0, STANDS);
        s.set("craft_key_board", -147, 7, 462, E, 0, LEANS);
        for (int x = -145; x <= -143; x++) s.set("rug", x, 6, 464, N, x == -145 ? 1 : x == -143 ? 3 : 2, FREE);
        s.set("chair", -142, 6, 464, E, 0, STANDS);
        for (int[] q : new int[][] {{-145, 462}, {-141, 462}, {-145, 466}, {-142, 467}}) s.set("market_lantern", q[0], 9, q[1], N, 1, HUNG);
    }

    // ------------------------------------------------------------------------------------------------ the keep

    /** The way the keep's wall at (x, z) faces out. */
    private static int keepOut(int x, int z) {
        return x == KX0 ? W : x == KX1 ? E : z == KZ0 ? N : S;
    }

    /**
     * The keep's shell: ashlar ten high on a mossy plinth with a dressed band at the upper floor; buttresses on every face;
     * a corbel table carrying the parapet a cell out, coping and merlons round it; a hipped roof of brown tiles behind; few
     * and small barred windows; the door to the court under a hood and two lanterns, the door to the yard behind.
     */
    private static void keep(CapitalCraftsShape s) {
        for (int x = KX0; x <= KX1; x++)
            for (int z = KZ0; z <= KZ1; z++) {
                boolean wall = x == KX0 || x == KX1 || z == KZ0 || z == KZ1;
                s.put(x, 0, z, wall ? COPING : z == 482 && x > HW ? c(COBBLE, 1) : c(FLAG, (x * 7 + z * 3) % 5 == 0 ? 1 : 0));
                for (int y = 1; y <= 10; y++) s.put(x, y, z, wall ? (y == 5 ? COPING : stone(y, 1)) : y == 5 || y == 10 ? c(PLANK, 1) : AIR);
            }
        // the corbel table, the parapet over it, its merlons; the roof inside
        for (int x = KX0 - 1; x <= KX1 + 1; x++)
            for (int z = KZ0 - 1; z <= KZ1 + 1; z++) {
                boolean rim = x == KX0 - 1 || x == KX1 + 1 || z == KZ0 - 1 || z == KZ1 + 1, wall = x == KX0 || x == KX1 || z == KZ0 || z == KZ1;
                if (!rim && !wall) continue;
                if (rim) {
                    boolean corner = (x == KX0 - 1 || x == KX1 + 1) && (z == KZ0 - 1 || z == KZ1 + 1);
                    int o = x == KX0 - 1 ? W : x == KX1 + 1 ? E : z == KZ0 - 1 ? N : S;
                    s.put(x, 10, z, corner ? stone(10, 0) : c(CORBEL, o));
                    if (corner || (x + z) % 2 == 0) s.put(x, 12, z, c(MERLON, o));
                }
                s.put(x, 11, z, COPING);
            }
        CapitalBarracksShape.hip(s, KX0 + 1, KZ0 + 1, KX1 - 1, KZ1 - 1, 11, UMBER);
        // the watch tower out of the parapet's north-west corner over the court door: ashlar, a band, slits, merlons, a hipped cap
        int tx0 = KX0 - 1, tx1 = KX0 + 5, tz0 = KZ0 - 1, tz1 = KZ0 + 5, ty = 21;
        for (int x = tx0; x <= tx1; x++)
            for (int z = tz0; z <= tz1; z++) {
                boolean wall = x == tx0 || x == tx1 || z == tz0 || z == tz1, corner = (x == tx0 || x == tx1) && (z == tz0 || z == tz1);
                if (wall) for (int y = 11; y < ty; y++) s.put(x, y, z, y == 16 ? COPING : stone(y, 1));
                s.put(x, ty, z, COPING);
                if (wall && (corner || (x + z) % 2 == 0)) s.put(x, ty + 1, z, c(MERLON, x == tx0 ? W : x == tx1 ? E : z == tz0 ? N : S));
            }
        CapitalBarracksShape.hip(s, tx0 + 1, tz0 + 1, tx1 - 1, tz1 - 1, ty + 1, UMBER);
        bars(s, tx0 + 3, 13, 14, tz0, N);
        bars(s, tx0, 13, 14, tz0 + 3, W);
        for (int[] w : new int[][] {{tx0 + 3, tz0, N}, {tx0, tz0 + 3, W}, {tx1, tz0 + 3, E}, {tx0 + 3, tz1, S}}) bars(s, w[0], 18, 19, w[1], w[2]);
        // three chimney stacks on the ridge, pots on top
        for (int x : new int[] {-134, -124, -114}) {
            for (int y = 11; y <= 21; y++) s.put(x, y, 482, BRICK);
            s.put(x, 22, 482, POT);
        }
        // small dormers on both slopes: a barred light under a little gable of tiles
        for (int[] d : new int[][] {{-138, 1}, {-128, 1}, {-118, 1}, {-133, -1}, {-123, -1}, {-113, -1}}) {
            int x = d[0], sgn = d[1], fz = sgn > 0 ? KZ1 - 2 : KZ0 + 2, bz = fz - sgn, rz = fz - 2 * sgn;
            for (int y = 12; y <= 13; y++) {
                for (int z : new int[] {fz, bz}) {
                    s.put(x - 1, y, z, stone(y, 1));
                    s.put(x + 1, y, z, stone(y, 1));
                }
                s.put(x, y, bz, AIR);
            }
            s.put(x, 12, fz, stone(12, 1));
            bars(s, x, 13, 13, fz, sgn > 0 ? S : N);
            for (int z : new int[] {fz, bz}) {
                s.put(x - 1, 14, z, c(TSTAIR, UMBER, E, 0));
                s.put(x + 1, 14, z, c(TSTAIR, UMBER, W, 0));
                s.put(x, 14, z, c(TILE, UMBER));
            }
            for (int z : new int[] {fz, bz, rz}) s.put(x, 15, z, c(TSLAB, UMBER, 0));
        }
        // clasping buttresses at the corners, buttresses along the faces, sloped tops
        for (int[] c : new int[][] {{KX0 - 1, KZ0 - 1}, {KX1 + 1, KZ0 - 1}, {KX0 - 1, KZ1 + 1}, {KX1 + 1, KZ1 + 1}}) for (int y = 1; y <= 9; y++) s.put(c[0], y, c[1], y % 4 == 0 ? COPING : stone(y, 1));
        for (int x : new int[] {-140, -132, -124, -116, -108})
            for (int[] f : new int[][] {{KZ0 - 1, N, KZ0 - 2}, {KZ1 + 1, S, KZ1 + 2}}) { // stepped: a deep foot to 3, the face to 7
                for (int y = 1; y <= 7; y++) s.put(x, y, f[0], stone(y, 1));
                s.put(x, 8, f[0], c(CSTAIR, f[1] ^ 2, 0));
                for (int y = 1; y <= 3; y++) s.put(x, y, f[2], stone(y, 1));
                s.put(x, 4, f[2], c(CSTAIR, f[1] ^ 2, 0));
            }
        for (int z : new int[] {478, 486})
            for (int[] f : new int[][] {{KX0 - 1, W}, {KX1 + 1, E}}) {
                for (int y = 1; y <= 7; y++) s.put(f[0], y, z, stone(y, 1));
                s.put(f[0], 8, z, c(CSTAIR, f[1] ^ 2, 0));
            }
        // few and small barred windows: one in every other cell, a pair in each debtor's room, the hall's
        for (int k = 0; k < CELLS; k += 2) {
            int x = CX + 4 * k + 1;
            bars(s, x, 3, 3, KZ0, N);
            if (k != YK) bars(s, x, 3, 3, KZ1, S);
        }
        for (int j = 0; j < 4; j++) {
            int x = CX + 9 * j + 3;
            for (int[] f : new int[][] {{KZ0, N}, {KZ1, S}}) {
                bars(s, x, 7, 8, f[0], f[1]);
                bars(s, x + 1, 7, 8, f[0], f[1]);
            }
        }
        for (int z : new int[] {477, 487}) {
            bars(s, KX0, 3, 3, z, W);
            bars(s, KX0, 7, 8, z, W);
        }
        for (int z : new int[] {477, 487}) bars(s, KX1, 7, 8, z, E);
        bars(s, -143, 3, 3, KZ0, N);
        // the door to the court: two leaves, a dressed head, a hood over it, a step, lanterns either side
        for (int x = -148; x <= -147; x++) {
            s.put(x, 1, KZ0, c(DOOR, N, 0, x == -148 ? 0 : 1));
            s.put(x, 2, KZ0, c(DOOR, N, 1, x == -148 ? 0 : 1));
            s.put(x, 3, KZ0, COPING);
        }
        for (int x = -149; x <= -146; x++) s.put(x, 4, KZ0 - 1, c(CSTAIR, S, 1));
        for (int x : new int[] {-149, -146}) s.set("market_wall_lantern", x, 3, KZ0 - 1, N, 0, LEANS);
        // the door to the yard
        int yx = CX + 4 * YK + 1;
        s.put(yx, 1, KZ1, c(DOOR, S, 0, 0));
        s.put(yx, 2, KZ1, c(DOOR, S, 1, 0));
        s.put(yx, 3, KZ1, COPING);
        for (int x = yx - 1; x <= yx + 1; x++) s.put(x, 4, KZ1 + 1, c(CSTAIR, N, 1));
        s.set("market_wall_lantern", yx + 1, 3, KZ1 + 1, S, 0, LEANS);
        s.set("market_wall_lantern", yx - 1, 3, KZ1 + 1, S, 0, LEANS);
    }

    /** The grille across a corridor's end at x: bars, the door, bars, its lintel; on floor y (the first course over it). */
    private static void grille(CapitalCraftsShape s, int x, int y, int f) {
        for (int z = C0; z <= C1; z++) {
            boolean door = z == (C0 + C1) / 2;
            s.set(door ? "cell_door" : "cell_bars", x, y, z, f, 0, STANDS);
            s.set(door ? "cell_door" : "cell_bars", x, y + 1, z, f, 1, FREE);
            s.set("cell_bars", x, y + 2, z, f, 1, FREE);
            s.put(x, y + 3, z, COPING);
        }
    }

    /** A cell's front along x from x0 (three cells) at z: bars, the door in the middle, bars; the lintel over them. */
    private static void front(CapitalCraftsShape s, int x0, int y, int z, int f) {
        for (int u = 0; u < 3; u++) {
            boolean door = u == 1;
            s.set(door ? "cell_door" : "cell_bars", x0 + u, y, z, f, 0, STANDS);
            s.set(door ? "cell_door" : "cell_bars", x0 + u, y + 1, z, f, 1, FREE);
            s.set("cell_bars", x0 + u, y + 2, z, f, 1, FREE);
            s.put(x0 + u, y + 3, z, COPING);
        }
    }

    /** The world z of a cell's row v (0 at its back wall), on the north side or the south. */
    static int vz(boolean north, int v) {
        return north ? NC0 + v : SC1 - v;
    }

    /** Who sits in which ground-floor cell (north row first), "" an empty one. */
    static final String[] HELD = {"prisoner", "", "pickpocket", "prisoner", "", "drunk", "prisoner", "", "prisoner",
            "", "prisoner", "beggar", "", "prisoner", "", "prisoner", "", "prisoner"};

    /**
     * The ground floor: the turnkeys' hall at the west end (the door from the court, the stair up and the stair down to the
     * dungeon, the table where the new ones are entered, racks, irons, the grille across the corridor); the corridor east
     * with its gutter, torches on the piers; nine barred cells either side, each with its straw cot along the wall, the slop
     * bucket, irons on the back wall, straw on the floor and a rushlight in its cage; the passage to the yard.
     */
    private static void cells(CapitalCraftsShape s) {
        // the hall's wall and its grille
        for (int z = NC0; z <= SC1; z++) if (z < C0 || z > C1) fill(s, HW, 1, z, HW, 4, z, c(ASHLAR, 0));
        grille(s, HW, 1, E);
        // the stair up along the hall's west wall, rising south; the hole over it; a rail round the hole upstairs (see upper)
        for (int i = 0; i < 4; i++) {
            s.put(KX0 + 1, 1 + i, 482 + i, c(WSTAIR, S, 0, 1));
            for (int y = 1; y < 1 + i; y++) s.put(KX0 + 1, y, 482 + i, stone(y, 0));
        }
        s.put(KX0 + 1, 5, 484, AIR);
        s.put(KX0 + 1, 5, 485, AIR);
        // the stair down to the dungeon (see dungeon): its hole in the floor, a rail on its north side
        for (int x = -147; x <= -146; x++) for (int z = 487; z <= 488; z++) s.put(x, 0, z, AIR);
        run(s, "rail", -147, 1, 486, 2, true, S, STANDS);
        run(s, "rail", -145, 1, 487, 2, false, W, STANDS);
        // the hall: the table where the new ones are entered, stools; the racks, the irons, the keys, lanterns, the brazier
        s.set("guard_table", -144, 1, 478, N, 0, STANDS);
        s.set("stool", -145, 1, 478, E, 0, STANDS);
        s.set("stool", -143, 1, 478, W, 0, STANDS);
        s.set("prison_ledger", -142, 1, 476, W, 0, STANDS);
        s.set("weapon_rack", -149, 1, 477, E, 0, LEANS);
        s.set("weapon_rack", -149, 2, 477, E, 1, LEANS);
        s.set("shackles", -149, 2, 480, E, 0, LEANS);
        s.set("torch", -149, 3, 479, E, 0, LEANS);
        run(s, "street_bench", -145, 1, NC0, 2, true, S, STANDS);
        s.set("craft_key_board", -141, 2, 486, W, 0, LEANS);
        s.set("melee_brazier", -142, 1, 488, N, 0, STANDS);
        s.set("melee_arms_chest", -149, 1, 489, E, 0, STANDS);
        for (int[] q : new int[][] {{-147, 477}, {-143, 477}, {-145, 484}, {-147, 488}}) s.set("market_lantern", q[0], 4, q[1], N, 1, HUNG);
        // the cells
        for (int side = 0; side < 2; side++) {
            boolean north = side == 0;
            int in = north ? S : N, back = in ^ 2, fz = north ? NB : SB;
            for (int k = 0; k < CELLS; k++) {
                int x0 = CX + 4 * k, px = x0 + 3;
                if (px < KX1) for (int v = 0; v <= 5; v++) fill(s, px, 1, vz(north, v), px, 4, vz(north, v), c(ASHLAR, 0));
                if (!north && k == YK) { // the passage to the yard: open to the corridor under a dressed lintel, a bench, a lamp
                    for (int x = x0; x <= x0 + 2; x++) s.put(x, 4, fz, COPING);
                    s.set("street_bench", x0, 1, vz(false, 2), E, 0, STANDS);
                    s.set("market_lantern", x0 + 1, 4, vz(false, 2), N, 1, HUNG);
                    continue;
                }
                front(s, x0, 1, fz, in);
                String who = HELD[side * CELLS + k];
                s.set("prison_cot", x0, 1, vz(north, 1), back, 0, STANDS); // the cot along the west wall, its head at the back
                s.set("prison_cot", x0, 1, vz(north, 0), back, 1, STANDS);
                s.set("prison_bucket", x0 + 2, 1, vz(north, 0), in, 0, STANDS);
                s.set("shackles", x0 + 1, 2, vz(north, 0), in, 0, LEANS);
                s.set("prison_rushlight", x0 + 2, 2, vz(north, 2), W, 0, LEANS);
                s.set("prison_straw", x0 + 1, 1, vz(north, 2 + (k & 1)), in, (k + side) % 3, FREE);
                if (who.isEmpty()) s.set("prison_straw", x0 + 2, 1, vz(north, 3), in, (k + 1) % 3, FREE);
                if ((k + side) % 3 == 0) s.set("prison_tally", x0 + 2, 3, vz(north, 3), W, 0, LEANS);
                if ((k + side) % 4 == 1) s.set("prison_chains", x0, 2, vz(north, 3), E, 1, LEANS); // chains on the west wall past the cot's foot
            }
        }
        // the corridor: torches on the piers, alternate sides; lanterns at its ends
        for (int k = 0; k < CELLS - 1; k++) {
            int px = CX + 4 * k + 3;
            if (k % 2 == 0) s.set("torch", px, 3, C0, S, 0, LEANS);
            else s.set("torch", px, 3, C1, N, 0, LEANS);
        }
        s.set("market_lantern", -138, 4, 482, N, 1, HUNG);
        s.set("market_lantern", -106, 4, 482, N, 1, HUNG);
        s.set("market_lantern", -122, 4, 482, N, 1, HUNG);
    }

    /** Who keeps each debtor's room (north row first): what they have about them. */
    static final String[] DEBTORS = {"scholar", "family", "merchant", "empty", "family", "merchant", "scholar", "empty"};

    /**
     * Upstairs: the turnkeys' room over the hall (their cots, a table, a chest, the rail round the stair's head, the
     * grille); the corridor with torches between the doors; the debtors' rooms either side, each behind a plain door with a
     * judas grille: a proper bed, a table and chairs, a coffer, a washstand, a barred window, two lights; some with a desk
     * and books, some with a family's second bed, one swept and waiting.
     */
    private static void upper(CapitalCraftsShape s) {
        int y = 6;
        for (int z = NC0; z <= SC1; z++) if (z < C0 || z > C1) fill(s, HW, y, z, HW, y + 3, z, stone(y, 0));
        grille(s, HW, y, E);
        run(s, "rail", KX0 + 2, y, 484, 2, false, W, STANDS);
        s.set("rail", KX0 + 1, y, 483, S, 0, STANDS);
        // the turnkeys' room
        pair(s, "cot", -148, y, NC0 + 1, N);
        pair(s, "cot", -146, y, NC0 + 1, N);
        s.set("barracks_footlocker", -144, y, NC0, S, 0, STANDS);
        s.set("barracks_kit_pegs", -147, y + 1, NC0, S, 0, LEANS);
        s.set("barracks_kit_pegs", -145, y + 1, NC0, S, 1, LEANS);
        run(s, "table", -145, y, 479, 2, true, N, STANDS);
        s.set("stool", -146, y, 479, E, 0, STANDS);
        s.set("stool", -143, y, 479, W, 0, STANDS);
        s.set("tableware", -145, y + 1, 479, N, 1, STANDS);
        s.set("melee_arms_chest", -142, y, NC0, S, 0, STANDS);
        s.set("weapon_rack", -141, y, 488, W, 0, LEANS);
        s.set("weapon_rack", -141, y + 1, 488, W, 1, LEANS);
        s.set("torch", -149, y + 2, 480, E, 0, LEANS);
        for (int[] q : new int[][] {{-147, 477}, {-143, 477}, {-145, 484}, {-147, 488}, {-142, 487}, {-142, 481}}) s.set("market_lantern", q[0], y + 3, q[1], N, 1, HUNG);
        // the debtors' rooms
        for (int side = 0; side < 2; side++) {
            boolean north = side == 0;
            int in = north ? S : N, back = in ^ 2, fz = north ? NB : SB;
            for (int j = 0; j < 4; j++) {
                int a = CX + 9 * j;
                for (int x = a; x <= a + 7; x++) for (int yy = y; yy <= y + 3; yy++) s.put(x, yy, fz, stone(yy, 0));
                if (j < 3) for (int v = 0; v <= 5; v++) fill(s, a + 8, y, vz(north, v), a + 8, y + 3, vz(north, v), stone(y, 0));
                s.put(a + 1, y, fz, c(DOOR, in, 0, 0));
                s.put(a + 1, y + 1, fz, c(DOOR, in, 1, 0));
                s.put(a + 1, y + 2, fz, COPING);
                s.put(a + 4, y + 1, fz, c(BARS, in));
                String kind = DEBTORS[side * 4 + j];
                // what every room has: the bed along the west wall, a coffer at its foot, two lights, the washstand
                pair(s, "bed", a, y, vz(north, 1), back);
                s.set("coffer", a, y, vz(north, 2), in, 0, STANDS);
                s.set("market_lantern", a + 3, y + 3, vz(north, 2), N, 1, HUNG);
                s.set("market_wall_lantern", a + 6, y + 2, vz(north, 0), in, 0, LEANS);
                s.set("washstand", a + 7, y, vz(north, 1), W, 0, STANDS);
                s.set("prison_bucket", a + 7, y, vz(north, 4), W, 0, STANDS);
                if (kind.equals("empty")) { // swept, the bed stripped, a broom of straw left
                    s.set("prison_straw", a + 4, y, vz(north, 3), in, j % 3, FREE);
                    continue;
                }
                run(s, "table", a + 3, y, vz(north, 2), 2, true, in, STANDS);
                s.set("chair", a + 3, y, vz(north, 3), back, 0, STANDS);
                s.set("chair", a + 4, y, vz(north, 1), in, 0, STANDS);
                s.set("tableware", a + 3, y + 1, vz(north, 2), in, (j + side) % 4, STANDS);
                switch (kind) {
                    case "scholar" -> {
                        s.set("desk", a + 5, y, vz(north, 0), in, 0, STANDS);
                        stack(s, "bookcase", a + 7, y, vz(north, 3), W, 0, 1);
                    }
                    case "family" -> {
                        pair(s, "cot", a + 6, y, vz(north, 1), back);
                        s.set("rug", a + 4, y, vz(north, 3), in, 0, FREE);
                    }
                    default -> {
                        s.set("market_strongbox", a + 5, y, vz(north, 0), in, 0, STANDS);
                        stack(s, "wardrobe", a + 7, y, vz(north, 3), W, 0, 1);
                    }
                }
                if ((j + side) % 2 == 0) s.set("prison_tally", a + 2, y + 1, vz(north, 0), in, 0, LEANS);
            }
        }
        // the corridor: torches on the walls between the doors, lanterns down its middle
        for (int j = 0; j < 4; j++) {
            int a = CX + 9 * j;
            s.set("torch", a + 6, y + 2, C0, S, 0, LEANS);
            s.set("torch", a + 2, y + 2, C1, N, 0, LEANS);
            s.set("market_lantern", a + 4, y + 3, 482, N, 1, HUNG);
        }
    }

    /**
     * The dungeon under the hall and the first cells, down the stair from the hall: rough mossy stone, a low vault under the
     * hall's flags; the keeper's nook (his table and stool, the brazier, chains and keys on the wall, a torch); five barred
     * cells along the north with straw, irons and buckets; chains along the south wall; at the corridor's end the oubliette,
     * a bottle-shaped pit under a grate in the floor.
     */
    private static void dungeon(CapitalCraftsShape s) {
        for (int x = DX0 - 1; x <= DX1 + 1; x++)
            for (int z = DZ0 - 1; z <= DZ1 + 1; z++)
                for (int y = DY; y <= -1; y++) {
                    boolean edge = x < DX0 || x > DX1 || z < DZ0 || z > DZ1;
                    s.put(x, y, z, edge ? stone(y, DY + 1) : y == DY ? c(FLAG, (x + z) % 3 == 0 ? 2 : 1) : AIR);
                }
        // the stair down from the hall, two wide, falling east; solid stone under each step and west of it
        for (int z = DZ1 - 1; z <= DZ1; z++) {
            for (int y = DY + 1; y <= -1; y++) s.put(DX0, y, z, stone(y, DY + 1));
            for (int i = 0; i < 4; i++) {
                int x = -147 + i;
                s.put(x, -1 - i, z, c(WSTAIR, W, 0, 1));
                for (int y = DY + 1; y < -1 - i; y++) s.put(x, y, z, stone(y, DY + 1));
            }
        }
        // the cells: walls between them, their fronts; the pier west of the first
        for (int k = 0; k <= 5; k++) for (int z = DZ0; z <= 483; z++) fill(s, -143 + 4 * k, DY + 1, z, -143 + 4 * k, -1, z, c(ASHLAR, 1));
        for (int k = 0; k < 5; k++) {
            int x0 = -142 + 4 * k;
            front(s, x0, DY + 1, 483, S);
            s.set("prison_straw", x0 + 1, DY + 1, 480, S, k % 3, FREE);
            s.set("prison_straw", x0, DY + 1, 481, S, (k + 1) % 3, FREE);
            s.set("shackles", x0 + 1, DY + 2, DZ0, S, 0, LEANS);
            s.set("prison_chains", x0, DY + 2, DZ0, S, k % 2, LEANS);
            s.set("prison_bucket", x0 + 2, DY + 1, DZ0, S, 0, STANDS);
            s.set("prison_rushlight", x0 + 2, DY + 2, 480, W, 0, LEANS);
            if (k == 2) s.set("prison_tally", x0 + 2, DY + 3, 481, W, 0, LEANS);
        }
        // the keeper's nook
        s.set("guard_table", -146, DY + 1, 480, S, 0, STANDS);
        s.set("stool", -146, DY + 1, 481, N, 0, STANDS);
        s.set("melee_brazier", -148, DY + 1, 482, E, 0, STANDS);
        s.set("prison_chains", DX0, DY + 2, 479, E, 0, LEANS);
        s.set("craft_key_board", -145, DY + 2, DZ0, S, 0, LEANS);
        s.set("prison_bucket", -144, DY + 1, DZ0, S, 0, STANDS);
        s.set("torch", DX0, DY + 3, 484, E, 0, LEANS);
        // the corridor: torches on the piers and the south wall, lanterns under the vault; chains along the south wall
        for (int x : new int[] {-139, -131}) s.set("torch", x, DY + 3, 484, S, 0, LEANS);
        for (int x : new int[] {-137, -129}) s.set("torch", x, DY + 3, DZ1, N, 0, LEANS);
        for (int x : new int[] {-141, -135}) {
            s.set("shackles", x, DY + 2, DZ1, N, 0, LEANS);
            s.set("prison_straw", x, DY + 1, DZ1, N, (x & 1) + 1, FREE);
        }
        s.set("prison_chains", -132, DY + 2, DZ1, N, 1, LEANS);
        s.set("prison_chains", -127, DY + 2, DZ1, N, 0, LEANS);
        s.set("market_lantern", -140, -1, 485, N, 1, HUNG);
        s.set("market_lantern", -133, -1, 486, N, 1, HUNG);
        // the oubliette: the pit under the grate, a cell wider each way than its mouth, straw and a bucket at the bottom
        for (int x = OX - 2; x <= OX + 2; x++)
            for (int z = OZ - 2; z <= OZ + 2; z++)
                for (int y = DY - 5; y <= DY - 1; y++) {
                    boolean edge = Math.abs(x - OX) == 2 || Math.abs(z - OZ) == 2;
                    s.put(x, y, z, edge || y == DY - 5 ? stone(y, DY - 4) : AIR);
                }
        s.set("prison_grate", OX, DY, OZ, N, 0, FREE);
        s.set("prison_straw", OX, DY - 4, OZ, N, 2, FREE);
        s.set("prison_bucket", OX + 1, DY - 4, OZ - 1, W, 0, STANDS);
        s.set("market_lantern", OX - 1, -1, OZ + 1, N, 1, HUNG);
        s.set("market_lantern", -146, -1, 479, N, 1, HUNG);
        s.set("torch", -142, DY + 3, DZ1, N, 0, LEANS);
    }

    /** The walls closing the yard off from the courts, as high as a man and a half, coped, each with its gate standing open. */
    private static void yardWalls(CapitalCraftsShape s) {
        for (int[] w : new int[][] {{IWX, IWX1, IGW}, {IEX, IEX1, IGE}})
            for (int x = w[0]; x <= w[1]; x++) {
                boolean gate = x == w[2] || x == w[2] + 1;
                for (int y = 1; y <= 5; y++) s.put(x, y, IZ, gate && y <= 3 ? AIR : gate && y == 4 ? COPING : stone(y, 1));
                s.put(x, 6, IZ, COPING);
                if (!gate && (x & 1) == 0) s.put(x, 7, IZ, c(CSLAB, 0, 0));
            }
        for (int[] w : new int[][] {{IGW}, {IGE}})
            for (int p = 0; p < 3; p++) {
                s.set("prison_gate_leaf", w[0] - 1, 1 + p, IZ + 1, S, p, LEANS);
                s.set("prison_gate_leaf", w[0] + 2, 1 + p, IZ + 1, S, p, LEANS);
            }
    }

    // ------------------------------------------------------------------------------------------------ rooms, for the tests

    /** A room: its name, its plan box and the floor it stands on (y of the floor block). */
    record Room(String name, int x0, int z0, int x1, int z1, int y) {}

    static List<Room> rooms() {
        List<Room> l = new ArrayList<>();
        l.add(new Room("gate passage", PX0, GZ0 + 1, PX1, GZ1 - 1, 0));
        l.add(new Room("gaoler's lodge", GX0 + 1, GZ0 + 1, PX0 - 2, GZ1 - 1, 0));
        l.add(new Room("guard room", PX1 + 2, GZ0 + 1, GX1 - 1, GZ1 - 1, 0));
        l.add(new Room("clerk's room", GX0 + 1, GZ0 + 1, -149, GZ1 - 1, 5));
        l.add(new Room("warden's office", -147, GZ0 + 1, GX1 - 1, GZ1 - 1, 5));
        l.add(new Room("turnkeys' hall", KX0 + 1, NC0, HW - 1, SC1, 0));
        l.add(new Room("corridor", CX, C0, KX1 - 1, C1, 0));
        l.add(new Room("turnkeys' room", KX0 + 1, NC0, HW - 1, SC1, 5));
        l.add(new Room("upper corridor", CX, C0, KX1 - 1, C1, 5));
        for (int side = 0; side < 2; side++)
            for (int k = 0; k < CELLS; k++) {
                int x0 = CX + 4 * k;
                l.add(new Room((side == 0 ? "north" : "south") + (side == 1 && k == YK ? " yard passage" : " cell " + k), x0, side == 0 ? NC0 : SB + 1, x0 + 2, side == 0 ? NB - 1 : SC1, 0));
            }
        for (int side = 0; side < 2; side++)
            for (int j = 0; j < 4; j++) {
                int a = CX + 9 * j;
                l.add(new Room((side == 0 ? "north" : "south") + " debtors' room " + j, a, side == 0 ? NC0 : SB + 1, a + 7, side == 0 ? NB - 1 : SC1, 5));
            }
        l.add(new Room("dungeon keeper's nook", DX0, DZ0, -144, 486, DY));
        l.add(new Room("dungeon corridor", -143, 484, DX1, DZ1, DY));
        for (int k = 0; k < 5; k++) l.add(new Room("dungeon cell " + k, -142 + 4 * k, DZ0, -140 + 4 * k, 482, DY));
        return l;
    }
}
