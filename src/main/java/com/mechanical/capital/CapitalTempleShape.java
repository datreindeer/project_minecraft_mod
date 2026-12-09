package com.mechanical.capital;

import static com.mechanical.capital.CapitalCathedralGrounds.h;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Temple's buildings as pure geometry (docs/capital-plan.md, "Temple: bygget"): every block as a plan position, a
 * height over the park's ground block and a material code. No game types, so it is run and drawn outside the game;
 * {@link CapitalTemple} turns the codes into blocks.
 * <p>
 * The temple circle stands round (CX, CZ): a sunk court open to the sky with the spring's pool round the great tree's
 * island, a ring of twelve tall timber posts, an ambulatory on a one-step plinth, a ring of twenty-four squat stone
 * columns, and one low roof of verdigris bronze falling outward half a block a row from the court's edge to broad eaves.
 * South of it the hall of offerings, east the spring house; both timber on a stone course under hipped roofs.
 */
final class CapitalTempleShape {
    interface Out {
        void put(int x, int y, int z, int code);
    }

    record Piece(String name, int x0, int z0, int x1, int z1, Consumer<CapitalTempleShape> build) {}

    // materials; a code is material | a << 8 | b << 12 | c << 16
    static final int AIR = 0, STONE = 1, MOSSY = 2, DRESSED = 3, SLAB = 4, STAIR = 5, WALL = 6, PAVE = 7, ROOF = 8, ROOF_SLAB = 9, ROOF_STAIR = 10, BRONZE = 11, SIGIL = 12,
            TIMBER = 13, PLANKS = 14, PLANK_SLAB = 15, POST = 16, COLUMN = 17, BRACKET = 18, LATTICE = 19, CHANNEL = 20, STEP = 21, MONOLITH = 22, WATER = 23, GRASS = 24,
            DIRT = 25, PODZOL = 26, MOSS = 27, CARPET = 28, GRAVEL = 29, EARTH = 30, LOG = 31, LEAF = 32, PLANT = 33, COARSE = 34, LILY = 35, LIGHT = 36, LITTER = 37, GMOSS = 38, FURN = 39, BARK = 40, RAKED = 41;
    /** The furniture set (castle_<name>); a FURN code is FURN | index << 8 | facing << 16 | part << 18. */
    static final String[] F = {"temple_stone_lantern", "temple_hanging_lamp", "temple_offering_stone", "temple_offering_table", "temple_gong", "temple_incense_burner", "temple_prayer_ribbons",
            "temple_sigil_stone", "temple_carved_stone", "temple_shrine", "temple_bench", "temple_mat", "temple_linen_hanging", "temple_dipper_stand", "temple_tub", "temple_towel_rail", "temple_bucket",
            "temple_bath_bench", "temple_low_table", "temple_table", "temple_stool", "temple_sleeping_mat", "temple_chest", "temple_jar_shelf", "temple_hearth", "temple_herb_rack", "temple_scroll_shelf",
            "temple_tea_set", "temple_garden_tools", "temple_bonsai", "temple_bird_bath", "temple_finial", "temple_boulder", "temple_shrub", "temple_reeds", "temple_hanging_moss", "temple_door",
            "temple_fallen_log", "temple_rafter", "temple_spout", "temple_root", "temple_root_diag"};

    static int f(String id, int facing, int part) {
        for (int i = 0; i < F.length; i++) if (F[i].equals("temple_" + id)) return FURN | i << 8 | facing << 16 | part << 18;
        throw new IllegalArgumentException("no temple furniture " + id);
    }
    /** Facings (a of stairs, brackets): 0 north, 1 east, 2 south, 3 west. A channel's a: the sides it runs out through, 1 north, 2 east, 4 south, 8 west. */
    static final int N = 0, E = 1, S = 2, W = 3;
    /** Woods (a log's b, a leaf's a). A log's a: 0 upright, 1 along x, 2 along z; c 1: bark all round. The great tree's BARK: a the same, b 1 mossy. */
    static final int ASH = 0, BEECH = 1, CHESTNUT = 2, WILLOW = 3, ALDER = 4, PINE = 5, ROWAN = 6, HAZEL = 7, LINDEN = 8;
    /** The circle's middle; the hall of offerings and the spring house (outer walls). */
    static final int CX = 397, CZ = -330;
    static final int[] HALL = {388, -304, 406, -283}, BATH = {424, -336, 436, -324};
    private static final int[][] DIRS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    /** Radii: the court's edge, the posts, the columns, the plinth's edge, the eaves. */
    static final double COURT = 9.5, POSTS = 11, COLUMNS = 20, PLINTH = 23.5, EAVE = 24.5;

    /** a: a facing, an axis (0 along x, 1 along z, 2 upright), a kind. */
    static int c(int mat, int a) {
        return mat | a << 8;
    }

    /** b: a slab in the upper half, stairs upside down, a plant's upper half, a log's wood. */
    static int c(int mat, int a, int b) {
        return mat | a << 8 | b << 12;
    }

    private final Out out;
    private int[] box;
    private int g;
    /** Writes outside the piece's box (lost in the game), and all writes. */
    int astray, writes;

