package com.mechanical.people;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.Coins;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game tests for tribe roads (RoadBuilding, docs/living-world-plan.md A5-A9):
 * <ul>
 * <li>road_route: the planned route goes round a wall someone built, and laying the road leaves the wall alone;</li>
 * <li>road_steps: a 3-block rise is cut into, so the road climbs 1 block a cell, each step a ground slab (no stone);</li>
 * <li>road_trade: a trade road is earth in the local ground (mottled earth on grass, sand, packed mud and coarse dirt on sand), never stone bricks or cobblestone;</li>
 * <li>road_builders: a tribesperson walks the road and lays it cell by cell over time;</li>
 * <li>road_flat: the route goes the long way round a low ridge on flat ground; every column of the brush is road (no grass
 * left in it, bends included) and nothing grows on it;</li>
 * <li>road_price: free to 500 blocks, 1 Silver per started 50 beyond, double for a trade road, none past 1000; paying
 * takes silver first and changes a Gold Coin;</li>
 * <li>road_crew: with two builders, one clears ahead (grass, flowers, a loose stone, a tree felled and hewn up) and the
 * other lays only cleared cells;</li>
 * <li>road_window: the force-loaded chunks follow a builder who moves far off, and the old ones are let go;</li>
 * <li>road_village_gate: a Tribe Village's gate post (logs on a log foundation, its banner on top, wild leaves touching it,
 * the ground beside it dug 3 lower as a road left it) and the palisade posts by it are no tree to any remover: felling,
 * woodcutters, road crews, tribe roads laid through it, worldgen roads (Trails.fellTree).</li>
 * </ul>
 */
