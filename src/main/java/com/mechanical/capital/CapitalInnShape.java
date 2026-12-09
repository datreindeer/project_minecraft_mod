package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * The Capital's four inns as pure geometry (docs/capital-plan.md, "Inns: bygget"): every block as a plan position, a
 * height over the inn's ground block and a material code of {@link CapitalCraftsShape}'s. No game types, so it is run and
 * drawn outside the game; {@link CapitalInns} turns the codes into blocks, {@link CapitalInnGrounds} lays their yards,
 * forecourts and the garden.
 * <p>
 * One kit for all four: a timber-framed house of the Craft Streets' frame ({@link CapitalCraftsShape#house}) with a
 * closed front, jettied storeys, a steep roof, gables or dormers and chimneys; inside it the same plan in every inn, a
 * taproom across the front with its bar, its hearth and its tables, a partition behind it with the kitchen, the stair hall
 * and the store (or the stairs down to a cellar), and upstairs a corridor between guest rooms, the innkeeper's room at the
 * back. What changes from inn to inn: the width, storeys, jetties, gable or eaves, the limewash and the roof, the stone or
 * framed ground floor, which side the bar and the hearth stand, the room plan upstairs and everything that is set in it.
 */
final class CapitalInnShape {
    /** The inns' furniture beyond the Craft Streets' and the East Craft Market's (numbered on after them, see {@link CapitalCraftsShape#MORE}). */
    static final String[] F_SET = {"inn_sign", "inn_bottle_shelf", "inn_settle", "inn_card_table", "inn_stall", "inn_anchor", "inn_slate", "inn_window_box",
            "table", "bench", "chair", "stool", "bed", "cot", "coffer", "washstand", "wardrobe", "mirror", "bathtub", "rug", "side_table", "fireplace",
            "tun", "keg", "wine_rack", "bread_oven", "spit", "cooking_pot", "larder", "hanging_food", "worktable", "sacks", "crate", "tableware",
            "market_tavern_counter", "market_keg_rack", "hay", "hay_rack", "trough", "mounting_block", "melee_weapon_rack", "melee_hall_bench", "melee_trophy",
            "melee_shield_wall", "melee_tally_board", "melee_pell", "melee_ring_post", "melee_ring_rope", "melee_ring_corner", "melee_water_barrel",
            "harp", "music_stand", "chess_table", "garden_bench", "flower_bed", "trellis", "bird_bath", "sundial", "well", "beehive", "urn",
            "order_rail", "privy", "wheelbarrow", "dog_bed"};

    // the inns' own materials (the kit's are all under 32, the East Craft Market's 40..47): a fruit or shade tree's log and leaves
    static final int TLOG = 48, TLEAF = 49;
    static final String[] WOODS = {"linden", "pear", "chestnut"};

    /** An inn: its key, its name (on the sign), its plan level, its house of the kit and where it stands (origin, turn), its sign's motif. */
    record Inn(String key, String name, int level, House house, int ox, int oz, int rot, int sign) {}

    /** Every house is fourteen deep: the taproom lz 1..8, the partition 9, the back rooms 10..12, the back wall 13. */
    static final int D = 14;

    static final Inn ANCHOR = new Inn("anchor", "The Salt Anchor", 0, new House("salt anchor", 0, 18, false, 1, false, 1, UMBER, 0, true, 1, true, false, 61), 38, 251, 3, 0);
    static final Inn COACH = new Inn("coach", "The Coach and Horses", 0, new House("coach and horses", 0, 27, false, 2, false, 2, RED, 1, false, 2, false, false, 62), -57, 438, 2, 1);
    static final Inn SWORDS = new Inn("swords", "The Crossed Swords", 6, new House("crossed swords", 0, 16, false, 1, true, 2, UMBER, 2, true, 1, false, true, 64), -511, 223, 1, 2);
    static final Inn PEAR = new Inn("pear", "The Golden Pear", 6, new House("golden pear", 0, 20, false, 2, false, 1, RED, 3, true, 1, true, false, 66), 436, -97, 3, 3);
    static final List<Inn> INNS = List.of(ANCHOR, COACH, SWORDS, PEAR);

    /** The coaching inn's stable range across the yard's north, and the fighters' stable shed at the horse yard's west. */
    static final House COACH_STABLE = new House("coach stable", 0, 23, false, 0, false, 1, RED, 1, false, 0, false, false, 63);
    static final int[] COACH_STABLE_AT = {-60, 409, 2};
    static final House SWORDS_STABLE = new House("swords stable", 0, 12, false, 0, false, 1, UMBER, 2, false, 0, false, false, 65);
    static final int[] SWORDS_STABLE_AT = {-536, 225, 1};
    static final int STABLE_D = 7, SHED_D = 6;

    /** Where the stair hall begins in each inn (k1: its west partition; the flight runs k1 + 1 .. k1 + 4 along the back, the landing at k1 + 5, the hall's east partition k1 + 6). */
    static int k1(Inn inn) {
        return switch (inn.key()) {
            case "anchor" -> 6;
            case "coach" -> 5;
            case "swords" -> 5;
            default -> 7;
        };
    }

    /** The front rooms' partitions upstairs (local x). */
    static int[] fronts(Inn inn) {
        return switch (inn.key()) {
            case "anchor" -> new int[] {5, 9, 13};
            case "coach" -> new int[] {5, 10, 14, 19, 23};
            case "swords" -> new int[] {6, 11};
            default -> new int[] {5, 10, 15};
        };
    }

    /** The back rooms upstairs: their partitions (local x) east of the stair hall. */
    static int[] backs(Inn inn) {
        return inn == COACH ? new int[] {11, 17, 22} : new int[] {k1(inn) + 6};
    }

    private CapitalInnShape() {}

    /** World x, z of an inn house's local cell (as the kit's wx and wz). */
    static int[] at(House h, int ox, int oz, int rot, int lx, int lz) {
        int x = h.doorRight() ? h.w() - 1 - lx : lx;
        return switch (rot) {
            case 0 -> new int[] {ox + x, oz + lz};
            case 1 -> new int[] {ox - lz, oz + x};
            case 2 -> new int[] {ox - x, oz - lz};
            default -> new int[] {ox + lz, oz - x};
        };
    }

