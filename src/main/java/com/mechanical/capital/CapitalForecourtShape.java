package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalEastMarketShape.SHINGLE;
import static com.mechanical.capital.CapitalEastMarketShape.SHSLAB;
import static com.mechanical.capital.CapitalEastMarketShape.SHSTAIR;
import static com.mechanical.capital.CapitalEastMarketShape.VERGE;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mechanical.capital.CapitalSlumShape.Post;
import com.mechanical.capital.CapitalSlumShape.Room;

/**
 * The forecourt outside the south gate as pure geometry (docs/capital-plan.md, "Forecourt: bygget"): every block as a plan
 * position, a height over the ground block and a material code. No game types; {@link CapitalForecourt} turns the codes
 * into blocks and sets them on the field's own ground, {@link CapitalForecourtGrounds} lays the trodden ground, the tracks
 * and the gardens and sets what stands in them.
 * <p>
 * The road out of the gate widens into a trodden muster ground; past it the toll barrier across the road with the customs
 * house and its scales beside it; west of the road the country market's two open sheds under russet shingles with the
 * lane between them running on to the caravanserai's hurdled wagon yard. A track leaves the road south of the toll for the
 * cottages, the farrier's forge and, far out where the smell carries away from the gate, the tannery. Across the road the
 * pilgrims' hospice chapel with its garden, the wayside shrine and the milestones. The houses are the city's own timber and
 * stone kit, one storey, steep roofs of red and brown tiles, never the city's blue slate.
 */
final class CapitalForecourtShape {
    /** The forecourt's furniture beyond the kit sets before it (numbered on after them, see {@link CapitalCraftsShape#MORE}). */
    static final String[] F_SET = {"forecourt_toll_barrier", "forecourt_toll_board", "forecourt_tent", "forecourt_tent_striped", "forecourt_campfire", "forecourt_log_seat",
            "forecourt_bedroll", "forecourt_picket_line", "forecourt_tan_vat", "forecourt_hide_rack", "forecourt_bark_heap", "forecourt_wayside_shrine", "forecourt_milestone",
            "cathedral_grave_cross", "forecourt_kneeler", "forecourt_pole_lantern"};

    // own materials, numbered on after the slum's (81..86)
    static final int TUFT = 87, FERN = 88, HEDGE = 89, PMUD = 90;

    /** The plot's box (the gatehouse's court cut out of its north side, see {@link CapitalForecourtGrounds#plot}). */
    static final int X0 = -98, X1 = 48, Z0 = 574, Z1 = 680;
    /** The gate's middle on the wall line: the road comes out of it southward. */
    static final int GX = 10, GZ = 558;

    /**
     * The pads, laid flat (the land eased onto them, see {@link CapitalForecourt.Lift}): group, x0 z0 x1 z1. Group 0 at the
     * gate's floor (the muster ground, the toll, the market, the caravanserai, the customs house, the hospice, the
     * homestead); the cottages', the tannery's and the shrine's each at the land's mean height under them.
     */
    static final int[][] PADS = {{0, -86, 586, 41, 634}, {1, -44, 641, -4, 658}, {2, -88, 643, -54, 670}, {3, 11, 642, 20, 650}};

    /** What a house is for. */
    enum Use { CUSTOMS, HOSPICE, COTTAGE, WEAVER, FARRIER, HOMESTEAD, TANNER }

    /** A house of the kit, one storey: its key and use, its footprint, the side its front looks to, a gable to it, pitch, roof, limewash, stone, a seed. */
    record Home(String key, Use use, int x0, int z0, int x1, int z1, int front, boolean gable, int pitch, int roof, int tint, boolean stone, int seed) {
        int w() {
            return front == N || front == S ? x1 - x0 + 1 : z1 - z0 + 1;
        }

        int d() {
            return front == N || front == S ? z1 - z0 + 1 : x1 - x0 + 1;
        }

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
            return new House("forecourt " + key, 0, w() - 1, false, 0, gable, pitch, roof, tint, stone, 0, false, false, seed);
        }

