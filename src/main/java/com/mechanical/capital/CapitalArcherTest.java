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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * capital_archer_kinds: every kind in both genders spawns as itself and takes no harm; an archer at its post is at work (mode 2) there;
 * a person talks, the straw target does not and goes back to its spot when moved.
 */
@EventBusSubscriber(modid = MODID)
public final class CapitalArcherTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> KINDS = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "capital_archer_kinds"));

    static {
        TEST_FUNCTIONS.register("capital_archer_kinds", () -> CapitalArcherTest::kinds);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "capital_archers"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(KINDS.identifier(), new FunctionGameTestInstance(KINDS, TestArea.of(env, 100, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    private static void kinds(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = -2; x <= 26; x++)
            for (int z = -2; z <= 14; z++) level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
        CapitalArcher archer = null, butt = null, master = null;
        for (ArcherKind kind : ArcherKind.values()) {
            for (int g = 0; g < 2; g++) {
                BlockPos at = h.absolutePos(new BlockPos(1 + kind.ordinal() * 2, 1, 2 + g * 5));
                CapitalArcher a = CapitalArcher.spawn(level, kind, g == 1, 3, List.of(at), List.of(180));
                check(h, a != null && a.kind() == kind && a.female() == (g == 1) && a.skin() == 3, kind + " (" + g + ") should spawn as itself");
                float hp = a.getHealth();
                check(h, !a.hurtServer(level, level.damageSources().generic(), 10) && a.getHealth() == hp, kind + " should take no harm");
                if (kind == ArcherKind.LONGBOW && g == 0) archer = a;
                if (kind == ArcherKind.TARGET && g == 0) butt = a;
                if (kind == ArcherKind.GUILDMASTER && g == 0) master = a;
            }
        }
        ServerPlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "capital-archer-test"));
        p.snapTo(archer.getX(), archer.getY(), archer.getZ() - 1.5, 0, 0);
        check(h, !butt.interact(p, InteractionHand.MAIN_HAND, butt.position()).consumesAction(), "a straw target has nothing to say");
        master.answer(p, com.mechanical.people.TribeDialog.CHOOSE_JOIN_GUILD);
        check(h, !p.getData(CapitalArcher.ARCHERY_GUILD), "under the guild's level nobody joins");
        com.mechanical.skills.Skills.addXp(p, com.mechanical.skills.Skill.ARCHERY, com.mechanical.skills.Skills.xpForLevel(CapitalArcher.GUILD_LEVEL));
        master.answer(p, com.mechanical.people.TribeDialog.CHOOSE_JOIN_GUILD);
        check(h, p.getData(CapitalArcher.ARCHERY_GUILD), "at the guild's level one joins");
        CapitalArcher shooter = archer, target = butt;
        Vec3 spot = target.position();
        target.teleportTo(spot.x + 2, spot.y, spot.z);
        h.runAfterDelay(40, () -> {
            check(h, shooter.mode() == 2, "an archer at its post should be shooting (mode 2)");
            check(h, target.position().subtract(spot).horizontalDistance() < 0.2, "the target should be back on its spot");
            check(h, shooter.interact(p, InteractionHand.MAIN_HAND, shooter.position()).consumesAction(), "an archer should answer");
            h.succeed();
        });
    }

    private CapitalArcherTest() {}
}
