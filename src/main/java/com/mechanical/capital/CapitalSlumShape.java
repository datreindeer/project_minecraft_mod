package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The slum's heart as pure geometry (docs/capital-plan.md, "Slum: bygget"): every block as a plan position, a height over
 * the plot's ground block and a material code of {@link CapitalCraftsShape}'s or this class's own. No game types, so it is
 * run and checked outside the game; {@link CapitalSlum} turns the codes into blocks, {@link CapitalSlumGrounds} lays the
 * lanes, the well court and the yards and sets what stands in them.
 * <p>
 * Two crooked rows of houses face each other across Rag Lane, cut by Gin Alley and two ginnels; behind the north row the
 * well court opens off the lane with the dosshouse across its back and the rat-catcher's on the alley; behind both rows the
 * back yards. Every house is one of the city's own timber-framed houses ({@link CapitalCraftsShape#house}), only poorer:
 * grimy and patched limewash, three and four storeys of tenement leaning out over the lane, boarded windows, odd tiles in
 * the roofs. Inside each tenement floor is a family's one room (a pallet bed on the boards, a crate for a table, the
 * hearth, a cradle, a few pots), a shared stair climbing the back; and among them the temple's soup kitchen with its great
 * pot and benches, the dosshouse's rows of straw pallets, the gin shop, the pawnbroker's, the hedge-school chapel and the
 * rat-catcher's.
 */
final class CapitalSlumShape {
    /** The slum's furniture beyond the kit sets before it (numbered on after them, see {@link CapitalCraftsShape#MORE}). */
    static final String[] F_SET = {"slum_laundry_line", "slum_crate_table", "slum_cradle", "slum_curtain", "slum_soup_cauldron", "slum_rag_pile", "slum_pawn_shelf",
            "slum_pawn_display", "slum_shop_sign", "slum_chicken_coop", "slum_prop_beam", "slum_pallet", "slum_hearth", "slum_candle", "slum_wash_tub", "slum_hurdle",
            "slum_pig", "slum_rat_cage", "slum_shrine", "cathedral_alms_box", "cathedral_bench", "cathedral_votive_rack", "library_slate_board", "brazier", "cauldron",
            "market_tavern_counter"};

    // own materials, numbered on after the noble quarter's (60..80)
    static final int SBOARD = 81, TMUD = 82, WETMUD = 83, WATTLE = 84, FARM = 85, CROP = 86;
    static final int GRASS = CapitalBarracksShape.GRASS;
    /** The slum's limewashes: the city's white, ochre, rose and sage, and its own grimy grey and patched yellow. */
    static final int GRIMY = 4, PATCHED = 5;

    /** The plot's box. */
    static final int X0 = 96, X1 = 156, Z0 = 394, Z1 = 448;
    /** Rag Lane between the rows (z), Gin Alley north and south of it (x), the ginnels, the well court. */
    static final int LZ0 = 418, LZ1 = 422, AX0 = 118, AX1 = 120, SAX0 = 120, SAX1 = 122, GX0 = 147, GX1 = 148, SGX0 = 138, SGX1 = 140;
    static final int CX0 = 128, CX1 = 137, CZ0 = 405, CZ1 = 417;

    /** What a house is for. */
    enum Use { TENEMENT, GIN, PAWN, SOUP, DOSS, RAT, CHAPEL }

