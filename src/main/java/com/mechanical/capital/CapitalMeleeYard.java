package com.mechanical.capital;

import static com.mechanical.capital.CapitalMeleeGuild.DRILL;
import static com.mechanical.capital.CapitalMeleeGuild.LEVEL;
import static com.mechanical.capital.CapitalMeleeGuild.PISTE;
import static com.mechanical.capital.CapitalMeleeGuild.RINGS;
import static com.mechanical.capital.CapitalMeleeGuild.WX1;
import static com.mechanical.capital.CapitalMeleeGuild.X0;
import static com.mechanical.capital.CapitalMeleeGuild.X1;
import static com.mechanical.capital.CapitalMeleeGuild.Z0;
import static com.mechanical.capital.CapitalMeleeGuild.Z1;
import static com.mechanical.capital.CapitalMeleeGuild.beam;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Melee Guild's yard furnished (docs/capital-plan.md, "Melee Guild: bygget", phases 3 and 4): the lean-to gallery
 * along the wing and the spectators' stand along the east wall by the duellists' boards, each ring roped off inside
 * its kerb with a tiled shelter for its bench, water and tally, pells and straw men down their strip, the drill
 * square's spears down two sides, its fires, the drillmaster's block and the banner mast behind it, the weights by
 * the wing, a row of limes in kerbed beds, and what a yard gathers: a well, a trough and hitching rails, goods by the
 * store's door, lamps; round its open sides a yard wall with gates, the south one under an arch. Nothing stands in
 * the gate's way, before a door or on the street between hall and wing. Last, the guild's people
 * ({@link #people()}): each at the real thing it works at.
 */
final class CapitalMeleeYard {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    /** The lean-to's posts along the wing (none before a door), its line and its ends. */
    static final int[] POSTS = {26, 31, 36, 41, 46, 50, 55, 60, 65, 68, 73, 78};
    static final int LEAN_X = WX1 + 3, LEAN_Z0 = 26, LEAN_Z1 = 78;
    /** The gates in the yard's low wall: along the south (x0, x1), along the east (z0, z1). */
    /** The middle of the drill square, where the drillmaster's block and the mast stand; the south gate under its arch. */
    static final int MAST_X = (DRILL[0] + DRILL[2]) / 2;
    private static final int[] ARCH = {-284, -280};
    private static final int[][] SOUTH_GATES = {{-346, -342}, {-284, -280}, {-246, -243}}, EAST_GATES = {{26, 30}, {44, 48}};

    private final CapitalCastle c;
    private final int g, y;

    CapitalMeleeYard(CapitalCastle c, int g) {
        this.c = c;
        this.g = g;
        y = g + 1;
    }

    private void put(String name, int x, int yy, int z, Direction f, int part) {
        c.set(x, yy, z, CapitalFurniture.of(name, f, part));
    }

    private void one(String name, int x, int z, Direction f) {
        put("melee_" + name, x, y, z, f, 0);
    }

    private void tall(String name, int x, int z, Direction f) {
        put("melee_" + name, x, y, z, f, 0);
        put("melee_" + name, x, y + 1, z, f, 1);
    }

    /** A run of {@code len} of {@code name} (with its "melee_" or "street_") from (x, z) on along +x (north, south) or +z. */
    private void run(String name, int x, int z, Direction f, int len) {
        boolean alongX = f.getAxis() == Direction.Axis.Z, flip = f == S || f == W;
        for (int i = 0; i < len; i++)
            put(name, x + (alongX ? i : 0), y, z + (alongX ? 0 : i), f, len == 1 ? 0 : i == 0 ? (flip ? 3 : 1) : i == len - 1 ? (flip ? 1 : 3) : 2);
    }

    /** A slim timber post from the ground up to a head with braces at {@code top}, the braces along f's left and right. */
    private void post(int x, int z, int top, Direction f) {
        for (int yy = y; yy < top; yy++) put("melee_post", x, yy, z, f, 0);
        put("melee_post", x, top, z, f, 1);
    }

    /** A street lamp, four cells high. */
    private void lampPost(int x, int z) {
        for (int i = 0; i < 4; i++) put("street_lamp_post", x, y + i, z, N, i == 0 ? 0 : i == 3 ? 3 : 1);
    }

    void build() {
        leanTo();
        ring(RINGS[0], N, -298, 45, S);
        ring(RINGS[1], N, -262, 61, S);
        ring(RINGS[2], W, -254, 50, N);
        pells();
        drill();
        weights();
        piste();
        edges();
        stand();
        trees();
        street();
        people();
    }

    /**
     * The gallery along the wing's east wall: a tiled roof leaning on the wall, down to a beam on timber posts, a rafter
     * at each; under it benches against the wall, harness on its stands, the store's goods by its door, a fire each end.
     */
    private void leanTo() {
        for (int z = LEAN_Z0 - 1; z <= LEAN_Z1 + 1; z++)
            for (int k = 0; k < 4; k++) c.set(WX1 + 1 + k, g + 7 - k, z, CapitalCastle.slateStep(W));
        for (int z = LEAN_Z0; z <= LEAN_Z1; z++) c.set(LEAN_X, g + 4, z, beam(Direction.Axis.Z));
        for (int z : POSTS) {
            post(LEAN_X, z, g + 3, E);
            if (z % 3 == 1) put("melee_post", LEAN_X, g + 2, z, E, 2); // a lantern on its arm, out over the yard
            c.set(WX1 + 2, g + 5, z, beam(Direction.Axis.X));
            c.set(WX1 + 1, g + 6, z, beam(Direction.Axis.X));
        }
        int x = WX1 + 1;
        one("brazier", x, LEAN_Z0, E);
        one("brazier", x, LEAN_Z1, E);
        run("melee_hall_bench", x, 27, E, 3);
        put("street_barrels", x, y, 31, E, 0);
        put("street_crates", x, y, 36, E, 0);
        put("street_barrels", x, y, 37, E, 1);
        put("street_sacks", x + 1, y, 37, E, 0);
        run("melee_hall_bench", x, 40, E, 5);
        tall("armour_stand", x, 47, E);
        tall("armour_stand", x, 49, E);
        run("melee_hall_bench", x, 56, E, 5);
        tall("armour_stand", x, 62, E);
        tall("armour_stand", x, 64, E);
        tall("spear_rack", x, 67, E);
        run("melee_hall_bench", x, 73, E, 4);
    }

    /**
     * A ring roped off inside its kerb: a square of posts and two ropes, a corner post at each corner, open between two
     * posts on the side {@code gate}; and outside it from (px, pz) its shelter: a tiled pent on timber posts, braced
     * under the tiles, a lantern on its first; its back a dado of oak panelling between three posts, open over it; under
     * it a bench looking {@code look} at the ring, the water and the practice arms, the tally of bouts and a rail of pegs
     * with what was hung up on the dado, and behind it, to the yard, shields and another rail.
     */
    private void ring(int[] r, Direction gate, int px, int pz, Direction look) {
        int cx = r[0], cz = r[1], h = 6;
        Direction[] corners = {N, E, S, W}; // from the north-west corner round by the east
        int[][] at = {{-h, -h}, {h, -h}, {h, h}, {-h, h}};
        for (int k = 0; k < 4; k++) put("melee_ring_corner", cx + at[k][0], y, cz + at[k][1], corners[k], 0);
        for (Direction side : corners) {
            boolean alongX = side.getAxis() == Direction.Axis.Z;
            for (int t = -h + 1; t < h; t++) {
                int x = alongX ? cx + t : cx + side.getStepX() * h, z = alongX ? cz + side.getStepZ() * h : cz + t;
                boolean open = side == gate && (t == 1 || t == 2);
                if (open) continue;
                if (t % 3 != 0) put("melee_ring_rope", x, y, z, alongX ? N : E, 0);
                else put("melee_ring_post", x, y, z, alongX ? N : E, side != gate || t < 0 ? 2 : t == 0 ? 3 : 1);
            }
        }
        run("melee_hall_bench", px, pz, look, 3);
        one("water_barrel", px + 3, pz, look);
        one("practice_bin", px + 4, pz, look);
        int back = pz - look.getStepZ(), behind = back - look.getStepZ();
        for (int x = px - 1; x <= px + 5; x++) {
            if (x == px - 1 || x == px + 2 || x == px + 5) post(x, back, y + 2, look);
            else c.fill(x, y, back, x, y + 1, back, CapitalBlocks.MARTIAL_PANEL.get().defaultBlockState());
            c.set(x, y + 3, back, CapitalCastle.slateStep(look));
            c.set(x, y + 3, pz, beam(Direction.Axis.X));
            c.set(x, y + 4, pz, CapitalCastle.slateStep(look));
        }
        post(px - 1, pz, y + 2, look);
        post(px + 5, pz, y + 2, look);
        put("melee_post", px - 1, y + 1, pz, look, 2);
        put("melee_tally_board", px + 3, y + 1, pz, look, 0);
        put("melee_peg_rail", px, y + 1, pz, look, 0);
        put("melee_peg_rail", px + 1, y + 1, pz, look, 1);
        Direction away = look.getOpposite();
        put("melee_peg_rail", px, y + 1, behind, away, 2);
        put("melee_shield_wall", px + 1, y + 1, behind, away, Math.floorMod(px, 3));
        put("melee_shield_wall", px + 3, y + 1, behind, away, Math.floorMod(px + 1, 3));
        put("melee_peg_rail", px + 4, y + 1, behind, away, 1);
    }

    /** The pells' strip before the hall: a pell and a straw man by turns on the beaten places. */
    private void pells() {
        for (int k = 0; k < 6; k++) tall(k % 2 == 0 ? "pell" : "training_dummy", -279 + 5 * k, 23, S);
        one("practice_bin", -285, 26, N);
        run("melee_hall_bench", -249, 22, W, 3);
        for (int k = 0; k < 3; k++) tall(k == 1 ? "pell" : "training_dummy", -322 + 4 * k, 36, S); // a second line, towards the wing
        run("melee_hall_bench", -320, 39, N, 3);
        one("practice_bin", -316, 39, N);
    }

    /**
     * The drill square: the spears racked free down its west and east sides, facing in; a fire at each corner; at its
     * head, the south, the drillmaster's block of cut stone, three by three with a step up, and behind it the banner
     * mast, two war banners under its yard.
     */
    private void drill() {
        for (int z = DRILL[1] + 3; z <= DRILL[3] - 3; z += 3) {
            tall("spear_rack", DRILL[0] - 1, z, E);
            tall("spear_rack", DRILL[2] + 1, z, W);
        }
        for (int x : new int[] {DRILL[0], DRILL[2]})
            for (int z : new int[] {DRILL[1], DRILL[3]}) one("brazier", x, z, N);
        c.fill(MAST_X - 1, y, DRILL[3] - 4, MAST_X + 1, y, DRILL[3] - 2, CapitalCastle.trim());
        for (int x = MAST_X - 1; x <= MAST_X + 1; x++) c.set(x, y, DRILL[3] - 5, CapitalCastle.step(S, false));
        post(MAST_X, DRILL[3] + 1, y + 9, N);
        c.fill(MAST_X - 1, y + 10, DRILL[3] + 1, MAST_X + 1, y + 10, DRILL[3] + 1, beam(Direction.Axis.X));
        for (int x = MAST_X - 1; x <= MAST_X + 1; x += 2)
            for (int k = 0; k < 4; k++) put("melee_great_banner", x, y + 6 + k, DRILL[3] + 1, N, k);
    }

    /** The weights' corner by the wing: stones and iron by size, the bars on their stands, two sandbags on their gallows, a bench and water. */
    private void weights() {
        for (int x = -327; x <= -323; x++) put("melee_weights", x, y, 60, N, Math.floorMod(x, 3));
        run("melee_weight_bar", -327, 62, N, 3);
        run("melee_weight_bar", -323, 62, N, 3);
        tall("sandbag_frame", -326, 65, N);
        tall("sandbag_frame", -322, 65, N);
        run("melee_hall_bench", -327, 67, N, 3);
        one("water_barrel", -323, 67, N);
    }

    /** The duellists' boards on the east side: a bench and practice arms at its head, spears at its foot. */
    private void piste() {
        run("melee_hall_bench", PISTE[0], PISTE[1] - 2, S, 3);
        one("practice_bin", PISTE[2], PISTE[1] - 2, S);
        tall("spear_rack", PISTE[0] + 2, PISTE[3] + 2, N);
    }

    private static boolean gate(int[][] gates, int v) {
        for (int[] k : gates) if (v >= k[0] && v <= k[1]) return true;
        return false;
    }

    /** Whether a pier stands in the wall at v: either side of a gate, and every eighth block. */
    private static boolean pier(int[][] gates, int v) {
        for (int[] k : gates) if (v == k[0] - 1 || v == k[1] + 1) return true;
        return Math.floorMod(v, 8) == 0;
    }

    /**
     * The yard wall round the open sides (the south, the east below the hall's end, the west below the wing): rubble four
     * high under a coping, piers of cut stone, a lamp within either side of each gate. The south gate's arch is
     * {@link #arch()}'s.
     */
    private void edges() {
        for (int x = X0; x <= X1; x++) edge(x, Z1, gate(SOUTH_GATES, x), pier(SOUTH_GATES, x));
        for (int z = 24; z < Z1; z++) edge(X1, z, gate(EAST_GATES, z), pier(EAST_GATES, z));
        for (int z = 84; z < Z1; z++) edge(X0, z, false, false);
        for (int[] k : SOUTH_GATES) {
            if (k[0] == ARCH[0]) continue; // the arch's piers carry their own lanterns
            lampPost(k[0] - 1, Z1 - 1);
            lampPost(k[1] + 1, Z1 - 1);
        }
        for (int[] k : EAST_GATES) {
            lampPost(X1 - 1, k[0] - 1);
            lampPost(X1 - 1, k[1] + 1);
        }
        lampPost(-289, 44); // and two in the open yard, off the walks
        lampPost(-318, 40);
    }

    private void edge(int x, int z, boolean gate, boolean pier) {
        if (gate) return;
        c.fill(x, y, z, x, y + 3, z, pier ? CapitalCastle.trim() : CapitalCastle.wall());
        c.set(x, y + 4, z, pier ? CapitalCastle.trim() : CapitalCastle.slab(false));
        if (pier) c.set(x, y + 5, z, CapitalCastle.slab(false));
    }

    /**
     * The spectators' stand along the east wall by the duellists' boards: the wall raised behind it, a tiled pent down
     * to a beam on timber posts, two tiers of benches under it; its last bay the covered store of spears and harness.
     */
    private void stand() {
        int bx = X1 - 1, z0 = 54, z1 = 79;
        BlockState planks = Blocks.SPRUCE_PLANKS.defaultBlockState();
        for (int z = z0 - 1; z <= z1 + 1; z++) {
            c.fill(X1, y, z, X1, g + 7, z, CapitalCastle.wall());
            c.set(X1, g + 8, z, CapitalCastle.slab(false));
            for (int k = 0; k < 4; k++) c.set(bx - k, g + 7 - k, z, CapitalCastle.slateStep(E));
        }
        for (int z = z0; z <= z1; z++) {
            c.set(bx - 2, g + 4, z, beam(Direction.Axis.Z));
            c.set(bx, y, z, planks);
            if ((z - z0) % 5 != 0) continue;
            post(bx - 2, z, g + 3, E);
            if ((z - z0) % 10 == 5) put("melee_post", bx - 2, g + 2, z, W, 2);
            c.set(bx - 1, g + 5, z, beam(Direction.Axis.X));
            c.set(bx, g + 6, z, beam(Direction.Axis.X));
            if (z + 4 > z1) continue;
            boolean store = z + 5 >= z1;
            for (int k = 1; k <= 4; k++) {
                if (store) { // spears and harness by turns
                    String rack = "melee_" + (k % 2 == 1 ? "spear_rack" : "armour_stand");
                    put(rack, bx, y + 1, z + k, W, 0);
                    put(rack, bx, y + 2, z + k, W, 1);
                    continue;
                }
                int part = k == 1 ? 3 : k == 4 ? 1 : 2; // looking west, the run's far end is its first
                put("melee_hall_bench", bx, y + 1, z + k, W, part);
                put("melee_hall_bench", bx - 1, y, z + k, W, part);
            }
            if (store) one("practice_bin", bx - 1, z + 1, W);
            if (store) one("arms_chest", bx - 1, z + 3, W);
        }
    }

    /** Three limes of the parade's kind down the yard's south-east, each in a raised bed kerbed with the guild's cut stone. */
    private void trees() {
        for (int z : new int[] {58, 69, 80})
            CapitalParade.tree((px, py, pz, s) -> c.set(px, py, pz, s.is(CapitalBlocks.NOBLE_DRESSED.get()) ? CapitalCastle.trim()
                    : s.is(CapitalBlocks.NOBLE_DRESSED_SLAB.get()) ? CapitalCastle.slab(false) : s), -247, y, z, CapitalCastle.hash(-247, 7, z));
    }

    /** By the street's end of the yard: hitching rails and a trough under the wing's gable; the well in the middle of the yard. */
    private void street() {
        run("street_hitching_post", -328, 24, N, 3);
        run("street_trough", -323, 24, N, 2);
        put("street_well", -291, y, 50, N, 0);
        put("street_well", -291, y + 1, 50, N, 1);
        one("water_barrel", -290, 51, N);
        put("street_crates", -305, y, 20, S, 0); // goods set down by the hall's front, wood under the wing's south gable
        put("street_barrels", -304, y, 20, S, 0);
        put("street_crates", -304, y, 21, S, 1);
        run("street_woodpile", -352, 82, S, 3);
    }

    // ------------------------------------------------------------------------------------------------ the surrounds

    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int NONE = Integer.MIN_VALUE, GROUND = PLAN.kinds.indexOf("ground"), BUILDING = PLAN.kinds.indexOf("building");
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** A plant on the turf: it goes when the turf under it is paved or walled. */
    private static final CapitalSink.When PLANT = (lv, pos) -> {
        BlockState s = lv.getBlockState(pos);
        return !s.isAir() && (s.canBeReplaced() || s.is(BlockTags.FLOWERS) || s.is(Blocks.BUSH));
    };
    private static final CapitalSink.When NO_TREE = (lv, pos) -> !lv.getBlockState(pos).is(BlockTags.LOGS);

    /** How far the land at plan (x, z) stands over the yard, as {@link CapitalGround} shapes it; NONE on a way up or outside the wall. */
    private static int over(int x, int z) {
        int l = PLAN.level(x, z);
        if (l < 0 || CapitalWays.WAYS.at(x, z) != null) return NONE;
        boolean kept = CapitalHouses.HOUSES.built(x, z) || CapitalHouses.HOUSES.lane(x, z) || CapitalHouses.HOUSES.harbourQuay(x, z) || CapitalParade.in(x, z);
        return l - LEVEL + (kept ? 0 : CapitalRelief.RELIEF_MAP.lift(x, z));
    }

    /** Whether (x, z) is level ground outside the plot that is no street's paving: a block's trodden yard, turf. The guild may lay stone on it. */
    private static boolean soil(int x, int z) {
        int k = PLAN.kind(x, z);
        return !CapitalMeleeGuild.plot(x, z) && (k == GROUND || k == BUILDING) && over(x, z) == 0;
    }

    private static double chance(int x, int z, int salt) {
        return CapitalCastle.hash(x, salt, z) % 1000 / 1000.0;
    }

    /** The ground at (x, z) laid with s, what grew there taken away. */
    private void pave(int x, int z, BlockState s) {
        c.set(x, g, z, s);
        c.w.setIf(x, y, z, AIR, PLANT);
        c.w.setIf(x, y + 1, z, AIR, PLANT);
    }

    private void setts(int x, int z, int wear) {
        pave(x, z, CapitalBlocks.paving(CapitalBlocks.Paving.COBBLE, wear, c.w.at(x, g, z)));
    }

    private void flags(int x, int z, int wear) {
        pave(x, z, CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, wear, c.w.at(x, g, z)));
    }

    /**
     * How the guild meets the town round it (its own part, reaching past the plot): the yard wall's foot, a threshold
     * before each gate, the south gate's arch, a gutter behind the hall, and to the west, under the Magic Guild's hill,
     * the walk round the corner tower, the landing at the stair's foot and the piers of the way in. Streets stay the
     * trodden earth and the cobbles the town gave them; only what lies against the guild is stone.
     */
    void surrounds() {
        feet();
        apron((ARCH[0] + ARCH[1]) / 2.0, Z1 + 0.5, 6.5);
        apron(-344, Z1 + 0.5, 4);
        apron(-244.5, Z1 + 0.5, 4);
        for (int[] k : EAST_GATES) apron(X1 + 0.5, (k[0] + k[1]) / 2.0, 4);
        lanes();
        west();
        arch();
    }

    /**
     * The yard wall's foot on its outer side: a course of cut stone in the ground and on it a weathered plinth, a
     * pier's foot standing proud under a cap, a stone at each of the two corners; beyond it a gutter of mossy setts,
     * broken, so the wall does not stand straight out of the street's earth.
     */
    private void feet() {
        for (int x = X0; x <= X1; x++)
            if (!gate(SOUTH_GATES, x) && (x < ARCH[0] - 3 || x > ARCH[1] + 3)) foot(x, Z1, S, pier(SOUTH_GATES, x) || x == X0 || x == X1);
        for (int z = 24; z < Z1; z++) if (!gate(EAST_GATES, z)) foot(X1, z, E, pier(EAST_GATES, z));
        for (int z = 84; z < Z1; z++) foot(X0, z, W, false);
        for (int x : new int[] {X0 - 1, X1 + 1}) {
            if (over(x, Z1 + 1) != 0) continue;
            c.fill(x, g, Z1 + 1, x, y, Z1 + 1, CapitalCastle.trim());
            c.set(x, y + 1, Z1 + 1, CapitalCastle.slab(false));
        }
    }

    private void foot(int x, int z, Direction out, boolean pier) {
        int fx = x + out.getStepX(), fz = z + out.getStepZ(), gx = fx + out.getStepX(), gz = fz + out.getStepZ();
        if (over(fx, fz) != 0) return;
        c.set(fx, g, fz, CapitalCastle.trim());
        c.set(fx, y, fz, pier ? CapitalCastle.trim() : CapitalCastle.step(out.getOpposite(), false));
        if (pier) c.set(fx, y + 1, fz, CapitalCastle.slab(false));
        if (soil(gx, gz) && chance(gx, gz, 94) < 0.7) setts(gx, gz, 2);
    }

    /** A threshold outside a gate at (cx, cz): cut stone in the gateway's breadth, flags round it, setts thinning out into the street's earth. */
    private void apron(double cx, double cz, double r) {
        for (int x = (int) Math.floor(cx - r - 2); x <= cx + r + 2; x++)
            for (int z = (int) Math.floor(cz - r - 2); z <= cz + r + 2; z++) {
                if (!soil(x, z)) continue;
                double d = Math.hypot(x - cx, z - cz), n = chance(x, z, 93);
                if (d <= r * 0.5) pave(x, z, CapitalCastle.trim());
                else if (d <= r - 0.5 + n) flags(x, z, d < r * 0.75 ? 1 : 0);
                else if (d <= r + 2 && n < (r + 2 - d) / 2.4) setts(x, z, 2);
            }
    }

    /** Behind the hall a gutter of setts along its foot; along the yard's other open edges a broken fringe of them. */
    private void lanes() {
        for (int x = X0 - 1; x <= X1 + 1; x++) {
            if (soil(x, Z0 - 1)) setts(x, Z0 - 1, chance(x, Z0 - 1, 95) < 0.75 ? 2 : 0);
            if (soil(x, Z0 - 2) && chance(x, Z0 - 2, 95) < 0.45) setts(x, Z0 - 2, 2);
        }
        for (int z = Z0; z < 24; z++) if (soil(X1 + 1, z) && chance(X1 + 1, z, 95) < 0.6) setts(X1 + 1, z, 2);
        for (int z = 28; z < 84; z++) if (soil(X0 - 1, z) && chance(X0 - 1, z, 95) < 0.6) setts(X0 - 1, z, 2);
    }

    /**
     * West of the hall, under the Magic Guild's hill (its turf and its stair are that part's own and stay): the walk
     * round the corner tower's foot flagged, from the hall's gable to the street; the turf by the stair's foot a flagged
     * landing either side of the street; and where the hill's turf stands over these, a low retaining wall of rubble
     * under a coping of cut stone, dying into the bank where the lawn before the gable widens. The way in between tower
     * and wing: a threshold of cut stone across the street's cobbles between two piers, one on the tower's plinth and one
     * against the wing's, a lantern on each.
     */
    private void west() {
        BlockState trim = CapitalCastle.trim();
        for (int x = X0 - 8; x < X0; x++)
            for (int z = Z0 - 1; z <= 27; z++) {
                int o = over(x, z), k = PLAN.kind(x, z);
                if (o == NONE || k != GROUND && k != BUILDING) continue;
                if (o == 0) {
                    boolean walk = z >= 2 && z <= 17 && x >= X0 - 3, landing = z >= 16 && x >= X0 - 7;
                    if (walk && x == X0 - 1) pave(x, z, trim);
                    else if (walk || landing) flags(x, z, chance(x, z, 96) < 0.5 ? 1 : 0);
                    else if (x == X0 - 1 && chance(x, z, 95) < 0.6) setts(x, z, 2);
                    continue;
                }
                boolean foot = false; // the hill's first step up from level ground
                for (int dx = -1; dx <= 1; dx++)
                    for (int dz = -1; dz <= 1; dz++) foot |= CapitalMeleeGuild.plot(x + dx, z + dz) || over(x + dx, z + dz) == 0;
                if (o < 1 || o > 3 || !foot) continue;
                for (int yy = y; yy < y + o; yy++) c.w.setIf(x, yy, z, CapitalCastle.wall(), NO_TREE);
                c.w.setIf(x, y + o, z, CapitalCastle.slab(false), NO_TREE);
                c.w.setIf(x, y + o + 1, z, AIR, PLANT);
            }
        int px = X0 + 1;
        for (int z = 19; z <= 22; z++) c.set(px, g, z, trim);
        for (int z : new int[] {18, 23}) {
            c.set(px, g, z, trim);
            for (int yy = y; yy <= y + 2; yy++) c.set(px, yy, z, yy == y + 1 ? CapitalCastle.gilt() : trim);
            c.set(px, y + 3, z, CapitalCastle.slab(false));
            put("street_wall_lantern", px - 1, y + 2, z, W, 0);
        }
    }

    /**
     * The south gate to the town's street: two piers of cut stone standing a block proud of the wall either side, an
     * iron band where the arch springs, a plinth round their feet; between them an arch of cut stone, its keystone
     * banded and hanging into the way; over it a course with the guild's shields on both faces under a hood of slabs
     * three deep, a block and a cap over the keystone. A lit lantern on each pier, within and without.
     */
    private void arch() {
        int a0 = ARCH[0], a1 = ARCH[1], mid = (a0 + a1) / 2;
        BlockState trim = CapitalCastle.trim();
        for (int x = a0 - 3; x <= a1 + 3; x++) {
            boolean pier = x < a0 || x > a1, flank = x == a0 - 3 || x == a1 + 3;
            Direction side = x < mid ? W : E;
            for (int z = Z1 - 2; z <= Z1 + 2; z++) {
                boolean skirt = flank || z == Z1 - 2 || z == Z1 + 2; // the plinth round the piers' feet
                if (!pier || z == Z1 && flank) continue;
                if (skirt) {
                    if (z > Z1 && over(x, z) != 0) continue;
                    c.set(x, g, z, trim);
                    c.set(x, y, z, flank ? (z == Z1 - 2 || z == Z1 + 2 ? CapitalCastle.slab(false) : CapitalCastle.step(side.getOpposite(), false)) : CapitalCastle.step(z < Z1 ? S : N, false));
                    continue;
                }
                c.set(x, g, z, trim);
                for (int yy = y; yy <= y + 7; yy++) c.set(x, yy, z, yy == y + 4 ? CapitalCastle.gilt() : trim);
            }
            if (flank) continue;
            for (int z = Z1 - 1; z <= Z1 + 1; z++) c.set(x, y + 8, z, CapitalCastle.slab(false)); // the hood
            if (pier) continue;
            int m = Math.abs(x - mid);
            c.set(x, g, Z1, trim);
            c.fill(x, y, Z1, x, y + 5, Z1, AIR);
            if (m == 2) {
                c.set(x, y + 4, Z1, CapitalCastle.step(side, true));
                c.set(x, y + 5, Z1, trim);
            } else c.set(x, y + 5, Z1, m == 1 ? CapitalCastle.step(side, true) : CapitalCastle.slab(true));
            c.set(x, y + 6, Z1, m == 0 ? CapitalCastle.gilt() : trim);
            c.set(x, y + 7, Z1, trim);
            if (m > 1) continue;
            put("melee_shield_wall", x, y + 7, Z1 - 1, N, Math.floorMod(x, 3));
            put("melee_shield_wall", x, y + 7, Z1 + 1, S, Math.floorMod(x + 1, 3));
        }
        c.set(mid, y + 8, Z1, trim);
        c.set(mid, y + 9, Z1, CapitalCastle.slab(false));
        for (int x : new int[] {a0 - 1, a1 + 1}) {
            put("street_wall_lantern", x, y + 3, Z1 - 2, N, 0);
            put("street_wall_lantern", x, y + 3, Z1 + 2, S, 0);
        }
    }

    // ------------------------------------------------------------------------------------------------ the people

    /**
     * The guild's people: the cast of {@link CapitalMeleeSpawns#SPOTS}, in its order, each at a post by the real thing it
     * works at (nobody walks a route yet): the Guildmaster on the dais before his seat; pairs face to face in the rings
     * and on the duellists' boards; three at a pell or a straw man; the drill line before the drillmaster on his block;
     * two lifting at the weights; the armourer at the grindstone, the quartermaster at his desk, the surgeon at his table
     * and a recruit binding his arm by the bench. Their models' own props are left out ({@link CapitalFighter#placed()}).
     */
    private void people() {
        int[][] at = {{-295, 1, -5}, {-311, 0, 52}, {-309, 0, 52}, {PISTE[0] + 2, 0, 66}, {PISTE[0] + 2, 0, 68}, {-271, 0, 72}, {-270, 0, 72}, {-307, 0, 58}, {-305, 0, 58},
                {-253, 0, 38}, {-251, 0, 38}, {-274, 0, 24}, {-269, 0, 24}, {-264, 0, 24}, {MAST_X - 3, 0, 81}, {MAST_X - 1, 0, 81}, {MAST_X + 1, 0, 81}, {MAST_X + 3, 0, 81},
                {MAST_X, 1, DRILL[3] - 3}, {-304, 0, 47}, {-299, 0, 83}, {-324, 0, 64}, {-320, 0, 64}, {-255, 0, -7}, {-339, 0, 37}, {-352, 0, 59}, {-349, 0, 61}};
        Direction[] face = {S, E, W, S, N, E, W, E, W, E, W, N, N, N, S, S, S, S, N, S, W, N, N, N, N, E, N};
        for (int n = 0; n < at.length; n++) {
            int who = n;
            CapitalCastleFolk.set(c.w, at[n][0], y + at[n][1], at[n][2], face[n], (l, p, yaw, seed) -> fighter(l, who, p, yaw));
        }
    }

    /** Number n of the cast, set at p by the build. */
    static @Nullable CapitalFighter fighter(ServerLevelAccessor level, int n, BlockPos p, int yaw) {
        CapitalMeleeSpawns.Spot s = CapitalMeleeSpawns.SPOTS.get(n);
        return CapitalFighter.spawn(level, s.kind(), CapitalMeleeSpawns.female(n), CapitalMeleeSpawns.skin(n), s.act(), List.of(p), List.of(yaw), true);
    }
}
