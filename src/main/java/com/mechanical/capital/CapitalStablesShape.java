package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.capital.CapitalBarracksShape.Bldg;
import com.mechanical.capital.CapitalInnShape.Build;

/**
 * The city stables as pure geometry (docs/capital-plan.md, "Stables: bygget"): every block as a plan position, a height
 * over the plot's ground block and a material code of {@link CapitalCraftsShape}'s. No game types, so it is run and checked
 * outside the game; {@link CapitalStables} turns the codes into blocks, {@link CapitalStablesGrounds} lays the court, the
 * yards, the paddock and the horse market and what stands in them.
 * <p>
 * The plan's square at (-515, 181): a cobbled stable court closed on the street by the gate tower (the carriage arch, the
 * stablemaster's office and the saddler's room either side of it, his lodging upstairs, a timber cupola on the hipped roof
 * with a clock on each face and the stable bell in its open lantern); on the north the long stable range in the city's kit
 * (stone below, a framed storey over it: standing stalls and two loose boxes along an aisle, the feed room and its stair,
 * upstairs the grooms' quarters and the hayloft with its hoist hood, ridge vents); on the south the low coach range (the
 * coach house's three arches, the tack room, the farrier's forge open to the court and to the shoeing yard).
 */
final class CapitalStablesShape {
    /** The stables' furniture beyond the kit sets before them (numbered on after them, see {@link CapitalCraftsShape#MORE}). */
    static final String[] F_SET = {"stables_box_door", "stables_manger", "stables_saddle_horse", "stables_harness_pegs", "stables_shoeing_stocks", "stables_horseshoe_board",
            "stables_clock", "stables_manure", "stables_carriage", "stables_grooming", "stables_rug_rail", "stall", "rail_corner", "dovecote", "market_bell",
            "arena_booth_roof", "arena_booth_post"};

    /** The plot: the plan's square and its verge to the street on the east. */
    static final int X0 = -542, X1 = -486, Z0 = 150, Z1 = 193;
    /** The gate tower's walls, the carriage passage through it (z). */
    static final int TX0 = -498, TX1 = -487, TZ0 = 159, TZ1 = 170, PZ0 = 163, PZ1 = 166;
    /** The cupola on the tower's roof (its 4 x 4 box). */
    static final int CX0 = -494, CX1 = -491, CZ0 = 163, CZ1 = 166;

    /** The stable range (front to the court, south) and the coach range (front to the court, north). */
    static final Bldg NORTH = new Bldg("north", new House("stable range", 0, 36, false, 1, false, 2, RED, 1, true, 0, false, false, 81), -501, 160, 2, 9);
    static final Bldg SOUTH = new Bldg("south", new House("coach range", 0, 28, false, 0, false, 2, RED, 0, true, 0, false, false, 82), -528, 172, 0, 8);

    /** The stable range's stalls: the first's west column (local x), how many, the first loose box. */
    static final int ST0 = 8, STALLS = 7, LOOSE = 5;
    /** The stable range's loft door (local x) under its hoist hood; the dormers' first columns. */
    static final int LOFT = 22;
    static final int[] DORMERS = {8, LOFT - 1, 29};