    static int[] at(Inn inn, int lx, int lz) {
        return at(inn.house(), inn.ox(), inn.oz(), inn.rot(), lx, lz);
    }

    /** A local facing of an inn's house turned to the world's. */
    static int face(Inn inn, int f) {
        if (inn.house().doorRight() && (f == E || f == W)) f ^= 2;
        return (f + inn.rot()) & 3;
    }

    /** The plan box of an inn's house with its roof (a cell over all round). */
    static int[] box(House h, int ox, int oz, int rot, int d) {
        int[] a = at(h, ox, oz, rot, -2, -4), b = at(h, ox, oz, rot, h.w() + 1, d + 1);
        return new int[] {Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[0], b[0]), Math.max(a[1], b[1])};
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        for (Inn inn : INNS) {
            int[] b = box(inn.house(), inn.ox(), inn.oz(), inn.rot(), D);
            l.add(new Piece("inns " + inn.key() + " house", b[0], b[1], b[2], b[3], s -> {
                s.lit = 9; // an inn's windows all glow at night
                s.house(inn.house(), inn.ox(), inn.oz(), inn.rot(), D, x -> new Build(x, inn).inn());
            }));
        }
        int[] b = box(COACH_STABLE, COACH_STABLE_AT[0], COACH_STABLE_AT[1], COACH_STABLE_AT[2], STABLE_D);
        l.add(new Piece("inns coach stables", b[0], b[1], b[2], b[3],
                s -> s.house(COACH_STABLE, COACH_STABLE_AT[0], COACH_STABLE_AT[1], COACH_STABLE_AT[2], STABLE_D, x -> new Build(x, COACH).stables(5, true))));
        b = box(SWORDS_STABLE, SWORDS_STABLE_AT[0], SWORDS_STABLE_AT[1], SWORDS_STABLE_AT[2], SHED_D);
        l.add(new Piece("inns swords stable", b[0], b[1], b[2], b[3],
                s -> s.house(SWORDS_STABLE, SWORDS_STABLE_AT[0], SWORDS_STABLE_AT[1], SWORDS_STABLE_AT[2], SHED_D, x -> new Build(x, SWORDS).stables(3, false))));
        return l;
    }

    /** A room of an inn, for the tests: its name, its local box and the floor it stands on (y of the floor block). */
    record Room(Inn inn, String name, int x0, int z0, int x1, int z1, int y) {}

    /** Every room of every inn (taproom, kitchen, stair hall, store, cellar, each guest room, the corridors, the stables). */
    static List<Room> rooms() {
        List<Room> l = new ArrayList<>();
        for (Inn inn : INNS) {
            int w = inn.house().w(), k1 = k1(inn), k2 = k1 + 6;
            if (inn == COACH) {
                l.add(new Room(inn, "coffee room", 1, 1, 10, 8, 0));
                l.add(new Room(inn, "taproom", 16, 1, 26, 8, 0));
                l.add(new Room(inn, "booking office", 1, 10, 4, 12, 0));
                l.add(new Room(inn, "stair hall", 6, 10, 10, 11, 0));
                l.add(new Room(inn, "kitchen", 16, 10, 20, 12, 0));
                l.add(new Room(inn, "store", 22, 10, 26, 12, 0));
                l.add(new Room(inn, "carriage way", 12, 0, 14, 13, 0));
            } else {
                l.add(new Room(inn, "taproom", 1, 1, w - 2, 8, 0));
                l.add(new Room(inn, "kitchen", 1, 10, k1 - 1, 12, 0));
                l.add(new Room(inn, "stair hall", k1 + 1, 10, k2 - 1, 11, 0));
                l.add(new Room(inn, "store", k2 + 1, 10, w - 2, 12, 0));
            }
            if (cellar(inn) != null) {
                int[] c = cellar(inn);
                l.add(new Room(inn, "cellar", c[0], c[1], c[2], c[3], -5));
            }
            for (int s = 0; s < inn.house().storeys(); s++) {
                int y = 5 + 4 * s, zf = -Math.min(s + 1, inn.house().jetty()) + 1;
                l.add(new Room(inn, "corridor " + s, 1, 7, w - 2, 7, y));
                int[] fr = fronts(inn);
                int x0 = 1;
                for (int i = 0; i <= fr.length; i++) {
                    int x1 = i < fr.length ? fr[i] - 1 : w - 2;
                    l.add(new Room(inn, "front room " + s + "." + i, x0, zf, x1, 5, y));
                    x0 = x1 + 2;
                }
                l.add(new Room(inn, "back room " + s + ".0", 1, 9, k1 - 1, 12, y));
                int[] bk = backs(inn);
                for (int i = 0; i < bk.length; i++) {
                    int xa = bk[i] + 1, xb = i + 1 < bk.length ? bk[i + 1] - 1 : w - 2;
                    l.add(new Room(inn, "back room " + s + "." + (i + 1), xa, 9, xb, 12, y));
                }
            }
        }
        return l;
    }

    /** An inn's cellar (local box under the store and the taproom's back), or null. */
    static int[] cellar(Inn inn) {
        int w = inn.house().w(), k2 = k1(inn) + 6;
        return inn == ANCHOR || inn == PEAR ? new int[] {k2 - 4, 2, w - 2, 12} : null;
    }

    // ------------------------------------------------------------------------------------------------ the builder

    /** Builds one house of the kit's from the inside: walls between the rooms, doors, stairs, and what is set in each room. */
    static final class Build {
        final CapitalCraftsShape s;
        final Inn inn;
        final House h;
        final int w, tint, pl;

        Build(CapitalCraftsShape s, Inn inn) {
            this.s = s;
            this.inn = inn;
            this.h = inn.house();
            this.w = s.width();
            this.tint = inn.house().tint();
            this.pl = inn == SWORDS || inn == COACH ? 1 : 0;
        }

        void p(int lx, int y, int lz, int code) {
            s.p(lx, y, lz, code);
        }

        void fp(String what, int lx, int y, int lz, int f, int part, int hold) {
            s.fp(what, lx, y, lz, f, part, hold);
        }

        void one(String what, int lx, int y, int lz, int f) {
            s.fp(what, lx, y, lz, f, 0, STANDS);
        }

        void tall(String what, int lx, int y, int lz, int f, int hold) {
            s.tall(what, lx, y, lz, f, hold);
        }

        /** A run of n cells from (lx, lz) along local x or z, its ends as the models have them for the facing. */
        void run(String what, int lx, int y, int lz, int n, boolean alongX, int f, int hold) {
            int wf = s.f(f);
            int a = alongX ? s.wx(lx, lz) + s.wz(lx, lz) : s.wx(lx, lz) + s.wz(lx, lz), b = alongX ? s.wx(lx + 1, lz) + s.wz(lx + 1, lz) : s.wx(lx, lz + 1) + s.wz(lx, lz + 1);
            boolean rising = b > a, lowFirst = wf == N || wf == E;
            for (int i = 0; i < n; i++) {
                int k = rising == lowFirst ? i : n - 1 - i;
                fp(what, alongX ? lx + i : lx, y, alongX ? lz : lz + i, f, n == 1 ? 0 : k == 0 ? 1 : k == n - 1 ? 3 : 2, hold);
            }
        }

        int wall(int along, int y, int base, int axis) {
            return s.timber(tint, 0, along, 3 - Math.floorMod(y - base, 4), axis);
        }

        /** A framed partition along local x at lz from x0 to x1, y0..y1, doors (two high) at the x given. */
        void partX(int lz, int x0, int x1, int y0, int y1, int... doors) {
            for (int x = x0; x <= x1; x++) {
                boolean door = false;
                for (int dx : doors) door |= dx == x;
                for (int y = y0; y <= y1; y++) {
                    if (door && y < y0 + 2) p(x, y, lz, c(DOOR, s.f(S), y - y0, (x & 1)));
                    else p(x, y, lz, door && y == y0 + 2 ? s.beam(1) : wall(x, y, y0, 1));
                }
            }
        }

        void partZ(int lx, int z0, int z1, int y0, int y1, int... doors) {
            for (int z = z0; z <= z1; z++) {
                boolean door = false;
                for (int dz : doors) door |= dz == z;
                for (int y = y0; y <= y1; y++) {
                    if (door && y < y0 + 2) p(lx, y, z, c(DOOR, s.f(E), y - y0, (z & 1)));
                    else p(lx, y, z, door && y == y0 + 2 ? s.beam(2) : wall(z, y, y0, 2));
                }
            }
        }

        /** A door in an outer wall at (lx, lz), its head over it (stone or beam). */
        void outerDoor(int lx, int lz, int f, boolean stone) {
            p(lx, 1, lz, c(DOOR, s.f(f), 0, 0));
            p(lx, 2, lz, c(DOOR, s.f(f), 1, 0));
            p(lx, 3, lz, stone ? COPING : s.beam(1));
            p(lx, 0, lz, COPING);
        }

        /** A flight of n steps from (lx, y0, lz) along local x by dx, each a step up; planks under each step down to the floor below. */
        void flight(int lx, int y0, int lz, int dx, int n, int floor) {
            for (int i = 0; i < n; i++) {
                int x = lx + dx * i, y = y0 + i;
                p(x, y, lz, s.stairW(dx > 0 ? E : W, false, pl == 1));
                for (int yy = floor + 1; yy < y; yy++) p(x, yy, lz, c(PLANK, pl));
            }
        }

        void hung(int lx, int y, int lz) {
            fp("market_lantern", lx, y, lz, N, 1, HUNG);
        }

        /** A lantern on a wall at (lx, y, lz), looking f (the wall behind it). */
        void sconce(int lx, int y, int lz, int f) {
            fp("market_wall_lantern", lx, y, lz, f, 0, LEANS);
        }

        /** A fireplace of three cells at (cx, lz +- 1 or cx +- 1, lz) against a wall, looking f into the room, a brick breast behind it and its stack up through the roof. */
        void fireplace(int cx, int cz, int f, boolean stack) {
            int wf = s.f(f);
            int[] ccw = DIR[(wf + 3) & 3];
            int bx = cx - DIR[f][0], bz = cz - DIR[f][1]; // the wall cell behind, local
            boolean alongX = f == N || f == S;
            for (int k = -1; k <= 1; k++) {
                int lx = alongX ? cx + k : cx, lz = alongX ? cz : cz + k;
                int wx = s.wx(lx, lz), wz = s.wz(lx, lz), cwx = s.wx(cx, cz), cwz = s.wz(cx, cz);
                int part = k == 0 ? 1 : (wx - cwx == ccw[0] && wz - cwz == ccw[1]) ? 0 : 2;
                fp("fireplace", lx, 1, lz, f, part, LEANS);
                fp("fireplace", lx, 2, lz, f, 3, LEANS);
                for (int y = 1; y <= 4; y++) p(alongX ? bx + k : bx, y, alongX ? bz : bz + k, BRICK);
            }
            if (stack) s.chimney(bx, bz, 1);
        }

        /** The joists under the ceiling (y 4) across the room along local x at the z given, from x0 to x1. */
        void joists(int x0, int x1, int... zs) {
            for (int z : zs) for (int x = x0; x <= x1; x++) p(x, 4, z, s.beam(1));
        }

        // -------------------------------------------------------------------------------------------- the house

        void inn() {
            int k1 = k1(inn), k2 = k1 + 6;
            if (inn == COACH) coachGround();
            else {
                partX(9, 1, w - 2, 1, 4, k1 - 2, k1 + 3, k2 + 2);
                partZ(k1, 10, 12, 1, 4);
                partZ(k2, 10, 12, 1, 4);
                outerDoor(k1 - 1, 13, S, h.stone());
                flight(k1 + 1, 1, 12, 1, 4, 0);
                p(k1 + 3, 5, 12, AIR);
                p(k1 + 4, 5, 12, AIR);
                hung(k1 + 2, 4, 10);
                kitchen(1, k1 - 1, k1 - 2, k1 - 1);
                store(k2 + 1, w - 2, k2 + 2, -1);
                switch (inn.key()) {
                    case "anchor" -> anchorTaproom();
                    case "swords" -> swordsTaproom();
                    default -> pearTaproom();
                }
            }
            if (CapitalInnShape.cellar(inn) != null) cellar(CapitalInnShape.cellar(inn));
            for (int st = 0; st < h.storeys(); st++) storey(st);
            sign();
            front();
        }

        /** The inn's sign on a wrought-iron bracket out from the upper wall, beside the door; a lantern over the door and either side of it. */
        void sign() {
            int door = door();
            int sx = inn == COACH ? 17 : inn == SWORDS ? 9 : inn == ANCHOR ? 13 : 6;
            fp("inn_sign", sx, 6, -2, N, inn.sign(), LEANS);
            sconce(door - 1, 3, -1, N);
            sconce(door, 3, -1, N);
            sconce(door + 1, 3, -1, N);
            if (inn == COACH) {
                sconce(4, 3, -1, N);
                sconce(6, 3, -1, N);
            }
        }

        int door() {
            return inn == COACH ? 21 : inn == SWORDS ? 4 : inn == ANCHOR ? 8 : 10;
        }

        int tile(boolean slab, int up, boolean top) {
            return slab ? c(TSLAB, h.roof(), top ? 1 : 0) : c(TSTAIR, h.roof(), s.f(up), top ? 1 : 0);
        }

        /** What makes each front an inn's: the Salt Anchor's lean-to porch with its bench, the Coach and Horses' bay over the arch and its gallery to the yard, the Crossed Swords' gabled porch with the shields, the Golden Pear's oriel with its window boxes. */
        void front() {
            int d = door();
            for (int x = 3; x < w - 2; x += 4) if (inn != COACH || x < 11 || x > 15) hung(x, 4, 1); // lanterns along the front windows, so the taproom glows from the street
            if (inn == ANCHOR) {
                for (int x : new int[] {d - 3, d + 3}) {
                    for (int y = 1; y <= 3; y++) p(x, y, -3, s.beam(0));
                    p(x, 0, -3, COPING);
                }
                for (int x = d - 4; x <= d + 4; x++) {
                    p(x, 4, -3, tile(false, S, false)); // the lean-to's tiles, falling outward
                    p(x, 4, -2, tile(true, S, true));
                    p(x, 4, -1, tile(true, S, true));
                }
                run("street_bench", d - 2, 1, -1, 2, true, N, STANDS);
                one("street_barrels", d + 2, 1, -1, N);
            } else if (inn == COACH) {
                for (int y = 5; y <= 8; y++) for (int z = -3; z <= -2; z++) for (int x = 10; x <= 14; x++) { // the bay over the arch, two deep, under the upper jetty
                    boolean post = x == 10 || x == 14, edge = y == 5 || y == 8;
                    int code = edge ? (y == 5 && !post ? c(PLANK, 1) : s.beam(1))
                            : post ? (z == -3 ? s.beam(0) : s.casement(x == 10 ? W : E, x + y, y == 7))
                            : z == -3 ? s.casement(N, x * 3 + y, y == 7) : AIR;
                    p(x, y, z, code);
                }
                for (int x = 11; x <= 13; x++) for (int y = 6; y <= 7; y++) p(x, y, -1, AIR); // the room opens into it
                for (int x = 10; x <= 14; x++) p(x, 9, -3, tile(true, N, false));
                for (int x : new int[] {10, 12, 14}) p(x, 4, -3, c(CORBEL, s.f(N)));
                for (int x = 1; x < w - 1; x++) { // the gallery along the yard side, on corbels
                    if (x >= 11 && x <= 15) continue;
                    p(x, 5, 14, c(PLANK, 1));
                    if (x % 3 == 1) p(x, 4, 14, c(CORBEL, s.f(S)));
                }
                run("order_rail", 1, 6, 14, 10, true, S, STANDS);
                run("order_rail", 16, 6, 14, w - 17, true, S, STANDS);
            } else if (inn == SWORDS) {
                int x0 = d - 2, x1 = d + 2;
                for (int x : new int[] {x0, x1}) {
                    for (int y = 1; y <= 3; y++) p(x, y, -3, s.beam(0));
                    p(x, 0, -3, COPING);
                }
                for (int z = -3; z <= -2; z++) { // a gabled roof, ridge running out from the wall
                    p(x0, 4, z, tile(false, E, false));
                    p(x0 + 1, 4, z, s.beam(2));
                    p(x0 + 1, 5, z, tile(false, E, false));
                    p(d, 5, z, s.beam(2));
                    p(d, 6, z, tile(true, N, false));
                    p(x1 - 1, 4, z, s.beam(2));
                    p(x1 - 1, 5, z, tile(false, W, false));
                    p(x1, 4, z, tile(false, W, false));
                }
                fp("melee_shield_wall", d, 5, -4, N, 1, LEANS); // the shields on the gable's face
                fp("melee_shield_wall", x0 + 1, 4, -4, N, 0, LEANS);
                fp("melee_shield_wall", x1 - 1, 4, -4, N, 2, LEANS);
            } else {
                for (int y = 5; y <= 12; y++) for (int x = d; x <= d + 5; x++) { // the oriel up two floors, over the door
                    boolean post = x == d || x == d + 5, edge = y == 5 || y == 8 || y == 9 || y == 12;
                    p(x, y, -2, edge ? (post || y == 8 || y == 12 ? s.beam(1) : c(PLANK, 0)) : post ? s.beam(0) : s.casement(N, x * 5 + y, y == 7 || y == 11));
                    if (!post && !edge) p(x, y, -1, AIR);
                }
                for (int x = d; x <= d + 5; x++) p(x, 13, -2, tile(true, N, false));
                for (int x : new int[] {d, d + 2, d + 3, d + 5}) p(x, 4, -2, c(CORBEL, s.f(N)));
                for (int x = d + 1; x <= d + 4; x++) {
                    fp("inn_window_box", x, 5, -3, N, (x + 1) % 2, LEANS);
                    fp("inn_window_box", x, 9, -3, N, x % 2, LEANS);
                }
            }
        }

        /** The kitchen from x0 to x1 (lz 10..12): the oven, the spit and the pot against the back wall under a brick breast and stack, the worktable, the larder, food hung from the joists. */
        void kitchen(int x0, int x1, int door, int backDoor) {
            int mid = (x0 + x1) / 2, cx = Math.abs(backDoor - mid) > 1 ? mid : backDoor <= mid ? backDoor + 2 : backDoor - 2; // the hearth clear of the back door
            for (int y = 1; y <= 4; y++) for (int x = cx - 1; x <= cx + 1; x++) p(x, y, 13, BRICK);
            s.chimney(cx, 13, 1);
            one("bread_oven", cx, 1, 12, N);
            one("spit", cx - 1, 1, 12, N);
            one("cooking_pot", cx + 1, 1, 12, N);
            for (int x = x0; x <= x1; x++) for (int z = 10; z <= 12; z++) p(x, 0, z, c(FLAG, 1));
            int wt = door == x0 ? x0 + 1 : x0;
            run("worktable", wt, 1, 10, 2, true, S, STANDS);
            fp("larder", x0, 1, 11, E, 0, LEANS);
            fp("larder", x0, 2, 11, E, 0, LEANS);
            if (x1 != door && x1 > wt + 1) one("sacks", x1, 1, 10, W);
            fp("hanging_food", x0 + 1, 4, 11, N, 0, HUNG);
            fp("hanging_food", x1 - 1, 4, 11, E, 0, HUNG);
            hung(cx, 4, 10);
        }

        /** The store from x0 to x1 (lz 10..12): crates, sacks and barrels round the walls, the door's way kept clear. */
        void store(int x0, int x1, int door, int backDoor) {
            boolean down = CapitalInnShape.cellar(inn) != null;
            for (int x = x0; x <= x1; x++) {
                if (x == door || x == backDoor) continue;
                if (!(down && x >= x1 - 1)) one(x % 3 == 0 ? "crate" : x % 3 == 1 ? "sacks" : "keg", x, 1, 12, N);
                if (x == x0) one("street_barrels", x, 1, 10, E);
            }
            if (!down) {
                one("crate", x1, 2, 12, N);
                fp("market_shelf", x1, 1, 11, W, 0, LEANS);
                fp("market_shelf", x1, 2, 11, W, 1, LEANS);
            }
            hung(door, 4, 11);
        }

        /** The cellar under the house (local box, floor y -5): ashlar round it, flagged, its stair down from the store's back row, casks, kegs and racks round it, lanterns. */
        void cellar(int[] c) {
            int x0 = c[0], z0 = c[1], x1 = c[2], z1 = c[3];
            for (int x = x0 - 1; x <= x1 + 1; x++)
                for (int z = z0 - 1; z <= z1 + 1; z++)
                    for (int y = -5; y <= -1; y++) {
                        boolean edge = x < x0 || x > x1 || z < z0 || z > z1;
                        p(x, y, z, edge ? c(ASHLAR, y == -5 ? 1 : 0) : y == -5 ? c(FLAG, (x + z) % 5 == 0 ? 1 : 0) : AIR);
                    }
            for (int i = 0; i < 4; i++) { // down from (x1, lz 11) westward
                int x = x1 - i;
                p(x, -1 - i, 11, s.stairW(E, false, false));
                for (int y = -4; y < -1 - i; y++) p(x, y, 11, c(ASHLAR, 0));
            }
            p(x1, 0, 11, AIR);
            p(x1 - 1, 0, 11, AIR);
            for (int x = x0; x <= x1; x++) { // casks along the far wall, racks along the back
                if (x % 2 == 0) {
                    fp("tun", x, -4, z0, S, 1, STANDS);
                    fp("tun", x, -3, z0, S, 2, FREE);
                } else one("keg", x, -4, z0, S);
            }
            for (int z = z0 + 2; z <= z1 - 3; z += 1) {
                if (inn == PEAR) fp("wine_rack", x0, -4, z, E, 0, LEANS);
                else one(z % 2 == 0 ? "market_keg_rack" : "keg", x0, -4, z, E);
            }
            for (int x = x0; x <= x1 - 5; x++) one(x % 2 == 0 ? "crate" : "sacks", x, -4, z1, N);
            if (inn == PEAR) for (int x = x0 + 2; x <= x1 - 2; x += 3) fp("wine_rack", x, -4, z0 + 3, S, 0, STANDS);
            else for (int x = x0 + 2; x <= x1 - 2; x += 3) one("keg", x, -4, z0 + 3, S);
            for (int x = x0 + 1; x <= x1 - 1; x += 3) for (int z = z0 + 1; z <= z1 - 1; z += 3) if (!(z >= 10 && x >= x1 - 4)) hung(x, -1, z);
            sconce(x1, -3, z0 + 6, W);
            hung(x1, -1, z1);
        }

        // -------------------------------------------------------------------------------------------- the taprooms

        /** Benches either side of a table of n along x at (lx, lz): the benches look at it. */
        void tableWithBenches(int lx, int lz, int n, String bench) {
            run("table", lx, 1, lz, n, true, N, STANDS);
            run(bench, lx, 1, lz - 1, n, true, S, STANDS);
            run(bench, lx, 1, lz + 1, n, true, N, STANDS);
        }

        /** The bar along lz 6 from x0 for n cells (its front to the room), the keeper's way behind it, kegs and bottle shelves against the partition (the store door's cell kept clear). */
        void bar(int x0, int n, int skip) {
            run("market_tavern_counter", x0, 1, 6, n, true, N, STANDS);
            for (int x = x0; x <= x0 + n; x++) {
                if (x == skip || x > w - 2) continue;
                if (x % 2 == 1) tall("inn_bottle_shelf", x, 1, 8, N, LEANS);
                else one(x % 4 == 0 ? "market_keg_rack" : "keg", x, 1, 8, N);
            }
        }

        /** The Salt Anchor's taproom: a sailors' alehouse, low and smoky, the bar on the north, the hearth on the south wall with a settle, long tables, the card table, anchors and nets on the walls. */
        void anchorTaproom() {
            outerDoor(8, 0, N, true);
            joists(1, w - 2, 3, 6);
            fireplace(1, 4, E, true);
            run("inn_settle", 3, 1, 3, 3, false, W, STANDS);
            tableWithBenches(6, 2, 2, "bench");
            tableWithBenches(11, 2, 2, "bench");
            tableWithBenches(6, 6, 2, "street_bench");
            run("table", 10, 1, 6, 1, true, N, STANDS);
            fp("tableware", 10, 2, 6, N, 0, STANDS);
            one("market_stool", 10, 1, 5, S);
            fp("tableware", 6, 2, 2, N, 1, STANDS);
            fp("tableware", 12, 2, 2, E, 3, STANDS);
            fp("tableware", 7, 2, 6, W, 3, STANDS);
            one("inn_card_table", 3, 1, 7, N);
            one("market_stool", 2, 1, 7, E);
            bar(13, 4, 14);
            fp("inn_slate", 17, 3, 8, N, 0, LEANS);
            fp("inn_anchor", 4, 2, 1, S, 0, LEANS);
            fp("inn_anchor", 1, 2, 7, E, 1, LEANS);
            tall("eastmarket_net_rack", 15, 1, 1, S, LEANS);
            one("street_barrels", 17, 1, 1, S);
            one("street_barrels", 16, 1, 1, S);
            for (int x : new int[] {4, 9, 14}) hung(x, 3, 3);
            for (int x : new int[] {4, 9, 15}) hung(x, 3, 6);
        }

        /** The Crossed Swords' taproom: a fighters' and horsemen's tavern, a long feasting table, trophies, shields and racks round the walls, the tally of bouts, the dicing table. */
        void swordsTaproom() {
            outerDoor(4, 0, N, true);
            joists(1, w - 2, 3, 6);
            fireplace(1, 4, E, true);
            tableWithBenches(5, 3, 5, "melee_hall_bench");
            run("table", 5, 1, 6, 4, true, N, STANDS);
            run("bench", 5, 1, 7, 4, true, N, STANDS);
            for (int x = 5; x <= 9; x += 2) fp("tableware", x, 2, 3, N, x % 4 == 1 ? 1 : 3, STANDS);
            fp("tableware", 6, 2, 6, N, 0, STANDS);
            one("inn_card_table", 2, 1, 7, N);
            bar(11, 4, 13);
            fp("melee_tally_board", 15, 3, 8, N, 0, LEANS);
            fp("melee_trophy", 4, 3, 1, S, 0, LEANS);
            fp("melee_trophy", 8, 3, 1, S, 1, LEANS);
            fp("melee_trophy", 12, 3, 1, S, 2, LEANS);
            fp("melee_shield_wall", 15, 3, 2, W, 0, LEANS);
            fp("melee_shield_wall", 15, 3, 4, W, 1, LEANS);
            fp("melee_shield_wall", 1, 3, 6, E, 2, LEANS);
            tall("melee_weapon_rack", 15, 1, 5, W, LEANS);
            fp("inn_slate", 10, 3, 8, N, 0, LEANS);
            for (int x : new int[] {3, 8, 13}) hung(x, 3, 3);
            for (int x : new int[] {3, 8, 13}) hung(x, 3, 6);
        }

        /** The Golden Pear's dining room: a quieter, better inn, chairs at small tables set with ware, the chess table, the minstrel's corner with the harp, a rug before the hearth, a short bar. */
        void pearTaproom() {
            outerDoor(10, 0, N, true);
            joists(1, w - 2, 3, 6);
            fireplace(1, 4, E, true);
            for (int z = 3; z <= 5; z++) for (int x = 2; x <= 3; x++) fp("rug", x, 1, z, E, z == 4 ? 1 : 2, STANDS);
            one("chair", 4, 1, 3, W);
            one("chair", 4, 1, 5, W);
            for (int[] t : new int[][] {{6, 2}, {12, 2}, {6, 6}, {12, 6}}) {
                run("table", t[0], 1, t[1], 2, true, N, STANDS);
                for (int x = t[0]; x <= t[0] + 1; x++) {
                    one("chair", x, 1, t[1] - 1, S);
                    if (t[1] + 1 < 8 || x != t[0]) one("chair", x, 1, t[1] + 1, N);
                    fp("tableware", x, 2, t[1], x == t[0] ? E : W, x == t[0] ? 2 : 0, STANDS);
                }
            }
            one("chess_table", 9, 1, 3, N);
            one("chair", 9, 1, 2, S);
            one("chair", 9, 1, 4, N);
            one("harp", 2, 1, 7, E);
            one("music_stand", 3, 1, 8, N);
            bar(15, 4, 15);
            fp("inn_slate", 19, 3, 8, N, 0, LEANS);
            tall("wardrobe", 19, 1, 2, W, LEANS);
            one("side_table", 19, 1, 4, W);
            fp("tableware", 19, 2, 4, W, 2, STANDS);
            for (int x : new int[] {4, 10, 16}) hung(x, 3, 3);
            for (int x : new int[] {4, 10, 16}) hung(x, 3, 6);
        }

        /**
         * The Coach and Horses' ground floor: the carriage way through the middle (lx 12..14) to the yard, the coffee room
         * for the coaches' passengers east of it with the booking office and the stairs behind, the taproom west of it with
         * the kitchen and the store behind; doors from the way into both.
         */
        void coachGround() {
            for (int z = 0; z <= 13; z++) {
                for (int x = 12; x <= 14; x++) {
                    p(x, 0, z, c(COBBLE, 2));
                    for (int y = 1; y <= 4; y++) p(x, y, z, AIR);
                }
                for (int x : new int[] {11, 15}) for (int y = 1; y <= 4; y++) p(x, y, z, z == 0 || z == 13 ? s.beam(0) : wall(z, y, 1, 2));
            }
            for (int z : new int[] {0, 13}) { // the way's mouths: a bressummer, its corners braced
                for (int x = 11; x <= 15; x++) p(x, 4, z, s.beam(1));
                p(12, 3, z, s.stairW(W, true, true));
                p(14, 3, z, s.stairW(E, true, true));
            }
            for (int z = 2; z <= 11; z += 3) for (int x = 12; x <= 14; x++) p(x, 4, z, s.beam(1));
            hung(13, 3, 2);
            hung(13, 3, 11);
            p(11, 1, 4, c(DOOR, s.f(E), 0, 0));
            p(11, 2, 4, c(DOOR, s.f(E), 1, 0));
            p(15, 1, 5, c(DOOR, s.f(E), 0, 1));
            p(15, 2, 5, c(DOOR, s.f(E), 1, 1));
            // the coffee room and the office and stairs behind it
            partX(9, 1, 10, 1, 4, 3, 8);
            partZ(5, 10, 12, 1, 4);
            flight(6, 1, 12, 1, 4, 0);
            p(8, 5, 12, AIR);
            p(9, 5, 12, AIR);
            hung(7, 4, 10);
            outerDoor(5, 0, N, false);
            joists(1, 10, 3, 6);
            fireplace(1, 4, E, true);
            run("inn_settle", 3, 1, 3, 3, false, W, STANDS);
            for (int[] t : new int[][] {{6, 2}, {6, 6}}) {
                run("table", t[0], 1, t[1], 3, true, N, STANDS);
                for (int x = t[0]; x <= t[0] + 2; x++) {
                    one("chair", x, 1, t[1] - 1, S);
                    if (x != 8 || t[1] != 6) one("chair", x, 1, t[1] + 1, N);
                }
                fp("tableware", t[0], 2, t[1], N, 0, STANDS);
                fp("tableware", t[0] + 2, 2, t[1], N, 2, STANDS);
            }
            fp("street_notice_board", 10, 1, 8, N, 0, LEANS); // the coaches' times, by the stairs
            fp("street_notice_board", 10, 2, 8, N, 1, LEANS);
            hung(3, 3, 3);
            hung(8, 3, 3);
            hung(3, 3, 6);
            hung(8, 3, 6);
            // the booking office: a desk, the strongbox, shelves of ledgers
            one("side_table", 2, 1, 11, E);
            one("chair", 1, 1, 11, E);
            fp("tableware", 2, 2, 11, E, 2, STANDS);
            one("market_strongbox", 4, 1, 12, N);
            tall("market_shelf", 1, 1, 12, N, LEANS);
            fp("inn_slate", 4, 2, 10, W, 0, LEANS);
            hung(2, 4, 10);
            // the taproom, the kitchen and the store
            partX(9, 16, 26, 1, 4, 18, 24);
            partZ(21, 10, 12, 1, 4);
            outerDoor(21, 0, N, false);
            outerDoor(17, 13, S, false);
            outerDoor(25, 13, S, false);
            joists(16, 26, 3, 6);
            fireplace(26, 4, W, true);
            tableWithBenches(17, 2, 2, "bench");
            tableWithBenches(21, 2, 2, "bench");
            tableWithBenches(17, 6, 2, "street_bench");
            fp("tableware", 17, 2, 2, N, 1, STANDS);
            fp("tableware", 22, 2, 2, N, 3, STANDS);
            fp("tableware", 18, 2, 6, N, 0, STANDS);
            run("market_tavern_counter", 21, 1, 6, 4, true, N, STANDS);
            for (int x = 21; x <= 25; x++) {
                if (x == 24) continue;
                if (x == 22 || x == 25) tall("inn_bottle_shelf", x, 1, 8, N, LEANS);
                else one(x == 21 ? "market_keg_rack" : "keg", x, 1, 8, N);
            }
            one("inn_card_table", 24, 1, 3, N);
            fp("inn_slate", 16, 3, 8, N, 0, LEANS);
            for (int x : new int[] {17, 21, 25}) {
                hung(x, 3, 3);
                hung(x, 3, 6);
            }
            kitchen(16, 20, 18, 17);
            store(22, 26, 24, 25);
        }

        // -------------------------------------------------------------------------------------------- upstairs

        /** Storey st: the corridor between the front rooms and the back ones, the stair hall open to it, the flight up, the rooms each furnished. */
        void storey(int st) {
            int y = 5 + 4 * st, k1 = k1(inn), zf = -Math.min(st + 1, h.jetty()) + 1;
            int[] fr = fronts(inn), bk = backs(inn);
            // the front rooms: their partitions, a door each from the corridor
            List<int[]> front = new ArrayList<>();
            int x0 = 1;
            for (int i = 0; i <= fr.length; i++) {
                int x1 = i < fr.length ? fr[i] - 1 : w - 2;
                front.add(new int[] {x0, x1});
                if (i < fr.length) partZ(fr[i], zf, 5, y + 1, y + 3);
                x0 = x1 + 2;
            }
            int[] fd = new int[front.size()];
            for (int i = 0; i < front.size(); i++) fd[i] = front.get(i)[0] + (front.get(i)[1] - front.get(i)[0] >= 2 ? 1 : 0);
            partX(6, 1, w - 2, y + 1, y + 3, fd);
            // the back: the first room west of the stair hall, the hall open to the corridor, the rooms east of it
            List<int[]> back = new ArrayList<>();
            back.add(new int[] {1, k1 - 1});
            partZ(k1, 9, 12, y + 1, y + 3);
            for (int i = 0; i < bk.length; i++) {
                partZ(bk[i], 9, 12, y + 1, y + 3);
                back.add(new int[] {bk[i] + 1, i + 1 < bk.length ? bk[i + 1] - 1 : w - 2});
            }
            int bd0 = k1 - 2;
            partX(8, 1, k1 - 1, y + 1, y + 3, bd0);
            List<Integer> bds = new ArrayList<>();
            for (int i = 1; i < back.size(); i++) bds.add(back.get(i)[0] + 1);
            partX(8, k1 + 6, w - 2, y + 1, y + 3, bds.stream().mapToInt(Integer::intValue).toArray());
            for (int x = k1 + 1; x <= k1 + 5; x++) p(x, y + 3, 8, s.beam(1)); // the hall's mouth: a beam over it
            // the stairs: the flight up from the ground arrives at (k1 + 5, lz 12) on the first storey; the next goes up westward along lz 10
            if (st == 0) {
                run("order_rail", k1 + 3, y + 1, 11, 2, true, S, STANDS);
                if (h.storeys() > 1) {
                    flight(k1 + 4, y + 1, 10, -1, 3, y);
                    p(k1 + 3, y + 4, 10, AIR);
                    p(k1 + 2, y + 4, 10, AIR);
                }
            } else {
                run("order_rail", k1 + 2, y + 1, 9, 2, true, N, STANDS);
                run("order_rail", k1 + 2, y + 1, 11, 2, true, S, STANDS);
            }
            hung(k1 + 5, y + 3, 9);
            // the corridor's lanterns and a runner here and there
            for (int x = 2; x <= w - 3; x += 5) hung(x, y + 3, 7);
            // the rooms
            for (int i = 0; i < front.size(); i++) room(front.get(i)[0], zf, front.get(i)[1], 5, y, S, fd[i], st * 10 + i);
            for (int i = 0; i < back.size(); i++) {
                int[] b = back.get(i);
                if (b[1] < b[0]) continue;
                if (st == 0 && i == 0) keeperRoom(b[0], 9, b[1], 12, y, bd0);
                else room(b[0], 9, b[1], 12, y, N, i == 0 ? bd0 : bds.get(i - 1), st * 10 + 5 + i);
            }
        }

        /**
         * A guest room x0..x1, z0..z1 on floor y, its door on side ds (S: the corridor south of it, N: north) at column dx:
         * a bed (or cots) with its head to the far wall away from the door, a chest at its foot, the washstand, a stool or chair,
         * in the better inns a wardrobe, a rug and a mirror, a lantern from the ceiling.
         */
        void room(int x0, int z0, int x1, int z1, int y, int ds, int dx, int n) {
            int far = ds == S ? z0 : z1, step = ds == S ? 1 : -1, toFar = ds == S ? N : S, out = toFar ^ 2;
            int bx = Math.abs(dx - x0) <= Math.abs(dx - x1) ? x1 : x0, ox = bx == x0 ? x1 : x0, in = bx == x0 ? E : W;
            int depth = z1 - z0 + 1, width = x1 - x0 + 1, doorIn = ds == S ? z1 : z0;
            boolean cheap = inn == ANCHOR || inn == SWORDS, fine = inn == PEAR || inn == COACH && n % 3 == 0;
            String bed = cheap && n % 2 == 1 ? "cot" : "bed";
            fp(bed, bx, y + 1, far, toFar, 1, STANDS);
            fp(bed, bx, y + 1, far + step, toFar, 0, STANDS);
            if (cheap && width >= 4 && n % 2 == 1) { // a second cot beside the first
                int b2 = bx == x0 ? x0 + 2 : x1 - 2;
                if (b2 != dx) {
                    fp("cot", b2, y + 1, far, toFar, 1, STANDS);
                    fp("cot", b2, y + 1, far + step, toFar, 0, STANDS);
                }
            }
            if (depth >= 4) one("coffer", bx, y + 1, far + 2 * step, in);
            if (width >= 3) {
                fp("washstand", ox, y + 1, far, out, 0, STANDS);
                if (ox != dx || far + step != doorIn) one(fine ? "chair" : "stool", ox, y + 1, far + step, toFar);
            }
            if (fine && depth >= 5 && width >= 3) {
                if (ox != dx) tall("wardrobe", ox, y + 1, far + 3 * step, ox == x0 ? E : W, LEANS);
                fp("rug", (x0 + x1) / 2 == bx ? (x0 + x1 + 1) / 2 : (x0 + x1) / 2, y + 1, far + 2 * step, E, 1, STANDS);
                fp("mirror", ox, y + 2, far, out, 0, STANDS);
            }
            if (inn == PEAR && n == 11) { // the best room has a bath
                fp("bathtub", x0 + 2, y + 1, 3, N, 1, STANDS);
                fp("bathtub", x0 + 2, y + 1, 4, N, 0, STANDS);
            }
            hung((x0 + x1) / 2, y + 3, (z0 + z1) / 2);
        }

        /** The innkeeper's room at the back: his bed, the wardrobe, the strongbox with the takings, a desk and chair, a dog's bed. */
        void keeperRoom(int x0, int z0, int x1, int z1, int y, int dx) {
            int bx = dx - x0 <= x1 - dx ? x1 : x0, ox = bx == x0 ? x1 : x0;
            fp("bed", bx, y + 1, z1, S, 1, STANDS);
            fp("bed", bx, y + 1, z1 - 1, S, 0, STANDS);
            one("market_strongbox", bx, y + 1, z1 - 2, bx == x0 ? E : W);
            tall("wardrobe", ox, y + 1, z1, N, LEANS);
            if (x1 - x0 >= 2) {
                one("side_table", ox, y + 1, z1 - 2, ox == x0 ? E : W);
                one("chair", ox + (ox == x0 ? 1 : -1), y + 1, z1 - 2, ox == x0 ? W : E);
                fp("tableware", ox, y + 2, z1 - 2, N, 2, STANDS);
            }
            if (x1 - x0 >= 3) one("dog_bed", (x0 + x1) / 2, y + 1, z1, N);
            hung((x0 + x1) / 2, y + 3, (z0 + z1) / 2);
        }

        // -------------------------------------------------------------------------------------------- the stables

        /**
         * A stable range of n stalls three wide from local x 1 (posts between them), its front open over each stall under a
         * bressummer, inside a hay rack over a trough at the back of each, hay in the corner, the floor trodden; with a tack
         * room at the end (saddles, a door) when there is room.
         */
        void stables(int n, boolean tack) {
            int dd = inn == COACH ? STABLE_D : SHED_D;
            for (int x = 1; x < w - 1; x++) for (int z = 1; z < dd - 1; z++) p(x, 0, z, (x * 7 + z * 3) % 5 == 0 ? COARSE : TROD);
            for (int k = 0; k < n; k++) {
                int a = 1 + 4 * k;
                for (int x = a; x <= a + 2; x++) for (int y = 1; y <= 3; y++) p(x, y, 0, AIR);
                for (int y = 1; y <= 3; y++) p(a + 3, y, 0, s.beam(0));
                for (int x = a; x <= a + 2; x++) p(x, 4, 0, s.beam(1));
                if (k < n - 1 || tack) for (int z = 1; z <= dd - 3; z++) one("inn_stall", a + 3, 1, z, E);
                fp("hay_rack", a + 1, 2, dd - 2, N, 0, LEANS);
                run("trough", a, 1, dd - 2, 3, true, N, STANDS);
                one("hay", k % 2 == 0 ? a : a + 2, 1, 1, N);
                hung(a + 1, 4, 2);
            }
            if (tack) {
                int a = 1 + 4 * n;
                outerDoor(a + 1, 0, N, false);
                for (int x = a; x < w - 1; x++) fp("saddle_rack", x, 2, dd - 2, N, 0, LEANS);
                one("crate", w - 2, 1, 1, W);
                one("sacks", a, 1, 1, E);
                hung(a + 1, 4, 2);
            }
            sconce(0, 3, -1, N);
            sconce(w - 1, 3, -1, N);
        }
    }
}
