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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Barrow King: health per level and participants, size per level; at Level I he stays on his throne; Raise Dead
 * brings three of the dead that crumble when he falls; at Level IV he rides; the Call of the Mound has two slabs, or one
 * for a lone player, and sealing it fells the ring and staggers him. An Iron Golem stands in for the player.
 */
@EventBusSubscriber(modid = MODID)
public final class BarrowKingTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new TreeMap<>(Map.of("barrow_king_health", BarrowKingTest::health,
            "barrow_king_stays_put", BarrowKingTest::staysPut, "barrow_king_raise_dead", BarrowKingTest::raiseDead,
            "barrow_king_mounted", BarrowKingTest::mounted, "barrow_king_call", BarrowKingTest::call));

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

    private static BarrowKing king(GameTestHelper h, int level, int participants) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.STONE);
        return (BarrowKing) BarrowKing.spawnForRitual(h.getLevel(), h.absoluteVec(new Vec3(8.5, 1, 8.5)), level, participants);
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
        for (int level = 1; level <= Ritual.LEVELS; level++) {
            for (int n : new int[] {1, 3}) {
                BarrowKing k = king(h, level, n);
                // shortcut: vanilla caps max health at 1024, so V with 3+ players is capped; the merge may want damage reduction instead
                double cap = ((net.minecraft.world.entity.ai.attributes.RangedAttribute) net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH.value()).getMaxValue();
                h.assertTrue(k.getMaxHealth() == Math.min(Ritual.bossHealth(level, n), cap) && k.getHealth() == k.getMaxHealth(),
                        "level " + level + ", " + n + " players: health " + k.getMaxHealth());
                h.assertTrue(Math.abs(k.getScale() - BarrowKing.SCALES[level - 1]) < 1e-4, "size grows with the level: " + k.getScale());
                k.discard();
            }
        }
        h.assertTrue(BarrowKing.SCALES[0] < BarrowKing.SCALES[4] && BarrowKing.SCALES[4] >= 2.5F, "from 1.3 at I to 2.5 at V");
        h.succeed();
    }

    private static void staysPut(GameTestHelper h) {
        BarrowKing k = king(h, 1, 1);
        Vec3 start = k.position();
        IronGolem g = golem(h, new Vec3(8.5, 1, 15.5));
        k.setTarget(g);
        h.assertTrue(k.seated() && !k.walks() && !k.mounted(), "Level I sits on his throne");
        h.runAfterDelay(120, () -> {
            h.assertTrue(k.position().distanceTo(start) < 0.01, "he has not left his throne: " + k.position().distanceTo(start));
            h.succeed();
        });
    }

    private static void raiseDead(GameTestHelper h) {
        BarrowKing k = king(h, 1, 1);
        IronGolem g = golem(h, new Vec3(8.5, 1, 15.5));
        k.setTarget(g);
        h.succeedWhen(() -> {
            List<Mob> dead = k.dead();
            h.assertTrue(dead.size() == k.raiseCount() && k.raiseCount() == 3, "three of the dead rise: " + dead.size());
            h.assertTrue(dead.stream().allMatch(m -> m.entityTags().contains(Ritual.MOB_TAG) && m.entityTags().contains(BarrowKing.DEAD_TAG)), "his, and they drop nothing");
            k.kill(h.getLevel());
            h.assertTrue(dead.stream().allMatch(Mob::isRemoved), "they crumble when he falls");
        });
    }

    private static void mounted(GameTestHelper h) {
        BarrowKing k = king(h, 4, 1);
        h.assertTrue(k.mounted() && k.walks() && !k.seated(), "Level IV rides");
        h.assertTrue(k.getBbWidth() > 1.3F * 2.2F - 0.01F, "the horse makes him wide: " + k.getBbWidth());
        Zombie knight = (Zombie) k.raiseOne(h.getLevel(), k.position().add(2, 0, 0), true);
        h.assertTrue(com.mechanical.Undead.zombieLook(knight) == com.mechanical.Undead.ZombieLook.WARRIOR && knight.getMaxHealth() >= 40,
                "a Barrow Knight is an armoured Draugr warrior");
        BarrowKing five = king(h, 5, 1);
        h.assertTrue(!five.mounted() && five.walks(), "Level V walks");
        h.succeed();
    }

    private static void call(GameTestHelper h) {
        BarrowKing solo = king(h, 5, 1);
        solo.placeSlabs(h.getLevel());
        h.assertTrue(solo.slabs() == 1 && solo.window() < BarrowKing.CALL_WINDOW, "alone: one slab, a shorter window");
        BarrowKing pair = king(h, 5, 2);
        pair.placeSlabs(h.getLevel());
        h.assertTrue(pair.slabs() == 2 && pair.window() == BarrowKing.CALL_WINDOW, "two players: two slabs");
        h.assertTrue(Math.abs(pair.slab(0).getX() + pair.slab(1).getX() - 2 * pair.getX()) <= 2
                && Math.abs(pair.slab(0).getZ() + pair.slab(1).getZ() - 2 * pair.getZ()) <= 2, "on opposite sides: " + pair.slab(0) + " " + pair.slab(1));
        Mob ring = pair.raiseOne(h.getLevel(), pair.position().add(3, 0, 0), false);
        float before = pair.getHealth();
        pair.seal(h.getLevel());
        h.assertTrue(ring.isRemoved() && pair.slabs() == 0 && pair.action() == BarrowKing.STAGGER && pair.getHealth() < before,
                "sealed: the ring falls, the slabs go dark and he staggers");
        h.succeed();
    }

    private BarrowKingTest() {}
}