    private CapitalStablesShape() {}

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        for (Bldg b : List.of(NORTH, SOUTH)) {
            int[] bx = b.box();
            l.add(new Piece("stables " + b.key() + " range", Math.max(X0, bx[0]), Math.max(Z0, bx[1]), Math.min(X1, bx[2]), Math.min(Z1, bx[3]), s -> {
                s.lit = 4;
                s.house(b.house(), b.ox(), b.oz(), b.rot(), b.d(), x -> {
                    if (b == NORTH) north(new Build(x, b.inn()));
                    else south(new Build(x, b.inn()));
                });
            }));
        }
        l.add(new Piece("stables gate tower", TX0 - 1, TZ0 - 1, TX1 + 1, TZ1 + 1, CapitalStablesShape::tower));
        return l;
    }

    // ------------------------------------------------------------------------------------------------ the stable range

    /** A wall dormer of the kit's look on the front slope from local x0 (three wide); with the hoist under its gable over the loft door. */
    private static void dormer(Build b, int x0, boolean hoist) {
        CapitalCraftsShape s = b.s;
        int e = s.eaves();
        for (int x = x0; x <= x0 + 2; x++) for (int z = -1; z <= 1; z++) for (int y = e; y <= e + 3; y++) s.p(x, y, z, AIR);
        for (int y = e; y <= e + 1; y++) {
            s.p(x0, y, 0, s.beam(0));
            s.p(x0 + 2, y, 0, s.beam(0));
            s.p(x0 + 1, y, 0, s.casement(N, x0, y == e + 1));
            int cheek = s.timber(b.tint, 0, 1, y == e ? 3 : 2, 2);
            s.p(x0, y, 1, cheek);
            s.p(x0 + 2, y, 1, cheek);
        }
        for (int z = -1; z <= 1; z++) {
            s.p(x0, e + 2, z, c(TSTAIR, RED, s.f(E), 0));
            s.p(x0 + 1, e + 2, z, c(TILE, RED));
            s.p(x0 + 2, e + 2, z, c(TSTAIR, RED, s.f(W), 0));
            s.p(x0 + 1, e + 3, z, c(TSLAB, RED, 0));
        }
        for (int x = x0; x <= x0 + 2; x++) s.p(x, e + 3, 1, c(TILE, RED)); // under the main slope behind the little gable: no gap into the roof space
        if (hoist) {
            s.fp("hoist", x0 + 1, e, -1, N, 0, LEANS);
            s.fp("hoist", x0 + 1, e + 1, -1, N, 1, FREE);
        }
    }

    /** A louvred vent on the ridge (two cells along it from local x), capped with a slab. */
    private static void vent(Build b, int x, int ridge) {
        for (int xx = x; xx <= x + 1; xx++)
            for (int z = 3; z <= 4; z++) {
                b.p(xx, ridge, z, CapitalEastMarketShape.LOUVRE);
                b.p(xx, ridge + 1, z, c(TSLAB, RED, 0));
            }
    }

    /**
     * The stable range from inside: the feed room at the east end with its corn bins and the stair; the aisle along the
     * court wall, flagged, with its gutter; standing stalls on cobbles, each with its manger and hay rack, straw and a
     * lantern, the partitions' posts to the aisle; two loose boxes at the west end behind their fronts and half doors.
     * Upstairs the grooms' quarters (cots, the hearth and its chimney, the table) and the hayloft (bales, the loose heap,
     * the loft door under the hoist). Doors, hoods and lanterns on the court front; dormers and ridge vents on the roof.
     */
    private static void north(Build b) {
        CapitalCraftsShape s = b.s;
        int w = s.width(), top = 1 + G; // the upper floor
        for (int x = 1; x <= w - 2; x++)
            for (int z = 1; z <= 7; z++) {
                if (x <= 6) continue; // the feed room keeps the kit's boards
                b.p(x, 0, z, z <= 2 ? c(FLAG, (x + z) % 4 == 0 ? 2 : 1) : z == 3 ? c(COBBLE, 0) : c(COBBLE, 1));
            }
        // the court front: the feed room's door, the double door into the aisle, a door by the loose boxes; hoods, lanterns
        b.outerDoor(4, 0, N, true);
        b.outerDoor(28, 0, N, true);
        for (int x = 16; x <= 17; x++) {
            b.p(x, 1, 0, c(DOOR, s.f(N), 0, x - 16));
            b.p(x, 2, 0, c(DOOR, s.f(N), 1, x - 16));
            b.p(x, 3, 0, COPING);
            b.p(x, 0, 0, COPING);
        }
        for (int x = 15; x <= 18; x++) b.p(x, 4, -1, c(CSTAIR, s.f(S), 1));
        for (int x : new int[] {3, 5, 15, 19, 27, 29}) b.sconce(x, 3, -1, N);
        // the feed room: its partition, the stair up, corn bins, sacks, a bale, the chaff cutter
        b.partZ(7, 1, 7, 1, 4, 2);
        b.flight(2, 1, 7, 1, 4, 0);
        b.p(4, top, 7, AIR);
        b.p(5, top, 7, AIR);
        b.one("coffer", 1, 1, 1, E);
        b.one("coffer", 1, 1, 2, E);
        b.one("sacks", 1, 1, 4, E);
        b.one("sacks", 6, 1, 5, W);
        b.one("hay", 6, 1, 7, N);
        b.one("craft_workbench", 3, 1, 1, S);
        b.one("crate", 6, 1, 1, W);
        b.hung(3, 4, 3);
        b.hung(5, 4, 5);
        // the stalls
        for (int k = 0; k < STALLS; k++) {
            int a = ST0 + 4 * k;
            boolean loose = k >= LOOSE;
            if (k < STALLS - 1) for (int z = 4; z <= 7; z++) b.fp("stall", a + 3, 1, z, N, z == 4 ? 1 : 0, STANDS); // its post to the aisle
            b.fp("stables_manger", a + 1, 1, 7, N, 0, LEANS);
            b.fp("hay_rack", a + 1, 2, 7, N, 0, LEANS);
            b.fp("prison_straw", a + (k & 1) * 2, 1, 5, N, k % 3, FREE);
            b.fp("prison_straw", a + 2, 1, 7, N, (k + 1) % 3, FREE);
            b.hung(a + 1, 4, 5);
            if (loose) { // a front of boards and bars across the box, the half door in it
                int x1 = k == STALLS - 1 ? w - 2 : a + 2;
                for (int x = a; x <= x1; x++) b.fp(x == a + 1 ? "stables_box_door" : "stall", x, 1, 4, E, 0, STANDS);
                b.one("stables_grooming", a + 2, 1, 6, W);
            }
        }
        // the aisle: lanterns, saddle racks and rugs on the front wall, the barrow, a heap with its fork
        for (int x = 9; x < w - 1; x += 6) b.hung(x, 4, 2);
        b.fp("saddle_rack", 12, 2, 1, S, 0, LEANS);
        b.fp("saddle_rack", 20, 2, 1, S, 0, LEANS);
        b.fp("stables_rug_rail", 24, 2, 1, S, 0, LEANS);
        b.fp("stables_rug_rail", 32, 2, 1, S, 1, LEANS);
        b.one("wheelbarrow", 25, 1, 1, E);
        b.one("hay", 34, 1, 1, W);
        b.fp("barracks_kit_pegs", 8, 2, 1, S, 0, LEANS);
        // upstairs: the grooms' quarters east of the partition, the hayloft west
        int y = top + 1;
        b.partZ(13, 1, 7, y, y + 2, 2);
        b.run("rail", 3, y, 6, 3, true, S, STANDS);
        CapitalPrisonShape.fireplace(s, s.wx(1, 4), y, s.wz(1, 4), s.f(E));
        s.chimney(0, 4, y + 4);
        for (int x : new int[] {8, 10, 12}) {
            b.fp("cot", x, y, 6, S, 0, STANDS);
            b.fp("cot", x, y, 7, S, 1, STANDS);
            b.one("barracks_footlocker", x, y, 5, N);
        }
        b.run("table", 6, y, 2, 2, true, N, STANDS);
        b.one("stool", 5, y, 2, E);
        b.one("stool", 8, y, 2, W);
        b.fp("tableware", 6, y + 1, 2, N, 1, STANDS);
        b.one("washstand", 12, y, 1, W);
        b.fp("barracks_kit_pegs", 9, y + 1, 1, S, 0, LEANS);
        b.fp("barracks_kit_pegs", 11, y + 1, 1, S, 1, LEANS);
        for (int x = 8; x <= 10; x++) b.fp("rug", x, y, 4, N, x == 8 ? 1 : x == 10 ? 3 : 2, FREE);
        b.hung(3, y + 2, 3);
        b.hung(8, y + 2, 4);
        b.hung(11, y + 2, 2);
        // the hayloft: bales along the back, a loose heap by the loft door, straw; the loft door to the court
        for (int x = 15; x <= w - 2; x++) {
            if (x >= LOFT - 2 && x <= LOFT + 2) continue;
            b.one("hay", x, y, 7, N);
            if ((x & 1) == 0) b.one("hay", x, y, 6, N);
        }
        b.one("hay", LOFT, y, 3, N);
        b.one("hay", LOFT + 1, y, 4, N);
        b.fp("prison_straw", LOFT - 1, y, 2, N, 0, FREE);
        b.fp("prison_straw", 30, y, 3, N, 2, FREE);
        b.p(LOFT, y, 0, AIR);
        b.p(LOFT, y + 1, 0, AIR);
        b.p(LOFT, y + 2, 0, s.beam(1));
        for (int x : new int[] {17, 25, 32}) b.hung(x, y + 2, 3);
        // the roof: the dormers (the middle one the hoist's hood), two louvred vents on the ridge
        for (int x0 : DORMERS) dormer(b, x0, x0 == LOFT - 1);
        int ridge = s.stairY(3) + 1;
        vent(b, 15, ridge);
        vent(b, 30, ridge);
    }

    // ------------------------------------------------------------------------------------------------ the coach range

    /** The forge's hearth round it at local (cx, lz): brick cheeks, the hood over them corbelled out a cell (the barracks' way). */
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
    }

    /**
     * The coach range from inside: the coach house behind three arches (two coaches and the cart, harness and rugs on its
     * walls); the tack room (saddles on their racks round the walls, saddle horses, harness on pegs, the rug rail, the
     * brazier); the farrier's forge open to the court (the hearth and its chimney, bellows, coal, the anvil and the tub, the
     * board of shoes, tools, the grindstone) with its door to the shoeing yard in the gable.
     */
    private static void south(Build b) {
        CapitalCraftsShape s = b.s;
        for (int x = 1; x <= 27; x++)
            for (int z = 1; z <= 6; z++)
                b.p(x, 0, z, x <= 11 ? c(FLAG, (x * 3 + z) % 5 == 0 ? 2 : 1) : x <= 19 ? c(PLANK, 1) : x == 24 || z >= 5 ? c(FLAG, 1) : TROD);
        // the coach house's three arches: segmental heads on dressed shoulders, a keystone, flags worn at the threshold
        for (int a : new int[] {1, 5, 9}) {
            for (int x = a; x <= a + 2; x++) {
                for (int y = 1; y <= 2; y++) b.p(x, y, 0, AIR);
                b.p(x, 0, 0, c(FLAG, 2));
            }
            b.p(a, 3, 0, c(CSTAIR, s.f(W), 1));
            b.p(a + 1, 3, 0, AIR);
            b.p(a + 2, 3, 0, c(CSTAIR, s.f(E), 1));
            b.p(a + 1, 4, 0, COPING);
        }
        b.partZ(12, 1, 6, 1, 4, 3);
        b.partZ(20, 1, 6, 1, 4);
        // the coach house
        for (int x : new int[] {2, 6}) {
            b.fp("stables_carriage", x, 1, 4, N, 0, STANDS);
            b.fp("stables_carriage", x, 1, 3, N, 1, STANDS);
        }
        b.fp("market_cart", 10, 1, 3, N, 0, STANDS);
        b.fp("market_cart", 10, 1, 4, N, 1, STANDS);
        b.fp("stables_harness_pegs", 4, 2, 6, N, 0, LEANS);
        b.fp("stables_harness_pegs", 8, 2, 6, N, 2, LEANS);
        b.fp("stables_rug_rail", 1, 2, 2, E, 1, LEANS);
        b.fp("stables_rug_rail", 11, 2, 5, W, 0, LEANS);
        b.one("crate", 11, 1, 6, W);
        for (int[] q : new int[][] {{3, 2}, {7, 5}, {10, 2}, {2, 5}}) b.hung(q[0], 4, q[1]);
        // the tack room
        b.outerDoor(16, 0, N, true);
        b.sconce(15, 3, -1, N);
        b.sconce(17, 3, -1, N);
        for (int x = 13; x <= 19; x++) b.fp("saddle_rack", x, 2, 6, N, 0, LEANS);
        b.one("stables_saddle_horse", 15, 1, 3, E);
        b.fp("stables_saddle_horse", 17, 1, 3, E, 1, STANDS);
        for (int z = 2; z <= 4; z++) b.fp("stables_harness_pegs", 13, 2, z, E, z - 2, LEANS);
        b.fp("stables_rug_rail", 19, 2, 2, W, 0, LEANS);
        b.fp("stables_rug_rail", 19, 2, 3, W, 1, LEANS);
        b.one("coffer", 19, 1, 5, W);
        b.one("melee_brazier", 16, 1, 5, N);
        b.one("stables_grooming", 13, 1, 5, E);
        b.one("stool", 18, 1, 4, W);
        b.hung(14, 4, 3);
        b.hung(18, 4, 4);
        // the forge: open to the court under a bressummer, its gable door to the shoeing yard
        for (int x = 22; x <= 25; x++) {
            for (int y = 1; y <= 3; y++) b.p(x, y, 0, AIR);
            b.p(x, 4, 0, s.beam(1));
            b.p(x, 0, 0, c(FLAG, 2));
        }
        b.outerDoor(28, 3, E, true);
        b.tall("craft_forge", 24, 1, 6, N, STANDS);
        hearth(b, 24, 6);
        s.chimney(24, 6, 3);
        b.one("craft_bellows", 22, 1, 6, E);
        b.one("craft_coal_bin", 26, 1, 6, N);
        b.one("craft_anvil", 24, 1, 3, E);
        b.one("craft_quench_tub", 23, 1, 3, N);
        b.fp("stables_horseshoe_board", 21, 2, 2, E, 0, LEANS);
        b.fp("craft_tool_rack", 21, 2, 4, E, 0, LEANS);
        b.one("craft_grindstone", 27, 1, 1, W);
        b.fp("craft_bar_rack", 27, 1, 5, W, 0, LEANS);
        b.hung(22, 4, 2);
        b.hung(26, 4, 3);
        // a vent on the coach house's ridge
        vent(b, 5, s.stairY(3) + 1);
    }

    // ------------------------------------------------------------------------------------------------ the gate tower

    /** Masonry: mossy at the foot, weathered above. */
    private static int stone(int y) {
        return c(ASHLAR, y <= 1 ? 1 : 0);
    }

    private static void fill(CapitalCraftsShape s, int x0, int y0, int z0, int x1, int y1, int z1, int code) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) s.put(x, y, z, code);
    }

    /**
     * The gate tower on the street: ashlar twelve high, quoined, a string course at the upper floor, a corbel table under a
     * stone cornice, a hipped roof of umber tiles; the carriage passage through it under round shoulders, piers either side
     * of each arch, the city's arms over the street arch, lanterns in the mouths; the stablemaster's office and the stair
     * north of the passage, the saddler's room south; the stablemaster's lodging upstairs with its hearth and the stack up
     * the court wall. On the roof the cupola: dressed stone with beam corners, a clock on each face, a cornice, the open
     * lantern with the stable bell, a little cap of tiles.
     */
    private static void tower(CapitalCraftsShape s) {
        for (int x = TX0; x <= TX1; x++)
            for (int z = TZ0; z <= TZ1; z++) {
                boolean edge = x == TX0 || x == TX1 || z == TZ0 || z == TZ1, corner = (x == TX0 || x == TX1) && (z == TZ0 || z == TZ1);
                boolean passage = z >= PZ0 && z <= PZ1, face = x == TX0 || x == TX1;
                s.put(x, 0, z, passage ? c(FLAG, 2) : edge ? COPING : c(PLANK, 1));
                for (int y = 1; y <= 12; y++) {
                    int code;
                    if (passage && y <= 5) code = face && y == 5 && (z == PZ0 || z == PZ1) ? c(CSTAIR, z == PZ0 ? N : S, 1) : AIR;
                    else if (edge) code = y == 6 || y == 12 || corner && y % 2 == 1 ? COPING : stone(y);
                    else if (y == 6 || y == 11) code = c(PLANK, 1);
                    else if ((z == PZ0 - 1 || z == PZ1 + 1) && y <= 5) code = stone(y);
                    else code = AIR;
                    s.put(x, y, z, code);
                }
            }
        // the doors off the passage into the office and the saddler's room
        for (int[] d : new int[][] {{PZ0 - 1, N}, {PZ1 + 1, S}}) {
            s.put(-490, 1, d[0], c(DOOR, d[1], 0, 0));
            s.put(-490, 2, d[0], c(DOOR, d[1], 1, 0));
            s.put(-490, 3, d[0], COPING);
        }
        // the stair up the office's north wall, rising east; stone under each step; the hole over its head
        for (int i = 0; i < 5; i++) {
            s.put(-496 + i, 1 + i, TZ0 + 1, c(WSTAIR, E, 0, 1));
            for (int y = 1; y < 1 + i; y++) s.put(-496 + i, y, TZ0 + 1, stone(2));
        }
        s.put(-493, 6, TZ0 + 1, AIR);
        s.put(-492, 6, TZ0 + 1, AIR);
        CapitalPrisonShape.run(s, "rail", -494, 7, TZ0 + 2, 3, true, S, STANDS);
        // windows: casements two high upstairs on every face, one in each ground-floor room to the street and the court
        for (int z : new int[] {161, 168}) {
            for (int[] f : new int[][] {{TX0, W}, {TX1, E}}) {
                s.put(f[0], 8, z, c(CASE, f[1], 0, 1));
                s.put(f[0], 9, z, c(CASE, f[1], 1, 1));
                s.put(f[0], 2, z == 161 ? 161 : 169, c(CASE, f[1], 0, 1));
                s.put(f[0], 3, z == 161 ? 161 : 169, c(CASE, f[1], 1, 1));
            }
        }
        for (int x : new int[] {-495, -490})
            for (int[] f : new int[][] {{TZ0, N}, {TZ1, S}}) {
                s.put(x, 8, f[0], c(CASE, f[1], 0, 1));
                s.put(x, 9, f[0], c(CASE, f[1], 1, 1));
            }
        // the piers either side of each arch, sloped caps; the arms over the street arch; lanterns in the mouths and the passage
        for (int[] f : new int[][] {{TX1 + 1, E}, {TX0 - 1, W}})
            for (int z : new int[] {PZ0 - 1, PZ1 + 1}) {
                for (int y = 1; y <= 7; y++) s.put(f[0], y, z, y == 6 ? COPING : stone(y));
                s.put(f[0], 8, z, c(CSTAIR, f[1] ^ 2, 0));
            }
        s.set("shield", TX1 + 1, 7, 164, E, 0, LEANS);
        s.set("shield", TX1 + 1, 7, 165, E, 0, LEANS);
        s.set("shield", TX0 - 1, 7, 164, W, 0, LEANS);
        for (int x : new int[] {TX0, TX1}) {
            s.set("market_wall_lantern", x, 3, PZ0, S, 0, LEANS);
            s.set("market_wall_lantern", x, 3, PZ1, N, 0, LEANS);
        }
        s.set("market_lantern", -492, 5, 164, N, 1, HUNG);
        s.set("market_lantern", -493, 5, 165, N, 1, HUNG);
        // the corbel table and the cornice a cell out all round, the roof
        for (int x = TX0 - 1; x <= TX1 + 1; x++)
            for (int z = TZ0 - 1; z <= TZ1 + 1; z++) {
                boolean rim = x == TX0 - 1 || x == TX1 + 1 || z == TZ0 - 1 || z == TZ1 + 1, corner = (x == TX0 - 1 || x == TX1 + 1) && (z == TZ0 - 1 || z == TZ1 + 1);
                if (!rim) continue;
                s.put(x, 12, z, corner ? COPING : c(CORBEL, x == TX0 - 1 ? W : x == TX1 + 1 ? E : z == TZ0 - 1 ? N : S));
                s.put(x, 13, z, COPING);
            }
        CapitalBarracksShape.hip(s, TX0, TZ0, TX1, TZ1, 13, UMBER);
        // the stablemaster's hearth on the court wall upstairs, its stack up the wall and through the eaves
        CapitalPrisonShape.fireplace(s, TX0 + 1, 7, 164, E);
        for (int y = 11; y <= 19; y++) s.put(TX0, y, 164, BRICK);
        s.put(TX0, 20, 164, POT);
        // the cupola: walls of dressed stone between beam corners, a clock on each face, the cornice; the open lantern over
        // it with the bell; a cap of tiles
        fill(s, CX0, 17, CZ0, CX1, 26, CZ1, AIR);
        for (int x = CX0; x <= CX1; x++)
            for (int z = CZ0; z <= CZ1; z++) {
                boolean edge = x == CX0 || x == CX1 || z == CZ0 || z == CZ1, corner = (x == CX0 || x == CX1) && (z == CZ0 || z == CZ1);
                for (int y = 17; y <= 19; y++) if (edge) s.put(x, y, z, corner ? c(BEAM, 0) : COPING);
                s.put(x, 20, z, COPING);
                if (corner) for (int y = 21; y <= 22; y++) s.put(x, y, z, c(BEAM, 0));
            }
        for (int x = CX0 - 1; x <= CX1 + 1; x++)
            for (int z = CZ0 - 1; z <= CZ1 + 1; z++)
                if ((x == CX0 - 1 || x == CX1 + 1) != (z == CZ0 - 1 || z == CZ1 + 1)) s.put(x, 20, z, c(CSLAB, 0, 0)); // the cornice's drip, corners left out
        clock(s, CX0 - 1, CZ0 + 1, W);
        clock(s, CX1 + 1, CZ1 - 1, E);
        clock(s, CX1 - 1, CZ0 - 1, N);
        clock(s, CX0 + 1, CZ1 + 1, S);
        CapitalBarracksShape.hip(s, CX0, CZ0, CX1, CZ1, 23, UMBER);
        s.set("market_bell", -493, 22, 164, N, 0, HUNG);
        s.set("market_lantern", -492, 22, 165, N, 1, HUNG);
        // the office: the desk and chair, the ledger shelf, the horse register on the wall; a bench; lanterns
        s.set("desk", -488, 1, 160, W, 0, STANDS);
        s.set("chair", -489, 1, 160, E, 0, STANDS);
        s.set("craft_key_board", -488, 2, 161, W, 0, LEANS);
        s.set("market_shelf", -497, 1, 161, E, 0, STANDS);
        s.set("market_lantern", -490, 5, 161, N, 1, HUNG);
        s.set("market_lantern", -495, 5, 161, N, 1, HUNG);
        // the saddler's room: his bench, a saddle horse with the work on it, harness on pegs, a rug rail; lanterns
        s.set("craft_cobbler_bench", -495, 1, 169, N, 0, STANDS);
        s.set("stables_saddle_horse", -493, 1, 168, N, 0, STANDS);
        s.set("stables_harness_pegs", -497, 2, 168, E, 1, LEANS);
        s.set("stables_harness_pegs", -497, 2, 169, E, 2, LEANS);
        s.set("stables_rug_rail", -488, 2, 169, W, 0, LEANS);
        s.set("stool", -496, 1, 168, E, 0, STANDS);
        s.set("market_lantern", -491, 5, 168, N, 1, HUNG);
        s.set("market_lantern", -495, 5, 168, N, 1, HUNG);
        // the lodging upstairs: the bed, a coffer, the table by the street window, a wardrobe, the rug, lanterns
        int y = 7;
        CapitalPrisonShape.pair(s, "bed", -490, y, 168, S);
        s.set("coffer", -490, y, 167, N, 0, STANDS);
        CapitalPrisonShape.run(s, "table", -489, y, 163, 2, false, W, STANDS);
        s.set("chair", -490, y, 163, E, 0, STANDS);
        s.set("chair", -490, y, 164, E, 0, STANDS);
        s.set("tableware", -489, y + 1, 163, N, 2, STANDS);
        CapitalPrisonShape.stack(s, "wardrobe", -497, y, 169, E, 0, 1);
        CapitalPrisonShape.stack(s, "bookcase", -495, y, 169, N, 0, 1);
        for (int x = -495; x <= -493; x++) s.set("rug", x, y, 165, N, x == -495 ? 1 : x == -493 ? 3 : 2, FREE);
        s.set("stables_rug_rail", -488, y + 1, 160, W, 0, LEANS);
        for (int[] q : new int[][] {{-495, 162}, {-490, 161}, {-494, 167}, {-490, 166}}) s.set("market_lantern", q[0], 10, q[1], N, 1, HUNG);
    }

    /** A clock two by two on the cupola's face, its lower left cell (as the viewer sees it) at (x, 17, z), looking f. */
    private static void clock(CapitalCraftsShape s, int x, int z, int f) {
        int[] left = DIR[(f + 1) & 3]; // the viewer's left: they look the other way from the face
        for (int i = 0; i < 4; i++) { // 0 top left, 1 top right, 2 bottom left, 3 bottom right
            int col = i % 2;
            s.set("stables_clock", x - left[0] * col, i < 2 ? 18 : 17, z - left[1] * col, f, i, LEANS);
        }
    }

    // ------------------------------------------------------------------------------------------------ rooms, for the tests

    /** A room: its name, its plan box and the floor it stands on (y of the floor block). */
    record Room(String name, int x0, int z0, int x1, int z1, int y) {}

    private static Room local(Bldg b, String name, int lx0, int lz0, int lx1, int lz1, int y) {
        int[] p = b.at(lx0, lz0), q = b.at(lx1, lz1);
        return new Room(name, Math.min(p[0], q[0]), Math.min(p[1], q[1]), Math.max(p[0], q[0]), Math.max(p[1], q[1]), y);
    }

    static List<Room> rooms() {
        List<Room> l = new ArrayList<>();
        l.add(local(NORTH, "feed room", 1, 1, 6, 6, 0));
        l.add(local(NORTH, "aisle", ST0, 1, NORTH.w() - 2, 3, 0));
        for (int k = 0; k < STALLS; k++) {
            int a = ST0 + 4 * k;
            l.add(k >= LOOSE ? local(NORTH, "loose box " + k, a, 5, k == STALLS - 1 ? NORTH.w() - 2 : a + 2, 7, 0) : local(NORTH, "stall " + k, a, 4, a + 2, 7, 0));
        }
        l.add(local(NORTH, "grooms' quarters", 2, 1, 12, 5, 5));
        l.add(local(NORTH, "hayloft", 14, 1, NORTH.w() - 2, 5, 5));
        l.add(local(SOUTH, "coach house", 1, 1, 11, 6, 0));
        l.add(local(SOUTH, "tack room", 13, 1, 19, 6, 0));
        l.add(local(SOUTH, "forge", 21, 1, 27, 6, 0));
        l.add(new Room("carriage passage", TX0, PZ0, TX1, PZ1, 0));
        l.add(new Room("stablemaster's office", TX0 + 1, TZ0 + 1, TX1 - 1, TZ0 + 2, 0));
        l.add(new Room("saddler's room", TX0 + 1, TZ1 - 2, TX1 - 1, TZ1 - 1, 0));
        l.add(new Room("stablemaster's lodging", TX0 + 1, TZ0 + 1, TX1 - 1, TZ1 - 1, 6));
        return l;
    }
}
