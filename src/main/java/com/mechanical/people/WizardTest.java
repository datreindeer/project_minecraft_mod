package com.mechanical.people;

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
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import com.mechanical.Coins;
import com.mechanical.clan.Clans;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * wizard: the Wizard keeps the robe colour he is given (and any value is held to the six), belongs to the Wizard Order, and
 * burns a monster in sight with fireballs over a wooden floor without setting a single block alight; monsters take him as a
 * target.
 */
@EventBusSubscriber(modid = MODID)
public final class WizardTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("wizard", () -> WizardTest::wizard);
        TEST_FUNCTIONS.register("wizard_order", () -> WizardTest::order);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : List.of("wizard", "wizard_order")) {
            var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, name), new TestEnvironmentDefinition.AllOf(List.of()));
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, name));
            event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 300, true)));
        }
    }

    private static void wizard(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.OAK_PLANKS);
        Wizard w = h.spawn(Wizards.WIZARD.get(), new BlockPos(3, 1, 8));
        w.setVariant(4);
        h.assertTrue(w.variant() == 4, "the red robe is kept");
        w.setVariant(99);
        h.assertTrue(w.variant() == Wizard.VARIANTS.length - 1, "a robe out of range is held to the last");
        w.setVariant(4);
        h.assertTrue(Tribe.of(Tribe.WIZARDS).name().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                && tc.getKey().equals("tribe.mechanical.wizards"), "the Wizard Order has its name");
        Husk husk = h.spawn(EntityTypes.HUSK, new BlockPos(12, 1, 8)); // a husk does not burn in daylight
        husk.setNoAi(true);
        float max = husk.getMaxHealth();
        h.succeedWhen(() -> {
            h.assertTrue(husk.getHealth() < max || !husk.isAlive(), "the wizard burns the husk with a fireball");
            for (int x = 0; x <= 16; x++)
                for (int z = 0; z <= 16; z++)
                    h.assertFalse(h.getBlockState(new BlockPos(x, 1, z)).is(Blocks.FIRE), "no block is set alight at " + x + "," + z);
        });
    }

    /** The Wizard's shop, talk, standing and ride home; the Order's quest line is empty. */
    private static void order(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 30; x++)
            for (int z = 0; z <= 30; z++) h.setBlock(x, 0, z, Blocks.STONE);
        Wizard w = h.spawn(Wizards.WIZARD.get(), new BlockPos(3, 1, 3));
        ServerPlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "wizard-test"));
        Vec3 start = h.absoluteVec(new Vec3(2.5, 1, 2.5));
        p.snapTo(start.x, start.y, start.z, 0, 0);
        h.assertTrue(OakQuests.Line.WIZARDS.quests().isEmpty(), "the Order's quest line is empty for now");
        var offers = w.getOffers();
        h.assertTrue(offers.size() == 10, "ten offers: " + offers.size());
        h.assertTrue(offers.stream().allMatch(o -> o.getCostA().is(Coins.GOLD_COIN.get())), "all sold for gold");
        h.assertTrue(offers.stream().anyMatch(o -> o.getResult().is(MagicGoods.ARCANE_DUST.get())) && offers.stream().anyMatch(o -> o.getResult().is(MagicGoods.RUNE_OF_WARD.get())),
                "dust and runes for sale");
        h.assertTrue(w.interact(p, InteractionHand.MAIN_HAND, w.position()).consumesAction() && TribeDialog.lastSpeaker(p) == w.getId(), "right-click opens the talk");
        w.home(p);
        h.assertTrue(p.getData(Wizards.HOME_READY) == 0 && p.position().distanceTo(start) < 0.01, "no tribe, no ride home");
        Tribe order = Tribe.of(Tribe.WIZARDS);
        order.addReputation(p, -200);
        h.assertTrue(order.hostileTo(p), "an enemy of the Order");
        w.answer(p, TribeDialog.CHOOSE_TRADE);
        h.assertTrue(w.getTradingPlayer() == null, "no trade with an enemy");
        order.addReputation(p, 200);
        BlockPos pit = h.absolutePos(new BlockPos(20, 1, 20));
        Runnable remove = Clans.testTribeAt(level.getServer(), GlobalPos.of(Level.OVERWORLD, pit), p.getUUID());
        w.home(p);
        h.assertTrue(p.position().distanceTo(Vec3.atCenterOf(pit)) < 12 && p.position().distanceTo(start) > 5, "taken to the tribe's land: " + p.position());
        h.assertTrue(p.getData(Wizards.HOME_READY) > level.getGameTime(), "and the way home rests");
        p.snapTo(start.x, start.y, start.z, 0, 0);
        w.home(p);
        h.assertTrue(p.position().distanceTo(start) < 0.01, "not again before the cooldown");
        remove.run();
        h.succeed();
    }

    private WizardTest() {}
}
