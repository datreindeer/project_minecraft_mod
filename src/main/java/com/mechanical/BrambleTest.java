package com.mechanical;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game test: mobs see Bramble as something to path around, and one standing in the middle of a patch walks out. */
@EventBusSubscriber(modid = MODID)
public final class BrambleTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "bramble"));

    static {
        TEST_FUNCTIONS.register("bramble", () -> BrambleTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "bramble"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "bramble"), new FunctionGameTestInstance(TEST, TestArea.of(env, 400, true)));
    }

    private static void test(GameTestHelper h) {
        for (int x = 0; x <= 8; x++) for (int z = 0; z <= 8; z++) {
            h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
            boolean patch = x >= 3 && x <= 5 && z >= 3 && z <= 5;
            h.setBlock(new BlockPos(x, 1, z), patch ? ForestUndergrowth.BRAMBLE.get().defaultBlockState() : Blocks.AIR.defaultBlockState());
            h.setBlock(new BlockPos(x, 2, z), Blocks.AIR.defaultBlockState());
        }
        var pig = h.spawn(EntityTypes.PIG, new Vec3(4.5, 1, 4.5));
        h.assertTrue(WalkNodeEvaluator.getPathTypeStatic(pig, h.absolutePos(new BlockPos(4, 1, 4))) == PathType.DAMAGING, "bramble is avoided");
        h.succeedWhen(() -> h.assertTrue(!h.getLevel().getBlockState(pig.blockPosition()).is(ForestUndergrowth.BRAMBLE.get()), "the pig leaves the bramble"));
    }

    private BrambleTest() {}
}