@EventBusSubscriber(modid = MODID)
public final class RoadTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] NAMES = {"road_route", "road_steps", "road_builders", "road_price", "road_window", "road_trade", "road_flat", "road_crew", "road_village_gate"};
    private static final int[] TICKS = {20, 20, 600, 20, 40, 20, 20, 4000, 20};

    static {
        TEST_FUNCTIONS.register("road_route", () -> RoadTest::route);
        TEST_FUNCTIONS.register("road_steps", () -> RoadTest::steps);
        TEST_FUNCTIONS.register("road_builders", () -> RoadTest::builders);
        TEST_FUNCTIONS.register("road_price", () -> RoadTest::price);
        TEST_FUNCTIONS.register("road_window", () -> RoadTest::window);
        TEST_FUNCTIONS.register("road_trade", () -> RoadTest::trade);
        TEST_FUNCTIONS.register("road_flat", () -> RoadTest::flat);
        TEST_FUNCTIONS.register("road_crew", () -> RoadTest::crew);
        TEST_FUNCTIONS.register("road_village_gate", () -> RoadTest::villageGate);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "roads"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (int i = 0; i < NAMES.length; i++) {
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, NAMES[i]));
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, NAMES[i]), new FunctionGameTestInstance(key, com.mechanical.TestArea.of(env, TICKS[i], true)));
        }
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
    }

    private static List<BlockPos> plan(GameTestHelper h, BlockPos from, BlockPos to) {
        BlockPos a = h.absolutePos(new BlockPos(0, 0, 0)), b = h.absolutePos(new BlockPos(16, 0, 16));
        return RoadBuilding.plan(h.getLevel(), h.absolutePos(from), h.absolutePos(to), Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()));
    }

    /** A road of this test's own (unique tribe), its cells from {@code path}. */
    private static RoadBuilding.Road road(GameTestHelper h, List<BlockPos> path, int kind) {
        BlockPos end = path.getLast();
        RoadBuilding.Road r = new RoadBuilding.Road(UUID.randomUUID(), UUID.randomUUID(), path.getFirst(), end, kind, List.of(), 0, true, List.of());
        RoadBuilding.append(r, path);
        return r;
    }

    private static void route(GameTestHelper h) {
        floor(h);
        for (int z = 0; z <= 12; z++)
            for (int y = 1; y <= 2; y++) h.setBlock(new BlockPos(8, y, z), Blocks.OAK_PLANKS.defaultBlockState());
        List<BlockPos> path = plan(h, new BlockPos(2, 0, 4), new BlockPos(14, 0, 4));
        h.assertTrue(path != null && path.getLast().equals(h.absolutePos(new BlockPos(14, 0, 4))), "route reaches the end: " + path);
        BlockPos wall = h.absolutePos(new BlockPos(8, 0, 0));
        for (BlockPos p : path)
            h.assertTrue(p.getX() != wall.getX() || Math.abs(p.getZ() - wall.getZ()) > 12, "route crosses the wall at " + p);
        RoadBuilding.Road r = road(h, path, RoadBuilding.PATH);
        for (int i = 0; i < r.cells.size(); i++) RoadBuilding.buildCell(h.getLevel(), r, i);
        for (int z = 0; z <= 12; z++)
            for (int y = 1; y <= 2; y++) h.assertBlockPresent(Blocks.OAK_PLANKS, new BlockPos(8, y, z));
        h.assertTrue(r.cells.stream().anyMatch(c -> !h.getLevel().getBlockState(BlockPos.of(c)).is(Blocks.GRASS_BLOCK)), "the road was laid"); // grass may show through in places
        h.succeed();
    }

    private static void steps(GameTestHelper h) {
        floor(h);
        for (int x = 8; x <= 16; x++)
            for (int z = 0; z <= 16; z++) {
                h.setBlock(new BlockPos(x, 0, z), Blocks.DIRT.defaultBlockState());
                h.setBlock(new BlockPos(x, 1, z), Blocks.DIRT.defaultBlockState());
                h.setBlock(new BlockPos(x, 2, z), Blocks.DIRT.defaultBlockState());
                h.setBlock(new BlockPos(x, 3, z), Blocks.GRASS_BLOCK.defaultBlockState());
            }
        List<BlockPos> path = plan(h, new BlockPos(2, 0, 8), new BlockPos(14, 0, 8));
        h.assertTrue(path != null && path.size() > 10, "route over the rise: " + path);
        RoadBuilding.Road r = road(h, path, RoadBuilding.PATH);
        ServerLevel level = h.getLevel();
        for (int i = 0; i < r.cells.size(); i++) RoadBuilding.buildCell(level, r, i);
        int steps = 0;
        for (int i = 1; i < r.cells.size(); i++) {
            BlockPos a = r.cell(i - 1), b = r.cell(i);
            int dy = b.getY() - a.getY();
            h.assertTrue(Math.abs(dy) <= 1, "step of " + dy + " between " + a + " and " + b);
            if (dy == 0) continue;
            BlockPos upper = dy > 0 ? b : a;
            BlockState s = level.getBlockState(upper);
            h.assertTrue(s.getBlock() instanceof SlabBlock && RoadBuilding.groundStep(s), "no ground slab on the step at " + upper + ": " + s);
            steps++;
        }
        h.assertTrue(steps >= 3, "a 3-block rise gets 3 slab steps, got " + steps);
        h.assertTrue(r.cell(r.cells.size() - 1).getY() == h.absolutePos(new BlockPos(0, 3, 0)).getY(), "road ends up on the rise");
        h.succeed();
    }

    /** Two trade roads, one over grass and one over sand: earth only, each in its own ground. */
    private static void trade(GameTestHelper h) {
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) h.setBlock(new BlockPos(x, 0, z), (z >= 9 ? Blocks.SAND : Blocks.GRASS_BLOCK).defaultBlockState());
        ServerLevel level = h.getLevel();
        List<RoadBuilding.Road> roads = new java.util.ArrayList<>();
        for (int row : new int[] {4, 13}) {
            RoadBuilding.Road r = road(h, plan(h, new BlockPos(4, 0, row), new BlockPos(12, 0, row)), RoadBuilding.TRADE); // its ground sampled 4 out stays on the floor
            for (int i = 0; i < r.cells.size(); i++) RoadBuilding.buildCell(level, r, i);
            roads.add(r);
        }
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++)
                for (int y = 0; y <= 2; y++) {
                    BlockState s = level.getBlockState(h.absolutePos(new BlockPos(x, y, z)));
                    h.assertTrue(!s.is(Blocks.STONE_BRICKS) && !s.is(Blocks.COBBLESTONE) && !s.is(Blocks.MOSSY_COBBLESTONE) && !s.is(Blocks.STONE_BRICK_SLAB)
                            && !s.is(Blocks.STONE_BRICK_STAIRS) && !s.is(Blocks.MOSSY_COBBLESTONE_STAIRS), "stone in the trade road at " + x + " " + y + " " + z + ": " + s);
                }
        // each road in its own ground: no sand on the grass road, which is mottled earth; on the sand road sand, packed mud
        // and coarse dirt, none of the grassland's rooted dirt or worn grass
        int earth = 0;
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) {
                BlockState s = level.getBlockState(h.absolutePos(new BlockPos(x, 0, z)));
                if (z <= 7) {
                    h.assertTrue(!s.is(Blocks.SAND), "sand on the grass road at " + x + " " + z);
                    if (s.is(Blocks.COARSE_DIRT) || s.is(Blocks.ROOTED_DIRT) || s.is(Blocks.PACKED_MUD)) earth++;
                } else if (z >= 10) {
                    h.assertTrue(!s.is(Blocks.ROOTED_DIRT) && !s.is(com.mechanical.TrampledPaths.WORN_GRASS), "grassland ground on the sand road at " + x + " " + z + ": " + s);
                }
            }
        for (long c : roads.get(1).cells) {
            BlockState s = level.getBlockState(BlockPos.of(c));
            h.assertTrue(s.is(Blocks.SAND) || s.is(com.mechanical.EarthBlocks.PACKED_SAND) || s.is(Blocks.PACKED_MUD) || s.is(Blocks.COARSE_DIRT), "the sand road's middle is " + s);
        }
        h.assertTrue(earth >= 1, "mottled earth on the grass road: " + earth); // grass may cover much of a short stretch
        h.succeed();
    }

    private static void flat(GameTestHelper h) {
        floor(h);
        for (int z = 0; z <= 11; z++) h.setBlock(new BlockPos(8, 1, z), Blocks.DIRT.defaultBlockState());
        for (int x = 2; x <= 14; x += 2)
            for (int z = 5; z <= 15; z += 2) if (x != 8) h.setBlock(new BlockPos(x, 1, z), Blocks.POPPY.defaultBlockState());
        ServerLevel level = h.getLevel();
        List<BlockPos> path = plan(h, new BlockPos(2, 0, 6), new BlockPos(14, 0, 6));
        int ground = h.absolutePos(BlockPos.ZERO).getY();
        h.assertTrue(path != null && path.getLast().equals(h.absolutePos(new BlockPos(14, 0, 6))), "route reaches the end: " + path);
        h.assertTrue(path.stream().allMatch(p -> p.getY() == ground), "the route keeps to flat ground: " + path);
        RoadBuilding.Road r = road(h, path, RoadBuilding.PATH);
        for (int i = 0; i < r.cells.size(); i++) RoadBuilding.buildCell(level, r, i);
        for (long cell : r.cells) {
            BlockPos c = BlockPos.of(cell);
            for (int dx = 0; dx <= 1; dx++)
                for (int dz = 0; dz <= 1; dz++) {
                    BlockPos p = c.offset(dx, 0, dz);
                    BlockState s = level.getBlockState(p);
                    h.assertTrue(!s.is(Blocks.GRASS_BLOCK) && !s.isAir(), "a patch in the road at " + p + ": " + s);
                    h.assertTrue(level.getBlockState(p.above()).isAir(), "something left on the road at " + p + ": " + level.getBlockState(p.above()));
                }
        }
        h.succeed();
    }

    private static void builders(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        // not planned yet: the first section is planned from the camp edge (8 blocks out of a 16-block road) once its ground is loaded
        RoadBuilding.Road r = new RoadBuilding.Road(UUID.randomUUID(), UUID.randomUUID(), h.absolutePos(new BlockPos(0, 0, 8)),
                h.absolutePos(new BlockPos(16, 1, 8)), RoadBuilding.PATH, List.of(), 0, false, List.of());
        Tribesperson builder = h.spawn(People.TRIBESPERSON.get(), new BlockPos(2, 1, 6));
        builder.setup(TribeRole.GATHERER, h.absolutePos(new BlockPos(2, 1, 4)), r.tribe, false);
        r.walkers.add(builder.getUUID());
        RoadBuilding data = RoadBuilding.get(level.getServer());
        data.add(r);
        h.assertTrue(r.built == 0, "nothing laid at once");
        h.succeedWhen(() -> {
            if (!r.done() || r.cells.size() < 7) h.fail("planned " + r.planned + ", laid " + r.built + " of " + r.cells.size() + " cells, builder at " + builder.blockPosition() + ", dark " + level.isDarkOutside());
            long laid = java.util.stream.IntStream.range(0, r.cells.size()).filter(i -> !level.getBlockState(r.cell(i)).is(Blocks.GRASS_BLOCK)).count();
            h.assertTrue(laid * 2 >= r.cells.size(), "most cells laid, " + laid + " of " + r.cells.size());
            data.remove(level, r);
        });
    }

    private static void crew(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        for (int x = 1; x <= 15; x++) h.setBlock(new BlockPos(x, 1, 8), Blocks.SHORT_GRASS.defaultBlockState());
        h.setBlock(new BlockPos(6, 1, 10), Blocks.POPPY.defaultBlockState());
        h.setBlock(new BlockPos(7, 1, 10), com.mechanical.Mechanical.LOOSE_GRANITE.get().defaultBlockState()); // beside the road (the route keeps off stones)
        for (int x = 0; x <= 16; x++) { // low walls either side all along, so the route has to go through the tree (not planks: a trunk against them is a build's)
            h.setBlock(new BlockPos(x, 1, 7), Blocks.OBSIDIAN.defaultBlockState());
            h.setBlock(new BlockPos(x, 1, 9), Blocks.OBSIDIAN.defaultBlockState());
        }
        for (int y = 1; y <= 4; y++) h.setBlock(new BlockPos(12, y, 8), Blocks.OAK_LOG.defaultBlockState()); // a small tree on the road
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) h.setBlock(new BlockPos(12 + dx, 5, 8 + dz), Blocks.OAK_LEAVES.defaultBlockState());
        RoadBuilding.Road r = road(h, plan(h, new BlockPos(1, 0, 8), new BlockPos(16, 0, 8)), RoadBuilding.PATH);
        Tribesperson a = h.spawn(People.TRIBESPERSON.get(), new BlockPos(1, 1, 6)), b = h.spawn(People.TRIBESPERSON.get(), new BlockPos(2, 1, 6));
        a.setup(TribeRole.GATHERER, h.absolutePos(new BlockPos(1, 1, 4)), r.tribe, false);
        b.setup(TribeRole.GATHERER, h.absolutePos(new BlockPos(2, 1, 4)), r.tribe, false);
        a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.mechanical.Mechanical.FLINT_AXE.get()));
        r.walkers.add(a.getUUID());
        r.walkers.add(b.getUUID());
        RoadBuilding data = RoadBuilding.get(level.getServer());
        data.add(r);
        h.assertTrue(RoadBuilding.clears(r, a.getUUID()) && !RoadBuilding.clears(r, b.getUUID()), "the first clears, the second lays");
        h.onEachTick(() -> {
            if (r.built > r.clearedTo()) h.fail("laid " + r.built + " but cleared only " + r.cleared);
            if (r.cleared > r.built + RoadBuilding.CLEAR_AHEAD) h.fail("the clearer ran " + (r.cleared - r.built) + " cells ahead");
        });
        h.succeedWhen(() -> {
            if (!r.done()) h.fail("laid " + r.built + ", cleared " + r.cleared + " of " + r.cells.size() + ", clearer at " + a.blockPosition() + ", layer at " + b.blockPosition());
            for (int y = 1; y <= 4; y++) h.assertBlockNotPresent(Blocks.OAK_LOG, new BlockPos(12, y, 8));
            h.assertBlockNotPresent(com.mechanical.Mechanical.LOOSE_GRANITE.get(), new BlockPos(7, 1, 10));
            h.assertBlockNotPresent(Blocks.POPPY, new BlockPos(6, 1, 10));
            h.assertTrue(level.getEntitiesOfClass(com.mechanical.FelledLogEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(8, 1, 8))).inflate(16)).isEmpty(),
                    "the felled tree was hewn up");
            data.remove(level, r);
        });
    }

    private static void price(GameTestHelper h) {
        h.assertTrue(RoadBuilding.price(400, RoadBuilding.PATH) == 0 && RoadBuilding.price(500, RoadBuilding.PATH) == 0, "free up to 500");
        h.assertTrue(RoadBuilding.price(501, RoadBuilding.PATH) == 1 && RoadBuilding.price(550, RoadBuilding.PATH) == 1, "1 silver for the first 50 past 500");
        h.assertTrue(RoadBuilding.price(1000, RoadBuilding.PATH) == 10, "10 silver for 1000");
        h.assertTrue(RoadBuilding.price(750, RoadBuilding.TRADE) == 10, "trade road costs double");
        h.assertTrue(RoadBuilding.price(1001, RoadBuilding.PATH) < 0, "nothing past 1000");
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.getInventory().add(new ItemStack(Coins.SILVER_COIN.get(), 3));
        p.getInventory().add(new ItemStack(Coins.GOLD_COIN.get(), 1));
        h.assertTrue(!RoadBuilding.pay(p, 14), "13 silver's worth can't pay 14");
        h.assertTrue(RoadBuilding.pay(p, 8), "pays 8");
        int silver = p.getInventory().countItem(Coins.SILVER_COIN.get()), gold = p.getInventory().countItem(Coins.GOLD_COIN.get());
        h.assertTrue(silver == 5 && gold == 0, "3 silver + 1 gold - 8 = 5 silver change, got " + silver + " silver " + gold + " gold");
        h.succeed();
    }

    private static void window(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        List<BlockPos> path = List.of(h.absolutePos(new BlockPos(4, 0, 8)), h.absolutePos(new BlockPos(5, 0, 8)));
        RoadBuilding.Road r = road(h, path, RoadBuilding.PATH);
        Tribesperson builder = h.spawn(People.TRIBESPERSON.get(), new BlockPos(8, 1, 8));
        builder.setup(TribeRole.GATHERER, h.absolutePos(new BlockPos(8, 1, 400)), r.tribe, false, ClimateZone.TEMPERATE); // home far off: still out on the road
        r.walkers.add(builder.getUUID());
        RoadBuilding data = RoadBuilding.get(level.getServer());
        data.add(r);
        r.built = r.cells.size(); // done: the window is only round the builder now
        data.tick(level, r);
        ChunkPos here = ChunkPos.containing(builder.blockPosition());
        h.assertTrue(!RoadBuilding.WINDOW.forceChunk(level, r.end, here.x() + 1, here.z() - 1, true, false), "the builder's 3x3 chunks are loaded");
        builder.setPos(builder.getX() + 16, builder.getY(), builder.getZ()); // one chunk east, inside the loaded window as a walk would be
        data.tick(level, r);
        ChunkPos there = ChunkPos.containing(builder.blockPosition());
        h.assertTrue(!RoadBuilding.WINDOW.forceChunk(level, r.end, there.x() + 1, there.z(), true, false), "the window followed the builder to " + there + ": forced " + r.forced.stream().map(ChunkPos::unpack).toList() + ", walkers " + r.walkers + ", found " + level.getEntity(builder.getUUID()));
        h.assertTrue(!RoadBuilding.WINDOW.forceChunk(level, r.end, here.x() - 1, here.z(), false, false), "the old chunks were let go");
        h.assertTrue(r.forced.size() == 9, "one 3x3 window, got " + r.forced.size());
        builder.discard();
        data.remove(level, r);
        h.assertTrue(!RoadBuilding.WINDOW.forceChunk(level, r.end, there.x(), there.z(), false, false), "removing the road lets go of its chunks");
        h.succeed();
    }

    /** A Tribe Village's gate post and palisade (TribeVillageStructure.Layout.palisade) with every remover of trees and road obstacles run on it. */
    private static void villageGate(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) {
                h.setBlock(new BlockPos(x, 0, z), Blocks.DIRT.defaultBlockState());
                for (int y = 1; y <= 2; y++) h.setBlock(new BlockPos(x, y, z), (z >= 4 && z <= 7 ? Blocks.AIR : Blocks.DIRT).defaultBlockState());
                h.setBlock(new BlockPos(x, 3, z), (z >= 4 && z <= 7 ? Blocks.AIR : Blocks.GRASS_BLOCK).defaultBlockState());
                if (z >= 4 && z <= 7) h.setBlock(new BlockPos(x, 0, z), Blocks.DIRT_PATH.defaultBlockState()); // the road's trench, 3 under the floor
            }
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        for (int y = 3; y <= 9; y++) h.setBlock(new BlockPos(8, y, 8), log); // the gate post: foundation at floor - 1, six up
        h.setBlock(new BlockPos(8, 10, 8), Blocks.BANNER.pick(net.minecraft.world.item.DyeColor.WHITE).defaultBlockState());
        for (int z = 9; z <= 12; z++) { // palisade posts on the foundation ring, a stake on each
            for (int y = 3; y <= 6; y++) h.setBlock(new BlockPos(8, y, z), log);
            h.setBlock(new BlockPos(8, 7, z), People.SHARPENED_OAK_LOG.get().defaultBlockState());
        }
        for (BlockPos p : List.of(new BlockPos(7, 9, 8), new BlockPos(9, 9, 8), new BlockPos(8, 9, 7), new BlockPos(7, 10, 8))) // a leftover crown's leaves
            h.setBlock(p, Blocks.OAK_LEAVES.defaultBlockState());
        BlockPos foot = h.absolutePos(new BlockPos(8, 3, 8)), post = h.absolutePos(new BlockPos(8, 3, 10));
        List<String> took = new java.util.ArrayList<>();
        for (int y = 3; y <= 9; y++) if (com.mechanical.TreeFelling.find(level, h.absolutePos(new BlockPos(8, y, 8))) != null) took.add("TreeFelling.find at y " + y);
        if (com.mechanical.TreeFelling.find(level, post) != null) took.add("TreeFelling.find on a palisade post");
        if (ChopWoodGoal.naturalTrunk(level, foot)) took.add("ChopWoodGoal.naturalTrunk (so Settlements.obstacle, RoadClearGoal.pick)");
        if (ChopWoodGoal.naturalTrunk(level, post)) took.add("ChopWoodGoal.naturalTrunk on a palisade post");
        if (RoadBuilding.treeOf(level, foot) != null) took.add("RoadBuilding.treeOf");
        // a trade road through the gap beside the post, its 3-wide brush over the post's column
        List<BlockPos> cells = new java.util.ArrayList<>();
        for (int x = 2; x <= 14; x++) cells.add(h.absolutePos(new BlockPos(x, 0, 7)));
        RoadBuilding.Road r = road(h, cells, RoadBuilding.TRADE);
        for (int i = 0; i < r.cells.size(); i++) RoadBuilding.buildCell(level, r, i);
        if (!level.getBlockState(foot.above(3)).is(Blocks.OAK_LOG)) took.add("RoadBuilding.buildCell");
        // a worldgen road's bed or lane reaching the post (Trails.clear, clearOver, lane all fell through fellTree)
        if (level.getBlockState(foot).is(Blocks.OAK_LOG)) com.mechanical.worldgen.Trails.fellTree(level, foot);
        if (!level.getBlockState(foot).is(Blocks.OAK_LOG)) took.add("Trails.fellTree");
        if (level.getBlockState(post).is(Blocks.OAK_LOG)) com.mechanical.worldgen.Trails.fellTree(level, post);
        if (!level.getBlockState(post).is(Blocks.OAK_LOG)) took.add("Trails.fellTree on a palisade post");
        h.assertTrue(took.isEmpty(), "the gate was taken for a tree by " + took);
        for (int y = 3; y <= 9; y++) h.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(8, y, 8));
        h.succeed();
    }

    private RoadTest() {}
}
