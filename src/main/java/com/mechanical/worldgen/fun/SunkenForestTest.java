package com.mechanical.worldgen.fun;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Dry land turns into shallow water over sand with trees in it, stays dry at the border, and the ruins hold a chest. */
@EventBusSubscriber(modid = MODID)
public final class SunkenForestTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("sunken_forest", () -> SunkenForestTest::sunkenForest);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "sunken_forest"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "sunken_forest"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "sunken_forest")), TestArea.of(env, 200, true)));
    }

    private static void sunkenForest(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(0, 12, 0));
        int x0 = at.getX() & ~15, z0 = at.getZ() & ~15, water = at.getY();
        BlockPos corner = new BlockPos(x0, water, z0);
        // dry land two blocks over the water line, a chunk and a margin round it
        for (BlockPos p : BlockPos.betweenClosed(corner.offset(-8, -10, -8), corner.offset(23, 24, 23)))
            level.setBlock(p, (p.getY() <= water + 2 ? Blocks.DIRT : Blocks.AIR).defaultBlockState(), 2);
        var random = RandomSource.create(42);
        h.assertTrue(SunkenForest.build(level, level.getChunkSource().getGenerator(), random, x0, z0, water, (x, z) -> true), "nothing flooded");
        int wet = 0, logs = 0;
        for (BlockPos p : BlockPos.betweenClosed(corner, corner.offset(15, 0, 15))) {
            if (!level.getFluidState(p).isEmpty()) wet++;
            for (int y = 1; y < 12; y++) if (level.getBlockState(p.above(y)).is(BlockTags.LOGS)) logs++;
        }
        h.assertTrue(wet > 150, "mostly water: " + wet);
        h.assertTrue(logs > 5, "trees in the water: " + logs);
        h.assertTrue(level.getBlockState(corner.offset(-1, 2, 0)).is(Blocks.DIRT), "the next chunk is left alone");

        for (int kind = 0; kind < 3; kind++) {
            BlockPos ruin = corner.offset(8, -5, 8);
            SunkenForest.ruin(level, random, ruin, water, kind);
            boolean chest = false;
            for (BlockPos p : BlockPos.betweenClosed(ruin.offset(-4, 1, -4), ruin.offset(4, 3, 4)))
                chest |= level.getBlockEntity(p) instanceof ChestBlockEntity c && c.getLootTable() != null && !level.getFluidState(p).isEmpty();
            h.assertTrue(chest, "a drowned chest with loot in ruin " + kind);
        }

        // at the border the land stays, or the water would stand in the air
        for (BlockPos p : BlockPos.betweenClosed(corner.offset(0, -10, 0), corner.offset(15, 24, 15)))
            level.setBlock(p, (p.getY() <= water + 2 ? Blocks.DIRT : Blocks.AIR).defaultBlockState(), 2);
        SunkenForest.build(level, level.getChunkSource().getGenerator(), random, x0, z0, water, (x, z) -> x >= x0);
        h.assertTrue(level.getBlockState(corner.offset(0, 2, 8)).is(Blocks.DIRT), "no water against the border");
        h.succeed();
    }
}
