package com.mechanical.magic;

import static com.mechanical.Mechanical.MODID;

import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;

import com.mechanical.TestArea;
import com.mechanical.Trees;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Mana: the milestone table, regen, spending, awakening by a magical item and the MAX_SOURCES hook. */
@EventBusSubscriber(modid = MODID)
public final class ManaTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "mana"));

    static {
        TEST_FUNCTIONS.register("mana", () -> ManaTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "mana"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "mana"), new FunctionGameTestInstance(TEST, TestArea.of(env, 20, true)));
    }

    private static void magicLevel(Player p, int level) {
        var xp = new HashMap<>(p.getData(Skills.XP.get()));
        xp.put(Skill.MAGIC.key(), Skills.xpForLevel(level));
        p.setData(Skills.XP.get(), xp);
    }

    private static void test(GameTestHelper h) {
        ToDoubleFunction<Player> staff = p -> 70;
        try {
            int[][] table = {{1, 30}, {9, 30}, {10, 35}, {40, 50}, {50, 60}, {60, 65}, {90, 80}, {99, 80}, {100, 100}};
            for (int[] row : table) h.assertTrue(Mana.milestoneMax(row[0]) == row[1], "milestone max at " + row[0] + " = " + Mana.milestoneMax(row[0]));

            // a FakePlayer: synced attachments need a connection, which the mock player lacks
            ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "mana"));
            for (int[] row : new int[][] {{1, 30}, {10, 35}, {50, 60}, {100, 100}}) {
                magicLevel(p, row[0]);
                h.assertTrue(Mana.max(p) == row[1], "max at MAGIC " + row[0] + " = " + Mana.max(p));
            }
            // the perks: regen is the base + 0.5 % a level, counted once; Spell Power the same share of every spell
            h.assertTrue(Math.abs(Mana.regen(p) - Mana.BASE_REGEN * 1.5) < 1e-5 && Math.abs(Spells.spellPower(p) - 1.5) < 1e-5, "MAGIC 100: regen and power x1.5: " + Mana.regen(p) + " " + Spells.spellPower(p));
            magicLevel(p, 1);

            // awakening: an oak log does nothing, a moonwood log wakes the player with full mana
            h.assertTrue(!Mana.awakened(p) && Mana.get(p) == 0, "a fresh player is not awake");
            p.getInventory().setItem(3, new ItemStack(Items.OAK_LOG));
            Mana.step(p);
            h.assertTrue(!Mana.awakened(p), "an oak log is not magical");
            p.getInventory().setItem(4, new ItemStack(Trees.WOODS.get("moonwood").log().get()));
            Mana.step(p);
            h.assertTrue(Mana.awakened(p) && Mana.get(p) == 30, "a moonwood log wakes the player, mana full: " + Mana.get(p));
            h.assertTrue(!Mana.awaken(p), "awakening happens once");

            // spending
            h.assertTrue(Mana.trySpend(p, 20) && Mana.get(p) == 10, "spend 20 of 30");
            h.assertTrue(!Mana.trySpend(p, 10.5F) && Mana.get(p) == 10, "cannot spend more than there is");
            h.assertTrue(Mana.trySpend(p, 10) && Mana.get(p) == 0, "spend the rest");

            // regen: 200 ticks (20 steps) at about 0.5/s is about 5 mana
            for (int i = 0; i < 200 / Mana.STEP; i++) Mana.step(p);
            float expected = Mana.regen(p) * 10;
            h.assertTrue(Math.abs(Mana.get(p) - expected) < 0.01F && expected > 4.9F && expected < 5.1F, "regen over 10 s: " + Mana.get(p) + " expected " + expected);

            // a staff's +70 through the hook, and the cap falls back when it is gone
            Mana.MAX_SOURCES.add(staff);
            h.assertTrue(Mana.max(p) == 100, "MAX_SOURCES adds to max: " + Mana.max(p));
            Mana.set(p, 100);
            Mana.MAX_SOURCES.remove(staff);
            Mana.step(p);
            h.assertTrue(Mana.get(p) == 30, "mana falls to the max when the source is gone: " + Mana.get(p));
            Mana.add(p, 50);
            h.assertTrue(Mana.get(p) == 30, "add stays within max");
            h.succeed();
        } catch (RuntimeException e) {
            e.printStackTrace();
            throw h.assertionException(e + " at " + java.util.Arrays.toString(java.util.Arrays.copyOf(e.getStackTrace(), 6)));
        } finally {
            Mana.MAX_SOURCES.remove(staff);
        }
    }
}
