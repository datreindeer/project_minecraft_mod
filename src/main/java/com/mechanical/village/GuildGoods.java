package com.mechanical.village;

import static com.mechanical.Mechanical.ITEMS;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import com.mechanical.Coins;
import com.mechanical.Mechanical;
import com.mechanical.SpecialArrowItem;
import com.mechanical.WorldAge;
import com.mechanical.YewLongbowItem;
import com.mechanical.magic.StaffStats;
import com.mechanical.magic.Staffs;
import com.mechanical.people.MagicGoods;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The town guilds' goods (docs/town-life-plan.md, 2c): for members only, more the higher the rank, from the master's Guild Shop. The bow:
 * Bodkin Arrows (Iron Age: a narrow iron point that goes through half of the armour it strikes) and the Guild Longbow (Adept, Bronze Age).
 * The blade: sword blades of the player's own age. Magic: runes and ready-made novice staves, nothing of the Arcane bench. The Badge
 * worn takes a tenth off every price.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class GuildGoods {
    /** The share of the armour struck that a Bodkin Arrow goes through. */
    public static final float BODKIN_PIERCE = 0.5F;

    public static final DeferredItem<SpecialArrowItem> BODKIN_ARROW = ITEMS.registerItem("bodkin_arrow", p -> new SpecialArrowItem(p, 2.5, false));
    public static final DeferredItem<GuildLongbowItem> GUILD_LONGBOW = ITEMS.registerItem("guild_longbow", GuildLongbowItem::new,
            p -> p.durability(640).enchantable(1).rarity(Rarity.UNCOMMON));

    /** The Guild Longbow: yew from the guild's own bowyer, backed and bound; faster and truer than the Horn Bow, the Yew Longbow's long draw. */
    public static class GuildLongbowItem extends YewLongbowItem {
        public static final float SPEED = 1.45F;

        public GuildLongbowItem(Properties properties) {
            super(properties);
        }

        @Override
        public float speed() {
            return SPEED;
        }

        @Override
        protected float spread() {
            return 0.7F;
        }
    }

    /** One of the goods: its guild kind, the rank it asks, what it is, its price in copper, and the age the player must have reached. */
    record Good(int kind, int rank, Supplier<ItemStack> item, int copper, int age) {}

    private static Supplier<ItemStack> of(Supplier<? extends Item> item, int n) {
        return () -> new ItemStack(item.get(), n);
    }

    /** A novice staff as the guild's own bench makes them: two logs, a cut gem, Arcane Dust. */
    private static Supplier<ItemStack> staff(String wood, String gem, int seed) {
        return () -> Staffs.make(new StaffStats.Parts(Mechanical.ROUGH_LOGS.get(wood).get(), Mechanical.ROUGH_LOGS.get(wood).get(),
                BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, gem)), MagicGoods.ARCANE_DUST.get(), StaffStats.NOVICE_BENCH, 30, seed));
    }

    static final int S = Coins.SILVER, G = Coins.GOLD;
    static final List<Good> GOODS = List.of(
            // the circle: the common runes, then the rarer, and staves from its bench
            new Good(0, 1, of(MagicGoods.RUNE_OF_FLAME, 1), 4 * G, 0), new Good(0, 1, of(MagicGoods.RUNE_OF_FROST, 1), 4 * G, 0),
            new Good(0, 2, of(MagicGoods.RUNE_OF_LIGHT, 1), 4 * G, 0), new Good(0, 2, of(MagicGoods.RUNE_OF_WARD, 1), 4 * G, 0),
            new Good(0, 2, staff("oak", "garnet", 1), 3 * G, 0), new Good(0, 2, staff("birch", "chalcedony", 2), 3 * G, 0),
            new Good(0, 3, of(MagicGoods.RUNE_OF_STORM, 1), 6 * G, 0), new Good(0, 3, of(MagicGoods.RUNE_OF_GALE, 1), 6 * G, 0),
            new Good(0, 3, of(MagicGoods.RUNE_OF_STONE, 1), 6 * G, 0), new Good(0, 3, of(MagicGoods.RUNE_OF_GROWTH, 1), 6 * G, 0),
            new Good(0, 3, staff("yew", "clear_quartz", 3), 5 * G, 0),
            new Good(0, 4, of(MagicGoods.RUNE_OF_SHADE, 1), 6 * G, 0), new Good(0, 4, of(MagicGoods.RUNE_OF_MIND, 1), 6 * G, 0),
            // the bow
            new Good(1, 1, of(BODKIN_ARROW, 4), 8, WorldAge.IRON), new Good(1, 2, of(BODKIN_ARROW, 8), 15, WorldAge.IRON),
            new Good(1, 3, of(GUILD_LONGBOW, 1), 4 * G, WorldAge.BRONZE), new Good(1, 4, of(BODKIN_ARROW, 16), 2 * S, WorldAge.IRON),
            // the blade: blades of the player's own age
            new Good(2, 1, of(com.mechanical.Bronze.BRONZE_SWORD_BLADE, 1), 6 * S, WorldAge.BRONZE),
            new Good(2, 2, of(com.mechanical.Smithing.IRON_SWORD_BLADE, 1), 12 * S, WorldAge.IRON),
            new Good(2, 3, of(com.mechanical.Smithing.STEEL_SWORD_BLADE, 1), 3 * G, WorldAge.IRON));

    static void init() {}

    private GuildGoods() {}

    /** A price in the biggest coin that pays it exactly. */
    static ItemCost cost(int copper) {
        if (copper % G == 0) return new ItemCost(Coins.GOLD_COIN.get(), copper / G);
        if (copper % S == 0) return new ItemCost(Coins.SILVER_COIN.get(), copper / S);
        return new ItemCost(Coins.COPPER_COIN.get(), copper);
    }

    /** What this player may buy from the guild of {@code kind}: up to their rank, of the ages they have reached, a tenth off with the Badge on. */
    static MerchantOffers offers(ServerPlayer player, int kind) {
        int rank = GuildRanks.rank(player, kind), age = WorldAge.of(player);
        boolean badge = GuildRanks.wearsBadge(player, kind);
        MerchantOffers offers = new MerchantOffers();
        for (Good g : GOODS)
            if (g.kind() == kind && g.rank() <= rank && g.age() <= age) {
                int price = badge ? Math.max(1, g.copper() * 9 / 10) : g.copper();
                offers.add(new MerchantOffer(cost(price), Optional.empty(), g.item().get(), 16, 0, 0.0F));
            }
        return offers;
    }

    /** The master's Guild Shop for a member; false (nothing opened) for anyone else, or when nothing is theirs to buy yet. */
    static boolean open(ServerPlayer player, Entity master, int kind) {
        if (GuildRanks.rank(player, kind) == GuildRanks.NONE) return false;
        MerchantOffers offers = offers(player, kind);
        if (offers.isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.mechanical.guild.shop.empty"));
            return false;
        }
        new Shop(player, master, offers).openTradingScreen(player, Component.translatable("guild.mechanical.kind." + TownGuild.KINDS[kind]), 1);
        return true;
    }

    /** A shop for one player at one master: open while they stand near him. */
    record Shop(ServerPlayer player, Entity master, MerchantOffers offers) implements Merchant {
        @Override
        public void setTradingPlayer(Player p) {}

        @Override
        public Player getTradingPlayer() {
            return player;
        }

        @Override
        public MerchantOffers getOffers() {
            return offers;
        }

        @Override
        public void overrideOffers(MerchantOffers o) {}

        @Override
        public void notifyTrade(MerchantOffer offer) {
            offer.increaseUses();
            Towns.award(player, "guild_goods");
        }

        @Override
        public void notifyTradeUpdated(ItemStack stack) {}

        @Override
        public int getVillagerXp() {
            return 0;
        }

        @Override
        public void overrideXp(int xp) {}

        @Override
        public boolean showProgressBar() {
            return false;
        }

        @Override
        public SoundEvent getNotifyTradeSound() {
            return SoundEvents.VILLAGER_YES;
        }

        @Override
        public boolean isClientSide() {
            return false;
        }

        @Override
        public boolean stillValid(Player p) {
            return p == player && master.isAlive() && master.distanceToSqr(p) < 8 * 8;
        }
    }

    /** A Bodkin Arrow goes through {@link #BODKIN_PIERCE} of the armour it strikes. */
    @SubscribeEvent
    static void bodkinPierces(LivingIncomingDamageEvent event) {
        if (event.getSource().getDirectEntity() instanceof AbstractArrow arrow && arrow.getPickupItemStackOrigin().is(BODKIN_ARROW.get()))
            event.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> reduction * (1 - BODKIN_PIERCE));
    }
}
