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
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * capital_citizens_people: every role in both genders spawns as itself, takes no harm, the children are small, and one of them is at
 * work (mode 2) at its post and answers a right click.
 */
@EventBusSubscriber(modid = MODID)
public final class CapitalCitizenTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> PEOPLE = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "capital_citizens_people"));

    static {
        TEST_FUNCTIONS.register("capital_citizens_people", () -> CapitalCitizenTest::people);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "capital_citizens"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(PEOPLE.identifier(), new FunctionGameTestInstance(PEOPLE, TestArea.of(env, 100, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    private static void people(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = -2; x <= 18; x++)
            for (int z = -2; z <= 18; z++) level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
        CapitalCitizen first = null;
        for (CitizenRole role : CitizenRole.values()) {
            for (int g = 0; g < 2; g++) {
                BlockPos at = h.absolutePos(new BlockPos(1 + role.ordinal() % 8 * 2, 1, 1 + role.ordinal() / 8 * 4 + g * 2));
                CapitalCitizen p = CapitalCitizen.spawn(level, role, g == 1, 3, List.of(at), List.of(0));
                check(h, p != null && p.role() == role && p.female() == (g == 1) && p.skin() == 3, role + " (" + g + ") should spawn as itself");
                float hp = p.getHealth();
                check(h, !p.hurtServer(level, level.damageSources().generic(), 10) && p.getHealth() == hp, role + " should take no harm");
                check(h, (p.getBbHeight() < 1.5F) == role.child(), role + " has the wrong size");
                if (first == null) first = p;
            }
        }
        CapitalCitizen one = first;
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "capital-citizen-test"));
        player.snapTo(one.getX(), one.getY(), one.getZ() + 1.5, 180, 0);
        h.runAfterDelay(40, () -> {
            check(h, one.mode() == 2, "one at its post should be at work (mode 2)");
            check(h, one.interact(player, InteractionHand.MAIN_HAND, one.position()).consumesAction(), "a right click should get an answer");
            h.succeed();
        });
    }

    private CapitalCitizenTest() {}
}
