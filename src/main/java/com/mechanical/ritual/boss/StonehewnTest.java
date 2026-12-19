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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game tests for the Stonehewn: health per level and party, it grows with the level; buried at Level I it never moves;
 * the Stomp strikes only after its tell, and throws back what stands near; at Level V the Heartstone takes a tenth of
 * the damage until a pillar falls on it (solo: one pillar), then the open core takes double. A pig stands in for a player.
 */
@EventBusSubscriber(modid = MODID)
public final class StonehewnTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new TreeMap<>(Map.of("stonehewn_health", StonehewnTest::health,
            "stonehewn_stays_put", StonehewnTest::staysPut, "stonehewn_stomp", StonehewnTest::stomp, "stonehewn_heartstone", StonehewnTest::heartstone));

    static void init(IEventBus modEventBus) {
        TESTS.forEach((name, fn) -> TEST_FUNCTIONS.register(name, () -> fn));
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : TESTS.keySet()) {
            Identifier id = Identifier.fromNamespaceAndPath(MODID, name);
            var env = event.registerEnvironment(id, new TestEnvironmentDefinition.AllOf(List.of()));
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), TestArea.of(env, 400, true)));
        }
    }

    private static Stonehewn boss(GameTestHelper h, int level, int participants) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.STONE);
        return (Stonehewn) Stonehewn.spawnForRitual(h.getLevel(), h.absoluteVec(new Vec3(8.5, 1, 8.5)), level, participants);
    }

    private static Pig pig(GameTestHelper h, Vec3 rel) {
        Pig p = EntityTypes.PIG.create(h.getLevel(), EntitySpawnReason.COMMAND);
        Vec3 at = h.absoluteVec(rel);
        p.snapTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(p);
        return p;
    }

    private static void health(GameTestHelper h) {
        float lastScale = 0;
        for (int[] c : new int[][] {{1, 1}, {2, 1}, {3, 2}, {4, 3}, {5, 4}}) {
            LivingEntity s = boss(h, c[0], c[1]);
            h.assertTrue(Math.abs(s.getMaxHealth() - Ritual.bossHealth(c[0], c[1])) < 0.01 && s.getHealth() == s.getMaxHealth(),
                    "level " + c[0] + " x" + c[1] + ": " + s.getMaxHealth());
            h.assertTrue(s.getScale() > lastScale, "it grows with the level: " + s.getScale());
            lastScale = s.getScale();
            s.discard();
        }
        h.assertTrue(Ritual.bossHealth(1, 2) > Ritual.bossHealth(1, 1), "more health for more players");
        h.succeed();
    }

    private static void staysPut(GameTestHelper h) {
        Stonehewn s = boss(h, 1, 1);
        Pig p = pig(h, new Vec3(14.5, 1, 14.5));
        p.setNoAi(true);
        s.setTarget(p);
        Vec3 start = s.position();
        h.runAfterDelay(80, () -> {
            h.assertTrue(s.position().horizontalDistance() > 0 && s.position().subtract(start).horizontalDistance() < 0.05,
                    "buried, it does not move: " + s.position().subtract(start));
            h.succeed();
        });
    }

    private static void stomp(GameTestHelper h) {
        Stonehewn s = boss(h, 1, 1);
        Pig p = pig(h, new Vec3(11.5, 1, 8.5));
        h.runAfterDelay(5, () -> s.begin(Stonehewn.STOMP));
        double[] before = new double[1];
        h.runAfterDelay(5 + Stonehewn.STOMP_TELL - 3, () -> {
            h.assertTrue(p.getHealth() == p.getMaxHealth(), "nothing before the tell is over");
            before[0] = p.position().subtract(s.position()).horizontalDistance();
        });
        h.runAfterDelay(5 + Stonehewn.STOMP_TELL + 12, () -> {
            double after = p.position().subtract(s.position()).horizontalDistance();
            h.assertTrue(p.getHealth() < p.getMaxHealth(), "the shockwave strikes");
            h.assertTrue(after > before[0] + 0.8, "and throws it back: " + before[0] + " -> " + after);
            h.succeed();
        });
    }

    private static void heartstone(GameTestHelper h) {
        Stonehewn s = boss(h, 5, 1);
        s.setHealth(s.getMaxHealth() * 0.3F);
        StonehewnPillar[] pillar = new StonehewnPillar[1];
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(!s.armour(), "under half health it sheds its armour"))
                .thenWaitUntil(() -> h.assertTrue(s.heart() && s.pillars().size() == 1, "the Heartstone hardens and one pillar rises (solo)"))
                .thenExecute(() -> {
                    h.assertTrue(s.damageFactor() <= 0.1F, "almost immune: " + s.damageFactor());
                    pillar[0] = s.pillars().get(0);
                    pillar[0].topple();
                })
                .thenWaitUntil(() -> h.assertTrue(s.action() == Stonehewn.STUNNED, "the pillar falls on it and stuns it"))
                .thenExecute(() -> {
                    h.assertTrue(s.damageFactor() >= 1.0F, "the open core takes full damage and more: " + s.damageFactor());
                    float hp = s.getHealth();
                    s.hurtServer(h.getLevel(), h.getLevel().damageSources().generic(), 10);
                    h.assertTrue(hp - s.getHealth() >= 15, "a blow on the core: " + (hp - s.getHealth()));
                })
                .thenSucceed();
    }

    private StonehewnTest() {}
}
