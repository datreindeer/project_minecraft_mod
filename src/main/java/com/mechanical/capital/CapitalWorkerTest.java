package com.mechanical.capital;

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
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * capital_worker_kinds: every job spawns as itself in both genders with a skin of its own and takes no harm; a worker set at a
 * post enters mode 2 (at work) there, and a worker with a route walks to its second stop and works there.
 */
@EventBusSubscriber(modid = MODID)
public final class CapitalWorkerTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> KINDS = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "capital_worker_kinds"));

    static {
        TEST_FUNCTIONS.register("capital_worker_kinds", () -> CapitalWorkerTest::kinds);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "capital_workers"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(KINDS.identifier(), new FunctionGameTestInstance(KINDS, TestArea.of(env, 320, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    private static void kinds(GameTestHelper h) {
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        for (int x = -4; x <= 40; x++)
            for (int z = -4; z <= 40; z++) level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
        CapitalWorker first = null;
        for (WorkerJob job : WorkerJob.values()) {
            for (int g = 0; g < 2; g++) {
                BlockPos at = h.absolutePos(new BlockPos(1 + job.ordinal(), 1, 4 + g * 4));
                CapitalWorker w = CapitalWorker.spawn(level, job, g == 1, 3, List.of(at), List.of(180));
                check(h, w != null && w.job() == job && w.female() == (g == 1) && w.skin() == 3, job + " (" + g + ") should spawn as itself");
                float hp = w.getHealth();
                check(h, !w.hurtServer(level, level.damageSources().generic(), 10) && w.getHealth() == hp, job + " should take no harm");
                if (first == null) first = w;
            }
        }
        CapitalWorker smith = first;
        BlockPos a = h.absolutePos(new BlockPos(2, 1, 20)), b = h.absolutePos(new BlockPos(16, 1, 20));
        CapitalWorker walker = CapitalWorker.spawn(level, WorkerJob.SWEEPER, false, 0, List.of(a, b), List.of(90, 270));
        check(h, walker != null && walker.route.size() == 2, "a route worker should spawn with its two stops");
        // a route whose middle stop is inside stone: that stop is skipped, the worker goes on to the third
        BlockPos a2 = h.absolutePos(new BlockPos(2, 1, 28)), bad = h.absolutePos(new BlockPos(9, 1, 28)), c2 = h.absolutePos(new BlockPos(16, 1, 28));
        level.setBlock(bad, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(bad.above(), Blocks.STONE.defaultBlockState(), 3);
        CapitalWorker skipper = CapitalWorker.spawn(level, WorkerJob.CLEANER, true, 1, List.of(a2, bad, c2), List.of(90, 90, 270));
        check(h, skipper != null && skipper.route.size() == 3, "the three-stop route should spawn");
        h.runAfterDelay(40, () -> {
            check(h, smith.mode() == 2, "a worker at its post should be at work (mode 2)");
            check(h, walker.mode() == 2, "a route worker should work at its first stop");
            check(h, WorkerJob.values().length == 26, "26 jobs");
            walker.skip(0, 1); // cut its work short: it walks to the next stop
            skipper.skip(0, 1);
        });
        h.runAfterDelay(260, () -> {
            check(h, walker.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(a)) >= 6.0, "a route worker should walk away from its first stop, now at " + walker.position());
            check(h, skipper.skipped(1) && !skipper.skipped(0) && !skipper.skipped(2), "the stop inside stone should be skipped, the others kept");
            check(h, skipper.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(bad)) > 1.5, "nobody should be set down inside the stone");
            h.succeed();
        });
    }

    private CapitalWorkerTest() {}
}