    CapitalTempleShape(Out out) {
        this.out = out;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("temple circle", CX - 25, CZ - 25, CX + 25, CZ + 25, CapitalTempleShape::circle));
        l.add(new Piece("temple roof", CX - 25, CZ - 25, CX + 25, CZ + 25, CapitalTempleShape::roof));
        l.add(new Piece("temple hall of offerings", HALL[0] - 4, HALL[1] - 4, HALL[2] + 4, HALL[3] + 5, s -> {
            s.hall(HALL[0], HALL[1], HALL[2], HALL[3], new int[][] {{CX, HALL[1], N}, {CX, HALL[3], S}}, S);
            s.offerings();
            for (int x = CX - 2; x <= CX + 2; x++)
                for (int z = HALL[1] - 2; z < HALL[1]; z++) s.put(x, 1, z, c(PAVE, 2)); // the threshold from the ambulatory
        }));
        l.add(new Piece("temple spring house", BATH[0] - 4, BATH[1] - 4, BATH[2] + 4, BATH[3] + 4, CapitalTempleShape::springHouse));
        l.add(new Piece("temple great tree", CX - 27, CZ - 27, CX + 27, CZ + 27, CapitalTempleShape::greatTree));
        return l;
    }

    /** Runs one piece into the sink; y is given over {@code ground}, the park's top ground block. */
    void run(Piece p, int ground) {
        frame(new int[] {p.x0(), p.z0(), p.x1(), p.z1()}, ground);
        p.build().accept(this);
    }

    /** For the grounds, which build the same halls and trees in their own boxes. */
    void frame(int[] box, int ground) {
        this.box = box;
        g = ground;
    }

    void put(int x, int y, int z, int code) {
        if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) {
            astray++;
            return;
        }
        writes++;
        out.put(x, g + y, z, code);
    }

    void furn(int x, int y, int z, String id, int facing, int part) {
        put(x, y, z, f(id, facing, part));
    }

    void furn(int x, int y, int z, String id, int facing) {
        put(x, y, z, f(id, facing, 0));
    }

    /** A piece two cells high. */
    void tall(int x, int y, int z, String id, int facing) {
        put(x, y, z, f(id, facing, 0));
        put(x, y + 1, z, f(id, facing, 1));
    }

    /** A run of len cells from (x, z) east (facing north or south) or south (east or west): its ends and middles as the furniture has them. */
    void row(int x, int y, int z, String id, int facing, int len) {
        boolean alongX = facing == N || facing == S, flip = facing == S || facing == W;
        for (int i = 0; i < len; i++) put(x + (alongX ? i : 0), y, z + (alongX ? 0 : i), f(id, facing, len == 1 ? 0 : i == 0 ? (flip ? 3 : 1) : i == len - 1 ? (flip ? 1 : 3) : 2));
    }

    /** The side (x, z) lies on from the circle's middle: the facing that looks out from it. */
    static int outward(int x, int z) {
        return Math.abs(x - CX) > Math.abs(z - CZ) ? (x > CX ? E : W) : z > CZ ? S : N;
    }

    private static double r(int x, int z) {
        return Math.hypot(x - CX, z - CZ);
    }

    /** How far (x, z)'s bearing lies from the nearest of the four axes, in degrees (0..45). */
    private static double offAxis(int x, int z) {
        double a = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(z - CZ, x - CX)) * 100), 9000) / 100.0;
        return Math.min(a, 90 - a);
    }

    /** The beam's axis along the ring at (x, z). */
    private static int tangent(int x, int z) {
        return Math.abs(x - CX) > Math.abs(z - CZ) ? 1 : 0;
    }

    // ------------------------------------------------------------------------------------------------ the circle

    /** The n places on the ring of radius r, the first at {@code first} degrees. */
    static int[][] ringPlaces(int n, double r, double first) {
        int[][] p = new int[n][];
        for (int k = 0; k < n; k++) {
            double a = Math.toRadians(first + k * 360.0 / n);
            p[k] = new int[] {CX + (int) Math.round(r * Math.cos(a)), CZ + (int) Math.round(r * Math.sin(a))};
        }
        return p;
    }

    /**
     * The court, the plinth and what stands on it. The court lies a step under the floor: the island's earth, the pool
     * (one deep, its rim of mossy stones), turf, a half step up to the kerb. The rill leaves the pool west and the
     * spring house's feed east in two cut channels that run in under the floor.
     */
    private void circle() {
        List<int[]> lamps = new ArrayList<>(List.of(ringPlaces(12, COLUMNS, 0)));
        lamps.addAll(List.of(ringPlaces(12, POSTS, 0)));
        for (int x = CX - 25; x <= CX + 25; x++)
            for (int z = CZ - 25; z <= CZ + 25; z++) {
                double d = r(x, z), n = h(x, z, 1);
                if (d > EAVE) continue;
                if (d <= COURT) {
                    for (int y = 1; y <= 4; y++) put(x, y, z, AIR);
                    boolean rill = z == CZ && d > 6.6 && d <= 8.5;
                    if (d <= 3.4) put(x, 0, z, n < 0.45 ? LITTER : n < 0.8 ? MOSS : GRASS);
                    else if (d <= 6.6) {
                        put(x, 0, z, WATER);
                        put(x, -1, z, n < 0.4 ? MOSSY : STONE);
                    } else if (rill) put(x, 0, z, c(CHANNEL, 10));
                    else if (d <= 7.6) put(x, 0, z, n < 0.5 ? MOSSY : n < 0.75 ? DRESSED : MOSS);
                    else if (d <= 8.5) put(x, 0, z, n < 0.5 ? MOSS : GRASS);
                    else {
                        put(x, 0, z, DRESSED);
                        put(x, 1, z, c(SLAB, 0));
                    }
                    if (d > 7.6 && d <= 8.5 && !rill && n > 0.7) put(x, 1, z, c(PLANT, 1));
                    continue;
                }
                if (d > PLINTH) { // the round step: a tread facing out where the ring runs straight, a half block where it turns
                    double ax = Math.abs(x - CX), az = Math.abs(z - CZ);
                    put(x, 1, z, x == CX - 23 && z == CZ - 8 ? DRESSED : Math.max(ax, az) > 2.4 * Math.min(ax, az) ? c(STAIR, (outward(x, z) + 2) % 4) : c(SLAB, 0));
                    continue;
                }
                boolean worn = d > 13.5 && d <= 17.5 && n < 0.5 || offAxis(x, z) < 6 && n < 0.7; // where feet go: round the walk and in at the axes
                put(x, 1, z, d <= COURT + 1 ? DRESSED : c(PAVE, worn ? 2 : d > 21 && n < 0.6 || n < 0.12 ? 1 : 0));
                for (int y = 2; y <= 4; y++) put(x, y, z, AIR);
                if (Math.floorMod(x, 5) == 0 && Math.floorMod(z, 5) == 0) { // unseen: only where no lamp hangs near, so the far corners do not go black
                    boolean lamp = false;
                    for (int[] l : lamps) lamp |= Math.abs(l[0] - x) + Math.abs(l[1] - z) <= 1;
                    if (!lamp) put(x, 5, z, LIGHT);
                }
                if (d > COLUMNS - 0.5 && d <= COLUMNS + 0.5) {
                    if (offAxis(x, z) > 23) { // a low wall between the columns, away from the ways in
                        put(x, 2, z, n < 0.45 ? MOSSY : STONE);
                        if (n > 0.72) put(x, 3, z, CARPET);
                    }
                    put(x, 6, z, c(TIMBER, tangent(x, z)));
                }
                if (d > POSTS - 0.5 && d <= POSTS + 0.5) put(x, 10, z, c(TIMBER, tangent(x, z)));
            }
        int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int[] p : ringPlaces(24, COLUMNS, 7.5)) {
            put(p[0], 2, p[1], c(COLUMN, 0));
            put(p[0], 3, p[1], c(COLUMN, 1));
            put(p[0], 4, p[1], c(COLUMN, 1));
            put(p[0], 5, p[1], c(COLUMN, 2));
            for (int f = 0; f < 4; f++) brace(p[0] + dirs[f][0], 5, p[1] + dirs[f][1], f, COLUMNS);
        }
        for (int[] p : ringPlaces(12, POSTS, 15)) {
            put(p[0], 2, p[1], c(POST, 0));
            for (int y = 3; y <= 8; y++) put(p[0], y, p[1], c(POST, 1));
            put(p[0], 9, p[1], c(POST, 2));
            for (int f = 0; f < 4; f++) brace(p[0] + dirs[f][0], 9, p[1] + dirs[f][1], f, POSTS);
        }
        // what stands in it: a bronze lamp under each ring of beams between every other pair of columns, seats by the low
        // walls, burners at the corners of the walk, ribbons between the posts, and the court's lanterns, stone and dipper
        for (int[] p : ringPlaces(12, COLUMNS, 0)) {
            put(p[0], 6, p[1], c(TIMBER, tangent(p[0], p[1])));
            furn(p[0], 5, p[1], "hanging_lamp", N);
        }
        for (int[] p : ringPlaces(12, POSTS, 0)) {
            put(p[0], 10, p[1], c(TIMBER, tangent(p[0], p[1])));
            furn(p[0], 9, p[1], "hanging_lamp", N);
        }
        int k = 0;
        for (int[] p : ringPlaces(12, 18, 0)) if (k++ % 3 != 0) furn(p[0], 2, p[1], "bench", (outward(p[0], p[1]) + 2) % 4);
        for (int[] p : ringPlaces(4, 14, 45)) furn(p[0], 2, p[1], "incense_burner", (outward(p[0], p[1]) + 2) % 4);
        for (int[] p : ringPlaces(4, 10, 60)) furn(p[0], 2, p[1], "prayer_ribbons", outward(p[0], p[1]));
        for (int i = 0; i < 4; i++) tall(CX + (i < 2 ? -7 : 7), 1, CZ + (i % 2 == 0 ? -4 : 4), "stone_lantern", i < 2 ? E : W);
        furn(CX + 4, 1, CZ + 6, "offering_stone", W);
        furn(CX - 7, 1, CZ + 1, "dipper_stand", E);
        for (int z = CZ + 2; z <= CZ + 6; z += 2) furn(CX - 14, 2, z, "mat", E); // where the acolytes sit, facing the tree
        furn(CX + 11, 2, CZ - 12, "low_table", S); // the elder's corner
        furn(CX + 11, 3, CZ - 12, "tea_set", S, 1);
        furn(CX + 10, 2, CZ - 11, "mat", N);
        furn(CX + 12, 2, CZ - 11, "mat", N);
        furn(CX + 13, 2, CZ - 13, "scroll_shelf", S);
        furn(CX + 9, 2, CZ - 14, "bonsai", S);
        for (int[] p : ringPlaces(8, 5, 22)) put(p[0], 3, p[1], c(LIGHT, 1)); // unseen: the pool, the island and the bole read by day under the crown
        for (int[] p : ringPlaces(6, 4, 0)) put(p[0], 8, p[1], c(LIGHT, 1));
        for (int[] p : ringPlaces(24, 22, 0)) put(p[0], 4, p[1], LIGHT); // and under the eaves, outside the columns
    }

    /** A knee brace at (x, y, z) leaning the way f from its post, if the ring's beam runs over it. */
    private void brace(int x, int y, int z, int f, double ring) {
        double d = r(x, z);
        if (d > ring - 0.5 && d <= ring + 0.5) put(x, y, z, c(BRACKET, f));
    }

    /** The roof: one ring of sheets a block wide to each half block of height, from the eaves up to the court's edge; a whole block where a beam carries it. */
    private void roof() {
        for (int x = CX - 25; x <= CX + 25; x++)
            for (int z = CZ - 25; z <= CZ + 25; z++) {
                double d = r(x, z);
                if (d <= COURT || d > EAVE) continue;
                int k = (int) Math.floor(EAVE - d), half = 10 + k;
                put(x, half / 2, z, k == 13 ? ROOF : c(ROOF_SLAB, 0, half & 1));
            }
    }

    // ------------------------------------------------------------------------------------------------ halls

    /**
     * A low hall, outer walls x0..x1, z0..z1 (each side a multiple of three long): a floor a step over the ground, a
     * course of the old stone, timber posts every third block with boards or a lattice between, a wall plate, tie beams
     * with a lamp under each, rafter ends under eaves three blocks out, and a roof hipped below and gabled above
     * ({@link #roofed}). Doors: x, z on a wall, the side it is in; each three wide with a leaf folded back at either
     * jamb and a lattice over. {@code porch}: the side with a verandah of posts under the eave, -1 none.
     */
    void hall(int x0, int z0, int x1, int z1, int[][] doors, int porch) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean ew = x == x0 || x == x1, ns = z == z0 || z == z1;
                double n = h(x, z, 3);
                put(x, 1, z, ew || ns ? DRESSED : c(PAVE, n < 0.2 ? 1 : n < 0.4 ? 2 : 0));
                if (!ew && !ns) {
                    for (int y = 2; y <= 5; y++) put(x, y, z, AIR);
                    continue;
                }
                int t = ew ? z - z0 : x - x0, axis = ew ? 1 : 0;
                boolean post = ew && ns || t % 3 == 0;
                put(x, 2, z, n < 0.5 ? MOSSY : STONE);
                for (int y = 3; y <= 4; y++) put(x, y, z, post ? c(TIMBER, 2) : t % 6 < 3 ? c(LATTICE, axis) : PLANKS);
                put(x, 5, z, ew && ns ? c(TIMBER, 2) : c(TIMBER, axis));
                if (post && !(ew && ns)) { // a rafter's end out under the eave
                    int f = x == x0 ? W : x == x1 ? E : z == z0 ? N : S;
                    if (r(x + DIRS[f][0], z + DIRS[f][1]) > EAVE + 0.5) furn(x + DIRS[f][0], 5, z + DIRS[f][1], "rafter", f);
                }
            }
        boolean along = x1 - x0 <= z1 - z0; // the ties cross the shorter way
        for (int t = 3; t <= (along ? z1 - z0 : x1 - x0) - 3; t += 6)
            for (int s = 1; s < (along ? x1 - x0 : z1 - z0); s++) {
                int x = along ? x0 + s : x0 + t, z = along ? z0 + t : z0 + s, len = along ? x1 - x0 : z1 - z0;
                put(x, 5, z, c(TIMBER, along ? 0 : 1));
                if (s == len / 3 || s == len - len / 3) furn(x, 4, z, "hanging_lamp", N);
            }
        if (porch >= 0) { // the floor carried out two blocks under the eave, a post over every wall post, a step down before it
            int ox = DIRS[porch][0], oz = DIRS[porch][1], sx = oz != 0 ? 1 : 0, len = sx == 1 ? x1 - x0 : z1 - z0;
            for (int t = 0; t <= len; t++)
                for (int o = 1; o <= 3; o++) {
                    int x = (sx == 1 ? x0 + t : ox > 0 ? x1 : x0) + ox * o, z = (sx == 0 ? z0 + t : oz > 0 ? z1 : z0) + oz * o;
                    if (o == 3) {
                        put(x, 1, z, c(SLAB, 0));
                        continue;
                    }
                    put(x, 1, z, o == 2 ? DRESSED : c(PAVE, h(x, z, 3) < 0.4 ? 2 : 0));
                    for (int y = 2; y <= 4; y++) put(x, y, z, AIR);
                    if (o == 2 && t % 3 == 0) for (int y = 2; y <= 4; y++) put(x, y, z, c(POST, y - 2));
                    if (o == 2 && t % 3 == 1) put(x, 4, z, c(BRACKET, sx == 1 ? E : S));
                    if (o == 2 && t % 3 == 2) put(x, 4, z, c(BRACKET, sx == 1 ? W : N));
                }
        }
        for (int[] d : doors) {
            int ox = DIRS[d[2]][0], oz = DIRS[d[2]][1], sx = oz != 0 ? 1 : 0, sz = 1 - sx; // out, and along the wall
            for (int s = -1; s <= 1; s++) {
                int x = d[0] + sx * s, z = d[1] + sz * s;
                for (int y = 2; y <= 3; y++) put(x, y, z, AIR);
                put(x, 4, z, c(LATTICE, sx == 1 ? 0 : 1));
                put(x, 1, z, c(PAVE, 2));
                if (d[2] != porch) put(x + ox, 1, z + oz, c(SLAB, 0));
            }
            tall(d[0] - oz, 2, d[1] + ox, "door", d[2]); // the leaf at the left jamb as one comes to the door, and its fellow turned about
            tall(d[0] + oz, 2, d[1] - ox, "door", (d[2] + 2) % 4);
        }
        roofed(x0 - 3, z0 - 3, x1 + 3, z1 + 3, 5);
    }

    /**
     * The halls' roof over the box, its eave's slab in the lower half of y, half a block up a row: hipped all round for
     * four rows, then a gable roof along the longer way with boarded gable ends, a raised ridge and a finial at each end
     * of it. Where the circle's own roof is, that is left.
     */
    void roofed(int x0, int z0, int x1, int z1, int y) {
        boolean alongX = x1 - x0 >= z1 - z0;
        int skirt = 4, top = (alongX ? z1 - z0 : x1 - x0) / 2;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                if (r(x, z) <= EAVE) continue;
                int dx = Math.min(x - x0, x1 - x), dz = Math.min(z - z0, z1 - z), dl = alongX ? dz : dx, de = alongX ? dx : dz;
                if (Math.min(dl, de) < skirt) {
                    int half = y * 2 + Math.min(dl, de);
                    put(x, half / 2, z, c(ROOF_SLAB, 0, half & 1));
                    continue;
                }
                int half = y * 2 + dl;
                put(x, half / 2, z, de == skirt && (half & 1) == 1 ? ROOF : c(ROOF_SLAB, 0, half & 1)); // whole over the gable's boards: no slit under the sheet
                if (de == skirt) for (int yy = (y * 2 + skirt) / 2; yy * 2 + 1 < half; yy++) put(x, yy, z, dl == top && yy * 2 + 3 < half ? c(LATTICE, alongX ? 1 : 0) : PLANKS);
                if (dl == top) { // the ridge: half a block proud of the sheets, and shut below
                    if ((half & 1) == 0) put(x, half / 2, z, ROOF);
                    else put(x, half / 2 + 1, z, c(ROOF_SLAB, 0));
                    if (de == skirt) furn(x, (half + 1) / 2 + 1, z, "finial", N);
                }
            }
    }

    /** What stands in the hall of offerings. */
    private void offerings() {
        int x0 = HALL[0] + 1, x1 = HALL[2] - 1, z0 = HALL[1] + 1, z1 = HALL[3] - 1;
        for (int z = z0 + 5; z <= z1 - 2; z += 6) { // tables of gifts down both walls
            furn(x0 + 1, 2, z, "offering_table", E);
            furn(x1 - 1, 2, z, "offering_table", W);
        }
        for (int z = z0 + 2; z <= z1; z += 6) { // linen on the wall posts between them
            tall(x0, 2, z, "linen_hanging", E);
            tall(x1, 2, z, "linen_hanging", W);
        }
        furn(CX, 2, z1 - 9, "sigil_stone", N); // the sigil in the middle, burners by it, mats before it
        furn(CX - 2, 2, z1 - 9, "incense_burner", N);
        furn(CX + 2, 2, z1 - 9, "incense_burner", N);
        for (int x = CX - 4; x <= CX + 4; x += 2) furn(x, 2, z1 - 14 - (x == CX ? 1 : 0), "mat", S);
        furn(x0, 2, z0, "scroll_shelf", E);
        furn(x1, 2, z0, "scroll_shelf", W);
        furn(x0, 2, z1, "bonsai", N);
        furn(x1, 2, z1, "chest", W);
    }

    /** The spring house: the hall's build, square, round a sunk bath the spring feeds; a door to the ambulatory. */
    private void springHouse() {
        hall(BATH[0], BATH[1], BATH[2], BATH[3], new int[][] {{BATH[0], CZ, W}}, -1);
        int mx = (BATH[0] + BATH[2]) / 2;
        for (int x = BATH[0] - 3; x < BATH[0]; x++)
            for (int z = CZ - 1; z <= CZ + 1; z++) put(x, 1, z, c(PAVE, 2));
        for (int x = mx - 4; x <= mx + 4; x++)
            for (int z = CZ - 4; z <= CZ + 4; z++) {
                double d = Math.hypot(x - mx, z - CZ);
                if (d <= 2.6) {
                    put(x, 1, z, AIR);
                    put(x, 0, z, WATER);
                    put(x, -1, z, DRESSED);
                } else if (d <= 3.7) {
                    put(x, 1, z, DRESSED);
                    put(x, 0, z, DRESSED);
                }
            }
        furn(BATH[0] + 2, 2, BATH[1] + 2, "tub", S);
        furn(BATH[0] + 3, 2, BATH[1] + 1, "bucket", S);
        furn(BATH[0] + 1, 2, BATH[1] + 3, "bucket", E);
        furn(BATH[2] - 2, 2, BATH[1] + 2, "bath_bench", S);
        furn(BATH[2] - 2, 2, BATH[3] - 2, "bath_bench", N);
        furn(BATH[2] - 1, 2, CZ, "towel_rail", W);
        furn(BATH[0] + 2, 2, BATH[3] - 2, "dipper_stand", N);
        furn(BATH[0] + 1, 2, BATH[3] - 1, "tub", N);
        tall(mx, 2, BATH[1] + 1, "linen_hanging", S);
        tall(mx, 2, BATH[3] - 1, "linen_hanging", N);
        furn(BATH[2] - 1, 2, BATH[1] + 1, "stool", W);
    }

    // ------------------------------------------------------------------------------------------------ trees

    /** A clump of leaves round (x, y, z), rx to a side and ry high, its edge broken. */
    void clump(int x, int y, int z, double rx, double ry, int wood, int salt) {
        clump(x, y, z, rx, ry, wood, salt, 0.45);
    }

    void clump(int x, int y, int z, double rx, double ry, int wood, int salt, double rag) {
        int R = (int) Math.ceil(rx), H = (int) Math.ceil(ry);
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++)
                for (int dy = -H; dy <= H; dy++) {
                    double v = dx * dx / (rx * rx) + dz * dz / (rx * rx) + dy * dy / (ry * ry);
                    if (v + (h(x + dx * 7 + dy * 3, z + dz * 5 - dy, salt) - 0.5) * rag <= 1) put(x + dx, y + dy, z + dz, c(LEAF, wood));
                }
    }

    /**
     * A tree on the ground block at y: a bole {@code t} high (two by two for a big one, roots at its foot), limbs of
     * bark climbing out of its head, a clump of leaves at each limb's end and one over the top; a willow's leaves hang.
     */
    void tree(int x, int y, int z, int wood, int t, double r, int salt) {
        boolean big = r >= 5.5;
        double kind = h(x, z, salt + 20);
        int lean = !big && kind < 0.22 ? 1 + (int) (kind * 18) : 0; // one in five leans: a block over for every three up, toward one of four sides
        int lx = lean == 0 ? 0 : DIRS[lean - 1][0], lz = lean == 0 ? 0 : DIRS[lean - 1][1], tx = x + lx * (t / 3), tz = z + lz * (t / 3);
        if (!big && kind > 0.82 && wood != PINE) { // one in six is a twin: a second, lesser stem out of the same foot
            int qx = x + (kind > 0.91 ? 1 : -1), qz = z + 1;
            for (int dy = 1; dy <= t - 1; dy++) log(qx + (dy > 2 ? (qx > x ? 1 : -1) : 0), y + dy, qz + (dy > 3 ? 1 : 0), c(LOG, 0, wood) | (dy > t - 3 ? 1 << 16 : 0));
            clump(qx + (qx > x ? 2 : -2), y + t + 1, qz + 2, r * 0.6, r * 0.5, wood, salt + 12, 0.7);
        }
        int limbs = big ? 5 : r >= 4 ? 4 : 3, reach = (int) Math.round(r * 0.55);
        int[][] ends = new int[limbs][];
        for (int i = 0; i < limbs; i++) {
            double a = (i + h(x + i, z, salt)) * 6.283 / limbs, far = reach * (0.8 + h(x, z + i, salt + 21) * 0.5), size = 0.52 + h(x + i, z + i, salt + 22) * 0.2;
            ends[i] = new int[] {tx + (int) Math.round(Math.cos(a) * far), y + t - 1 + reach / 2 + i % 3 * (big ? 2 : 1), tz + (int) Math.round(Math.sin(a) * far)};
            clump(ends[i][0], ends[i][1] + 1, ends[i][2], r * size, r * (size - 0.12), wood, salt + i, 0.7);
        }
        clump(tx, y + t + (int) (r * 0.7) + 1, tz, r * 0.66, r * 0.55, wood, salt + 9, 0.7);
        if (wood == WILLOW) // curtains hanging from the crown's edge
            for (int dx = -(int) r; dx <= r; dx++)
                for (int dz = -(int) r; dz <= r; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d < r * 0.6 || d > r + 0.5 || h(x + dx, z + dz, salt + 4) > 0.55) continue;
                    for (int dy = 0; dy < 2 + (int) (h(x + dx, z + dz, salt + 5) * (t - 1)); dy++) put(x + dx, y + t + 1 - dy, z + dz, c(LEAF, wood));
                }
        for (int i = 0; i < limbs; i++) {
            int n = Math.max(1, Math.max(Math.abs(ends[i][0] - tx), Math.abs(ends[i][2] - tz)));
            for (int s = 1; s <= n && wood != PINE; s++) // a pine's limbs are lost in its crown
                log(tx + (ends[i][0] - tx) * s / n, y + t - 2 + (ends[i][1] - y - t + 2) * s / n, tz + (ends[i][2] - tz) * s / n, c(LOG, Math.abs(ends[i][0] - tx) > Math.abs(ends[i][2] - tz) ? 1 : 2, wood) | 1 << 16);
        }
        for (int dy = 1; dy <= t + (int) (r * 0.5); dy++) {
            int bx = x + lx * (Math.min(dy, t) / 3), bz = z + lz * (Math.min(dy, t) / 3);
            log(bx, y + dy, bz, c(LOG, 0, wood) | (dy > t ? 1 << 16 : 0));
            if (lean != 0 && dy % 3 == 0 && dy <= t) log(bx - lx, y + dy, bz - lz, c(LOG, 0, wood) | 1 << 16); // the stem whole where it steps over
            if (big && dy <= t) {
                log(x + 1, y + dy, z, c(LOG, 0, wood));
                log(x, y + dy, z + 1, c(LOG, 0, wood));
                log(x + 1, y + dy, z + 1, c(LOG, 0, wood));
            }
        }
        if (big) for (int[] d : new int[][] {{-1, 0}, {2, 1}, {0, -1}, {1, 2}, {-1, 1}, {2, 0}}) {
            double v = h(x + d[0], z + d[1], salt + 7);
            if (v < 0.75) for (int dy = 1; dy <= (v < 0.3 ? 2 : 1); dy++) log(x + d[0], y + dy, z + d[1], c(LOG, 0, wood) | 1 << 16);
        }
    }

    private void log(int x, int y, int z, int code) {
        put(x, y, z, code);
    }

    /**
     * The great tree on the island, an oak older than the temple. A bole six across at the foot, its outline another in
     * every layer, that swells into a buttress toward each root and narrows as it climbs through the court; roots that
     * run out from the buttresses as low ridges and go down into the pool and its rim; six great boughs that leave it
     * over the roof's edge in a curve, two thick, and fork in two; a wide crown that wraps the boughs' outer halves and
     * leaves sky between them over the court; grey moss hanging from the thin limbs, with the linen ribbons people
     * have tied there. All its wood is one piece: every cell touches another by a face, back to the bole.
     */
    private void greatTree() {
        wood.clear();
        int n = 6;
        for (int i = 0; i < n; i++) {
            double a = i * 6.283 / n + 0.35 + (h(i, 3, 70) - 0.5) * 0.5, len = 10 + h(i, 5, 71) * 2.5;
            int y0 = 13 + i % 3 * 2;
            double[] foot = {CX + sway(y0, 0), y0, CZ + sway(y0, 1)}, fork = {CX + Math.cos(a) * len, y0 + 3.5 + i % 2, CZ + Math.sin(a) * len};
            double[] bend = {CX + Math.cos(a) * len * 0.45, y0 + 3.4, CZ + Math.sin(a) * len * 0.45};
            limb(foot, bend, fork, 0.55, 2);
            clump((int) Math.round(fork[0]), (int) Math.round(fork[1]) + 2, (int) Math.round(fork[2]), 4.0, 2.4, ASH, 60 + i, 0.9);
            if (i % 2 == 0) leaves(at(foot, bend, fork, 0.78), 0.5, 3.0, 1.8, 66 + i); // every other bough leafy further in: sky between them over the court
            for (int k = 0; k < 2; k++) {
                double b = a + (k == 0 ? -0.55 : 0.5) + (h(i, k, 77) - 0.5) * 0.2, far = 6 + h(i, k, 72) * 2.5;
                double[] end = {fork[0] + Math.cos(b) * far, fork[1] + 2 + h(i, k, 73) * 2, fork[2] + Math.sin(b) * far};
                double[] mid = {fork[0] + Math.cos(b) * far * 0.5, fork[1] + 2.2, fork[2] + Math.sin(b) * far * 0.5};
                limb(fork, mid, end, 0, 0.4);
                leaves(end, 1.5, 4.4 + h(i, k, 75) * 1.2, 2.6 + h(i, k, 76) * 0.8, 40 + i * 2 + k);
                leaves(at(fork, mid, end, 0.55), -0.5, 3.4, 2.0, 80 + i * 2 + k); // under the bough too: no bare wood from outside
            }
            if (i % 2 == 1) { // a leader up into the crown's top
                double[] low = {CX + sway(21, 0), 21, CZ + sway(21, 1)}, top = {CX + Math.cos(a + 0.5) * 6, 25, CZ + Math.sin(a + 0.5) * 6};
                limb(low, new double[] {CX + Math.cos(a + 0.5) * 2, 24, CZ + Math.sin(a + 0.5) * 2}, top, 0, 0.5);
                leaves(top, 1, 3.8, 2.3, 92 + i);
            }
        }
        clump(CX + 1, 28, CZ - 1, 5.5, 3.2, ASH, 39, 0.9);
        clump(CX - 1, 32, CZ + 1, 4.2, 2.8, ASH, 37, 0.9); // the crown's top: a dome, not a lid
        for (int i = 0; i < 3; i++) clump(CX + (int) Math.round(Math.cos(i * 2.1 + 0.4) * 5), 29 + i % 2, CZ + (int) Math.round(Math.sin(i * 2.1 + 0.4) * 5), 4, 2.6, ASH, 34 + i, 0.9);
        clump(CX - 3, 24, CZ + 3, 4, 2.4, ASH, 38, 0.9);
        for (int y = 1; y <= 30; y++) { // the bole
            double ox = sway(y, 0), oz = sway(y, 1);
            for (int dx = -7; dx <= 7; dx++)
                for (int dz = -7; dz <= 7; dz++) {
                    double d = Math.hypot(dx - ox, dz - oz), ang = Math.atan2(dz - oz, dx - ox);
                    double rad = bole(y) * (1 + 0.15 * Math.sin(3 * ang + 0.7 + y * 0.11) + 0.09 * Math.sin(5 * ang + 2.1 - y * 0.07));
                    if (y <= 4) for (int[] root : ROOTS) { // a buttress toward each root, gone by the fifth layer
                        double da = Math.abs(Math.IEEEremainder(ang - root[0] * Math.PI / 4, 2 * Math.PI));
                        if (da < 0.38) rad += root[2] / 10.0 * (1 - da / 0.38) * (1 - (y - 1) / 4.0);
                    }
                    if (d <= rad) wood(CX + dx, y, CZ + dz, 0, 2);
                }
            wood(CX + (int) Math.round(ox), y, CZ + (int) Math.round(oz), 0, 2); // its heart, and the one under it: whole where it sways
            wood(CX + (int) Math.round(sway(y - 1, 0)), y, CZ + (int) Math.round(sway(y - 1, 1)), 0, 2);
        }
        java.util.Set<Long> whole = new java.util.HashSet<>(); // only what hangs together with the bole is built
        java.util.ArrayDeque<int[]> open = new java.util.ArrayDeque<>();
        open.add(wood.get(key(CX, 10, CZ)));
        whole.add(key(CX, 10, CZ));
        while (!open.isEmpty()) {
            int[] p = open.poll();
            for (int[] d : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                long k = key(p[0] + d[0], p[1] + d[1], p[2] + d[2]);
                if (wood.containsKey(k) && whole.add(k)) open.add(wood.get(k));
            }
        }
        wood.keySet().retainAll(whole);
        for (int[] p : wood.values()) {
            double moss = h(p[0] * 3 + p[1], p[2], 82);
            boolean mossy = p[4] == 2 && (p[1] == 1 && moss < 0.7 || p[1] == 2 && moss < 0.4 || p[1] == 3 && moss < 0.15);
            put(p[0], p[1], p[2], c(BARK, mossy ? 0 : p[3], mossy ? 1 : 0));
            if (p[1] == 1 && r(p[0], p[2]) > 3.4) put(p[0], 0, p[2], c(BARK, 0, 1)); // a buttress standing in the pool
            if (p[4] == 1 && r(p[0], p[2]) > 4 && h(p[0], p[2], 80 + p[1]) < 0.3 && !wood.containsKey(key(p[0], p[1] - 1, p[2])))
                furn(p[0], p[1] - 1, p[2], "hanging_moss", N, (int) (h(p[0], p[2], 81) * 3));
        }
        for (int[] root : ROOTS) { // the roots: from where the buttress ends, falling, to the pool's rim at the furthest
            int ux = (int) Math.round(Math.cos(root[0] * Math.PI / 4)), uz = (int) Math.round(Math.sin(root[0] * Math.PI / 4)), s = 2;
            while (wood.containsKey(key(CX + ux * s, 1, CZ + uz * s))) s++;
            int room = 0;
            while (room < root[1] && r(CX + ux * (s + room), CZ + uz * (s + room)) <= 7.7) room++;
            boolean aslant = ux != 0 && uz != 0;
            int facing = aslant ? (ux > 0 ? uz > 0 ? S : E : uz > 0 ? W : N) : ux > 0 ? E : ux < 0 ? W : uz > 0 ? S : N; // a root aslant runs to the corner left of its front
            for (int j = 0; j < room; j++) furn(CX + ux * (s + j), 1, CZ + uz * (s + j), aslant ? "root_diag" : "root", facing, 3 - room + j);
        }
    }

    /** The roots: the way each runs (eighths of a turn from east, by south), how many cells long at most, how far its buttress swells the bole's foot (tenths). None west: the rill comes in there. */
    private static final int[][] ROOTS = {{0, 3, 16}, {1, 2, 12}, {2, 2, 9}, {3, 2, 14}, {5, 2, 11}, {6, 3, 18}, {7, 1, 10}};
    /** The great tree's wood by cell: x, y, z, axis (0 upright, 1 along x, 2 along z), 0 thick limb, 1 thin limb, 2 bole. */
    private final java.util.Map<Long, int[]> wood = new java.util.LinkedHashMap<>();

    private static long key(int x, int y, int z) {
        return (long) (x & 0xFFFFF) << 40 | (long) (y & 0xFFFFF) << 20 | z & 0xFFFFF;
    }

    private void wood(int x, int y, int z, int axis, int kind) {
        wood.put(key(x, y, z), new int[] {x, y, z, axis, kind});
    }

    /** The bole's radius at a height, and how far its middle has swayed from the island's (0 east, 1 south). */
    private static double bole(double y) {
        double[][] p = {{1, 3.3}, {2, 3.0}, {4, 2.7}, {10, 2.4}, {17, 2.1}, {21, 1.7}, {25, 1.1}, {31, 0.7}};
        for (int i = 1; i < p.length; i++) if (y <= p[i][0]) return p[i - 1][1] + (p[i][1] - p[i - 1][1]) * (y - p[i - 1][0]) / (p[i][0] - p[i - 1][0]);
        return 0;
    }

    private static double sway(int y, int axis) {
        return axis == 0 ? 0.6 * Math.sin(y * 0.16) : 0.5 * Math.sin(y * 0.13 + 1);
    }

    /** The point a part t along the curve from p0 to p1 that bends toward c. */
    private static double[] at(double[] p0, double[] c, double[] p1, double t) {
        double u = 1 - t;
        return new double[] {u * u * p0[0] + 2 * u * t * c[0] + t * t * p1[0], u * u * p0[1] + 2 * u * t * c[1] + t * t * p1[1], u * u * p0[2] + 2 * u * t * c[2] + t * t * p1[2]};
    }

    private void leaves(double[] p, double up, double rx, double ry, int salt) {
        clump((int) Math.round(p[0]), (int) Math.round(p[1] + up), (int) Math.round(p[2]), rx, ry, ASH, salt, 0.9);
    }

    /**
     * A bough along the curve from p0 to p1 that bends toward c, cell after cell, each next one over a face of the last:
     * two by two for its first part {@code quad}, two deep to {@code pair}, one cell after that.
     */
    private void limb(double[] p0, double[] c, double[] p1, double quad, double pair) {
        boolean alongX = Math.abs(p1[0] - p0[0]) > Math.abs(p1[2] - p0[2]);
        int axis = alongX ? 1 : 2, lx = alongX ? 0 : 1, lz = alongX ? 1 : 0;
        int steps = 6 * (int) (Math.abs(p1[0] - p0[0]) + Math.abs(p1[1] - p0[1]) + Math.abs(p1[2] - p0[2]) + 2);
        int px = (int) Math.round(p0[0]), py = (int) Math.round(p0[1]), pz = (int) Math.round(p0[2]);
        for (int s = 0; s <= steps; s++) {
            double t = (double) s / steps;
            double[] q = at(p0, c, p1, t);
            int x = (int) Math.round(q[0]), y = (int) Math.round(q[1]), z = (int) Math.round(q[2]);
            while (true) {
                wood(px, py, pz, axis, t >= pair ? 1 : 0);
                if (t < pair) wood(px, py - 1, pz, axis, 0);
                if (t < quad) {
                    wood(px + lx, py, pz + lz, axis, 0);
                    wood(px + lx, py - 1, pz + lz, axis, 0);
                }
                if (px == x && py == y && pz == z) break;
                if (px != x) px += Integer.signum(x - px);
                else if (pz != z) pz += Integer.signum(z - pz);
                else py += Integer.signum(y - py);
            }
        }
    }
}
