package com.mechanical.ritual.boss;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.ritual.Ritual;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game tests for the Hoarwight: its health follows the ritual's level and party size, its size the level, it takes no
 * cold; bound (level I) it never moves from its spot; awakened (IV) it leaps at its prey; Ice Spikes strike what still
 * stands on the white floor when they come, and spare what stepped off it. An Iron Golem without AI stands in for a player.
 */
@EventBusSubscriber(modid = MODID)
public final class HoarwightTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new TreeMap<>(Map.of("hoarwight_health", HoarwightTest::health,
            "hoarwight_bound", HoarwightTest::bound, "hoarwight_leap", HoarwightTest::leap,
            "hoarwight_spikes_hit", h -> spikes(h, false), "hoarwight_spikes_miss", h -> spikes(h, true)));

    static void init(IEventBus modEventBus) {
        TESTS.forEach((name, fn) -> TEST_FUNCTIONS.register(name, () -> fn));
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : TESTS.keySet()) {
            Identifier id = Identifier.fromNamespaceAndPath(MODID, name);
            var env = event.registerEnvironment(id, new TestEnvironmentDefinition.AllOf(List.of()));
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), TestArea.of(env, 300, true)));
        }
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static Hoarwight boss(GameTestHelper h, int level, int participants, Vec3 rel) {
        Hoarwight b = Hoarwight.spawn(h.getLevel(), h.absoluteVec(rel), level, participants, false);
        h.assertTrue(b != null, "it spawns");
        return b;
    }

    private static IronGolem golem(GameTestHelper h, Vec3 rel) {
        IronGolem g = EntityTypes.IRON_GOLEM.create(h.getLevel(), EntitySpawnReason.COMMAND);
        Vec3 at = h.absoluteVec(rel);
        g.snapTo(at.x, at.y, at.z, 0, 0);
        g.setNoAi(true);
        h.getLevel().addFreshEntity(g);
        return g;
    }

    private static void health(GameTestHelper h) {
        floor(h);
        Hoarwight one = boss(h, 1, 1, new Vec3(4.5, 1, 4.5)), three = boss(h, 3, 2, new Vec3(12.5, 1, 12.5));
        h.assertTrue(one.getMaxHealth() == Ritual.bossHealth(1, 1) && one.getHealth() == one.getMaxHealth(), "level I alone: " + one.getMaxHealth());
        h.assertTrue(three.getMaxHealth() == Ritual.bossHealth(3, 2) && three.getHealth() == three.getMaxHealth(), "level III, two: " + three.getMaxHealth());
        h.assertTrue(three.getScale() > one.getScale() && three.getBbHeight() > one.getBbHeight() * 1.2F, "it grows with the level");
        h.assertTrue(one.isInvulnerableTo(h.getLevel(), h.getLevel().damageSources().freeze()), "no cold hurts it");
        h.assertTrue(one.chained() && !boss(h, 4, 1, new Vec3(12.5, 1, 4.5)).chained(), "bound up to III, loose from IV");
        h.succeed();
    }

    private static void bound(GameTestHelper h) {
        floor(h);
        Hoarwight b = boss(h, 1, 1, new Vec3(8.5, 1, 3.5));
        Vec3 start = b.position();
        b.setTarget(golem(h, new Vec3(8.5, 1, 13.5)));
        h.runAfterDelay(160, () -> h.succeedIf(() -> h.assertTrue(b.position().subtract(start).horizontalDistance() < 0.05,
                "chained, it stays put: " + b.position().subtract(start).horizontalDistance())));
    }

    private static void leap(GameTestHelper h) {
        floor(h);
        Hoarwight b = boss(h, 4, 1, new Vec3(8.5, 1, 3.5));
        IronGolem g = golem(h, new Vec3(8.5, 1, 12.5));
        Vec3 start = b.position();
        b.setTarget(g);
        b.startLeap(g);
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(b.action() == Hoarwight.LEAP, "it leaps after the crouch"))
                .thenWaitUntil(() -> h.assertTrue(b.getY() > start.y + 1, "up in the air"))
                .thenWaitUntil(() -> h.assertTrue(b.action() != Hoarwight.LEAP, "and lands"))
                .thenExecute(() -> h.assertTrue(b.position().subtract(start).horizontalDistance() > 4, "near its prey: "
                        + b.position().subtract(start).horizontalDistance()))
                .thenExecute(() -> h.assertTrue(g.getHealth() < g.getMaxHealth(), "the shockwave strikes"))
                .thenSucceed();
    }

    private static void spikes(GameTestHelper h, boolean dodge) {
        floor(h);
        Hoarwight b = boss(h, 1, 1, new Vec3(8.5, 1, 3.5));
        IronGolem g = golem(h, new Vec3(8.5, 1, 10.5));
        b.setTarget(g);
        b.startSpikes(g);
        if (dodge) h.runAfterDelay(Hoarwight.SPIKE_TELL - 8, () -> g.snapTo(g.getX() + 4, g.getY(), g.getZ(), 0, 0));
        h.runAfterDelay(Hoarwight.SPIKE_TELL + 4, () -> h.succeedIf(() -> h.assertTrue((g.getHealth() < g.getMaxHealth()) != dodge,
                dodge ? "stepped off the white floor: spared" : "stood on it: struck")));
    }

    private HoarwightTest() {}
}
