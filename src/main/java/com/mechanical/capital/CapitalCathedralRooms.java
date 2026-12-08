package com.mechanical.capital;

import static com.mechanical.capital.CapitalCathedralShape.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Cathedral's furniture (docs/capital-plan.md, "Cathedral: bygget", phase 3), as plain numbers like the shell: every
 * piece as a plan position, a height over the Cathedral's ground, a furniture id, a facing and a part, and the few
 * blocks of floor it lays itself (the runner, the sanctuary's steps, the crossing's marbles). It reads the shell and the
 * close through {@link World}, so each piece is checked as it is set: its cell is empty, a floor piece has a floor, a wall
 * piece a wall behind it, a hung one something over it; what fails is left out and listed in {@link #errors}. The ways
 * in {@link #CLEAR} are kept free. No people.
 */
final class CapitalCathedralRooms {
    /** The shell and the close as built: a cell's code, -1 where nothing was written. */
    interface World {
        int at(int x, int y, int z);
    }

    /** How a piece is held: on a floor (or on the piece under it), against the wall behind it, hung, set as told in place of what is there (the close's own spots), or free where its own model carries it (a bell on its headstock, a stone on the turf). */
    static final int STANDS = 0, LEANS = 1, HUNG = 2, TOLD = 3, LOOSE = 4;

    record Put(String area, String id, int x, int y, int z, int facing, int part, int hold) {}

    /** The codes this class adds to the shell's: the runner and the crossing's marbles (a: facing, b: kind). */
    static final int CARPET = 55, INLAY = 56;
    /** What must stay free of furniture, as {x0, y, z0, x1, z1} (y the cell a foot stands in; the cell over it is kept free too). */
    static final int[][] CLEAR = {
            {58, 3, -441, 62, -333}, // the nave's centre alley (the portal's trumeau stands at 60, -332)
            {32, 3, -398, 88, -396}, // the cross alley between the nave's two side doors
            {40, 3, -441, 42, -353}, {78, 3, -441, 80, -353}, // the aisles
            {9, 3, -459, 111, -453}, // the transept from portal to portal, through the crossing
            {40, 3, -500, 42, -488}, {78, 3, -500, 80, -488}, {40, 3, -479, 42, -471}, {78, 3, -479, 80, -471}, // the choir's aisles
            {33, 3, -487, 37, -481}, {83, 3, -487, 87, -481}, // round the crypt's stairs, and to the sacristy's door
            {59, 3, -478, 61, -466}, {59, 3, -493, 61, -492}, {59, 4, -496, 61, -495}, // through the screen's doorway, and the altar rail's gate
            {48, -7, -483, 50, -482}, {70, -7, -483, 72, -482}, {58, -7, -445, 62, -442}, // the crypt's stair feet, and before its blind arch
            {34, 3, -335, 38, -330}, {82, 3, -335, 86, -330}, {57, 3, -335, 59, -330}, {61, 3, -335, 63, -330}, // inside the three south portals
            {28, 3, -331, 29, -331}, {91, 3, -331, 92, -331}, {28, 63, -331, 29, -331}, {91, 63, -331, 92, -331}, // the towers' ladders
            {1, 1, -429, 25, -428}, {24, 1, -427, 25, -391}, {1, 1, -390, 25, -389}, {13, 1, -387, 15, -381}, // the cloister's walks, the chapter house's passage
            {-6, 1, -408, -5, -404}, {-9, 1, -407, -1, -405}, // the refectory's door, the slype
            {95, 3, -485, 96, -484}, {110, 3, -490, 111, -489}}; // the sacristy's doors
    private static final int[] DX = {0, 1, 0, -1}, DZ = {-1, 0, 1, 0};
    /** The light of the lit pieces (and the part it comes from, -1 any). */
    private static final Map<String, int[]> LIT = Map.ofEntries(Map.entry("cathedral_corona", new int[] {15, -1}), Map.entry("cathedral_candelabrum", new int[] {14, 1}),
            Map.entry("cathedral_standing_candle", new int[] {13, 1}), Map.entry("cathedral_candle_stand", new int[] {12, -1}), Map.entry("cathedral_altar_set", new int[] {12, -1}),
            Map.entry("cathedral_votive_rack", new int[] {11, -1}), Map.entry("cathedral_side_altar", new int[] {10, -1}), Map.entry("cathedral_sanctuary_lamp", new int[] {10, -1}),
            Map.entry("cathedral_crypt_lamp", new int[] {10, -1}), Map.entry("cathedral_grave_lantern", new int[] {10, -1}), Map.entry("cathedral_lectern", new int[] {9, 1}),
            Map.entry("cathedral_organ_console", new int[] {8, 1}), Map.entry("cathedral_scriptorium_desk", new int[] {8, -1}), Map.entry("cathedral_reliquary", new int[] {6, 1}),
            Map.entry("street_wall_lantern", new int[] {14, -1}), Map.entry("lantern", new int[] {14, -1}));

    private final World world;
    private final List<CapitalCathedralGrounds.Spot> spots;
    /** The pieces set, in order; the floor blocks laid (and the shell's unseen lights taken away), by area. */
    final List<Put> puts = new ArrayList<>();
    final Map<String, Map<Long, Integer>> laid = new LinkedHashMap<>();
    /** What could not be set, and why. */
    final List<String> errors = new ArrayList<>();
    private final Map<Long, Put> taken = new HashMap<>();
    private final Map<Long, Integer> mine = new HashMap<>();
    private String area = "";

    CapitalCathedralRooms(World world, List<CapitalCathedralGrounds.Spot> spots, List<int[]> lights) {
        this.world = world;
        this.spots = spots;
        area("cathedral nave furniture", this::nave);
        area("cathedral chapels furniture", this::chapels);
        area("cathedral crossing furniture", this::crossing);
        area("cathedral choir furniture", this::choir);
        area("cathedral transept furniture", this::transepts);
        area("cathedral chevet furniture", this::chevet);
        area("cathedral crypt furniture", this::crypt);
        area("cathedral towers furniture", this::towers);
        area("cathedral close furniture", this::close);
        area("cathedral graveyard furniture", this::graves);
        area("cathedral lamps", () -> lamps(lights));
        for (Put p : puts) // the ways: a ledger lies in the floor and may be walked on, a hung piece is overhead
            if (!p.id().equals("cathedral_ledger"))
                for (int[] b : CLEAR)
                    if (p.x() >= b[0] && p.x() <= b[3] && p.z() >= b[2] && p.z() <= b[4] && (p.y() == b[1] || p.y() == b[1] + 1)) errors.add("in a way: " + p);
    }

    private void area(String name, Runnable build) {
        area = name;
        laid.put(name, new LinkedHashMap<>());
        build.run();
    }

    static long key(int x, int y, int z) {
        return (long) (x + 512) << 40 | (long) (y + 512) << 20 | z + 4096;
    }

    // ------------------------------------------------------------------------------------------------ cells

    private int code(int x, int y, int z) {
        Integer c = mine.get(key(x, y, z));
        return c != null ? c : world.at(x, y, z);
    }

    private static boolean airy(int m) {
        return m == -1 || m == AIR || m == LIGHT || m == PLANT;
    }

    /** Whether a piece may stand in the cell: nothing built there and no piece yet. */
    boolean free(int x, int y, int z) {
        return airy(code(x, y, z) < 0 ? -1 : code(x, y, z) & 255) && !taken.containsKey(key(x, y, z));
    }

    /** Whether the cell is stone, earth or timber a piece can stand on, lean on or hang from (a pane of glass or iron is not, nor a slab's or a step's low half). */
    boolean solid(int x, int y, int z) {
        int c = code(x, y, z), m = c < 0 ? -1 : c & 255, b = c >> 12 & 15;
        if (airy(m) || m == LADDER || m == WATER || m == TRACERY || m == CRIMSON || m == IVORY || m == AMBER || m == LOUVRE || m == RAILING || m == DOOR || m >= BENCH && m <= BARROW
                || m == YEW_LEAF || m == LIME_LEAF) return false;
        return m != SLAB && m != DARK_SLAB && m != SLATE_SLAB && m != STAIR && m != DARK_STAIR && m != SLATE_STAIR || b == 1;
    }

    private boolean floor(int x, int y, int z) {
        return solid(x, y - 1, z) || taken.containsKey(key(x, y - 1, z));
    }

    /** Why nobody can stand with their feet in the cell (on the floor, or on the piece {@code on} that is to carry them there), or null. */
    String post(int x, int y, int z, String on) {
        Put under = taken.get(key(x, y - 1, z));
        if (on != null) return under != null && under.id().equals("cathedral_" + on) ? null : "no " + on + " under it";
        if (!free(x, y, z) || !free(x, y + 1, z)) return "not free";
        if (!solid(x, y - 1, z)) return "no floor";
        for (int[] b : CLEAR) if (x >= b[0] && x <= b[3] && z >= b[2] && z <= b[4] && y == b[1]) return "in a way";
        return null;
    }

    /** Lays a block of the floor (a shell code). */
    private void set(int x, int y, int z, int code) {
        mine.put(key(x, y, z), code);
        laid.get(area).put(key(x, y, z), code);
    }

    private boolean put(String id, int x, int y, int z, int f, int part, int hold) {
        String why = hold != TOLD && !free(x, y, z) ? "not free" : hold == STANDS && !floor(x, y, z) ? "no floor" : hold == LEANS && !solid(x - DX[f], y, z - DZ[f]) ? "no wall"
                : hold == HUNG && !solid(x, y + 1, z) && !taken.containsKey(key(x, y + 1, z)) ? "nothing over it" : null;
        if (why != null) {
            errors.add(why + ": " + area + " " + id + " " + x + " " + y + " " + z + " facing " + f + " part " + part);
            return false;
        }
        Put p = new Put(area, id, x, y, z, f, part, hold);
        puts.add(p);
        taken.put(key(x, y, z), p);
        if (hold == TOLD) set(x, y, z, AIR); // the footing the close left for it goes
        return true;
    }

    private boolean one(String id, int x, int y, int z, int f) {
        return put("cathedral_" + id, x, y, z, f, 0, STANDS);
    }

    private void part(String id, int x, int y, int z, int f, int part) {
        put("cathedral_" + id, x, y, z, f, part, STANDS);
    }

    /** A piece n cells high, parts 0 up. */
    private void tall(String id, int x, int y, int z, int f, int n) {
        if (!free(x, y + n - 1, z)) {
            errors.add("no headroom: " + area + " " + id + " " + x + " " + y + " " + z);
            return;
        }
        for (int k = 0; k < n; k++) put("cathedral_" + id, x, y + k, z, f, k, STANDS);
    }

    /** A wall piece, the wall behind it. */
    private boolean wall(String id, int x, int y, int z, int f, int part) {
        return put("cathedral_" + id, x, y, z, f, part, LEANS);
    }

    /** A hanging four cells long (parts 0 up) on the wall behind it. */
    private void banner(int x, int y, int z, int f) {
        for (int k = 0; k < 4; k++) if (!free(x, y + k, z) || !solid(x - DX[f], y + k, z - DZ[f])) return;
        for (int k = 0; k < 4; k++) wall("great_banner", x, y + k, z, f, k);
    }

    /** A run from (x, y, z), the lowest of its cells, along the piece's own length: part 0 alone, 1 its west end, 2 middle, 3 east end (as the piece faces north). */
    private void run(String id, int x, int y, int z, int f, int len) {
        boolean alongX = f == N || f == S, flip = f == S || f == W;
        for (int i = 0; i < len; i++)
            put("cathedral_" + id, x + (alongX ? i : 0), y, z + (alongX ? 0 : i), f, len == 1 ? 0 : i == 0 ? (flip ? 3 : 1) : i == len - 1 ? (flip ? 1 : 3) : 2, STANDS);
    }

    /** A run (as {@link #run}) that leaves out the cells that are taken or have no floor, with an end where it breaks off. */
    private void railing(String id, int x, int y, int z, int f, int len) {
        boolean alongX = f == N || f == S, flip = f == S || f == W;
        boolean[] ok = new boolean[len];
        for (int i = 0; i < len; i++) ok[i] = free(x + (alongX ? i : 0), y, z + (alongX ? 0 : i)) && floor(x + (alongX ? i : 0), y, z + (alongX ? 0 : i));
        for (int i = 0; i < len; i++) {
            if (!ok[i]) continue;
            boolean a = i == 0 || !ok[i - 1], b = i == len - 1 || !ok[i + 1];
            put("cathedral_" + id, x + (alongX ? i : 0), y, z + (alongX ? 0 : i), f, a && b ? 0 : a ? (flip ? 3 : 1) : b ? (flip ? 1 : 3) : 2, STANDS);
        }
    }

    /** A piece two cells long from the lowest of them: parts {@code p0} (its west as it faces north) and p0 + step. */
    private void pair(String id, int x, int y, int z, int f, int p0, int step, int hold) {
        boolean alongX = f == N || f == S, flip = f == S || f == W;
        put(id, x, y, z, f, flip ? p0 + step : p0, hold);
        put(id, x + (alongX ? 1 : 0), y, z + (alongX ? 0 : 1), f, flip ? p0 : p0 + step, hold);
    }

    /** A piece hung at y on a chain up to the vault (the chain's last length wears the plate). */
    private void hang(String id, int x, int y, int z) {
        int top = y + 1;
        while (top < y + 60 && !solid(x, top, z)) top++;
        if (top >= y + 60 || !free(x, y, z)) {
            errors.add("nothing to hang from: " + area + " " + id + " " + x + " " + y + " " + z);
            return;
        }
        for (int k = top - 1; k > y; k--) put("cathedral_chain", x, k, z, N, k == top - 1 ? 1 : 0, HUNG);
        put("cathedral_" + id, x, y, z, N, 0, HUNG);
    }

    /** The world's cell of a group's (mx east, mz behind) as the group faces f from (ox, oz). */
    private static int gx(int f, int ox, int mx, int mz) {
        return ox + (f == N ? mx : f == E ? -mz : f == S ? -mx : mz);
    }

    private static int gz(int f, int oz, int mx, int mz) {
        return oz + (f == N ? mz : f == E ? mx : f == S ? -mz : -mx);
    }

    private static double h(int x, int z, int salt) {
        long n = x * 73428767L ^ z * 912931L ^ salt * 0x9E3779B97F4A7C15L;
        n = (n ^ n >>> 31) * 0xBF58476D1CE4E5B9L;
        n ^= n >>> 29;
        return (n & 0xFFFFFF) / (double) 0x1000000;
    }

    /** The runner over the floor's cells x0..x1, z0..z1 at y (the floor block itself), a border round the whole. */
    private void carpet(int x0, int z0, int x1, int z1, int y) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean n = z == z0, s = z == z1, w = x == x0, e = x == x1;
                int code = n && w ? c(CARPET, N, 2) : n && e ? c(CARPET, E, 2) : s && e ? c(CARPET, S, 2) : s && w ? c(CARPET, W, 2) : n ? c(CARPET, N, 1) : e ? c(CARPET, E, 1)
                        : s ? c(CARPET, S, 1) : w ? c(CARPET, W, 1) : c(CARPET, N, 0);
                set(x, y, z, code);
            }
    }

    /** A strip of the runner along z with a border each side only. */
    private void runner(int x0, int x1, int z0, int z1, int y) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) if ((code(x, y, z) & 255) == FLOOR || (code(x, y, z) & 255) == CARPET) set(x, y, z, x == x0 ? c(CARPET, W, 1) : x == x1 ? c(CARPET, E, 1) : c(CARPET, N, 0));
    }

    // ------------------------------------------------------------------------------------------------ the nave

    /** A pier line's z of the nave (its vaulting shaft's), k from the south. */
    private static int shaftZ(int k) {
        return -353 - 10 * k;
    }

    private void nave() {
        runner(59, 61, -441, -331, 2);
        // the pews: four rows a bay between the pier lines, a block each side of the alley; the door bay keeps two
        for (int k = 1; k <= 7; k++)
            for (int r = 0; r < 4; r++) {
                int z = -355 - 10 * k - 2 * r;
                if (k == 4 && (r == 1 || r == 2)) continue;
                run("pew", 51, 3, z, N, 7);
                run("pew", 63, 3, z, N, 7);
            }
        for (int k = 1; k <= 8; k++) { // on each pier's shaft toward the nave: a long hanging, under it the day's hymns on every other
            int z = shaftZ(k);
            banner(50, 12, z, E);
            banner(70, 12, z, W);
            banner(50, 20, z, E);
            banner(70, 20, z, W);
            if (k % 2 == 0 && k != 7) {
                wall("hymn_board", 50, 5, z, E, 0);
                wall("hymn_board", 70, 5, z, W, 0);
            }
            if (k >= 2 && k != 7) { // great candles where the cross alleys meet the pew ends
                tall("standing_candle", 57, 3, z, N, 2);
                tall("standing_candle", 63, 3, z, N, 2);
            }
        }
        for (int k = 1; k <= 7; k += 2) hang("corona", 60, 16, -358 - 10 * k); // every second bay, from the vault
        for (int k = 2; k <= 6; k += 2) {
            hang("sanctuary_lamp", 53, 12, -358 - 10 * k);
            hang("sanctuary_lamp", 67, 12, -358 - 10 * k);
        }
        // the pulpit against the west arcade's pier, turned to the pews; its stair south of it
        int pz = shaftZ(7);
        part("pulpit", 50, 3, pz, E, 0);
        part("pulpit", 50, 3, pz + 1, E, 1);
        put("cathedral_pulpit_top", 50, 4, pz, E, 0, STANDS);
        put("cathedral_pulpit_top", 50, 5, pz, E, 1, STANDS);
        // the first bay: the font under its cover in the west half within four great candles, a figure with its lights in the east half
        carpet(52, -360, 56, -356, 2);
        tall("font", 54, 3, -358, N, 2);
        for (int[] d : new int[][] {{52, -360}, {56, -360}, {52, -356}, {56, -356}}) tall("standing_candle", d[0], 3, d[1], N, 2);
        part("figure", 66, 3, -358, S, 0);
        part("figure", 66, 4, -358, S, 1);
        one("votive_rack", 65, 3, -356, N);
        one("votive_rack", 67, 3, -356, N);
        one("kneeler", 66, 3, -355, N);
        // between the towers: stoups and alms boxes inside the great door, benches along the towers' walls
        one("stoup", 55, 3, -338, N);
        one("stoup", 65, 3, -338, N);
        one("alms_box", 53, 3, -338, N);
        one("alms_box", 67, 3, -338, N);
        tall("candelabrum", 56, 3, -333, N, 2); // the door stands open all night: lights just inside it
        tall("candelabrum", 64, 3, -333, N, 2);
        tribune();
        tall("censer_stand", 63, 3, -402, N, 2); // where the priest censes the alley (beside it)
        // the aisles: at each chapel wall's end a rack of lights, an alms box or a small stand, a memorial over it; ledgers in the floor
        for (int k = 0; k <= 8; k++)
            for (int s = 0; s < 2; s++) {
                int x = s == 0 ? 37 : 83, f = s == 0 ? E : W, z = shaftZ(k), pick = (k + s * 2) % 4;
                if (!solid(x - DX[f], 3, z)) continue;
                if (pick == 0) one("votive_rack", x, 3, z, f);
                else if (pick == 1) one("candle_stand", x, 3, z, f);
                else if (pick == 2) one("alms_box", x, 3, z, f);
                else {
                    part("figure", x, 3, z, f, 0);
                    part("figure", x, 4, z, f, 1 + k % 3);
                    wall("figure_canopy", x, 5, z, f, 0);
                }
                if (pick != 3) wall("memorial", x, 5, z, f, (k + s) % 3);
                if (pick == 0) one("kneeler", x + DX[f], 3, z + 1, f == E ? W : E);
            }
        for (int k = 0; k <= 7; k++)
            for (int s = 0; s < 2; s++) {
                int x = (s == 0 ? 39 : 77) + (int) (h(k, s, 1) * 5), z = -356 - 10 * k - (int) (h(k, s, 2) * 5);
                if (h(k, s, 3) < 0.7) ledgers(x, z, h(k, s, 4) < 0.5 ? N : E, k + s);
            }
        // the side doors' porches: a stoup, an alms box, lanterns
        for (int s = 0; s < 2; s++) {
            int x = s == 0 ? 33 : 87, f = s == 0 ? E : W;
            one("stoup", x, 3, -400, f);
            one("alms_box", x, 3, -395, f);
            wall("memorial", x + DX[f], 5, -401, S, 2);
            wall("hymn_board", x + DX[f], 5, -395, N, 0);
        }
    }

    /**
     * The organ gallery over the great door, between the towers: a floor of oak on joists and two stone piers twelve up,
     * a stone stair at each tower wall, a carved front with a hanging arcade; on it the great organ against the south wall
     * under the rose (a panelled base, flats and round towers of pipes of differing heights), the chair organ at the
     * gallery's edge, and the console between them.
     */
    private void tribune() {
        int gy = 12, z0 = -342, z1 = -333;
        for (int x = 49; x <= 71; x++)
            for (int z = z0; z <= z1; z++) if (free(x, gy, z)) set(x, gy, z, PLANKS);
        for (int x : new int[] {52, 58, 62, 68}) // joists under it (the door leaves swing at 55 and 65)
            for (int z = z0; z <= z1; z++) if (free(x, gy - 1, z)) set(x, gy - 1, z, c(BEAM, 1));
        for (int x : new int[] {56, 64}) {
            set(x, 3, z0, c(PIER, 0));
            for (int y = 4; y <= 10; y++) set(x, y, z0, c(PIER, 1));
            set(x, 11, z0, c(PIER, 2));
        }
        for (int x : new int[] {49, 71}) // a flight up along each tower's wall
            for (int i = 0; i < 9; i++) {
                for (int y = 3; y < 3 + i; y++) set(x, y, -351 + i, WALL);
                set(x, 3 + i, -351 + i, c(STAIR, S));
            }
        for (int i = 0; i < 9; i++) { // a rail on each flight's open side
            if (free(50, 4 + i, -351 + i)) put("cathedral_stair_rail", 50, 4 + i, -351 + i, S, 1, LOOSE);
            if (free(70, 4 + i, -351 + i)) put("cathedral_stair_rail", 70, 4 + i, -351 + i, S, 0, LOOSE);
        }
        run("gallery_front", 50, gy + 1, z0, N, 21);
        run("gallery_front", 49, gy + 1, z0 + 1, W, 6); // over the towers' arches
        run("gallery_front", 71, gy + 1, z0 + 1, E, 6);
        // the great case: towers at its ends, its quarters and its middle, flats between them rising to the middle
        int[] towers = {51, 56, 60, 64, 69}, high = {17, 14, 19, 14, 17};
        int by = gy + 1;
        run("organ_base", 51, by, z1, N, 19);
        run("organ_base", 51, by + 1, z1, N, 19);
        for (int x = 51; x <= 69; x++) {
            int t = -1;
            for (int i = 0; i < towers.length; i++) if (towers[i] == x) t = i;
            if (t >= 0) {
                for (int k = 0; k < high[t]; k++) put("cathedral_organ_round", x, by + 2 + k, z1, N, k == 0 ? 0 : k == 1 ? 1 : k == high[t] - 1 ? 3 : 2, STANDS);
                continue;
            }
            int d = Math.abs(x - 60), h = 5 + (d < 4 ? 12 - d : d < 9 ? 6 + Math.abs(d - 6) : 9); // falling from the middle tower, a dip in each side flat
            boolean westHigh = x > 60 == d < 4 || d >= 4 && d < 9 && (x < 60 ? x < 54 : x < 67);
            for (int k = 0; k < h; k++) put("cathedral_organ_rank", x, by + 2 + k, z1, N, k == 0 ? 0 : k == h - 1 ? (westHigh ? 2 : 3) : 1, STANDS);
            put("cathedral_organ_crown", x, by + 2 + h, z1, N, d == 1 ? 1 : 0, STANDS);
        }
        put("cathedral_organ_crown", 50, by, z1, N, 2, STANDS); // a spirelet at each end of the case
        put("cathedral_organ_crown", 70, by, z1, N, 2, STANDS);
        // the chair organ behind the player at the gallery's edge, the console, the player's bench
        for (int x = 58; x <= 62; x++)
            for (int k = 0; k < 4; k++) put(x == 58 || x == 62 ? "cathedral_organ_tower" : "cathedral_organ_pipes", x, by + k, z0 + 1, N, k, STANDS);
        tall("organ_console", 60, by, -337, N, 2);
        one("candle_stand", 57, by, -337, N);
        one("candle_stand", 63, by, -337, N);
        wall("hymn_board", 50, by + 1, z1, N, 0);
        run("bench", 66, by, z0 + 1, N, 3); // the singers' benches at the edge
        run("bench", 52, by, z0 + 1, N, 3);
    }

    /** A grave slab in the floor: two cells of it (variants by salt), lying along f's own length. */
    private void ledgers(int x, int z, int f, int salt) {
        int y = 3;
        for (int i = 0; i < 2; i++) {
            int lx = x + (f == E ? 0 : i), lz = z + (f == E ? i : 0);
            if (free(lx, y, lz) && (code(lx, y - 1, lz) & 255) == FLOOR) put("cathedral_ledger", lx, y, lz, f, (salt + i) % 3, STANDS);
        }
    }

    // ------------------------------------------------------------------------------------------------ the side chapels

    /** A side chapel's cell: d in from its opening (0 the screen line, 4 the cell at the outer wall), t along it from its south end (0..6); s -1 west, 1 east. */
    private final class Chapel {
        final int s, z0, in, out;

        Chapel(int s, int z0) {
            this.s = s;
            this.z0 = z0;
            in = s < 0 ? E : W; // the way a piece at the outer wall looks: into the church
            out = s < 0 ? W : E;
        }

        int x(int d) {
            return s < 0 ? 36 - d : 84 + d;
        }

        int z(int t) {
            return z0 - t;
        }

        /** The iron screen across the opening, two high, its gate's cell left open. */
        void grille() {
            for (int t = 0; t <= 6; t++)
                if (t != 3)
                    for (int k = 0; k < 2; k++) put("cathedral_grille", x(0), 3 + k, z(t), in, k, STANDS);
        }

        void altar(int t, boolean rich) {
            one("side_altar", x(4), 3, z(t), in);
            if (rich) carpet(Math.min(x(2), x(4)), z(t + 1), Math.max(x(2), x(4)), z(t - 1), 2);
        }

        void figure(int t, int which) {
            part("figure", x(4), 3, z(t), in, 0);
            part("figure", x(4), 4, z(t), in, which);
            if (solid(x(4) - DX[in], 5, z(t))) wall("figure_canopy", x(4), 5, z(t), in, 0); // not before the window's glass
        }

        /** A wall piece on the chapel's south (0) or north (1) wall, d in. */
        void onWall(String id, int end, int d, int y, int part) {
            wall(id, x(d), y, z(end == 0 ? 0 : 6), end == 0 ? N : S, part);
        }

        void kneelers(int d, int... ts) {
            for (int t : ts) one("kneeler", x(d), 3, z(t), out);
        }

        void tomb(int d, int t) { // the effigy lies along the chapel, its head to the south
            pair("cathedral_tomb_effigy", x(d), 3, z(t + 1), in == E ? W : E, 0, 1, STANDS);
        }

        void ledger(int d, int t, int salt) {
            put("cathedral_ledger", x(d), 3, z(t), in, salt % 3, STANDS);
        }
    }

    private void chapels() {
        String[] west = {"light", "tomb", "figure", "confession", "", "guild", "reliquary", "memorial"}, east = {"library", "figure", "penitent", "sacrament", "", "chantry", "banners", "tomb"};
        for (int k = 0; k < 8; k++) {
            chapel(new Chapel(-1, -355 - 10 * k), west[k], k);
            chapel(new Chapel(1, -355 - 10 * k), east[k], k + 8);
        }
        chapel(new Chapel(-1, -491), "chantry", 16); // the choir's two: the founders' chantry and the chapel of the ember
        chapel(new Chapel(1, -491), "reliquary", 17);
    }

    private void chapel(Chapel c, String theme, int n) {
        if (theme.isEmpty()) return; // a door's porch
        if (!theme.equals("penitent")) c.grille();
        switch (theme) {
            case "light" -> { // the chapel of lights: a figure bearing a light, racks of candles before it
                c.figure(3, 1);
                for (int t : new int[] {1, 2, 4, 5}) one("votive_rack", c.x(3), 3, c.z(t), c.in);
                tall("candelabrum", c.x(4), 3, c.z(1), c.in, 2);
                tall("candelabrum", c.x(4), 3, c.z(5), c.in, 2);
                c.kneelers(1, 2, 4);
                c.onWall("memorial", 0, 2, 5, 0);
            }
            case "tomb" -> {
                c.tomb(2, 2);
                c.altar(5, false);
                c.onWall("memorial", 0, 2, 5, 1);
                c.onWall("memorial", 0, 3, 5, 2);
                c.onWall("memorial", 1, 3, 5, 0);
                one("candle_stand", c.x(4), 3, c.z(0), c.in);
                put("cathedral_yew", c.x(1), 3, c.z(1), c.in, 2, STANDS);
                c.ledger(1, 5, n);
            }
            case "figure" -> {
                c.altar(3, true);
                c.figure(0, 2 + n % 2);
                c.figure(6, 1 + n % 2);
                one("candle_stand", c.x(4), 3, c.z(2), c.in);
                one("candle_stand", c.x(4), 3, c.z(4), c.in);
                c.kneelers(1, 2, 3, 4);
                c.onWall("memorial", 1, 2, 5, n % 3);
            }
            case "confession" -> {
                // the booth against the outer wall, two cells along the chapel
                pair("cathedral_confessional", c.x(4), 3, c.z(3), c.in, 0, 2, STANDS);
                pair("cathedral_confessional", c.x(4), 4, c.z(3), c.in, 1, 2, STANDS);
                run("bench", c.x(2), 3, c.z(6), S, 2);
                c.kneelers(3, 0);
                one("candle_stand", c.x(4), 3, c.z(0), c.in);
                c.onWall("memorial", 0, 2, 5, 2);
            }
            case "guild" -> { // a guild's chapel: its altar, its banners on stands, benches for the brethren, its box
                c.altar(3, true);
                tall("banner", c.x(4), 3, c.z(1), c.in, 2);
                tall("banner", c.x(4), 3, c.z(5), c.in, 2);
                run("bench", c.x(2), 3, c.z(0), N, 2);
                run("bench", c.x(2), 3, c.z(6), S, 2);
                one("alms_box", c.x(1), 3, c.z(1), c.out);
                c.onWall("memorial", 0, 4, 5, 2);
                c.onWall("memorial", 1, 4, 5, 2);
            }
            case "reliquary" -> {
                carpet(Math.min(c.x(2), c.x(4)), c.z(4), Math.max(c.x(2), c.x(4)), c.z(2), 2);
                tall("reliquary", c.x(3), 3, c.z(3), c.in, 2);
                tall("candelabrum", c.x(4), 3, c.z(2), c.in, 2);
                tall("candelabrum", c.x(4), 3, c.z(4), c.in, 2);
                c.kneelers(1, 2, 4);
                c.figure(0, 3);
                c.figure(6, 1);
                hang("sanctuary_lamp", c.x(2), 7, c.z(3));
            }
            case "memorial" -> { // the dead of the city: tablets on both walls, slabs in the floor, wreaths
                for (int d = 1; d <= 4; d++) {
                    c.onWall("memorial", 0, d, 5, d % 3);
                    c.onWall("memorial", 1, d, 5, (d + 1) % 3);
                    if (d != 4) c.onWall("memorial", d % 2, d, 4, (d + 2) % 3);
                }
                for (int t = 1; t <= 5; t += 2) {
                    c.ledger(2, t, t);
                    c.ledger(3, t, t + 1);
                }
                put("cathedral_yew", c.x(4), 3, c.z(2), c.in, 1, STANDS);
                put("cathedral_yew", c.x(4), 3, c.z(4), c.in, 1, STANDS);
                put("cathedral_yew", c.x(4), 3, c.z(3), c.in, 2, STANDS);
                one("candle_stand", c.x(4), 3, c.z(0), c.in);
                one("candle_stand", c.x(4), 3, c.z(6), c.in);
            }
            case "library" -> { // the chained books
                for (int d = 2; d <= 4; d++) {
                    put("cathedral_book_press", c.x(d), 3, c.z(0), N, 0, STANDS);
                    put("cathedral_book_press", c.x(d), 4, c.z(0), N, 1, STANDS);
                    put("cathedral_book_press", c.x(d), 3, c.z(6), S, 0, STANDS);
                    put("cathedral_book_press", c.x(d), 4, c.z(6), S, 1, STANDS);
                }
                one("reading_desk", c.x(4), 3, c.z(2), c.out);
                one("reading_desk", c.x(4), 3, c.z(4), c.out);
                run("bench", c.x(3), 3, c.z(4), c.in, 3);
                one("candle_stand", c.x(4), 3, c.z(3), c.in);
            }
            case "penitent" -> { // bare: a kneeler before a mourning figure, one light
                part("figure", c.x(4), 3, c.z(3), c.in, 0);
                part("figure", c.x(4), 4, c.z(3), c.in, 2);
                c.kneelers(2, 3);
                one("candle_stand", c.x(4), 3, c.z(5), c.in);
            }
            case "sacrament" -> {
                carpet(Math.min(c.x(2), c.x(4)), c.z(5), Math.max(c.x(2), c.x(4)), c.z(1), 2);
                tall("tabernacle", c.x(4), 3, c.z(3), c.in, 2);
                tall("standing_candle", c.x(4), 3, c.z(2), c.in, 2);
                tall("standing_candle", c.x(4), 3, c.z(4), c.in, 2);
                run("altar_rail", c.x(2), 3, c.z(5), c.in, 5);
                hang("sanctuary_lamp", c.x(3), 7, c.z(3));
                c.onWall("lavabo", 0, 3, 4, 0);
            }
            case "chantry" -> { // a bishop's chantry: his tomb, an altar at its head, his cope, figures
                carpet(Math.min(c.x(1), c.x(4)), c.z(6), Math.max(c.x(1), c.x(4)), c.z(0), 2);
                c.tomb(2, 1);
                c.altar(5, false);
                tall("vestment_stand", c.x(4), 3, c.z(3), c.in, 2);
                c.figure(0, 3);
                tall("candelabrum", c.x(4), 3, c.z(6), c.in, 2);
                c.kneelers(2, 5);
                c.onWall("memorial", 0, 2, 5, 1);
                c.onWall("memorial", 1, 2, 5, 0);
            }
            case "banners" -> { // where the processions are kept: the cross, the banners, the censer, a bare bier
                tall("processional_cross", c.x(4), 3, c.z(3), c.in, 2);
                for (int t : new int[] {1, 2, 4, 5}) tall("banner", c.x(4), 3, c.z(t), c.in, 2);
                tall("censer_stand", c.x(2), 3, c.z(0), c.in, 2);
                pair("cathedral_bier", c.x(2), 3, c.z(5), c.in, 0, 1, STANDS);
                c.onWall("memorial", 1, 3, 5, 2);
            }
            default -> throw new IllegalArgumentException(theme);
        }
    }

    // ------------------------------------------------------------------------------------------------ the crossing

    private void crossing() {
        for (int dx = -6; dx <= 6; dx++) // the marbles round the sigil: a star of eight rays in a ring
            for (int dz = -6; dz <= 6; dz++) {
                int ax = Math.abs(dx), az = Math.abs(dz);
                long r = Math.round(Math.hypot(dx, dz));
                if (ax == 0 && az == 0) continue;
                int code = r == 6 ? c(INLAY, N, 0) : ax == 0 && az <= 5 ? c(INLAY, dz < 0 ? N : S, 2) : az == 0 && ax <= 5 ? c(INLAY, dx < 0 ? W : E, 2)
                        : ax == az && ax <= 4 ? c(INLAY, dx > 0 == dz < 0 ? N : E, 1) : r == 3 && ax != az ? c(INLAY, N, 3) : -1;
                if (code >= 0) set(AX + dx, 2, CZ + dz, code);
            }
        for (int[] p : new int[][] {{54, -462}, {66, -462}, {54, -450}, {66, -450}}) hang("corona", p[0], 18, p[1]); // four, off the axis: nothing hangs before the rood
        for (int[] p : new int[][] {{51, -465, E}, {69, -465, W}, {51, -447, E}, {69, -447, W}}) { // on the four great piers: hangings two deep, a great candle at each foot
            banner(p[0], 10, p[1], p[2]);
            banner(p[0], 16, p[1], p[2]);
            banner(p[0], 22, p[1], p[2]);
        }
        for (int[] p : new int[][] {{52, -464}, {68, -464}, {52, -448}, {68, -448}}) tall("candelabrum", p[0], 3, p[1], N, 2);
        // the choir screen between the northern piers, a doorway under its loft
        int z = -468;
        for (int side = 0; side < 2; side++) { // the pulpitum, six high: a dado, three tiers of lights, the loft; the doorway under a gabled head
            int x0 = side == 0 ? 51 : 62;
            run("screen", x0, 3, z, S, 8);
            for (int y = 4; y <= 6; y++) run("screen_mid", x0, y, z, S, 8);
        }
        for (int i = 0; i < 3; i++) put("cathedral_screen_door", 59 + i, 6, z, S, 3 - i, TOLD);
        for (int x = 51; x <= 69; x++) put("cathedral_screen_top", x, 7, z, S, x == 51 ? 3 : x == 69 ? 1 : 2, x >= 59 && x <= 61 ? TOLD : STANDS);
        tall("rood", 60, 8, z, S, 3); // the rood on the loft between its lights and two figures
        for (int x : new int[] {52, 56, 64, 68}) tall("standing_candle", x, 8, z, N, 2);
        put("cathedral_figure", 58, 8, z, S, 1, STANDS);
        put("cathedral_figure", 62, 8, z, S, 3, STANDS);
        tall("banner", 57, 3, z + 1, S, 2);
        tall("banner", 63, 3, z + 1, S, 2);
        one("side_altar", 54, 3, z + 1, S); // the two small altars before the screen
        one("side_altar", 66, 3, z + 1, S);
        one("kneeler", 54, 3, z + 3, N);
        one("kneeler", 66, 3, z + 3, N);
    }

    // ------------------------------------------------------------------------------------------------ the choir

    private void choir() {
        runner(59, 61, -493, -469, 2);
        // the stalls: two rows a side facing each other, the back row a step up under its canopies
        for (int s = 0; s < 2; s++) {
            int back = s == 0 ? 50 : 70, step = s == 0 ? 51 : 69, front = s == 0 ? 52 : 68, f = s == 0 ? E : W;
            for (int z = -489; z <= -479; z++) {
                set(back, 3, z, DARK);
                set(step, 3, z, c(DARK_STAIR, s == 0 ? W : E));
            }
            run("choir_stall", back, 4, -489, f, 11);
            run("choir_stall_top", back, 5, -489, f, 11);
            run("choir_stall", front, 3, -489, f, 11);
            tall("candelabrum", front, 3, -491, N, 2);
            tall("candelabrum", front, 3, -477, N, 2);
        }
        tall("lectern", 60, 3, -484, N, 2);
        hang("corona", 60, 16, -484);
        // the sanctuary: a step up at the rail, the footpace under the high altar another
        for (int x = 50; x <= 70; x++)
            for (int z = -513; z <= -494; z++) {
                if (z < -500 && Math.hypot(x - AX, z - HZ) > 11.2 || !free(x, 3, z) || (code(x, 2, z) & 255) != FLOOR) continue;
                set(x, 3, z, z == -494 ? c(DARK_STAIR, N) : c(FLOOR, (x + z) % 2 == 0 ? 0 : 1));
            }
        for (int x = 56; x <= 64; x++)
            for (int z = -508; z <= -502; z++) set(x, 4, z, z == -502 ? c(DARK_STAIR, N) : DARK);
        carpet(57, -508, 63, -503, 4);
        for (int x = 59; x <= 61; x++) {
            for (int z = -501; z <= -495; z++) set(x, 3, z, x == 59 ? c(CARPET, W, 1) : x == 61 ? c(CARPET, E, 1) : c(CARPET, N, 0));
            set(x, 4, -502, c(DARK_STAIR, N));
        }
        run("altar_rail", 50, 4, -496, S, 9);
        run("altar_rail", 62, 4, -496, S, 9);
        run("altar", 58, 5, -506, S, 5);
        for (int x = 58; x <= 62; x++) {
            put("cathedral_altar_set", x, 6, -506, S, x == 60 ? 1 : x == 59 ? 2 : 0, STANDS);
            for (int k = 0; k < 3; k++) put(x == 60 ? "cathedral_reredos" : "cathedral_reredos_wing", x, 5 + k, -507, S, k, STANDS);
        }
        tall("tabernacle", 56, 5, -506, S, 2);
        one("credence", 64, 5, -506, W);
        tall("candelabrum", 57, 5, -503, N, 2);
        tall("candelabrum", 63, 5, -503, N, 2);
        tall("standing_candle", 56, 4, -501, N, 2);
        tall("standing_candle", 64, 4, -501, N, 2);
        tall("cathedra", 51, 4, -499, E, 3); // the archbishop's seat on the north (west) side, the sedilia across from it
        run("sedilia", 69, 4, -500, W, 3);
        hang("sanctuary_lamp", 60, 9, -500);
        tall("candelabrum", 52, 4, -497, N, 2);
        tall("candelabrum", 68, 4, -497, N, 2);
        tall("processional_cross", 54, 4, -505, S, 2);
        tall("censer_stand", 66, 4, -504, S, 2);
        for (int[] p : new int[][] {{50, -499 + 10, E}, {70, -499 + 10, W}, {50, -479, E}, {70, -479, W}}) banner(p[0], 12, p[1], p[2]);
    }

    // ------------------------------------------------------------------------------------------------ the transepts

    private void transepts() {
        for (int s = 0; s < 2; s++) {
            int m = s == 0 ? 1 : -1, o = s == 0 ? 6 : 114; // x = o + m * u, u from the gable
            // the north aisle: the arm's altar against the wall between two figures, kneelers before it, a confessional each side
            int ax = o + m * 16;
            carpet(ax - 2, -476, ax + 2, -474, 2);
            one("side_altar", ax, 3, -476, S);
            for (int d = -2; d <= 2; d += 4) {
                part("figure", ax + d, 3, -476, S, 0);
                part("figure", ax + d, 4, -476, S, d < 0 ? 1 : 3);
                wall("figure_canopy", ax + d, 5, -476, S, 0);
            }
            one("candle_stand", ax - 1, 3, -476, S);
            one("candle_stand", ax + 1, 3, -476, S);
            for (int d = -1; d <= 1; d++) one("kneeler", ax + d, 3, -473, N);
            for (int u : new int[] {6, 26}) {
                int cx = o + m * u;
                pair("cathedral_confessional", Math.min(cx, cx + m), 3, -476, S, 0, 2, STANDS);
                pair("cathedral_confessional", Math.min(cx, cx + m), 4, -476, S, 1, 2, STANDS);
            }
            // the south aisle
            int bx = o + m * 16;
            if (s == 0) { // west: the processional cross and banners in their stands, the censer
                tall("processional_cross", bx, 3, -436, N, 2);
                for (int d : new int[] {-3, -2, 2, 3}) tall("banner", bx + d, 3, -436, N, 2);
                tall("censer_stand", bx + 5, 3, -436, N, 2);
                run("bench", bx - 9, 3, -436, N, 4);
            } else { // east, by the door to the graves: the bier under its pall between four great candles, wreaths
                pair("cathedral_bier", bx, 3, -438, N, 2, 1, STANDS);
                for (int[] d : new int[][] {{-1, -439}, {2, -439}, {-1, -437}, {2, -437}}) tall("standing_candle", bx + d[0], 3, d[1], N, 2);
                put("cathedral_yew", bx - 3, 3, -436, N, 1, STANDS);
                put("cathedral_yew", bx + 4, 3, -436, N, 1, STANDS);
                run("bench", bx + 6, 3, -436, N, 4);
            }
            for (int u : new int[] {6, 26, 30}) wall("memorial", o + m * u, 4, -436, N, u % 3);
            // the arm itself: a reader's desk, hangings on the piers' shafts, a corona, slabs in the floor, a stoup and a box inside the portal
            tall("lectern", o + m * 12, 3, -449, N, 2);
            one("kneeler", o + m * 14, 3, -463, N);
            for (int u = 11; u <= 31; u += 10) {
                banner(o + m * u, 12, -466, S);
                banner(o + m * u, 12, -446, N);
            }
            hang("corona", o + m * 21, 16, CZ);
            hang("corona", o + m * 9, 16, CZ);
            for (int z : new int[] {-463, -461, -451, -449}) { // hangings on the gable wall beside the portal
                int x = o + m * 10;
                while (x != o - m * 4 && free(x - m, 12, z)) x -= m;
                for (int y = 8; y <= 20; y += 6) banner(x, y, z, s == 0 ? E : W);
            }
            one("stoup", o + m * 4, 3, -461, s == 0 ? E : W);
            one("alms_box", o + m * 4, 3, -451, s == 0 ? E : W);
            for (int i = 0; i < 6; i++) ledgers(o + m * (8 + i * 5), i % 2 == 0 ? -463 : -450, i % 3 == 0 ? E : N, i + s);
        }
    }

    // ------------------------------------------------------------------------------------------------ the chevet

    private void chevet() {
        for (int i = 0; i < 7; i++) radiating(i);
        for (int i = 0; i < 12; i++) { // the ambulatory: slabs in its floor, small lamps hung along it
            double a = Math.PI + (i + 0.5) * Math.PI / 12;
            int x = AX + (int) Math.round(Math.cos(a) * 19.5), z = HZ + (int) Math.round(Math.sin(a) * 19.5);
            if (i % 2 == 0) ledgers(x, z, i < 6 ? E : N, i);
            else hang("sanctuary_lamp", x, 9, z);
        }
        int n = 0;
        for (int x = 34; x <= 86; x++) // on its outer wall between the chapels: memorials, a light on a stand under each second
            for (int z = -527; z <= -501; z++) {
                double r = Math.hypot(x - AX, z - HZ);
                if (r < 22.5 || r > 25.6 || !free(x, 3, z) || !free(x, 5, z) || (code(x, 2, z) & 255) != FLOOR) continue;
                for (int f = 0; f < 4; f++) {
                    int bx = x - DX[f], bz = z - DZ[f];
                    if (Math.hypot(bx - AX, bz - HZ) < r + 0.6 || !solid(bx, 3, bz) || !solid(bx, 4, bz) || !solid(bx, 5, bz)) continue;
                    if (n++ % 3 == 0) {
                        wall("memorial", x, 5, z, f, n % 3);
                        if (n % 2 == 0) one("candle_stand", x, 3, z, f);
                    }
                    break;
                }
            }
        // the dead along it: wall tombs under their arches against the outer piers, effigies against the sanctuary's side; more slabs; a great candle each side of every chapel's mouth
        List<int[]> tombs = new ArrayList<>();
        for (int z = -531; z <= -502; z++)
            for (int x = 30; x <= 90; x++) {
                double r = Math.hypot(x - AX, z - HZ);
                if (r < 13.5 || r > 24.5) continue;
                for (int f = 0; f < 4; f++) {
                    int x2 = x + (f % 2 == 0 ? 1 : 0), z2 = z + (f % 2 == 0 ? 0 : 1), bx = x - DX[f], bz = z - DZ[f];
                    boolean ok = true, crowded = false;
                    for (int[] q : new int[][] {{x, z}, {x2, z2}})
                        ok &= free(q[0], 3, q[1]) && free(q[0], 4, q[1]) && (code(q[0], 2, q[1]) & 255) == FLOOR && solid(q[0] - DX[f], 3, q[1] - DZ[f]) && solid(q[0] - DX[f], 4, q[1] - DZ[f])
                                && free(q[0] + DX[f], 3, q[1] + DZ[f]) && free(q[0] + 2 * DX[f], 3, q[1] + 2 * DZ[f]);
                    for (int[] t : tombs) crowded |= Math.max(Math.abs(t[0] - x), Math.abs(t[1] - z)) < 6;
                    if (!ok || crowded) continue;
                    if (Math.hypot(bx - AX, bz - HZ) > r) {
                        pair("cathedral_wall_tomb", x, 3, z, f, 0, 2, STANDS);
                        pair("cathedral_wall_tomb", x, 4, z, f, 1, 2, STANDS);
                    } else pair("cathedral_tomb_effigy", x, 3, z, f, 0, 1, STANDS);
                    tombs.add(new int[] {x, z});
                    break;
                }
            }
        for (int i = 0; i < 12; i++) {
            double a = Math.PI + (i + 0.5) * Math.PI / 12;
            ledgers(AX + (int) Math.round(Math.cos(a) * 16.5), HZ + (int) Math.round(Math.sin(a) * 16.5), i % 2 == 0 ? N : E, i + 3);
        }
        for (int i = 0; i < 7; i++) {
            double a = Math.PI + (i + 0.5) * Math.PI / 7;
            for (int d = -3; d <= 3; d += 6) {
                int x = AX + (int) Math.round(Math.cos(a) * 25 - Math.sin(a) * d), z = HZ + (int) Math.round(Math.sin(a) * 25 + Math.cos(a) * d);
                if (free(x, 3, z) && free(x, 4, z) && (code(x, 2, z) & 255) == FLOOR && x != AX) tall("standing_candle", x, 3, z, N, 2);
            }
        }
    }

    /** One of the seven chapels round the ambulatory, i from the west: its own cells found from its middle, its altar at its far end. */
    private void radiating(int i) {
        double a = Math.PI + (i + 0.5) * Math.PI / 7, ca = Math.cos(a), sa = Math.sin(a);
        int f = Math.abs(ca) > Math.abs(sa) ? (ca > 0 ? W : E) : S; // the way its altar looks: back in
        if (i == 3) { // the Chapel of the First Light, straight and deep: an altar and reredos on a step, the richest
            for (int x = 57; x <= 63; x++) {
                set(x, 3, -537, c(DARK_STAIR, N));
                for (int z = -540; z <= -538; z++) set(x, 3, z, DARK);
            }
            carpet(58, -540, 62, -538, 3);
            carpet(59, -536, 61, -528, 2);
            run("altar", 59, 4, -539, S, 3);
            for (int x = 59; x <= 61; x++) {
                put("cathedral_altar_set", x, 5, -539, S, x - 59, STANDS);
                for (int k = 0; k < 3; k++) put(x == 60 ? "cathedral_reredos" : "cathedral_reredos_wing", x, 4 + k, -540, S, k, STANDS);
            }
            tall("candelabrum", 58, 4, -538, N, 2);
            tall("candelabrum", 62, 4, -538, N, 2);
            hang("sanctuary_lamp", 60, 9, -536);
            for (int z = -534; z <= -530; z += 2) {
                one("kneeler", 58, 3, z, N);
                one("kneeler", 62, 3, z, N);
            }
            for (int z = -535; z <= -529; z += 3) {
                wall("memorial", 57, 5, z, E, (z + 600) % 3);
                wall("memorial", 63, 5, z, W, (z + 601) % 3);
            }
            part("figure", 57, 3, -536, E, 0);
            part("figure", 57, 4, -536, E, 1);
            wall("figure_canopy", 57, 5, -536, E, 0);
            part("figure", 63, 3, -536, W, 0);
            part("figure", 63, 4, -536, W, 3);
            wall("figure_canopy", 63, 5, -536, W, 0);
            for (int x = 57; x <= 63; x++) // its iron screen, the gate's cell open
                if (x != 60) for (int k = 0; k < 2; k++) put("cathedral_grille", x, 3 + k, -527, S, k, STANDS);
            tall("reliquary", 60, 3, -533, S, 2);
            return;
        }
        // the cells of the chapel: from its middle, as far as the ambulatory's outer wall line
        int sx = AX + (int) Math.round(ca * 30.5), sz = HZ + (int) Math.round(sa * 30.5);
        List<int[]> cells = new ArrayList<>();
        Map<Long, Boolean> seen = new HashMap<>();
        List<int[]> queue = new ArrayList<>(List.of(new int[] {sx, sz}));
        seen.put(key(sx, 0, sz), true);
        for (int q = 0; q < queue.size(); q++) {
            int[] p = queue.get(q);
            if (!free(p[0], 3, p[1]) || (code(p[0], 2, p[1]) & 255) != FLOOR || Math.hypot(p[0] - AX, p[1] - HZ) < 27 || p[1] > -502) continue;
            cells.add(p);
            for (int d = 0; d < 4; d++) if (seen.put(key(p[0] + DX[d], 0, p[1] + DZ[d]), true) == null) queue.add(new int[] {p[0] + DX[d], p[1] + DZ[d]});
        }
        if (cells.size() < 12) {
            errors.add("no radiating chapel " + i + " at " + sx + " " + sz + ": " + cells.size());
            return;
        }
        // against its far wall: the cells with the wall behind them as the altar looks, deepest first
        List<int[]> back = new ArrayList<>();
        for (int[] p : cells) if (solid(p[0] - DX[f], 3, p[1] - DZ[f]) && solid(p[0] - DX[f], 4, p[1] - DZ[f])) back.add(p);
        java.util.function.ToDoubleFunction<int[]> deep = p -> (p[0] - AX) * ca + (p[1] - HZ) * sa - 1.5 * Math.abs((p[0] - AX) * sa - (p[1] - HZ) * ca); // far in, and near the chapel's own axis
        back.sort((p, q) -> Double.compare(deep.applyAsDouble(q), deep.applyAsDouble(p)));
        if (back.isEmpty()) {
            errors.add("no wall in radiating chapel " + i);
            return;
        }
        int[] at = back.get(0);
        int side = (f + 1) % 4;
        String[] themes = {"tomb", "figure", "memorial", "", "guild", "sacrament", "reliquary"};
        String theme = themes[i];
        if (theme.equals("sacrament")) tall("tabernacle", at[0], 3, at[1], f, 2);
        else one("side_altar", at[0], 3, at[1], f);
        for (int d = -1; d <= 1; d += 2) { // a light each side of it, where there is room
            int x = at[0] + DX[side] * d, z = at[1] + DZ[side] * d;
            if (free(x, 3, z) && free(x, 4, z) && floor(x, 3, z) && (code(x, 2, z) & 255) == FLOOR) tall(theme.equals("reliquary") || theme.equals("sacrament") ? "candelabrum" : "standing_candle", x, 3, z, f, 2);
        }
        int kx = at[0] + DX[f] * 2, kz = at[1] + DZ[f] * 2;
        for (int d = -1; d <= 1; d += 2) if (free(kx + DX[side] * d, 3, kz + DZ[side] * d) && (code(kx + DX[side] * d, 2, kz + DZ[side] * d) & 255) == FLOOR) one("kneeler", kx + DX[side] * d, 3, kz + DZ[side] * d, (f + 2) % 4);
        // on its other walls, by theme; what is left of the floor takes a slab or two
        int hung = 0;
        for (int[] p : cells) {
            if (taken.containsKey(key(p[0], 3, p[1])) || Math.abs(p[0] - at[0]) + Math.abs(p[1] - at[1]) < 3) continue;
            for (int w = 0; w < 4; w++) {
                int bx = p[0] - DX[w], bz = p[1] - DZ[w];
                if (w == f || !solid(bx, 3, bz) || !solid(bx, 4, bz) || !solid(bx, 5, bz) || !free(p[0], 4, p[1]) || !free(p[0], 5, p[1]) || h(p[0], p[1], 9) > 0.55) continue;
                switch (theme) {
                    case "tomb", "memorial" -> wall("memorial", p[0], 5, p[1], w, hung % 3);
                    case "figure", "reliquary" -> {
                        if (hung < 2) {
                            part("figure", p[0], 3, p[1], w, 0);
                            part("figure", p[0], 4, p[1], w, 1 + (hung + i) % 3);
                            wall("figure_canopy", p[0], 5, p[1], w, 0);
                        } else wall("memorial", p[0], 5, p[1], w, hung % 3);
                    }
                    case "guild" -> {
                        if (hung < 3) tall("banner", p[0], 3, p[1], w, 2);
                        else wall("memorial", p[0], 5, p[1], w, 2);
                    }
                    default -> wall("memorial", p[0], 5, p[1], w, hung % 3);
                }
                hung++;
                break;
            }
        }
        int mx = AX + (int) Math.round(ca * 31), mz = HZ + (int) Math.round(sa * 31);
        if (theme.equals("tomb") && free(mx, 3, mz) && free(mx + (f == S ? 1 : 0), 3, mz + (f == S ? 0 : 1))) pair("cathedral_tomb_effigy", mx, 3, mz, f == S ? N : f, 0, 1, STANDS);
        else if (theme.equals("reliquary") && free(mx, 3, mz) && free(mx, 4, mz)) tall("reliquary", mx, 3, mz, f, 2);
        else ledgers(mx, mz, f == S ? N : E, i);
    }

    // ------------------------------------------------------------------------------------------------ the crypt

    private void crypt() {
        int y = -7;
        for (int k = 0; k < 10; k++) { // the bishops down both aisles, between the pier lines: chests, effigies, table tombs by turns; bones in the walls over them
            int z = -497 + 6 * k;
            if (z >= -485 && z <= -480) continue; // the stairs come down here
            for (int s = 0; s < 2; s++) {
                int x = s == 0 ? 51 : 68, wx = s == 0 ? 49 : 71, f = s == 0 ? E : W, kind = (k + s) % 4;
                pair(kind == 1 ? "cathedral_tomb_effigy" : kind == 3 ? "cathedral_table_tomb" : "cathedral_sarcophagus", x, y, z, k % 2 == 0 ? N : S, 0, 1, STANDS);
                if (kind == 2) put("cathedral_yew", x + (s == 0 ? 2 : -1), y, z, N, 2, STANDS); // a wreath laid by it
                if (kind == 0) one("candle_stand", x + (s == 0 ? 2 : -1), y, z, N);
                wall("bone_niche", wx, y + 1, z - 2, f, k % 2);
                if (k < 9) wall("bone_niche", wx, y + 1, z + 2, f, (k + 1) % 2);
                if (k % 2 == 0) wall("bone_niche", wx, y + 2, z - 2, f, (k / 2) % 2);
                wall("crypt_lamp", wx, y + 2, z, f, 0);
            }
        }
        for (int k = 0; k < 10; k++) { // a cresset on every pier, toward the middle
            wall("crypt_lamp", 57, y + 1, -500 + 6 * k, E, 0);
            wall("crypt_lamp", 63, y + 1, -500 + 6 * k, W, 0);
        }
        // the founder's shrine at the alley's head: on two black steps a wall tomb under its arch, relics and great lights before it, a lamp over it, the runner up to it
        for (int x = 58; x <= 62; x++) {
            for (int z = -500; z <= -498; z++) set(x, y, z, DARK);
            set(x, y, -497, c(DARK_STAIR, N));
        }
        carpet(59, -496, 61, -487, y - 1);
        for (int x : new int[] {58, 61}) {
            pair("cathedral_wall_tomb", x, y + 1, -500, S, 0, 2, STANDS);
            pair("cathedral_wall_tomb", x, y + 2, -500, S, 1, 2, STANDS);
        }
        tall("reliquary", 60, y + 1, -500, S, 2);
        tall("candelabrum", 58, y + 1, -498, N, 2);
        tall("candelabrum", 62, y + 1, -498, N, 2);
        tall("standing_candle", 58, y, -496, N, 2);
        tall("standing_candle", 62, y, -496, N, 2);
        one("kneeler", 59, y, -494, N);
        one("kneeler", 61, y, -494, N);
        for (int z : new int[] {-489, -477, -471}) pair("cathedral_tomb_effigy", 60, y, z, N, 0, 1, STANDS);
        for (int z = -465; z <= -447; z += 6) put("cathedral_ledger", 60, y, z, N, (z + 600) % 3, STANDS);
        for (int x = 59; x <= 61; x++) // the blind arch toward the catacombs: its iron, a gate leaf in the middle
            for (int k = 0; k < 2; k++) put("cathedral_grille", x, y + k, -441, N, k + (x == 60 ? 2 : 0), TOLD);
    }

    // ------------------------------------------------------------------------------------------------ the towers

    private void towers() {
        for (int s = 0; s < 2; s++) {
            // the bell cage fills the chamber: sixteen posts of heavy oak, a grid of beams on them at two heights, the bourdon in the
            // middle bay, three great bells in the bay column toward the wall (their ropes go down to the ringers) and three
            // across from them, the trebles under the upper beams; a walk with a rail round the walls at the lower beams' height
            int x0 = s == 0 ? 27 : 75;
            int[] px = {x0 + 2, x0 + 7, x0 + 11, x0 + 16}, pz = {-346, -341, -337, -332};
            int[] bear = {px[0] + 1, px[1], px[2], px[2] + 4}; // the bearers the headstocks' gudgeons lie on, one cell under the lower beams
            for (int x : px)
                for (int z : pz)
                    for (int y = 63; y <= 72; y++) {
                        boolean joint = y == 67 || y == 72, sill = y == 63;
                        put(joint || sill ? "cathedral_bell_cage" : "cathedral_bell_frame", x, y, z, y == 66 ? E : N, joint ? 0 : sill ? 2 : y == 66 ? 3 : 0, STANDS);
                    }
            for (int x : new int[] {px[0] + 1, px[2] + 4}) // the two bearers off the posts' lines stand on short posts of their own
                for (int z : new int[] {pz[0], pz[3]}) for (int y = 63; y <= 66; y++) put("cathedral_bell_cage", x, y, z, E, y == 63 ? 2 : y == 66 ? 3 : 0, STANDS);
            for (int x : bear) for (int z = pz[0]; z <= pz[3]; z++) if (free(x, 66, z)) put("cathedral_bell_frame", x, 66, z, E, 2, LOOSE);
            for (int y : new int[] {67, 72}) {
                int lo = y == 67 ? 0 : 2, hi = y == 67 ? 18 : 16; // the lower ones run on to the walls and carry the walk
                for (int z : pz) for (int u = lo; u <= hi; u++) if (free(x0 + u, y, z)) put("cathedral_bell_frame", x0 + u, y, z, N, 2, LOOSE);
                for (int x : px) for (int z = -348 + lo; z <= -348 + hi; z++) if (free(x, y, z)) put("cathedral_bell_frame", x, y, z, E, 2, LOOSE);
            }
            for (int u = 0; u <= 18; u++)
                for (int z = -348; z <= -330; z++) {
                    int ring = Math.min(Math.min(u, 18 - u), Math.min(z + 348, -330 - z));
                    if (ring > 1 || !free(x0 + u, 68, z) || (code(x0 + u, 68, z) & 255) == LADDER || (code(x0 + u, 67, z) & 255) == LADDER) continue;
                    set(x0 + u, 68, z, PLANKS);
                }
            railing("handrail", x0 + 2, 69, -347, S, 15); // a plain rail on the walk's inner edge
            railing("handrail", x0 + 2, 69, -331, N, 15);
            railing("handrail", x0 + 1, 69, -346, E, 15);
            railing("handrail", x0 + 17, 69, -346, W, 15);
            int rope = s == 0 ? 0 : 2; // the bay column whose bells are rung from below
            int[] bz = {-344, -339, -335};
            for (int col = 0; col <= 2; col += 2)
                for (int z : bz) {
                    int bx = px[col] + (col == 0 ? 2 : 1); // its gudgeons on two bearers
                    put("cathedral_great_bell", bx, 65, z, N, 0, LOOSE);
                    put("cathedral_bell_wheel", bx + 2, 66, z, N, 0, LOOSE);
                    if (col != rope) continue;
                    int rx = bx + 2;
                    for (int ry = 65; ry >= 3; ry--) { // its rope down through the two floors to the ringers' chamber
                        if (ry == 4) continue; // the sally's tail hangs here
                        boolean through = !airy(code(rx, ry, z) < 0 ? -1 : code(rx, ry, z) & 255);
                        put("cathedral_bell_rope", rx, ry, z, N, ry == 3 ? 3 : ry == 5 ? 1 : through ? 2 : 0, through ? TOLD : ry == 3 ? STANDS : HUNG);
                    }
                }
            put("cathedral_bourdon", px[1] + 2, 65, -339, N, 0, LOOSE);
            for (int z : new int[] {-341, -337}) for (int x : new int[] {px[0] + 2, px[1] + 2, px[3] - 2}) put("cathedral_treble_bell", x, 71, z, N, 0, HUNG);
            put("cathedral_treble_bell", px[1] + 2, 71, -346, N, 0, HUNG);
            put("cathedral_treble_bell", px[1] + 2, 71, -332, N, 0, HUNG);
            for (int y : new int[] {66, 71}) { // braces from the posts up to the beams, on the cage's four faces
                for (int z : new int[] {pz[0], pz[3]})
                    for (int x : px) {
                        if (x != px[3] && free(x + 1, y, z)) put("cathedral_bell_cage", x + 1, y, z, N, 1, LOOSE);
                        if (x != px[0] && free(x - 1, y, z)) put("cathedral_bell_cage", x - 1, y, z, S, 1, LOOSE);
                    }
                for (int x : new int[] {px[0], px[3]})
                    for (int z : pz) {
                        if (z != pz[3] && free(x, y, z + 1)) put("cathedral_bell_cage", x, y, z + 1, E, 1, LOOSE);
                        if (z != pz[0] && free(x, y, z - 1)) put("cathedral_bell_cage", x, y, z - 1, W, 1, LOOSE);
                    }
            }
            // the ringers' gear below: a bench, the peal board, a light; and the same up in the belfry by the ladder
            int wx = s == 0 ? 27 : 93, wf = s == 0 ? E : W;
            run("bench", wx, 3, -344, wf, 4);
            wall("hymn_board", wx, 5, -338, wf, 0);
            one("candle_stand", wx, 3, -346, N);
            wall("tool_rack", wx, 4, -347, wf, 0);
            wall("tool_rack", wx, 5, -347, wf, 1);
            one("candle_stand", s == 0 ? 35 : 85, 63, -330, N);
            run("bench", s == 0 ? 37 : 83, 63, -348, N, 3);
            one("candle_stand", s == 0 ? 27 : 93, 69, -348, N); // a light on the walk
            one("candle_stand", s == 0 ? 45 : 75, 69, -330, N);
            // inside the tower's portal: a stoup, a box
            one("stoup", s == 0 ? 39 : 81, 3, -334, s == 0 ? W : E);
            one("alms_box", s == 0 ? 43 : 79, 3, -346, N);
        }
    }

    // ------------------------------------------------------------------------------------------------ the close

    private void close() {
        for (CapitalCathedralGrounds.Spot s : spots) {
            int x = s.x(), y = s.y(), z = s.z(), f = s.facing();
            boolean chapter = x >= 5 && x <= 23 && z >= -380 && z <= -360, range = x <= 0;
            if (chapter && !s.what().equals("stoup") || range && (s.what().equals("cot") || s.what().equals("lectern"))) continue; // these rooms are set whole below
            switch (s.what()) {
                case "cloister_bench" -> widen("cloister_bench", x, y, z, f, z > -380 && x > 5 ? 1 : 2); // the chapter house's are short: its walls turn
                case "stoup", "alms_box", "kneeler" -> put("cathedral_" + s.what(), x, y, z, f, 0, TOLD);
                case "lectern" -> tall("lectern", x, y, z, f, 2);
                case "cathedra" -> tall("cathedra", x, y, z, f, 3);
                case "scriptorium_desk" -> one("scriptorium_desk", x, y, z, f);
                case "vestment_press", "chalice_cupboard" -> tall(s.what(), x, y, z, f, 2);
                case "reliquary" -> tall("reliquary", x, y, z, f, 2);
                case "cot" -> { // head to the wall
                    int w = (f + 2) % 4;
                    put("cot", x + DX[w], y, z + DZ[w], w, 1, STANDS);
                    put("cot", x, y, z, w, 0, STANDS);
                }
                default -> {
                }
            }
        }
        refectory();
        // the parlour: the scriptorium's corner by the east windows, books, a reading desk; a stand by the stair
        one("scriptorium_desk", -3, 1, -400, W);
        one("scriptorium_desk", -3, 1, -396, W);
        for (int x = -9; x <= -7; x++) {
            put("cathedral_book_press", x, 1, -403, S, 0, STANDS);
            put("cathedral_book_press", x, 2, -403, S, 1, STANDS);
        }
        one("reading_desk", -6, 1, -394, N);
        one("candle_stand", -10, 1, -393, N);
        one("candle_stand", -1, 1, -383, N);
        dormitory();
        chapterHouse();
        // the sacristy: the vesting table, the archbishop's cope, the lavabo, the cross and censer of the day; above it the treasury
        run("table", 100, 3, -490, N, 4);
        tall("vestment_stand", 106, 3, -491, S, 2);
        tall("vestment_stand", 108, 3, -491, S, 2);
        wall("lavabo", 105, 4, -483, N, 0);
        tall("processional_cross", 110, 3, -487, W, 2);
        tall("censer_stand", 110, 3, -493, W, 2);
        tall("banner", 110, 3, -495, W, 2);
        one("candle_stand", 96, 3, -492, N);
        one("candle_stand", 104, 3, -486, N);
        for (int x = 97; x <= 109; x += 4) tall("chalice_cupboard", x, 10, -496, S, 2);
        for (int[] d : new int[][] {{103, -491}, {105, -491}, {103, -489}, {105, -489}}) one("candle_stand", d[0], 10, d[1], N);
        tall("vestment_press", 96, 10, -487, E, 2);
        tall("vestment_press", 96, 10, -490, E, 2);
        run("table", 107, 10, -487, N, 3);
    }

    /** A wall piece where there is a wall and room for it; else nothing. */
    private boolean hung(String id, int x, int y, int z, int f, int part) {
        return free(x, y, z) && solid(x - DX[f], y, z - DZ[f]) && wall(id, x, y, z, f, part);
    }

    /**
     * The refectory (x -10..-1, z -430..-409, its door in the south wall): two long boards down the room with benches on
     * both sides, the high table across its head on a dais, the reader's pulpit in the east wall, the hatch from the
     * kitchen by the door, wainscot round the walls, hangings behind the high table, a brace under every beam's end.
     */
    private void refectory() {
        for (int x = -10; x <= -1; x++) {
            for (int z = -430; z <= -428; z++) set(x, 1, z, DARK);
            set(x, 1, -427, c(DARK_STAIR, N));
        }
        run("refectory_table", -8, 2, -429, S, 6);
        run("bench", -8, 2, -430, S, 2);
        one("choir_stall", -6, 2, -430, S); // the abbot's seat and the prior's
        one("choir_stall", -5, 2, -430, S);
        run("bench", -4, 2, -430, S, 2);
        tall("candelabrum", -10, 2, -429, N, 2);
        tall("candelabrum", -1, 2, -429, N, 2);
        banner(-9, 3, -430, S);
        banner(-2, 3, -430, S);
        for (int side = 0; side < 2; side++) {
            int t = side == 0 ? -8 : -3;
            run("refectory_table", t, 1, -424, side == 0 ? E : W, 13);
            run("bench", t - 1, 1, -424, E, 13);
            run("bench", t + 1, 1, -424, W, 13);
        }
        for (int k = 0; k < 3; k++) wall("refectory_pulpit", -1, 2 + k, -418, W, k);
        set(-1, 1, -416, c(STAIR, N)); // two steps up to it along the wall
        set(-1, 1, -417, WALL);
        set(-1, 2, -417, c(STAIR, N));
        for (int side = 0; side < 2; side++) { // hangings over the wainscot, wherever the wall is whole between two braces
            int x = side == 0 ? -10 : -1, f = side == 0 ? E : W, last = -999;
            for (int z = -427; z <= -411; z++) {
                if (Math.floorMod(z + 429, 3) == 0 || z - last < 6 || Math.abs(z + 417) < 3 && side == 1 || !free(x, 2, z) || !solid(x - DX[f], 3, z - DZ[f]) || !solid(x - DX[f], 5, z - DZ[f])) continue;
                banner(x, 2, z, f);
                if (!free(x, 2, z)) last = z;
            }
        }
        hung("serving_hatch", -9, 2, -409, N, 0);
        one("table", -9, 1, -410, N); // the board under the hatch
        wall("lavabo", -3, 2, -409, N, 0);
        for (int z = -426; z <= -410; z++) {
            hung("wainscot", -10, 1, z, E, 0);
            hung("wainscot", -1, 1, z, W, 0);
        }
        for (int x = -10; x <= -1; x++) if (x < -6 || x > -5) hung("wainscot", x, 1, -409, N, 0);
        for (int z = -429; z <= -411; z += 3) { // under the beams
            hung("brace", -10, 5, z, E, 0);
            hung("brace", -1, 5, z, W, 0);
        }
        hang("corona", -5, 4, -423);
        hang("corona", -5, 4, -414);
    }

    /**
     * The dormitory over it (x -10..-1, z -430..-382, the stair in its south-west corner): the roof boarded under its
     * slates with king posts and purlins, a row of cells down each wall (a low partition, the cot head to the wall, a
     * chest, a mat, pegs on the wall), night lamps down the middle, a prayer corner at its south end.
     */
    private void dormitory() {
        for (int z = -430; z <= -382; z++) {
            for (int x = -10; x <= -1; x++)
                for (int y = 14; y <= 20; y++) {
                    int m = code(x, y + 1, z) < 0 ? -1 : code(x, y + 1, z) & 255;
                    if ((m == SLATE_STAIR || m == SLATE || m == SLATE_SLAB) && free(x, y, z)) {
                        set(x, y, z, PLANKS);
                        break;
                    }
                }
            if (free(-8, 15, z) && !free(-8, 16, z)) set(-8, 15, z, c(BEAM, 1)); // a purlin under each slope
            if (free(-3, 15, z) && !free(-3, 16, z)) set(-3, 15, z, c(BEAM, 1));
        }
        for (int z = -428; z <= -386; z += 6) // a king post pair on every tie beam
            for (int x = -6; x <= -5; x++) for (int y = 14; y <= 17; y++) if (free(x, y, z)) set(x, y, z, c(BEAM, 0, 1));
        int n = 0;
        for (int side = 0; side < 2; side++) {
            int wx = side == 0 ? -10 : -1, in = side == 0 ? 1 : -1, wf = side == 0 ? E : W;
            for (int p = -427; p <= -391; p += 4) { // a partition, and the cell south of it; the first cell lies against the north wall
                run("cell_partition", side == 0 ? -10 : -3, 8, p, N, 3);
                for (int c0 : p == -427 ? new int[] {-430, p + 1} : new int[] {p + 1}) {
                    if (c0 + 2 > -390) continue;
                    put("cot", wx, 8, c0, wf, 1, STANDS);
                    put("cot", wx + in, 8, c0, wf, 0, STANDS);
                    one("chest", wx, 8, c0 + 2, wf);
                    put("cathedral_mat", wx + in, 8, c0 + 1, wf, n % 3, STANDS);
                    hung("peg_rail", wx, 9, c0 + 1, wf, n++ % 3);
                }
            }
        }
        for (int z = -425; z <= -393; z += 8) one("candle_stand", z % 16 == -9 ? -7 : -4, 8, z, N); // night lamps
        // the oratory: the south-east corner screened off, its way in by the east wall
        carpet(-5, -386, -1, -382, 7);
        run("gallery_front", -5, 8, -386, N, 3);
        run("gallery_front", -5, 8, -385, W, 4);
        one("side_altar", -3, 8, -382, N);
        part("figure", -1, 8, -382, N, 0);
        part("figure", -1, 9, -382, N, 2);
        tall("standing_candle", -4, 8, -382, N, 2);
        tall("standing_candle", -2, 8, -382, N, 2);
        one("kneeler", -3, 8, -384, N);
        one("kneeler", -4, 8, -384, N);
        banner(-1, 9, -384, W);
        hang("sanctuary_lamp", -3, 11, -383);
    }

    /**
     * The chapter house (eight walls about 14, -370, its door north): one stone bench round all its walls, a seat on a
     * footpace, broken only by the door and by the cathedra opposite it; a blind arcade over the bench under the windows;
     * the reader's desk before the cathedra; the chapter's books and chests by the door.
     */
    private void chapterHouse() {
        int cx = 14, cz = -370;
        Map<Long, Integer> seat = new LinkedHashMap<>();
        for (int x = 5; x <= 23; x++)
            for (int z = -379; z <= -361; z++) {
                if (!free(x, 1, z) || Math.hypot(x - cx, z - cz) < 4 || Math.abs(x - cx) <= 1 && z <= -377) continue;
                int[] order = Math.abs(x - cx) > Math.abs(z - cz) ? new int[] {x > cx ? E : W, z > cz ? S : N} : new int[] {z > cz ? S : N, x > cx ? E : W};
                for (int w : order)
                    if (solid(x + DX[w], 1, z + DZ[w]) && solid(x + DX[w], 2, z + DZ[w])) {
                        seat.put(key(x, 1, z), w);
                        break;
                    }
            }
        for (int x = 5; x <= 23; x++) // the footpace before the seats
            for (int z = -379; z <= -361; z++) {
                if (!free(x, 1, z) || seat.containsKey(key(x, 1, z)) || Math.hypot(x - cx, z - cz) < 4 || Math.abs(x - cx) <= 1 && z <= -376) continue;
                boolean by = false;
                for (int w = 0; w < 4; w++) by |= seat.containsKey(key(x + DX[w], 1, z + DZ[w]));
                if (by && !(x == cx && z == -364)) set(x, 1, z, SLAB);
            }
        for (Map.Entry<Long, Integer> e : seat.entrySet()) {
            int x = (int) (e.getKey() >> 40) - 512, z = (int) (e.getKey() & 0xFFFFF) - 4096, w = e.getValue(), out = (w + 2) % 4;
            if (x == cx && z == -363) continue; // the cathedra's place
            if (z == -378 && (x == 12 || x == 16)) tall("book_press", x, 1, z, S, 2);
            else if (z == -378 && (x == 11 || x == 17)) one("chest", x, 1, z, S);
            else {
                set(x, 1, z, c(STAIR, w));
                if (free(x, 2, z) && free(x, 3, z) && solid(x + DX[w], 3, z + DZ[w])) {
                    wall("blind_arcade", x, 2, z, out, 0);
                    wall("blind_arcade", x, 3, z, out, 1);
                }
            }
        }
        for (int k = 0; k < 3; k++) put("cathedral_cathedra", cx, 1 + k, -363, N, k, k == 0 ? TOLD : STANDS);
        tall("lectern", cx, 1, -365, N, 2);
        one("candle_stand", 12, 1, -367, N);
        one("candle_stand", 16, 1, -367, N);
        hang("corona", cx - 5, 7, cz);
        hang("corona", cx + 5, 7, cz);
    }

    /** A run about (x, z) along the wall behind f, as far as n to each side where the floor is free. */
    private void widen(String id, int x, int y, int z, int f, int n) {
        int side = (f + 1) % 4, lo = 0, hi = 0;
        while (lo < n && free(x - DX[side] * (lo + 1), y, z - DZ[side] * (lo + 1)) && floor(x - DX[side] * (lo + 1), y, z - DZ[side] * (lo + 1))) lo++;
        while (hi < n && free(x + DX[side] * (hi + 1), y, z + DZ[side] * (hi + 1)) && floor(x + DX[side] * (hi + 1), y, z + DZ[side] * (hi + 1))) hi++;
        int ax = x - DX[side] * lo, az = z - DZ[side] * lo, bx = x + DX[side] * hi, bz = z + DZ[side] * hi;
        run(id, Math.min(ax, bx), y, Math.min(az, bz), f, lo + hi + 1);
    }

    // ------------------------------------------------------------------------------------------------ the graves

    private void graves() {
        int low = CapitalCathedralGrounds.LOW;
        for (CapitalCathedralGrounds.Spot s : spots) {
            int x = s.x(), y = s.y(), z = s.z(), f = s.facing();
            double r = h(x, z, 21), t = h(x, z, 22);
            boolean upper = y > 0;
            int turn = t < 0.80 ? f : t < 0.92 ? (f + 2) % 4 : t < 0.96 ? (f + 1) % 4 : (f + 3) % 4;
            switch (s.what()) {
                case "headstone" -> {
                    boolean old = upper ? r < 0.75 : r < 0.18;
                    put(old ? "cathedral_headstone_old" : "cathedral_headstone", x, y, z, old ? turn : t < 0.88 ? f : (f + 2) % 4, upper && !old ? 3 : (int) (h(x, z, 23) * 4), TOLD);
                    if (!upper && h(x, z, 24) < 0.22 && free(x + 2, y, z)) put("cathedral_grave_marker", x + 2, y, z, f, 2, LOOSE); // a footstone
                    else if (!upper && h(x, z, 24) > 0.9 && free(x + 1, y, z)) put("cathedral_yew", x + 1, y, z, f, 2, LOOSE); // a wreath on the grave
                }
                case "grave_cross" -> {
                    put("cathedral_grave_cross", x, y, z, f, 0, TOLD);
                    put("cathedral_grave_cross", x, y + 1, z, f, 1, STANDS);
                }
                case "grave_marker" -> put("cathedral_grave_marker", x, y, z, t < 0.85 ? f : (f + 2) % 4, r < 0.7 ? 0 : r < 0.9 ? 1 : 2, TOLD);
                case "ledger" -> { // the slab over the whole grave, flush in the turf
                    for (int i = 0; i < 3; i++) {
                        put("cathedral_ledger", x + i, y, z, N, (int) (h(x, z, 25) * 3), TOLD);
                        set(x + i, y - 1, z, TRIM);
                    }
                }
                case "table_tomb" -> {
                    pair("cathedral_table_tomb", x, y, z, f, 0, 1, TOLD);
                    set(x, y + 1, z, AIR);
                    set(x + 1, y + 1, z, AIR);
                }
                case "grave_lantern" -> put("cathedral_grave_lantern", x, y, z, f, 0, TOLD);
                case "street_bench" -> put("street_bench", x, y, z, f, 0, TOLD);
                case "bier" -> pair("cathedral_bier", x, y, z, f, f == N ? 2 : 0, 1, TOLD);
                case "tool_rack" -> {
                    wall("tool_rack", x, y, z, f, 0);
                    wall("tool_rack", x, y + 1, z, f, 1);
                }
                case "tomb_effigy" -> { // the family's dead in the grave chapel, in place of its bare chest
                    pair("cathedral_tomb_effigy", x, y, z, N, 0, 1, TOLD);
                    set(x, y + 1, z, AIR);
                    set(x + 1, y + 1, z, AIR);
                }
                case "figure" -> { // the charnel house: a mourner over the bones, niches in its walls
                    put("cathedral_figure", x, y, z, E, 0, TOLD);
                    put("cathedral_figure", x, y + 1, z, E, 2, TOLD);
                    put("cathedral_yew", x + 1, y, z, E, 2, TOLD);
                    set(x + 1, y + 1, z, AIR);
                    for (int dz = -2; dz <= 2; dz += 4)
                        for (int k = 0; k < 2; k++) wall("bone_niche", x - 1, y + k, z + dz, E, (k + dz + 2) % 2);
                }
                case "open_grave" -> { // dug today: the pit, its spoil heaped north of it, boards along its south edge, the barrow and the bier waiting
                    for (int i = -1; i <= 2; i++) {
                        if (i >= 0 && i <= 1) set(x + i, low, z + 1, PLANKS);
                        set(x + i, low, z - 1, EARTH); // trodden bare under the heap and round it
                        set(x + i, low, z - 2, EARTH);
                    }
                    pair("cathedral_spoil_heap", x, low + 1, z - 1, N, 0, 1, LOOSE); // the spoil: a low heap, the spade in it
                    put("wheelbarrow", x + 3, low + 1, z - 1, S, 0, LOOSE);
                    put("cathedral_grave_marker", x - 1, low + 1, z, W, 0, LOOSE); // the board that will mark it
                }
                default -> {
                }
            }
        }
        for (int z : new int[] {-494, -484}) { // the grave chapels' doors: a bronze leaf in place of the lower iron
            put("cathedral_mausoleum_door", 130, low + 1, z, E, 0, TOLD);
            put("cathedral_mausoleum_door", 130, low + 2, z, E, 1, TOLD);
        }
        // the gravedigger's hut: his cot, a table and a bench, a light
        put("cot", 126, low + 1, -363, W, 1, STANDS);
        put("cot", 127, low + 1, -363, W, 0, STANDS);
        run("table", 130, low + 1, -363, N, 1);
        run("bench", 130, low + 1, -362, N, 1);
        one("candle_stand", 126, low + 1, -359, N);
    }

    // ------------------------------------------------------------------------------------------------ light

    // the box the light is reckoned in, and the unseen lights' level: soft, so that the lamps still show
    private static final int LX0 = -16, LX1 = 130, LY0 = -10, LY1 = 124, LZ0 = -546, LZ1 = -326, NX = LX1 - LX0 + 1, NY = LY1 - LY0 + 1, NZ = LZ1 - LZ0 + 1, GLOW = 12;
    /** 1: air inside the church or a roofed room of the close (reached from the nave under a roof). */
    private byte[] inside;
    /** The block light of every inside cell once the lamps are in. */
    private byte[] light;

    private static int at(int x, int y, int z) {
        return x < LX0 || x > LX1 || y < LY0 || y > LY1 || z < LZ0 || z > LZ1 ? -1 : ((x - LX0) * NZ + z - LZ0) * NY + y - LY0;
    }

    private boolean open(int x, int y, int z) {
        return airy(code(x, y, z) < 0 ? -1 : code(x, y, z) & 255);
    }

    /**
     * The unseen lights. The shell's own were few and bright (one on the axis and one seven out, every fourteen up): a
     * pier's face between two of them got no light at all and showed black. They go, and every room under a roof gets a
     * close lattice of soft ones instead (each cell at most three from one), so walls, piers and vaults are lit evenly
     * from the floor to the crown and the candles still show. The crypt keeps its own.
     */
    private void lamps(List<int[]> lights) {
        inside = new byte[NX * NY * NZ];
        int[] roof = new int[NX * NZ];
        java.util.Arrays.fill(roof, Integer.MIN_VALUE);
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        queue.add(new int[] {AX, 3, -400});
        inside[at(AX, 3, -400)] = 1;
        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            for (int d = 0; d < 6; d++) {
                int x = p[0] + (d == 0 ? 1 : d == 1 ? -1 : 0), y = p[1] + (d == 2 ? 1 : d == 3 ? -1 : 0), z = p[2] + (d == 4 ? 1 : d == 5 ? -1 : 0), i = at(x, y, z);
                if (i < 0 || inside[i] != 0 || !open(x, y, z)) continue;
                int c = (x - LX0) * NZ + z - LZ0;
                if (roof[c] == Integer.MIN_VALUE) {
                    int top = LY1 + 16;
                    while (top > LY0 && open(x, top, z)) top--;
                    roof[c] = top;
                }
                if (y >= roof[c]) continue; // under the sky
                inside[i] = 1;
                queue.add(new int[] {x, y, z});
            }
        }
        for (int[] l : lights) {
            int i = at(l[0], l[1], l[2]);
            if (taken.containsKey(key(l[0], l[1], l[2])) || i >= 0 && inside[i] != 0 && l[1] >= 3) {
                l[3] = 0;
                if (!taken.containsKey(key(l[0], l[1], l[2]))) set(l[0], l[1], l[2], AIR);
            }
        }
        List<int[]> glow = new ArrayList<>();
        for (int x = LX0; x <= LX1; x++)
            for (int z = LZ0; z <= LZ1; z++)
                for (int y = 3; y <= LY1; y++) {
                    boolean even = (x & 3) == 0 && (y & 3) == 0 && (z & 3) == 0, odd = (x & 3) == 2 && (y & 3) == 2 && (z & 3) == 2;
                    if ((even || odd) && inside[at(x, y, z)] != 0 && free(x, y, z)) glow.add(new int[] {x, y, z, GLOW});
                }
        shine(lights, glow);
        for (int round = 0; round < 4; round++) { // a nook the lattice misses gets a light of its own
            int before = glow.size();
            for (int[] d : dim(lights, 8)) if (free(d[1], d[2], d[3]) && light[at(d[1], d[2], d[3])] < 8) {
                glow.add(new int[] {d[1], d[2], d[3], GLOW});
                light[at(d[1], d[2], d[3])] = GLOW;
            }
            if (glow.size() == before) break;
            shine(lights, glow);
        }
        for (int[] g : glow) set(g[0], g[1], g[2], c(LIGHT, g[3]));
    }

    /** The light of every inside cell from the unseen lights left, the new ones and the lit pieces, spreading through the air as it does in the game. */
    private void shine(List<int[]> lights, List<int[]> glow) {
        light = new byte[NX * NY * NZ];
        List<List<int[]>> level = new ArrayList<>();
        for (int i = 0; i <= 15; i++) level.add(new ArrayList<>());
        List<int[]> sources = new ArrayList<>(glow);
        for (int[] l : lights) if (l[3] > 0) sources.add(l);
        for (Put p : puts) {
            int[] lit = LIT.get(p.id());
            if (lit != null && (lit[1] < 0 || lit[1] == p.part())) sources.add(new int[] {p.x(), p.y(), p.z(), lit[0]});
        }
        for (int[] s : sources) {
            int i = at(s[0], s[1], s[2]);
            if (i >= 0 && inside[i] != 0 && light[i] < s[3]) {
                light[i] = (byte) s[3];
                level.get(s[3]).add(new int[] {s[0], s[1], s[2]});
            }
        }
        for (int v = 15; v > 1; v--)
            for (int[] p : level.get(v)) {
                if (light[at(p[0], p[1], p[2])] != v) continue;
                for (int d = 0; d < 6; d++) {
                    int x = p[0] + (d == 0 ? 1 : d == 1 ? -1 : 0), y = p[1] + (d == 2 ? 1 : d == 3 ? -1 : 0), z = p[2] + (d == 4 ? 1 : d == 5 ? -1 : 0), i = at(x, y, z);
                    if (i < 0 || inside[i] == 0 || light[i] >= v - 1) continue;
                    light[i] = (byte) (v - 1);
                    level.get(v - 1).add(new int[] {x, y, z});
                }
            }
    }

    /**
     * What is darker than {@code below} once the lamps are in, as {light, x, y, z}: every inside cell from the church's
     * floor up that touches a wall, a pier, a vault or a floor (so: every lit face), and the crypt's floor. Under 1 a
     * monster could spawn; under 8 a face shows as a dark patch.
     */
    List<int[]> dim(List<int[]> lights, int below) {
        List<int[]> dim = new ArrayList<>();
        for (int x = LX0 + 1; x < LX1; x++)
            for (int z = LZ0 + 1; z < LZ1; z++)
                for (int y = LY0 + 1; y < LY1; y++) {
                    int i = at(x, y, z);
                    if (inside[i] == 0 || light[i] >= (y < 2 ? Math.min(below, 1) : below) || taken.containsKey(key(x, y, z))) continue;
                    boolean face = y < 2 ? !open(x, y - 1, z) : !open(x + 1, y, z) || !open(x - 1, y, z) || !open(x, y + 1, z) || !open(x, y - 1, z) || !open(x, y, z + 1) || !open(x, y, z - 1);
                    if (face) dim.add(new int[] {light[i], x, y, z});
                }
        return dim;
    }
}
