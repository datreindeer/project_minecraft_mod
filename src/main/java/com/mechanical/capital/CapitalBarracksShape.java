package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.capital.CapitalInnShape.Build;
import com.mechanical.capital.CapitalInnShape.Inn;

/**
 * The city guard's barracks as pure geometry (docs/capital-plan.md, "Barracks: bygget"): every block as a plan position, a
 * height over the plot's ground block and a material code of {@link CapitalCraftsShape}'s (with three of its own). No game
 * types, so it is run and checked outside the game; {@link CapitalBarracks} turns the codes into blocks,
 * {@link CapitalBarracksGrounds} lays the yard, the lane and what stands in them.
 * <p>
 * A walled compound on the plan's square at (88, 492): a crenellated yard wall with buttresses and arrow loops, a square
 * tower at each corner on a corbel table, the gatehouse on the west toward the south street (two flanking towers under hipped
 * roofs, the passage with its portcullis drawn up, the gate warden's room with the stair, the guard room, the gate room over
 * the passage). Round the drill yard five houses of the city's kit ({@link CapitalCraftsShape#house}: stone ground floor,
 * jettied timber storey, steep roof): the long barrack block (sergeant's room, stair hall, two dormitories of bunks), the
 * mess hall open to its tie beams with the kitchen behind the serving hatch, the armoury with the smith's corner and the
 * quartermaster's store over it, the headquarters with the captain's office and his quarters, and the stables.
 */
final class CapitalBarracksShape {
    /** The barracks' furniture beyond the Craft Streets', the East Craft Market's and the inns' (numbered on after them, see {@link CapitalCraftsShape#MORE}). */
    static final String[] F_SET = {"barracks_footlocker", "barracks_kit_pegs", "barracks_roster", "barracks_mast", "barracks_portcullis", "barracks_banner", "barracks_door_shield",
            "melee_bunk", "melee_spear_rack", "melee_armour_stand", "melee_grindstone", "melee_shield_wall", "melee_arms_chest", "melee_hall_table",
            "melee_quartermaster_desk", "melee_training_dummy", "melee_brazier", "melee_chandelier", "weapon_rack", "weapon_stand", "armour", "map_table",
            "library_wall_map", "library_chest", "desk", "guard_table", "signal_horn", "hoist", "arrow_barrel", "archery_butt", "archery_straw_bale",
            "archery_bow_rack", "archery_line_post", "quintain", "saddle_rack"};

    // the barracks' own materials (the kit's are under 32, the East Craft Market's 40..47, the inns' 48..49): an arrow loop (a facing, b part), a merlon (a facing), turf
    static final int LOOP = 50, MERLON = 51, GRASS = 52, GRAVEL = 53;

    /** The plot: the plan's square, and the lane from the south street to the gate. */
    static final int X0 = 42, X1 = 135, Z0 = 456, Z1 = 507, LANE_X0 = 14, LZ0 = 489, LZ1 = 495;
    /** The yard wall's ring (a cell thick), its height (the coping course; merlons one over it). */
    static final int WX0 = 43, WX1 = 134, WZ0 = 457, WZ1 = 506, WALL = 4;
    /** The gatehouse: its box, the passage between the two towers. */
    static final int GX0 = 42, GX1 = 49, GZ0 = 485, GZ1 = 499, PZ0 = 491, PZ1 = 493;
    /** The corner towers: the north-west corner of each 5 x 5 body, and the way its two outer faces look (x side, z side). */
    static final int[][] TOWERS = {{43, 457, W, N}, {130, 457, E, N}, {43, 502, W, S}, {130, 502, E, S}};

    /** A house of the kit's in the barracks: its key, its house, where it stands (origin, turn: 0 front north, 1 east, 2 south, 3 west), its depth. */
    record Bldg(String key, House house, int ox, int oz, int rot, int d) {
        Inn inn() {
            return new Inn(key, key, 0, house, ox, oz, rot, 0);
        }

        int[] at(int lx, int lz) {
            return CapitalInnShape.at(house, ox, oz, rot, lx, lz);
        }

        int face(int f) {
            return CapitalInnShape.face(inn(), f);
        }

        int[] box() {
            return CapitalInnShape.box(house, ox, oz, rot, d);
        }

        int w() {
            return house.w();
        }
    }

    static final Bldg BARRACK = new Bldg("barrack", new House("barrack block", 0, 39, false, 1, false, 2, UMBER, 0, true, 1, false, false, 71), 91, 468, 2, 11);
    static final Bldg MESS = new Bldg("mess", new House("mess hall", 0, 29, false, 1, false, 2, RED, 1, true, 0, false, false, 72), 126, 468, 2, 11);
    static final Bldg ARMOURY = new Bldg("armoury", new House("armoury", 0, 19, false, 1, false, 2, UMBER, 3, true, 1, false, false, 73), 123, 493, 3, 11);
    static final Bldg HQ = new Bldg("headquarters", new House("headquarters", 0, 15, false, 1, true, 2, UMBER, 0, true, 1, false, false, 74), 56, 494, 0, 12);
    static final Bldg STABLES = new Bldg("stables", new House("stables", 0, 24, false, 0, false, 1, UMBER, 1, true, 0, false, false, 75), 96, 498, 0, 6);
    static final List<Bldg> HOUSES = List.of(BARRACK, MESS, ARMOURY, HQ, STABLES);

