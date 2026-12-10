package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The catacombs under the Cathedral's parvis as pure geometry (docs/capital-plan.md, "Catacombs: bygget"): every block as a
 * plan position, a height over the parvis's ground block (level 24) and a material code of {@link CapitalCraftsShape}'s
 * (and the catacombs' own, from {@link #ROCK} on). No game types, so it is run and checked outside the game;
 * {@link CapitalCatacombs} turns the codes into blocks.
 * <p>
 * A small ossuary chapel stands on the parvis where the Cathedral's build kept a place for it (plan 57..63, -299..-291),
 * its gate to the street; inside, bones stacked either side of a stair that goes down north under the paving to the
 * watchman's vestibule. From there a gate opens on the Gallery of the Loculi, the long east-west gallery whose walls are cut
 * into three tiers of burial niches; two cross galleries go south from it past the ossuary (skull walls, bone columns, a bone
 * chandelier) and the rock chapel (plastered walls with faded paintings, an altar cut from the rock) to a second gallery,
 * and four family crypts open off the galleries behind iron gates. From the south gallery's west end a stair goes down to
 * the flooded gallery under the street, its floor still water at the stepping stones' height, a punt moored at the far
 * landing. The galleries' ends have come down in rubble.
 * <p>
 * Everything is built once into one model (spaces hollowed with a shell of rock round each, then openings, vaults, floors,
 * the walls' niches, the furniture, the falls of rubble) and handed out to the pieces by where it was made.
 */
final class CapitalCatacombsShape {
    /** The catacombs' furniture beyond the kit's (numbered on after the forecourt's, see {@link CapitalCraftsShape#MORE}). */
    static final String[] F_SET = {"catacombs_loculus", "catacombs_loculus_broken", "catacombs_skull_shelf", "catacombs_bone_stack", "catacombs_bone_chandelier",
            "catacombs_effigy", "catacombs_lantern", "catacombs_offering", "catacombs_fresco", "catacombs_altar", "catacombs_gate", "catacombs_boat", "catacombs_rubble", "catacombs_bone_column",
            "cathedral_sarcophagus", "cathedral_tomb_effigy", "cathedral_bone_niche", "cathedral_crypt_lamp", "cathedral_votive_rack", "cathedral_candle_stand",
            "cathedral_standing_candle", "cathedral_grille", "cathedral_memorial", "cathedral_kneeler", "cathedral_bier", "cathedral_tool_rack", "prison_ledger", "cathedral_headstone"};

    // own materials, numbered on after the forecourt's (87..90)
    /** The living rock round everything (a: 0 tuff with andesite and deepslate in it, 1 damp, mossy by the water). */
    static final int ROCK = 91;
    /** Tuff (a: 0 tuff, 1 polished, 2 chiseled); tuff bricks (a: 0 bricks, 1 chiseled); their stairs (a facing, b top) and slabs (a top). */
    static final int TUFF = 92, TBRICK = 93, TBSTAIR = 94, TBSLAB = 95;
    /** Deepslate (a: 0 bricks, 1 cracked bricks, 2 tiles, 3 cracked tiles, 4 cobbled, 5 polished, 6 chiseled); its tile stairs (a facing, b top). */
    static final int DEEP = 96, DSTAIR = 97;
    /** Bone block (a: axis 0 y, 1 x, 2 z), calcite (the chapel's plaster), hanging roots, moss carpet. */
    static final int BONE = 98, CALC = 99, ROOTS = 100, MOSSC = 101;
    /** The ossuary chapel on the parvis in the Cathedral's stone: ashlar, dressed, dressed stairs (a facing, b top), dressed slab (a top), a finial, its paving (a kind). */
    static final int CASH = 102, CDRESS = 103, CDSTAIR = 104, CDSLAB = 105, CFINIAL = 106, CPAVE = 107;
    /** The kit's and the others' materials used here. */
    static final int GRAVEL = CapitalBarracksShape.GRAVEL, WATER = CapitalNoblesShape.WATER, BARS = CapitalPrisonShape.BARS, CSLATE = CapitalNoblesShape.CSLATE,
            CSSTAIR = CapitalNoblesShape.CSSTAIR;

    /** The plan level of the parvis over the catacombs. */
    static final int LEVEL = 24;
    /** The box all of it lies in (plan x, z). */
    static final int X0 = 8, X1 = 82, Z0 = -324, Z1 = -282;
    /** The ossuary chapel's walls on the parvis, and its roof's box. */
    static final int CX0 = 57, CX1 = 63, CZ0 = -299, CZ1 = -291, RX0 = 56, RX1 = 64, RZ0 = -300, RZ1 = -290;
    /** The main level: its floor blocks, the cell one stands in; the flooded gallery: its bed under the water, the water (and the stepping stones' tops), the cell one stands in on them. */
    static final int F = -12, S = -11, SOUTH = CapitalCraftsShape.S, LB = -18, LW = -17, LS = -16;
    /** The Gallery of the Loculi (inside: x, z), the south gallery, the flooded gallery. */
    static final int GX0 = 10, GX1 = 80, GZ0 = -320, GZ1 = -318, SX0 = 10, SX1 = 54, SZ0 = -297, SZ1 = -295, FX0 = 10, FX1 = 50, FZ0 = -285, FZ1 = -283;
    /** The west and the middle cross galleries' x (their west cell), the axis from the vestibule. */
    static final int WX = 15, MX = 36, AX = 59;
    /** The ossuary, the rock chapel, the vestibule (inside). */
    static final int OX0 = 20, OX1 = 33, OZ0 = -313, OZ1 = -301, KX0 = 41, KX1 = 53, KZ0 = -313, KZ1 = -301, VX0 = 56, VX1 = 65, VZ0 = -313, VZ1 = -306;
    /** The family crypts: inside x0, z0, x1, z1, the way their gate looks out. */
    static final int[][] CRYPTS = {{68, -316, 72, -309, N}, {75, -316, 79, -309, N}, {20, -293, 24, -287, N}, {28, -293, 32, -287, N}};
    /** The families: their names in the docs, and what each lies on. */
    static final String[] FAMILIES = {"Varne", "Ashcombe", "Morlaix", "Sorel"};

    private CapitalCatacombsShape() {}

    // ------------------------------------------------------------------------------------------------ the model

    /** A cell written: where, what, by which piece. */
    record Cell(int x, int y, int z, int code, int piece) {}

    /** The pieces, in build order: the names the parts carry. */
    static final String[] PIECES = {"catacombs ossuary chapel", "catacombs stair and vestibule", "catacombs gallery of the loculi", "catacombs south gallery",
            "catacombs ossuary", "catacombs rock chapel", "catacombs family crypts", "catacombs flooded gallery"};
    static final int P_CHAPEL = 0, P_VEST = 1, P_GALLERY = 2, P_SOUTH = 3, P_OSSUARY = 4, P_ROCK = 5, P_CRYPTS = 6, P_FLOOD = 7;

    private static final class Model {
        final Map<Long, Cell> cells = new LinkedHashMap<>();
        final java.util.Set<Long> hollow = new java.util.HashSet<>();
        final List<List<Spot>> spots = new ArrayList<>();
        int cur;

        Model() {
            for (int i = 0; i < PIECES.length; i++) spots.add(new ArrayList<>());
        }

        static long key(int x, int y, int z) {
            return ((long) (x + 4096) << 40) | ((long) (y + 4096) << 20) | (z + 524288);
        }

        boolean hollow(int x, int y, int z) {
            return hollow.contains(key(x, y, z));
        }

        Integer at(int x, int y, int z) {
            Cell c = cells.get(key(x, y, z));
            return c == null ? null : c.code();
        }

        void put(int x, int y, int z, int code) {
            long k = key(x, y, z);
            cells.put(k, new Cell(x, y, z, code, cur));
            if (code == AIR) hollow.add(k);
            else hollow.remove(k);
        }

        /** Rock where nothing is yet and nothing is hollow. */
        void rock(int x, int y, int z) {
            long k = key(x, y, z);
            if (!cells.containsKey(k)) cells.put(k, new Cell(x, y, z, c(ROCK, y <= LB + 3 ? 1 : 0), cur));
        }

        /** A space hollowed out, with a cell of rock round it where nothing else is. */
        void space(int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) put(x, y, z, AIR);
            for (int x = x0 - 1; x <= x1 + 1; x++)
                for (int y = y0 - 1; y <= y1 + 1; y++)
                    for (int z = z0 - 1; z <= z1 + 1; z++) if (!hollow(x, y, z)) rock(x, y, z);
        }

        void set(String what, int x, int y, int z, int f, int part, int hold) {
            put(x, y, z, furn(what, f, part));
            spots.get(cur).add(new Spot(what, x, y, z, f, part, hold));
        }

        /**
         * A piece of two cells along the wall it backs on (along x looking north or south, along z looking east or west), from
         * (x, z) to the next cell along: p0 where the model's west end lies, p1 at its east end, as the block turns them.
         */
        void pair(String what, int x, int y, int z, int f, int p0, int p1, int hold) {
            boolean alongX = f == N || f == SOUTH, lowFirst = f == N || f == E;
            int x2 = alongX ? x + 1 : x, z2 = alongX ? z : z + 1;
            set(what, x, y, z, f, lowFirst ? p0 : p1, hold);
            set(what, x2, y, z2, f, lowFirst ? p1 : p0, hold);
        }

        void fill(int x0, int y0, int z0, int x1, int y1, int z1, int code) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) put(x, y, z, code);
        }
    }

    /** Made on first use. */
    private static final class Built {
        static final Model M = build();
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        Model m = Built.M;
        for (int i = 0; i < PIECES.length; i++) {
            int p = i;
            int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (Cell c : m.cells.values())
                if (c.piece() == p) {
                    box[0] = Math.min(box[0], c.x());
                    box[1] = Math.min(box[1], c.z());
                    box[2] = Math.max(box[2], c.x());
                    box[3] = Math.max(box[3], c.z());
                }
            l.add(new Piece(PIECES[i], box[0], box[1], box[2], box[3], s -> {
                for (Cell c : m.cells.values()) if (c.piece() == p) s.put(c.x(), c.y(), c.z(), c.code());
                for (Spot sp : m.spots.get(p)) { // only what still stands where it was set (nothing built over it later)
                    Cell c = m.cells.get(Model.key(sp.x(), sp.y(), sp.z()));
                    if (c != null && c.piece() == p && c.code() == furn(sp.what(), sp.facing(), sp.part())) s.spots.add(sp);
                }
            }));
        }
        return l;
    }

    // ------------------------------------------------------------------------------------------------ the build

    private static Model build() {
        Model m = new Model();
        // 1. the spaces, each with its shell
        m.cur = P_VEST;
        stairDown(m);
        m.space(VX0, S, VZ0, VX1, -6, VZ1); // the vestibule (vault rings at -7, -6)
        m.space(AX, S, -316, AX + 2, -7, -315); // the passage to the gallery
        m.cur = P_GALLERY;
        m.space(GX0, S, GZ0, GX1, -6, GZ1);
        m.space(WX, S, GZ1 + 2, WX + 2, -6, SZ0 - 2); // the west cross gallery
        m.space(MX, S, GZ1 + 2, MX + 2, -6, SZ0 - 2); // the middle one
        m.cur = P_SOUTH;
        m.space(SX0, S, SZ0, SX1, -6, SZ1);
        lowerStair(m);
        m.cur = P_OSSUARY;
        m.space(OX0, S, OZ0, OX1, -5, OZ1);
        m.cur = P_ROCK;
        m.space(KX0, S, KZ0, KX1, -5, KZ1);
        m.cur = P_CRYPTS;
        for (int[] k : CRYPTS) m.space(k[0], S, k[1], k[2], -6, k[3]);
        m.cur = P_FLOOD;
        m.space(FX0, LW, FZ0, FX1, -12, FZ1);
        // 2. the openings between them
        m.cur = P_VEST;
        opening(m, AX, VZ0 - 1, AX + 2, VZ0 - 1, S, -8); // vestibule to passage
        m.cur = P_GALLERY;
        opening(m, AX, GZ1 + 1, AX + 2, GZ1 + 1, S, -8); // passage to gallery
        opening(m, WX, GZ1 + 1, WX + 2, GZ1 + 1, S, -8);
        opening(m, MX, GZ1 + 1, MX + 2, GZ1 + 1, S, -8);
        m.cur = P_SOUTH;
        opening(m, WX, SZ0 - 1, WX + 2, SZ0 - 1, S, -8);
        opening(m, MX, SZ0 - 1, MX + 2, SZ0 - 1, S, -8);
        m.cur = P_OSSUARY;
        opening(m, OX1 + 1, -308, OX1 + 2, -306, S, -8);
        m.cur = P_ROCK;
        opening(m, KX0 - 2, -308, KX0 - 1, -306, S, -8);
        m.cur = P_CRYPTS;
        for (int[] k : CRYPTS) {
            int gz = k[4] == N ? k[1] - 1 : k[3] + 1, mx = (k[0] + k[2]) / 2;
            opening(m, mx - 1, gz, mx + 1, gz, S, S + 1);
        }
        // 3. vaults: corbelled rings of stairs under each ceiling
        m.cur = P_VEST;
        rings(m, VX0, VZ0, VX1, VZ1, -7, 2);
        m.cur = P_GALLERY;
        rings(m, GX0, GZ0, GX1, GZ1, -6, 1);
        rings(m, WX, GZ1 + 2, WX + 2, SZ0 - 2, -6, 1);
        rings(m, MX, GZ1 + 2, MX + 2, SZ0 - 2, -6, 1);
        m.cur = P_SOUTH;
        rings(m, SX0, SZ0, SX1, SZ1, -6, 1);
        m.cur = P_OSSUARY;
        rings(m, OX0, OZ0, OX1, OZ1, -6, 2);
        m.cur = P_ROCK;
        rings(m, KX0, KZ0, KX1, KZ1, -6, 2);
        m.cur = P_CRYPTS;
        for (int[] k : CRYPTS) rings(m, k[0], k[1], k[2], k[3], -7, 2);
        m.cur = P_FLOOD;
        rings(m, FX0, FZ0, FX1, FZ1, -12, 1);
        // 4. the rooms themselves
        m.cur = P_CHAPEL;
        chapel(m);
        m.cur = P_VEST;
        vestibule(m);
        m.cur = P_GALLERY;
        gallery(m);
        m.cur = P_SOUTH;
        southGallery(m);
        m.cur = P_OSSUARY;
        ossuary(m);
        m.cur = P_ROCK;
        rockChapel(m);
        m.cur = P_CRYPTS;
        for (int i = 0; i < CRYPTS.length; i++) crypt(m, i);
        m.cur = P_FLOOD;
        flooded(m);
        return m;
    }

    private static void opening(Model m, int x0, int z0, int x1, int z1, int y0, int y1) {
        m.fill(x0, y0, z0, x1, y1, z1, AIR);
    }

    /**
     * The vault over a room: from y up, n rings of stairs set upside down along its edges, each a cell further in, their
     * backs to the wall (only in what is still hollow, so an opening's head keeps its lip).
     */
    private static void rings(Model m, int x0, int z0, int x1, int z1, int y, int n) {
        for (int k = 0; k < n; k++) {
            int a0 = x0 + k, a1 = x1 - k, b0 = z0 + k, b1 = z1 - k;
            if (a0 > a1 || b0 > b1) break;
            for (int x = a0; x <= a1; x++)
                for (int z = b0; z <= b1; z++) {
                    boolean edge = x == a0 || x == a1 || z == b0 || z == b1;
                    if (!edge || !m.hollow(x, y + k, z)) continue;
                    int f = z == b0 ? N : z == b1 ? SOUTH : x == a0 ? W : E;
                    // under the rock only: where the cell over it is open (an opening's head, a crossing), no corbel
                    Integer over = m.at(x, y + k + 1, z);
                    if (k == n - 1 && over != null && over == AIR) continue;
                    m.put(x, y + k, z, c(TBSTAIR, f, 1));
                }
        }
    }

    /** A floor of the main level's tuff and deepslate: a band of tiles down the middle of a run, bricks either side, a worn one here and there. */
    private static int floorCode(int x, int z, boolean middle) {
        double r = h(x, z, 2701);
        if (middle) return c(DEEP, r < 0.18 ? 3 : 2);
        return r < 0.08 ? c(DEEP, 4) : r < 0.2 ? c(TUFF, 1) : c(TBRICK, 0);
    }

    // ------------------------------------------------------------------------------------------------ the ossuary chapel on the parvis

    /**
     * The ossuary chapel: a small gabled house of the Cathedral's ivory stone under black slates, a moulded plinth and
     * string course, quoins; its gate to the street between two iron grilles under a round arch, a skull and crossed bones
     * carved over it, a finial on each gable; a slit window either side. Inside, bones stacked either side of the stair's
     * well and bones in niches over them, a bone chandelier hung from the ridge, candles at the door.
     */
    private static void chapel(Model m) {
        for (int x = CX0; x <= CX1; x++) for (int z = CZ0; z <= CZ1; z++) if (m.at(x, 0, z) == null || m.at(x, 0, z) != AIR && (m.at(x, 0, z) & 255) != CapitalCraftsShape.FURN) m.put(x, 0, z, c(CPAVE, (x + z) % 2 == 0 ? 1 : 0));
        for (int x = CX0; x <= CX1; x++)
            for (int z = CZ0; z <= CZ1; z++) {
                boolean wall = x == CX0 || x == CX1 || z == CZ0 || z == CZ1;
                if (!wall) {
                    for (int y = 1; y <= 9; y++) m.put(x, y, z, AIR);
                    continue;
                }
                boolean corner = (x == CX0 || x == CX1) && (z == CZ0 || z == CZ1);
                for (int y = 1; y <= 5; y++) m.put(x, y, z, y == 1 || y == 5 || corner && y % 2 == 0 ? CDRESS : CASH);
                if (x == CX0 || x == CX1) m.put(x, 6, z, CASH); // the wall plate under the eaves
            }
        // the roof of black slate between the gables, its eaves out over the side walls, the ridge
        for (int d = 0; d <= 3; d++)
            for (int z = CZ0 + 1; z <= CZ1 - 1; z++) {
                m.put(RX0 + d, 6 + d, z, c(CSSTAIR, E, 0));
                m.put(RX1 - d, 6 + d, z, c(CSSTAIR, W, 0));
                if (d > 0) for (int x = RX0 + d + 1; x <= RX1 - d - 1; x++) if (x != 60 || d < 3) m.put(x, 6 + d, z, AIR);
            }
        for (int z = CZ0 + 1; z <= CZ1 - 1; z++) m.put(60, 10, z, CSLATE);
        for (int z = CZ0 + 1; z <= CZ1 - 1; z++) m.put(60, 9, z, AIR);
        // the gables rise a course over the slates under a smooth coping of dressed stairs, from a kneeler on each
        // buttress to the apex and its finial
        for (int z : new int[] {CZ0, CZ1}) {
            for (int d = 0; d <= 4; d++) for (int x = RX0 + d; x <= RX1 - d; x++) m.put(x, 6 + d, z, CASH);
            m.put(RX0, 6, z, CDRESS);
            m.put(RX1, 6, z, CDRESS);
            for (int d = 0; d <= 3; d++) {
                m.put(RX0 + d, 7 + d, z, c(CDSTAIR, E, 0));
                m.put(RX1 - d, 7 + d, z, c(CDSTAIR, W, 0));
            }
            m.put(60, 10, z, CASH);
            m.put(60, 11, z, CDRESS);
            m.put(60, 12, z, CFINIAL);
        }
        // the round window in the front gable, barred, in a moulded frame
        m.put(60, 7, CZ1, CDRESS);
        m.put(60, 8, CZ1, c(BARS, E));
        m.put(59, 8, CZ1, c(CDSTAIR, W, 1));
        m.put(61, 8, CZ1, c(CDSTAIR, E, 1));
        m.put(60, 9, CZ1, CDRESS);
        // the gate under its round arch in the wall: grilles either side of the open leaf
        for (int y = 1; y <= 3; y++) for (int x = 59; x <= 61; x++) m.put(x, y, CZ1, AIR);
        m.put(59, 4, CZ1, c(CDSTAIR, W, 1));
        m.put(61, 4, CZ1, c(CDSTAIR, E, 1));
        m.put(60, 4, CZ1, AIR);
        m.put(60, 5, CZ1, CDRESS);
        for (int x : new int[] {59, 61}) {
            m.set("cathedral_grille", x, 1, CZ1, SOUTH, 0, STANDS);
            m.set("cathedral_grille", x, 2, CZ1, SOUTH, 1, FREE);
        }
        m.set("catacombs_gate", 60, 1, CZ1, SOUTH, 0, STANDS);
        m.set("catacombs_gate", 60, 2, CZ1, SOUTH, 1, FREE);
        // the portal set forward of the wall: dressed jambs, the outer arch, the skull and bones carved as its keystone,
        // a hood moulding over it and a little pediment with a finial
        int pz = CZ1 + 1;
        for (int y = 1; y <= 4; y++) {
            m.put(58, y, pz, CDRESS);
            m.put(62, y, pz, CDRESS);
        }
        m.put(59, 4, pz, c(CDSTAIR, W, 1));
        m.put(61, 4, pz, c(CDSTAIR, E, 1));
        m.set("catacombs_skull_shelf", 60, 5, pz, SOUTH, 1, FREE);
        m.put(59, 5, pz, CDRESS);
        m.put(61, 5, pz, CDRESS);
        m.put(58, 5, pz, c(CDSTAIR, E, 0));
        m.put(62, 5, pz, c(CDSTAIR, W, 0));
        m.put(59, 6, pz, c(CDSTAIR, E, 0));
        m.put(61, 6, pz, c(CDSTAIR, W, 0));
        m.put(60, 6, pz, CDRESS);
        m.put(60, 7, pz, CFINIAL);
        // buttresses at the corners, up to the gables' kneelers
        for (int x : new int[] {CX0 - 1, CX1 + 1})
            for (int z : new int[] {CZ0, CZ1}) for (int y = 1; y <= 5; y++) m.put(x, y, z, y == 1 || y == 5 ? CDRESS : CASH);
        // a moulded plinth round the foot of the walls and a string course under the eaves
        for (int z = CZ0 + 1; z <= CZ1 - 1; z++) {
            m.put(CX0 - 1, 1, z, c(CDSTAIR, E, 0));
            m.put(CX1 + 1, 1, z, c(CDSTAIR, W, 0));
            m.put(CX0 - 1, 5, z, c(CDSTAIR, E, 1));
            m.put(CX1 + 1, 5, z, c(CDSTAIR, W, 1));
        }
        for (int x = CX0; x <= CX1; x++) {
            m.put(x, 1, CZ0 - 1, c(CDSTAIR, SOUTH, 0));
            m.put(x, 5, CZ0 - 1, c(CDSTAIR, SOUTH, 1));
            if (x >= 58 && x <= 62) continue; // the portal
            m.put(x, 1, pz, c(CDSTAIR, N, 0));
            m.put(x, 5, pz, c(CDSTAIR, N, 1));
        }
        // a lantern either side of the portal
        m.set("catacombs_lantern", CX0, 3, pz, SOUTH, 1, LEANS);
        m.set("catacombs_lantern", CX1, 3, pz, SOUTH, 1, LEANS);
        // beside it on the parvis: dark clipped cypresses and two old grave slabs
        for (int x : new int[] {CX0 - 2, CX1 + 2}) {
            m.set("nobles_topiary", x, 1, CZ0 + 1, N, 0, STANDS);
            m.set("nobles_topiary", x, 1, CZ1 - 1, N, 0, STANDS);
            m.set("cathedral_headstone", x, 1, -295, x < 60 ? W : E, x < 60 ? 1 : 3, STANDS);
        }
        // the slit windows, barred
        for (int x : new int[] {CX0, CX1}) for (int y = 2; y <= 3; y++) m.put(x, y, -293, c(BARS, E));
        // the stair's well: bones stacked either side of it, bones in niches over them; candles and a lantern at the door
        for (int z = -298; z <= -295; z++) {
            m.set("catacombs_bone_stack", CX0 + 1, 1, z, E, 0, STANDS);
            m.set("catacombs_bone_stack", CX1 - 1, 1, z, W, 0, STANDS);
            m.set("cathedral_bone_niche", CX0 + 1, 2, z, E, (z & 1), LEANS);
            m.set("cathedral_bone_niche", CX1 - 1, 2, z, W, (z & 1) ^ 1, LEANS);
        }
        m.set("cathedral_bone_niche", 59, 2, CZ0 + 1, SOUTH, 0, LEANS);
        m.set("cathedral_bone_niche", 61, 2, CZ0 + 1, SOUTH, 1, LEANS);
        m.set("cathedral_votive_rack", CX0 + 1, 1, -292, E, 0, STANDS);
        m.set("catacombs_offering", CX1 - 1, 1, -293, W, 0, STANDS);
        m.set("catacombs_offering", CX1 - 1, 1, -292, W, 2, LEANS);
        m.set("catacombs_lantern", CX1 - 1, 3, -294, W, 1, LEANS);
        m.set("catacombs_lantern", CX0 + 1, 3, -294, E, 1, LEANS);
        m.set("catacombs_bone_chandelier", 60, 7, -296, N, 0, FREE);
        m.set("catacombs_bone_chandelier", 60, 8, -296, N, 1, FREE);
        m.set("catacombs_bone_chandelier", 60, 9, -296, N, 1, HUNG);
    }

    /** The stair down north from the chapel's floor under the parvis to the vestibule, three wide, eleven steps, rushlights on its walls. */
    private static void stairDown(Model m) {
        for (int k = 0; k <= 10; k++) {
            int z = -295 - k, top = k <= 3 ? 0 : -k + 2;
            m.space(AX, -k, z, AX + 2, top, z);
            for (int x = AX; x <= AX + 2; x++) {
                m.put(x, -1 - k, z, c(TBSTAIR, SOUTH, 0));
                for (int y = F; y < -1 - k; y++) m.put(x, y, z, c(ROCK, 0));
            }
        }
        for (int x = AX; x <= AX + 2; x++) for (int y = -11; y <= -8; y++) m.put(x, y, -305, AIR);
        for (int x = AX; x <= AX + 2; x++) m.put(x, -11, -305, c(TBSTAIR, SOUTH, 0));
        // rushlights on the walls, high up, one either side on the way down
        m.set("catacombs_lantern", AX + 2, 0, -297, W, 1, LEANS);
        m.set("catacombs_lantern", AX, -3, -300, E, 1, LEANS);
        m.set("catacombs_lantern", AX + 2, -6, -303, W, 1, LEANS);
    }

    // ------------------------------------------------------------------------------------------------ the vestibule

    /**
     * The watchman's vestibule at the stair's foot: a corbelled vault, a floor of tiles; the watchman's table, stool, brazier,
     * keys and lantern on the west, the sexton's register desk, his tools and a bier with a pall on the east, candles at the
     * stair's foot; the gate to the galleries in the north wall, and the passage on to the Gallery of the Loculi.
     */
    private static void vestibule(Model m) {
        for (int x = VX0; x <= VX1; x++)
            for (int z = VZ0 - 3; z <= VZ1; z++) {
                if (!m.hollow(x, S, z) && !(z == -305 && x >= AX && x <= AX + 2)) continue;
                boolean border = x == VX0 || x == VX1 || z == VZ0 || z == VZ1;
                m.put(x, F, z, border ? c(TUFF, 1) : (x + z) % 2 == 0 ? c(DEEP, 2) : c(DEEP, h(x, z, 2702) < 0.2 ? 3 : 5));
            }
        // pilasters at the corners of the gate and the stair's mouth
        for (int y = S; y <= -8; y++) {
            m.put(AX - 1, y, VZ0 - 1, c(TBRICK, 1));
            m.put(AX + 3, y, VZ0 - 1, c(TBRICK, 1));
            m.put(AX - 1, y, VZ1 + 1, c(TBRICK, 1));
            m.put(AX + 3, y, VZ1 + 1, c(TBRICK, 1));
        }
        // the gate
        m.set("cathedral_grille", AX, S, VZ0 - 1, N, 0, STANDS);
        m.set("cathedral_grille", AX, S + 1, VZ0 - 1, N, 1, FREE);
        m.set("cathedral_grille", AX + 2, S, VZ0 - 1, N, 0, STANDS);
        m.set("cathedral_grille", AX + 2, S + 1, VZ0 - 1, N, 1, FREE);
        m.set("catacombs_gate", AX + 1, S, VZ0 - 1, N, 0, STANDS);
        m.set("catacombs_gate", AX + 1, S + 1, VZ0 - 1, N, 1, FREE);
        for (int x = AX; x <= AX + 2; x++) for (int y = -9; y <= -8; y++) m.put(x, y, VZ0 - 1, c(TBRICK, x == AX + 1 && y == -9 ? 1 : 0));
        m.set("cathedral_memorial", AX + 1, -9, VZ0, SOUTH, 2, LEANS);
        // the watchman's corner
        m.set("guard_table", VX0, S, -309, E, 0, STANDS);
        m.set("stool", VX0 + 1, S, -308, W, 0, STANDS);
        m.set("melee_brazier", VX0, S, -312, E, 0, STANDS);
        m.set("craft_key_board", VX0, -9, -308, E, 0, LEANS);
        m.set("catacombs_lantern", VX0, -9, -310, E, 1, LEANS);
        // the sexton's
        m.set("prison_ledger", VX1, S, -309, W, 0, STANDS);
        m.set("cathedral_tool_rack", VX1, S, -312, W, 0, LEANS);
        m.set("catacombs_lantern", VX1, -9, -310, W, 1, LEANS);
        m.pair("cathedral_bier", 62, S, VZ0, SOUTH, 2, 3, STANDS);
        // candles at the stair's foot
        m.set("cathedral_votive_rack", AX - 2, S, VZ1, N, 0, STANDS);
        m.set("catacombs_offering", AX + 4, S, VZ1, N, 1, STANDS);
        // the passage: a floor of polished tuff, a lamp on each side
        for (int z = -316; z <= -314; z++) for (int x = AX; x <= AX + 2; x++) m.put(x, F, z, c(TUFF, x == AX + 1 ? 2 : 1));
        m.set("cathedral_crypt_lamp", AX, -9, -315, E, 0, LEANS);
    }

    // ------------------------------------------------------------------------------------------------ the galleries

    /**
     * Dresses a wall of a gallery: on the wall line {@code w} (z when along x, else x), from a to b, the plinth, three tiers
     * of loculi in pairs (some sealed, some open, a few broken), the cornice; a pilaster of chiseled bricks every seventh
     * cell with a lamp on it on one wall or the other, by turns. The wall looks {@code f} (into the gallery).
     */
    private static void loculi(Model m, boolean alongX, int w, int a, int b, int f, int y0, int salt, boolean lamps) {
        int inward = f == N || f == W ? -1 : 1;
        for (int t = a; t <= b; t++) {
            int x = alongX ? t : w, z = alongX ? w : t;
            int fx = alongX ? x : x + inward, fz = alongX ? z + inward : z;
            if (!m.hollow(fx, y0 + 1, fz) || m.hollow(x, y0 + 1, z)) continue; // an opening, or nothing in front
            boolean pilaster = Math.floorMod(t, 7) == 0;
            for (int y = y0; y <= y0 + 4; y++) {
                if (m.hollow(x, y, z)) continue;
                int code = pilaster ? c(TBRICK, 1) : y == y0 ? c(TUFF, 1) : y == y0 + 4 ? c(TBRICK, 0) : -1;
                if (code >= 0) m.put(x, y, z, code);
            }
            if (pilaster && lamps && Math.floorMod(t / 7 + salt, 2) == 0) m.set("cathedral_crypt_lamp", fx, y0 + 2, fz, f, 0, LEANS);
        }
        // the niches, in pairs between the pilasters
        for (int t = a; t < b; t++) {
            if (Math.floorMod(t, 7) == 0 || Math.floorMod(t, 7) == 6) continue;
            if ((Math.floorMod(t, 7) & 1) == 0) continue; // pairs start at 1, 3, 5
            int x = alongX ? t : w, z = alongX ? w : t, x2 = alongX ? t + 1 : w, z2 = alongX ? w : t + 1;
            int fx = alongX ? x : x + inward, fz = alongX ? z + inward : z, fx2 = alongX ? x2 : x2 + inward, fz2 = alongX ? z2 + inward : z2;
            if (m.hollow(x, y0 + 1, z) || m.hollow(x2, y0 + 1, z2) || m.hollow(x, y0, z) || m.hollow(x2, y0, z2)) continue; // a doorway or a recess under it
            for (int y = y0 + 1; y <= y0 + 3; y++) {
                if (m.hollow(x, y, z) || m.hollow(x2, y, z2) || !m.hollow(fx, y, fz) || !m.hollow(fx2, y, fz2)) continue;
                int bx = alongX ? x : x - inward, bz = alongX ? z - inward : z, bx2 = alongX ? x2 : x2 - inward, bz2 = alongX ? z2 - inward : z2;
                if (m.hollow(bx, y, bz) || m.hollow(bx2, y, bz2)) continue; // a thin wall with a room behind: nothing to hold it
                Integer here = m.at(x, y, z), there = m.at(x2, y, z2);
                if (here == null || there == null || (here & 255) != ROCK || (there & 255) != ROCK) continue;
                double r = h(t * 7 + y, w, salt);
                int sx = x, sz = z;
                if (r < 0.52) m.pair("catacombs_loculus", sx, y, sz, f, 0, 1, LEANS);
                else if (r < 0.8) m.pair("catacombs_loculus", sx, y, sz, f, 2, 3, LEANS);
                else if (r < 0.9) m.pair("catacombs_loculus_broken", sx, y, sz, f, 0, 1, LEANS);
                else m.pair("catacombs_loculus_broken", sx, y, sz, f, 2, 3, LEANS);
            }
        }
    }

    /** A gallery's floor: tiles down its middle, bricks either side, a polished band across at each pilaster. */
    private static void runFloor(Model m, boolean alongX, int a, int b, int c0, int c1, int y) {
        for (int t = a; t <= b; t++)
            for (int c = c0; c <= c1; c++) {
                int x = alongX ? t : c, z = alongX ? c : t;
                if (!m.hollow(x, y + 1, z)) continue;
                boolean band = Math.floorMod(t, 7) == 0;
                m.put(x, y, z, band ? c(TUFF, c == (c0 + c1) / 2 ? 2 : 1) : floorCode(x, z, c == (c0 + c1) / 2));
            }
    }

    /** A fall of rubble filling a gallery's end, high at {@code full} and down to the floor at {@code foot}, along x. */
    private static void fall(Model m, int full, int foot, int z0, int z1, int floor, int top, int salt) {
        int n = Math.abs(foot - full), dir = foot > full ? 1 : -1;
        for (int i = 0; i <= n; i++) {
            int x = full + dir * i;
            for (int z = z0; z <= z1; z++) {
                int hgt = top - (int) Math.round((top - floor) * (i + h(x, z, salt) * 0.8) / (n + 0.6));
                for (int y = floor + 1; y <= Math.min(top, hgt); y++) {
                    double r = h(x * 31 + y, z, salt + 1);
                    m.put(x, y, z, r < 0.35 ? GRAVEL : r < 0.6 ? c(DEEP, 4) : r < 0.85 ? c(ROCK, 0) : c(TUFF, 0));
                }
                int y = Math.max(floor + 1, Math.min(top, hgt) + 1);
                Integer under = m.at(x, y - 1, z);
                if (y <= top - 1 && m.hollow(x, y, z) && m.hollow(x, y + 1, z) && under != null && under != AIR && (under & 255) != WATER && h(x, z, salt + 2) < 0.7) m.set("catacombs_rubble", x, y, z, (x + z) & 3, (x + z + salt) % 3, STANDS);
            }
        }
        for (int z = z0; z <= z1; z++) // roots down through the broken roof over the fall
            if (h(full + dir * (n + 1), z, salt + 3) < 0.6 && m.hollow(full + dir * (n + 1), top, z) && m.at(full + dir * (n + 1), top + 1, z) != null && m.at(full + dir * (n + 1), top + 1, z) != AIR)
                m.put(full + dir * (n + 1), top, z, ROOTS);
    }

    /**
     * The Gallery of the Loculi: the long gallery under the parvis, its walls cut into three tiers of niches, pilasters with
     * lamps, arcosolia with a sarcophagus under a painted lunette; bone chandeliers at the crossings, a scholar copying the
     * names; both ends fallen in. And the two cross galleries south from it.
     */
    private static void gallery(Model m) {
        runFloor(m, true, GX0, GX1, GZ0, GZ1, F);
        runFloor(m, false, GZ1 + 1, SZ0 - 1, WX, WX + 2, F);
        runFloor(m, false, GZ1 + 1, SZ0 - 1, MX, MX + 2, F);
        // arcosolia in the north wall: a recess over a sarcophagus, a faded painting at its back
        for (int x : new int[] {23, 44, 65}) {
            m.space(x, S, GZ0 - 1, x + 1, S + 2, GZ0 - 1);
            m.put(x, F, GZ0 - 1, c(TUFF, 1));
            m.put(x + 1, F, GZ0 - 1, c(TUFF, 1));
            for (int t = x - 1; t <= x + 2; t++) m.put(t, S + 3, GZ0 - 1, c(TBRICK, 1));
            m.put(x - 1, S + 2, GZ0 - 1, c(TBSTAIR, W, 1));
            m.put(x + 2, S + 2, GZ0 - 1, c(TBSTAIR, E, 1));
            m.pair(x == 44 ? "cathedral_tomb_effigy" : "cathedral_sarcophagus", x, S, GZ0 - 1, SOUTH, 0, 1, STANDS);
            m.pair("catacombs_fresco", x, S + 1, GZ0 - 1, SOUTH, 1, 0, LEANS);
            m.pair("catacombs_fresco", x, S + 2, GZ0 - 1, SOUTH, 3, 2, LEANS);
        }
        loculi(m, true, GZ0 - 1, GX0, GX1, SOUTH, S, 1, true);
        loculi(m, true, GZ1 + 1, GX0, GX1, N, S, 2, true);
        loculi(m, false, WX - 1, GZ1 + 2, SZ0 - 2, E, S, 3, true);
        loculi(m, false, WX + 3, GZ1 + 2, SZ0 - 2, W, S, 4, true);
        loculi(m, false, MX - 1, GZ1 + 2, SZ0 - 2, E, S, 5, true);
        loculi(m, false, MX + 3, GZ1 + 2, SZ0 - 2, W, S, 6, true);
        // the crossings: a bone chandelier hung over each
        for (int x : new int[] {WX + 1, MX + 1, AX + 1, 70, 77}) {
            m.set("catacombs_bone_chandelier", x, -7, -319, N, 0, FREE);
            m.set("catacombs_bone_chandelier", x, -6, -319, N, 1, HUNG);
        }
        // the scholar's place: books, a stool, his lantern set down
        m.set("library_stool", 29, S, GZ1, N, 0, STANDS);
        m.set("library_book_pile", 31, S, GZ1, N, 1, STANDS);
        m.set("catacombs_lantern", 28, S, GZ0, SOUTH, 0, STANDS);
        // offerings left by the niches
        m.set("catacombs_offering", 52, S, GZ0, SOUTH, 0, STANDS);
        m.set("catacombs_offering", 47, S, GZ1, N, 2, STANDS);
        m.set("catacombs_offering", 25, S, GZ0, SOUTH, 1, STANDS);
        m.set("catacombs_offering", 66, S, GZ0, SOUTH, 2, STANDS);
        // both ends come down
        fall(m, GX0, GX0 + 3, GZ0, GZ1, F, -6, 2711);
        fall(m, GX1, GX1 - 1, GZ0, GZ1, F, -6, 2712);
    }

    /** The south gallery: niches like the first, an arcosolium, the gates of two family crypts on its south side, the stair down to the flooded gallery, its west end fallen. */
    private static void southGallery(Model m) {
        runFloor(m, true, SX0, SX1, SZ0, SZ1, F);
        for (int x : new int[] {41, 48}) {
            m.space(x, S, SZ1 + 1, x + 1, S + 2, SZ1 + 1);
            m.put(x, F, SZ1 + 1, c(TUFF, 1));
            m.put(x + 1, F, SZ1 + 1, c(TUFF, 1));
            for (int t = x - 1; t <= x + 2; t++) m.put(t, S + 3, SZ1 + 1, c(TBRICK, 1));
            m.put(x - 1, S + 2, SZ1 + 1, c(TBSTAIR, W, 1));
            m.put(x + 2, S + 2, SZ1 + 1, c(TBSTAIR, E, 1));
            m.pair(x == 41 ? "catacombs_effigy" : "cathedral_sarcophagus", x, S, SZ1 + 1, N, 0, 1, STANDS);
            m.pair("catacombs_fresco", x, S + 1, SZ1 + 1, N, 1, 0, LEANS);
            m.pair("catacombs_fresco", x, S + 2, SZ1 + 1, N, 3, 2, LEANS);
        }
        loculi(m, true, SZ0 - 1, SX0, SX1, SOUTH, S, 7, true);
        loculi(m, true, SZ1 + 1, SX0, SX1, N, S, 8, true);
        for (int x : new int[] {WX + 1, MX + 1}) {
            m.set("catacombs_bone_chandelier", x, -7, -296, N, 0, FREE);
            m.set("catacombs_bone_chandelier", x, -6, -296, N, 1, HUNG);
        }
        m.set("catacombs_offering", 44, S, SZ1, N, 0, STANDS);
        m.set("catacombs_lantern", SX1, -9, -296, W, 1, LEANS); // the blind east end
        fall(m, SX0, SX0 + 3, SZ0, SZ1, F, -6, 2713);
    }

    /** The stair down south from the south gallery's west end to the flooded gallery: five steps, a lamp. */
    private static void lowerStair(Model m) {
        for (int x = WX; x <= WX + 2; x++) for (int y = S; y <= -8; y++) m.put(x, y, SZ1 + 1, AIR);
        m.space(WX, S, SZ1 + 1, WX + 2, -8, SZ1 + 1);
        for (int k = 0; k <= 4; k++) {
            int z = SZ1 + 2 + k;
            m.space(WX, -12 - k, z, WX + 2, -9 - k, z);
            for (int x = WX; x <= WX + 2; x++) m.put(x, -13 - k, z, c(TBSTAIR, N, 0));
        }
        m.space(WX, LS, SZ1 + 7, WX + 2, -13, FZ0 - 1); // on level to the flooded gallery's wall, and through it
    }

    // ------------------------------------------------------------------------------------------------ the ossuary

    /**
     * The ossuary: every wall a recess of skulls and long bones laid in courses, bone pilasters between, a band of bone
     * along the top; a corbelled vault; a floor of tiles round a rosette of bone; low walls of stacked bones in the bays,
     * four bone columns with candles on them, a pyramid of skulls under the bone chandelier in the middle; the bone-keeper's
     * corner at the west end.
     */
    private static void ossuary(Model m) {
        int cx = (OX0 + OX1) / 2, cz = (OZ0 + OZ1) / 2;
        for (int x = OX0; x <= OX1; x++)
            for (int z = OZ0; z <= OZ1; z++) {
                double d = Math.hypot(x - cx, z - cz);
                boolean border = x == OX0 || x == OX1 || z == OZ0 || z == OZ1;
                int code = border ? c(TUFF, 1) : d < 1.2 ? c(TUFF, 2) : d >= 2.5 && d < 3.5 ? c(BONE, 0) : d < 5.5 ? c(DEEP, 5) : c(DEEP, h(x, z, 2721) < 0.2 ? 3 : 2);
                m.put(x, F, z, code);
            }
        for (int x = OX1 + 1; x <= OX1 + 2; x++) for (int z = -308; z <= -306; z++) m.put(x, F, z, c(TUFF, 1));
        // the walls: skull shelves in courses, bone pilasters every fourth cell, a bone band over them
        for (int side = 0; side < 4; side++) {
            boolean alongX = side < 2;
            int w = side == 0 ? OZ0 - 1 : side == 1 ? OZ1 + 1 : side == 2 ? OX0 - 1 : OX1 + 1, f = side == 0 ? SOUTH : side == 1 ? N : side == 2 ? E : W;
            int a = alongX ? OX0 - 1 : OZ0 - 1, b = alongX ? OX1 + 1 : OZ1 + 1;
            for (int t = a; t <= b; t++) {
                int x = alongX ? t : w, z = alongX ? w : t;
                boolean pil = t == a || t == b || Math.floorMod(t - a, 4) == 0;
                for (int y = S; y <= -7; y++) {
                    if (m.hollow(x, y, z)) continue;
                    if (pil || y == -7) m.put(x, y, z, c(BONE, y == -7 && !pil ? (alongX ? 1 : 2) : 0));
                    else {
                        int part = y == -8 ? 2 : y == -10 && Math.floorMod(t - a, 4) == 2 ? 1 : 0;
                        m.set("catacombs_skull_shelf", x, y, z, f, part, LEANS);
                    }
                }
            }
        }
        // the low walls of stacked bones in the long walls' bays
        for (int x = OX0 + 1; x <= OX1 - 1; x++) {
            if (Math.floorMod(x - (OX0 - 1), 4) == 0 || x == cx) continue;
            m.set("catacombs_bone_stack", x, S, OZ0, SOUTH, 0, STANDS);
            if (x != cx - 1 && x != cx + 1) m.set("catacombs_bone_stack", x, S, OZ1, N, 0, STANDS);
        }
        // four bone columns with candles on them; the skull pyramid under the chandelier
        for (int[] p : new int[][] {{cx - 4, cz - 3}, {cx + 4, cz - 3}, {cx - 4, cz + 3}, {cx + 4, cz + 3}}) {
            for (int y = S; y <= S + 2; y++) m.set("catacombs_bone_column", p[0], y, p[1], N, y == S + 2 ? 1 : 0, STANDS);
            m.set("cathedral_candle_stand", p[0], S + 3, p[1], N, 0, STANDS);
        }
        m.set("catacombs_bone_stack", cx, S, cz, N, 1, STANDS);
        m.set("catacombs_bone_chandelier", cx, -6, cz, N, 0, FREE);
        m.set("catacombs_bone_chandelier", cx, -5, cz, N, 1, HUNG);
        // the bone-keeper's corner: a bier of bones being sorted, his lantern, tools
        m.pair("cathedral_bier", OX0 + 1, S, OZ0 + 3, E, 0, 1, STANDS);
        m.set("catacombs_lantern", OX0, S, OZ0 + 2, E, 0, STANDS);
        m.set("cathedral_tool_rack", OX0, S, OZ1 - 2, E, 0, LEANS);
        m.set("catacombs_lantern", OX1, -9, OZ0 + 3, W, 1, LEANS);
        m.set("catacombs_lantern", OX1, -9, OZ1 - 3, W, 1, LEANS);
        // a lantern set down before the south skull wall, a mourner's offering by it
        m.set("catacombs_lantern", cx, S, OZ1, N, 0, STANDS);
        m.set("catacombs_offering", cx - 1, S, OZ1, N, 1, STANDS);
    }

    // ------------------------------------------------------------------------------------------------ the rock chapel

    /**
     * The rock chapel: the walls plastered over the tuff, faded paintings of the First Light on them, a dado of polished tuff
     * under; two pillars of the living rock; the altar cut from the rock at the east end under its painting, standing
     * candles either side, kneelers before it, a votive rack by the door.
     */
    private static void rockChapel(Model m) {
        for (int x = KX0; x <= KX1; x++)
            for (int z = KZ0; z <= KZ1; z++) {
                boolean aisle = Math.abs(z + 307) <= 1, sanctuary = x >= KX1 - 2;
                m.put(x, F, z, sanctuary ? c(DEEP, (x + z) % 2 == 0 ? 2 : 5) : aisle ? c(DEEP, 5) : floorCode(x, z, false));
            }
        for (int z = -308; z <= -306; z++) for (int x = KX0 - 2; x < KX0; x++) m.put(x, F, z, c(DEEP, 5));
        // the plaster on the walls over a dado
        for (int x = KX0 - 1; x <= KX1 + 1; x++)
            for (int z = KZ0 - 1; z <= KZ1 + 1; z++) {
                if (x >= KX0 && x <= KX1 && z >= KZ0 && z <= KZ1) continue;
                for (int y = S; y <= -7; y++) if (!m.hollow(x, y, z)) m.put(x, y, z, y == S ? c(TUFF, 1) : y == -7 ? c(TBRICK, 0) : CALC);
            }
        // the pillars
        for (int[] p : new int[][] {{45, -310}, {45, -304}, {49, -310}, {49, -304}}) {
            for (int y = S; y <= -6; y++) m.put(p[0], y, p[1], y == S || y == -6 ? c(TBRICK, 1) : c(TUFF, 0));
            m.set("cathedral_crypt_lamp", p[0], -9, p[1] + (p[1] < -307 ? 1 : -1), p[1] < -307 ? SOUTH : N, 0, LEANS);
        }
        for (int x : new int[] {45, 49}) { // lamps on the long walls between the paintings
            m.set("cathedral_crypt_lamp", x, -9, KZ0, SOUTH, 0, LEANS);
            m.set("cathedral_crypt_lamp", x, -9, KZ1, N, 0, LEANS);
        }
        // the paintings
        for (int x : new int[] {42, 47, 51}) {
            m.pair("catacombs_fresco", x, -10, KZ0, SOUTH, 1, 0, LEANS);
            m.pair("catacombs_fresco", x, -9, KZ0, SOUTH, 3, 2, LEANS);
            m.pair("catacombs_fresco", x, -10, KZ1, N, 1, 0, LEANS);
            m.pair("catacombs_fresco", x, -9, KZ1, N, 3, 2, LEANS);
        }
        // the altar under its painting, the candles, the kneelers
        m.pair("catacombs_altar", KX1, S, -308, W, 0, 1, STANDS);
        m.pair("catacombs_fresco", KX1, -10, -308, W, 1, 0, LEANS);
        m.pair("catacombs_fresco", KX1, -9, -308, W, 3, 2, LEANS);
        for (int z : new int[] {-310, -305}) {
            m.set("cathedral_standing_candle", KX1, S, z, W, 0, STANDS);
            m.set("cathedral_standing_candle", KX1, S + 1, z, W, 1, FREE);
        }
        for (int z : new int[] {-310, -309, -305, -304}) m.set("cathedral_kneeler", 50, S, z, E, 0, STANDS);
        for (int z : new int[] {-310, -309, -305, -304}) m.set("cathedral_kneeler", 47, S, z, E, 0, STANDS);
        m.set("cathedral_votive_rack", KX0, S, -310, E, 0, STANDS);
        m.set("catacombs_offering", KX0, S, -304, E, 2, LEANS);
        m.set("catacombs_offering", KX1 - 1, S, -307, W, 0, STANDS);
    }

    // ------------------------------------------------------------------------------------------------ the family crypts

    /**
     * A family crypt behind its iron gate: the family's plaque over the gate, a tomb in the middle (an effigy, a
     * sarcophagus), the family's own loculi in the side walls, a painting or a plaque on the back wall with a kneeler and
     * offerings before it, a lantern.
     */
    private static void crypt(Model m, int i) {
        int[] k = CRYPTS[i];
        int x0 = k[0], z0 = k[1], x1 = k[2], z1 = k[3], f = k[4], mx = (x0 + x1) / 2;
        boolean north = f == N; // the gate on the north side, the back wall south
        int gz = north ? z0 - 1 : z1 + 1, back = north ? z1 : z0, in = north ? 1 : -1, look = north ? N : SOUTH, away = north ? SOUTH : N;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean border = x == x0 || x == x1 || z == z0 || z == z1;
                int code = i % 2 == 0 ? (border ? c(TUFF, 1) : c(DEEP, 2)) : (border ? c(DEEP, 5) : c(TBRICK, 0)); // flags in a border
                m.put(x, F, z, code);
            }
        for (int x = mx - 1; x <= mx + 1; x++) m.put(x, F, gz, c(TUFF, 1));
        // the gate: grilles either side of the open leaf, a lintel with the family's plaque on the gallery side
        int outZ = gz - in;
        m.set("cathedral_grille", mx - 1, S, gz, look, 0, STANDS);
        m.set("cathedral_grille", mx - 1, S + 1, gz, look, 1, FREE);
        m.set("cathedral_grille", mx + 1, S, gz, look, 0, STANDS);
        m.set("cathedral_grille", mx + 1, S + 1, gz, look, 1, FREE);
        m.set("catacombs_gate", mx, S, gz, look, 0, STANDS);
        m.set("catacombs_gate", mx, S + 1, gz, look, 1, FREE);
        for (int x = mx - 1; x <= mx + 1; x++) m.put(x, S + 2, gz, c(TBRICK, x == mx ? 1 : 0));
        m.set("cathedral_memorial", mx, S + 2, outZ, look, i % 2, LEANS);
        // the family's niches in the side walls
        for (int side = 0; side < 2; side++) {
            int w = side == 0 ? x0 - 1 : x1 + 1, fw = side == 0 ? E : W;
            for (int y = S + 1; y <= S + 3; y++)
                for (int z = Math.min(z0, z1) + 1; z + 1 <= Math.max(z0, z1) - 1; z += 2) {
                    if (m.hollow(w, y, z) || m.hollow(w, y, z + 1)) continue;
                    boolean open = h(w * 3 + y, z, 2730 + i) < 0.3;
                    m.pair("catacombs_loculus", w, y, z, fw, open ? 2 : 0, open ? 3 : 1, LEANS);
                }
        }
        // the tomb in the middle
        String tomb = i == 0 ? "catacombs_effigy" : i == 1 ? "cathedral_tomb_effigy" : i == 2 ? "cathedral_sarcophagus" : "catacombs_effigy";
        int tz = (z0 + z1) / 2;
        // a chest tomb raised on a plinth of dressed tuff, the family's arms on its sides, a tall candle at each corner
        for (int z = tz; z <= tz + 1; z++) m.put(mx, S, z, c(TBRICK, 1));
        m.pair(tomb, mx, S + 1, tz, E, 0, 1, STANDS);
        for (int z = tz; z <= tz + 1; z++) {
            m.set("nobles_arms", mx - 1, S, z, W, i % 4, LEANS);
            m.set("nobles_arms", mx + 1, S, z, E, i % 4, LEANS);
        }
        for (int x : new int[] {mx - 1, mx + 1})
            for (int z : new int[] {tz - 1, tz + 2}) {
                m.set("cathedral_standing_candle", x, S, z, look, 0, STANDS);
                m.set("cathedral_standing_candle", x, S + 1, z, look, 1, FREE);
            }
        // the back wall: a painting, and over it the family's plaque in the odd crypts; a kneeler and offerings, the lantern
        m.pair("catacombs_fresco", mx - 1, S + 1, back, away == SOUTH ? N : SOUTH, 1, 0, LEANS);
        m.pair("catacombs_fresco", mx - 1, S + 2, back, away == SOUTH ? N : SOUTH, 3, 2, LEANS);
        if (i % 2 == 1) m.set("cathedral_memorial", mx, S + 3, back, away == SOUTH ? N : SOUTH, 1, LEANS);
        m.set("cathedral_kneeler", mx, S, back - in, away == SOUTH ? SOUTH : N, 0, STANDS);
        m.set("catacombs_offering", mx + 1, S, back, away == SOUTH ? N : SOUTH, i % 3, i % 3 == 2 ? LEANS : STANDS);
        m.set("catacombs_offering", mx - 2 >= x0 ? mx - 2 : x0, S, back, away == SOUTH ? N : SOUTH, (i + 1) % 2, STANDS);
        m.set("catacombs_lantern", x0, S + 2, back, N, 1, LEANS);
    }

    // ------------------------------------------------------------------------------------------------ the flooded gallery

    /**
     * The flooded gallery under the street: still water over its floor to the height of the stepping stones that cross it by
     * turns, niches in three tiers over the water, a mossy band at the waterline; the stair's foot on a ledge at the west, the
     * landing at the east end with a broken niche, the grave-robbers' sack and tools, a punt moored at its edge; the west end
     * come down into the water.
     */
    private static void flooded(Model m) {
        for (int x = FX0; x <= FX1; x++)
            for (int z = FZ0; z <= FZ1; z++) {
                m.put(x, LB, z, c(ROCK, 1));
                m.put(x, LW, z, WATER);
            }
        // the ledge at the stair's foot (and the opening's sill), the landing at the east end
        for (int x = WX - 1; x <= WX + 3; x++) m.put(x, LW, FZ0, c(TBRICK, 0));
        for (int x = WX; x <= WX + 2; x++)
            for (int z = SZ1 + 7; z <= FZ0 - 1; z++) m.put(x, LW, z, c(TBRICK, z == FZ0 - 1 ? 1 : 0));
        for (int x = 45; x <= FX1; x++) for (int z = FZ0; z <= FZ1; z++) m.put(x, LW, z, x == 45 ? c(TBRICK, 0) : c(DEEP, h(x, z, 2741) < 0.3 ? 4 : 2));
        // the stepping stones, by turns from side to side
        int[][] stones = {{20, -284}, {22, -285}, {24, -284}, {26, -283}, {28, -284}, {30, -285}, {32, -284}, {34, -283}, {36, -284}, {38, -285}, {40, -284}, {43, -285}};
        for (int[] s : stones) m.put(s[0], LW, s[1], c(ROCK, 1));
        for (int x = WX + 4; x <= 19; x++) m.put(x, LW, FZ0, c(ROCK, 1)); // the ledge runs on a little
        // the walls: niches over the water; damp moss at the waterline
        loculi(m, true, FZ0 - 1, FX0, FX1, SOUTH, LS, 9, true);
        loculi(m, true, FZ1 + 1, FX0, FX1, N, LS, 10, true);
        for (int x = FX0; x <= FX1; x++)
            for (int w : new int[] {FZ0 - 1, FZ1 + 1}) {
                Integer c = m.at(x, LS, w);
                if (c != null && ((c & 255) == TUFF || (c & 255) == ROCK)) m.put(x, LS, w, c(ROCK, 1));
            }
        // the landing: a broken niche, the robbers' sack and tools, their lantern; the punt at the edge
        m.pair("catacombs_loculus_broken", 47, LS + 1, FZ1 + 1, N, 0, 1, LEANS);
        m.set("street_sacks", 49, LS, FZ1, N, 0, STANDS);
        m.set("cathedral_tool_rack", FX1, LS, FZ0, W, 0, LEANS);
        m.set("catacombs_lantern", 48, LS, FZ0, SOUTH, 0, STANDS);
        m.set("catacombs_rubble", 46, LS, FZ1, N, 2, STANDS);
        m.pair("catacombs_boat", 41, LS, FZ1, N, 0, 1, STANDS);
        m.set("catacombs_offering", WX + 3, LS, FZ0, SOUTH, 1, STANDS);
        // the west end fallen into the water
        fall(m, FX0, FX0 + 3, FZ0, FZ1, LW, -12, 2742);
        // the east end's rubble against its wall
        m.put(FX1, LS, FZ1, GRAVEL);
        m.put(FX1, LS, FZ1 - 1, c(DEEP, 4));
        m.put(FX1, LS + 1, FZ1, c(DEEP, 4));
    }

    // ------------------------------------------------------------------------------------------------ rooms and people

    /** A room's floor (its floor blocks at y, so one stands at y + 1), for the tests. */
    record Room(String name, int x0, int z0, int x1, int z1, int y) {}

    static List<Room> rooms() {
        List<Room> l = new ArrayList<>();
        l.add(new Room("ossuary chapel", CX0 + 1, CZ1 - 3, CX1 - 1, CZ1 - 1, 0));
        l.add(new Room("vestibule", VX0, VZ0, VX1, VZ1, F));
        l.add(new Room("passage", AX, -316, AX + 2, -315, F));
        l.add(new Room("gallery of the loculi", GX0 + 4, GZ0, GX1 - 3, GZ1, F));
        l.add(new Room("west cross gallery", WX, GZ1 + 2, WX + 2, SZ0 - 2, F));
        l.add(new Room("middle cross gallery", MX, GZ1 + 2, MX + 2, SZ0 - 2, F));
        l.add(new Room("south gallery", SX0 + 4, SZ0, SX1, SZ1, F));
        l.add(new Room("ossuary", OX0, OZ0, OX1, OZ1, F));
        l.add(new Room("rock chapel", KX0, KZ0, KX1, KZ1, F));
        for (int i = 0; i < CRYPTS.length; i++) l.add(new Room(FAMILIES[i] + " crypt", CRYPTS[i][0], CRYPTS[i][1], CRYPTS[i][2], CRYPTS[i][3], F));
        l.add(new Room("flooded gallery", FX0 + 4, FZ0, FX1, FZ1, LW));
        return l;
    }

    /** The catacombs' people at their posts (no words, no walking): the watchman, the sexton, the bone-keeper, a monk and a sister at prayer, a mourner, a scholar at the names, two grave-robbers. */
    static List<CapitalSlumShape.Post> posts() {
        List<CapitalSlumShape.Post> l = new ArrayList<>();
        l.add(new CapitalSlumShape.Post("watchman at the gate", AX - 1, S, -311, SOUTH, GuardKind.GUARD, 1));
        l.add(new CapitalSlumShape.Post("sexton at his register", VX1 - 1, S, -309, W, ClericKind.GRAVEKEEPER, 1));
        l.add(new CapitalSlumShape.Post("bone-keeper sorting bones", OX0 + 2, S, OZ0 + 5, N, CitizenRole.TOMBKEEPER, 1));
        l.add(new CapitalSlumShape.Post("monk at prayer before the altar", 51, S, -307, E, ClericKind.MONK, 1));
        l.add(new CapitalSlumShape.Post("sister praying in the Varne crypt", 70, S, -313, SOUTH, ClericKind.SISTER, 2));
        l.add(new CapitalSlumShape.Post("mourner at the Morlaix tomb", 20, S, -290, E, ClericKind.MOURNER, 2));
        l.add(new CapitalSlumShape.Post("scholar copying the names", 30, S, GZ1, N, TownRole.SCHOLAR, 1));
        l.add(new CapitalSlumShape.Post("grave-robber at the broken niche", 47, LS, FZ1 - 1, SOUTH, CitizenRole.GRAVEROBBER, 1));
        l.add(new CapitalSlumShape.Post("grave-robber keeping watch", 46, LS, FZ0, W, CitizenRole.GRAVEROBBER, 1));
        return l;
    }
}
