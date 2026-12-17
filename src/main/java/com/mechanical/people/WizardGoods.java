package com.mechanical.people;

import java.util.List;
import java.util.function.Supplier;

import com.mechanical.Coins;
import com.mechanical.people.OakQuests.Quest;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * Everything a Wizard charges, pays and gives, in ONE place so the numbers are easy to change: {@link #SELL} (what he sells
 * for gold coins: only runes), {@link #BUY} (what he buys, clearly cheaper than he sells) and {@link #QUESTS} (the Order's line:
 * collect magic goods, then join the Mage Guild; each finished quest also gives {@link OakQuests#STANDING_PER_QUEST} standing with the Wizard Order).
 * Items of other mods' files (gems, Rift) are looked up by id when the shop opens.
 */
public final class WizardGoods {
    private static Supplier<Item> id(String id) {
        return () -> StoneWatchers.item(id);
    }

    private static Supplier<ItemStack> give(Supplier<? extends Item> item, int n) {
        return () -> new ItemStack(item.get(), n);
    }

    /** He sells: {@code goods} x {@code count} for {@code gold} gold coins; {@code uses} before he restocks (next day). */
    record Sell(Supplier<? extends Item> goods, int count, int gold, int uses) {}

    /** He buys: {@code count} of {@code goods} for {@code coins} of {@code coin}; {@code uses} before he stops for the day. */
    record Buy(Supplier<? extends Item> goods, int count, Supplier<? extends Item> coin, int coins, int uses) {}

    // ---- PRICES: edit here ----
    /** Only the runes, but not the Rune of the Brood (that is the Mother Phantom's own): everything a task asks for is found in the world (docs/wizard-quest-plan.md). */
    static final List<Sell> SELL = List.of(
            new Sell(MagicGoods.RUNE_OF_FLAME, 1, 5, 3), new Sell(MagicGoods.RUNE_OF_FROST, 1, 5, 3),
            new Sell(MagicGoods.RUNE_OF_LIGHT, 1, 5, 3), new Sell(MagicGoods.RUNE_OF_WARD, 1, 5, 3),
            // the rarer ones, which creatures of their kind also drop (magic.RuneDrops)
            new Sell(MagicGoods.RUNE_OF_STORM, 1, 8, 2), new Sell(MagicGoods.RUNE_OF_GALE, 1, 8, 2),
            new Sell(MagicGoods.RUNE_OF_STONE, 1, 8, 2), new Sell(MagicGoods.RUNE_OF_GROWTH, 1, 8, 2),
            new Sell(MagicGoods.RUNE_OF_SHADE, 1, 8, 2), new Sell(MagicGoods.RUNE_OF_GRAVE, 1, 8, 2),
            new Sell(MagicGoods.RUNE_OF_BLOOD, 1, 8, 2), new Sell(MagicGoods.RUNE_OF_MIND, 1, 8, 2));

    /** About a third of the selling price for magic goods; rare finds are paid by how hard they are to come by. */
    static final List<Buy> BUY = List.of(
            // magic goods
            new Buy(MagicGoods.ARCANE_DUST, 6, Coins.SILVER_COIN, 2, 8), new Buy(MagicGoods.STARFALL_SHARD, 4, Coins.SILVER_COIN, 2, 8),
            // the Ember Enderman's dust (9x the plain dust) and the Runed Core (over three Runed Shards)
            new Buy(MagicGoods.SUPERIOR_ARCANE_DUST, 1, Coins.SILVER_COIN, 3, 6), new Buy(MagicGoods.RUNED_CORE, 1, Coins.GOLD_COIN, 2, 2),
            new Buy(MagicGoods.UNCUT_SEERS_EYE, 1, Coins.SILVER_COIN, 6, 4), new Buy(MagicGoods.ATLAS_CHARM, 1, Coins.GOLD_COIN, 3, 1),
            new Buy(MagicGoods.SEERS_EYE, 1, Coins.GOLD_COIN, 1, 4), new Buy(MagicGoods.EMBERHEART, 1, Coins.GOLD_COIN, 1, 4),
            new Buy(MagicGoods.DAWNSTONE, 1, Coins.GOLD_COIN, 1, 4), new Buy(MagicGoods.NIGHTGLASS, 1, Coins.GOLD_COIN, 1, 4),
            new Buy(MagicGoods.PHANTOM_EYE, 1, Coins.GOLD_COIN, 3, 2), new Buy(MagicGoods.RUNE_OF_BROOD, 1, Coins.GOLD_COIN, 3, 2),
            new Buy(MagicGoods.RUNE_OF_FLAME, 1, Coins.GOLD_COIN, 2, 3), new Buy(MagicGoods.RUNE_OF_FROST, 1, Coins.GOLD_COIN, 2, 3),
            new Buy(MagicGoods.RUNE_OF_LIGHT, 1, Coins.GOLD_COIN, 2, 3), new Buy(MagicGoods.RUNE_OF_WARD, 1, Coins.GOLD_COIN, 2, 3),
            new Buy(MagicGoods.RUNE_OF_STORM, 1, Coins.GOLD_COIN, 3, 2), new Buy(MagicGoods.RUNE_OF_GALE, 1, Coins.GOLD_COIN, 3, 2),
            new Buy(MagicGoods.RUNE_OF_STONE, 1, Coins.GOLD_COIN, 3, 2), new Buy(MagicGoods.RUNE_OF_GROWTH, 1, Coins.GOLD_COIN, 3, 2),
            new Buy(MagicGoods.RUNE_OF_SHADE, 1, Coins.GOLD_COIN, 3, 2), new Buy(MagicGoods.RUNE_OF_GRAVE, 1, Coins.GOLD_COIN, 3, 2),
            new Buy(MagicGoods.RUNE_OF_BLOOD, 1, Coins.GOLD_COIN, 3, 2), new Buy(MagicGoods.RUNE_OF_MIND, 1, Coins.GOLD_COIN, 3, 2),
            // the fallen star itself, dug out whole with Silk Touch (MeteorCrater)
            new Buy(() -> com.mechanical.worldgen.MeteorCrater.METEORITE.get().asItem(), 1, Coins.GOLD_COIN, 1, 2),
            // gemstones (Gemstones): flawless cuts
            new Buy(id("flawless_amethyst"), 1, Coins.GOLD_COIN, 1, 4), new Buy(id("flawless_emerald"), 1, Coins.GOLD_COIN, 2, 4),
            new Buy(id("flawless_diamond"), 1, Coins.GOLD_COIN, 3, 4),
            // Rift finds (docs/rift-items.md)
            new Buy(id("sunless_ash"), 4, Coins.SILVER_COIN, 3, 6), new Buy(id("husk_marrow"), 4, Coins.SILVER_COIN, 3, 6),
            new Buy(id("ichor_clot"), 4, Coins.SILVER_COIN, 3, 6), new Buy(id("wraith_thread"), 2, Coins.SILVER_COIN, 3, 6),
            new Buy(id("runed_shard"), 1, Coins.SILVER_COIN, 6, 6), new Buy(id("umbrite_nugget"), 1, Coins.GOLD_COIN, 1, 4),
            new Buy(id("umbrite_ingot"), 1, Coins.GOLD_COIN, 8, 2), new Buy(id("flawless_bleedstone"), 1, Coins.GOLD_COIN, 4, 3),
            new Buy(id("flawless_duskglass"), 1, Coins.GOLD_COIN, 5, 3), new Buy(id("flawless_grave_onyx"), 1, Coins.GOLD_COIN, 6, 3),
            new Buy(id("flawless_eyestone"), 1, Coins.GOLD_COIN, 8, 2));

    /** What the Guild Master of the Mage Guild asks to take a member in (GuildMaster): the Order's last task. */
    public static final int GUILD_FEE = 20;

    /**
     * The Order's quest line (docs/wizard-quest-plan.md): dust, star shards, the cut Seer's Eye and a Runed Core, each found
     * further out in the world, then the journey to the capital. The last task is not handed in to a Wizard: paying
     * {@link #GUILD_FEE} gold to the Guild Master finishes it and makes the player a member (GuildMaster#join).
     */
    public static final List<Quest> QUESTS = List.of(
            new Quest("dust", MagicGoods.ARCANE_DUST, 12, List.of(give(MagicGoods.RUNE_OF_LIGHT, 1))),
            new Quest("shards", MagicGoods.STARFALL_SHARD, 8, List.of(give(MagicGoods.RUNE_OF_WARD, 1), give(id("flawless_sapphire"), 1))),
            new Quest("eye", MagicGoods.SEERS_EYE, 1, List.of(give(MagicGoods.RUNE_OF_FROST, 2), give(Coins.GOLD_COIN, 2))),
            new Quest("core", MagicGoods.RUNED_CORE, 1, List.of(give(MagicGoods.ATLAS_CHARM, 1))),
            new Quest("guild", OakQuests.Task.FEE, Coins.GOLD_COIN, GUILD_FEE, List.of()));

    /** The shop: the sales first, then the purchases (coins for goods). */
    static MerchantOffers offers() {
        MerchantOffers out = new MerchantOffers();
        for (Sell s : SELL)
            out.add(new MerchantOffer(new ItemCost(Coins.GOLD_COIN.get(), s.gold()), new ItemStack(s.goods().get(), s.count()), s.uses(), 0, 0));
        for (Buy b : BUY)
            out.add(new MerchantOffer(new ItemCost(b.goods().get(), b.count()), new ItemStack(b.coin().get(), b.coins()), b.uses(), 0, 0));
        return out;
    }

    private WizardGoods() {}
}
