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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game tests for the Drowned Mother: her health follows the ritual (level, participants) and her size the level; at Level I
 * she sits and nothing moves her; Mire Pull drags who stands on the spot towards her; a hit from another player breaks
 * the Drowning Grasp. Mock players are not in the world, so the test moves them by the velocity she gives them.
 */
@EventBusSubscriber(modid = MODID)
public final class DrownedMotherTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new TreeMap<>(Map.of("drowned_mother_health", DrownedMotherTest::health,
            "drowned_mother_seated", DrownedMotherTest::seated, "drowned_mother_pull", DrownedMotherTest::pull,
            "drowned_mother_grasp", DrownedMotherTest::grasp));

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

    private static DrownedMother mother(GameTestHelper h, int level, int participants) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.STONE);
        return (DrownedMother) DrownedMother.spawnForRitual(h.getLevel(), h.absoluteVec(new Vec3(8.5, 1, 4.5)), level, participants);
    }

    private static Player player(GameTestHelper h, double x, double z) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(h.absoluteVec(new Vec3(x, 1, z)));
        return p;
    }

    private static void health(GameTestHelper h) {
        DrownedMother one = mother(h, 1, 1);
        h.assertTrue(Math.abs(one.getMaxHealth() - Ritual.bossHealth(1, 1)) < 0.01 && one.getHealth() == one.getMaxHealth(), "Level I alone: " + one.getMaxHealth());
        float small = one.getScale();
        one.discard();
        DrownedMother five = mother(h, 5, 2); // three would pass vanilla's 1024 health cap (capped on merge)
        h.assertTrue(Math.abs(five.getMaxHealth() - Ritual.bossHealth(5, 2)) < 0.01, "Level V, two players: " + five.getMaxHealth());
        h.assertTrue(five.getScale() > small + 1, "she grows with the level (" + small + " -> " + five.getScale() + ")");
        h.assertTrue(five.getBbHeight() > one.getBbHeight() * 1.5, "and her box with her");
        five.discard();
        h.succeed();
    }

    private static void seated(GameTestHelper h) {
        DrownedMother m = mother(h, 1, 1);
        Vec3 start = m.position();
        Player p = player(h, 8.5, 12.5);
        m.setTarget(p);
        h.runAfterDelay(2, () -> m.push(1.5, 0, 1.5));
        h.runAfterDelay(80, () -> {
            h.assertTrue(m.seated(), "Level I sits on her throne");
            h.assertTrue(m.position().subtract(start).horizontalDistance() < 0.05, "and never leaves it (moved " + m.position().subtract(start).horizontalDistance() + ")");
            m.discard();
            h.succeed();
        });
    }

    private static void pull(GameTestHelper h) {
        DrownedMother m = mother(h, 2, 1);
        Player p = player(h, 8.5, 12.5);
        double[] before = new double[1];
        h.runAfterDelay(1, () -> {
            before[0] = p.distanceTo(m);
            m.startPull(p);
        });
        int land = DrownedMother.PULL_TELL + 2;
        for (int t = land + 1; t < land + 16; t++) h.runAfterDelay(t, () -> p.setPos(p.position().add(p.getDeltaMovement().x, 0, p.getDeltaMovement().z)));
        h.runAfterDelay(land + 16, () -> {
            double after = p.distanceTo(m);
            h.assertTrue(after < before[0] - 2.5, "the tendril dragged him towards her (" + before[0] + " -> " + after + ")");
            m.discard();
            h.succeed();
        });
    }

    private static void grasp(GameTestHelper h) {
        DrownedMother m = mother(h, 4, 2);
        m.wake();
        Player p = player(h, 8.5, 9.5), friend = player(h, 10.5, 8.5);
        h.runAfterDelay(1, () -> m.startGrasp(p));
        int closed = DrownedMother.GRASP_TELL_TICKS + 3;
        h.runAfterDelay(closed, () -> {
            h.assertTrue(m.action() == DrownedMother.GRASP && m.held() == p, "the grasp caught him who stood still (action " + m.action() + ")");
            m.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(friend), 2);
            h.assertTrue(m.held() == null && m.action() == DrownedMother.REEL, "a hit from his friend breaks it");
        });
        h.runAfterDelay(closed + 30, () -> {
            h.assertTrue(m.held() == null, "and she does not catch him again at once");
            m.discard();
            h.succeed();
        });
    }

    private DrownedMotherTest() {}
}