    /**
     * A house: its key and use, its footprint (the walls), the side its front looks to (the lane), timber storeys over the
     * ground floor, a gable to the lane or eaves along it, pitch, roof colour, limewash, a stone ground floor, its jetty,
     * dormers, a seed.
     */
    record Home(String key, Use use, int x0, int z0, int x1, int z1, int front, int storeys, boolean gable, int pitch, int roof, int tint, boolean stone,
                int jetty, boolean dormers, int seed) {
        /** Width along the front and depth back from it. */
        int w() {
            return front == N || front == S ? x1 - x0 + 1 : z1 - z0 + 1;
        }

        int d() {
            return front == N || front == S ? z1 - z0 + 1 : x1 - x0 + 1;
        }

        /** The kit's origin and turn: local (0, 0) is the front's left end looking out. */
        int ox() {
            return front == N || front == W ? x0 : x1;
        }

        int oz() {
            return front == N || front == E ? z0 : z1;
        }

        int rot() {
            return front == N ? 0 : front == E ? 1 : front == S ? 2 : 3;
        }

        House house() {
            return new House("slum " + key, 0, w() - 1, false, storeys, gable, pitch, roof, tint, stone, jetty, dormers, false, seed);
        }

        /** World x, z of local (lx, lz). */
        int[] at(int lx, int lz) {
            return CapitalInnShape.at(house(), ox(), oz(), rot(), lx, lz);
        }

        int face(int f) {
            return (f + rot()) & 3;
        }
    }

    static final List<Home> HOMES = List.of(
            // the north row, fronts to the lane (south)
            new Home("tenement a", Use.TENEMENT, 97, 409, 103, 417, S, 3, true, 2, RED, GRIMY, false, 1, false, 501),
            new Home("gin shop", Use.GIN, 104, 410, 110, 417, S, 2, false, 1, UMBER, PATCHED, true, 1, true, 502),
            new Home("pawnbroker", Use.PAWN, 111, 409, 117, 417, S, 2, true, 2, RED, 1, false, 1, false, 503),
            new Home("tenement b", Use.TENEMENT, 121, 409, 127, 417, S, 3, false, 1, RED, 2, false, 1, true, 504),
            new Home("soup kitchen", Use.SOUP, 138, 409, 146, 417, S, 1, false, 2, UMBER, 0, true, 0, false, 505),
            new Home("tenement c", Use.TENEMENT, 149, 409, 155, 416, S, 2, true, 1, RED, 3, false, 1, false, 506),
            // behind it: the dosshouse across the court's back, the rat-catcher's on the alley
            new Home("dosshouse", Use.DOSS, 128, 395, 137, 404, S, 1, false, 1, UMBER, GRIMY, true, 0, true, 507),
            new Home("rat-catcher", Use.RAT, 121, 397, 125, 403, W, 1, true, 2, UMBER, PATCHED, false, 0, false, 508),
            // the south row, fronts to the lane (north)
            new Home("tenement d", Use.TENEMENT, 97, 423, 104, 431, N, 2, false, 1, UMBER, GRIMY, true, 1, true, 509),
            new Home("tenement e", Use.TENEMENT, 107, 423, 113, 430, N, 3, true, 2, RED, PATCHED, false, 1, false, 510),
            new Home("chapel", Use.CHAPEL, 114, 423, 119, 429, N, 0, true, 2, RED, 0, true, 0, false, 511),
            new Home("tenement f", Use.TENEMENT, 123, 423, 130, 431, N, 3, false, 1, RED, 1, false, 1, true, 512),
            new Home("tenement g", Use.TENEMENT, 131, 424, 137, 431, N, 2, true, 1, UMBER, GRIMY, true, 1, false, 513),
            new Home("tenement h", Use.TENEMENT, 141, 423, 148, 432, N, 3, true, 2, RED, 2, false, 1, false, 514),
            new Home("tenement i", Use.TENEMENT, 149, 424, 155, 431, N, 1, false, 1, UMBER, PATCHED, false, 0, false, 515));

    static Home home(String key) {
        for (Home h : HOMES) if (h.key().equals(key)) return h;
        throw new IllegalArgumentException(key);
    }

    private CapitalSlumShape() {}

    /** The plan box of a house with its jetties and roof. */
    static int[] box(Home h) {
        return CapitalInnShape.box(h.house(), h.ox(), h.oz(), h.rot(), h.d());
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        for (Home h : HOMES) {
            int[] b = box(h);
            l.add(new Piece("slum " + h.key(), b[0], b[1], b[2], b[3], s -> build(s, h, new ArrayList<>(), new ArrayList<>())));
        }
        return l;
    }

