package com.mechanical.capital;

import static com.mechanical.capital.CapitalMeleeGuild.EAST;
import static com.mechanical.capital.CapitalMeleeGuild.EAVE;
import static com.mechanical.capital.CapitalMeleeGuild.GATE;
import static com.mechanical.capital.CapitalMeleeGuild.GATE_X;
import static com.mechanical.capital.CapitalMeleeGuild.UP;
import static com.mechanical.capital.CapitalMeleeGuild.WEST;
import static com.mechanical.capital.CapitalMeleeGuild.WUP;
import static com.mechanical.capital.CapitalMeleeGuild.beam;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The Melee Guild's rooms made rooms and furnished (docs/capital-plan.md, "Melee Guild: bygget", phase 2). Each room
 * gets its own frame first: two rows of timber posts with braces, or of stone piers with arches, carrying beams and
 * joists under the ceiling, so it falls into a middle way and bays either side; its own floor; a wainscot of oak
 * panelling where men live; half walls, niches, a hooded hearth where the work asks for them. Then its furniture, of
 * the guild's own set ({@code castle_melee_*}) and, in the kitchen and the stores, the castle's plain kitchen and
 * store pieces: every piece stands on a floor, hangs under a beam or has a wall behind it, and the ways through the
 * doors and up the stairs ({@link #CLEAR}) are left free. No people (phase 4).
 */
final class CapitalMeleeRooms {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final Direction.Axis X = Direction.Axis.X, Y = Direction.Axis.Y, Z = Direction.Axis.Z;
    /**
     * What must stay free of furniture, as {x0, floor over the yard, z0, x1, z1}: the cells before and in each door, the
     * foot and head of each flight, the ladders' feet.
     */
    static final int[][] CLEAR = {
            {-297, 0, 13, -293, 22}, {-352, 0, 0, -349, 1}, {-241, 0, -7, -238, -6}, // the gate's way, the kitchen's door, the smithy's
            {-335, 0, 2, -333, 3}, {-316, 0, 2, -314, 3}, {-276, 0, 2, -274, 3}, {-258, 0, 2, -256, 3}, // through the hall's cross walls
            {-325, 0, -9, -325, -7}, {-265, 0, -9, -265, -7}, {-316, UP, -9, -316, -7}, {-274, UP, -9, -274, -7}, // the flights' feet and heads
            {-347, 0, 12, -346, 13}, {-347, UP, 12, -346, 13}, {-245, 0, 14, -244, 15}, {-245, UP, 14, -244, 15}, // the corner towers' doors
            {-316, UP, 14, -314, 15}, {-276, UP, 14, -274, 15}, {-258, UP, 2, -256, 3}, {-296, UP, 14, -295, 18}, // the gallery's doors, the gate room's
            {-337, 0, 33, -336, 34}, {-337, 0, 52, -336, 53}, {-337, 0, 70, -336, 71}, {-345, 0, 41, -344, 43}, {-345, 0, 62, -344, 64}, // the wing's doors
            {-354, 0, 26, -353, 26}, {-354, WUP, 33, -353, 34}}; // its flight
    /** Where no floor, joist or beam is laid, as {x0, z0, x1, z1}: the corner towers stand in the hall's ends; and the flights' wells. */
    private static final int[][] TOWERS = {WEST, EAST};
    private static final int[] WELL_W = {-324, -9, -317, -8}, WELL_E = {-273, -9, -266, -8}, WELL_WING = {-354, 27, -353, 32};
    private static final BlockState SPRUCE = Blocks.SPRUCE_PLANKS.defaultBlockState();

    private interface Cell {
        BlockState at(int x, int z);
    }

    private final CapitalCastle c;
    private final int g, u, wu, e;

    CapitalMeleeRooms(CapitalCastle c, int g) {
        this.c = c;
        this.g = g;
        u = g + UP;
        wu = g + WUP;
        e = g + EAVE;
    }

    // ------------------------------------------------------------------------------------------------ building

    private static boolean has(int[] a, int v) {
        for (int k : a) if (k == v) return true;
        return false;
    }

    private static boolean in(int x, int z, int[]... boxes) {
        for (int[] b : boxes) if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) return true;
        return false;
    }

    private static BlockState panel() {
        return CapitalBlocks.MARTIAL_PANEL.get().defaultBlockState();
    }

    private static BlockState trim() {
        return CapitalCastle.trim();
    }

    private BlockState flag(int x, int z, int wear) {
        return CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, wear, new BlockPos(x, g, z));
    }

    /** The floor of x0..x1, z0..z1 at y, but in the towers and the wells. */
    private void floor(int x0, int z0, int x1, int z1, int y, Cell s, int[]... wells) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) if (!in(x, z, TOWERS) && !in(x, z, wells)) c.set(x, y, z, s.at(x, z));
    }

    /**
     * The ceiling's timbers under {@code top}: a joist across the room every third block and a heavier beam along it over
     * each of {@code rows} (its z, or its x if the room runs {@code alongZ}); none in the towers or over a flight.
     */
    private void joists(int x0, int z0, int x1, int z1, int top, boolean alongZ, int[] rows, int[]... wells) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                if (in(x, z, TOWERS) || in(x, z, wells)) continue;
                if (has(rows, alongZ ? x : z)) c.set(x, top - 1, z, beam(alongZ ? Z : X));
                else if (Math.floorMod(alongZ ? z : x, 3) == 0) c.set(x, top - 1, z, beam(alongZ ? X : Z));
            }
    }

    /** A slim timber post from the floor at y up to the beam under {@code top}: a lantern on it, a brace up to the beam each way along it. */
    private void post(int x, int z, int y, int top, boolean alongZ) {
        Direction f = alongZ ? E : N;
        for (int yy = y; yy <= top - 3; yy++) put("melee_post", x, yy, z, f, yy == y + 2 ? 2 : 0);
        put("melee_post", x, top - 2, z, f, 1);
    }

    /** A wheel of candles hung under the joist over (x, y, z). */
    private void wheel(int x, int y, int z) {
        put("melee_chandelier", x, y, z, N, 0);
    }

    /**
     * An arcade of cut stone along z = {@code row} between the walls beyond x0 and x1: a pier at each of {@code piers}
     * with an iron band where its arches spring, an arch of two steps from each support to the next, the wall over
     * them up to the ceiling at {@code top}.
     */
    private void arcade(int x0, int x1, int row, int y, int top, int... piers) {
        for (int x = x0; x <= x1; x++) {
            if (has(piers, x)) {
                for (int yy = y; yy < top; yy++) c.set(x, yy, row, yy == top - 4 ? CapitalCastle.gilt() : trim());
                continue;
            }
            int w = x - x0 + 1, ea = x1 + 1 - x;
            for (int p : piers) {
                if (p < x) w = Math.min(w, x - p);
                else ea = Math.min(ea, p - x);
            }
            Direction to = w <= ea ? W : E;
            c.set(x, top - 1, row, trim());
            if (Math.min(w, ea) == 1) {
                c.set(x, top - 2, row, trim());
                c.set(x, top - 3, row, CapitalCastle.step(to, true));
            } else if (Math.min(w, ea) == 2) c.set(x, top - 2, row, CapitalCastle.step(to, true));
        }
    }

    /**
     * Oak panelling three high from y on the inner faces of the walls round the room x0..x1, z0..z1, on the sides named
     * in {@code sides} (n, s, w, e): wherever rubble stands there, so not over a light, a jamb or a doorway.
     */
    private void wainscot(int x0, int z0, int x1, int z1, int y, String sides) {
        CapitalSink.When rubble = (lv, pos) -> lv.getBlockState(pos).is(CapitalBlocks.MARTIAL_RUBBLE.get());
        for (int yy = y; yy <= y + 2; yy++) {
            for (int x = x0; x <= x1; x++) {
                if (sides.contains("n")) c.w.setIf(x, yy, z0 - 1, panel(), rubble);
                if (sides.contains("s")) c.w.setIf(x, yy, z1 + 1, panel(), rubble);
            }
            for (int z = z0; z <= z1; z++) {
                if (sides.contains("w")) c.w.setIf(x0 - 1, yy, z, panel(), rubble);
                if (sides.contains("e")) c.w.setIf(x1 + 1, yy, z, panel(), rubble);
            }
        }
    }

    /**
     * A hooded hearth against a wall: jambs of cut stone at {@code a0} and {@code a1} along it standing {@code deep}
     * cells into the room (towards {@code into}) from the cell {@code at} by the wall, an arched lintel on them at
     * y + 3, the hood over it leaning back to a breast that runs up to {@code top}.
     */
    private void hood(int a0, int a1, int at, Direction into, int y, int top) {
        boolean alongX = into.getAxis() == Z;
        int out = at + (alongX ? into.getStepZ() : into.getStepX());
        for (int a = a0; a <= a1; a++) {
            boolean jamb = a == a0 || a == a1;
            for (int d : new int[] {at, out}) {
                int x = alongX ? a : d, z = alongX ? d : a;
                if (jamb) c.fill(x, y, z, x, y + 2, z, trim());
                c.set(x, y + 3, z, trim());
                if (d == at) c.fill(x, y + 4, z, x, top - 1, z, trim());
                else c.set(x, y + 4, z, CapitalCastle.step(into.getOpposite(), false));
            }
            if (a == a0 + 1 || a == a1 - 1) {
                Direction to = alongX ? (a == a0 + 1 ? W : E) : (a == a0 + 1 ? N : S);
                c.set(alongX ? a : out, y + 2, alongX ? out : a, CapitalCastle.step(to, true));
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ placing

    private void put(String name, int x, int y, int z, Direction f, int part) {
        c.set(x, y, z, CapitalFurniture.of(name, f, part));
    }

    /** A piece of the guild's set in its first part. */
    private void one(String name, int x, int y, int z, Direction f) {
        put("melee_" + name, x, y, z, f, 0);
    }

    /** A piece of the guild's set two cells high. */
    private void tall(String name, int x, int y, int z, Direction f) {
        put("melee_" + name, x, y, z, f, 0);
        put("melee_" + name, x, y + 1, z, f, 1);
    }

    /** The war banner, four cells long, its foot at y: on the wall behind it, or free under a beam. */
    private void great(int x, int y, int z, Direction f) {
        for (int k = 0; k < 4; k++) put("melee_great_banner", x, y + k, z, f, k);
    }

    /** A lantern hung under the beam over (x, y, z). */
    private void lamp(int x, int y, int z) {
        put("lantern", x, y, z, N, 0);
    }

    /** A run of {@code len} from (x, z) on along +x (looking north or south) or +z (east or west), its ends by its facing. */
    private void run(String name, int x, int y, int z, Direction f, int len) {
        boolean alongX = f.getAxis() == Z, flip = f == S || f == W; // turned about, the piece's west end is the far one
        for (int i = 0; i < len; i++) {
            int part = len == 1 ? 0 : i == 0 ? (flip ? 3 : 1) : i == len - 1 ? (flip ? 1 : 3) : 2;
            put("melee_" + name, x + (alongX ? i : 0), y, z + (alongX ? 0 : i), f, part);
        }
    }

    /** A board along x from x0 to x1 at z with a bench down each side. */
    private void board(int x0, int x1, int y, int z) {
        run("hall_table", x0, y, z, N, x1 - x0 + 1);
        run("hall_bench", x0, y, z - 1, S, x1 - x0 + 1);
        run("hall_bench", x0, y, z + 1, N, x1 - x0 + 1);
    }

    /** A board along z from z0 to z1 at x with a bench down each side. */
    private void boardZ(int x, int y, int z0, int z1) {
        run("hall_table", x, y, z0, E, z1 - z0 + 1);
        run("hall_bench", x - 1, y, z0, E, z1 - z0 + 1);
        run("hall_bench", x + 1, y, z0, W, z1 - z0 + 1);
    }

    /** A bunk two long and two high from (x, z), its head there, lying on along the side its facing gives (north: east). */
    private void bunk(int x, int y, int z, Direction f) {
        Direction on = f.getClockWise();
        for (int k = 0; k < 4; k++) put("melee_bunk", x + (k / 2) * on.getStepX(), y + k % 2, z + (k / 2) * on.getStepZ(), f, k);
    }

    /** The same wall piece at each of the given places along a wall (z for a wall looking east or west, else x). */
    private void each(String name, int fixed, int y, Direction f, int part, boolean high, int... along) {
        boolean alongZ = f.getAxis() == X;
        for (int a : along) {
            int x = alongZ ? fixed : a, z = alongZ ? a : fixed;
            if (high) tall(name, x, y, z, f);
            else put("melee_" + name, x, y, z, f, part < 0 ? Math.floorMod(a, 3) : part);
        }
    }

    void furnish() {
        hallOfArms();
        mess();
        kitchen();
        armoury();
        smithy();
        dormitory();
        instructors();
        guildmaster();
        wing();
        towers();
    }

    // ------------------------------------------------------------------------------------------------ the hall

    /**
     * The Hall of Arms: flags with a worn way of cut stone from the door to the dais. The dais runs half the north wall,
     * the hearth behind the Guildmaster's high seat in a surround of cut stone whose overmantel carries the trophies; war
     * banners between the tall lights, on the cross walls and under every truss, one line of shields round the hall under
     * the tie beams and one along the gallery's front; four long boards down the hall either side of the way; at the
     * door's end a timber screen under the gallery, the racks behind it.
     */
    private void hallOfArms() {
        int y = g + 1;
        floor(-314, -9, -276, 15, g, (x, z) -> Math.abs(x - GATE_X) <= 1 && z >= -3 ? trim() : flag(x, z, Math.abs(x - GATE_X) <= 3 ? 1 : 0));
        // the dais, and the hearth's surround on it
        c.fill(-304, y, -9, -286, y, -5, trim());
        for (int x = -304; x <= -286; x++) c.set(x, y, -4, CapitalCastle.step(N, false));
        for (int z = -9; z <= -5; z++) {
            c.set(-305, y, z, CapitalCastle.step(E, false));
            c.set(-285, y, z, CapitalCastle.step(W, false));
        }
        c.fill(-296, y, -10, -294, y, -10, trim());
        c.fill(-296, y + 1, -10, -294, y + 3, -10, Blocks.AIR.defaultBlockState());
        c.fill(-297, y + 4, -10, -293, y + 4, -10, trim());
        for (int x = -296; x <= -294; x++) c.set(x, y + 1, -10, Blocks.CAMPFIRE.defaultBlockState());
        for (int x = -299; x <= -291; x++) {
            int m = Math.abs(x - GATE_X);
            if (m >= 2 && m <= 3) for (int yy = y + 1; yy <= y + 4; yy++) c.set(x, yy, -9, yy == y + 3 ? CapitalCastle.gilt() : trim()); // the jambs
            if (m <= 3) {
                c.fill(x, y + 5, -9, x, y + 10, -9, trim()); // the overmantel
                c.set(x, y + 11, -9, CapitalCastle.step(N, false));
            }
            c.set(x, y + 5, -8, CapitalCastle.step(N, true)); // the mantel
        }
        tall("high_seat", -295, y + 1, -7, S);
        one("brazier", -301, y + 1, -7, S);
        one("brazier", -289, y + 1, -7, S);
        great(-298, y + 6, -8, S);
        great(-292, y + 6, -8, S);
        for (int x = -296; x <= -294; x++) for (int yy = y + 7; yy <= y + 8; yy++) put("melee_trophy", x, yy, -8, S, Math.floorMod(x + yy, 3));
        // the boards: two files either side of the way, towards the dais
        for (int x : new int[] {-309, -301, -289, -281}) boardZ(x, y, -1, 9);
        // the cross walls: war banners, the trophies gathered over the door, arms and armour along its foot
        for (int x : new int[] {-314, -276}) {
            Direction f = x == -314 ? E : W;
            for (int z : new int[] {-7, -4, 8, 11}) great(x, g + 7, z, f);
            for (int z = 1; z <= 4; z++) {
                put("melee_trophy", x, g + 5, z, f, Math.floorMod(z, 3));
                if (z == 2 || z == 3) put("melee_trophy", x, g + 6, z, f, z - 2);
            }
            for (int z : new int[] {-8, -5, 7, 10}) tall("armour_stand", x, y, z, f);
            for (int z : new int[] {-6, 9}) tall("spear_rack", x, y, z, f);
            one("brazier", x, y, 0, f);
            one("brazier", x, y, 5, f);
        }
        // the north wall: war banners between the lights; one line of shields under the tie beams, north and south
        for (int x : new int[] {-307, -305, -303, -287, -285, -283}) great(x, g + 8, -9, S);
        for (int x = -314; x <= -276; x++) {
            put("melee_shield_wall", x, g + 14, -9, S, Math.floorMod(x, 3));
            put("melee_shield_wall", x, g + 14, 15, N, Math.floorMod(x + 1, 3));
        }
        for (int x = -311; x <= -281; x += 6) great(x, e - 4, 3, S); // under each truss's tie beam, seen from the door and from the dais
        // the door's end: a screen of panelling under the gallery's edge, open at the door and near each end; the
        // gallery's front panelled, shields all along its beam
        for (int x = -314; x <= -276; x++) {
            boolean truss = Math.floorMod(x + 311, 6) == 0, pier = x == -301 || x == -300 || x == -290 || x == -289;
            if (!(truss && Math.abs(x - GATE_X) > 2)) {
                if (Math.abs(x - GATE_X) > 3 && x != -309 && x != -308 && x != -283 && x != -282) c.fill(x, y, 13, x, y + 2, 13, panel());
                c.set(x, u + 1, 13, panel());
            }
            if (!pier) put("melee_shield_wall", x, u, 12, N, Math.floorMod(x, 3));
        }
        each("weapon_rack", 15, y, N, 0, true, -309, -308, -307, -303, -302, -288, -284, -283, -282);
        tall("armour_stand", -299, y, 15, N);
        tall("armour_stand", -291, y, 15, N);
        for (int x : new int[] {-309, -308, -283, -282}) one("arms_chest", x, u + 1, 15, N); // the gallery
    }

    /**
     * The mess: boards on a plank floor under a frame of posts, panelled walls. A long board down the north bay and one
     * down the middle; the south bay in three booths between half walls, the middle one opening on the window bay; the
     * water and the tally by the kitchen's wall.
     */
    private void mess() {
        int y = g + 1;
        floor(-333, -9, -316, 15, g, (x, z) -> SPRUCE);
        floor(-327, 16, -321, 18, g, (x, z) -> SPRUCE);
        joists(-333, -9, -316, 15, u, false, new int[] {-1, 7}, WELL_W);
        for (int x : new int[] {-328, -322})
            for (int z : new int[] {-1, 7}) post(x, z, y, u, false);
        wainscot(-333, -9, -316, 15, y, "ns");
        wainscot(-327, 16, -321, 18, y, "s");
        for (int x : new int[] {-328, -322}) c.fill(x, y, 8, x, y + 1, 15, panel());
        board(-333, -330, y, 11);
        board(-327, -324, y, 11);
        board(-321, -318, y, 11);
        run("hall_bench", -326, y, 18, N, 5);
        board(-332, -318, y, -4);
        board(-331, -319, y, 5);
        one("water_barrel", -333, y, -9, N);
        one("water_barrel", -332, y, -9, N);
        one("water_barrel", -333, y, -8, N);
        for (int x = -331; x <= -327; x++) put("keg", x, y, -9, S, Math.floorMod(x, 4));
        one("tally_board", -333, y + 1, -1, E);
        each("shield_wall", -316, g + 5, W, -1, false, -6, -5, -4, -3, 5, 6, 7, 8, 9);
        one("brazier", -316, y, -1, N);
        one("brazier", -316, y, 7, N);
        for (int x : new int[] {-331, -325, -319}) {
            lamp(x, u - 2, -1);
            lamp(x, u - 2, 7);
        }
    }

    /**
     * The kitchen, in three: flags underfoot. The kitchen proper lies along the north round the hooded hearth of cut
     * stone, the spit, the pot and the cauldron under its hood and the ovens in its flank, the cooks' tables on three
     * sides of it with the meat hung over them. The way between the doors is the service passage, laid in setts between
     * two lines of cut stone: along its north side, under the beam, three posts with their lanterns and between them the
     * pass, two runs of board where the dishes are set down for the mess, the hams and herbs hung over it. South of
     * the passage an arcade opens on the scullery (cut stone, the stone-side trough, the water) and, beyond a wall,
     * the larder.
     */
    private void kitchen() {
        int y = g + 1;
        floor(-350, -9, -335, 15, g, (x, z) -> z >= 5 && x <= -343 || z == -1 || z == 4 ? trim()
                : z >= 0 && z <= 3 ? CapitalBlocks.paving(CapitalBlocks.Paving.COBBLE, 1, new BlockPos(x, g, z)) : flag(x, z, 0));
        joists(-350, -9, -335, 15, u, false, new int[] {-1});
        arcade(-350, -335, 4, y, u, -347, -342);
        c.fill(-342, y, 5, -342, u - 1, 15, CapitalCastle.wall());
        hood(-349, -344, -9, S, y, u);
        put("cauldron", -348, y, -9, S, 0);
        put("spit", -347, y, -9, S, 0);
        put("cooking_pot", -346, y, -9, S, 0);
        put("street_woodpile", -345, y, -9, S, 0);
        put("bread_oven", -342, y, -9, S, 0);
        put("bread_oven", -341, y, -9, S, 0);
        for (int x = -348; x <= -343; x++) { // before the hearth, two boards wide
            put("worktable", x, y, -5, N, Math.floorMod(x, 4));
            put("worktable", x, y, -4, S, Math.floorMod(x + 2, 4));
        }
        for (int z = -7; z <= -3; z++) put("worktable", -350, y, z, E, Math.floorMod(z, 4)); // and down either side of it
        for (int z = -8; z <= -3; z++) put("worktable", -339, y, z, W, Math.floorMod(z + 1, 4));
        put("hanging_food", -348, u - 2, -5, N, 0);
        put("hanging_food", -345, u - 2, -4, N, 0);
        put("hanging_food", -339, u - 2, -7, N, 0);
        put("hanging_food", -339, u - 2, -4, N, 0);
        for (int z = -8; z <= -4; z++) put("keg", -335, y, z, W, Math.floorMod(z, 4));
        put("street_sacks", -337, y, -9, S, 0);
        put("street_sacks", -336, y, -9, S, 0);
        for (int x : new int[] {-346, -341, -336}) post(x, -1, y, u, false); // the pass along the passage: posts, boards, the hung meat
        for (int x = -345; x <= -337; x++) {
            if (x == -341) continue;
            put("worktable", x, y, -1, N, Math.floorMod(x, 4));
            if (x % 2 == 0) put("hanging_food", x, u - 2, -1, N, 0);
        }
        for (int x = -350; x <= -348; x++) put("street_sacks", x, y, 6, N, 0); // the nook by the tower
        // the scullery
        for (int z = 6; z <= 9; z++) put("street_trough", -343, y, z, W, z == 6 ? 3 : z == 9 ? 1 : 2);
        run("hall_table", -343, y, 11, W, 2); // what is washed, set to dry
        for (int x = -347; x <= -343; x++) one("water_barrel", x, y, 15, N);
        one("water_barrel", -343, y, 14, N);
        for (int z = 7; z <= 9; z++) one("water_barrel", -347, y, z, N);
        lamp(-345, u - 2, 10);
        // the larder
        for (int x = -340; x <= -337; x++) put("larder", x, y, 15, N, 0);
        for (int z = 6; z <= 13; z++) put("keg", -335, y, z, W, Math.floorMod(z, 4));
        for (int z = 7; z <= 10; z++) put("street_sacks", -341, y, z, E, 0);
        put("street_crates", -341, y, 12, E, 0);
        put("street_crates", -341, y, 13, E, 1);
        put("hanging_food", -339, u - 2, 8, N, 0);
        put("hanging_food", -339, u - 2, 12, N, 0);
        lamp(-336, u - 2, 10);
    }

    /**
     * The armoury: a floor of cut stone under two arcades. South of them the racks stand back to back on oak spines,
     * aisles between; the harness stands in niches along the north and east walls; chests by the stair, a table for
     * what is being counted down the middle, spears and practice arms in the bay.
     */
    private void armoury() {
        int y = g + 1;
        floor(-274, -9, -258, 15, g, (x, z) -> trim());
        floor(-265, 16, -259, 18, g, (x, z) -> trim());
        joists(-274, -9, -258, 15, u, false, new int[] {}, WELL_E);
        arcade(-274, -258, -1, y, u, -269, -263);
        arcade(-274, -258, 7, y, u, -269, -263);
        for (int s : new int[] {-271, -267}) { // the spines, a rack on each face
            c.fill(s, y, 9, s, y + 1, 15, panel());
            for (int z = 9; z <= 15; z++) {
                tall("weapon_rack", s - 1, y, z, W);
                tall("weapon_rack", s + 1, y, z, E);
            }
        }
        for (int z = 8; z <= 13; z++) tall("weapon_rack", -274, y, z, E);
        c.fill(-273, y, -4, -268, y + 1, -4, panel());
        for (int x = -273; x <= -268; x++) {
            tall("weapon_rack", x, y, -5, N);
            tall("weapon_rack", x, y, -3, S);
        }
        for (int x = -272; x <= -267; x++) one("arms_chest", x, y, -7, S);
        for (int k = 0; k < 4; k++) { // the niches: a stub of wall between each suit and the next
            c.fill(-264 + 2 * k, y, -9, -264 + 2 * k, y + 2, -9, CapitalCastle.wall());
            if (k < 3) tall("armour_stand", -263 + 2 * k, y, -9, S);
            c.fill(-258, y, -8 + 2 * k, -258, y + 2, -8 + 2 * k, CapitalCastle.wall());
            if (k < 3) tall("armour_stand", -258, y, -7 + 2 * k, W);
            c.fill(-258, y, 8 + 2 * k, -258, y + 2, 8 + 2 * k, CapitalCastle.wall());
            tall("armour_stand", -258, y, 9 + 2 * k, W);
        }
        run("hall_table", -271, y, 5, N, 9);
        one("brazier", -260, y, 5, N);
        one("practice_bin", -265, y, 18, N);
        one("practice_bin", -259, y, 18, N);
        tall("spear_rack", -263, y, 18, N);
        tall("spear_rack", -261, y, 18, N);
        one("brazier", -262, y, 11, N);
        for (int x : new int[] {-272, -266, -260}) {
            lamp(x, u - 2, -1);
            lamp(x, u - 2, 7);
        }
    }

    /**
     * The smithy: flags, cut stone before the fire. The forge stands in a bay of cut stone on the east wall under the
     * stack, a hood over its three hearths, the coal beside them, the anvils before it and the quench at its side. The
     * unfinished blades hang along the west wall; the grindstones and the tool bench stand to the north; the coal, the
     * wood and the iron are kept behind a half wall under the south arcade.
     */
    private void smithy() {
        int y = g + 1;
        floor(-256, -9, -240, 15, g, (x, z) -> x >= -246 && z >= -1 && z <= 7 ? trim() : flag(x, z, 1));
        joists(-256, -9, -240, 15, u, false, new int[] {});
        arcade(-256, -240, -1, y, u, -251, -245);
        arcade(-256, -244, 7, y, u, -251);
        hood(0, 6, -240, W, y, u);
        for (int z = 2; z <= 4; z++) one("forge_hearth", -240, y, z, W);
        put("street_sacks", -240, y, 1, W, 0);
        put("street_sacks", -240, y, 5, W, 0);
        BlockState anvil = com.mechanical.Ironworking.BRONZE_ANVIL.get().defaultBlockState();
        c.set(-243, y, 3, anvil.setValue(BlockStateProperties.HORIZONTAL_FACING, N));
        c.set(-245, y, 5, anvil.setValue(BlockStateProperties.HORIZONTAL_FACING, E));
        one("water_barrel", -242, y, 7, N);
        one("water_barrel", -241, y, 7, N);
        one("water_barrel", -240, y, 8, N);
        // the store behind its half wall
        for (int x = -256; x <= -247; x++) if (x != -251) c.fill(x, y, 7, x, y + 1, 7, trim());
        run("weight_bar", -256, y, 9, N, 3); // bar iron
        put("street_woodpile", -256, y, 8, N, 1);
        put("street_woodpile", -255, y, 8, N, 2);
        put("street_woodpile", -254, y, 8, N, 3);
        for (int x = -256; x <= -253; x++) for (int z = 13; z <= 15; z++) {
            put("street_sacks", x, y, z, N, 0);
        }
        for (int x = -251; x <= -248; x++) {
            put("street_crates", x, y, 15, N, 0);
            one("arms_chest", x, y, 8, S);
        }
        one("brazier", -250, y, 12, N);
        // the north bay: grinding, the bench; harness waiting for the hammer
        one("grindstone", -255, y, -8, S); // their fronts to the room: the armourer stands at the first
        one("grindstone", -253, y, -8, S);
        one("water_barrel", -256, y, -9, N);
        run("hall_table", -251, y, -9, S, 6); // the guild's own boards: the castle's work tables are laid with food
        one("practice_bin", -243, y, -9, S);
        one("practice_bin", -242, y, -9, S);
        tall("armour_stand", -245, y, -9, S); // by the wall: nothing stands between the room and the armourer at his stone
        tall("armour_stand", -244, y, -9, S);
        each("weapon_rack", -256, y, E, 0, true, -7, -6, -5, -4, -3, -2, -1, 0, 1, 4, 5, 6); // the blades, the length of the west wall
        tall("spear_rack", -254, y, 6, N);
        tall("spear_rack", -252, y, 6, N);
        run("hall_table", -252, y, 0, N, 4); // the fitters' bench, off the way to the fire
        for (int x : new int[] {-254, -248, -242}) lamp(x, u - 2, -1);
        lamp(-254, u - 2, 7);
        lamp(-247, u - 2, 7);
    }

    /**
     * The recruits' dormitory: planks, panelled walls, a frame of posts. Either side of the middle way the bunks stand
     * four to a bay, open to the way, a chest at each one's foot, benches, chests and fires down the way under wheels of candles; the east end is the recruits' common corner,
     * with a board, a seat in the window bay and their shields on the wall.
     */
    private void dormitory() {
        int y = u + 1;
        floor(-350, -9, -316, 15, u, (x, z) -> SPRUCE, WELL_W);
        floor(-327, 16, -321, 18, u, (x, z) -> SPRUCE);
        joists(-350, -9, -316, 15, e, false, new int[] {-1, 7});
        for (int x = -344; x <= -320; x += 6)
            for (int z : new int[] {-1, 7}) post(x, z, y, e, false);
        wainscot(-350, -9, -316, 15, y, "nsw");
        for (int x = -344; x <= -326; x += 6) {
            c.fill(x, y, -9, x, y + 1, -8, panel()); // a stub at the bunks' heads only: the bays stand open to the middle way
            c.fill(x, y, 14, x, y + 1, 15, panel());
        }
        for (int x0 = -349; x0 <= -331; x0 += 6) { // a bay: x0 - 1 (the first) or x0 .. x0 + 4
            int xl = x0 == -349 ? -350 : x0, xr = x0 + 4;
            for (int z : new int[] {-9, -5}) { // four to a bay, a chest at each one's foot
                bunk(xl, y, z, E);
                bunk(xr, y, z + 1, W);
                one("arms_chest", xl, y, z + 2, S);
                one("arms_chest", xr, y, z + 2, S);
            }
            if (x0 == -349) continue; // the tower stands in the south-west corner
            for (int z : new int[] {15, 11}) {
                bunk(xl, y, z, W);
                bunk(xr, y, z - 1, E);
                one("arms_chest", xl, y, z - 2, N);
                one("arms_chest", xr, y, z - 2, N);
            }
        }
        tall("spear_rack", -322, y, -4, N); // by the stair's head
        tall("spear_rack", -320, y, -4, N);
        run("hall_bench", -323, y, -2, N, 4);
        one("brazier", -345, y, 9, N);
        board(-324, -319, y, 11);
        run("hall_bench", -326, y, 18, N, 5);
        one("brazier", -317, y, 9, N);
        each("shield_wall", -316, u + 4, W, -1, false, -2, -1, 0, 1, 2, 3, 4, 5, 6, 7, 8);
        one("tally_board", -316, y + 1, -4, W);
        run("hall_bench", -346, y, 3, N, 4); // down the middle way: a bench and a fire each end
        one("brazier", -341, y, 3, N);
        run("hall_bench", -333, y, 3, N, 4);
        one("brazier", -328, y, 3, N);
        for (int x = -339; x <= -336; x++) one("arms_chest", x, y, 3, (x & 1) == 0 ? N : S);
        for (int x = -345; x <= -318; x += 9) wheel(x, e - 2, 3);
        for (int x = -347; x <= -323; x += 6) {
            lamp(x, e - 2, -1);
            lamp(x, e - 2, 7);
        }
    }

    /**
     * The instructors' rooms: planks and panelling. A partition under the south beam cuts them in two. North of it, by
     * the stair, their common room: the board and its benches, the desk and the recruits' tally, their arms on the
     * walls. South of it, off the gallery's door, three cubicles: half screens of panelling between them, a post under
     * a beam at each screen's end with its lantern, a linen curtain drawn half back across each front; in each a bunk and
     * a chest, a stool, the man's own arms racked on the screen and his kit on a rail of pegs.
     */
    private void instructors() {
        int y = u + 1;
        floor(-274, -9, -258, 15, u, (x, z) -> SPRUCE, WELL_E);
        floor(-265, 16, -259, 18, u, (x, z) -> SPRUCE);
        joists(-274, -9, -258, 15, e, false, new int[] {-1, 7, 11});
        for (int x : new int[] {-269, -263}) post(x, -1, y, e, false);
        wainscot(-274, -9, -258, 15, y, "nse");
        wainscot(-265, 16, -259, 18, y, "s");
        for (int x = -274; x <= -258; x++) { // the partition: panelling in a frame, a doorway by its west post
            boolean door = x == -268 || x == -267;
            for (int yy = door ? y + 2 : y; yy <= e - 2; yy++) c.set(x, yy, 7, x == -269 || x == -263 ? beam(Y) : panel());
        }
        // the common room
        board(-271, -266, y, 2);
        one("quartermaster_desk", -260, y, -9, S);
        one("hall_bench", -260, y, -8, N);
        tall("armour_stand", -264, y, -9, S);
        tall("armour_stand", -262, y, -9, S);
        each("weapon_rack", -258, y, W, 0, true, -8, -7, -6, -5, -4);
        one("tally_board", -274, y + 1, 4, E);
        put("melee_trophy", -274, u + 4, -2, E, 1);
        put("melee_trophy", -274, u + 4, -4, E, 0);
        tall("banner", -274, u + 3, -3, E);
        one("brazier", -262, y, 4, N);
        wheel(-270, e - 2, 2);
        wheel(-261, e - 2, 2);
        for (int x : new int[] {-272, -266, -260}) lamp(x, e - 2, -1);
        // the cubicles
        for (int x : new int[] {-270, -266, -262}) {
            c.fill(x, y, 12, x, y + 1, 15, panel());
            post(x, 11, y, e, false);
            bunk(x + 1, y, 12, E);
            one("arms_chest", x + 1, y, 15, N);
            put("melee_peg_rail", x + 1, y + 1, 14, E, Math.floorMod(x, 3));
            one("stool", x + 3, y, 12, N);
            if (x < -262) tall("weapon_rack", x + 3, y, 14, W);
            put("melee_curtain", x + 1, y, 11, N, 0); // drawn back to either side, the rod across the way in
            put("melee_curtain", x + 1, y + 1, 11, N, 1);
            put("melee_curtain", x + 2, y + 1, 11, N, 2);
            put("melee_curtain", x + 3, y, 11, S, 0);
            put("melee_curtain", x + 3, y + 1, 11, S, 1);
        }
        put("melee_curtain", -258, y + 1, 11, N, 2);
        each("weapon_rack", -258, y, W, 0, true, 13, 14);
        tall("spear_rack", -272, y, 9, N);
        one("brazier", -272, y, 11, N);
        one("arms_chest", -264, y, 18, N);
        one("arms_chest", -260, y, 18, N);
        tall("armour_stand", -262, y, 18, N);
        wheel(-264, e - 2, 9);
    }

    /**
     * The Guildmaster's chamber: planks, panelled all round. His bed stands in an alcove behind a screen; his desk under
     * the north wall; the board for his captains down the middle, his high seat at its head under the guild's war banner
     * and his trophies; his harness, shields and chests to the south.
     */
    private void guildmaster() {
        int y = u + 1;
        floor(-256, -9, -240, 15, u, (x, z) -> SPRUCE);
        joists(-256, -9, -240, 15, e, false, new int[] {-1, 7});
        for (int x : new int[] {-251, -246})
            for (int z : new int[] {-1, 7}) post(x, z, y, e, false);
        wainscot(-256, -9, -240, 15, y, "nswe");
        c.fill(-246, y, -9, -246, y + 1, -4, panel()); // the alcove
        c.fill(-245, y, -4, -243, y + 1, -4, panel());
        bunk(-241, y, -9, E);
        one("arms_chest", -243, y, -9, S);
        one("arms_chest", -242, y, -9, S);
        tall("armour_stand", -245, y, -9, S);
        one("quartermaster_desk", -251, y, -9, S);
        one("hall_bench", -251, y, -8, N);
        one("tally_board", -256, y + 1, -6, E);
        each("weapon_rack", -256, y, E, 0, true, -9, -8);
        run("hall_table", -250, y, 3, N, 8);
        run("hall_bench", -250, y, 2, S, 8);
        run("hall_bench", -250, y, 4, N, 8);
        tall("high_seat", -241, y, 3, W);
        great(-240, u + 2, 2, W);
        great(-240, u + 2, 4, W);
        for (int z : new int[] {1, 3, 5}) for (int yy = u + 3; yy <= u + 4; yy++) put("melee_trophy", -240, yy, z, W, Math.floorMod(z + yy, 3));
        for (int x = -254; x <= -248; x += 2) tall("armour_stand", x, y, 15, N); // the harness he has taken
        each("shield_wall", -256, u + 3, E, -1, false, 9, 10, 11, 12, 13);
        one("arms_chest", -256, y, 10, E);
        one("arms_chest", -256, y, 11, E);
        run("hall_bench", -253, y, 11, N, 4);
        one("brazier", -248, y, 11, N);
        one("brazier", -254, y, -3, N);
        wheel(-252, e - 2, 3);
        wheel(-243, e - 2, 3);
        for (int x : new int[] {-254, -249, -243}) lamp(x, e - 2, -1);
        lamp(-254, e - 2, 7);
        lamp(-249, e - 2, 7);
    }

    // ------------------------------------------------------------------------------------------------ the wing

    /**
     * The wing, under two beams the length of it on posts. The quartermaster's store: flags, his desk by the yard door,
     * the goods in double rows with aisles between. The infirmary: planks and panelling, the beds in bays between half
     * screens down both sides of a middle way, the surgeon's corner by the stack's foot. The wash room: cut stone,
     * stalls of stone down the west wall with their tubs, the cistern's barrels along the south, benches round a fire.
     * Over them the loft's stores.
     */
    private void wing() {
        int y = g + 1;
        floor(-354, 26, -336, 41, g, (x, z) -> flag(x, z, 0));
        floor(-354, 43, -336, 62, g, (x, z) -> SPRUCE);
        floor(-354, 64, -336, 78, g, (x, z) -> trim());
        joists(-354, 26, -336, 78, wu, true, new int[] {-348, -342}, WELL_WING);
        for (int z : new int[] {31, 37, 48, 58, 68, 74})
            for (int x : new int[] {-348, -342}) if (x != -348 || z != 58) post(x, z, y, wu, true);
        c.fill(-349, y, 55, -348, g + 16, 56, CapitalCastle.wall()); // the stack's foot, up through the loft
        wainscot(-354, 43, -336, 62, y, "we");
        // the store, z 26..41
        String[] goods = {"street_crates", "street_barrels", "street_sacks", "keg", "street_crates", "street_crates"};
        for (int x = -350; x <= -338; x += 2) one("arms_chest", x, y, 26, S);
        one("quartermaster_desk", -339, y, 36, S); // he stands at it, south of it
        one("tally_board", -336, y + 1, 36, W);
        for (int x = -354; x <= -337; x++) {
            if (x >= -349 && x <= -342) continue; // the way through to the infirmary
            for (int z : new int[] {36, 37, 40, 41}) {
                if (x > -349 && z < 40) continue; // the desk
                put(goods[Math.floorMod(x + z, 6)], x, y, z, N, 0);
            }
        }
        for (int x = -346; x <= -342; x += 2) tall("spear_rack", x, y, 29, N);
        for (int z = 32; z <= 35; z++)
            for (int x = -347; x <= -346; x++) { // a stack in the middle of the floor
                put(goods[Math.floorMod(x - z, 6)], x, y, z, N, 0);
            }
        for (int z = 29; z <= 30; z++) for (int x = -341; x <= -339; x++) put(goods[Math.floorMod(x + 2 * z, 6)], x, y, z, N, 0);
        one("practice_bin", -351, y, 33, N);
        one("practice_bin", -350, y, 33, N);
        // the infirmary, z 43..62: bed bays open to the middle way down both sides, a low screen between bed and bed
        for (int z = 44; z <= 52; z += 4) {
            bunk(-354, y, z, N);
            one("arms_chest", -352, y, z, W);
            c.fill(-354, y, z + 2, -352, y + 1, z + 2, panel());
        }
        for (int z : new int[] {44, 48, 56, 60}) { // the yard's door between the second and the third
            bunk(-336, y, z, S);
            one("arms_chest", -338, y, z, E);
            if (z != 60) c.fill(-338, y, z + 2, -336, y + 1, z + 2, panel());
        }
        c.fill(-338, y, 54, -336, y + 1, 54, panel());
        // the surgeon's corner by the stack: his table, the shelves behind him, a fire, the bench for who waits
        put("melee_surgeon_table", -351, y, 59, W, 0);
        put("melee_surgeon_table", -351, y, 60, W, 0);
        each("bandage_shelf", -354, y + 1, E, 0, false, 57, 59, 61);
        one("brazier", -350, y, 57, N);
        one("water_barrel", -354, y, 62, N);
        run("hall_bench", -351, y, 62, N, 4);
        one("tally_board", -349, y + 1, 43, S);
        run("hall_bench", -347, y, 45, E, 3);
        one("brazier", -347, y, 50, N);
        // the wash room, z 64..78
        for (int z = 64; z <= 76; z += 3) {
            one("water_barrel", -354, y, z, E);
            one("water_barrel", -354, y, z + 1, E);
            one("hall_bench", -352, y, z, W);
            if (z > 64) c.fill(-354, y, z - 1, -352, y + 1, z - 1, trim());
        }
        for (int x = -350; x <= -338; x += 2) one("water_barrel", x, y, 78, N); // no wash stands: the castle's are blue and gold
        one("brazier", -345, y, 71, N);
        run("hall_bench", -347, y, 69, S, 5);
        run("hall_bench", -347, y, 73, N, 5);
        run("hall_bench", -337, y, 65, W, 4);
        run("hall_bench", -337, y, 73, W, 5);
        for (int x = -341; x <= -340; x++) for (int z = 66; z <= 67; z++) one("water_barrel", x, y, z, N);
        for (int z : new int[] {28, 34, 40, 45, 51, 60, 65, 71, 77}) {
            lamp(-348, wu - 2, z);
            lamp(-342, wu - 2, z);
        }
        // the loft: what the quartermaster keeps for the day it is wanted
        int ly = wu + 1;
        for (int z = 36; z <= 76; z += 2) {
            put(goods[Math.floorMod(z / 2, 6)], -354, ly, z, E, 0);
        }
        for (int z = 28; z <= 76; z += 2) put(goods[Math.floorMod(z / 2 + 3, 6)], -336, ly, z, W, 0);
        for (int z = 38; z <= 74; z += 9) {
            tall("spear_rack", -346, ly, z, E);
            tall("armour_stand", -344, ly, z, E);
            one("arms_chest", -346, ly, z + 2, E);
            one("arms_chest", -344, ly, z + 2, W);
            one("practice_bin", -345, ly, z + 4, N);
        }
        bunk(-350, ly, 78, N); // spare beds, stacked away under the south gable
        bunk(-346, ly, 78, N);
        bunk(-342, ly, 78, N);
    }

    // ------------------------------------------------------------------------------------------------ the towers

    /** The towers' rooms: on every floor a guard room, its arms on the wall, a brazier, a chest, spears by the ladder; the watch's board in the gate tower. */
    private void towers() {
        for (int dy : new int[] {0, 8, 16, 24}) {
            int y = g + dy + 1;
            each("weapon_rack", 9, y, S, 0, true, -354, -353); // the west tower, x -356..-350, z 9..15
            one("brazier", -353, y, 12, N);
            one("arms_chest", -352, y, 15, N);
            one("arms_chest", -351, y, 15, N);
            tall("spear_rack", -356, y, 14, E);
            one("hall_bench", -354, y, 15, N);
            each("weapon_rack", 11, y, S, 0, true, -239, -238); // the east tower, x -241..-235, z 11..17
            one("brazier", -238, y, 14, N);
            one("arms_chest", -240, y, 17, N);
            one("arms_chest", -239, y, 17, N);
            tall("spear_rack", -235, y, 16, W);
            one("hall_bench", -237, y, 17, N);
        }
        int x0 = GATE[0] + 2, z1 = GATE[3] - 2; // the gate tower, x -299..-291; the room over the gate z 18..21, the rest z 13..21
        one("arms_chest", x0, u + 1, 19, E); // no rack before a light
        one("arms_chest", x0, u + 1, 20, E);
        one("brazier", x0 + 1, u + 1, z1, N);
        one("arms_chest", -291, u + 1, 18, W);
        one("arms_chest", -291, u + 1, 19, W);
        for (int dy : new int[] {16, 24, 32}) {
            int y = g + dy + 1;
            board(-298, -295, y, 16);
            each("weapon_rack", x0, y, E, 0, true, 13, 14);
            each("weapon_rack", 13, y, S, 0, true, -298, -297, -296);
            one("brazier", -292, y, 14, N);
            one("arms_chest", -291, y, 16, W);
            one("arms_chest", -291, y, 17, W);
            tall("spear_rack", -293, y, 13, S);
            tall("armour_stand", -295, y, z1, N);
        }
        for (int a = -1; a <= 1; a++) great(GATE_X + a, g + 11, GATE[3] + 1, S); // without, on the panel over the gate: three war banners abreast
    }
}