        int[] at(int lx, int lz) {
            return CapitalInnShape.at(house(), ox(), oz(), rot(), lx, lz);
        }
    }

    static final List<Home> HOMES = List.of(
            new Home("customs house", Use.CUSTOMS, 20, 598, 26, 604, W, false, 1, UMBER, 0, true, 601),
            new Home("hospice", Use.HOSPICE, 24, 622, 33, 630, W, true, 2, RED, 0, true, 602),
            new Home("cottage", Use.COTTAGE, -14, 644, -8, 651, N, true, 2, RED, 0, false, 603),
            new Home("basket-maker's", Use.WEAVER, -26, 645, -20, 651, N, false, 1, UMBER, 1, false, 604),
            new Home("farrier's forge", Use.FARRIER, -40, 644, -32, 652, N, true, 1, RED, 0, true, 605),
            new Home("smallholding", Use.HOMESTEAD, -28, 627, -22, 633, S, true, 2, UMBER, 3, false, 606),
            new Home("tanner's house", Use.TANNER, -86, 646, -79, 653, E, false, 1, UMBER, 1, false, 607));

    static Home home(String key) {
        for (Home h : HOMES) if (h.key().equals(key)) return h;
        throw new IllegalArgumentException(key);
    }

    /** The market's two open sheds: their posts' first and last x (every four), the ridge's z (posts three either side). */
    static final int[][] SHEDS = {{-44, -20, 596}, {-44, -20, 612}};

    private CapitalForecourtShape() {}

    static int[] box(Home h) {
        return CapitalInnShape.box(h.house(), h.ox(), h.oz(), h.rot(), h.d());
    }

    /** A shed's box with its eaves and verges. */
    static int[] shedBox(int[] sh) {
        return new int[] {sh[0] - 1, sh[2] - 4, sh[1] + 1, sh[2] + 4};
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        for (Home h : HOMES) {
            int[] b = box(h);
            l.add(new Piece("forecourt " + h.key(), b[0], b[1], b[2], b[3], s -> build(s, h, new ArrayList<>(), new ArrayList<>())));
        }
        for (int i = 0; i < SHEDS.length; i++) {
            int[] sh = SHEDS[i], b = shedBox(sh);
            l.add(new Piece("forecourt market shed " + (char) ('a' + i), b[0], b[1], b[2], b[3], s -> shed(s, sh)));
        }
        return l;
    }

    /** The people the houses set at their posts (the grounds' are {@link CapitalForecourtGrounds#posts}). */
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
        new CapitalCraftsShape((x, y, z, c) -> {}).run(new Piece("forecourt " + h.key(), b[0], b[1], b[2], b[3], s -> build(s, h, posts, rooms)), 0);
    }

    private static void build(CapitalCraftsShape s, Home h, List<Post> posts, List<Room> rooms) {
        s.lit = 6;
        s.partyWalls = 0;
        s.house(h.house(), h.ox(), h.oz(), h.rot(), h.d(), x -> new B(x, h, posts, rooms).build());
        s.partyWalls = null;
    }

    // ------------------------------------------------------------------------------------------------ the market sheds

    /**
     * An open market shed: oak posts every four cells three either side of the ridge, plates and tie beams over them, a
     * ridge beam on king posts, the gables over the end ties filled with ochre limewash between timbers, a steep roof of
     * russet shingles boarded under, verge boards along the rakes; lanterns hung from the ties.
     */
    static void shed(CapitalCraftsShape s, int[] sh) {
        int x0 = sh[0], x1 = sh[1], zc = sh[2];
        for (int x = x0; x <= x1; x += 4)
            for (int z : new int[] {zc - 3, zc + 3}) for (int y = 1; y <= 3; y++) s.put(x, y, z, c(BEAM, 0));
        for (int x = x0 - 1; x <= x1 + 1; x++) {
            s.put(x, 4, zc - 3, c(BEAM, 1));
            s.put(x, 4, zc + 3, c(BEAM, 1));
            s.put(x, 7, zc, c(BEAM, 1));
        }
        for (int x = x0; x <= x1; x += 4) {
            for (int z = zc - 2; z <= zc + 2; z++) s.put(x, 4, z, c(BEAM, 2));
            boolean end = x == x0 || x == x1;
            if (end) { // the gable over the tie: timbers and ochre limewash, the king post in the middle
                for (int z = zc - 2; z <= zc + 2; z++)
                    for (int y = 5; y <= 7 - Math.abs(z - zc); y++) {
                        int u = Math.floorMod(z - zc + 2, 4), v = 3 - Math.floorMod(y - 5, 4);
                        s.put(x, y, z, z == zc ? c(BEAM, 0) : TIMBER | 1 << 8 | (u | v << 2) << 16 | 1 << 20);
                    }
            } else {
                for (int y = 5; y <= 6; y++) s.put(x, y, zc, c(BEAM, 0));
                s.set("market_lantern", x, 3, zc, N, 0, HUNG);
                s.set("market_lantern", x, 2, zc, N, 1, FREE);
            }
        }
        for (int x = x0 - 1; x <= x1 + 1; x++)
            for (int z = zc - 4; z <= zc + 4; z++) {
                int dz = Math.abs(z - zc), y = 8 - dz;
                if (dz == 0) {
                    s.put(x, y, z, SHINGLE);
                    s.put(x, y + 1, z, c(SHSLAB, 0));
                } else if (x == x0 - 1 || x == x1 + 1) s.put(x, y, z, c(VERGE, z < zc ? S : N));
                else {
                    s.put(x, y, z, c(SHSTAIR, z < zc ? S : N));
                    if (dz <= 2 && !(dz == 1 && (x - x0) % 4 == 0 && x >= x0 && x <= x1)) s.set("order_roof_boards", x, y - 1, z, z < zc ? N : S, Math.floorMod(x, 2), FREE);
                }
            }
    }

    // ------------------------------------------------------------------------------------------------ the houses

    /** Builds one house from the inside: its door, what is set in its one room, its lights and people. */
    static final class B {
        final CapitalCraftsShape s;
        final Home h;
        final int w, d;
        final List<Post> posts;
        final List<Room> rooms;
        final Set<Long> used = new HashSet<>();

        B(CapitalCraftsShape s, Home h, List<Post> posts, List<Room> rooms) {
            this.s = s;
            this.h = h;
            this.w = s.width();
            this.d = s.depth();
            this.posts = posts;
            this.rooms = rooms;
        }

        boolean free(int lx, int lz) {
            return lx >= 1 && lx <= w - 2 && lz >= 1 && lz <= d - 2 && !used.contains((long) lx << 20 ^ lz);
        }

        void take(int lx, int lz) {
            used.add((long) lx << 20 ^ lz);
        }

        void one(String what, int lx, int lz, int f, int part) {
            s.fp(what, lx, 1, lz, f, part, STANDS);
            take(lx, lz);
        }

        boolean maybe(String what, int lx, int lz, int f, int part) {
            if (!free(lx, lz)) return false;
            one(what, lx, lz, f, part);
            return true;
        }

        void lean(String what, int lx, int y, int lz, int f) {
            s.fp(what, lx, y, lz, f, 0, LEANS);
        }

        /** Someone of the house at the first free of the cells given (pairs of lx, lz), looking f. */
        void who(String name, int f, Enum<?> kind, int sex, int... cells) {
            for (int i = 0; i + 1 < cells.length; i += 2) {
                if (!free(cells[i], cells[i + 1])) continue;
                take(cells[i], cells[i + 1]);
                posts.add(new Post(h.key() + " " + name, s.wx(cells[i], cells[i + 1]), 1, s.wz(cells[i], cells[i + 1]), s.f(f), kind, sex));
                return;
            }
            throw new IllegalStateException("no room for " + name + " in the " + h.key());
        }

        void room(String name) {
            int[] a = {s.wx(1, 1), s.wz(1, 1)}, c = {s.wx(w - 2, d - 2), s.wz(w - 2, d - 2)};
            rooms.add(new Room(h.key() + " " + name, Math.min(a[0], c[0]), Math.min(a[1], c[1]), Math.max(a[0], c[0]), Math.max(a[1], c[1]), 0));
        }

        /** The door in the front at lx, a beam over it, worn flags before it, the cell inside kept clear. */
        void door(int lx) {
            s.p(lx, 1, 0, c(DOOR, s.f(N), 0, 0));
            s.p(lx, 2, 0, c(DOOR, s.f(N), 1, 0));
            s.p(lx, 3, 0, s.beam(1));
            s.p(lx, 0, 0, c(FLAG, 2));
            s.p(lx, 0, -1, c(FLAG, 2));
            take(lx, 1);
        }

        void build() {
            int dx = h.use() == Use.HOSPICE || h.use() == Use.CUSTOMS ? w / 2 : w - 2;
            door(dx);
            s.fp("prison_rushlight", dx + (dx > w / 2 ? -1 : 1), 2, -1, N, 0, LEANS); // a light by the door, out in the weather
            switch (h.use()) {
                case CUSTOMS -> customs();
                case HOSPICE -> hospice();
                case FARRIER -> farrier();
                case TANNER -> tanner();
                case WEAVER -> cottage(true);
                default -> cottage(false);
            }
        }

        /** The customs house: the clerk's desk facing the door, the ledgers, the strongbox and the seized goods; the clerk. */
        void customs() {
            room("office");
            one("market_reeve_desk", 2, 3, N, 1);
            one("market_reeve_desk", 3, 3, N, 3);
            s.fp("prison_ledger", 1, 1, 5, E, 0, STANDS);
            take(1, 5);
            one("market_strongbox", 5, 5, W, 0);
            one("street_crates", 5, 2, W, 0);
            one("street_sacks", 5, 3, W, 1);
            s.fp("order_ledger_shelf", 1, 1, 2, E, 0, LEANS);
            s.fp("order_ledger_shelf", 1, 2, 2, E, 1, FREE);
            take(1, 2);
            lean("market_wall_lantern", 3, 3, d - 2, N);
            lean("prison_rushlight", w - 2, 3, 1, W);
            who("clerk at the desk", N, TownRole.CLERK, 1, 2, 4, 3, 4);
        }

        /** The pilgrims' hospice: cots down both walls for the sick and the footsore, the shrine and candles at the far end, a coffer and washstand; a sister, a brother, the sick, a pilgrim at prayer. */
        void hospice() {
            room("ward");
            int back = d - 2;
            s.fp("slum_shrine", w / 2, 2, back, N, 0, LEANS);
            one("cathedral_votive_rack", 1, back, N, 0);
            one("cathedral_alms_box", w - 2, back, N, 0);
            for (int lz : new int[] {2, 5}) {
                for (int x : new int[] {1, w - 2}) {
                    s.fp("cot", x, 1, lz, N, 1, STANDS);
                    s.fp("cot", x, 1, lz + 1, N, 0, STANDS);
                    take(x, lz);
                    take(x, lz + 1);
                }
            }
            one("washstand", w - 2, 1, W, 0);
            one("coffer", 1, 1, E, 0);
            lean("prison_rushlight", 1, 3, 4, E);
            lean("prison_rushlight", w - 2, 3, 4, W);
            lean("market_wall_lantern", w / 2, 3, 1, S);
            who("sister by the cots", W, ClericKind.SISTER, 2, 2, 3, 2, 4);
            who("brother at the shrine", N, ClericKind.MONK, 1, w / 2 - 1, back - 1, w / 2 + 1, back - 1);
            who("pilgrim at prayer", S, ClericKind.PILGRIM, 0, w / 2, back - 2, w / 2, back - 3);
            who("sick man by his cot", W, CitizenRole.REFUGEE, 1, w - 3, 5, w - 3, 6);
            who("footsore woman resting", E, CitizenRole.PETITIONER, 2, 2, 6, 2, 7);
        }

        /** The farrier's: the forge and its hood on the back wall, bellows, the anvil and quench tub, shoes on the wall; the farrier at his anvil. */
        void farrier() {
            room("forge");
            int cx = w / 2, back = d - 2;
            for (int x = 1; x < w - 1; x++) for (int z = 1; z < d - 1; z++) s.p(x, 0, z, TROD);
            s.tall("craft_forge", cx, 1, back, N, STANDS);
            take(cx, back);
            s.chimney(cx, d - 1, 3);
            one("craft_bellows", cx - 1, back, E, 0);
            one("craft_coal_bin", cx + 1, back, N, 0);
            one("craft_anvil", cx, back - 2, E, 0);
            one("craft_quench_tub", cx + 2, back - 2, N, 0);
            s.fp("stables_horseshoe_board", 1, 2, 3, E, 0, LEANS);
            s.fp("craft_tool_rack", 1, 2, 5, E, 0, LEANS);
            one("street_barrels", w - 2, back, W, 0);
            one("craft_grindstone", w - 2, 3, W, 0);
            lean("prison_rushlight", 1, 3, 2, E);
            lean("prison_rushlight", w - 2, 3, 5, W);
            who("farrier at his anvil", W, WorkerJob.BLACKSMITH, 1, cx + 1, back - 2, cx - 1, back - 2);
        }

        /** The tanner's house: the fleshing beam and a hide frame, hides stacked, his bed and chest at the back; his wife at the hearth. */
        void tanner() {
            room("house");
            one("slum_hearth", 1, 2, E, 0);
            s.chimney(0, 2, 1);
            one("craft_fleshing_beam", 3, 2, N, 0);
            s.tall("craft_hide_frame", w - 2, 1, 2, W, STANDS);
            take(w - 2, 2);
            one("eastmarket_bales", w - 2, 4, W, 0);
            one("bed", 1, d - 3, N, 1);
            one("bed", 1, d - 2, N, 0);
            maybe("coffer", 3, d - 2, N, 0);
            maybe("keg", w - 2, d - 2, W, 0);
            maybe("market_stool", 2, 4, E, 0);
            s.fp("hanging_food", 3, 4, 4, N, 0, HUNG);
            lean("prison_rushlight", 2, 3, 1, S);
            lean("prison_rushlight", w - 2, 3, d - 3, W);
            who("tanner's wife at the hearth", W, WorkerJob.COOK, 2, 2, 2, 2, 3);
        }

        /** A cottage: the hearth by its stack, a bed, the table and stools, the larder and a spinning wheel or the basket-maker's withies; the woman of the house, a child or the old basket-maker. */
        void cottage(boolean weaver) {
            room("room");
            int var = Math.floorMod(h.seed(), 3);
            one("slum_hearth", 1, 2, E, 0);
            s.chimney(0, 2, 1);
            maybe("cooking_pot", 1, 1, E, 0);
            one("bed", w - 2, d - 3, N, 1);
            one("bed", w - 2, d - 2, N, 0);
            int cx = (w - 1) / 2;
            one("table", cx, 3, N, 0);
            maybe("market_stool", cx, 4, N, 0);
            maybe("market_stool", cx - 1, 3, E, 0);
            maybe("larder", 1, d - 2, E, 0);
            if (weaver) {
                maybe("craft_wool_baskets", 1, 4, E, 0);
                maybe("eastmarket_stall_baskets", cx + 1, d - 2, N, 0);
            } else maybe(var == 0 ? "spinning_wheel" : "slum_cradle", 1, 4, E, 0);
            s.fp("hanging_food", cx, 4, 1, N, 0, HUNG);
            lean("prison_rushlight", 2, 3, d - 2, N);
            lean("prison_rushlight", w - 2, 3, 1, W);
            if (weaver) who("old basket-maker at his withies", W, CitizenRole.BASKETWEAVER, 1, 2, 4, 2, 3);
            else who("woman at the hearth", W, h.use() == Use.HOMESTEAD ? WorkerJob.FARMER : WorkerJob.COOK, 2, 2, 2, 2, 3);
            if (h.use() == Use.HOMESTEAD) who("child by the table", S, CitizenRole.REFUGEECHILD, 0, cx + 1, 3, cx + 1, 4);
        }
    }
}