    /** Someone at a post: who, the cell they stand in (y over the ground block), the way they look, what they are, 0 any sex 1 a man 2 a woman. */
    record Post(String who, int x, int y, int z, int facing, Enum<?> kind, int sex) {}

    /** A room, for the tests: its name, its plan box and the floor it stands on (y of the floor block). */
    record Room(String name, int x0, int z0, int x1, int z1, int y) {}

    /** The people the houses set at their posts (the yards' and lanes' are {@link CapitalSlumGrounds#posts}). */
    static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        for (Home h : HOMES) dry(h, l, new ArrayList<>());
        return l;
    }

    static List<Room> rooms() {
        List<Room> l = new ArrayList<>();
        for (Home h : HOMES) dry(h, new ArrayList<>(), l);
        return l;
    }

    private static void dry(Home h, List<Post> posts, List<Room> rooms) {
        int[] b = box(h);
        new CapitalCraftsShape((x, y, z, c) -> {}).run(new Piece("slum " + h.key(), b[0], b[1], b[2], b[3], s -> build(s, h, posts, rooms)), 0);
    }

    /** Which sides of a house another stands against (local left is x 0), so neither's roof reaches over the other's wall. */
    static int party(Home h) {
        int bits = 0;
        for (Home o : HOMES) {
            if (o == h) continue;
            int[] l = h.at(-1, 1), r = h.at(h.w(), 1);
            if (in(o, l)) bits |= LEFT;
            if (in(o, r)) bits |= RIGHT;
        }
        return bits;
    }

    private static boolean in(Home o, int[] c) {
        return c[0] >= o.x0() && c[0] <= o.x1() && c[1] >= o.z0() && c[1] <= o.z1();
    }

    private static void build(CapitalCraftsShape s, Home h, List<Post> posts, List<Room> rooms) {
        s.lit = h.use() == Use.TENEMENT ? 3 : 5;
        s.partyWalls = party(h);
        s.house(h.house(), h.ox(), h.oz(), h.rot(), h.d(), x -> new B(x, h, posts, rooms).build());
        s.partyWalls = null;
    }

    // ------------------------------------------------------------------------------------------------ the builder

    /** Builds one house from the inside: its door, the shared stair, each floor's room and what is set in it, the people. */
    static final class B {
        final CapitalCraftsShape s;
        final Home h;
        final int w, d, n;
        final boolean dark;
        final List<Post> posts;
        final List<Room> rooms;
        /** The floor cells taken (by floor, local x, z): furniture, steps, holes, ways kept clear. */
        final Set<Long> used = new HashSet<>();

        B(CapitalCraftsShape s, Home h, List<Post> posts, List<Room> rooms) {
            this.s = s;
            this.h = h;
            this.w = s.width();
            this.d = s.depth();
            this.n = h.storeys();
            this.dark = (h.seed() & 1) == 1;
            this.posts = posts;
            this.rooms = rooms;
        }

        /** The floor block's height of floor st (-1 the ground floor, then the storeys). */
        static int fy(int st) {
            return st < 0 ? 0 : 1 + G + st * STOREY;
        }

        /** The first room row of floor st (the storeys stand out over the lane on their jetties). */
        /** The top cell of floor st's room, where the lights hang. */
        static int top(int st) {
            return st < 0 ? G : fy(st) + 3;
        }

        int fz(int st) {
            return st < 0 ? 1 : 1 - Math.min(st + 1, h.jetty());
        }

        private long key(int st, int lx, int lz) {
            return (long) (st + 2) << 40 ^ (long) (lx & 0xFFFFF) << 20 ^ (lz & 0xFFFFF);
        }

        boolean free(int st, int lx, int lz) {
            return lx >= 1 && lx <= w - 2 && lz >= fz(st) && lz <= d - 2 && !used.contains(key(st, lx, lz));
        }

        void take(int st, int lx, int lz) {
            used.add(key(st, lx, lz));
        }

        void p(int lx, int y, int lz, int code) {
            s.p(lx, y, lz, code);
        }

        /** A piece standing on floor st at (lx, lz), its cell taken. */
        void one(String what, int st, int lx, int lz, int f, int part) {
            s.fp(what, lx, fy(st) + 1, lz, f, part, STANDS);
            take(st, lx, lz);
        }

        /** One if its cell is free. */
        boolean maybe(String what, int st, int lx, int lz, int f, int part) {
            if (!free(st, lx, lz)) return false;
            one(what, st, lx, lz, f, part);
            return true;
        }

        void lean(String what, int lx, int y, int lz, int f, int part) {
            s.fp(what, lx, y, lz, f, part, LEANS);
        }

        void hang(String what, int lx, int y, int lz, int f, int part) {
            s.fp(what, lx, y, lz, f, part, HUNG);
        }

        /** Someone of the house at (lx, lz) on floor st, looking f; the first free of the cells given (pairs of lx, lz). */
        void who(String name, int st, int f, Enum<?> kind, int sex, int... cells) {
            for (int i = 0; i + 1 < cells.length; i += 2) {
                if (!free(st, cells[i], cells[i + 1])) continue;
                take(st, cells[i], cells[i + 1]);
                posts.add(new Post(h.key() + " " + name, s.wx(cells[i], cells[i + 1]), fy(st) + 1, s.wz(cells[i], cells[i + 1]), s.f(f), kind, sex));
                return;
            }
            throw new IllegalStateException("no room for " + name + " in the " + h.key());
        }

        void room(String name, int st) {
            int[] a = {s.wx(1, fz(st)), s.wz(1, fz(st))}, c = {s.wx(w - 2, d - 2), s.wz(w - 2, d - 2)};
            rooms.add(new Room(h.key() + " " + name, Math.min(a[0], c[0]), Math.min(a[1], c[1]), Math.max(a[0], c[0]), Math.max(a[1], c[1]), fy(st)));
        }

        /** A door in an outer wall at (lx, lz) on floor st, looking f, a beam over it; a cell kept clear inside. */
        void door(int st, int lx, int lz, int f, int inX, int inZ) {
            int y = fy(st);
            p(lx, y + 1, lz, c(DOOR, s.f(f), 0, 0));
            p(lx, y + 2, lz, c(DOOR, s.f(f), 1, 0));
            p(lx, y + 3, lz, s.beam(f == N || f == S ? 1 : 2));
            if (st < 0) p(lx, 0, lz, c(FLAG, 2));
            take(st, inX, inZ);
        }

        // -------------------------------------------------------------------------------------------- the house

        void build() {
            int door = doorX();
            door(-1, door, 0, N, door, 1);
            p(door, 0, -1, c(FLAG, 2)); // a broken flag or two at the threshold
            if (h(h.seed(), 1, 3) < 0.6) p(door + (door > w / 2 ? -1 : 1), 0, -1, c(FLAG, 1));
            fp("prison_rushlight", door + (door > w / 2 ? -1 : 1), 2, -1, N, 0, LEANS); // a light by the door, out on the lane
            stairs();
            if (n > 0 || h.use() == Use.TENEMENT) s.chimney(0, 2, 1); // the hearths' stack up the side wall
            switch (h.use()) {
                case GIN -> gin();
                case PAWN -> pawn();
                case SOUP -> soup();
                case DOSS -> doss(-1);
                case RAT -> rat();
                case CHAPEL -> chapel();
                default -> family(-1, 0);
            }
            for (int st = 0; st < n; st++) {
                if (h.use() == Use.SOUP) sisters(st);
                else if (h.use() == Use.DOSS) doss(st);
                else family(st, st + 1);
            }
            props();
        }

        int doorX() {
            return switch (h.use()) {
                case SOUP -> w / 2;
                case CHAPEL -> w / 2;
                default -> w - 2;
            };
        }

        void fp(String what, int lx, int y, int lz, int f, int part, int hold) {
            s.fp(what, lx, y, lz, f, part, hold);
        }

        /**
         * The shared stair up the back: from the ground floor a flight of four along the back row to a landing, then on
         * each storey a flight of three the other way along the row in front of it, the floor over each flight's top
         * steps open for headroom. The cells they need and the ways to them are taken.
         */
        void stairs() {
            if (n == 0) return;
            int r0 = d - 2, r1 = d - 3;
            for (int i = 0; i < 4; i++) {
                p(1 + i, 1 + i, r0, s.stairW(E, false, dark));
                for (int y = 1; y < 1 + i; y++) p(1 + i, y, r0, c(PLANK, dark ? 1 : 0));
                take(-1, 1 + i, r0);
            }
            take(-1, 1, r1);
            take(-1, 5, r0);
            p(3, fy(0), r0, AIR);
            p(4, fy(0), r0, AIR);
            take(0, 3, r0);
            take(0, 4, r0);
            take(0, 5, r0);
            for (int st = 0; st < n - 1; st++) {
                int y = fy(st);
                boolean even = st % 2 == 0;
                int row = even ? r1 : r0;
                take(st, even ? 5 : 1, row); // the way onto the flight
                for (int i = 0; i < 3; i++) {
                    int lx = even ? 4 - i : 2 + i;
                    p(lx, y + 1 + i, row, s.stairW(even ? W : E, false, dark));
                    for (int yy = y + 1; yy < y + 1 + i; yy++) p(lx, yy, row, c(PLANK, dark ? 1 : 0));
                    take(st, lx, row);
                    if (i > 0) {
                        p(lx, fy(st + 1), row, AIR);
                        take(st + 1, lx, row);
                    }
                }
                take(st + 1, even ? 1 : 5, row); // where it comes up
                take(st + 1, even ? 1 : 5, even ? r0 : r1); // and the way on to the next
            }
        }

        // -------------------------------------------------------------------------------------------- a family's room

        /**
         * One family's room on floor st: the hearth against the side wall by the stack, the pallets along the far wall
         * (behind a patched curtain in the wider houses), a cradle, the crate table with a stool or two, a bucket, a rag
         * heap, food hung from a joist, a tallow candle and rushlights; the mother at the hearth, now and then a child, an
         * old man, a drunk husband.
         */
        void family(int st, int k) {
            int y = fy(st), z0 = fz(st), cx = (w - 1) / 2, var = Math.floorMod(h.seed() * 7 + k * 3, 9);
            room(st < 0 ? "ground room" : "room " + (st + 1), st);
            one("slum_hearth", st, 1, 2, E, 0);
            maybe("prison_bucket", st, 1, 3, E, 0);
            maybe("cooking_pot", st, 1, 1, E, 0);
            for (int i = 0; i < (w >= 8 ? 3 : 2); i++) maybe("slum_pallet", st, w - 2, z0 + i, W, (var + i) % 3);
            if (w >= 8) {
                for (int z = z0; z <= z0 + 2; z++) {
                    if (!free(st, w - 3, z)) continue;
                    s.fp("slum_curtain", w - 3, y + 1, z, E, 0, FREE);
                    s.fp("slum_curtain", w - 3, y + 2, z, E, 1, FREE);
                }
                take(st, w - 3, z0 + 1);
            }
            if (var % 3 != 1) maybe("slum_cradle", st, w - 2, z0 + (w >= 8 ? 3 : 2), W, 0);
            int tz = Math.max(z0 + 2, 3);
            if (!maybe("slum_crate_table", st, cx, tz, N, var % 2)) maybe("slum_crate_table", st, cx, tz + 1, N, var % 2);
            maybe("market_stool", st, cx, tz + 1, N, 0);
            maybe("market_stool", st, cx + 1, tz, W, 0);
            if (var % 4 == 0) maybe("slum_rag_pile", st, 1, 4, E, var % 2);
            else maybe(var % 2 == 0 ? "sacks" : "crate", st, 1, 4, E, 0);
            if (var % 3 == 0 && free(st, w - 2, d - 4)) {
                one("crate", st, w - 2, d - 4, W, 0);
                s.fp("slum_candle", w - 2, y + 2, d - 4, W, 0, STANDS);
            }
            hang("hanging_food", cx, top(st), z0 + 1, N, 0);
            lean("prison_rushlight", 2, top(st), z0, S, 0);
            lean("prison_rushlight", w - 2, top(st), d - 3, W, 0);
            if (d >= 9) lean("prison_rushlight", 1, top(st), d - 3, E, 0);
            // the people
            who("mother at the hearth", st, W, CitizenRole.REFUGEE, 2, 2, 2, 2, 3, 2, 1, 3, 1);
            if (var % 3 == 0) who("child by the table", st, E, CitizenRole.REFUGEECHILD, 0, cx - 1, tz, cx - 1, tz + 1, 2, tz + 1);
            else if (var % 3 == 1 && st >= 0) who("old man by the window", st, N, CitizenRole.TENTDWELLER, 1, cx, z0, cx + 1, z0, cx - 1, z0);
            else if (var == 5) who("drunk husband", st, S, TownRole.DRUNK, 1, cx, z0, cx + 1, z0, cx - 1, z0);
        }

        // -------------------------------------------------------------------------------------------- the trades

        /** The gin shop: a low counter across the room, the keeper behind it with his kegs and bottles, a barrel for a table, stools, the drunks. */
        void gin() {
            room("taproom", -1);
            one("market_tavern_counter", -1, 2, 3, N, 1);
            one("market_tavern_counter", -1, 3, 3, N, 3);
            s.fp("slum_candle", 2, 2, 3, N, 0, STANDS);
            one("keg", -1, 1, 3, E, 0);
            one("keg", -1, 1, 4, E, 0);
            s.tall("inn_bottle_shelf", 5, 1, 5, W, LEANS);
            one("street_barrels", -1, 5, 6, W, 1); // the nook under the landing
            take(-1, 5, 5);
            one("street_barrels", -1, 3, 1, N, 0);
            one("market_stool", -1, 2, 1, E, 0);
            one("market_stool", -1, 4, 2, W, 0);
            lean("inn_slate", 5, 3, 3, W, 0);
            lean("prison_rushlight", 1, 3, 2, E, 0);
            lean("prison_rushlight", 4, 4, 1, S, 0);
            fp("slum_shop_sign", 2, 3, -1, N, 1, LEANS);
            who("gin seller behind the counter", -1, S, WorkerJob.INNKEEPER, 0, 2, 4, 3, 4);
            who("drunk at the counter", -1, E, TownRole.DRUNK, 1, 1, 2, 2, 2);
            who("woman with her cup", -1, W, CitizenRole.REFUGEE, 2, 4, 5, 3, 5);
        }

        /** The pawnbroker's: the window board of pledges, the counter, the shelves of tagged things, the strongbox; the broker and a woman pawning her shawl. */
        void pawn() {
            room("shop", -1);
            for (int x = 1; x <= 3; x++) one("slum_pawn_display", -1, x, 1, N, 0);
            for (int x = 1; x <= 3; x++) one("craft_shop_counter_b", -1, x, 4, N, 0);
            s.fp("slum_candle", 3, 2, 4, N, 0, STANDS);
            one("market_strongbox", -1, 1, 5, E, 0);
            for (int z : new int[] {2, 3}) {
                s.fp("slum_pawn_shelf", 5, 1, z, W, 0, LEANS);
                s.fp("slum_pawn_shelf", 5, 2, z, W, 1, LEANS);
                take(-1, 5, z);
            }
            s.fp("slum_pawn_shelf", 5, 1, 5, W, 0, LEANS);
            s.fp("slum_pawn_shelf", 5, 2, 5, W, 1, LEANS);
            take(-1, 5, 5);
            lean("prison_rushlight", 1, 3, 3, E, 0);
            lean("prison_rushlight", 5, 3, 4, W, 0);
            fp("slum_shop_sign", 2, 3, -1, N, 0, LEANS);
            who("pawnbroker at his counter", -1, S, CitizenRole.CURIO, 1, 2, 5, 3, 5);
            who("woman pawning her shawl", -1, N, CitizenRole.REFUGEE, 2, 2, 3, 3, 3, 4, 3);
        }

        /**
         * The temple's soup kitchen: the great pot on its hearth against the back wall, the serving trestle before it, two
         * long tables with benches, the alms box and a shrine, bread in sacks; the sister at the pot, a brother serving, the
         * fed at the tables.
         */
        void soup() {
            room("hall", -1);
            int px = w - 2;
            one("slum_soup_cauldron", -1, px, d - 2, N, 0);
            for (int y = 1; y <= 4; y++) p(px, y, d - 1, BRICK);
            s.chimney(px, d - 1, 5);
            for (int x = px - 2; x <= px; x++) one("market_trestle", -1, x, d - 4, N, x == px - 2 ? 1 : x == px ? 3 : 2);
            s.fp("tableware", px - 1, 2, d - 4, N, 0, STANDS);
            s.fp("tableware", px, 2, d - 4, N, 2, STANDS);
            for (int[] t : new int[][] {{1, 2}, {5, 2}}) {
                for (int x = t[0]; x <= t[0] + 1; x++) {
                    one("market_trestle", -1, x, t[1], N, x == t[0] ? 1 : 3);
                    maybe("cathedral_bench", -1, x, t[1] - 1, S, x == t[0] ? 1 : 3);
                    maybe("cathedral_bench", -1, x, t[1] + 1, N, x == t[0] ? 1 : 3);
                }
                s.fp("tableware", t[0], 2, t[1], N, 1, STANDS);
                s.fp("slum_candle", t[0] + 1, 2, t[1], N, 0, STANDS);
            }
            one("cathedral_alms_box", -1, 1, 4, E, 0);
            one("sacks", -1, 1, 5, E, 0);
            lean("slum_shrine", 1, 2, 4, E, 0);
            lean("prison_rushlight", 4, 4, 1, S, 0);
            lean("prison_rushlight", w - 2, 3, 3, W, 0);
            lean("prison_rushlight", 1, 4, d - 3, E, 0);
            fp("slum_shop_sign", doorX() + 2, 3, -1, N, 3, LEANS);
            who("sister at the pot", -1, S, ClericKind.SISTER, 2, px - 1, d - 3, px - 2, d - 3);
            who("brother serving", -1, N, ClericKind.MONK, 1, px - 2, d - 3, px - 3, d - 3);
            who("a man at the table's end", -1, W, CitizenRole.REFUGEE, 1, 7, 2);
            who("a woman with her bowl", -1, W, CitizenRole.REFUGEE, 2, 7, 3);
            who("a child with bread", -1, W, CitizenRole.REFUGEECHILD, 0, 7, 1);
        }

        /** The sisters' room over the soup kitchen: cots in a row, a coffer, the washstand, a shrine and candles. */
        void sisters(int st) {
            int y = fy(st), z0 = fz(st);
            room("sisters' room", st);
            for (int x = 2; x <= w - 2; x += 2) {
                if (!free(st, x, z0) || !free(st, x, z0 + 1)) continue;
                s.fp("cot", x, y + 1, z0, N, 1, STANDS);
                s.fp("cot", x, y + 1, z0 + 1, N, 0, STANDS);
                take(st, x, z0);
                take(st, x, z0 + 1);
            }
            maybe("coffer", st, 1, 3, E, 0);
            maybe("washstand", st, w - 2, 3, W, 0);
            lean("slum_shrine", 1, y + 2, 4, E, 0);
            lean("prison_rushlight", w - 2, top(st), d - 3, W, 0);
            lean("prison_rushlight", 4, top(st), z0, S, 0);
            who("sister at her prayers", st, W, ClericKind.SISTER, 2, 2, 4, 3, 4);
        }

        /** The dosshouse floor: rows of straw pallets with an aisle between, a rope rail, the keeper's ledger by the door downstairs. */
        void doss(int st) {
            int y = fy(st), z0 = fz(st);
            room(st < 0 ? "ground floor" : "upper floor", st);
            int k = 0;
            for (int x : new int[] {1, 3, 4, 6}) {
                for (int z = z0; z <= d - 3; z++) {
                    if (st < 0 && x == 6 && z <= 3) continue;
                    maybe("slum_pallet", st, x, z, x <= 3 ? E : W, k++ % 3);
                }
            }
            if (st < 0) {
                one("prison_ledger", -1, w - 2, 2, W, 0);
                lean("inn_slate", w - 2, 3, 4, W, 0);
                who("keeper at the ledger", -1, W, WorkerJob.CARETAKER, 1, w - 3, 2, w - 3, 3);
                who("lodger waiting for a pallet", -1, S, CitizenRole.TENTDWELLER, 1, w - 3, 1, w - 4, 1);
            } else who("lodger by his pallet", st, E, CitizenRole.REFUGEE, 1, 2, 3, 2, 4, 5, 3);
            for (int x = 2; x <= w - 3; x += 3) lean("prison_rushlight", x, top(st), z0, S, 0);
            lean("prison_rushlight", w - 2, top(st), d - 3, W, 0);
            lean("prison_rushlight", 1, top(st), d - 4, E, 0);
        }

        /** The rat-catcher's: cages of rats on crates, his pole and traps on the wall, the dog's bed; upstairs his family. */
        void rat() {
            room("shop", -1);
            one("slum_rat_cage", -1, 1, 1, E, 0);
            one("slum_rat_cage", -1, 2, 1, N, 0);
            s.fp("slum_rat_cage", 3, 2, 1, S, 1, LEANS);
            one("dog_bed", -1, 3, 1, N, 0);
            one("crate", -1, w - 2, 2, W, 0);
            s.fp("slum_candle", w - 2, 2, 2, W, 1, STANDS);
            lean("prison_rushlight", 1, 4, 2, E, 0);
            fp("slum_shop_sign", 2, 3, -1, N, 2, LEANS);
            who("rat-catcher with his cages", -1, W, CitizenRole.RATCATCHER, 1, 2, 2, 3, 2);
        }

        /** The chapel corner, a hedge school on weekdays: the shrine and the votive candles at the back, benches, the slate on the wall; the teacher and his pupils. */
        void chapel() {
            room("chapel", -1);
            int back = d - 2;
            lean("slum_shrine", w / 2, 2, back, N, 0);
            one("cathedral_votive_rack", -1, 1, back, N, 0);
            for (int z = 2; z <= 3; z++) {
                one("bench", -1, 1, z, S, 1);
                one("bench", -1, 2, z, S, 3);
            }
            lean("library_slate_board", w - 2, 2, 3, W, 0);
            lean("prison_rushlight", w - 2, 4, 1, W, 0);
            lean("prison_rushlight", 1, 4, 1, E, 0);
            who("teacher at the slate", -1, E, TownRole.SCHOLAR, 1, w - 3, 3, w - 3, 2);
            who("pupil on the bench", -1, N, CitizenRole.REFUGEECHILD, 0, 1, 4, 2, 4);
            who("pupil on the bench", -1, N, TownRole.URCHIN, 0, 2, 4, 3, 4, 3, 1);
            fp("slum_shrine", 1, 2, -1, N, 0, LEANS); // a shrine on the corner outside, candles lit
        }

        /** What leans on the front: a raking shore here and there where a wall bellies. */
        void props() {
            if (h(h.seed(), 2, 9) < 0.45 && h.use() == Use.TENEMENT) {
                int x = doorX() > w / 2 ? 1 : w - 2;
                fp("slum_prop_beam", x, 1, -1, N, 0, LEANS);
                fp("slum_prop_beam", x, 2, -1, N, 1, LEANS);
            }
        }
    }
}
