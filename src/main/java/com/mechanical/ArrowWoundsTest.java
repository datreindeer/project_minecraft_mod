package com.mechanical;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.ArrowWounds.Outcome;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Arrow hit outcomes: the HP gates, perfect shots (small game dies, big game doesn't), tribespeople never get one. */
@EventBusSubscriber(modid = MODID)
public final class ArrowWoundsTest {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(MODID, "arrow_wound_outcomes");

    @SubscribeEvent
    static void registerFunction(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, ID, () -> (Consumer<GameTestHelper>) ArrowWoundsTest::test);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(ID, new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(ID, new FunctionGameTestInstance(net.minecraft.resources.ResourceKey.create(Registries.TEST_FUNCTION, ID), TestArea.of(env, 100, true)));
    }

    private static int count(double hp, boolean person, boolean barbed, double perfect, Outcome want) {
        RandomSource r = RandomSource.create(42);
        int n = 0;
        for (int i = 0; i < 2000; i++) if (ArrowWounds.roll(hp, person, false, barbed, perfect, 0, r) == want) n++;
        return n;
    }

    private static void test(GameTestHelper h) {
        h.assertTrue(count(0.9, false, true, 0, Outcome.SERIOUS) == 0, "no serious wound above 75% HP, even barbed");
        h.assertTrue(count(0.9, false, false, 0, Outcome.GRAZE) > 1000 && count(0.9, false, false, 0, Outcome.SHALLOW) > 400, "healthy: mostly graze, some shallow");
        int deep = 2000 - count(0.3, false, false, 0, Outcome.GRAZE);
        h.assertTrue(deep > 1800, "below 40% HP nearly always bleeds: " + deep);
        h.assertTrue(count(0.3, false, false, 0, Outcome.SERIOUS) > 1200, "...and mostly seriously");
        h.assertTrue(count(0.6, false, false, 0, Outcome.SERIOUS) > count(0.6, false, false, 0, Outcome.GRAZE) * 0 && count(0.6, false, true, 0, Outcome.SERIOUS) > count(0.6, false, false, 0, Outcome.SERIOUS), "barbed is more serious");
        h.assertTrue(count(0.9, false, false, 1, Outcome.PERFECT) == 2000, "perfect chance 1 always perfect");
        h.assertTrue(count(0.9, true, false, 1, Outcome.PERFECT) == 0, "tribespeople never get a perfect shot");
        double base = count(0.9, false, false, ArrowWounds.perfectChance(false, false, false, 0), Outcome.PERFECT) / 2000.0;
        h.assertTrue(base > 0.015 && base < 0.05, "base perfect chance ~3%: " + base);

        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 4; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
        Animal small = h.spawn(EntityTypes.COW, new BlockPos(1, 1, 1));
        Animal big = h.spawn(EntityTypes.COW, new BlockPos(3, 1, 3));
        big.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        big.setHealth(100);
        var src = h.getLevel().damageSources().generic();
        h.assertTrue(ArrowWounds.strikePerfect(small, h.getLevel(), src, 6) && !small.isAlive(), "perfect shot kills small game");
        h.assertTrue(!ArrowWounds.strikePerfect(big, h.getLevel(), src, 6) && big.getHealth() < 100 && big.isAlive(), "big game only takes a heavy hit");
        h.succeed();
    }

    private ArrowWoundsTest() {}
}
