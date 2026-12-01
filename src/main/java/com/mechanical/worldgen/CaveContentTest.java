package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.Caves;
import com.mechanical.RopeBridgeBlock;
import com.mechanical.SpeleothemBlock;
import com.mechanical.StoneFamilies;
import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game test for the cave content (docs/caves-upgrade-plan.md phase 3), in a roofed stone room: a stalactite column takes
 * base/frustum/tip and breaks when its rock goes, the hall lake sunk into a floor is watertight and deepest in the
 * middle, a Rope Bridge spans a deep gap between two ledges with posts at both ends and a sagging middle,
 * and cave mushrooms grow on bare rock.
 */
@EventBusSubscriber(modid = MODID)
public final class CaveContentTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "cave_content"));

    static {
        TEST_FUNCTIONS.register("cave_content", () -> CaveContentTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "cave_content"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "cave_content"), new FunctionGameTestInstance(TEST, TestArea.of(env, 60, true)));
    }

    private static void fill(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) h.setBlock(new BlockPos(x, y, z), b);
    }

    private static void test(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        fill(h, 0, 0, 0, 16, 0, 16, Blocks.STONE);
        fill(h, 0, 16, 0, 16, 16, 16, Blocks.STONE); // roof: out of the sky, like a cave
        // 1. a limestone stalactite of three: base, frustum, tip; it falls apart when its rock is mined
        Block limestone = StoneFamilies.block("limestone");
        SpeleothemBlock drip = Caves.SPELEOTHEMS.get("limestone").get();
        h.setBlock(new BlockPos(2, 15, 2), limestone);
        BlockPos root = new BlockPos(2, 14, 2);
        CaveClutter.column(level, drip, h.absolutePos(root), 3, Direction.DOWN);
        h.assertTrue(h.getBlockState(root).getValue(SpeleothemBlock.THICKNESS) == SpeleothemThickness.BASE
                && h.getBlockState(root.below()).getValue(SpeleothemBlock.THICKNESS) == SpeleothemThickness.FRUSTUM
                && h.getBlockState(root.below(2)).getValue(SpeleothemBlock.THICKNESS) == SpeleothemThickness.TIP, "stalactite base/frustum/tip");
        h.assertTrue(CaveClutter.speleothemFor(limestone.defaultBlockState()) == drip && CaveClutter.speleothemFor(Blocks.STONE.defaultBlockState()) == null,
                "speleothem of limestone, none of plain stone");
        h.assertTrue(drip.thickness(level, h.absolutePos(root.below()), Direction.DOWN) == SpeleothemThickness.FRUSTUM, "thickness rule");
        h.setBlock(new BlockPos(2, 15, 2), Blocks.AIR);
        // 2. a hall lake sunk into a stone floor (y 1..3) round x 7 z 5: watertight, deepest in the middle, a gravel/clay/stone bed
        fill(h, 1, 1, 1, 13, 3, 9, Blocks.STONE);
        BlockPos f = h.absolutePos(new BlockPos(7, 4, 5));
        var water = CaveLandmarks.sink(level, net.minecraft.util.RandomSource.create(7), f, f, 4, 8, 3, true);
        h.assertTrue(water != null && water.size() >= CaveLandmarks.LAKE_MIN, "a lake of " + (water == null ? 0 : water.size()) + " cells");
        h.assertTrue(h.getBlockState(new BlockPos(7, 1, 5)).is(Blocks.WATER), "three deep in the middle");
        for (BlockPos w : water)
            for (Direction d : new Direction[] {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
                var n = level.getBlockState(w.relative(d));
                h.assertTrue(n.is(Blocks.WATER) || n.isSolidRender(), "watertight at " + w.relative(d) + ": " + n);
            }
        h.assertTrue(level.getBlockState(f).isAir(), "the surface is level with the floor, air over it");
        // 2b. no small pool on a floor that steps down (x 7+ one lower): it would leave water and rim at two heights
        fill(h, 1, 7, 1, 13, 7, 9, Blocks.STONE);
        fill(h, 1, 8, 1, 6, 8, 9, Blocks.STONE);
        BlockPos up = h.absolutePos(new BlockPos(6, 9, 5));
        h.assertTrue(CaveLandmarks.sink(level, net.minecraft.util.RandomSource.create(7), up, up, 2, 4, 2, false) == null, "no pool over a step");
        // 3. a rope bridge over a 5-wide, 11-deep gap between two ledges along x at z 12
        fill(h, 0, 1, 10, 3, 11, 14, Blocks.STONE);
        fill(h, 9, 1, 10, 12, 11, 14, Blocks.STONE);
        BlockPos a = h.absolutePos(new BlockPos(3, 12, 12));
        h.assertTrue(CaveLandmarks.span(level, a, Direction.EAST) == 6, "span 6 to the far ledge, got " + CaveLandmarks.span(level, a, Direction.EAST));
        h.assertTrue(CaveLandmarks.span(level, a, Direction.NORTH) == -1, "no span along the ledge");
        CaveLandmarks.build(level, a, Direction.EAST, 6);
        var start = h.getBlockState(new BlockPos(3, 12, 12)); var mid = h.getBlockState(new BlockPos(6, 12, 12)); var end = h.getBlockState(new BlockPos(9, 12, 12));
        h.assertTrue(start.is(Caves.ROPE_BRIDGE.get()) && start.getValue(RopeBridgeBlock.END) == 1 && start.getValue(RopeBridgeBlock.AXIS) == Direction.Axis.X,
                "west landing with posts on its west edge");
        h.assertTrue(end.is(Caves.ROPE_BRIDGE.get()) && end.getValue(RopeBridgeBlock.END) == 2, "east landing with posts on its east edge");
        h.assertTrue(mid.getValue(RopeBridgeBlock.SAG) == 3 && mid.getValue(RopeBridgeBlock.END) == 0, "the middle sags most");
        // 4. cave mushrooms grow on bare stone
        BlockPos m = new BlockPos(14, 1, 2);
        h.assertTrue(Caves.MUSHROOM_BLOCKS.get("ghost_cap").get().defaultBlockState().canSurvive(level, h.absolutePos(m)), "Ghost Cap on stone");
        // 5. Cave Oyster grows out of a wall: facing away from the rock, never into the air
        h.setBlock(new BlockPos(14, 1, 3), Blocks.STONE);
        var oyster = Caves.MUSHROOM_BLOCKS.get("cave_oyster").get().defaultBlockState();
        BlockPos o = h.absolutePos(new BlockPos(14, 1, 4));
        h.assertTrue(oyster.setValue(Caves.OysterBlock.FACING, Direction.SOUTH).canSurvive(level, o)
                && !oyster.setValue(Caves.OysterBlock.FACING, Direction.NORTH).canSurvive(level, o), "Cave Oyster on the wall behind it only");
        h.succeedWhen(() -> h.assertBlockNotPresent(drip, root.below(2))); // the stalactite broke without its rock
    }
}
