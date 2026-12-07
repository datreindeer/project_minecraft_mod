package com.mechanical.capital;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * What stands in the Capital's streets (docs/capital-plan.md): along the edges of streets, main streets and squares, back
 * to the houses, hand carts and hay wagons, stacks of barrels, firewood, benches and lamp posts; market stalls under
 * striped awnings on the squares. Each thing is found once from the plan alone (the same in every world and chunk order),
 * where its footprint is level paving clear of doors, ways, bridges, quays and the parade, with at least three blocks of
 * street left in front of it; each chunk writes its share.
 */
final class CapitalStreetLife {
    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int GROUND = PLAN.kinds.indexOf("ground"), GREEN = PLAN.kinds.indexOf("green"), BUILDING = PLAN.kinds.indexOf("building"),
            STREET = PLAN.kinds.indexOf("street"), MAIN = PLAN.kinds.indexOf("main_street"), SQUARE = PLAN.kinds.indexOf("square");

    enum Type {
        LAMP(1, 1), CART(3, 2), WAGON(4, 3), BARRELS(3, 1), FIREWOOD(5, 2), BENCH(4, 1), STALL(4, 3);

        /** Footprint along the edge (k up to len, from -2 for shafts, arms and the woodshed's logs) and in from it. */
        final int len, depth;

        Type(int len, int depth) {
            this.len = len;
            this.depth = depth;
        }
    }

    /** A thing: its edge cell (plan x, z), the house side (wall) it stands with its back to, type, seed. */
    record Prop(int x, int z, Direction wall, Type type, long seed) {
        Direction in() {
            return wall.getOpposite();
        }

        /** Along the edge: clockwise of the wall. */
        Direction along() {
            return wall.getClockWise();
        }
    }

    static final CapitalStreetLife LIFE = new CapitalStreetLife();

    final List<Prop> props = new ArrayList<>();
    private final Map<Long, List<Prop>> index = new HashMap<>();

