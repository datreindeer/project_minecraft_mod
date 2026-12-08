package com.mechanical.capital;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * capital_melee_kinds: every kind in both genders spawns as itself with its act and takes no harm; the spawn table stands on the Capital's
 * plan with every sparring pair face to face at its distance; a pair set at its posts keeps the same mode; one talked to opens its dialog.
 */
@EventBusSubscriber(modid = MODID)
public final class CapitalMeleeTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> KINDS = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "capital_melee_kinds"));

    static {
        TEST_FUNCTIONS.register("capital_melee_kinds", () -> CapitalMeleeTest::kinds);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "capital_melee"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(KINDS.identifier(), new FunctionGameTestInstance(KINDS, TestArea.of(env, 100, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    private static void kinds(GameTestHelper h) {
        var level = h.getLevel();
        for (int x = -2; x <= 32; x++)
            for (int z = -2; z <= 14; z++) level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
        MeleeKind.Act[] acts = MeleeKind.Act.values();
        for (MeleeKind kind : MeleeKind.values()) {
            for (int g = 0; g < 2; g++) {
                BlockPos at = h.absolutePos(new BlockPos(1 + kind.ordinal() * 2, 1, 2 + g * 4));
                MeleeKind.Act act = acts[kind.ordinal() % acts.length];
                CapitalFighter m = CapitalFighter.spawn(level, kind, g == 1, 4, act, List.of(at), List.of(180));
                check(h, m != null && m.kind() == kind && m.female() == (g == 1) && m.skin() == 4 && m.act() == act && !m.placed(), kind + " (" + g + ") should spawn as itself");
                float hp = m.getHealth();
                check(h, !m.hurtServer(level, level.damageSources().generic(), 10) && m.getHealth() == hp, kind + " should take no harm");
            }
        }
        for (CapitalMeleeSpawns.Spot a : CapitalMeleeSpawns.SPOTS) {
            for (int[] stop : a.stops())
                check(h, CapitalPatrols.floor(0, stop[0], stop[1]) != Integer.MIN_VALUE, a.kind() + " stands off the plan");
            if (a.act() != MeleeKind.Act.SPAR_A) continue;
            int gap = a.kind() == MeleeKind.BRAWLER ? 1 : 2;
            check(h, CapitalMeleeSpawns.SPOTS.stream().anyMatch(b -> b.act() == MeleeKind.Act.SPAR_B && b.stops()[0][0] == a.stops()[0][0] + gap
                    && b.stops()[0][1] == a.stops()[0][1] && a.yaws()[0] == 270 && b.yaws()[0] == 90), a.kind() + " has no partner face to face");
        }
        // one set by the guild's build stands at real furniture: it is itself, and its model's own props are left out
        CapitalFighter set = CapitalMeleeYard.fighter(level, 23, h.absolutePos(new BlockPos(30, 1, 2)), 180);
        check(h, set != null && set.placed() && set.kind() == MeleeKind.ARMOURER && set.act() == MeleeKind.Act.OWN && !set.female(), "the armourer set by the build: " + set);
        BlockPos left = h.absolutePos(new BlockPos(26, 1, 10));
        CapitalFighter a = CapitalFighter.spawn(level, MeleeKind.RECRUIT, false, 0, MeleeKind.Act.SPAR_A, List.of(left), List.of(270));
        CapitalFighter b = CapitalFighter.spawn(level, MeleeKind.RECRUIT, true, 1, MeleeKind.Act.SPAR_B, List.of(left.east(2)), List.of(90));
        ServerPlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "capital-melee-test"));
        p.snapTo(left.getX() + 0.5, left.getY(), left.getZ() - 1.5, 0, 0);
        check(h, b.interact(p, InteractionHand.MAIN_HAND, b.position()).consumesAction(), "a fighter should open its dialog");
        h.runAfterDelay(40, () -> {
            // b was spoken to and holds still, so a is compared with the clock both follow
            check(h, a.mode() == (level.getGameTime() % 1600 < 1300 ? 2 : 0) || level.getGameTime() % 1600 % 1300 < 2, "a sparring pair should follow the world's clock");
            h.succeed();
        });
    }

    private CapitalMeleeTest() {}
}
