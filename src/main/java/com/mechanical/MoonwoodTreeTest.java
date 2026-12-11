package com.mechanical;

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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A grown moonwood fells like every other tree: TreeFelling finds it from its foot, whatever the seed. */
@EventBusSubscriber(modid = MODID)
public final class MoonwoodTreeTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "moonwood_tree"));

    static {
        TEST_FUNCTIONS.register("moonwood_tree", () -> MoonwoodTreeTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "moonwood_tree"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "moonwood_tree"), new FunctionGameTestInstance(TEST, TestArea.of(env, 120, true)));
    }

    private static void test(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var moonwood = level.registryAccess().lookupOrThrow(Registries.FEATURE)
                .getValueOrThrow(ResourceKey.create(Registries.FEATURE, Identifier.fromNamespaceAndPath(MODID, "moonwood")));
        BlockPos rel = new BlockPos(8, 2, 8), origin = h.absolutePos(rel);
        var log = Trees.WOODS.get("moonwood").log().get();
        for (int seed = 0; seed < 30; seed++) {
            for (BlockPos p : BlockPos.betweenClosed(0, 1, 0, 16, 16, 16)) h.setBlock(p, p.getY() == 1 ? Blocks.GRASS_BLOCK : Blocks.AIR);
            h.assertTrue(moonwood.place(level, level.getChunkSource().getGenerator(), RandomSource.create(seed), origin), "moonwood grows, seed " + seed);
            h.assertTrue(h.getBlockState(rel).is(log), "a moonwood log at the foot, seed " + seed);
            // cut at the foot, or at eye height (where the flared foot's thickening stands beside the bole)
            for (int up = 0; up <= 1; up++)
                h.assertTrue(TreeFelling.find(level, origin.above(up)) != null, "felling finds the moonwood cut " + up + " up, seed " + seed);
        }
        // the last one falls and lies as a felled log, like every other tree
        TreeFelling.fell(level, origin.above(), TreeFelling.find(level, origin.above()), net.minecraft.core.Direction.EAST, null, net.minecraft.world.item.ItemStack.EMPTY);
        h.runAfterDelay(60, () -> {
            h.assertTrue(!level.getEntitiesOfClass(FelledLogEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO)).inflate(40)).isEmpty(),
                    "the moonwood lies as a felled log");
            h.succeed();
        });
    }
}