    private CapitalStreetLife() {
        Set<Long> doors = new HashSet<>(), taken = new HashSet<>();
        for (CapitalHouses.House h : CapitalHouses.HOUSES.houses) {
            int[] d = CapitalHouses.doorStep(h);
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) doors.add(key(d[0] + dx, d[1] + dz));
        }
        for (int z = PLAN.z0; z < PLAN.z0 + PLAN.height; z++)
            for (int x = PLAN.x0; x < PLAN.x0 + PLAN.width; x++) {
                int kind = PLAN.kind(x, z);
                if (kind != STREET && kind != MAIN && kind != SQUARE || kind == SQUARE && "magic".equals(PLAN.districtName(x, z))) continue; // no market on the Magic Guild's hill
                Direction wall = null;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int k = PLAN.kind(x + d.getStepX(), z + d.getStepZ());
                    if (k == BUILDING || k == GROUND || k == GREEN) {
                        if (wall != null) { wall = null; break; } // a corner: nothing
                        wall = d;
                    }
                }
                if (wall == null) continue;
                long h = mix(x * 73856093L ^ z * 19349663L);
                if (Math.floorMod(h, 3) != 0) continue;
                Type t = pick(kind, h >>> 8);
                Prop p = new Prop(x, z, wall, t, h);
                if (!fits(p, kind, doors, taken)) continue;
                props.add(p);
                for (int k = -2; k <= t.len + 1; k++)
                    for (int d = -1; d <= t.depth + 1; d++) {
                        int[] c = cell(p, k, d);
                        taken.add(key(c[0], c[1]));
                    }
            }
        for (Prop p : props) {
            Set<Long> chunks = new HashSet<>();
            for (int k = -2; k <= p.type.len; k++)
                for (int d = 0; d <= p.type.depth + 1; d++) {
                    int[] c = cell(p, k, d);
                    chunks.add((long) (c[0] >> 4) << 32 ^ ((c[1] >> 4) & 0xffffffffL));
                }
            for (long ck : chunks) index.computeIfAbsent(ck, q -> new ArrayList<>()).add(p);
        }
    }

    private static long mix(long h) {
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        return h ^ h >>> 33;
    }

    private static long key(int x, int z) {
        return (long) x << 32 ^ (z & 0xffffffffL);
    }

    /** What to put at an edge: stalls and carts on squares, wagons on main streets, the rest in the streets. */
    private static Type pick(int kind, long h) {
        int q = (int) Math.floorMod(h, 100);
        if (kind == SQUARE) return q < 45 ? Type.STALL : q < 60 ? Type.CART : q < 72 ? Type.BARRELS : q < 85 ? Type.BENCH : Type.LAMP;
        if (kind == MAIN) return q < 30 ? Type.LAMP : q < 50 ? Type.WAGON : q < 68 ? Type.CART : q < 82 ? Type.BARRELS : Type.BENCH;
        return q < 32 ? Type.LAMP : q < 50 ? Type.CART : q < 66 ? Type.BARRELS : q < 82 ? Type.FIREWOOD : q < 92 ? Type.BENCH : Type.WAGON;
    }

    /** Plan cell k along the edge and d in from it. */
    static int[] cell(Prop p, int k, int d) {
        Direction a = p.along(), i = p.in();
        return new int[] {p.x + a.getStepX() * k + i.getStepX() * d, p.z + a.getStepZ() * k + i.getStepZ() * d};
    }

    static int lift(int x, int z) {
        return CapitalHouses.HOUSES.lane(x, z) || CapitalHouses.HOUSES.harbourQuay(x, z) ? 0 : CapitalRelief.RELIEF_MAP.lift(x, z);
    }

    /** Whether p's footprint (with a block's margin along) is level paving of the edge's kind, free, with street in front. */
    private static boolean fits(Prop p, int kind, Set<Long> doors, Set<Long> taken) {
        int lv = PLAN.level(p.x, p.z), lf = lift(p.x, p.z);
        Type t = p.type;
        for (int k = -2; k <= t.len; k++)
            for (int d = 0; d <= t.depth + 3; d++) {
                int[] c = cell(p, k, d);
                int ck = PLAN.kind(c[0], c[1]);
                boolean foot = d < t.depth;
                if (foot ? ck != kind : ck != STREET && ck != MAIN && ck != SQUARE) return false;
                if (PLAN.level(c[0], c[1]) != lv || lift(c[0], c[1]) != lf) return false;
                if (CapitalCastle.in(c[0], c[1]) || CapitalParade.in(c[0], c[1]) || CapitalWays.WAYS.at(c[0], c[1]) != null || CapitalHouses.HOUSES.harbourQuay(c[0], c[1])) return false;
                if (foot && (doors.contains(key(c[0], c[1])) || taken.contains(key(c[0], c[1])))) return false;
                if (d == 0) { // along the house side all the way
                    int wk = PLAN.kind(c[0] + p.wall.getStepX(), c[1] + p.wall.getStepZ());
                    if (wk != BUILDING && wk != GROUND && wk != GREEN) return false;
                }
            }
        return true;
    }

    /** Per thing, whether the houses leave its footprint clear to four over the paving (found once, by any chunk). */
    private final Map<Prop, Boolean> room = new java.util.concurrent.ConcurrentHashMap<>();

    /** Whether p is built: the houses leave it room. */
    boolean placed(Prop p) {
        return room.computeIfAbsent(p, CapitalStreetLife::roomy);
    }

    private static boolean roomy(Prop p) {
        int y0 = PLAN.level(p.x, p.z) + lift(p.x, p.z) + 1;
        for (int k = -2; k <= p.type.len; k++)
            for (int d = 0; d <= p.type.depth; d++) {
                int[] c = cell(p, k, d);
                if (!CapitalHouses.HOUSES.empty(c[0], c[1], y0, y0 + 4)) return false;
            }
        return true;
    }

    private interface Put {
        void at(int[] c, int y, BlockState s);
    }

    void shape(WorldGenLevel level, ChunkPos c, BlockPos centre, int base) {
        int px0 = c.getMinBlockX() - centre.getX(), pz0 = c.getMinBlockZ() - centre.getZ();
        Set<Prop> here = new java.util.LinkedHashSet<>(); // the chunk's 16 by 16 straddles up to four plan cells of the index
        for (int cx = px0 >> 4; cx <= (px0 + 15) >> 4; cx++)
            for (int cz = pz0 >> 4; cz <= (pz0 + 15) >> 4; cz++) here.addAll(index.getOrDefault((long) cx << 32 ^ (cz & 0xffffffffL), List.of()));
        Put put = (q, y, s) -> {
            if (q[0] < px0 || q[0] > px0 + 15 || q[1] < pz0 || q[1] > pz0 + 15) return;
            level.setBlock(new BlockPos(centre.getX() + q[0], y, centre.getZ() + q[1]), s, Block.UPDATE_CLIENTS);
        };
        for (Prop p : here) {
            if (!placed(p)) continue;
            int y = base + PLAN.level(p.x, p.z) + lift(p.x, p.z) + 1; // the first block over the paving
            new Writer(p, put, y).write();
            if (p.type == Type.CART || p.type == Type.WAGON) { // the vehicle once, by the chunk its middle stands in (the entity is kept there)
                double[] m = middle(p);
                int mx = (int) Math.floor(m[0]), mz = (int) Math.floor(m[1]);
                if (mx >= px0 && mx <= px0 + 15 && mz >= pz0 && mz <= pz0 + 15) vehicle(level, p, centre, y);
            }
        }
    }

    private static final String[][] LOADS = {
            {"minecraft:hay_block", "minecraft:hay_block", "minecraft:barrel", "minecraft:hay_block", "minecraft:wheat", "minecraft:hay_block"},
            {"minecraft:barrel", "minecraft:barrel", "minecraft:oak_log", "minecraft:barrel", "minecraft:spruce_log", "minecraft:barrel"},
            {"minecraft:pumpkin", "minecraft:melon", "minecraft:hay_block", "minecraft:pumpkin", "minecraft:carrot", "minecraft:barrel"},
            {"minecraft:oak_log", "minecraft:spruce_log", "minecraft:oak_log", "minecraft:birch_log", "minecraft:spruce_log", "minecraft:oak_log"}};
    private static final String[] CANOPIES = {"", "", "woodsman", "foraging", "herbs", "hunting"};

    /**
     * A real Cart or Wagon of the mod standing in the street, along it, shafts or pole forward (towards -k), laden, now and
     * then under a tilt; fixed: no one can hitch it, load it, open it or take it away.
     */
    private static void vehicle(WorldGenLevel level, Prop p, BlockPos centre, int y) {
        boolean wagon = p.type == Type.WAGON;
        Direction a = p.along();
        double[] m = middle(p);
        double x = centre.getX() + m[0], z = centre.getZ() + m[1];
        var type = wagon ? com.mechanical.Carting.WAGON.get() : com.mechanical.Carting.CART.get();
        com.mechanical.TravoisEntity v = type.create(level.getLevel(), net.minecraft.world.entity.EntitySpawnReason.STRUCTURE);
        if (v == null) return;
        java.util.Random r = new java.util.Random(p.seed ^ 0x5EEDL);
        v.snapTo(x, y, z, a.getOpposite().toYRot(), 0);
        String[] load = LOADS[r.nextInt(LOADS.length)];
        java.util.List<String> cargo = new java.util.ArrayList<>(java.util.Arrays.asList(load)); // six cells on the cart's bed, eight on the wagon's, a second layer on some
        if (wagon) cargo.addAll(java.util.Arrays.asList(load).subList(0, 4));
        v.setCargo(cargo);
        String canopy = CANOPIES[r.nextInt(CANOPIES.length)];
        if (wagon && !canopy.isEmpty()) v.setCanopy(canopy);
        v.fix();
        level.addFreshEntity(v);
    }

    /** A vehicle's middle in plan blocks (x, z): its footprint's (cells k 0..2 by d 0..1 for the wagon, k 0..1 by d 0 for the cart). */
    private static double[] middle(Prop p) {
        boolean wagon = p.type == Type.WAGON;
        double k = wagon ? 1.5 : 1.0, d = wagon ? 1.0 : 0.5;
        Direction a = p.along(), in = p.in();
        return new double[] {p.x + 0.5 + a.getStepX() * (k - 0.5) + in.getStepX() * (d - 0.5), p.z + 0.5 + a.getStepZ() * (k - 0.5) + in.getStepZ() * (d - 0.5)};
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    /** Writes one thing, in its frame: k along the edge, d in from it, h up from the paving. */
    private record Writer(Prop p, Put put, int y) {
        void at(int k, int d, int h, BlockState s) {
            put.at(cell(p, k, d), y + h, s);
        }

        BlockState facing(Block b, Direction f) {
            return s(b).setValue(BlockStateProperties.HORIZONTAL_FACING, f);
        }

        /** An open trapdoor standing as a board on side `side` of its block. */
        BlockState board(Block b, Direction side) {
            return facing(b, side.getOpposite()).setValue(BlockStateProperties.OPEN, true);
        }

        BlockState bed() {
            return s(Blocks.SPRUCE_TRAPDOOR).setValue(BlockStateProperties.HALF, Half.TOP);
        }

        void write() {
            java.util.Random r = new java.util.Random(p.seed);
            Direction a = p.along(), in = p.in(), wall = p.wall;
            switch (p.type) {
                case LAMP -> { // a stone foot, a post four high, an arm out over the street, a lantern on a chain under it
                    at(0, 0, 0, s(Blocks.STONE_BRICK_WALL));
                    for (int h = 1; h <= 4; h++) at(0, 0, h, s(Blocks.DARK_OAK_FENCE));
                    at(0, 0, 5, s(Blocks.DARK_OAK_SLAB));
                    at(0, 1, 5, s(Blocks.DARK_OAK_SLAB).setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
                    at(0, 1, 4, s(Blocks.IRON_CHAIN));
                    at(0, 1, 3, s(Blocks.LANTERN).setValue(BlockStateProperties.HANGING, true));
                    at(0, 0, 4, board(Blocks.DARK_OAK_TRAPDOOR, in).setValue(BlockStateProperties.HALF, Half.TOP)); // the arm's brace
                }
                case CART, WAGON -> { // the vehicle itself (spawned by shape): only the chocks under its wheels here
                }
                case BARRELS -> { // goods set out by a door: barrels upright and lying, a sack of meal, a pot, a lantern on top
                    at(0, 0, 0, s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.UP));
                    at(0, 0, 1, r.nextBoolean() ? s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.UP) : s(Blocks.LANTERN));
                    if (r.nextBoolean()) at(0, 0, 2, s(Blocks.LANTERN));
                    at(1, 0, 0, s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, a));
                    at(1, 0, 1, s(Blocks.SPRUCE_SLAB));
                    Block[] small = {Blocks.DECORATED_POT, Blocks.DECORATED_POT, Blocks.HAY_BLOCK, Blocks.FLOWER_POT};
                    at(2, 0, 0, s(small[r.nextInt(small.length)]));
                    if (r.nextBoolean()) at(-1, 0, 0, s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, a.getOpposite()));
                }
                case FIREWOOD -> { // a woodshed: split firewood under a lean-to on two posts, rough logs piled beside, a chopping block
                    String[] woods = {"oak", "spruce", "birch", "oak"};
                    for (int k = 0; k <= 2; k++) {
                        Block pile = com.mechanical.Mechanical.FIREWOOD_PILES.get(woods[r.nextInt(woods.length)]).get();
                        Direction.Axis ax = in.getAxis();
                        at(k, 0, 0, s(pile).setValue(com.mechanical.FirewoodPileBlock.AXIS, ax).setValue(com.mechanical.FirewoodPileBlock.LAYERS, 8));
                        at(k, 0, 1, s(pile).setValue(com.mechanical.FirewoodPileBlock.AXIS, ax).setValue(com.mechanical.FirewoodPileBlock.LAYERS, 8));
                        at(k, 0, 2, s(pile).setValue(com.mechanical.FirewoodPileBlock.AXIS, ax).setValue(com.mechanical.FirewoodPileBlock.LAYERS, 3 + r.nextInt(5)));
                    }
                    for (int k : new int[] {-1, 3}) for (int h = 0; h <= 2; h++) at(k, 1, h, s(Blocks.SPRUCE_FENCE));
                    for (int k = -1; k <= 3; k++) {
                        at(k, 0, 3, facing(Blocks.SPRUCE_STAIRS, wall));
                        at(k, 1, 3, s(Blocks.SPRUCE_SLAB));
                    }
                    for (int k : new int[] {-1, 3}) at(k, 0, 1, s(Blocks.SPRUCE_LOG)); // the back posts, bedded in the wall's foot
                    for (int k : new int[] {-1, 3}) { at(k, 0, 0, s(Blocks.SPRUCE_LOG)); at(k, 0, 2, s(Blocks.SPRUCE_LOG)); }
                    BlockState rough = s(com.mechanical.Mechanical.ROUGH_LOG_PILE.get()).setValue(com.mechanical.RoughLogPileBlock.AXIS, a.getAxis());
                    at(-2, 0, 0, rough.setValue(com.mechanical.RoughLogPileBlock.LOGS, 4));
                    at(-2, 1, 0, rough.setValue(com.mechanical.RoughLogPileBlock.LOGS, 2 + r.nextInt(3)));
                    at(-2, 0, 1, rough.setValue(com.mechanical.RoughLogPileBlock.LOGS, 1 + r.nextInt(2)));
                    at(4, 1, 0, s(Blocks.STRIPPED_OAK_LOG)); // the chopping block
                    at(4, 0, 0, s(pileOf("birch")).setValue(com.mechanical.FirewoodPileBlock.AXIS, a.getAxis()).setValue(com.mechanical.FirewoodPileBlock.LAYERS, 1 + r.nextInt(3)));
                }
                case BENCH -> { // a bench against the wall, arms at its ends, a tub of flowers beside it
                    for (int k = 0; k <= 1; k++) at(k, 0, 0, facing(Blocks.SPRUCE_STAIRS, wall));
                    at(-1, 0, 0, board(Blocks.SPRUCE_TRAPDOOR, a));
                    at(2, 0, 0, board(Blocks.SPRUCE_TRAPDOOR, a.getOpposite()));
                    Block[] flowers = {Blocks.POTTED_RED_TULIP, Blocks.POTTED_ALLIUM, Blocks.POTTED_FERN, Blocks.POTTED_AZURE_BLUET, Blocks.POTTED_CORNFLOWER};
                    at(3, 0, 0, s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.UP));
                    at(3, 0, 1, s(flowers[r.nextInt(flowers.length)]));
                }
                case STALL -> { // corner posts, a counter in front with wares on it, goods behind, a striped awning stepping down to a valance
                    DyeColor[][] stripes = {{DyeColor.RED, DyeColor.WHITE}, {DyeColor.BLUE, DyeColor.WHITE}, {DyeColor.GREEN, DyeColor.YELLOW},
                            {DyeColor.ORANGE, DyeColor.WHITE}, {DyeColor.PURPLE, DyeColor.LIGHT_GRAY}};
                    DyeColor[] st = stripes[r.nextInt(stripes.length)];
                    for (int k : new int[] {0, 3}) {
                        for (int h = 0; h <= 2; h++) at(k, 0, h, s(Blocks.SPRUCE_FENCE));
                        for (int h = 0; h <= 1; h++) at(k, 2, h, s(Blocks.SPRUCE_FENCE));
                    }
                    Block[] wares = {Blocks.POTTED_RED_TULIP, Blocks.CANDLE, Blocks.FLOWER_POT, Blocks.LANTERN, Blocks.POTTED_FERN, Blocks.CAKE};
                    for (int k = 1; k <= 2; k++) {
                        at(k, 2, 0, s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.UP));
                        at(k, 2, 1, s(wares[r.nextInt(wares.length)]));
                    }
                    Block[] goods = {com.mechanical.village.StorageBarrel.BLOCK.get(), Blocks.HAY_BLOCK, Blocks.PUMPKIN, Blocks.MELON, Blocks.CHEST, Blocks.DECORATED_POT};
                    for (int k = 1; k <= 2; k++) {
                        Block g = goods[r.nextInt(goods.length)];
                        at(k, 0, 0, g == com.mechanical.village.StorageBarrel.BLOCK.get() ? s(g).setValue(BlockStateProperties.FACING, Direction.UP) : g == Blocks.CHEST ? facing(g, in) : s(g));
                    }
                    at(1, 1, 2, s(Blocks.IRON_CHAIN));
                    at(1, 1, 1, s(Blocks.LANTERN).setValue(BlockStateProperties.HANGING, true));
                    for (int k = 0; k <= 3; k++) {
                        BlockState wool = s(Blocks.WOOL.pick(k % 2 == 0 ? st[0] : st[1]));
                        at(k, 0, 3, wool);
                        at(k, 1, 3, wool);
                        at(k, 2, 2, wool);
                        at(k, 3, 2, board(Blocks.SPRUCE_TRAPDOOR, wall)); // the valance hanging off the awning's front
                    }
                    at(1, 1, 2, s(Blocks.IRON_CHAIN));
                }
            }
        }

        private static Block pileOf(String wood) {
            return com.mechanical.Mechanical.FIREWOOD_PILES.get(wood).get();
        }
    }
}
