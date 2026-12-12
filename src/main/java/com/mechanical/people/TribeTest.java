package com.mechanical.people;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.BarkRoofBlock;
import com.mechanical.Foraging;
import com.mechanical.Mechanical;
import com.mechanical.WildBerryBushBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game tests for tribe people and their buildings.
 * <ul>
 * <li>tribe_chop: a woodcutter may fell a natural tree outside the camp, but not a log wall, a stripped pole, a log build
 * under placed leaves, or a natural tree inside the camp; Bark Roof slopes join into stair-like corners.</li>
 * <li>tribe_gate: inside a log ring with a gate on the far side, a gatherer walks out through the gate and picks a bush
 * behind the wall, and a fisher finds a shore beyond the wall.</li>
 * <li>tribe_climate: biomes map to the right climate; village layouts of every climate (16 seeds, so every temperament)
 * keep the gate open and use their climate's materials (no hay outside temperate lands, acacia in warm ones, bamboo
 * in the jungle, spruce and bone in the cold); a settled camp's three stages build in every climate and stay standing.</li>
 * <li>tribe_caravan: a Wandering Trader never joins the world, a Trader Caravan comes instead: 4-5 people of one trading
 * tribe, of a kind (TraderKinds) with goods, the animals led by its handler, pulling a cart or wagon that is still hitched
 * 5 seconds on; when its time is up all of it goes (more in CaravanTest).
 * A trophy cart's carcass is big game (Cave Lion, Aurochs, Brown Bear), the caravan's property (a player can't
 * take or butcher it, and trying angers them), and the trader sells its products for copper.</li>
 * <li>tribe_rebuild (AgeRebuild): village layouts of every climate in the Bronze and Iron Age keep the gate open and use their
 * age's buildings (kiln, quern, pens, no bone huts; anvil and firebrick in the Iron Age); a Stone Age village whose tribe
 * reaches the Bronze Age is swapped to the Bronze layout at once (nobody near), and a settled camp's tents become huts with
 * a kiln, both exactly once, leaving blocks a player put in their way alone.</li>
 * <li>tribe_settle: bands of a wary tribe (no chance to settle) that stay the night are counted at the camp; the 4th settles
 * anyway (count back to 0), and with no site at hand looks for one (SEEKING): it then lets other bands visit, keeps others
 * from settling, is never forgotten while about, and its state and the count survive saving (codecs).</li>
 * <li>tribe_miner: a Miner from his spawn egg is a lone MINER of a trading tribe at the campfire nearby, holding a pickaxe
 * and a torch, unarmed (so he flees monsters), no banner; with no ore round him he sells tin (Cassiterite), torches and
 * food, and buys raw copper and stone: for barter in the Stone Age, for coins once his tribe is in a later age.</li>
 * <li>tribe_warehouse: a camp founded after the update keeps real items: what it has waits in the buffer until its stage 1
 * chest stands, then goes in; building takes the items out; a member's catch goes into their pack and from there into the
 * chest; a broken chest empties the stores and is put back first; the warehouse survives saving. A camp from before keeps
 * the old counters and gets no chest.</li>
 * <li>tribe_swim: a tribesperson swims across a pool in the swimming pose, well faster than mobs crawl through water, and
 * keeps its head above water.</li>
 * </ul>
 */
