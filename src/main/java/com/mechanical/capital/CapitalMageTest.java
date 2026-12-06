package com.mechanical.capital;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.people.GuildMaster;
import com.mechanical.people.Wizards;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * capital_mage_kinds: every kind in both genders spawns as itself and takes no harm; a mage set at a post is at work (mode 2) there; the
 * Capital's Guild Master takes no harm, still talks and is back on his spot after being moved (one from an egg can be hurt).
 */
@EventBusSubscriber(modid = MODID)
public final class CapitalMageTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> KINDS = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "capital_mage_kinds"));

    static {
        TEST_FUNCTIONS.register("capital_mage_kinds", () -> CapitalMageTest::kinds);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "capital_mages"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(KINDS.identifier(), new FunctionGameTestInstance(KINDS, TestArea.of(env, 100, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    private static void kinds(GameTestHelper h) {
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        for (int x = -2; x <= 32; x++)
            for (int z = -2; z <= 14; z++) level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
        CapitalMage first = null;
        for (MageKind kind : MageKind.values()) {
            for (int g = 0; g < 2; g++) {
                BlockPos at = h.absolutePos(new BlockPos(1 + kind.ordinal() * 2, 1, 2 + g * 5));
                CapitalMage m = CapitalMage.spawn(level, kind, g == 1, 3, List.of(at), List.of(180));
                check(h, m != null && m.kind() == kind && m.female() == (g == 1) && m.skin() == 3, kind + " (" + g + ") should spawn as itself");
                float hp = m.getHealth();
                check(h, !m.hurtServer(level, level.damageSources().generic(), 10) && m.getHealth() == hp, kind + " should take no harm");
                if (kind == MageKind.PYROMANCER && g == 0) first = m;
            }
        }
        BlockPos spot = h.absolutePos(new BlockPos(30, 1, 8));
        GuildMaster master = CapitalMageSpawns.master(level, spot, 180, ChunkPos.containing(spot));
        check(h, master != null, "the Capital's Guild Master should spawn");
        float full = master.getHealth();
        check(h, !master.hurtServer(level, level.damageSources().generic(), 10) && master.getHealth() == full && !master.canBeSeenAsEnemy(),
                "the Capital's Guild Master should take no harm");
        GuildMaster egg = h.spawn(Wizards.GUILD_MASTER.get(), new BlockPos(30, 1, 2));
        check(h, egg.hurtServer(level, level.damageSources().generic(), 1) && egg.canBeSeenAsEnemy(), "any other Guild Master is as before");
        egg.discard();
        ServerPlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "capital-mage-test"));
        p.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() - 1.5, 0, 0);
        check(h, master.interact(p, InteractionHand.MAIN_HAND, master.position()).consumesAction(), "he should still open his dialog");
        master.teleportTo(spot.getX() + 3.5, spot.getY(), spot.getZ() + 0.5);
        CapitalMage worker = first;
        h.runAfterDelay(40, () -> {
            check(h, worker.mode() == 2, "a mage at its post should be at work (mode 2)");
            check(h, master.position().subtract(Vec3.atBottomCenterOf(spot)).horizontalDistance() < 0.8, "the Guild Master should be back on his spot");
            master.discard();
            h.succeed();
        });
    }

    private CapitalMageTest() {}
}
