package com.mechanical.capital;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Archery Guild east in the Capital (docs/capital-plan.md, "Archery Guild: bygget"; the plan's landmark 13): a
 * hunting lodge of timber on a stone ground floor under green tiles, with the bowyer's and the fletcher's workshops as
 * gabled wings, on its plot at the south end of the long green. North of it the range: a shooting line under a lean-to,
 * six lanes over the low ground to targets set at the foot of the bank that crosses the green aslant (so no two stand
 * equally far), and on top of the bank a timber watch tower. The falconer's yard lies east of the lodge, the hunters'
 * west. The houses are the town's own kit (CapitalKit) with the guild's roof; all that stands in and round them is the
 * guild's own furniture (scripts/castle_furniture_archery.py).
 */
final class CapitalArcheryGuild {
    /** The plot (plan kind building, level 0): the lodge fills it. */
    static final int X0 = 491, X1 = 548, Z0 = 50, Z1 = 62;
    /** The main lodge and the wings: their west walls and widths; all front north on Z0. */
    private static final int HALL_X = 507, HALL_W = 27, HALL_D = 13, WING_W = 13, WING_D = 11, WEST_X = 492, EAST_X = 536;
    /** The shooting line's z (the archers stand on it, facing north), the lanes' x, the tower on the bank. */
    static final int LINE = 38, LANE0 = 499, LANES = 6, LANE_STEP = 8, TOWER_X = 519, TOWER_Z = 1;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final CapitalCastle c;
    /** The low ground's y (the plan's level 0): the plot's top block. */
    private final int g;

    private CapitalArcheryGuild(CapitalCastle c) {
        this.c = c;
        g = c.town - 24;
    }

    static List<CapitalCastle.Part> parts() {
        return List.of(part("archery lodge", X0 - 12, Z0 - 4, X1 + 12, Z1 + 3, CapitalArcheryGuild::lodge),
                part("archery line", LANE0 - 6, LINE - 4, LANE0 + (LANES - 1) * LANE_STEP + 6, LINE + 5, CapitalArcheryGuild::line),
                part("archery lanes", LANE0 - 4, -40, LANE0 + (LANES - 1) * LANE_STEP + 4, LINE - 3, CapitalArcheryGuild::lanes),
                part("archery tower", TOWER_X - 5, TOWER_Z - 5, TOWER_X + 5, TOWER_Z + 5, CapitalArcheryGuild::tower));
    }

    private static CapitalCastle.Part part(String name, int x0, int z0, int x1, int z1, java.util.function.Consumer<CapitalArcheryGuild> build) {
        return new CapitalCastle.Part(name, x0, z0, x1, z1, c -> build.accept(new CapitalArcheryGuild(c)));
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private static BlockState fx(String name, Direction f, int part) {
        return CapitalFurniture.of("archery_" + name, f, part);
    }

    /** The ground's top block at (x, z). */
    private int top(int x, int z) {
        return g + Math.max(0, CapitalPlan.PLAN.level(x, z)) + CapitalRelief.RELIEF_MAP.lift(x, z);
    }

    /** A jointed piece of n blocks from (x, z) stepping along {@code step}, its front looking f, standing on y. */
    private void run(int x, int y, int z, Direction step, int n, String name, Direction f) {
        boolean leftFirst = step == f.getClockWise();
        for (int i = 0; i < n; i++)
            c.set(x + step.getStepX() * i, y, z + step.getStepZ() * i, fx(name, f, n == 1 ? 0 : i > 0 && i < n - 1 ? 2 : (i == 0) == leftFirst ? 1 : 3));
    }

    private void tall(int x, int y, int z, String name, Direction f, int n) {
        for (int k = 0; k < n; k++) c.set(x, y + k, z, fx(name, f, k));
    }

    /** s on the ground at (x, z), whatever grows there cleared. */
    private void stand(int x, int z, BlockState s) {
        c.set(x, top(x, z) + 1, z, s);
        c.set(x, top(x, z) + 2, z, AIR);
    }

    private void clear(int x, int z) {
        CapitalSink.When plant = (lv, pos) -> !lv.getBlockState(pos).isAir() && lv.getBlockState(pos).canBeReplaced();
        c.w.setIf(x, top(x, z) + 1, z, AIR, plant);
        c.w.setIf(x, top(x, z) + 2, z, AIR, plant);
    }

    private static BlockState log(Direction.Axis a) {
        return Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, a);
    }

    private void who(int x, int y, int z, Direction f, ArcherKind kind) {
        CapitalCastleFolk.set(c.w, x, y, z, f, (l, p, yaw, s) -> CapitalArcher.spawn(l, kind, (s & 1) != 0, (s >> 1) % ArcherKind.SKINS, List.of(p), List.of(yaw)));
    }

    /** One of the town's kit houses with its front-left ground corner at (ox, oz), its front north. */
    private void house(int ox, int oz, CapitalKit.Spec spec) {
        Map<Long, BlockState> put = new HashMap<>();
        CapitalKit.build(spec, new CapitalKit.Canvas() {
            @Override
            public void put(int x, int y, int z, BlockState s) {
                put.put(((long) x & 0xFFFFF) << 40 | ((long) (y + 64) & 0xFFFFF) << 20 | (long) z & 0xFFFFF, s);
                if (s.getBlock() instanceof CapitalBlocks.AshlarBlock) s = CapitalBlocks.AshlarBlock.at(s, c.w.at(ox + x, g + 1 + y, oz + z));
                c.set(ox + x, g + 1 + y, oz + z, s);
            }

            @Override
            public BlockState get(int x, int y, int z) {
                return put.get(((long) x & 0xFFFFF) << 40 | ((long) (y + 64) & 0xFFFFF) << 20 | (long) z & 0xFFFFF);
            }
        });
    }

    // ------------------------------------------------------------------------------------------------ the lodge

    /**
     * The lodge on its plot: the hall in the middle (a stone ground floor five high, a jettied timber storey with
     * dormers), the bowyer's shop west and the fletcher's east as lower wings with their gables and hoists to the range;
     * the yard between and behind them of trodden earth; the falconer's yard east and the hunters' frames west.
     */
    private void lodge() {
        BlockState trodden = com.mechanical.EarthBlocks.TRODDEN_EARTH.get().defaultBlockState(), coarse = Blocks.COARSE_DIRT.defaultBlockState();
        for (int x = X0 - 1; x <= X1 + 1; x++)
            for (int z = Z0 - 3; z <= Z1 + 1; z++) {
                if (!"building".equals(CapitalPlan.PLAN.kindName(x, z)) && z >= Z0) continue;
                if (z < Z0 && (CapitalPlan.PLAN.level(x, z) != 0 || CapitalRelief.RELIEF_MAP.lift(x, z) != 0)) continue;
                double n = CapitalCastle.noise(x, z, 4, 81);
                if (z < Z0 && n > 0.75) continue; // the forecourt's ragged edge
                c.set(x, top(x, z), z, n < 0.6 ? trodden : coarse);
                clear(x, z);
            }
        house(HALL_X, Z0, new CapitalKit.Spec(HALL_W, HALL_D, 1, 4, false, false, 1, 1, CapitalKit.GREEN, CapitalKit.Front.HOME, false, true, true, true, 0, 9131, CapitalKit.Style.TIMBER));
        house(WEST_X, Z0, new CapitalKit.Spec(WING_W, WING_D, 1, 4, true, false, 1, 2, CapitalKit.GREEN, CapitalKit.Front.SHOP, true, false, true, false, 0, 9132, CapitalKit.Style.TIMBER));
        house(EAST_X, Z0, new CapitalKit.Spec(WING_W, WING_D, 1, 4, true, false, 1, 2, CapitalKit.GREEN, CapitalKit.Front.SHOP, true, false, true, false, 0, 9133, CapitalKit.Style.TIMBER));
        int y = g + 1, hx0 = HALL_X + 1, hx1 = HALL_X + HALL_W - 2, hz1 = Z0 + HALL_D - 2, mid = HALL_X + HALL_W / 2;
        // the hall stands open to its upper windows: the floor over it taken out, tie beams across in its place, the chandeliers hung from them
        for (int x = hx0; x <= hx1; x++)
            for (int z = Z0 + 1; z <= hz1; z++) {
                c.set(x, y + 4, z, (x - HALL_X) % 4 == 1 ? log(Direction.Axis.Z) : AIR);
                c.w.setIf(x, y + 3, z, AIR, (lv, pos) -> lv.getBlockState(pos).is(Blocks.LANTERN));
            }
        for (int x = mid - 8; x <= mid + 8; x += 4) {
            c.set(x, y + 2, hz1, fx("lodge_lantern", Direction.NORTH, 0));
            if (Math.abs(x - mid) > 2) c.set(x, y + 2, Z0 + 1, fx("lodge_lantern", Direction.SOUTH, 0));
        }
        // the hall: two long tables with their benches, the guild's banner between trophies on the far wall, bows racked on the end walls
        for (int tx : new int[] {mid - 9, mid + 4}) {
            run(tx, y, Z0 + 7, Direction.EAST, 6, "arrow_table", Direction.NORTH);
            run(tx, y, Z0 + 6, Direction.EAST, 6, "lodge_bench", Direction.SOUTH);
            run(tx, y, Z0 + 8, Direction.EAST, 6, "lodge_bench", Direction.NORTH);
            int bx = HALL_X + 1 + Math.floorDiv(tx + 3 - HALL_X - 1, 4) * 4; // under the nearest beam
            c.set(bx, y + 3, Z0 + 7, fx("lodge_chandelier", Direction.NORTH, 0));
        }
        tall(mid, y + 1, hz1, "banner", Direction.NORTH, 2);
        c.set(mid - 6, y + 3, hz1, fx("trophy", Direction.NORTH, 0));
        c.set(mid + 6, y + 3, hz1, fx("trophy", Direction.NORTH, 1));
        c.set(mid - 2, y + 3, hz1, fx("trophy", Direction.NORTH, 2));
        c.set(mid + 2, y + 3, hz1, fx("trophy", Direction.NORTH, 2));
        for (int z : new int[] {Z0 + 3, Z0 + 9}) {
            tall(hx0, y, z, "bow_rack", Direction.EAST, 2);
            tall(hx1, y, z, "bow_rack", Direction.WEST, 2);
        }
        c.set(hx0, y, hz1, fx("pavise", Direction.NORTH, 0));
        c.set(hx1, y, hz1, fx("pavise", Direction.NORTH, 0));
        c.set(mid - 3, y, Z0 + 2, fx("quiver_stand", Direction.NORTH, 0));
        c.set(mid + 3, y, Z0 + 2, fx("quiver_stand", Direction.NORTH, 0));
        c.set(hx0, y, Z0 + 1, fx("arrow_barrel", Direction.NORTH, 0));
        c.set(hx1, y, Z0 + 1, fx("arrow_barrel", Direction.NORTH, 0));
        who(mid, y, hz1 - 2, Direction.NORTH, ArcherKind.GUILDMASTER);
        // the bowyer's shop: his bench under the back wall, staves racked, the stringing jig
        int wz = Z0 + WING_D - 2;
        run(WEST_X + 3, y, wz, Direction.EAST, 4, "bowyer_bench", Direction.NORTH);
        c.set(WEST_X + 8, y, wz, fx("string_jig", Direction.NORTH, 0));
        tall(WEST_X + 1, y, wz - 2, "bow_rack", Direction.EAST, 2);
        tall(WEST_X + WING_W - 2, y, wz - 2, "bow_rack", Direction.WEST, 2);
        c.set(WEST_X + WING_W - 2, y, wz, fx("straw_bale", Direction.NORTH, 0));
        c.set(WEST_X + 6, y + 2, wz, fx("lodge_lantern", Direction.NORTH, 0));
        c.set(EAST_X + 6, y + 2, wz, fx("lodge_lantern", Direction.NORTH, 0));
        who(WEST_X + 5, y, wz - 1, Direction.SOUTH, ArcherKind.BOWYER);
        // the fletcher's: her bench, shafts by the barrel, quivers
        run(EAST_X + 3, y, wz, Direction.EAST, 4, "fletcher_bench", Direction.NORTH);
        c.set(EAST_X + 1, y, wz, fx("arrow_barrel", Direction.NORTH, 0));
        c.set(EAST_X + 1, y, wz - 1, fx("arrow_barrel", Direction.NORTH, 0));
        c.set(EAST_X + WING_W - 2, y, wz, fx("quiver_stand", Direction.NORTH, 0));
        c.set(EAST_X + 8, y, wz, fx("string_jig", Direction.NORTH, 0));
        who(EAST_X + 5, y, wz - 1, Direction.SOUTH, ArcherKind.FLETCHER);
        // a ladder on a post to each wing's loft, a hatch in its floor; stores up there
        for (int[] l : new int[][] {{WEST_X + 1, wz, 1}, {EAST_X + WING_W - 2, wz - 2, -1}}) {
            Direction out = l[2] > 0 ? Direction.EAST : Direction.WEST;
            for (int yy = y; yy <= y + 4; yy++) {
                c.set(l[0], yy, l[1], log(Direction.Axis.Y));
                c.set(l[0] + l[2], yy, l[1], Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, out));
            }
            c.set(l[0] + l[2] * 3, y + 5, l[1], fx("straw_bale", Direction.NORTH, 0));
            c.set(l[0] + l[2] * 4, y + 5, l[1], fx("arrow_barrel", Direction.NORTH, 0));
        }
        // the falconer's yard east of the fletcher's, the hunters' frames west of the bowyer's
        for (int i = 0; i < 3; i++) stand(X1 + 3, Z0 + 2 + i * 3, fx("falcon_perch", Direction.WEST, 0));
        for (int i = 0; i < 2; i++) {
            int z = Z0 + 3 + i * 4;
            c.set(X1 + 6, top(X1 + 6, z) + 1, z, fx("mews_cage", Direction.WEST, 0));
            c.set(X1 + 6, top(X1 + 6, z) + 2, z, fx("mews_cage", Direction.WEST, 1));
        }
        who(X1 + 4, top(X1 + 4, Z0 + 4) + 1, Z0 + 4, Direction.WEST, ArcherKind.FALCONER);
        for (int i = 0; i < 3; i++) stand(X0 - 4, Z0 + 1 + i * 3, fx("hide_rack", Direction.EAST, 0));
        stand(X0 - 6, Z0 + 9, fx("straw_bale", Direction.NORTH, 0));
        who(X0 - 2, top(X0 - 2, Z0 + 5) + 1, Z0 + 5, Direction.WEST, ArcherKind.HUNTER);
    }

    // ------------------------------------------------------------------------------------------------ the range

    /**
     * The shooting line: a lean-to of dark timber under green tiles the length of the lanes, open to the north; under it
     * a barrel of arrows and a quiver stand at each lane, benches along its back; before it the cordon of pennoned posts
     * the archers toe.
     */
    private void line() {
        int x0 = LANE0 - 4, x1 = LANE0 + (LANES - 1) * LANE_STEP + 4, y = g; // level ground: the low ground's own
        BlockState trodden = com.mechanical.EarthBlocks.TRODDEN_EARTH.get().defaultBlockState();
        BlockState hi = CapitalBlocks.GREEN_TILES.slab().get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP), lo = CapitalBlocks.GREEN_TILES.slab().get().defaultBlockState();
        for (int x = x0 - 1; x <= x1 + 1; x++)
            for (int z = LINE - 2; z <= LINE + 4; z++) {
                boolean post = (x - x0) % LANE_STEP == 0 && x >= x0 && x <= x1 && (z == LINE - 1 || z == LINE + 3);
                if (x >= x0 && x <= x1 && z >= LINE - 1 && z <= LINE + 3) {
                    for (int yy = top(x, z) + 1; yy <= y; yy++) c.set(x, yy, z, Blocks.DIRT.defaultBlockState()); // a floor level under the roof
                    c.set(x, y, z, trodden);
                    for (int yy = y + 1; yy <= y + 3; yy++) c.set(x, yy, z, post && yy < y + 3 ? log(Direction.Axis.Y) : AIR);
                    if (z == LINE - 1 || z == LINE + 3) c.set(x, y + 3, z, log(Direction.Axis.X));
                    else if ((x - x0) % LANE_STEP == 0) c.set(x, y + 3, z, log(Direction.Axis.Z)); // a tie from post to post
                }
                c.set(x, y + 4, z, z >= LINE + 1 ? hi : lo); // low: the lodge's front shows over it from the range
                c.set(x, y + 5, z, AIR);
            }
        for (int i = 0; i < LANES; i++) {
            int x = LANE0 + i * LANE_STEP;
            c.set(x + 2, y + 1, LINE + 1, fx("arrow_barrel", Direction.NORTH, 0));
            c.set(x - 2, y + 1, LINE + 1, fx("quiver_stand", Direction.NORTH, 0));
            run(x - 1, y + 1, LINE + 2, Direction.EAST, 3, "lodge_bench", Direction.NORTH);
            who(x, y + 1, LINE, Direction.NORTH, i % 3 == 0 ? ArcherKind.RECRUIT : i % 3 == 1 ? ArcherKind.LONGBOW : ArcherKind.CROSSBOW);
            if (i % 3 == 2) c.set(x + 1, y + 1, LINE - 1, fx("pavise", Direction.NORTH, 0));
        }
        who(LANE0 + LANE_STEP * 2 + 4, y + 1, LINE + 1, Direction.NORTH, ArcherKind.INSTRUCTOR);
        for (int i = -1; i < LANES; i++) { // the cordon: posts roped together between the lanes, each lane's own way through left open
            int a = i < 0 ? x0 : LANE0 + i * LANE_STEP + 2, b = i == LANES - 1 ? x1 : LANE0 + (i + 1) * LANE_STEP - 2;
            if (i < 0) b = LANE0 - 2;
            for (int x = a; x <= b; x++) clear(x, LINE - 2);
            if (b >= a) run(a, y + 1, LINE - 2, Direction.EAST, b - a + 1, "line_post", Direction.NORTH);
        }
    }

    /**
     * The lanes: each runs north from the line to the foot of the bank, its target there before a wall of straw bales and
     * a low butt; pennoned posts every ten blocks down both edges, whatever grew in the lane cut.
     */
    private void lanes() {
        // the range master's trail from the line up the bank to the tower, between the two middle lanes
        for (int z = TOWER_Z + 3; z < LINE - 2; z++)
            for (int x = TOWER_X; x <= TOWER_X + 1; x++) {
                if (x > TOWER_X && CapitalCastle.noise(x, z, 3, 84) > 0.7) continue; // two wide, ragged on one side
                c.set(x, top(x, z), z, (CapitalCastle.noise(x, z, 2, 83) > 0.5 ? com.mechanical.EarthBlocks.TRODDEN_EARTH.get() : Blocks.COARSE_DIRT).defaultBlockState());
                clear(x, z);
            }
        for (int i = 0; i < LANES; i++) {
            int x = LANE0 + i * LANE_STEP, tz = LINE - 12;
            while (tz > -36 && CapitalPlan.PLAN.level(x, tz - 4) == 0 && !CapitalRelief.RELIEF_MAP.onBank(x, tz - 4)) tz--; // up to four short of the bank
            for (int z = tz - 2; z < LINE - 2; z++) for (int dx = -2; dx <= 2; dx++) clear(x + dx, z);
            for (int z = tz + 1; z < LINE - 2; z++) // the lane worn bare down its middle where the keepers walk to the targets
                if (CapitalCastle.noise(x, z, 3, 82 + i) > 0.35 && top(x, z) <= g + 1) c.set(x, top(x, z), z, (CapitalCastle.noise(x, z, 2, 83) > 0.5 ? com.mechanical.EarthBlocks.TRODDEN_EARTH.get() : Blocks.COARSE_DIRT).defaultBlockState());
            for (int k = 0; k < 2; k++) c.set(x, top(x, tz) + 1 + k, tz, fx("target", Direction.SOUTH, k + (i % 2) * 2)); // every other with arrows in it
            run(x - 1, top(x, tz - 2) + 1, tz - 2, Direction.EAST, 3, "clout_butt", Direction.SOUTH);
            for (int dx = -2; dx <= 2; dx += 4) {
                stand(x + dx, tz - 1, fx("straw_bale", Direction.NORTH, 0));
                if ((i + dx) % 2 == 0) c.set(x + dx, top(x + dx, tz - 1) + 2, tz - 1, fx("straw_bale", Direction.EAST, 0));
            }
            for (int z = LINE - 12; z > tz + 3; z -= 10)
                for (int dx = -3; dx <= 3; dx += 6) if (top(x + dx, z) == g) stand(x + dx, z, fx("line_post", Direction.NORTH, 0));
            if (i % 2 == 1) who(x + 2, top(x + 2, tz + 2) + 1, tz + 2, Direction.SOUTH, ArcherKind.KEEPER);
        }
    }

    /**
     * The watch tower on the bank over the range: four legs of timber braced to a platform ten up, a rail round it, a
     * roof of green tiles on four posts, the ladder up its middle; the range master sees every lane from it.
     */
    private void tower() {
        int x = TOWER_X, z = TOWER_Z, y = top(x, z), deck = y + 9;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) clear(x + dx, z + dz);
        for (int sx = -2; sx <= 2; sx += 4)
            for (int sz = -2; sz <= 2; sz += 4) {
                for (int yy = Math.min(y, top(x + sx, z + sz)); yy < deck; yy++) c.set(x + sx, yy + 1, z + sz, log(Direction.Axis.Y));
                for (int yy = deck + 1; yy <= deck + 3; yy++) c.set(x + sx, yy, z + sz, Blocks.DARK_OAK_FENCE.defaultBlockState());
            }
        for (int k = -1; k <= 1; k++) // ties half way up and under the deck
            for (int yy : new int[] {y + 5, deck - 1}) {
                c.set(x + k, yy, z - 2, log(Direction.Axis.X));
                c.set(x + k, yy, z + 2, log(Direction.Axis.X));
                c.set(x - 2, yy, z + k, log(Direction.Axis.Z));
                c.set(x + 2, yy, z + k, log(Direction.Axis.Z));
            }
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                boolean edge = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                if (dx == 0 && dz == 1) continue; // the ladder's hatch
                c.set(x + dx, deck, z + dz, edge ? Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP) : Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
        for (int yy = y + 1; yy <= deck; yy++) { // the mast the ladder climbs
            c.set(x, yy, z, log(Direction.Axis.Y));
            c.set(x, yy, z + 1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
        }
        for (int k = -1; k <= 1; k++) { // the rail between the corner posts
            c.set(x + k, deck + 1, z - 2, fx2("rail", Direction.NORTH, k == -1 ? 1 : k == 0 ? 2 : 3));
            c.set(x + k, deck + 1, z + 2, fx2("rail", Direction.SOUTH, k == -1 ? 3 : k == 0 ? 2 : 1));
            c.set(x - 2, deck + 1, z + k, fx2("rail", Direction.WEST, k == -1 ? 3 : k == 0 ? 2 : 1));
            c.set(x + 2, deck + 1, z + k, fx2("rail", Direction.EAST, k == -1 ? 1 : k == 0 ? 2 : 3));
        }
        BlockState tile = CapitalBlocks.GREEN_TILES.slab().get().defaultBlockState();
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                int r = Math.max(Math.abs(dx), Math.abs(dz));
                c.set(x + dx, deck + 4 + (3 - r) / 2, z + dz, r % 2 == 1 ? tile : tile.setValue(SlabBlock.TYPE, SlabType.TOP));
            }
        c.set(x, deck + 6, z, CapitalBlocks.GREEN_TILES.full().get().defaultBlockState());
        c.set(x + 1, deck + 1, z - 1, fx("arrow_barrel", Direction.NORTH, 0));
        who(x - 1, deck + 1, z + 1, Direction.SOUTH, ArcherKind.INSTRUCTOR);
    }

    /** A piece of the castle's own yard set. */
    private static BlockState fx2(String name, Direction f, int part) {
        return CapitalFurniture.of(name, f, part);
    }
}
