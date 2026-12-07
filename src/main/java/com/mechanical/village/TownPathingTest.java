package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Townsfolk find ways longer than vanilla's 48 blocks, a worker gets in through the storehouse door, and nobody is shut in. */
@EventBusSubscriber(modid = MODID)
public final class TownPathingTest {
    private static final Identifier LONG = Identifier.fromNamespaceAndPath(MODID, "town_long_way");
    private static final Identifier STEP = Identifier.fromNamespaceAndPath(MODID, "town_doorstep");
    private static final Identifier MINER = Identifier.fromNamespaceAndPath(MODID, "town_miner_ground");
    private static final Identifier SIDE = Identifier.fromNamespaceAndPath(MODID, "town_door_from_the_side");
    private static final Identifier DOOR = Identifier.fromNamespaceAndPath(MODID, "town_worker_door");

    @SubscribeEvent
    static void functions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, LONG, () -> TownPathingTest::longWay);
        event.register(Registries.TEST_FUNCTION, DOOR, () -> TownPathingTest::workerDoor);
        event.register(Registries.TEST_FUNCTION, SIDE, () -> TownPathingTest::doorFromTheSide);
        event.register(Registries.TEST_FUNCTION, MINER, () -> TownPathingTest::minerGround);
        event.register(Registries.TEST_FUNCTION, STEP, () -> TownPathingTest::doorstep);
    }

    @SubscribeEvent
    static void tests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(LONG, new TestEnvironmentDefinition.AllOf(List.of()));
        for (Identifier id : List.of(LONG, DOOR, STEP, MINER, SIDE)) {
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, id);
            event.registerTest(id, new FunctionGameTestInstance(key, com.mechanical.TestArea.of(env, 400, true)));
        }
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
    }

    /** A zigzag between walls, well over 100 blocks to walk. */
    private static void longWay(GameTestHelper h) {
        floor(h);
        for (int x = 0; x <= 16; x++) {
            h.setBlock(new BlockPos(x, 1, 16), Blocks.GLASS);
            for (int z = 0; z <= 16; z++)
                if (x % 2 == 1 && z != (x % 4 == 1 ? 15 : 0)) for (int y = 1; y <= 3; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
        }
        List<PathfinderMob> folk = List.of(h.spawnWithNoFreeWill(EntityTypes.VILLAGER, 0, 1, 1),
                h.spawnWithNoFreeWill(TownFolk.WORKER.get(), 0, 1, 1), h.spawnWithNoFreeWill(TownFolk.GUARD.get(), 0, 1, 1));
        for (PathfinderMob mob : folk) {
            mob.setOnGround(true); // a navigation only plans from the ground
            var path = mob.getNavigation().createPath(h.absolutePos(new BlockPos(16, 1, 1)), 0);
            if (path == null || !path.canReach()) throw h.assertionException("no way through the zigzag for " + mob.getType().toShortString());
        }
        h.succeed();
    }

    private static void workerDoor(GameTestHelper h) {
        floor(h);
        for (int x = 6; x <= 10; x++)
            for (int z = 6; z <= 10; z++)
                if (x == 6 || x == 10 || z == 6 || z == 10) for (int y = 1; y <= 3; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
        var door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, net.minecraft.core.Direction.SOUTH);
        h.setBlock(new BlockPos(8, 1, 6), door);
        h.setBlock(new BlockPos(8, 2, 6), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        TownWorker worker = h.spawn(TownFolk.WORKER.get(), new BlockPos(8, 1, 3));
        BlockPos inside = h.absolutePos(new BlockPos(8, 1, 8));
        worker.setup(TownWorker.Role.SWEEPER, inside, inside, inside, List.of(), List.of(inside));
        h.onEachTick(() -> {
            if (worker.getNavigation().isDone() && !worker.near(inside, 1.5)) worker.walkTo(inside, 0.6);
        });
        h.succeedWhen(() -> {
            if (!worker.near(inside, 1.5)) throw h.assertionException("the worker is still outside the door");
        });
    }

    /** A house one half step below its lane: the villager must still find the way out of its door. */
    private static void doorstep(GameTestHelper h) {
        floor(h);
        Medieval m = new Medieval().at(h.absolutePos(new BlockPos(5, 1, 5)), net.minecraft.world.level.block.Rotation.NONE);
        boolean[] flush = new boolean[5];
        m.house(new Medieval.House(5, 5, 1, 0, false, false, true, "spruce", "calcite"), false, 7, 2, flush);
        for (int x = 0; x <= 16; x++) // the lane: half a block up all round the doorstep
            for (int z = 0; z <= 4; z++)
                if (x != 7 || z != 4) m.blocks.put(h.absolutePos(new BlockPos(x, 1, z)), Blocks.COBBLESTONE_SLAB.defaultBlockState());
        m.openDoorsteps();
        m.blocks.forEach((p, s) -> h.getLevel().setBlock(p, s, net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE));
        var villager = h.spawnWithNoFreeWill(EntityTypes.VILLAGER, 7, 1, 7);
        villager.setOnGround(true);
        var path = villager.getNavigation().createPath(h.absolutePos(new BlockPos(7, 2, 1)), 0);
        if (path == null || !path.canReach()) throw h.assertionException("no way out of the door onto the higher lane");
        h.succeed();
    }

    /** The miner takes natural ground only: never a road (marked, or trodden earth) or anything shaped, nor opens a pit by one. */
    private static void minerGround(GameTestHelper h) {
        floor(h);
        var level = h.getLevel();
        BlockPos q = new BlockPos(8, 1, 8), spot = new BlockPos(8, 0, 8);
        if (!TownWorker.diggable(level, h.absolutePos(spot)) || !TownWorker.quarrySite(level, h.absolutePos(q)))
            throw h.assertionException("open stone should be a quarry");
        for (var built : List.of(com.mechanical.EarthBlocks.TRODDEN_EARTH.get(), com.mechanical.EarthBlocks.TRODDEN_MUD.get(),
                Blocks.COBBLESTONE, Blocks.COBBLESTONE_SLAB, Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.DIRT_PATH)) {
            h.setBlock(spot, built);
            if (TownWorker.diggable(level, h.absolutePos(spot)) || TownWorker.quarrySite(level, h.absolutePos(q)))
                throw h.assertionException("the miner would dig up " + built.getName().getString());
        }
        h.setBlock(spot, Blocks.DIRT);
        BlockPos road = h.absolutePos(spot);
        var chunk = level.getChunkAt(road);
        long[] had = chunk.getData(com.mechanical.Mechanical.ROAD_BED).clone(), bed = had.clone();
        int bit = (road.getZ() & 15) * 16 + (road.getX() & 15);
        bed[bit >> 6] |= 1L << (bit & 63);
        chunk.setData(com.mechanical.Mechanical.ROAD_BED, bed);
        boolean dug = TownWorker.diggable(level, road) || TownWorker.quarrySite(level, h.absolutePos(q));
        chunk.setData(com.mechanical.Mechanical.ROAD_BED, had);
        if (dug) throw h.assertionException("the miner would dig up a road");
        h.succeed();
    }

    /** A villager standing indoors on either side of the house door gets out through it. */
    private static void doorFromTheSide(GameTestHelper h) {
        floor(h);
        Medieval m = new Medieval().at(h.absolutePos(new BlockPos(4, 1, 5)), net.minecraft.world.level.block.Rotation.NONE);
        m.house(new Medieval.House(7, 9, 1, 0, false, false, true, "spruce", "calcite"), false, 7, 3, new boolean[7]);
        m.blocks.forEach((p, s) -> h.getLevel().setBlock(p, s, net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE));
        Runnable open = () -> m.blocks.forEach((p, s) -> { // left standing open, as the last one through often does
            if (s.getBlock() instanceof DoorBlock) h.getLevel().setBlock(p, s.setValue(DoorBlock.OPEN, true), net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
        });
        open.run();
        BlockPos out = h.absolutePos(new BlockPos(7, 1, 1));
        int front = h.absolutePos(new BlockPos(0, 1, 5)).getZ();
        // one side after the other: two shoving into the doorway at once can wedge each other, which is not what this checks
        var villager = new net.minecraft.world.entity.npc.villager.Villager[] {h.spawn(EntityTypes.VILLAGER, new BlockPos(6, 1, 6))};
        boolean[] second = {false};
        h.onEachTick(() -> {
            var v = villager[0];
            var target = v.getBrain().getMemory(MemoryModuleType.WALK_TARGET);
            if (target.isEmpty() || !target.get().getTarget().currentBlockPosition().equals(out))
                v.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(out, 0.5F, 1));
            if (!second[0] && v.blockPosition().getZ() < front) {
                v.discard();
                open.run();
                villager[0] = h.spawn(EntityTypes.VILLAGER, new BlockPos(8, 1, 6));
                second[0] = true;
            }
        });
        h.succeedWhen(() -> {
            if (!second[0] || villager[0].blockPosition().getZ() >= front) throw h.assertionException("a villager is still indoors by the door, second side " + second[0]);
        });
    }

    private TownPathingTest() {}
}