    private CapitalBarracksShape() {}

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("barracks yard wall", X0, Z0, X1, Z1, CapitalBarracksShape::wall));
        l.add(new Piece("barracks towers", X0, Z0, X1, Z1, CapitalBarracksShape::towers));
        l.add(new Piece("barracks gatehouse", GX0 - 1, GZ0, GX1 + 1, GZ1, CapitalBarracksShape::gatehouse));
        for (Bldg b : HOUSES) {
            int[] bx = b.box();
            l.add(new Piece("barracks " + b.key(), Math.max(X0, bx[0]), Math.max(Z0, bx[1]), Math.min(X1, bx[2]), Math.min(Z1, bx[3]),
                    s -> s.house(b.house(), b.ox(), b.oz(), b.rot(), b.d(), x -> inside(new Build(x, b.inn()), b))));
        }
        return l;
    }

    // ------------------------------------------------------------------------------------------------ the wall and its towers

    static boolean inTower(int x, int z) {
        for (int[] t : TOWERS) if (x >= t[0] && x <= t[0] + 4 && z >= t[1] && z <= t[1] + 4) return true;
        return false;
    }

    static boolean inGatehouse(int x, int z) {
        return x >= GX0 && x <= GX1 && z >= GZ0 && z <= GZ1;
    }

    static boolean ring(int x, int z) {
        return (x == WX0 || x == WX1) && z >= WZ0 && z <= WZ1 || (z == WZ0 || z == WZ1) && x >= WX0 && x <= WX1;
    }

    /** The way the ring's face looks out at (x, z). */
    static int out(int x, int z) {
        return x == WX0 ? W : x == WX1 ? E : z == WZ0 ? N : S;
    }

    /** How far along the ring (x, z) lies from the nearest corner tower or the gatehouse (for the rhythm of buttresses and loops). */
    private static int along(int x, int z) {
        return x == WX0 || x == WX1 ? z - WZ0 : x - WX0;
    }

    /**
     * The yard wall: ashlar on a mossy plinth, a coping course, merlons on every other cell; outside it buttresses every
     * eight cells with sloped tops, and between them arrow loops two high.
     */
    private static void wall(CapitalCraftsShape s) {
        for (int x = WX0; x <= WX1; x++)
            for (int z = WZ0; z <= WZ1; z++) {
                if (!ring(x, z) || inTower(x, z) || inGatehouse(x, z)) continue;
                int o = out(x, z), a = along(x, z), ox = x + DIR[o][0], oz = z + DIR[o][1];
                for (int y = 1; y < WALL; y++) s.put(x, y, z, c(ASHLAR, y == 1 ? 1 : 0));
                s.put(x, WALL, z, COPING);
                s.put(x, WALL + 1, z, (x + z) % 2 == 0 ? c(MERLON, o) : AIR);
                boolean nearEnd = inTower(x + 3 * DIR[(o + 1) & 3][0], z + 3 * DIR[(o + 1) & 3][1]) || inTower(x - 3 * DIR[(o + 1) & 3][0], z - 3 * DIR[(o + 1) & 3][1])
                        || inGatehouse(x + 3 * DIR[(o + 1) & 3][0], z + 3 * DIR[(o + 1) & 3][1]) || inGatehouse(x - 3 * DIR[(o + 1) & 3][0], z - 3 * DIR[(o + 1) & 3][1]);
                if (nearEnd) continue;
                if (Math.floorMod(a, 8) == 4) { // a buttress, its top sloping out from the wall
                    s.put(ox, 1, oz, c(ASHLAR, 1));
                    s.put(ox, 2, oz, c(ASHLAR, 0));
                    s.put(ox, 3, oz, c(CSTAIR, o ^ 2, 0));
                } else if (Math.floorMod(a, 8) == 0) { // an arrow loop
                    s.put(x, 2, z, c(LOOP, o, 1));
                    s.put(x, 3, z, c(LOOP, o, 3));
                }
            }
    }

    /**
     * The four corner towers: a 5 x 5 body of ashlar eight high with an arrow loop three high in each outer face, a corbel
     * table along both outer faces carrying the parapet a cell out (a clasping buttress under the corner), the deck of coping
     * and merlons round it.
     */
    private static void towers(CapitalCraftsShape s) {
        for (int[] t : TOWERS) {
            int bx = t[0], bz = t[1], fx = t[2], fz = t[3];
            int px = fx == W ? bx - 1 : bx + 5, pz = fz == N ? bz - 1 : bz + 5; // the parapet's outer column and row
            for (int x = bx; x <= bx + 4; x++)
                for (int z = bz; z <= bz + 4; z++)
                    for (int y = 1; y <= 8; y++) s.put(x, y, z, c(ASHLAR, y == 1 ? 1 : 0));
            for (int y = 1; y <= 8; y++) s.put(px, y, pz, y % 3 == 0 ? COPING : c(ASHLAR, y == 1 ? 1 : 0)); // the clasping buttress under the corner
            for (int z = bz; z <= bz + 4; z++) s.put(px, 8, z, c(CORBEL, fx));
            for (int x = bx; x <= bx + 4; x++) s.put(x, 8, pz, c(CORBEL, fz));
            int x0 = Math.min(bx, px), x1 = Math.max(bx + 4, px), z0 = Math.min(bz, pz), z1 = Math.max(bz + 4, pz);
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++) {
                    s.put(x, 9, z, COPING);
                    boolean edge = x == x0 || x == x1 || z == z0 || z == z1, corner = (x == x0 || x == x1) && (z == z0 || z == z1);
                    if (edge && (corner || (x + z) % 2 == 0)) s.put(x, 10, z, c(MERLON, x == x0 ? W : x == x1 ? E : z == z0 ? N : S));
                }
            for (int y = 3; y <= 5; y++) { // a loop three high in each outer face
                int part = y == 3 ? 1 : y == 5 ? 3 : 2;
                s.put(fx == W ? bx : bx + 4, y, bz + 2, c(LOOP, fx, part));
                s.put(bx + 2, y, fz == N ? bz : bz + 4, c(LOOP, fz, part));
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the gatehouse

    /** A loop three high at (x, y0..y0 + 2, z) looking o. */
    private static void loop3(CapitalCraftsShape s, int x, int y0, int z, int o) {
        for (int i = 0; i < 3; i++) s.put(x, y0 + i, z, c(LOOP, o, i == 0 ? 1 : i == 2 ? 3 : 2));
    }

    /** A hipped roof of tiles over the box x0..x1, z0..z1 from y0: rings of stairs climbing inward, tiles under them, slabs on the ridge. */
    static void hip(CapitalCraftsShape s, int x0, int z0, int x1, int z1, int y0, int roof) {
        int k = 0;
        for (; x0 + k <= x1 - k && z0 + k <= z1 - k; k++) {
            int ax = x0 + k, bx = x1 - k, az = z0 + k, bz = z1 - k, y = y0 + k;
            for (int x = ax; x <= bx; x++)
                for (int z = az; z <= bz; z++) {
                    if (x != ax && x != bx && z != az && z != bz) continue;
                    if (ax == bx || az == bz) {
                        s.put(x, y, z, c(TILE, roof));
                        s.put(x, y + 1, z, c(TSLAB, roof, 0));
                        continue;
                    }
                    int up = z == az ? S : z == bz ? N : x == ax ? E : W;
                    s.put(x, y, z, c(TSTAIR, roof, up, 0));
                    if (k > 0) s.put(x, y - 1, z, c(TILE, roof));
                }
        }
        int ax = x0 + k - 1, bx = x1 - k + 1, az = z0 + k - 1, bz = z1 - k + 1;
        if (ax < bx && az < bz) for (int x = ax + 1; x < bx; x++) for (int z = az + 1; z < bz; z++) s.put(x, y0 + k, z, c(TSLAB, roof, 0));
        if (ax < bx && az < bz && (bx - ax == 1 || bz - az == 1)) // a ring two across leaves no inside: its ridge of slabs on top
            for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) s.put(x, y0 + k, z, c(TSLAB, roof, 0));
    }

    /**
     * The gatehouse: two flanking towers ten high either side of the passage, the arch at each end of the passage on dressed
     * shoulders, the portcullis drawn up under the outer arch; the gate warden's room with the stair (north), the guard room
     * (south), the gate room over the passage joining both upper rooms; loops to the street, casements to the yard; the deck of
     * coping with merlons all round, a hipped roof of tiles over each tower; lanterns either side of the outer arch.
     */
    private static void gatehouse(CapitalCraftsShape s) {
        for (int x = GX0; x <= GX1; x++)
            for (int z = GZ0; z <= GZ1; z++) {
                boolean passage = z >= PZ0 && z <= PZ1, face = x == GX0 || x == GX1;
                boolean wall = face || z == GZ0 || z == GZ1 || z == PZ0 - 1 || z == PZ1 + 1;
                s.put(x, 0, z, passage ? c(FLAG, 2) : wall ? COPING : c(FLAG, (x + z) % 3 == 0 ? 1 : 0));
                for (int y = 1; y <= 10; y++) {
                    int code;
                    if (y == 10) code = COPING;
                    else if (passage) {
                        if (y <= 4) code = face && y == 4 ? (z == PZ0 ? c(CSTAIR, N, 1) : z == PZ1 ? c(CSTAIR, S, 1) : AIR) : AIR;
                        else if (y == 5) code = face ? COPING : c(PLANK, 1);
                        else code = face ? c(ASHLAR, 0) : AIR;
                    } else if (wall) code = y == 5 ? COPING : c(ASHLAR, y == 1 ? 1 : 0);
                    else code = y == 5 ? c(PLANK, 1) : AIR;
                    s.put(x, y, z, code);
                }
            }
        // the keystone course over each arch, a dressed band at the floor between the storeys all round
        for (int x : new int[] {GX0, GX1}) s.put(x, 5, (PZ0 + PZ1) / 2, COPING);
        // doors from the passage into both towers; the upper rooms open into the gate room
        int dx = 46;
        for (int[] d : new int[][] {{PZ0 - 1, S}, {PZ1 + 1, N}}) {
            s.put(dx, 1, d[0], c(DOOR, d[1], 0, 0));
            s.put(dx, 2, d[0], c(DOOR, d[1], 1, 0));
            s.put(dx, 3, d[0], COPING);
            s.put(dx, 6, d[0], AIR);
            s.put(dx, 7, d[0], AIR);
            s.put(dx, 8, d[0], COPING);
        }
        // the stair up the warden's room along its north wall, from the west; under each step its stone
        for (int i = 0; i < 4; i++) {
            s.put(44 + i, 1 + i, GZ0 + 1, c(WSTAIR, E, 0, 1));
            for (int y = 1; y < 1 + i; y++) s.put(44 + i, y, GZ0 + 1, c(ASHLAR, 0));
        }
        s.put(46, 5, GZ0 + 1, AIR);
        s.put(47, 5, GZ0 + 1, AIR);
        // loops to the street and to the sides, casements to the yard
        for (int z : new int[] {487, 497}) {
            loop3(s, GX0, 2, z, W);
            loop3(s, GX0, 6, z, W);
            for (int y = 2; y <= 3; y++) s.put(GX1, y, z, c(CASE, E, y - 2, 1));
            for (int y = 7; y <= 8; y++) s.put(GX1, y, z, c(CASE, E, y - 7, 1));
        }
        loop3(s, GX0, 6, (PZ0 + PZ1) / 2, W);
        for (int y = 7; y <= 8; y++) s.put(GX1, y, (PZ0 + PZ1) / 2, c(CASE, E, y - 7, 1));
        loop3(s, 45, 2, GZ0, N);
        loop3(s, 45, 6, GZ0, N);
        loop3(s, 45, 2, GZ1, S);
        loop3(s, 45, 6, GZ1, S);
        // the deck's merlons all round, the hipped roofs over the towers
        for (int x = GX0; x <= GX1; x++)
            for (int z = GZ0; z <= GZ1; z++) {
                boolean edge = x == GX0 || x == GX1 || z == GZ0 || z == GZ1, corner = (x == GX0 || x == GX1) && (z == GZ0 || z == GZ1);
                if (edge && (corner || (x + z) % 2 == 1)) s.put(x, 11, z, c(MERLON, x == GX0 ? W : x == GX1 ? E : z == GZ0 ? N : S));
            }
        hip(s, GX0 + 1, GZ0 + 1, GX1 - 1, PZ0 - 2, 11, UMBER);
        hip(s, GX0 + 1, PZ1 + 2, GX1 - 1, GZ1 - 1, 11, UMBER);
        // the portcullis drawn up under the outer arch, the winch over it
        for (int z = PZ0; z <= PZ1; z++) s.set("barracks_portcullis", GX0 + 1, 4, z, W, z == PZ0 ? 3 : z == PZ1 ? 1 : 2, HUNG);
        s.set("hoist", GX0 + 1, 6, PZ0, E, 0, LEANS);
        s.set("hoist", GX0 + 1, 7, PZ0, E, 1, FREE);
        s.set("market_lantern", 46, 4, (PZ0 + PZ1) / 2, N, 1, HUNG);
        for (int z : new int[] {PZ0 - 1, PZ1 + 1}) s.set("market_wall_lantern", GX0 - 1, 3, z, W, 0, LEANS);
        for (int z : new int[] {PZ0 - 1, PZ1 + 1}) s.set("market_wall_lantern", GX1 + 1, 3, z, E, 0, LEANS);
        // the gate warden's room: the bench, the arms chest, the key board, the lantern
        s.set("street_bench", 44, 1, 489, N, 1, STANDS);
        s.set("street_bench", 45, 1, 489, N, 3, STANDS);
        s.set("melee_arms_chest", 43, 1, 488, E, 0, STANDS);
        s.set("craft_key_board", 48, 2, 489, W, 0, LEANS);
        s.set("weapon_rack", 43, 1, 489, E, 0, LEANS);
        s.set("weapon_rack", 43, 2, 489, E, 1, LEANS);
        s.set("market_lantern", 45, 4, 488, N, 1, HUNG);
        // the guard room: the table with the dice and stools, the roster, the horn, the brazier, racks
        s.set("guard_table", 45, 1, 497, N, 0, STANDS);
        s.set("stool", 44, 1, 497, E, 0, STANDS);
        s.set("stool", 46, 1, 497, W, 0, STANDS);
        s.set("barracks_roster", 47, 2, 498, N, 0, LEANS);
        s.set("signal_horn", 48, 1, 498, W, 0, STANDS);
        s.set("melee_brazier", 48, 1, 496, W, 0, STANDS);
        s.set("weapon_rack", 43, 1, 495, E, 0, LEANS);
        s.set("weapon_rack", 43, 2, 495, E, 1, LEANS);
        s.set("barracks_kit_pegs", 43, 2, 496, E, 1, LEANS);
        s.set("market_lantern", 45, 4, 496, N, 1, HUNG);
        // the gate room over the passage: arrow barrels by the loops, a cot for the night watch, racks, lanterns
        s.set("arrow_barrel", 43, 6, 486, E, 0, STANDS);
        s.set("arrow_barrel", 43, 6, 498, E, 0, STANDS);
        s.set("cot", 48, 6, 497, S, 1, STANDS);
        s.set("cot", 48, 6, 496, S, 0, STANDS);
        s.set("barracks_footlocker", 48, 6, 495, W, 1, STANDS);
        s.set("melee_spear_rack", 48, 6, 488, W, 0, STANDS);
        s.set("melee_spear_rack", 48, 7, 488, W, 1, FREE);
        s.set("barracks_kit_pegs", 43, 7, 488, E, 0, LEANS);
        for (int z : new int[] {487, 492, 497}) s.set("market_lantern", 46, 9, z, N, 1, HUNG);
        for (int z : new int[] {489, 495}) { // the guard's banners on the street face, the shield over the arch
            s.set("barracks_banner", GX0 - 1, 6, z, W, 0, LEANS);
            s.set("barracks_banner", GX0 - 1, 7, z, W, 1, LEANS);
        }
        s.set("barracks_door_shield", GX0 - 1, 5, (PZ0 + PZ1) / 2, W, 0, LEANS);
    }

    // ------------------------------------------------------------------------------------------------ the houses

    /** The guard's colours on a house front: a banner two long hung on the stone wall each side of the door, a shield over it. */
    private static void heraldry(Build b, Bldg h) {
        int[] banners, shields;
        switch (h.key()) {
            case "barrack" -> { banners = new int[] {9, 13, 29}; shields = new int[] {11}; }
            case "mess" -> { banners = new int[] {15, 19}; shields = new int[] {3, 17}; }
            case "armoury" -> { banners = new int[] {5, 9}; shields = new int[] {6}; }
            case "headquarters" -> { banners = new int[] {6, 11}; shields = new int[] {3}; }
            default -> { return; }
        }
        for (int lx : banners) {
            b.fp("barracks_banner", lx, 2, -1, N, 0, LEANS);
            b.fp("barracks_banner", lx, 3, -1, N, 1, LEANS);
        }
        for (int lx : shields) b.fp("barracks_door_shield", lx, 3, -1, N, 0, LEANS);
    }

    private static void inside(Build b, Bldg h) {
        heraldry(b, h);
        switch (h.key()) {
            case "barrack" -> barrack(b);
            case "mess" -> mess(b);
            case "armoury" -> armoury(b);
            case "headquarters" -> headquarters(b);
            default -> b.stables(5, true);
        }
    }

    /** A stone ground floor's front: ashlar on a mossy plinth, casements, doors, buttresses carrying the jetty's posts. */
    private static void front(Build b, int[] windows, int[] doors, int[] buttresses) {
        CapitalCraftsShape s = b.s;
        int w = b.w;
        for (int x = 0; x < w; x++) for (int y = 1; y <= G; y++) b.p(x, y, 0, x == 0 || x == w - 1 ? COPING : c(ASHLAR, y == 1 ? 1 : 0));
        for (int x : windows) s.stoneWindow(x, 0, N);
        for (int x : doors) b.outerDoor(x, 0, N, true);
        for (int x : buttresses) {
            b.p(x, 1, -1, c(ASHLAR, 1));
            b.p(x, 2, -1, c(ASHLAR, 0));
            b.p(x, 3, -1, c(CSTAIR, s.f(S), 0));
        }
    }

    /** The ground floor's back wall plain ashlar (it stands against the yard wall). */
    private static void plainBack(Build b, int d) {
        for (int x = 1; x < b.w - 1; x++) for (int y = 1; y <= G; y++) b.p(x, y, d - 1, c(ASHLAR, y == 1 ? 1 : 0));
    }

    /** The timber storey's front and back walls again, with casements in every other bay (or all), so the furniture can keep to the blind bays. */
    private static void upper(Build b, int z0, int d, boolean all) {
        int[] pats = new int[b.w / 4 + 1];
        for (int i = 0; i < pats.length; i++) pats[i] = all || i % 2 == 0 ? 1 : 2;
        b.s.wallX(z0, 0, b.w - 1, 1 + G, STOREY, pats, true, N);
        b.s.wallX(d - 1, 0, b.w - 1, 1 + G, STOREY, pats, true, S);
    }

    /** A bunk two long and two high with its back to the wall, from (lx, lz) on toward the facing's clockwise side. */
    private static void bunk(Build b, int lx, int y, int lz, int f) {
        int[] cw = DIR[(f + 1) & 3];
        for (int k = 0; k < 4; k++) b.fp("melee_bunk", lx + (k / 2) * cw[0], y + k % 2, lz + (k / 2) * cw[1], f, k, k % 2 == 0 ? STANDS : FREE);
    }

    /** A soldier's place by a wall at lx on row lz (looking f into the room): his footlocker, his kit pegs over it. */
    private static void locker(Build b, int lx, int y, int lz, int f, boolean pegs) {
        b.fp("barracks_footlocker", lx, y, lz, f, (lx + lz) % 3 == 0 ? 1 : 0, STANDS);
        if (pegs) b.fp("barracks_kit_pegs", lx, y + 1, lz, f, lx % 2, LEANS);
    }

    /**
     * The barrack block (40 x 11, its front south to the yard): the sergeant's room at the east end (bed, desk, roster,
     * fireplace), the stair hall, the first dormitory west of it (bunks along both long walls, each with a footlocker at its
     * foot and kit pegs over it, two tables, a fireplace with a bench, racks at the ends); over it all the second dormitory
     * under the jettied timber storey.
     */
    private static void barrack(Build b) {
        int w = b.w, d = 11;
        front(b, new int[] {2, 6, 10, 18, 22, 26, 30, 34, 38}, new int[] {11}, new int[] {4, 8, 12, 16, 20, 24, 28, 32, 36});
        plainBack(b, d);
        upper(b, -1, d, false);
        b.partZ(8, 1, 9, 1, 4, 5);
        b.partZ(14, 1, 9, 1, 4, 5);
        b.flight(9, 1, 9, 1, 4, 0);
        b.p(11, 5, 9, AIR);
        b.p(12, 5, 9, AIR);
        for (int x : new int[] {16, 20, 24, 28, 32, 36}) for (int z = 1; z <= 9; z++) b.p(x, 4, z, b.s.beam(2)); // tie beams
        // the sergeant's room
        b.fireplace(4, 9, N, true);
        b.fp("bed", 7, 1, 9, S, 1, STANDS);
        b.fp("bed", 7, 1, 8, S, 0, STANDS);
        b.one("coffer", 7, 1, 7, W);
        b.one("barracks_footlocker", 6, 1, 9, N);
        b.one("desk", 1, 1, 5, E);
        b.one("chair", 2, 1, 5, W);
        b.fp("barracks_roster", 7, 2, 3, W, 0, LEANS);
        b.tall("weapon_rack", 1, 1, 8, E, LEANS);
        b.fp("barracks_kit_pegs", 1, 2, 2, E, 0, LEANS);
        b.hung(4, 4, 2);
        b.hung(4, 4, 7);
        // the stair hall
        for (int x : new int[] {9, 12, 13}) b.fp("barracks_kit_pegs", x, 2, 1, S, x % 2, LEANS);
        b.tall("melee_spear_rack", 13, 1, 4, W, STANDS);
        b.hung(11, 4, 4);
        b.hung(11, 4, 7);
        // the first dormitory
        for (int x = 15; x <= 38; x++) {
            int r = Math.floorMod(x - 2, 4);
            if (r == 0) locker(b, x, 1, 1, S, false);
            if (r == 3) locker(b, x, 1, 1, S, true);
            if (r == 1 && x + 1 <= 38) bunk(b, x + 1, 1, 1, S);
            if (x >= 25 && x <= 28) continue; // the fireplace's bay on the back wall
            if (r == 0) locker(b, x, 1, 9, N, false);
            if (r == 3) locker(b, x, 1, 9, N, true);
            if (r == 1 && x + 1 <= 38) bunk(b, x, 1, 9, N);
        }
        b.fireplace(26, 9, N, true);
        b.run("bench", 25, 1, 7, 3, true, S, STANDS);
        for (int x0 : new int[] {19, 31}) {
            b.run("table", x0, 1, 5, 3, true, N, STANDS);
            for (int x = x0; x <= x0 + 2; x += 2) {
                b.one("stool", x, 1, 4, S);
                b.one("stool", x, 1, 6, N);
            }
            b.fp("tableware", x0 + 1, 2, 5, N, x0 == 19 ? 1 : 3, STANDS);
        }
        b.tall("weapon_rack", 15, 1, 3, E, LEANS);
        b.tall("weapon_rack", 15, 1, 7, E, LEANS);
        b.tall("melee_spear_rack", 38, 1, 4, W, STANDS);
        b.tall("melee_armour_stand", 38, 1, 6, W, STANDS);
        for (int x : new int[] {17, 21, 25, 29, 33, 37}) {
            b.hung(x, 4, 3);
            b.hung(x, 4, 7);
        }
        // the second dormitory upstairs: bunks in the blind bays, footlockers and pegs beside them, tables down the middle
        int y = 1 + G + 1;
        for (int k = 1; k <= 9; k += 2) {
            int x0 = 4 * k;
            bunk(b, x0 + 2, y, 0, S);
            locker(b, x0, y, 0, S, true);
            if (x0 + 3 <= w - 2) locker(b, x0 + 3, y, 0, S, true);
            if (k == 3) continue; // the stair comes up here
            bunk(b, x0 + 1, y, 9, N);
            locker(b, x0, y, 9, N, true);
            if (x0 + 3 <= w - 2) locker(b, x0 + 3, y, 9, N, false);
        }
        b.run("order_rail", 9, y, 8, 4, true, S, STANDS);
        for (int x0 : new int[] {17, 27}) {
            b.run("table", x0, y, 4, 3, true, N, STANDS);
            for (int x = x0; x <= x0 + 2; x += 2) {
                b.one("stool", x, y, 3, S);
                b.one("stool", x, y, 5, N);
            }
            b.fp("tableware", x0 + 2, y + 1, 4, N, 2, STANDS);
        }
        for (int x = 3; x <= w - 3; x += 4) {
            b.hung(x, y + 2, 2);
            b.hung(x, y + 2, 7);
        }
    }

    /**
     * The mess hall (30 x 11, its front south to the yard): the hall two storeys high under tie beams (the storey's floor
     * taken out), two long tables with benches, a fireplace in the west gable, chandeliers and lanterns; the serving hatch
     * through the partition from the kitchen at the east end (oven, spit and pot under a brick breast, the worktable, the
     * larder, food hung from the joists, stores), a loft over the kitchen.
     */
    private static void mess(Build b) {
        int w = b.w, d = 11;
        front(b, new int[] {2, 6, 10, 14, 22, 26}, new int[] {3}, new int[] {4, 8, 12, 16, 20, 24, 28});
        b.p(17, 1, 0, c(DOOR, b.s.f(N), 0, 0)); // the hall's double door
        b.p(17, 2, 0, c(DOOR, b.s.f(N), 1, 0));
        b.p(18, 1, 0, c(DOOR, b.s.f(N), 0, 1));
        b.p(18, 2, 0, c(DOOR, b.s.f(N), 1, 1));
        b.p(17, 3, 0, COPING);
        b.p(18, 3, 0, COPING);
        b.p(17, 0, 0, COPING);
        b.p(18, 0, 0, COPING);
        plainBack(b, d);
        upper(b, 0, d, true);
        for (int x = 9; x <= w - 2; x++) for (int z = 1; z <= d - 2; z++) b.p(x, 1 + G, z, AIR); // the hall open to the tie beams
        for (int x : new int[] {12, 16, 20, 24}) for (int z = 1; z <= d - 2; z++) b.p(x, 1 + G, z, b.s.beam(2));
        b.partZ(8, 1, 9, 1, 8, 5);
        for (int z = 2; z <= 3; z++) { // the serving hatch
            b.p(8, 2, z, AIR);
            b.p(8, 3, z, AIR);
        }
        b.run("market_tavern_counter", 8, 1, 2, 2, false, E, STANDS);
        b.fp("tableware", 8, 2, 3, E, 0, STANDS);
        // the hall
        for (int z : new int[] {3, 7})
            for (int[] r : new int[][] {{11, 7}, {20, 7}}) {
                b.run("melee_hall_table", r[0], 1, z, r[1], true, N, STANDS);
                b.run("melee_hall_bench", r[0], 1, z - 1, r[1], true, S, STANDS);
                b.run("melee_hall_bench", r[0], 1, z + 1, r[1], true, N, STANDS);
                for (int x = r[0] + 1; x < r[0] + r[1]; x += 2) b.fp("tableware", x, 2, z, x % 4 == 1 ? N : S, (x + z) % 4, STANDS);
            }
        b.fireplace(28, 5, W, true);
        for (int x : new int[] {12, 16, 20, 24}) for (int z : new int[] {1, 5, 9}) b.hung(x, 4, z);
        for (int x : new int[] {14, 22}) b.fp("melee_chandelier", x, 8, 5, N, 0, HUNG);
        b.tall("weapon_rack", 9, 1, 8, E, LEANS);
        // the kitchen
        for (int x = 1; x <= 7; x++) for (int z = 1; z <= d - 2; z++) b.p(x, 0, z, c(FLAG, (x + z) % 4 == 0 ? 1 : 0));
        for (int y = 1; y <= G; y++) for (int x = 3; x <= 5; x++) b.p(x, y, d - 1, BRICK);
        b.s.chimney(4, d - 1, 1);
        b.one("bread_oven", 4, 1, 9, N);
        b.one("spit", 3, 1, 9, N);
        b.one("cooking_pot", 5, 1, 9, N);
        b.run("worktable", 2, 1, 6, 2, true, S, STANDS);
        b.fp("larder", 1, 1, 8, E, 0, LEANS);
        b.fp("larder", 1, 2, 8, E, 0, LEANS);
        b.one("keg", 1, 1, 9, E);
        b.one("sacks", 7, 1, 9, W);
        b.one("crate", 7, 1, 8, W);
        b.one("street_barrels", 6, 1, 1, S);
        b.one("sacks", 7, 1, 1, S);
        b.fp("hanging_food", 2, 4, 4, N, 0, HUNG);
        b.fp("hanging_food", 6, 4, 4, E, 0, HUNG);
        b.hung(4, 4, 2);
        b.hung(4, 4, 7);
    }

    /** The smith's hearth round the forge at (cx, lz) against the back wall: brick cheeks, a corbelled lip, the stack up through the roof. */
    private static void hearth(Build b, int cx, int lz) {
        for (int y = 1; y <= 2; y++) {
            b.p(cx - 1, y, lz, BRICK);
            b.p(cx + 1, y, lz, BRICK);
        }
        for (int x = cx - 1; x <= cx + 1; x++) {
            b.p(x, 3, lz, BRICK);
            b.p(x, 3, lz - 1, c(BSTAIR, b.s.f(S), 1));
        }
        b.p(cx - 1, 4, lz, c(BSTAIR, b.s.f(E), 0));
        b.p(cx + 1, 4, lz, c(BSTAIR, b.s.f(W), 0));
        b.s.chimney(cx, lz, 3);
    }

    /**
     * The armoury (20 x 11, its front west to the yard): racks of weapons and spears, armour stands, the shield wall over the
     * arms chests, a grindstone; behind a partition the smith's corner open to the yard (forge, bellows, anvil, quench tub,
     * grindstone, tool racks); the stair up to the quartermaster's store under the jettied storey.
     */
    private static void armoury(Build b) {
        int w = b.w, d = 11;
        front(b, new int[] {2, 10, 14, 18}, new int[] {}, new int[] {4, 8, 12});
        for (int x : new int[] {2, 10, 14, 18}) { // arrow slits, not casements: the arms are kept behind them
            b.p(x, 2, 0, c(LOOP, b.s.f(N), 1));
            b.p(x, 3, 0, c(LOOP, b.s.f(N), 3));
        }
        for (int[] dd : new int[][] {{6, 0}, {7, 1}}) {
            b.p(dd[0], 1, 0, c(DOOR, b.s.f(N), 0, dd[1]));
            b.p(dd[0], 2, 0, c(DOOR, b.s.f(N), 1, dd[1]));
            b.p(dd[0], 3, 0, COPING);
            b.p(dd[0], 0, 0, COPING);
        }
        for (int x = 15; x <= 17; x++) { // the smith's corner open to the yard under a dressed lintel
            for (int y = 1; y <= 3; y++) b.p(x, y, 0, AIR);
            b.p(x, 4, 0, COPING);
            b.p(x, 0, 0, c(FLAG, 1));
        }
        plainBack(b, d);
        upper(b, -1, d, false);
        b.partZ(13, 1, 9, 1, 4, 5);
        b.flight(1, 1, 9, 1, 4, 0);
        b.p(3, 5, 9, AIR);
        b.p(4, 5, 9, AIR);
        // the armoury
        for (int x = 6; x <= 8; x++) b.tall("melee_weapon_rack", x, 1, 9, N, LEANS);
        for (int x = 10; x <= 12; x++) {
            b.one("melee_arms_chest", x, 1, 9, N);
            b.fp("melee_shield_wall", x, 2, 9, N, x - 10, LEANS);
        }
        for (int x : new int[] {3, 4, 8, 9, 12}) b.tall("melee_armour_stand", x, 1, 1, S, STANDS);
        b.one("armour", 11, 1, 1, S);
        b.tall("melee_spear_rack", 4, 1, 5, S, STANDS);
        b.tall("melee_spear_rack", 5, 1, 5, S, STANDS);
        b.one("melee_grindstone", 8, 1, 5, E);
        b.tall("weapon_rack", 12, 1, 4, W, LEANS);
        b.tall("weapon_rack", 12, 1, 6, W, LEANS);
        for (int[] l : new int[][] {{2, 2}, {3, 6}, {7, 2}, {7, 8}, {11, 5}}) b.hung(l[0], 4, l[1]);
        // the smith's corner
        for (int x = 14; x <= 18; x++) for (int z = 1; z <= d - 2; z++) b.p(x, 0, z, x == 16 || z == 7 && x < 16 ? c(FLAG, 1) : TROD);
        b.tall("craft_forge", 16, 1, 9, N, STANDS);
        hearth(b, 16, 9);
        b.one("craft_bellows", 14, 1, 9, E);
        b.one("craft_coal_bin", 18, 1, 9, N);
        b.one("craft_anvil", 16, 1, 6, E);
        b.one("craft_quench_tub", 15, 1, 6, N);
        b.one("craft_grindstone", 18, 1, 5, W);
        b.fp("craft_bar_rack", 18, 1, 8, W, 0, LEANS);
        b.fp("craft_tool_rack", 14, 2, 2, E, 0, LEANS);
        b.fp("craft_tool_rack", 14, 2, 3, E, 0, LEANS);
        b.hung(16, 4, 3);
        b.hung(17, 4, 7);
        // the quartermaster's store upstairs
        int y = 1 + G + 1;
        b.run("order_rail", 1, y, 8, 4, true, S, STANDS);
        b.one("melee_quartermaster_desk", 7, y, 5, N);
        for (int x = 7; x <= 18; x++) {
            if (x == 16) continue; // the forge's stack
            b.one(x % 3 == 0 ? "crate" : x % 3 == 1 ? "sacks" : "keg", x, y, 9, N);
            if (x % 3 == 0) b.one("crate", x, y + 1, 9, N);
        }
        for (int x = 10; x <= 14; x++) b.one(x % 2 == 0 ? "melee_arms_chest" : "barracks_footlocker", x, y, 4, N);
        for (int x = 10; x <= 14; x += 2) b.one("crate", x, y, 5, S);
        b.tall("melee_spear_rack", 17, y, 4, W, STANDS);
        b.tall("melee_armour_stand", 17, y, 2, W, STANDS);
        b.one("street_barrels", 1, y, 1, E);
        b.one("street_crates", 2, y, 1, S);
        for (int x = 3; x <= w - 2; x += 5) {
            b.hung(x, y + 2, 2);
            b.hung(x, y + 2, 7);
        }
    }

    /**
     * The headquarters (16 x 12, its gable north to the yard): the hall with the clerk's desk, the roster and the stair; the
     * captain's office (the map table, the great map of the city on the wall, his desk, the chest, the fireplace, racks);
     * upstairs his quarters (bed, wardrobe, washstand, his armour on its stand, a desk, a table).
     */
    private static void headquarters(Build b) {
        int w = b.w, d = 12;
        front(b, new int[] {10, 13}, new int[] {3}, new int[] {4, 8, 12});
        plainBack(b, d);
        b.s.wallX(-1, 0, w - 1, 1 + G, STOREY, new int[] {2, 1, 2, 1, 2}, true, N);
        b.partZ(6, 1, d - 2, 1, 4, 3);
        b.flight(1, 1, d - 2, 1, 4, 0);
        b.p(3, 5, d - 2, AIR);
        b.p(4, 5, d - 2, AIR);
        b.sconce(2, 3, -1, N);
        b.sconce(5, 3, -1, N);
        // the hall
        b.one("desk", 4, 1, 6, W);
        b.fp("barracks_roster", 1, 2, 5, E, 0, LEANS);
        b.run("street_bench", 5, 1, 7, 2, false, W, STANDS);
        b.tall("weapon_rack", 5, 1, 1, S, LEANS);
        b.hung(3, 4, 3);
        b.hung(3, 4, 7);
        // the captain's office
        b.run("map_table", 10, 1, 5, 2, true, N, STANDS);
        for (int i = 0; i < 4; i++) b.fp("library_wall_map", 10 + i / 2, 2 + i % 2, d - 2, N, i, LEANS);
        b.one("desk", 12, 1, 8, N);
        b.one("chair", 12, 1, 7, S);
        b.fireplace(14, 5, W, true);
        b.one("library_chest", 8, 1, d - 2, N);
        b.tall("weapon_rack", 8, 1, 1, S, LEANS);
        b.one("armour", 7, 1, 9, E);
        b.fp("barracks_kit_pegs", 7, 2, d - 2, N, 0, LEANS);
        for (int[] l : new int[][] {{9, 3}, {13, 2}, {9, 8}, {13, 9}}) b.hung(l[0], 4, l[1]);
        // his quarters
        int y = 1 + G + 1;
        b.run("order_rail", 1, y, d - 3, 4, true, S, STANDS);
        b.fp("bed", 13, y, d - 2, S, 1, STANDS);
        b.fp("bed", 13, y, d - 3, S, 0, STANDS);
        b.one("coffer", 13, y, d - 4, W);
        b.tall("wardrobe", 14, y, 5, W, LEANS);
        b.fp("washstand", 14, y, 2, W, 0, STANDS);
        b.tall("melee_armour_stand", 1, y, 1, E, STANDS);
        b.one("barracks_footlocker", 2, y, 0, S);
        b.one("desk", 8, y, d - 2, N);
        b.one("chair", 8, y, d - 3, S);
        b.one("side_table", 8, y, 4, N);
        b.one("chair", 7, y, 4, E);
        b.one("chair", 9, y, 4, W);
        for (int[] l : new int[][] {{4, 3}, {11, 3}, {4, 8}, {11, 8}}) b.hung(l[0], y + 2, l[1]);
    }

    // ------------------------------------------------------------------------------------------------ rooms, for the tests

    /** A room: its name, its plan box and the floor it stands on (y of the floor block). */
    record Room(String name, int x0, int z0, int x1, int z1, int y) {}

    private static Room room(Bldg h, String name, int lx0, int lz0, int lx1, int lz1, int y) {
        int[] a = h.at(lx0, lz0), c = h.at(lx1, lz1);
        return new Room(h.key() + " " + name, Math.min(a[0], c[0]), Math.min(a[1], c[1]), Math.max(a[0], c[0]), Math.max(a[1], c[1]), y);
    }

    static List<Room> rooms() {
        List<Room> l = new ArrayList<>();
        l.add(new Room("gate passage", GX0 + 1, PZ0, GX1 - 1, PZ1, 0));
        l.add(new Room("gate warden's room", GX0 + 1, GZ0 + 2, GX1 - 1, PZ0 - 2, 0));
        l.add(new Room("guard room", GX0 + 1, PZ1 + 2, GX1 - 1, GZ1 - 1, 0));
        l.add(new Room("gate room", GX0 + 1, GZ0 + 1, GX1 - 1, GZ1 - 1, 5));
        l.add(room(BARRACK, "sergeant's room", 1, 1, 7, 9, 0));
        l.add(room(BARRACK, "stair hall", 9, 1, 13, 8, 0));
        l.add(room(BARRACK, "first dormitory", 15, 1, 38, 9, 0));
        l.add(room(BARRACK, "second dormitory", 1, 0, 38, 9, 5));
        l.add(room(MESS, "kitchen", 1, 1, 7, 9, 0));
        l.add(room(MESS, "hall", 9, 1, 28, 9, 0));
        l.add(room(ARMOURY, "armoury", 1, 1, 12, 9, 0));
        l.add(room(ARMOURY, "smith's corner", 14, 1, 18, 9, 0));
        l.add(room(ARMOURY, "store", 1, 0, 18, 9, 5));
        l.add(room(HQ, "hall", 1, 1, 5, 9, 0));
        l.add(room(HQ, "captain's office", 7, 1, 14, 10, 0));
        l.add(room(HQ, "captain's quarters", 1, 0, 14, 10, 5));
        for (int k = 0; k < 5; k++) l.add(room(STABLES, "stall " + k, 1 + 4 * k, 1, 3 + 4 * k, 4, 0));
        l.add(room(STABLES, "tack room", 21, 1, 23, 4, 0));
        return l;
    }
}
