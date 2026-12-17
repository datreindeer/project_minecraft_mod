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
import net.minecraft.world.item.ItemStack;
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
        TEST_FUNCTIONS.register("wizard_town", () -> WizardTest::town);
        TEST_FUNCTIONS.register("magic_goods", () -> WizardTest::magicGoods);
        TEST_FUNCTIONS.register("wizard_guild", () -> WizardTest::guild);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : List.of("wizard", "wizard_order", "wizard_town", "magic_goods", "wizard_guild")) {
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

    /** The Runed Core recipe: a Runed Shard, Arcane Dust above and below, Superior Arcane Dust left and right, gives one core. */
    private static void magicGoods(GameTestHelper h) {
        ItemStack e = ItemStack.EMPTY, a = new ItemStack(MagicGoods.ARCANE_DUST.get()), s = new ItemStack(MagicGoods.SUPERIOR_ARCANE_DUST.get());
        var grid = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, List.of(e, a, e, s, new ItemStack(StoneWatchers.item("runed_shard")), s, e, a, e));
        ItemStack out = h.getLevel().recipeAccess().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, h.getLevel())
                .orElseThrow(() -> h.assertionException("no Runed Core recipe")).value().assemble(grid);
        h.assertTrue(out.is(MagicGoods.RUNED_CORE.get()) && out.getCount() == 1, "one Runed Core: " + out);
        h.assertTrue(WizardGoods.BUY.stream().anyMatch(b -> b.goods().get() == MagicGoods.RUNED_CORE.get()), "Wizards buy the Runed Core");
        h.succeed();
    }

    /** The Wizard's shop (sales and purchases), talk, quest line, standing and ride home. */
    private static void order(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 30; x++)
            for (int z = 0; z <= 30; z++) h.setBlock(x, 0, z, Blocks.STONE);
        Wizard w = h.spawn(Wizards.WIZARD.get(), new BlockPos(3, 1, 3));
        ServerPlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "wizard-test"));
        Vec3 start = h.absoluteVec(new Vec3(2.5, 1, 2.5));
        p.snapTo(start.x, start.y, start.z, 0, 0);
        var offers = w.getOffers();
        h.assertTrue(offers.size() == WizardGoods.SELL.size() + WizardGoods.BUY.size(), "sales and purchases: " + offers.size());
        h.assertTrue(offers.stream().limit(WizardGoods.SELL.size()).allMatch(o -> o.getCostA().is(Coins.GOLD_COIN.get())), "all sold for gold");
        // buying pays clearly less than selling: no item can be bought back at a profit
        for (var b : WizardGoods.BUY) {
            int paid = b.coins() * (b.coin().get() == Coins.GOLD_COIN.get() ? Coins.GOLD : Coins.SILVER) / b.count();
            for (var sell : WizardGoods.SELL)
                if (sell.goods().get() == b.goods().get()) h.assertTrue(paid * 2 <= sell.gold() * Coins.GOLD / sell.count(), "a Wizard pays well under his price for " + b.goods().get());
        }
        h.assertTrue(offers.stream().anyMatch(o -> o.getCostA().is(MagicGoods.ARCANE_DUST.get()) && o.getResult().is(Coins.SILVER_COIN.get())), "he buys dust for coins");
        h.assertTrue(offers.stream().anyMatch(o -> o.getCostA().is(StoneWatchers.item("flawless_diamond"))), "he buys a flawless diamond");
        h.assertTrue(offers.stream().limit(WizardGoods.SELL.size()).allMatch(o -> MagicGoods.RUNES.stream().anyMatch(r -> o.getResult().is(r.get())))
                && WizardGoods.SELL.size() == MagicGoods.RUNES.size() - 1, "he sells every rune but the Mother Phantom's, and nothing else");
        for (var magic : List.of(MagicGoods.ARCANE_DUST, MagicGoods.SUPERIOR_ARCANE_DUST, MagicGoods.STARFALL_SHARD, MagicGoods.UNCUT_SEERS_EYE,
                MagicGoods.SEERS_EYE, MagicGoods.RUNED_CORE, MagicGoods.ATLAS_CHARM))
            h.assertTrue(offers.stream().anyMatch(o -> o.getCostA().is(magic.get())), "he buys " + magic.getId());
        h.assertTrue(w.interact(p, InteractionHand.MAIN_HAND, w.position()).consumesAction() && TribeDialog.lastSpeaker(p) == w.getId(), "right-click opens the talk");
        h.assertTrue(TribeDialog.wasOffered(p, w.getId(), TribeDialog.CHOOSE_QUEST), "a quest button");
        // the quest line: four tasks done by bringing what they ask, rewards given, standing raised; the fifth is the Mage Guild's fee
        OakQuests.Line line = OakQuests.Line.WIZARDS;
        h.assertTrue(line.quests().size() == 5 && OakQuests.of(line, p).stage() == 0, "five tasks, at the first");
        int standing = Tribe.of(Tribe.WIZARDS).reputation(p);
        p.getInventory().add(new ItemStack(MagicGoods.ARCANE_DUST.get(), 5));
        h.assertTrue(OakQuests.handIn(line, p) == 5 && OakQuests.of(line, p).delivered() == 5, "a part hand-in is kept");
        p.getInventory().add(new ItemStack(MagicGoods.ARCANE_DUST.get(), 9));
        h.assertTrue(OakQuests.handIn(line, p) == 7 && OakQuests.of(line, p).stage() == 1, "the first task is done");
        h.assertTrue(p.getInventory().countItem(MagicGoods.RUNE_OF_LIGHT.get()) == 1 && p.getInventory().countItem(MagicGoods.ARCANE_DUST.get()) == 2, "the rune is the reward");
        h.assertTrue(Tribe.of(Tribe.WIZARDS).reputation(p) == standing + OakQuests.STANDING_PER_QUEST, "standing with the Order rose");
        p.getInventory().add(new ItemStack(MagicGoods.STARFALL_SHARD.get(), 8));
        h.assertTrue(OakQuests.handIn(line, p) == 8 && OakQuests.of(line, p).stage() == 2, "the shards are done");
        h.assertTrue(p.getInventory().countItem(MagicGoods.RUNE_OF_WARD.get()) == 1 && p.getInventory().countItem(StoneWatchers.item("flawless_sapphire")) == 1,
                "a Rune of Ward and a flawless sapphire");
        p.getInventory().add(new ItemStack(MagicGoods.UNCUT_SEERS_EYE.get()));
        h.assertTrue(OakQuests.handIn(line, p) == 0, "the uncut eye will not do");
        p.getInventory().add(new ItemStack(MagicGoods.SEERS_EYE.get()));
        h.assertTrue(OakQuests.handIn(line, p) == 1 && OakQuests.of(line, p).stage() == 3, "the cut eye is done");
        h.assertTrue(p.getInventory().countItem(MagicGoods.RUNE_OF_FROST.get()) == 2 && p.getInventory().countItem(Coins.GOLD_COIN.get()) == 2, "two Runes of Frost and gold");
        p.getInventory().add(new ItemStack(MagicGoods.RUNED_CORE.get()));
        h.assertTrue(OakQuests.handIn(line, p) == 1 && OakQuests.of(line, p).stage() == 4, "the Runed Core is done");
        h.assertTrue(p.getInventory().countItem(MagicGoods.ATLAS_CHARM.get()) == 1, "the Atlas Charm is the reward");
        p.getInventory().add(new ItemStack(Coins.GOLD_COIN.get(), 30));
        h.assertTrue(OakQuests.handIn(line, p) == 0 && OakQuests.of(line, p).stage() == 4 && p.getInventory().countItem(Coins.GOLD_COIN.get()) == 32,
                "the guild's fee is not handed to a Wizard");
        // a line begun before the rework: the first three tasks carry over, anything past them stands at the Runed Core
        h.assertTrue(OakQuests.fromOldWizardLine(new OakQuests.Progress(1, 5, false)).equals(new OakQuests.Progress(1, 5, false)), "old shards kept");
        h.assertTrue(OakQuests.fromOldWizardLine(new OakQuests.Progress(4, 2, false)).equals(new OakQuests.Progress(3, 0, false)), "old Runed Shards: at the core");
        h.assertTrue(OakQuests.fromOldWizardLine(new OakQuests.Progress(5, 0, false)).equals(new OakQuests.Progress(3, 0, false)), "the old line done: at the core");
        OakQuests.set(line, p, null);
        // a sale: he buys the dust (the trade is counted for the Order)
        w.setTradingPlayer(p);
        var buy = w.getOffers().stream().filter(o -> o.getCostA().is(MagicGoods.ARCANE_DUST.get())).findFirst().orElseThrow();
        int before = Tribe.of(Tribe.WIZARDS).reputation(p);
        w.notifyTrade(buy);
        h.assertTrue(buy.getUses() == 1 && Tribe.of(Tribe.WIZARDS).reputation(p) == before + Tribe.TRADE, "the sale counts");
        w.setTradingPlayer(null);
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
        try {
            w.home(p);
            // (a player without a connection does not move, so look for the stone and the rest it set)
            h.assertTrue(com.mechanical.worldgen.Waystones.findStone(level, pit.getX() + 4, pit.getZ() + 4) != null, "a waystone stands by the tribe's pit");
            h.assertTrue(p.getData(Wizards.HOME_READY) == level.getGameTime() + Wizard.HOME_COOLDOWN, "and the way home rests");
            long soon = level.getGameTime() + 500;
            p.setData(Wizards.HOME_READY, soon);
            w.home(p);
            h.assertTrue(p.getData(Wizards.HOME_READY) == soon, "not again before the cooldown");
        } finally {
            remove.run();
        }
        h.succeed();
    }

    /** A town's Wizard: Mage Guild button and its answer, and a new one takes the seat when he dies. */
    private static void town(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 20; x++)
            for (int z = 0; z <= 20; z++) h.setBlock(x, 0, z, Blocks.STONE);
        ServerPlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "wizard-town-test"));
        Vec3 start = h.absoluteVec(new Vec3(2.5, 1, 2.5));
        p.snapTo(start.x, start.y, start.z, 0, 0);
        Wizard wanderer = h.spawn(Wizards.WIZARD.get(), new BlockPos(4, 1, 4));
        h.assertFalse(wanderer.isTownWizard(), "a wanderer");
        wanderer.interact(p, InteractionHand.MAIN_HAND, wanderer.position());
        h.assertFalse(TribeDialog.wasOffered(p, wanderer.getId(), TribeDialog.CHOOSE_GUILD), "no Mage Guild for a wanderer");
        BlockPos hall = h.absolutePos(new BlockPos(8, 1, 8));
        UUID town = UUID.randomUUID();
        Wizard w = h.spawn(Wizards.TOWN_WIZARD.get(), new BlockPos(8, 1, 8));
        w.settle(hall);
        w.setTown(town);
        h.assertTrue(w.isTownWizard() && w.hall().equals(hall), "a resident");
        w.interact(p, InteractionHand.MAIN_HAND, w.position());
        h.assertTrue(TribeDialog.wasOffered(p, w.getId(), TribeDialog.CHOOSE_GUILD) && TribeDialog.wasOffered(p, w.getId(), TribeDialog.CHOOSE_TRADE),
                "the Mage Guild beside trade");
        w.answer(p, TribeDialog.CHOOSE_GUILD);
        h.assertTrue(TribeDialog.lastSpeaker(p) == w.getId() && !TribeDialog.wasOffered(p, w.getId(), TribeDialog.CHOOSE_GUILD), "he answers, with no buttons");
        // what he says: not worthy, then (on the Order's last task) go to the capital, then (a member) one of us
        h.assertTrue(said(p, "talk.mechanical.wizard.not_worthy"), "not worthy before the last task");
        OakQuests.set(OakQuests.Line.WIZARDS, p, new OakQuests.Progress(WizardGoods.QUESTS.size() - 1, 0, false));
        w.answer(p, TribeDialog.CHOOSE_GUILD);
        h.assertTrue(said(p, "talk.mechanical.wizard.guild.capital"), "on the last task: the Guild Master waits in the capital");
        p.setData(Wizards.MAGE_GUILD, true);
        w.answer(p, TribeDialog.CHOOSE_GUILD);
        h.assertTrue(said(p, "talk.mechanical.wizard.guild.member"), "a member: one of us");
        p.setData(Wizards.MAGE_GUILD, false);
        OakQuests.set(OakQuests.Line.WIZARDS, p, null);
        w.die(level.damageSources().generic());
        h.assertTrue(Wizards.Seat.get(level).empty.containsKey(town), "the seat is empty");
        Wizard back = Wizards.Seat.arrive(level, town, hall);
        h.assertTrue(back != null && back.isTownWizard() && back.hall().equals(hall) && back.townId().equals(town) && back instanceof TownWizard, "a new Wizard takes the seat, a town one");
        Wizards.Seat.get(level).empty.remove(town);
        h.succeed();
    }

    private static boolean said(ServerPlayer p, String key) {
        return TribeDialog.lastText(p) != null && TribeDialog.lastText(p).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                && tc.getKey().equals(key);
    }

    /** The Guild Master: who he takes in, the fee (too little refused, nothing taken), and joining finishes the Order's line. */
    private static void guild(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.STONE);
        ServerPlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "wizard-guild-test"));
        Vec3 start = h.absoluteVec(new Vec3(2.5, 1, 2.5));
        p.snapTo(start.x, start.y, start.z, 0, 0);
        GuildMaster gm = h.spawn(Wizards.GUILD_MASTER.get(), new BlockPos(4, 1, 4));
        OakQuests.Line line = OakQuests.Line.WIZARDS;
        int last = WizardGoods.QUESTS.size() - 1;
        h.assertTrue(WizardGoods.QUESTS.get(last).task() == OakQuests.Task.FEE && WizardGoods.QUESTS.get(last).count() == WizardGoods.GUILD_FEE
                && WizardGoods.GUILD_FEE == 20, "the last task: twenty gold to the Guild Master");
        h.assertTrue(gm.getMaxHealth() > 30, "sturdier than a Wizard");
        p.getInventory().add(new ItemStack(Coins.GOLD_COIN.get(), 25));
        gm.interact(p, InteractionHand.MAIN_HAND, gm.position());
        h.assertTrue(said(p, "talk.mechanical.guild_master.not_yet") && !TribeDialog.wasOffered(p, gm.getId(), TribeDialog.CHOOSE_JOIN), "not sent by the Order: no fee taken");
        h.assertFalse(GuildMaster.join(p), "no joining before the last task");
        OakQuests.set(line, p, new OakQuests.Progress(last, 0, false));
        // too little gold: refused, nothing taken
        p.getInventory().clearContent();
        p.getInventory().add(new ItemStack(Coins.GOLD_COIN.get(), 19));
        gm.interact(p, InteractionHand.MAIN_HAND, gm.position());
        h.assertTrue(said(p, "talk.mechanical.guild_master.fee") && TribeDialog.wasOffered(p, gm.getId(), TribeDialog.CHOOSE_JOIN), "on the last task he asks the fee");
        gm.answer(p, TribeDialog.CHOOSE_JOIN);
        h.assertTrue(said(p, "talk.mechanical.guild_master.poor") && p.getInventory().countItem(Coins.GOLD_COIN.get()) == 19 && !Wizards.guildMember(p)
                && OakQuests.of(line, p).stage() == last, "nineteen gold is not enough, and none is taken");
        // twenty: a member, the line finished, standing gained
        p.getInventory().add(new ItemStack(Coins.GOLD_COIN.get(), 3));
        int standing = Tribe.of(Tribe.WIZARDS).reputation(p);
        gm.interact(p, InteractionHand.MAIN_HAND, gm.position());
        gm.answer(p, TribeDialog.CHOOSE_JOIN);
        h.assertTrue(said(p, "talk.mechanical.guild_master.welcome") && Wizards.guildMember(p), "paid: a member of the Mage Guild");
        h.assertTrue(p.getInventory().countItem(Coins.GOLD_COIN.get()) == 2, "twenty gold taken: " + p.getInventory().countItem(Coins.GOLD_COIN.get()));
        h.assertTrue(OakQuests.of(line, p).finished(line), "the Order's line is finished");
        h.assertTrue(Tribe.of(Tribe.WIZARDS).reputation(p) == standing + OakQuests.STANDING_PER_QUEST, "standing with the Order rose");
        h.assertFalse(GuildMaster.join(p), "a member does not pay twice");
        gm.interact(p, InteractionHand.MAIN_HAND, gm.position());
        h.assertTrue(said(p, "talk.mechanical.guild_master.member") && !TribeDialog.wasOffered(p, gm.getId(), TribeDialog.CHOOSE_JOIN), "he greets a member");
        p.setData(Wizards.MAGE_GUILD, false);
        OakQuests.set(line, p, null);
        h.succeed();
    }

    private WizardTest() {}
}
