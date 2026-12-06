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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** capital_commoners: every group spawns as itself, children are smaller, nothing harms them, random variants stay in range, and they stay put or stroll without leaving. */
@EventBusSubscriber(modid = MODID)
public final class CapitalCommonerTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> COMMONERS = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "capital_commoners"));

    static {
        TEST_FUNCTIONS.register("capital_commoners", () -> CapitalCommonerTest::commoners);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "capital_commoners"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(COMMONERS.identifier(), new FunctionGameTestInstance(COMMONERS, TestArea.of(env, 120, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    private static void commoners(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = -4; x <= 20; x++)
            for (int z = -4; z <= 20; z++) level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
        CapitalCommoner[] one = new CapitalCommoner[4];
        for (int g = 0; g < 4; g++) {
            BlockPos at = h.absolutePos(new BlockPos(2 + g * 3, 1, 5));
            int skin = CapitalCommonerLook.PER_TIER * (g % 3) + 3;
            one[g] = CapitalCommoner.spawn(level, CapitalCommoner.variant(g, skin, 0, g, 0), at, at.getY(), 0);
            check(h, one[g] != null && CapitalCommoner.group(one[g].variant()) == g && CapitalCommoner.skin(one[g].variant()) == skin && CapitalCommoner.tier(one[g].variant()) == g % 3,
                    "group " + g + " should spawn as itself, in its wealth tier");
            float hp = one[g].getHealth();
            check(h, !one[g].hurtServer(level, level.damageSources().generic(), 10) && one[g].getHealth() == hp, "group " + g + " should take no harm");
        }
        check(h, one[CapitalCommoner.BOY].getBbHeight() < one[CapitalCommoner.MAN].getBbHeight() - 0.4F && one[CapitalCommoner.GIRL].getBbHeight() < one[CapitalCommoner.WOMAN].getBbHeight() - 0.4F,
                "children should be smaller than grown-ups");
        check(h, one[CapitalCommoner.MAN].getBbHeight() > 1.7F && one[CapitalCommoner.MAN].getBbHeight() < 2.05F, "a man should stand about 1.85 tall");
        check(h, CapitalCommoner.elder(CapitalCommoner.variant(CapitalCommoner.MAN, CapitalCommonerLook.ELDERLY, 0, 0, 2)) && !CapitalCommoner.elder(CapitalCommoner.variant(CapitalCommoner.BOY, 11, 0, 0, 3)),
                "an old man is an elder, a boy never");
        RandomSource r = RandomSource.create(7);
        for (int i = 0; i < 400; i++) {
            int v = CapitalCommoner.random(r, i % 4, i % 3, i % 5 == 0);
            check(h, CapitalCommoner.group(v) == i % 4 && CapitalCommoner.skin(v) < CapitalCommonerLook.SKINS && CapitalCommoner.tier(v) == i % 3
                    && CapitalCommoner.build(v) < CapitalCommonerLook.BUILDS && CapitalCommoner.pose(v) < CapitalCommonerLook.POSES, "a random variant should be in range: " + v);
        }
        BlockPos start = one[CapitalCommoner.MAN].blockPosition();
        h.runAfterDelay(100, () -> {
            for (CapitalCommoner c : one) {
                check(h, c.isAlive(), "a commoner should still stand");
                check(h, c.position().subtract(net.minecraft.world.phys.Vec3.atBottomCenterOf(c.home)).horizontalDistance() <= CapitalCommoner.ROAM + 6, "a commoner should stay near home");
            }
            check(h, start.distSqr(one[CapitalCommoner.MAN].blockPosition()) < 400, "the man should not wander off");
            h.succeed();
        });
    }

    private CapitalCommonerTest() {}
}
