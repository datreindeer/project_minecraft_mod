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
        LAMP(1, 1), CART(3, 2), WAGON(4, 3), BARRELS(3, 1), FIREWOOD(5, 2), BENCH(4, 1), STALL(4, 3), PUMP(1, 1), TROUGH(4, 1), NOTICE(1, 1), PLANTERS(3, 1), HANDCART(2, 1);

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

    /** Whether the street at plan (x, z) runs along the Cathedral's ground: nothing is set out against its side. */
    private static boolean cathedral(int x, int z) {
        return CapitalCathedral.plot(x + 1, z) || CapitalCathedral.plot(x - 1, z) || CapitalCathedral.plot(x, z + 1) || CapitalCathedral.plot(x, z - 1)
                || CapitalTemple.plot(x + 1, z) || CapitalTemple.plot(x - 1, z) || CapitalTemple.plot(x, z + 1) || CapitalTemple.plot(x, z - 1)
                || CapitalLibrary.plot(x + 1, z) || CapitalLibrary.plot(x - 1, z) || CapitalLibrary.plot(x, z + 1) || CapitalLibrary.plot(x, z - 1)
                || CapitalMarket.plot(x + 1, z) || CapitalMarket.plot(x - 1, z) || CapitalMarket.plot(x, z + 1) || CapitalMarket.plot(x, z - 1)
                || CapitalCrafts.plot(x + 1, z) || CapitalCrafts.plot(x - 1, z) || CapitalCrafts.plot(x, z + 1) || CapitalCrafts.plot(x, z - 1)
                || CapitalEastMarket.plot(x + 1, z) || CapitalEastMarket.plot(x - 1, z) || CapitalEastMarket.plot(x, z + 1) || CapitalEastMarket.plot(x, z - 1)
                || CapitalInns.plot(x + 1, z) || CapitalInns.plot(x - 1, z) || CapitalInns.plot(x, z + 1) || CapitalInns.plot(x, z - 1)
                || CapitalBarracks.plot(x + 1, z) || CapitalBarracks.plot(x - 1, z) || CapitalBarracks.plot(x, z + 1) || CapitalBarracks.plot(x, z - 1)
                || CapitalPrison.plot(x + 1, z) || CapitalPrison.plot(x - 1, z) || CapitalPrison.plot(x, z + 1) || CapitalPrison.plot(x, z - 1)
                || CapitalStables.plot(x + 1, z) || CapitalStables.plot(x - 1, z) || CapitalStables.plot(x, z + 1) || CapitalStables.plot(x, z - 1)
                || CapitalNobles.plot(x + 1, z) || CapitalNobles.plot(x - 1, z) || CapitalNobles.plot(x, z + 1) || CapitalNobles.plot(x, z - 1)
                || CapitalSlum.plot(x + 1, z) || CapitalSlum.plot(x - 1, z) || CapitalSlum.plot(x, z + 1) || CapitalSlum.plot(x, z - 1)
                || CapitalForecourt.plot(x + 1, z) || CapitalForecourt.plot(x - 1, z) || CapitalForecourt.plot(x, z + 1) || CapitalForecourt.plot(x, z - 1)
                || CapitalBank.plot(x + 1, z) || CapitalBank.plot(x - 1, z) || CapitalBank.plot(x, z + 1) || CapitalBank.plot(x, z - 1)
                || CapitalOrders.plot(x + 1, z) || CapitalOrders.plot(x - 1, z) || CapitalOrders.plot(x, z + 1) || CapitalOrders.plot(x, z - 1)
                || CapitalArena.plot(x + 1, z) || CapitalArena.plot(x - 1, z) || CapitalArena.plot(x, z + 1) || CapitalArena.plot(x, z - 1); // nor against the Temple's wall
    }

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
                if (kind != STREET && kind != MAIN && kind != SQUARE || kind == SQUARE && "magic".equals(PLAN.districtName(x, z)) || CapitalMeleeGuild.plot(x, z) || CapitalArena.plot(x, z) || cathedral(x, z) || CapitalSquare.ground(x, z)) continue; // no market on the Magic Guild's hill or in the Melee Guild's yard; the Great Square sets out its own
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
        if (kind == SQUARE) return q < 40 ? Type.STALL : q < 50 ? Type.CART : q < 60 ? Type.BARRELS : q < 70 ? Type.BENCH : q < 80 ? Type.LAMP : q < 86 ? Type.PUMP : q < 92 ? Type.NOTICE : Type.PLANTERS;
        if (kind == MAIN) return q < 28 ? Type.LAMP : q < 42 ? Type.WAGON : q < 54 ? Type.CART : q < 66 ? Type.BARRELS : q < 76 ? Type.BENCH : q < 84 ? Type.TROUGH : q < 90 ? Type.PLANTERS : q < 95 ? Type.NOTICE : Type.HANDCART;
        return q < 28 ? Type.LAMP : q < 40 ? Type.CART : q < 54 ? Type.BARRELS : q < 68 ? Type.FIREWOOD : q < 77 ? Type.BENCH : q < 82 ? Type.WAGON : q < 88 ? Type.HANDCART : q < 93 ? Type.PLANTERS : q < 97 ? Type.TROUGH : Type.PUMP;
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
                case LAMP -> { // the city's own lamp: a stone foot, an iron shaft, the lantern on top (two on a cross arm now and then)
                    at(0, 0, 0, fx("lamp_post", 0));
                    at(0, 0, 1, fx("lamp_post", 1));
                    at(0, 0, 2, fx("lamp_post", 1));
                    at(0, 0, 3, fx("lamp_post", r.nextInt(6) == 0 ? 3 : 2));
                }
                case PUMP -> at(0, 0, 0, fx("pump", 0));
                case NOTICE -> {
                    boolean sign = r.nextBoolean();
                    at(0, 0, 0, fx(sign ? "signpost" : "notice_board", 0));
                    at(0, 0, 1, fx(sign ? "signpost" : "notice_board", 1));
                }
                case TROUGH -> { // a horse trough, a rail to tie up at beside it
                    run(0, 2, 0, "trough");
                    run(2, 2, 0, "hitching_post");
                }
                case PLANTERS -> {
                    for (int k = 0; k <= 2; k++) if (k != 1 || r.nextBoolean()) at(k, 0, 0, fx("planter", r.nextInt(4)));
                }
                case HANDCART -> {
                    if (r.nextInt(3) == 0) at(0, 0, 0, fx("handcart", 0));
                    else {
                        at(0, 0, 0, fx("handcart", r.nextBoolean() ? 2 : 3)); // its bed towards -k... the frame's east is -k
                        at(1, 0, 0, fx("handcart", 1));
                    }
                }
                case CART, WAGON -> { // the vehicle itself (spawned by shape): only the chocks under its wheels here
                }
                case BARRELS -> { // goods set out by a door: barrels, crates, sacks
                    String[] goods = {"barrels", "crates", "sacks", "barrels", "crates"};
                    for (int k = -1; k <= 2; k++) {
                        if (k == -1 && r.nextBoolean()) continue;
                        String g = goods[r.nextInt(goods.length)];
                        at(k, 0, 0, fx(g, r.nextInt(g.equals("sacks") ? 3 : 4)));
                    }
                }
                case FIREWOOD -> { // a woodshed: split firewood under a lean-to, rough logs piled beside, a chopping block
                    run(0, 3, 0, "woodpile");
                    BlockState rough = s(com.mechanical.Mechanical.ROUGH_LOG_PILE.get()).setValue(com.mechanical.RoughLogPileBlock.AXIS, a.getAxis());
                    at(-2, 0, 0, rough.setValue(com.mechanical.RoughLogPileBlock.LOGS, 4));
                    at(-2, 1, 0, rough.setValue(com.mechanical.RoughLogPileBlock.LOGS, 2 + r.nextInt(3)));
                    at(-2, 0, 1, rough.setValue(com.mechanical.RoughLogPileBlock.LOGS, 1 + r.nextInt(2)));
                    at(4, 1, 0, s(Blocks.STRIPPED_OAK_LOG)); // the chopping block
                    at(4, 0, 0, s(pileOf("birch")).setValue(com.mechanical.FirewoodPileBlock.AXIS, a.getAxis()).setValue(com.mechanical.FirewoodPileBlock.LAYERS, 1 + r.nextInt(3)));
                }
                case BENCH -> { // a bench against the wall, a tub of flowers beside it
                    run(0, 2, 0, "bench");
                    at(3, 0, 0, fx("planter", r.nextInt(4)));
                }
                case STALL -> { // goods against the wall, the counter with its wares before them under a striped awning
                    String[] goods = {"barrels", "crates", "sacks"};
                    for (int k = 0; k <= 3; k++) {
                        at(k, 1, 0, fx("stall_counter", r.nextInt(4)));
                        String g = goods[r.nextInt(goods.length)];
                        if (r.nextInt(3) > 0) at(k, 0, 0, fx(g, r.nextInt(g.equals("sacks") ? 3 : 4)));
                    }
                    run(0, 4, 1, 1, "stall_awning");
                }
            }
        }

        /** A piece of the street set, its front to the street. */
        BlockState fx(String name, int part) {
            return CapitalFurniture.of("street_" + name, p.in(), part);
        }

        /** A jointed piece n long from k along the edge, at the wall. */
        void run(int k, int n, int h, String name) {
            run(k, n, 0, h, name);
        }

        void run(int k, int n, int d, int h, String name) { // facing the street, the piece's own east is -k: the first cell is its east end
            for (int i = 0; i < n; i++) at(k + i, d, h, fx(name, n == 1 ? 0 : i == 0 ? 3 : i == n - 1 ? 1 : 2));
        }

        private static Block pileOf(String wood) {
            return com.mechanical.Mechanical.FIREWOOD_PILES.get(wood).get();
        }
    }
}