@EventBusSubscriber(modid = MODID)
public final class TribeTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> CHOP = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_chop"));
    private static final ResourceKey<Consumer<GameTestHelper>> CLEAR = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_clear"));
    private static final ResourceKey<Consumer<GameTestHelper>> GATE = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_gate"));
    private static final ResourceKey<Consumer<GameTestHelper>> CLIMATE = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_climate"));
    private static final ResourceKey<Consumer<GameTestHelper>> CARAVAN = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_caravan"));
    private static final ResourceKey<Consumer<GameTestHelper>> REBUILD = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_rebuild"));
    private static final ResourceKey<Consumer<GameTestHelper>> SETTLE = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_settle"));
    private static final ResourceKey<Consumer<GameTestHelper>> MINER = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_miner"));
    private static final ResourceKey<Consumer<GameTestHelper>> WAREHOUSE = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_warehouse"));
    private static final ResourceKey<Consumer<GameTestHelper>> BIG_VILLAGE = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_big_village"));
    private static final ResourceKey<Consumer<GameTestHelper>> JOIN = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_join"));
    private static final ResourceKey<Consumer<GameTestHelper>> RELATIONS = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_relations"));
    private static final ResourceKey<Consumer<GameTestHelper>> CARAVANS = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_own_caravans"));
    private static final ResourceKey<Consumer<GameTestHelper>> HIRE = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_hire"));
    private static final ResourceKey<Consumer<GameTestHelper>> SWIM = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tribe_swim"));
    private static final int C = 20, WALL = 6; // the ring's centre (relative x, z) and radius in tribe_gate

    static {
        TEST_FUNCTIONS.register("tribe_chop", () -> TribeTest::chop);
        TEST_FUNCTIONS.register("tribe_gate", () -> TribeTest::gate);
        TEST_FUNCTIONS.register("tribe_clear", () -> TribeTest::clearCamp);
        TEST_FUNCTIONS.register("tribe_climate", () -> TribeTest::climate);
        TEST_FUNCTIONS.register("tribe_caravan", () -> TribeTest::caravan);
        TEST_FUNCTIONS.register("tribe_rebuild", () -> TribeTest::rebuild);
        TEST_FUNCTIONS.register("tribe_settle", () -> TribeTest::settle);
        TEST_FUNCTIONS.register("tribe_swim", () -> TribeTest::swim);
        TEST_FUNCTIONS.register("tribe_miner", () -> TribeTest::miner);
        TEST_FUNCTIONS.register("tribe_warehouse", () -> TribeTest::warehouse);
        TEST_FUNCTIONS.register("tribe_big_village", () -> TribeTest::bigVillage);
        TEST_FUNCTIONS.register("tribe_join", () -> TribeTest::join);
        TEST_FUNCTIONS.register("tribe_relations", () -> TribeTest::relations);
        TEST_FUNCTIONS.register("tribe_own_caravans", () -> TribeTest::ownCaravans);
        TEST_FUNCTIONS.register("tribe_hire", () -> TribeTest::hire);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "tribe"), new TestEnvironmentDefinition.AllOf(List.of()));
        // padded so the 41x41 test area stays clear of the other tests
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_chop"), new FunctionGameTestInstance(CHOP,
                new TestData<>(env, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), 40, 0, true, Rotation.NONE, false, 1, 1, false, 24)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_clear"), new FunctionGameTestInstance(CLEAR,
                new TestData<>(env, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), 2400, 0, true, Rotation.NONE, false, 1, 1, false, 32)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_gate"), new FunctionGameTestInstance(GATE,
                new TestData<>(env, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), 2400, 0, true, Rotation.NONE, false, 1, 1, false, 48)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_climate"), new FunctionGameTestInstance(CLIMATE,
                new TestData<>(env, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), 40, 0, true, Rotation.NONE, false, 1, 1, false, 24)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_caravan"), new FunctionGameTestInstance(CARAVAN,
                new TestData<>(env, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), 200, 0, true, Rotation.NONE, false, 1, 1, false, 24)));
        // a whole village (53 across) is built in this one
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_rebuild"), new FunctionGameTestInstance(REBUILD,
                new TestData<>(env, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), 40, 0, true, Rotation.NONE, false, 1, 1, false, 64)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_settle"), new FunctionGameTestInstance(SETTLE,
                new TestData<>(env, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), 40, 0, true, Rotation.NONE, false, 1, 1, false, 24)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_miner"), new FunctionGameTestInstance(MINER,
                new TestData<>(env, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), 40, 0, true, Rotation.NONE, false, 1, 1, false, 24)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_warehouse"), new FunctionGameTestInstance(WAREHOUSE, com.mechanical.TestArea.of(env, 40, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_big_village"), new FunctionGameTestInstance(BIG_VILLAGE, com.mechanical.TestArea.of(env, 40, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_join"), new FunctionGameTestInstance(JOIN, com.mechanical.TestArea.of(env, 40, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_relations"), new FunctionGameTestInstance(RELATIONS, com.mechanical.TestArea.of(env, 40, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_own_caravans"), new FunctionGameTestInstance(CARAVANS, com.mechanical.TestArea.of(env, 40, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_hire"), new FunctionGameTestInstance(HIRE, com.mechanical.TestArea.of(env, 40, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tribe_swim"), new FunctionGameTestInstance(SWIM,
                new TestData<>(env, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), 600, 0, true, Rotation.NONE, false, 1, 1, false, 24)));
    }

    private static void guarded(GameTestHelper h, Runnable test) {
        try {
            test.run();
        } catch (RuntimeException e) {
            e.printStackTrace();
            throw h.assertionException(e + " at " + java.util.Arrays.toString(java.util.Arrays.copyOf(e.getStackTrace(), 6)));
        }
    }

    private static Tribesperson person(GameTestHelper h, TribeRole role, BlockPos at, BlockPos home) {
        Tribesperson t = h.spawn(People.TRIBESPERSON.get(), at);
        t.setup(role, h.absolutePos(home), UUID.randomUUID(), false);
        return t;
    }

    /** A column of logs on dirt at x, z; leaves round its top if {@code leaves} (natural, or placed when persistent). */
    private static BlockPos column(GameTestHelper h, int x, int z, BlockState log, BlockState leaves) {
        h.setBlock(new BlockPos(x, 0, z), Blocks.DIRT.defaultBlockState());
        for (int y = 1; y <= 4; y++) h.setBlock(new BlockPos(x, y, z), log);
        if (leaves != null) {
            for (Direction d : Direction.Plane.HORIZONTAL) h.setBlock(new BlockPos(x, 4, z).relative(d), leaves);
            h.setBlock(new BlockPos(x, 5, z), leaves);
        }
        return h.absolutePos(new BlockPos(x, 1, z));
    }

    private static void chop(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            BlockState oak = Blocks.OAK_LOG.defaultBlockState();
            BlockState natural = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
            BlockState placed = natural.setValue(LeavesBlock.PERSISTENT, true);
            BlockPos home = new BlockPos(1, 1, 1);
            Tribesperson w = person(h, TribeRole.WOODCUTTER, home.above(), home);
            w.setWall(new Tribesperson.Wall(4, h.absolutePos(new BlockPos(7, 1, 1)))); // camp radius 4 + 2
            h.assertTrue(w.campRadius() == 6, "a wall of radius 4 makes a camp of 6 (got " + w.campRadius() + ")");

            BlockPos tree = column(h, 12, 1, oak, natural);
            BlockPos wall = column(h, 12, 6, oak, null);
            BlockPos pole = column(h, 12, 11, Blocks.STRIPPED_OAK_LOG.defaultBlockState(), null);
            BlockPos build = column(h, 16, 6, oak, placed);
            BlockPos inside = column(h, 4, 1, oak, natural);
            h.assertTrue(ChopWoodGoal.naturalTrunk(level, tree) && ChopWoodGoal.choppable(w, level, tree), "a natural tree outside the camp is felled");
            h.assertFalse(ChopWoodGoal.choppable(w, level, tree.above()), "only from the foot of the trunk");
            h.assertFalse(ChopWoodGoal.choppable(w, level, wall), "a log wall without leaves is left alone");
            h.assertFalse(ChopWoodGoal.choppable(w, level, pole), "a stripped pole is left alone");
            h.assertFalse(ChopWoodGoal.choppable(w, level, build), "a log build under placed leaves is left alone");
            h.assertTrue(ChopWoodGoal.naturalTrunk(level, inside), "the tree inside the camp is natural");
            h.assertFalse(ChopWoodGoal.choppable(w, level, inside), "but it stands inside the camp, so it is left alone");

            // bark roof: a slope rising north with one rising west behind it becomes an outer corner peaking north-west
            BlockState roof = Mechanical.BARK_ROOFS.get("oak").get().defaultBlockState();
            BlockPos a = h.absolutePos(new BlockPos(20, 2, 20));
            level.setBlock(a, roof.setValue(BarkRoofBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
            level.setBlock(a.north(), roof.setValue(BarkRoofBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
            h.assertTrue(level.getBlockState(a).getValue(BarkRoofBlock.SHAPE) == StairsShape.OUTER_LEFT,
                    "outer corner (got " + level.getBlockState(a).getValue(BarkRoofBlock.SHAPE) + ")");
            // and one rising north with one rising east in front of it: an inner corner, high north and east
            BlockPos b = h.absolutePos(new BlockPos(24, 2, 20));
            level.setBlock(b, roof.setValue(BarkRoofBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
            level.setBlock(b.south(), roof.setValue(BarkRoofBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
            h.assertTrue(level.getBlockState(b).getValue(BarkRoofBlock.SHAPE) == StairsShape.INNER_RIGHT,
                    "inner corner (got " + level.getBlockState(b).getValue(BarkRoofBlock.SHAPE) + ")");
            BlockState flat = roof.setValue(BarkRoofBlock.FLAT, true);
            h.assertTrue(flat.getShape(level, a).max(Direction.Axis.Y) <= 0.125, "a flat bark roof is a thin layer");
            h.succeed();
        });
    }

    private static void clearCamp(GameTestHelper h) {
        floor(h, 8, 5);
        BlockPos home = new BlockPos(4, 1, 4), grass = new BlockPos(6, 1, 4), leaf = new BlockPos(2, 1, 4), hedge = new BlockPos(4, 1, 6);
        h.setBlock(grass, Blocks.SHORT_GRASS.defaultBlockState());
        h.setBlock(leaf, Blocks.OAK_LEAVES.defaultBlockState());
        h.setBlock(hedge, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        person(h, TribeRole.ELDER, home, home);
        h.succeedWhen(() -> {
            h.assertBlockPresent(Blocks.AIR, grass);
            h.assertBlockPresent(Blocks.AIR, leaf);
            h.assertBlockPresent(Blocks.OAK_LEAVES, hedge);
        });
    }

    private static void gate(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            h.setTime(1000); // morning: people work by day
            // the area reaches past the test's own (1-block) structure: keep its chunks ticking so the people move
            BlockPos lo = h.absolutePos(new BlockPos(-16, 0, -16)), hi = h.absolutePos(new BlockPos(2 * C + 16, 0, 2 * C + 16));
            java.util.List<net.minecraft.world.level.ChunkPos> forced = new java.util.ArrayList<>();
            for (int cx = Math.min(lo.getX(), hi.getX()) >> 4; cx <= Math.max(lo.getX(), hi.getX()) >> 4; cx++)
                for (int cz = Math.min(lo.getZ(), hi.getZ()) >> 4; cz <= Math.max(lo.getZ(), hi.getZ()) >> 4; cz++)
                    if (level.setChunkForced(cx, cz, true)) forced.add(new net.minecraft.world.level.ChunkPos(cx, cz));
            h.runBeforeTestEnd(() -> forced.forEach(c -> level.setChunkForced(c.x(), c.z(), false)));
            // a grass floor 41x41, clear air above, a ring of logs 3 high round the middle with a 3-wide gate to the east
            for (int x = 0; x <= 2 * C; x++) {
                for (int z = 0; z <= 2 * C; z++) {
                    h.setBlock(new BlockPos(x, -1, z), Blocks.STONE.defaultBlockState());
                    h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
                    for (int y = 1; y <= 4; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                    int dx = x - C, dz = z - C;
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (Math.abs(d - WALL) < 0.5 && !(dx > 0 && Math.abs(dz) <= 1))
                        for (int y = 1; y <= 3; y++) h.setBlock(new BlockPos(x, y, z), Blocks.OAK_LOG.defaultBlockState());
                }
            }
            BlockPos home = new BlockPos(C, 1, C);
            h.setBlock(home, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
            // a ripe bush straight behind the wall on the far side from the gate, and a pond out west
            BlockPos bush = new BlockPos(C - 11, 1, C);
            h.setBlock(bush, Foraging.BUSH_BLOCKS.get("raspberry").get().defaultBlockState());
            for (int x = C - 15; x <= C - 11; x++) for (int z = C + 6; z <= C + 10; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.WATER.defaultBlockState());
            Tribesperson.Wall wall = new Tribesperson.Wall(WALL, h.absolutePos(new BlockPos(C + WALL + 2, 1, C)));

            Tribesperson fisher = person(h, TribeRole.FISHER, home.offset(-2, 0, 0), home);
            fisher.setWall(wall);
            FishGoal fish = new FishGoal(fisher);
            boolean found = false;
            for (int i = 0; i < 200 && !found; i++) found = fish.findSpot(level);
            h.assertTrue(found, "the fisher finds the pond beyond the wall");
            BlockPos stand = h.relativePos(fish.stand);
            double fd = Math.hypot(stand.getX() - C, stand.getZ() - C);
            h.assertTrue(fd > WALL, "the fishing spot is outside the wall (" + fd + " from the fire)");
            fisher.discard();

            Tribesperson gatherer = person(h, TribeRole.GATHERER, home.offset(2, 0, 1), home);
            gatherer.setWall(wall);
            BlockPos bushAbs = h.absolutePos(bush);
            h.succeedWhen(() -> h.assertFalse(WildBerryBushBlock.isRipe(level.getBlockState(bushAbs)),
                    "the gatherer has not picked the bush behind the wall yet (at " + h.relativePos(gatherer.blockPosition()) + ", dark "
                            + level.isDarkOutside() + ", can work " + gatherer.canWork(TribeRole.GATHERER) + ", goals "
                            + gatherer.goalSelector.getAvailableGoals().stream().filter(g -> g.isRunning()).map(g -> g.getGoal().getClass().getSimpleName()).toList() + ")"));
        });
    }

    private static void climate(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
            Object[][] cases = {{Biomes.PLAINS, ClimateZone.TEMPERATE}, {Biomes.FOREST, ClimateZone.TEMPERATE}, {Biomes.TAIGA, ClimateZone.TEMPERATE},
                    {Biomes.SNOWY_PLAINS, ClimateZone.COLD}, {Biomes.SNOWY_TAIGA, ClimateZone.COLD}, {Biomes.ICE_SPIKES, ClimateZone.COLD},
                    {Biomes.GROVE, ClimateZone.COLD}, {Biomes.DESERT, ClimateZone.WARM}, {Biomes.SAVANNA, ClimateZone.WARM},
                    {Biomes.BADLANDS, ClimateZone.WARM}, {Biomes.JUNGLE, ClimateZone.JUNGLE}, {Biomes.BAMBOO_JUNGLE, ClimateZone.JUNGLE},
                    {Biomes.SWAMP, ClimateZone.JUNGLE}, {Biomes.MANGROVE_SWAMP, ClimateZone.JUNGLE}};
            for (Object[] c : cases) {
                @SuppressWarnings("unchecked") ResourceKey<Biome> key = (ResourceKey<Biome>) c[0];
                ClimateZone got = ClimateZone.of(biomes.getOrThrow(key));
                h.assertTrue(got == c[1], key + " should be " + c[1] + ", is " + got);
            }

            // village layouts: every climate, 16 seeds (so every temperament)
            BlockPos centre = new BlockPos(0, 64, 0);
            int wall = com.mechanical.worldgen.TribeVillageStructure.WALL_R;
            for (ClimateZone zone : ClimateZone.values()) {
                java.util.Set<Block> seen = new java.util.HashSet<>();
                for (long seed = 0; seed < 16; seed++) {
                    var plan = com.mechanical.worldgen.TribeVillageStructure.plan(seed * 7919, centre, zone);
                    h.assertTrue(plan.size() > 500, zone + " village " + seed + " has only " + plan.size() + " blocks");
                    double a = com.mechanical.worldgen.TribeVillageStructure.gateAngle(seed * 7919);
                    for (int r = wall - 1; r <= wall + 1; r++) {
                        BlockPos g = centre.offset((int) Math.round(Math.cos(a) * r), 0, (int) Math.round(Math.sin(a) * r));
                        for (int y = 0; y < 3; y++)
                            h.assertTrue(!plan.containsKey(g.above(y)), zone + " village " + seed + ": the gate is blocked at " + g.above(y) + " by " + plan.get(g.above(y)));
                    }
                    for (BlockState b : plan.values()) {
                        seen.add(b.getBlock());
                        if (b.getBlock() instanceof LeavesBlock) h.assertTrue(b.getValue(LeavesBlock.PERSISTENT), zone + ": roof leaves must not decay");
                    }
                }
                switch (zone) {
                    case COLD -> {
                        h.assertTrue(seen.contains(Blocks.SPRUCE_LOG) && seen.contains(People.SHARPENED_SPRUCE_LOG.get()) && seen.contains(Blocks.BONE_BLOCK)
                                && seen.contains(Blocks.SNOW) && seen.contains(Blocks.COBBLESTONE), "cold villages: spruce, bone huts, turf under snow, stone footings");
                        h.assertFalse(seen.contains(Blocks.OAK_LOG) || seen.contains(Blocks.HAY_BLOCK), "no oak or hay in the cold");
                    }
                    case TEMPERATE -> h.assertTrue(seen.contains(Blocks.HAY_BLOCK) && seen.contains(Blocks.OAK_LOG) && seen.contains(Blocks.SPRUCE_LOG)
                            && seen.contains(com.mechanical.EarthBlocks.REED_THATCH_ROOF.get()) && seen.contains(People.HIDE_FLAP.get()) && seen.contains(Blocks.CAMPFIRE),
                            "temperate villages: oak or spruce, thatch roofs, hay, hide flaps in the doors, hearths");
                    case WARM -> {
                        h.assertTrue(seen.contains(Blocks.ACACIA_LOG) && seen.contains(People.SHARPENED_ACACIA_LOG.get()) && seen.contains(Blocks.MUD_BRICKS)
                                && seen.contains(Blocks.PACKED_MUD) && seen.contains(Blocks.ACACIA_FENCE), "warm villages: acacia, mud brick, packed mud, hide shades");
                        h.assertFalse(seen.contains(Blocks.HAY_BLOCK) || seen.contains(Blocks.OAK_LOG) || seen.contains(Blocks.SPRUCE_LOG), "no hay, oak or spruce where it is warm");
                    }
                    case JUNGLE -> {
                        h.assertTrue(seen.contains(Blocks.BAMBOO_BLOCK) && seen.contains(People.SHARPENED_BAMBOO_BLOCK.get()) && seen.contains(Blocks.JUNGLE_LOG)
                                && seen.contains(Blocks.JUNGLE_LEAVES) && seen.contains(Blocks.LADDER) && seen.contains(Blocks.JUNGLE_PLANKS),
                                "jungle villages: bamboo palisade, stilt houses of jungle wood with ladders, leaf roofs");
                        h.assertFalse(seen.contains(Blocks.HAY_BLOCK) || seen.contains(Blocks.OAK_LOG), "no hay or oak in the jungle");
                    }
                }
            }

            // a settled camp's three stages in every climate, built on a grass floor and left standing
            int R = Settlements.PALISADE_R + 2;
            BlockPos mid = new BlockPos(R, 1, R);
            for (ClimateZone zone : ClimateZone.values()) {
                for (int x = 0; x <= 2 * R; x++) {
                    for (int z = 0; z <= 2 * R; z++) {
                        h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
                        for (int y = 1; y <= 5; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                }
                Neighbours.Settlement s = new Neighbours.Settlement(UUID.nameUUIDFromBytes(zone.id().getBytes()), h.absolutePos(mid.east(60)),
                        h.absolutePos(mid), Direction.EAST, 0, 0, true, List.of(), List.of(), 0, 0, List.of(), java.util.Optional.empty(), 0, List.of(), java.util.Optional.empty());
                java.util.Set<Block> seen = new java.util.HashSet<>();
                java.util.Arrays.fill(s.stock, 999);
                for (int stage = 1; stage <= 3; stage++) {
                    List<Neighbours.Placement> plan = Settlements.plan(level, s, stage, zone);
                    h.assertTrue(!plan.isEmpty(), zone + " stage " + stage + " builds nothing");
                    if (stage == 3) h.assertTrue(Settlements.cost(plan, 0)[0] > 0, zone + " palisade costs wood");
                    for (Neighbours.Placement p : plan) Settlements.place(level, s, p, null); // as a builder puts them down
                    for (Neighbours.Placement p : plan) {
                        BlockState now = level.getBlockState(p.pos());
                        h.assertTrue(now.getBlock() == p.state().getBlock(), zone + " stage " + stage + ": " + p.state() + " at " + h.relativePos(p.pos()) + " did not stay (" + now + ")");
                        seen.add(now.getBlock());
                    }
                }
                boolean ok = switch (zone) {
                    case COLD -> seen.contains(Blocks.SPRUCE_LOG) && seen.contains(People.SHARPENED_SPRUCE_LOG.get()) && seen.contains(People.HIDE_TENT_SLOPE.get());
                    case TEMPERATE -> seen.contains(Blocks.OAK_LOG) && seen.contains(People.SHARPENED_OAK_LOG.get()) && seen.contains(People.HIDE_TENT_SLOPE.get());
                    case WARM -> seen.contains(Blocks.ACACIA_LOG) && seen.contains(People.SHARPENED_ACACIA_LOG.get()) && seen.contains(Blocks.ACACIA_FENCE)
                            && seen.contains(Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.ORANGE)) && !seen.contains(People.HIDE_TENT_SLOPE.get());
                    case JUNGLE -> seen.contains(Blocks.BAMBOO_BLOCK) && seen.contains(People.SHARPENED_BAMBOO_BLOCK.get()) && seen.contains(Blocks.JUNGLE_LEAVES)
                            && seen.contains(Blocks.JUNGLE_LOG);
                };
                h.assertTrue(ok, zone + " settled camp built of the wrong things: " + seen);
            }
            h.succeed();
        });
    }


    private static void warehouse(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            int R = Settlements.PALISADE_R + 2;
            floor(h, 2 * R, 5);
            BlockPos mid = new BlockPos(R, 1, R);
            Neighbours data = Neighbours.get(level);
            UUID tribe = keenTribe("warehouse");
            Neighbours.Settlement old = new Neighbours.Settlement(keenTribe("old"), h.absolutePos(mid.east(60)), h.absolutePos(mid), Direction.EAST,
                    0, 0, true, List.of(), List.of(), 0, 0, List.of(), java.util.Optional.empty(), 0, List.of(), java.util.Optional.empty());
            h.assertTrue(Settlements.plan(level, old, 1).stream().noneMatch(p -> p.state().is(Blocks.CHEST)), "a camp from before gets no warehouse chest");
            Neighbours.Settlement s = new Neighbours.Settlement(tribe, h.absolutePos(mid.east(60)), h.absolutePos(mid), Direction.EAST,
                    0, 0, true, List.of(), List.of(), 0, 0, List.of(), java.util.Optional.empty(), 0, List.of(),
                    java.util.Optional.of(Warehouse.fresh(net.minecraft.world.item.Items.OAK_LOG)));
            data.settlements.add(s);
            try {
                List<Neighbours.Placement> plan = Settlements.plan(level, s, 1, ClimateZone.TEMPERATE);
                h.assertTrue(plan.stream().anyMatch(p -> p.state().is(Blocks.CHEST)), "stage 1 of a new camp has a warehouse chest");
                int[] cost = Settlements.cost(plan, 0);
                for (int k = 0; k < 3; k++) s.ware.add(level, s, s.ware.item(k, cost[k] + 10));
                h.assertTrue(s.ware.chest.isEmpty() && s.stock[0] == cost[0] + 10 && !s.ware.buffer.isEmpty(), "before the chest stands it all waits in the buffer");
                for (Neighbours.Placement p : plan) Settlements.place(level, s, p, null);
                h.assertTrue(s.ware.chest.isPresent(), "the chest went down and is the warehouse");
                BlockPos chest = s.ware.chest.get();
                var box = (net.minecraft.world.Container) level.getBlockEntity(chest);
                int[] in = Warehouse.count(box);
                h.assertTrue(s.ware.buffer.isEmpty() && java.util.Arrays.equals(java.util.Arrays.copyOf(in, 3), new int[] {10, 10, 10}) && java.util.Arrays.equals(s.stock, new int[] {10, 10, 10}),
                        "building took exactly its cost, the rest is in the chest (chest " + java.util.Arrays.toString(in) + ", stock " + java.util.Arrays.toString(s.stock) + ")");

                Tribesperson t = h.spawn(People.TRIBESPERSON.get(), mid.north(2));
                t.setup(TribeRole.WOODCUTTER, s.centre, tribe, false);
                Settlements.deliver(t, Neighbours.Settlement.WOOD, 4);
                h.assertTrue(t.pack.countItem(net.minecraft.world.item.Items.OAK_LOG) == 4 && s.stock[0] == 10, "the woodcutter carries the logs in their pack");
                StoreGoal.unload(t, chest);
                h.assertTrue(t.pack.isEmpty() && s.stock[0] == 14 && Warehouse.count(box)[0] == 14, "emptied into the chest");
                var thief = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                var open = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(thief, net.minecraft.world.InteractionHand.MAIN_HAND, chest,
                        new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(open);
                h.assertTrue(CampFireTheft.tribeChest(level, chest) && !CampFireTheft.tribeChest(level, chest.north()) && open.isCanceled(),
                        "a player cannot open the tribe's stores chest");

                // phase 3: breaking as a player, and picking up what fell
                var empty = net.minecraft.world.item.ItemStack.EMPTY;
                h.assertTrue(NpcBreaking.ticks(Blocks.DIRT.defaultBlockState(), level, chest, empty) == 15
                        && NpcBreaking.ticks(Blocks.STONE.defaultBlockState(), level, chest, empty) == 150
                        && NpcBreaking.ticks(Blocks.BEDROCK.defaultBlockState(), level, chest, empty) == -1, "break times follow the player's (dirt 15, stone by hand 150 ticks)");
                BlockPos rock = h.absolutePos(mid.north(3));
                level.setBlock(rock, com.mechanical.Mechanical.LOOSE_STONE.get().defaultBlockState().setValue(com.mechanical.RockBlock.SIZE, 2), 3);
                NpcBreaking.breakBlock(level, t, rock, t.getMainHandItem());
                NpcBreaking.collect(t, rock, 3);
                h.assertTrue(level.getBlockState(rock).isAir() && Warehouse.count(t.pack)[Neighbours.Settlement.STONE] == 2, "a loose stone breaks into its Stone Chunks, picked up (pack " + t.pack + ")");
                t.pack.clearContent();
                var felled = com.mechanical.FelledLogEntity.spawnStraight(level, net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(mid.south(4))), 0, 3, Blocks.OAK_LOG.defaultBlockState());
                felled.hewOff(level, felled.size() - 1, new net.minecraft.world.item.ItemStack(com.mechanical.Mechanical.FLINT_AXE.get()));
                NpcBreaking.collect(t, felled.cellPos(0), 6);
                int left = level.getEntitiesOfClass(com.mechanical.FelledLogEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(mid.south(4))).inflate(6), net.minecraft.world.entity.Entity::isAlive)
                        .stream().mapToInt(com.mechanical.FelledLogEntity::size).sum(); // the log is rebuilt as a new entity
                h.assertTrue(left == 2 && !t.pack.isEmpty() && (t.pack.hasAnyMatching(st -> st.is(net.minecraft.world.item.Items.STICK)) || Warehouse.count(t.pack)[0] > 0),
                        "a felled log's end block is cut off with an axe's drops, picked up (pack " + t.pack + ")");
                level.getEntitiesOfClass(com.mechanical.FelledLogEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(mid.south(4))).inflate(6)).forEach(net.minecraft.world.entity.Entity::discard);
                t.pack.clearContent();

                var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
                s.ware.buffer.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 2));
                Neighbours.Settlement back = Neighbours.Settlement.CODEC.parse(ops, Neighbours.Settlement.CODEC.encodeStart(ops, s).getOrThrow()).getOrThrow();
                h.assertTrue(back.ware != null && back.ware.version == Warehouse.VERSION && back.ware.chest.equals(s.ware.chest)
                        && back.ware.buffer.size() == 1 && back.ware.wood == net.minecraft.world.item.Items.OAK_LOG, "the warehouse survives saving");
                s.ware.buffer.clear();

                level.removeBlock(chest, false);
                s.ware.flush(level, s);
                h.assertTrue(s.ware.chest.isEmpty() && s.stock[0] == 0, "a broken chest empties the stores");
                s.stage = 1;
                s.started = false;
                s.ware.add(level, s, s.ware.item(0, 3));
                Neighbours.Placement next = Settlements.nextJob(level, s);
                h.assertTrue(next != null && next.state().is(Blocks.CHEST) && next.pos().equals(chest), "a new chest goes down first, on the same spot");

                // phase 4: natural things in the way are cleared, a player's block leaves a gap, the gap closes when it is gone
                var leaves = Blocks.OAK_LEAVES.defaultBlockState();
                BlockPos gapAt = s.centre.south(Settlements.PALISADE_R), treeAt = s.centre.north(Settlements.PALISADE_R);
                level.setBlock(gapAt, Blocks.COBBLESTONE.defaultBlockState(), 3);
                level.setBlock(treeAt, leaves.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, false), 3);
                h.assertTrue(Settlements.obstacle(level, s, treeAt) && !Settlements.obstacle(level, s, gapAt)
                        && !Settlements.obstacle(level, old, treeAt), "grown leaves are cleared, a player's cobblestone never, and an old camp clears nothing");
                level.setBlock(rock, leaves.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 3);
                h.assertFalse(Settlements.obstacle(level, s, rock), "placed (persistent) leaves are a player's");
                level.setBlock(rock, Blocks.AIR.defaultBlockState(), 3);
                List<Neighbours.Placement> ring = Settlements.plan(level, s, 3, ClimateZone.TEMPERATE);
                java.util.function.Predicate<BlockPos> sameColumn = q -> ring.stream().anyMatch(p -> p.pos().getX() == q.getX() && p.pos().getZ() == q.getZ());
                h.assertTrue(!sameColumn.test(gapAt) && s.ware.gaps.stream().anyMatch(g -> g.getX() == gapAt.getX() && g.getZ() == gapAt.getZ()),
                        "the column with the cobblestone is a gap (gaps " + s.ware.gaps + ")");
                h.assertTrue(ring.stream().anyMatch(p -> p.pos().equals(treeAt)), "the post goes where the leaves were (they are cleared first)");
                level.setBlock(gapAt, Blocks.AIR.defaultBlockState(), 3);
                List<Neighbours.Placement> closing = Settlements.plan(level, s, 3, ClimateZone.TEMPERATE);
                h.assertTrue(closing.stream().anyMatch(p -> p.pos().getX() == gapAt.getX() && p.pos().getZ() == gapAt.getZ()) && s.ware.gaps.isEmpty(),
                        "once the cobblestone is gone the column gets its post");
                // closing a gap in a finished palisade is no new stage
                s.stage = 3;
                Neighbours.Placement post = closing.stream().filter(p -> p.pos().equals(gapAt)).findFirst().orElseThrow();
                s.plan = new java.util.ArrayList<>(List.of(post));
                s.step = 0;
                s.ware.add(level, s, s.ware.item(0, 5));
                Settlements.place(level, s, post, null);
                h.assertTrue(s.stage == 3 && s.plan.isEmpty() && level.getBlockState(gapAt).is(post.state().getBlock()), "the gap's post went in, the camp stays at stage 3");

                // levelling: ground sticking up under a shelter is dug away (stage 2's tent at camp-local -5, 4)
                BlockPos hill = s.centre.west(6).south(5);
                level.setBlock(hill, Blocks.DIRT.defaultBlockState(), 3);
                level.setBlock(hill.above(), Blocks.DIRT.defaultBlockState(), 3);
                List<Neighbours.Placement> two = Settlements.plan(level, s, 2, ClimateZone.TEMPERATE);
                h.assertTrue(two.stream().anyMatch(p -> p.pos().equals(hill) && p.state().isAir()) && two.stream().anyMatch(p -> p.pos().equals(hill.above()) && p.state().isAir()),
                        "the hill under the tent is dug away");
                h.assertTrue(Settlements.levelHeight(new int[] {3, 3, 4, 3, 5, 3, 2, 2, 2}) == 3 && Settlements.levelHeight(new int[] {2, 2, 4, 4, 1, 6, 7, 8, 9}) == 2,
                        "the floor goes at the height most of the ground has (the lower on a tie)");
                Neighbours.Placement dig = two.stream().filter(p -> p.pos().equals(hill.above())).findFirst().orElseThrow();
                h.assertTrue(Settlements.obstacleAt(level, s, dig) != null, "a builder digs it first (BuildCampGoal)");
                level.setBlock(hill, Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(hill.above(), Blocks.AIR.defaultBlockState(), 3);

                // phase 5: food is stores; everyone eats a portion a day; growing needs five days' food for everyone
                var scraps = new net.minecraft.world.item.ItemStack(com.mechanical.wildlife.Wildlife.COOKED_VENISON_SCRAPS.get(), 9);
                h.assertTrue(Warehouse.kind(scraps) == Warehouse.FOOD, "cooked scraps are food");
                s.ware.people = 2;
                s.ware.food = 0;
                s.ware.add(level, s, scraps);
                h.assertTrue(s.ware.food == 9 && !Settlements.fed(s), "9 portions are not 5 days for 2 (food " + s.ware.food + ")");
                s.ware.add(level, s, new net.minecraft.world.item.ItemStack(com.mechanical.wildlife.Wildlife.COOKED_VENISON_SCRAPS.get()));
                h.assertTrue(Settlements.fed(s), "10 portions are");
                s.ware.lastMeal = level.getOverworldClockTime() / com.mechanical.Calendar.CLOCK_DAY - 1;
                Settlements.meal(level, data, s);
                h.assertTrue(s.ware.food == 8 && s.ware.hungry == 0, "a day's meal for 2 (food " + s.ware.food + ")");
                Settlements.meal(level, data, s);
                h.assertTrue(s.ware.food == 8, "only once a day");
                s.ware.eat(level, s, 8);
                s.ware.lastMeal--;
                Settlements.meal(level, data, s);
                h.assertTrue(s.ware.food == 0 && s.ware.hungry == 1, "no food: a hungry day (hungry " + s.ware.hungry + ")");
                Neighbours.Settlement saved = Neighbours.Settlement.CODEC.parse(ops, Neighbours.Settlement.CODEC.encodeStart(ops, s).getOrThrow()).getOrThrow();
                h.assertTrue(saved.ware.hungry == 1 && saved.ware.people == 2 && saved.ware.lastMeal == s.ware.lastMeal, "hunger survives saving");

                // phase 6: two grown-ups pair off into a family with a home; with food to spare a child is born, and grows up
                s.ware.hungry = 0;
                s.ware.add(level, s, new net.minecraft.world.item.ItemStack(com.mechanical.wildlife.Wildlife.COOKED_VENISON_SCRAPS.get(), 64));
                Tribesperson t2 = h.spawn(People.TRIBESPERSON.get(), mid.north(1));
                t2.setup(TribeRole.GATHERER, s.centre, tribe, false);
                s.ware.families.clear();
                Families.tick(level, data, s, List.of(t, t2));
                h.assertTrue(s.ware.families.size() == 1 && s.ware.families.get(0).home == 0 && Families.homeOf(t2) != null, "a family with a home of its own");
                h.assertTrue(s.ware.families.get(0).kids.isEmpty(), "no child the first day");
                s.ware.families.get(0).lastBirth -= Families.BIRTH_GAP;
                Families.tick(level, data, s, List.of(t, t2));
                h.assertTrue(s.ware.families.get(0).kids.size() == 1, "a child is born a month on, with food to spare");
                Tribesperson child = (Tribesperson) level.getEntity(s.ware.families.get(0).kids.get(0));
                h.assertTrue(child != null && child.isBaby() && child.getMainHandItem().isEmpty() && child.getBbHeight() < t.getBbHeight() * 0.7
                        && !child.canWork(TribeRole.GATHERER) && !child.isArmed(), "the child is small, empty-handed and does no work");
                child.bornDay -= Families.GROW_DAYS;
                child.growUp(level);
                h.assertTrue(!child.isBaby() && child.role() != TribeRole.ELDER && s.ware.families.get(0).kids.isEmpty() && child.getBbHeight() >= t.getBbHeight() * 0.9,
                        "grown up after 60 days, with work of its own (" + child.role() + ")");
                Families.gone(t2);
                h.assertTrue(s.ware.families.size() == 1 && s.ware.families.get(0).b.isEmpty(), "one gone: the family goes on with the other");
                Neighbours.Settlement fam = Neighbours.Settlement.CODEC.parse(ops, Neighbours.Settlement.CODEC.encodeStart(ops, s).getOrThrow()).getOrThrow();
                h.assertTrue(fam.ware.families.size() == 1 && fam.ware.families.get(0).a.equals(s.ware.families.get(0).a), "families survive saving");
                child.discard();
                t2.discard();

                // bonus: every tribe is best at something, and its elders barter mostly in that
                java.util.Set<Tribe.Specialty> seen = java.util.EnumSet.noneOf(Tribe.Specialty.class);
                for (int i = 0; i < 300; i++) seen.add(Tribe.of(UUID.nameUUIDFromBytes(("craft" + i).getBytes())).specialty);
                h.assertTrue(seen.size() == Tribe.Specialty.values().length, "all six crafts turn up (" + seen + ")");
                for (Tribe.Specialty sp : Tribe.Specialty.values())
                    h.assertTrue(TribeSpecialties.offers(sp).size() >= TribeSpecialties.OWN_TRADERS
                            && TribeSpecialties.offers(sp).stream().noneMatch(o -> o.getResult().isEmpty()), sp + " has a full list of goods");
                Tribesperson elder = h.spawn(People.TRIBESPERSON.get(), mid.north(2));
                elder.setup(TribeRole.ELDER, s.centre, tribe, false);
                var own = TribeSpecialties.offers(Tribe.of(tribe).specialty);
                long known = elder.getOffers().stream().filter(o -> own.stream().anyMatch(x -> x.getResult().is(o.getResult().getItem()))).count();
                h.assertTrue(known >= TribeSpecialties.OWN, "the elder offers mostly their tribe's goods (" + known + " of " + elder.getOffers().size() + ")");
                elder.discard();
            } finally {
                data.settlements.remove(s);
                data.setDirty();
                level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(mid)).inflate(24))
                        .forEach(net.minecraft.world.entity.Entity::discard);
            }
            h.succeed();
        });
    }

    /** A tribe id that lags 0 ages behind the world (so its age is the world's). */
    private static UUID keenTribe(String name) {
        for (int i = 0; ; i++) {
            UUID id = UUID.nameUUIDFromBytes((name + i).getBytes());
            if (Tribe.of(id).ageLag() == 0) return id;
        }
    }

    /** Clears x, z in 0..size (relative) to a grass floor at y 0 with air above. */
    private static void floor(GameTestHelper h, int size, int height) {
        for (int x = 0; x <= size; x++) {
            for (int z = 0; z <= size; z++) {
                h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
                for (int y = 1; y <= height; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
            }
        }
    }

    /** Growing tribes phase 8: a camp with its palisade done builds the stage-4 village from its stores, paced over days. */
    private static void bigVillage(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            BlockPos mid = new BlockPos(8, 1, 8);
            for (int x = -16; x <= 32; x++)
                for (int z = -16; z <= 32; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
            BlockPos c = h.absolutePos(mid);
            Neighbours data = Neighbours.get(level);
            Neighbours.Settlement s = new Neighbours.Settlement(keenTribe("village"), c.east(60), c, Direction.EAST,
                    3, 0, false, List.of(), List.of(), 0, 0, List.of(), java.util.Optional.empty(), 0, List.of(),
                    java.util.Optional.of(Warehouse.fresh(net.minecraft.world.item.Items.OAK_LOG)));
            data.settlements.add(s);
            try {
                level.setBlock(c, Blocks.CAMPFIRE.defaultBlockState(), 3);
                BlockPos ring = c.east(2);
                level.setBlock(ring, com.mechanical.Mechanical.LOOSE_STONE.get().defaultBlockState(), 3);
                s.built.add(c.asLong());
                s.built.add(ring.asLong());
                BlockPos chest = c.west(4).north(2);
                level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
                s.ware.chest = java.util.Optional.of(chest);
                s.built.add(chest.asLong());
                int homes = Settlements.homeCount(s);
                Settlements.startBig(level, data, s);
                h.assertTrue(Settlements.building(s) && s.plan.size() > 800, "the village is planned: " + s.plan.size() + " blocks");
                List<Neighbours.Placement> plan = List.copyOf(s.plan);
                for (int k = 0; k < 2; k++) s.ware.add(level, s, s.ware.item(k, 60));
                h.assertTrue(Settlements.nextJob(level, s) != null, "the first day's work starts with the stores it has");
                s.step = Math.ceilDiv(plan.size(), Settlements.BIG_DAYS);
                h.assertTrue(Settlements.nextJob(level, s) == null, "no more than a day's share in a day");
                s.step = 0;
                for (int i = 0; s.stage == 3 && i < plan.size() * 3; i++) {
                    Neighbours.Placement p = s.plan.get(s.step);
                    int[] cost = Settlements.cost(p.state());
                    for (int k = 0; k < 3; k++) if (s.stock[k] < cost[k]) s.ware.add(level, s, s.ware.item(k, 64));
                    BlockPos inWay = Settlements.obstacleAt(level, s, p);
                    if (inWay != null) level.removeBlock(inWay, false);
                    Settlements.place(level, s, p, null);
                }
                h.assertTrue(s.stage == 4 && s.plan.isEmpty(), "the village stands: stage " + s.stage + ", " + s.step + " of " + s.plan.size());
                List<String> missing = plan.stream().filter(p -> !level.getBlockState(p.pos()).is(p.state().getBlock()))
                        .map(p -> p.state().getBlock() + " at " + p.pos().subtract(c).toShortString() + " is " + level.getBlockState(p.pos()).getBlock()).toList();
                h.assertTrue(missing.size() * 50 < plan.size(), missing.size() + " of " + plan.size() + " blocks missing: " + missing.stream().limit(12).toList());
                long pit = java.util.stream.IntStream.range(0, 4).filter(i -> level.getBlockState(StageFour.pitPart(
                        plan.getFirst().pos(), i)).getBlock() instanceof com.mechanical.FirePitBlock).count();
                h.assertTrue(pit == 4 && level.getBlockState(c).getBlock() instanceof com.mechanical.FirePitBlock, "the Fire Pit took the campfire's place");
                h.assertTrue(!(level.getBlockState(ring).getBlock() instanceof com.mechanical.RockBlock), "the old ring stones are gone");
                h.assertTrue(Settlements.radius(s) == StageFour.WALL_R && Settlements.homeCount(s) == homes + 2, "the land and the homes grew");
                h.assertTrue(Settlements.cap(s, 0) == 2 * Settlements.CAP[0], "twice the stores");
                BlockPos torch = s.built.stream().map(BlockPos::of).filter(p -> level.getBlockState(p).is(Blocks.WALL_TORCH)).findFirst().orElseThrow();
                level.setBlock(torch, com.mechanical.Mechanical.UNLIT_WALL_TORCH.get().defaultBlockState()
                        .setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, level.getBlockState(torch).getValue(net.minecraft.world.level.block.WallTorchBlock.FACING)), 2);
                // the plan's own burnt-out torch is lit again too
                for (int i = 0; i < 4; i++) {
                    Neighbours.Placement job = Settlements.nextJob(level, s);
                    if (job != null) Settlements.place(level, s, job, null);
                }
                h.assertTrue(level.getBlockState(torch).is(Blocks.WALL_TORCH), "a burnt-out torch is lit again");
                Neighbours.Settlement saved = Neighbours.Settlement.CODEC.parse(level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                        Neighbours.Settlement.CODEC.encodeStart(level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), s).getOrThrow()).getOrThrow();
                h.assertTrue(saved.ware.bigStart == s.ware.bigStart && saved.stage == 4, "the village survives saving");
                h.succeed();
            } finally {
                data.settlements.remove(s);
            }
        });
    }

    /** Growing tribes phase 9: a worldgen Tribe Camp and Tribe Village join the system, once, with their own homes. */
    private static void join(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            for (int x = -16; x <= 32; x++)
                for (int z = -16; z <= 32; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
            BlockPos c = h.absolutePos(new BlockPos(8, 1, 8));
            Neighbours data = Neighbours.get(level);
            UUID camp = keenTribe("joining camp"), town = keenTribe("joining village");
            try {
                level.setBlock(c, Blocks.CAMPFIRE.defaultBlockState(), 3);
                level.setBlock(c.east(2), com.mechanical.Mechanical.LOOSE_STONE.get().defaultBlockState(), 3);
                List<BlockPos> tents = List.of(c.north(5), c.south(5), c.west(5));
                Tribesperson t = h.spawn(People.TRIBESPERSON.get(), new BlockPos(9, 1, 9));
                t.setup(TribeRole.ELDER, c, camp, false);
                h.assertTrue(Settlements.join(t, tents), "the camp joins where its ground is loaded");
                Neighbours.Settlement s = data.settlement(camp);
                h.assertTrue(s != null && s.stage == 1 && s.ware != null && !Settlements.isVillage(s) && !s.plan.isEmpty(), "a Tribe Camp joins at stage 1");
                h.assertTrue(s.ware.chest.isPresent() && s.stock[0] > 0 && s.ware.food > 0, "with a chest of stores and food");
                h.assertTrue(Settlements.homeCount(s) == 3 && Settlements.homePos(level, s, 2).equals(c.west(5)), "its tents are its homes");
                h.assertTrue(s.built.contains(c.asLong()) && s.built.contains(c.east(2).asLong()), "the fire and its stones are its own");
                Settlements.join(t, tents);
                h.assertTrue(data.settlements.stream().filter(o -> o.tribe.equals(camp)).count() == 1, "only once");

                List<BlockPos> huts = List.of(c.north(12), c.south(12), c.west(12), c.east(12));
                Neighbours.Settlement v = Settlements.join(level, data, town, c, Direction.EAST, huts, true);
                h.assertTrue(v.stage == 3 && Settlements.isVillage(v) && Settlements.radius(v) == com.mechanical.worldgen.TribeVillageStructure.WALL_R,
                        "a Tribe Village joins as if its palisade were done");
                h.assertTrue(Settlements.homeCount(v) == 4, "its huts are its homes");
                Settlements.startBig(level, data, v);
                double far = v.plan.stream().mapToDouble(p -> Math.hypot(p.pos().getX() - c.getX(), p.pos().getZ() - c.getZ())).filter(d -> d > 3).min().orElse(0);
                h.assertTrue(far > com.mechanical.worldgen.TribeVillageStructure.WALL_R + 2 && v.plan.size() > 500
                                && v.plan.stream().noneMatch(p -> p.state().is(com.mechanical.Mechanical.FURRED_STRAW_BED.get())),
                        "stage 4 of a village is the Fire Pit and a wall outside its palisade: nearest " + far + ", " + v.plan.size() + " blocks");
                var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
                Neighbours.Settlement saved = Neighbours.Settlement.CODEC.parse(ops, Neighbours.Settlement.CODEC.encodeStart(ops, v).getOrThrow()).getOrThrow();
                h.assertTrue(saved.ware.village && saved.ware.homes.equals(huts), "village and homes survive saving");
                t.discard();
                h.succeed();
            } finally {
                data.settlements.removeIf(o -> o.tribe.equals(camp) || o.tribe.equals(town));
            }
        });
    }

    /** Growing tribes phase 10: NPC tribes start by temperament and grow friendlier with every visit, out of sight too. */
    private static void relations(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            Neighbours data = Neighbours.get(level);
            BlockPos c = h.absolutePos(new BlockPos(8, 1, 8));
            Tribe.Temperament peace = Tribe.Temperament.PEACEFUL, raid = Tribe.Temperament.RAIDERS, wary = Tribe.Temperament.WARY;
            h.assertTrue(Relations.start(peace, Tribe.Temperament.TRADERS) == 20 && Relations.start(raid, peace) == -10
                    && Relations.start(peace, raid) == -10 && Relations.start(wary, peace) == 0 && Relations.start(raid, raid) == 0, "starting relations");
            UUID one = keenTribe("relations one"), two = keenTribe("relations two"), old = keenTribe("relations old");
            // far past any loaded ground, so the visit counts without a walker
            Neighbours.Settlement a = camp(one, c.offset(5000, 0, 5000), true), b = camp(two, c.offset(5300, 0, 5000), true),
                    before = camp(old, c.offset(5100, 0, 5000), false);
            try {
                data.settlements.addAll(List.of(a, b, before));
                h.assertTrue(Relations.of(data, a).equals(List.of(b)), "only growing tribes within range, not the old camp");
                int from = Relations.get(data, a, b);
                Relations.befriend(level, data, a, b, Relations.VISIT_GAIN);
                h.assertTrue(Relations.get(data, b, a) == from + Relations.VISIT_GAIN, "a visit counts for both");
                data.settlements.remove(before);
                Settlements.errand(level, data, a, List.of(), level.getGameTime());
                h.assertTrue(Relations.get(data, a, b) == from + 2 * Relations.VISIT_GAIN, "an unseen visit counts too");
                Relations.befriend(level, data, a, b, 500);
                h.assertTrue(Relations.get(data, a, b) == Tribe.MAX, "never past the top");
                Relations.forget(data, b);
                h.assertTrue(Relations.get(data, a, b) == from, "a gone camp is forgotten");
                h.succeed();
            } finally {
                Relations.forget(data, a);
                data.settlements.removeAll(List.of(a, b, before));
            }
        });
    }

    /** Growing tribes phase 11: a trader per six people; the camp's own caravan carries its spare stores to players and friends. */
    private static void ownCaravans(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            for (int x = -16; x <= 32; x++)
                for (int z = -16; z <= 32; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
            Neighbours data = Neighbours.get(level);
            BlockPos c = h.absolutePos(new BlockPos(8, 1, 8));
            UUID home = keenTribe("caravan home"), far = keenTribe("caravan friend");
            Neighbours.Settlement a = camp(home, c.offset(0, 0, 60), true), b = camp(far, c.offset(300, 0, 60), true); // within trading range, out of sight
            List<Tribesperson> folk = new java.util.ArrayList<>();
            try {
                data.settlements.addAll(List.of(a, b));
                for (int i = 0; i < 12; i++) {
                    Tribesperson t = h.spawn(People.TRIBESPERSON.get(), new BlockPos(3 + i % 6, 1, 3 + i / 6));
                    t.setup(i == 0 ? TribeRole.ELDER : TribeRole.GATHERER, c, home, false);
                    t.setNoAi(true);
                    folk.add(t);
                }
                for (int i = 0; i < 4; i++) Settlements.nameTraders(folk);
                List<Tribesperson> traders = folk.stream().filter(t -> t.campTrader).toList();
                h.assertTrue(traders.size() == 2 && traders.stream().allMatch(t -> t.barters() && t.role() == TribeRole.GATHERER),
                        "twelve people have two traders besides the elder: " + traders.size());
                folk.forEach(Tribesperson::discard);

                for (int k = 0; k < 3; k++) a.ware.add(level, a, a.ware.item(k, 100));
                int wood = a.stock[0];
                h.assertTrue(TribeCaravans.lots(a, 0) == TribeCaravans.MAX_LOTS, "plenty to spare");
                h.assertTrue(TribeCaravans.visitPlayers(level, a, c), "a caravan sets out");
                Tribesperson leader = level.getEntitiesOfClass(Tribesperson.class, new net.minecraft.world.phys.AABB(c).inflate(64),
                        t -> home.equals(t.group()) && t.role() == TribeRole.TRADER).getFirst();
                h.assertTrue(leader.caravanKind() == null && leader.colour() == Tribe.of(home).baseColour().getId() && leader.stock != null,
                        "in the tribe's name and colours");
                h.assertTrue(leader.stock.deals.stream().filter(CaravanTrade.Deal::sale).count() == 3
                        && a.stock[0] == wood - TribeCaravans.MAX_LOTS * TribeCaravans.LOT[0], "it sells what left the stores: " + a.stock[0]);
                Caravans.leaveAll(level.getEntitiesOfClass(Tribesperson.class, new net.minecraft.world.phys.AABB(c).inflate(64),
                        t -> home.equals(t.group()) && t.role() == TribeRole.HANDLER).getFirst());

                a.ware.take(level, a, a.stock.clone());
                a.ware.add(level, a, a.ware.item(0, 100));
                for (int k = 1; k < 3; k++) b.ware.add(level, b, b.ware.item(k, 100));
                int had = a.stock[0], stone = a.stock[1], hides = a.stock[2], from = Relations.get(data, a, b);
                TribeCaravans.exchange(level, data, a, b);
                h.assertTrue(a.stock[0] < had && b.stock[0] > 0, "the friend got wood");
                h.assertTrue(a.stock[1] + a.stock[2] > stone + hides, "and something came back");
                h.assertTrue(Relations.get(data, a, b) == from + TribeCaravans.GAIN, "trade makes better friends");
                var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
                a.ware.nextCaravan = 1234;
                Neighbours.Settlement saved = Neighbours.Settlement.CODEC.parse(ops, Neighbours.Settlement.CODEC.encodeStart(ops, a).getOrThrow()).getOrThrow();
                h.assertTrue(saved.ware.nextCaravan == 1234, "the next caravan survives saving");
                h.succeed();
            } finally {
                folk.forEach(Tribesperson::discard);
                Relations.forget(data, a);
                data.settlements.removeAll(List.of(a, b));
            }
        });
    }

    /** Growing tribes phase 12: a good friend hires a camp's Hunter by the day; he follows, hunts for them and goes home. */
    private static void hire(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            for (int x = -4; x <= 20; x++)
                for (int z = -4; z <= 20; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
            Neighbours data = Neighbours.get(level);
            BlockPos c = h.absolutePos(new BlockPos(8, 1, 8));
            UUID id = keenTribe("hunter hire");
            Neighbours.Settlement s = camp(id, c, true);
            List<Tribesperson> folk = new java.util.ArrayList<>();
            try {
                data.settlements.add(s);
                for (TribeRole role : new TribeRole[] {TribeRole.ELDER, TribeRole.HUNTER}) {
                    Tribesperson t = h.spawn(People.TRIBESPERSON.get(), new BlockPos(8 + folk.size() * 2, 1, 8));
                    t.setup(role, c, id, false);
                    t.setNoAi(true);
                    folk.add(t);
                }
                Tribesperson elder = folk.get(0), hunter = folk.get(1);
                net.minecraft.world.entity.player.Player p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                p.setPos(elder.position());
                ItemStack own = hunter.getMainHandItem().copy();
                h.assertTrue(!HiredHunter.offered(p, elder) && HiredHunter.hire(p, elder) == null, "not to a stranger");
                Tribe.of(id).addReputation(p, HiredHunter.REP - Tribe.of(id).reputation(p));
                h.assertTrue(HiredHunter.offered(p, elder) && HiredHunter.hire(p, elder) == null, "not without coins");
                p.getInventory().add(new ItemStack(com.mechanical.Coins.SILVER_COIN.get(), 6));
                h.assertTrue(HiredHunter.hire(p, elder) == hunter && p.getUUID().equals(hunter.employer), "hired");
                h.assertTrue(com.mechanical.Coins.worth(p) == 4 * com.mechanical.Coins.SILVER
                        && hunter.getMainHandItem().is(com.mechanical.Mechanical.CRUDE_BOW.get()), "for two silver, bow in hand");
                h.assertTrue(HiredHunter.hire(p, elder) == null, "one at a time");
                h.assertTrue(!HiredHunter.extend(p, hunter), "no second day before the first is out");
                h.assertTrue(!hunter.curfew(), "no curfew while hired");

                p.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(18, 1, 18))));
                h.assertTrue(HiredHunter.catchUp(hunter, p) && hunter.distanceToSqr(p) < 6 * 6, "he catches up");
                var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
                hunter.saveWithoutId(out);
                Tribesperson back = People.TRIBESPERSON.get().create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                back.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
                h.assertTrue(p.getUUID().equals(back.employer) && back.hiredUntil == hunter.hiredUntil && back.ownWeapon.is(own.getItem()), "the hire survives saving");

                long late = hunter.hiredUntil + 1;
                HiredHunter.tick(hunter, p, late);
                h.assertTrue(hunter.askedAt == late && hunter.employer != null, "he asks when the day is out");
                hunter.hiredUntil = level.getGameTime(); // the day really is out
                h.assertTrue(HiredHunter.extend(p, hunter) && hunter.askedAt < 0, "another day for two more");
                hunter.hiredUntil = level.getGameTime();
                HiredHunter.tick(hunter, p, level.getGameTime() + 1);
                HiredHunter.tick(hunter, p, level.getGameTime() + 2 + HiredHunter.ASK_WAIT);
                h.assertTrue(hunter.employer == null && hunter.errand != null && hunter.getMainHandItem().is(own.getItem()), "unanswered, he goes home with his own weapon");
                h.assertTrue(com.mechanical.Coins.worth(p) == 2 * com.mechanical.Coins.SILVER, "and nothing more is taken");
                hunter.errand = null;
                h.assertTrue(HiredHunter.hire(p, elder) == hunter, "he can be hired again");
                h.succeed();
            } finally {
                folk.forEach(Tribesperson::discard);
                data.settlements.remove(s);
            }
        });
    }

    private static Neighbours.Settlement camp(UUID tribe, BlockPos at, boolean growing) {
        return new Neighbours.Settlement(tribe, at, at, Direction.EAST, 1, 0, false, List.of(), List.of(), 0, 0, List.of(),
                java.util.Optional.empty(), 0, List.of(), growing
                ? java.util.Optional.of(Warehouse.fresh(net.minecraft.world.item.Items.OAK_LOG)) : java.util.Optional.empty());
    }

    private static void rebuild(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            var server = level.getServer();
            // layouts of every age: the gate stays open, each age has its own buildings
            BlockPos origin = new BlockPos(0, 64, 0);
            int wall = com.mechanical.worldgen.TribeVillageStructure.WALL_R;
            for (ClimateZone zone : ClimateZone.values()) {
                for (long seed = 0; seed < 16; seed++) {
                    var stone = com.mechanical.worldgen.TribeVillageStructure.plan(seed * 7919, origin, zone, 0);
                    for (int age = 1; age <= 2; age++) {
                        var plan = com.mechanical.worldgen.TribeVillageStructure.plan(seed * 7919, origin, zone, age);
                        double a = com.mechanical.worldgen.TribeVillageStructure.gateAngle(seed * 7919);
                        for (int r = wall - 1; r <= wall + 1; r++) {
                            BlockPos g = origin.offset((int) Math.round(Math.cos(a) * r), 0, (int) Math.round(Math.sin(a) * r));
                            for (int y = 0; y < 3; y++)
                                h.assertTrue(!plan.containsKey(g.above(y)), zone + " age " + age + " village " + seed + ": the gate is blocked at " + g.above(y));
                        }
                        java.util.Set<Block> seen = new java.util.HashSet<>();
                        for (BlockState b : plan.values()) {
                            seen.add(b.getBlock());
                            if (b.getBlock() instanceof LeavesBlock) h.assertTrue(b.getValue(LeavesBlock.PERSISTENT), zone + ": roof leaves must not decay");
                        }
                        h.assertTrue(seen.contains(Mechanical.KILN.get()) && seen.contains(com.mechanical.Farming.QUERN.get()) && !seen.contains(Blocks.BONE_BLOCK), zone + " age " + age + ": kiln and quern, no bone huts: " + seen);
                        if (zone == ClimateZone.TEMPERATE) h.assertTrue(seen.contains(Blocks.PACKED_MUD) && seen.contains(Blocks.HAY_BLOCK), "temperate: daub and thatch");
                        if (zone == ClimateZone.COLD) h.assertFalse(seen.contains(Blocks.HAY_BLOCK) || seen.contains(Blocks.OAK_LOG), "no hay or oak in the cold");
                        h.assertTrue(age < 2 || seen.contains(com.mechanical.Ironworking.BRONZE_ANVIL.get()) && seen.contains(com.mechanical.Smelting.FURNACE_BRICKS.get()),
                                zone + ": an Iron Age village has a smith");
                        h.assertTrue(AgeRebuild.diff(stone, plan, origin.getY()).size() > 100, zone + " age " + age + ": hardly changes");
                    }
                    h.assertTrue(AgeRebuild.diff(stone, stone, origin.getY()).isEmpty(), "the same age changes nothing");
                }
            }

            int before = com.mechanical.WorldAge.of(server);
            try {
                // a Stone Age village (temperate) whose tribe reaches the Bronze Age, swapped at once (no player near)
                int size = 2 * com.mechanical.worldgen.TribeVillageStructure.HALF + 2;
                floor(h, size, 14);
                BlockPos centre = h.absolutePos(new BlockPos(size / 2, 1, size / 2));
                long seed = 0;
                while (Tribe.of(com.mechanical.worldgen.TribeVillageStructure.tribeOf(seed)).ageLag() != 0) seed++;
                var stone = com.mechanical.worldgen.TribeVillageStructure.plan(seed, centre, ClimateZone.TEMPERATE, 0);
                var bronze = com.mechanical.worldgen.TribeVillageStructure.plan(seed, centre, ClimateZone.TEMPERATE, 1);
                stone.forEach((p, st) -> level.setBlock(p, st, Block.UPDATE_CLIENTS));
                // a player's blocks: one in place of a tribe block that goes, one on a spot the Bronze village wants
                BlockPos gone = stone.keySet().stream().filter(p -> !bronze.containsKey(p) && p.getY() > centre.getY()).findFirst().orElseThrow();
                BlockPos wanted = bronze.keySet().stream().filter(p -> !stone.containsKey(p) && p.getY() >= centre.getY()).findFirst().orElseThrow();
                level.setBlock(gone, Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(wanted, Blocks.DIAMOND_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                AgeRebuild.Village v = new AgeRebuild.Village(centre, seed, ClimateZone.TEMPERATE.ordinal(), 0, List.of());
                com.mechanical.WorldAge.set(server, 1);
                h.assertTrue(AgeRebuild.update(level, v), "the village was not rebuilt");
                h.assertTrue(v.age == 1 && v.jobs.isEmpty(), "the village should stand in the Bronze Age, done: age " + v.age + ", " + v.jobs.size() + " jobs left");
                h.assertTrue(level.getBlockState(gone).is(Blocks.GOLD_BLOCK) && level.getBlockState(wanted).is(Blocks.DIAMOND_BLOCK), "a player's blocks were touched");
                for (var e : bronze.entrySet()) {
                    if (e.getKey().equals(wanted)) continue;
                    BlockState now = level.getBlockState(e.getKey());
                    h.assertTrue(now.getBlock() == e.getValue().getBlock(), "village: " + e.getValue() + " at " + h.relativePos(e.getKey()) + " is " + now);
                }
                for (var p : stone.keySet()) {
                    if (!bronze.containsKey(p) && !p.equals(gone) && p.getY() >= centre.getY())
                        h.assertTrue(level.getBlockState(p).isAir(), "village: the old " + stone.get(p) + " at " + h.relativePos(p) + " still stands");
                }
                h.assertFalse(AgeRebuild.update(level, v), "the village was rebuilt twice");

                // a camp built in the Stone Age (all three stages): its tents become huts with a kiln, once
                floor(h, size, 14);
                int R = Settlements.PALISADE_R + 2;
                BlockPos mid = new BlockPos(size / 2, 1, size / 2);
                com.mechanical.WorldAge.set(server, 0);
                Neighbours.Settlement s = new Neighbours.Settlement(keenTribe("rebuild"), h.absolutePos(mid.east(60)), h.absolutePos(mid), Direction.EAST,
                        0, 0, false, List.of(), List.of(), 0, 0, List.of(), java.util.Optional.empty(), 0, List.of(), java.util.Optional.empty());
                java.util.Arrays.fill(s.stock, 999);
                ClimateZone zone = ClimateZone.of(level.getBiome(s.centre));
                java.util.Set<BlockPos> palisade = new java.util.HashSet<>();
                for (int stage = 1; stage <= 3; stage++) {
                    List<Neighbours.Placement> plan = Settlements.plan(level, s, stage, zone);
                    for (Neighbours.Placement p : plan) Settlements.place(level, s, p, null);
                    if (stage == 3) plan.forEach(p -> palisade.add(p.pos()));
                }
                s.stage = 3;
                // a player took a block of the first shelter (east gate: it stands 5 south of the fire) and put their own there
                BlockPos ridge = s.built.stream().map(BlockPos::of).filter(p -> p.getY() == s.centre.getY() + 1 && Math.abs(p.getX() - s.centre.getX()) <= 1
                        && Math.abs(p.getZ() - s.centre.getZ() - 5) <= 1).findFirst().orElseThrow();
                s.built.remove(Long.valueOf(ridge.asLong()));
                level.setBlock(ridge, Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                h.assertFalse(AgeRebuild.update(level, s), "a Stone Age camp in the Stone Age was rebuilt");
                com.mechanical.WorldAge.set(server, 1);
                h.assertTrue(AgeRebuild.update(level, s), "the camp was not rebuilt");
                h.assertTrue(s.age == 1 && s.rebuild.isEmpty(), "the camp should stand in the Bronze Age, done: age " + s.age + ", " + s.rebuild.size() + " jobs left");
                h.assertTrue(level.getBlockState(ridge).is(Blocks.GOLD_BLOCK), "the player's block was touched");
                int kilns = 0, huts = 0, tents = 0;
                for (int x = -R; x <= R; x++) {
                    for (int z = -R; z <= R; z++) {
                        for (int y = 0; y <= 4; y++) {
                            BlockState b = level.getBlockState(s.centre.offset(x, y, z));
                            if (b.is(Mechanical.KILN.get())) kilns++;
                            if (b.is(Blocks.PACKED_MUD) || b.is(Blocks.MUD_BRICKS) || b.is(Blocks.BAMBOO_BLOCK)) huts++;
                            if (b.getBlock() instanceof HideTentBlock || b.getBlock() instanceof HideTentBlock.Ridge || b.is(People.HIDE_CANVAS.get())) tents++;
                        }
                    }
                }
                h.assertTrue(kilns == 2 && huts > 10 && tents == 0, "camp in the Bronze Age: kiln halves " + kilns + ", hut walls " + huts + ", tent pieces left " + tents);
                h.assertTrue(level.getBlockState(s.centre).is(Blocks.CAMPFIRE), "the camp's fire went");
                for (BlockPos p : palisade) h.assertTrue(!level.getBlockState(p).isAir(), "the palisade lost a block at " + h.relativePos(p));
                h.assertFalse(AgeRebuild.update(level, s), "the camp was rebuilt twice");
            } finally {
                com.mechanical.WorldAge.set(server, before);
            }
            h.succeed();
        });
    }

    private static void caravan(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            BlockPos at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, h.absolutePos(new BlockPos(10, 1, 10)));
            var vanilla = net.minecraft.world.entity.EntityTypes.WANDERING_TRADER.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            vanilla.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            h.assertFalse(level.addFreshEntity(vanilla), "the Wandering Trader joined the world");
            // it sets out Caravans.ARRIVE_DIST away and walks in
            net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(at).inflate(Caravans.ARRIVE_DIST + 8);
            Tribesperson trader = level.getEntitiesOfClass(Tribesperson.class, box, t -> t.role() == TribeRole.TRADER && t.stock != null).stream().findFirst().orElse(null);
            h.assertTrue(trader != null, "no caravan came in the trader's place");
            List<Tribesperson> people = level.getEntitiesOfClass(Tribesperson.class, box, trader::inGroup);
            h.assertTrue(people.stream().allMatch(t -> t.caravanPhase == Caravans.ARRIVING),
                    "the caravan walks in");
            h.assertTrue(people.size() >= 4 && people.size() <= 5 && people.stream().allMatch(trader::inGroup), "caravan of 4-5 of one tribe, got " + people.size());
            h.assertTrue(trader.tribe().temperament == Tribe.Temperament.TRADERS, "a caravan is of a trading tribe");
            h.assertTrue(trader.stock != null && TraderKinds.get(trader.stock.kind) != null, "the caravan is of a kind, with goods");
            Tribesperson handler = people.stream().filter(t -> t.role() == TribeRole.HANDLER).findFirst().orElse(null);
            h.assertTrue(handler != null, "a handler holds the animals");
            List<net.minecraft.world.entity.animal.equine.AbstractHorse> horses = level.getEntitiesOfClass(
                    net.minecraft.world.entity.animal.equine.AbstractHorse.class, box, x -> x.getLeashHolder() == handler);
            h.assertTrue(!horses.isEmpty() && horses.size() <= 2, "1-2 animals led by the handler, got " + horses.size());
            // a trophy cart (forced, behind a horse of its own): big game, the caravan's property, its products on sale
            var horse = com.mechanical.wildlife.Wildlife.TAME_HORSE.get().create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            horse.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(at).add(0, 0, 6));
            horse.setTamed(true);
            level.addFreshEntity(horse);
            horse.setLeashedTo(handler, true);
            com.mechanical.CartEntity cart = com.mechanical.Carting.CART.get().create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            cart.setPos(horse.position().add(0, 0, 2));
            cart.hitchCaravan(horse, false);
            level.addFreshEntity(cart);
            com.mechanical.CarcassEntity body = Caravans.trophy(level, cart, trader, level.getRandom());
            h.assertTrue(body != null && body.getVehicle() == cart && Caravans.TROPHIES.stream().anyMatch(t -> t.get() == body.animal()),
                    "the caravan's carcass is a trophy animal on its cart");
            h.assertTrue(body.isPrepared() && body.isCaravanProperty(), "the trophy is the caravan's property");
            net.minecraft.world.entity.player.Player thief = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            thief.setPos(body.position());
            thief.setShiftKeyDown(true);
            body.interact(thief, net.minecraft.world.InteractionHand.MAIN_HAND, body.position());
            h.assertTrue(body.haulerId() < 0 && body.getVehicle() == cart, "a player can't take the caravan's carcass");
            thief.setShiftKeyDown(false);
            thief.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.mechanical.Mechanical.FLINT_KNIFE.get()));
            h.assertTrue(body.interact(thief, net.minecraft.world.InteractionHand.MAIN_HAND, body.position()) == net.minecraft.world.InteractionResult.FAIL
                    && !thief.isUsingItem(), "a player can't butcher the caravan's carcass");
            h.assertTrue(trader.isAngryAt(thief), "trying angers the caravan as theft");
            var meat = com.mechanical.Butchery.yieldFor(body.animal()).meat().get();
            var goods = trader.stock.deals.stream().filter(d -> d.sale() && d.stock() == 1).toList();
            h.assertTrue(goods.size() >= 2 && goods.stream().anyMatch(d -> d.goods().is(meat)), "the leader sells the trophy's products, got " + goods.size());
            cart.getPassengers().forEach(net.minecraft.world.entity.Entity::discard);
            cart.discard();
            horse.discard();
            h.runAfterDelay(100, () -> guarded(h, () -> {
                List<com.mechanical.TravoisEntity> beds = level.getEntitiesOfClass(com.mechanical.TravoisEntity.class, box.inflate(16), b -> Caravans.owner(b) == handler);
                h.assertTrue(beds.size() == 1, "one cart or wagon, got " + beds.size());
                com.mechanical.TravoisEntity bed = beds.get(0);
                h.assertTrue(bed instanceof com.mechanical.WagonEntity w ? w.isCaravan() && horses.stream().allMatch(w::inTeam)
                        : ((com.mechanical.CartEntity) bed).isCaravan() && horses.contains(bed.harness()), "the caravan's cart or wagon is still hitched");
                List<Tribesperson> all = level.getEntitiesOfClass(Tribesperson.class, box.inflate(16), t -> t.inGroup(trader));
                all.forEach(Caravans::leave);
                h.assertTrue(beds.stream().allMatch(com.mechanical.TravoisEntity::isRemoved)
                        && horses.stream().allMatch(x -> x.isRemoved()), "carts and horses leave with the caravan");
                h.succeed();
            }));
        });
    }

    private static void settle(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            Neighbours data = Neighbours.get(level);
            BlockPos fire = h.absolutePos(new BlockPos(10, 1, 10));
            UUID wary = null;
            for (int i = 0; wary == null; i++) {
                UUID id = UUID.nameUUIDFromBytes(("settle" + i).getBytes());
                if (Tribe.of(id).temperament == Tribe.Temperament.WARY) wary = id; // starts below 0: never settles by chance
            }
            final UUID tribe = wary;
            Neighbours.CampInfo info = new Neighbours.CampInfo(fire, Long.MAX_VALUE, List.of(), -1, 0);
            data.camps.add(info);
            List<Neighbours.Visit> mine = new java.util.ArrayList<>();
            try {
                h.assertTrue(Settlements.canSettleNear(data, info, level.getGameTime()), "nobody has settled by the test camp");
                Neighbours.Visit v = null;
                for (int night = 1; night <= TribeVisits.SURE_SETTLE; night++) {
                    v = new Neighbours.Visit(UUID.randomUUID(), tribe, fire, fire, fire, Neighbours.Visit.STAYING, level.getGameTime(), 0, true, java.util.Optional.empty(), 0);
                    data.visits.add(v);
                    mine.add(v);
                    Tribesperson leader = h.spawn(People.TRIBESPERSON.get(), new BlockPos(12, 1, 10));
                    leader.setup(TribeRole.ELDER, null, tribe, true);
                    h.assertTrue(leader.getMainHandItem().is(com.mechanical.Mechanical.ELDERS_STAFF.get()), "the elder carries an Elder's Staff");
                    leader.visit = v.id;
                    TribeVisits.dawn(level, data, v, leader, List.of(leader), level.getGameTime());
                    if (night < TribeVisits.SURE_SETTLE) {
                        h.assertTrue(v.state == Neighbours.Visit.LEAVING && info.stays == night, "night " + night + ": they leave and are counted (stays " + info.stays + ")");
                        data.visits.remove(v);
                    }
                }
                final Neighbours.Visit seeking = v;
                h.assertTrue(info.stays == 0, "the 4th band settles: the count starts over (got " + info.stays + ")");
                Neighbours.Settlement founded = data.settlement(tribe);
                if (founded != null) { // a site was at hand (not in the test world as a rule): founded at once
                    data.settlements.remove(founded);
                    h.assertFalse(data.visits.contains(seeking), "a band that settled is no longer visiting");
                } else {
                    h.assertTrue(seeking.state == Neighbours.Visit.SEEKING, "no site at hand: the band looks for one (state " + seeking.state + ")");
                    h.assertTrue(data.visitAt(fire) == null, "a band looking for land lets other bands visit");
                    h.assertFalse(Settlements.canSettleNear(data, info, level.getGameTime()), "nobody else settles while a band looks for land");
                    Tribesperson leader = level.getEntitiesOfClass(Tribesperson.class, new net.minecraft.world.phys.AABB(fire).inflate(8),
                            t -> t.isLeader() && seeking.id.equals(t.visit)).get(0);
                    TribeVisits.seek(level, data, seeking, leader, List.of(leader), level.getGameTime() + 6000);
                    h.assertTrue(seeking.state == Neighbours.Visit.SEEKING || data.settlement(tribe) != null, "a seeking band goes on looking");
                    h.assertTrue(seeking.since == level.getGameTime() + 6000, "a seeking band is seen while about, so it is never forgotten");
                    // saved and loaded: still seeking, same spot and tries; the camp keeps its count
                    seeking.tries = 7;
                    info.stays = 2;
                    var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
                    Neighbours.Visit back = Neighbours.Visit.CODEC.parse(ops, Neighbours.Visit.CODEC.encodeStart(ops, seeking).getOrThrow()).getOrThrow();
                    Neighbours.CampInfo backInfo = Neighbours.CampInfo.CODEC.parse(ops, Neighbours.CampInfo.CODEC.encodeStart(ops, info).getOrThrow()).getOrThrow();
                    h.assertTrue(back.state == Neighbours.Visit.SEEKING && back.tries == 7 && back.fire.equals(seeking.fire), "a seeking band survives a restart");
                    h.assertTrue(backInfo.stays == 2, "the camp's count survives a restart");
                    Neighbours.Settlement extra = data.settlement(tribe);
                    if (extra != null) data.settlements.remove(extra);
                }
            } finally {
                data.visits.removeAll(mine);
                data.camps.remove(info);
                data.setDirty();
                level.getEntitiesOfClass(Tribesperson.class, new net.minecraft.world.phys.AABB(fire).inflate(16)).forEach(Tribesperson::discard);
                level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(fire).inflate(16))
                        .forEach(net.minecraft.world.entity.Entity::discard);
            }
            h.succeed();
        });
    }

    private static void miner(GameTestHelper h) {
        guarded(h, () -> {
            ServerLevel level = h.getLevel();
            var server = level.getServer();
            h.setBlock(new BlockPos(5, 1, 5), Blocks.CAMPFIRE.defaultBlockState());
            Tribesperson miner = People.MINER.get().spawn(level, h.absolutePos(new BlockPos(7, 1, 5)), net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE);
            h.assertTrue(miner != null && miner.role() == TribeRole.MINER, "the egg makes a Miner");
            h.assertTrue(h.absolutePos(new BlockPos(5, 1, 5)).equals(miner.home()), "he lives at the campfire nearby");
            h.assertTrue(miner.tribe().temperament == Tribe.Temperament.TRADERS && miner.skin() % 2 == 0, "a man of a trading tribe");
            h.assertTrue(miner.getMainHandItem().is(net.minecraft.tags.ItemTags.PICKAXES) && miner.getOffhandItem().is(net.minecraft.world.item.Items.TORCH),
                    "he holds a pickaxe and a torch");
            h.assertFalse(miner.isArmed(), "a pickaxe is no weapon: he flees monsters");
            h.assertTrue(miner.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty(), "no banner");
            int before = com.mechanical.WorldAge.of(server);
            try {
                for (int age : new int[] {com.mechanical.WorldAge.STONE, com.mechanical.WorldAge.IRON}) {
                    com.mechanical.WorldAge.set(server, age);
                    Tribesperson m = People.MINER.get().spawn(level, h.absolutePos(new BlockPos(9, 1, 9)), net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE);
                    boolean coins = m.age() > com.mechanical.WorldAge.STONE;
                    h.assertTrue(age == com.mechanical.WorldAge.STONE ? !coins : coins, "his tribe's age follows the world (age " + age + ")");
                    var offers = m.getOffers();
                    var tin = offers.stream().filter(o -> o.getResult().is(com.mechanical.BronzeOres.CASSITERITE.get())).findFirst().orElse(null);
                    h.assertTrue(tin != null, "with no tin about he sells Cassiterite");
                    h.assertTrue(Caravans.isCoin(tin.getBaseCostA()) == coins, "tin for " + (coins ? "coins" : "barter") + ", got " + tin.getBaseCostA());
                    h.assertTrue(offers.stream().anyMatch(o -> o.getResult().is(net.minecraft.world.item.Items.TORCH) && !o.getBaseCostA().is(net.minecraft.world.item.Items.RAW_COPPER)),
                            "he sells torches");
                    var copper = offers.stream().filter(o -> o.getBaseCostA().is(net.minecraft.world.item.Items.RAW_COPPER)).findFirst().orElse(null);
                    h.assertTrue(copper != null && (coins ? copper.getResult().is(com.mechanical.Coins.COPPER_COIN.get()) : copper.getResult().is(net.minecraft.world.item.Items.TORCH)),
                            "he buys raw copper");
                    h.assertTrue(offers.stream().anyMatch(o -> o.getBaseCostA().is(net.minecraft.world.item.Items.COBBLESTONE)), "he buys stone");
                    m.discard();
                }
            } finally {
                com.mechanical.WorldAge.set(server, before);
            }
            h.succeed();
        });
    }

    private static void swim(GameTestHelper h) {
        guarded(h, () -> {
            // a pool 3 deep and 24 long, walled in too high to climb out
            floor(h, 28, 6);
            for (int x = 1; x <= 26; x++) {
                for (int z = 1; z <= 9; z++) {
                    boolean wall = x == 1 || x == 26 || z == 1 || z == 9;
                    for (int y = 1; y <= 5; y++) h.setBlock(new BlockPos(x, y, z), wall ? Blocks.STONE.defaultBlockState() : y <= 3 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
            // the test area's own chunks may not tick entities: keep the pool's chunks loaded and ticking meanwhile
            ServerLevel level = h.getLevel();
            BlockPos lo = h.absolutePos(new BlockPos(0, 0, 0)), hi = h.absolutePos(new BlockPos(28, 0, 10));
            List<net.minecraft.world.level.ChunkPos> forced = new java.util.ArrayList<>();
            for (int cx = Math.min(lo.getX(), hi.getX()) >> 4; cx <= Math.max(lo.getX(), hi.getX()) >> 4; cx++)
                for (int cz = Math.min(lo.getZ(), hi.getZ()) >> 4; cz <= Math.max(lo.getZ(), hi.getZ()) >> 4; cz++)
                    if (level.setChunkForced(cx, cz, true)) forced.add(new net.minecraft.world.level.ChunkPos(cx, cz));
            Runnable unforce = () -> forced.forEach(c -> level.setChunkForced(c.x(), c.z(), false));
            Tribesperson t = h.spawn(People.TRIBESPERSON.get(), new BlockPos(3, 2, 5));
            t.setup(TribeRole.GATHERER, null, UUID.randomUUID(), false);
            BlockPos target = h.absolutePos(new BlockPos(24, 3, 5));
            double startX = t.getX();
            boolean[] swamPose = {false};
            boolean[] done = {false};
            h.onEachTick(() -> {
                if (done[0] || t.tickCount == 0) return; // its chunk may start ticking late
                // its own goals (a stroll, a look round) may take over the navigation now and then: keep it on the swim
                if (t.getNavigation().isDone() || !target.equals(t.getNavigation().getTargetPos())) t.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.8);
                if (t.getPose() == net.minecraft.world.entity.Pose.SWIMMING) swamPose[0] = true;
                if (t.tickCount < 140) return;
                done[0] = true;
                unforce.run();
                guarded(h, () -> {
                    double moved = t.getX() - startX;
                    h.assertTrue(moved >= 8, "swam only " + String.format("%.1f", moved) + " blocks in 7 s (at " + h.relativeVec(t.position()) + ", pose " + t.getPose()
                            + ", path " + t.getNavigation().getPath() + ", in water " + t.isInWater() + ")");
                    h.assertTrue(swamPose[0], "never in the swimming pose");
                    h.assertTrue(t.getAirSupply() >= t.getMaxAirSupply() - 20, "kept its head above water (air " + t.getAirSupply() + ")");
                    t.discard();
                    h.succeed();
                });
            });
        });
    }

    private TribeTest() {}
}
