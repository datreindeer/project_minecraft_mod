package com.mechanical.village;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.mechanical.Casting;
import com.mechanical.tools.ToolParts;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Unit;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The towns' special goods (docs/town-life-plan.md, phase 1): wares only a town land sells, each from the craftsman whose trade it
 * is and after the town's climate. Every town has at most {@link #MAX} of them, picked by its seed among the trades it has, the
 * climate's own first. They are trade sets {@code mechanical:town_goods/<set>} (scripts/gen_town_goods.py) added to the seller's
 * own wares, so they come out of the town's store as the rest of its wares do (TownWork.offers).
 * <p>
 * Town-forged ({@link #TOWN_FORGED}): a tool part from a town smith. A tool put together from one at the Tool Station is town-forged
 * too: a tenth more durability and mining speed. The smith only shows the parts of the metals the player has reached.
 */
public final class TownGoods {
    /** Special goods a town sells at most. */
    static final int MAX = 3;
    /** Town-forged tools: this much more durability and mining speed. */
    public static final float FORGED = 1.1F;
    /** The draughts last ten minutes. */
    public static final int DRAUGHT_TICKS = 12000;

    static final DeferredRegister<MobEffect> MOB_EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, MODID);
    /** Warming Draught: the cold does not reach you (Temperature: full insulation). */
    public static final DeferredHolder<MobEffect, MobEffect> WARMED = MOB_EFFECTS.register("warmed", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xE07A3A) {});
    /** Cooling Draught: the heat does not reach you (Temperature: kept a little over comfortable). */
    public static final DeferredHolder<MobEffect, MobEffect> COOLED = MOB_EFFECTS.register("cooled", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x7FD4D0) {});

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> TOWN_FORGED = Casting.COMPONENTS.registerComponentType(
            "town_forged", b -> b.persistent(Unit.CODEC).networkSynchronized(net.minecraft.network.codec.StreamCodec.unit(Unit.INSTANCE)));

    /** Fine wool: warm as fur (the fur_insulation tag), soft as cloth; dyed in the colour of the town that sold it. */
    static final ArmorMaterial WOOL = new ArmorMaterial(10, Map.of(ArmorType.HELMET, 1, ArmorType.CHESTPLATE, 1, ArmorType.LEGGINGS, 1, ArmorType.BOOTS, 1,
            ArmorType.BODY, 1), 12, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F, TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("wool")),
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(MODID, "fine_wool_cloak")));
    public static final DeferredItem<com.mechanical.equipment.CloakItem> FINE_WOOL_CLOAK = ITEMS.registerItem("fine_wool_cloak",
            p -> new com.mechanical.equipment.CloakItem(p, WOOL, true), p -> com.mechanical.equipment.CloakItem.properties(p, WOOL));
    public static final DeferredBlock<WovenRugBlock> WOVEN_RUG = BLOCKS.registerBlock("woven_rug", WovenRugBlock::new,
            p -> p.mapColor(MapColor.COLOR_RED).strength(0.2F).sound(SoundType.WOOL).noOcclusion().ignitedByLava());
    public static final DeferredItem<BlockItem> WOVEN_RUG_ITEM = ITEMS.registerSimpleBlockItem("woven_rug", WOVEN_RUG);
    /** Neck slot: +1 Trading (Skills.bonus). */
    public static final DeferredItem<Item> BEADED_NECKLACE = ITEMS.registerSimpleItem("beaded_necklace", p -> p.stacksTo(1));
    /** Fills like a hearty meal, keeps for the road, eaten in half the time of bread. */
    public static final DeferredItem<Item> JOURNEY_BREAD = ITEMS.registerSimpleItem("journey_bread", p -> p.food(
            new FoodProperties.Builder().nutrition(8).saturationModifier(0.9F).build(), Consumables.defaultFood().consumeSeconds(0.8F).build()));
    public static final DeferredItem<Item> WARMING_DRAUGHT = draught("warming_draught", WARMED);
    public static final DeferredItem<Item> COOLING_DRAUGHT = draught("cooling_draught", COOLED);

    private static DeferredItem<Item> draught(String name, DeferredHolder<MobEffect, MobEffect> effect) {
        return ITEMS.registerSimpleItem(name, p -> p.stacksTo(16).usingConvertsTo(Items.GLASS_BOTTLE).food(
                new FoodProperties.Builder().nutrition(1).saturationModifier(0.2F).alwaysEdible().build(),
                Consumables.defaultDrink().onConsume(new ApplyStatusEffectsConsumeEffect(new MobEffectInstance(effect, DRAUGHT_TICKS, 0))).build()));
    }

    public static void init(IEventBus bus) {
        MOB_EFFECTS.register(bus);
        TownServices.init();
        TownLifeTest.init(bus);
        TownServicesTest.init(bus);
        TownQuestsTest.init(bus); // phases 8-12 of town-life-plan
    }

    // ---- which town sells what ----

    /** A set of special goods: the trade that sells it and the climates it is sold in. */
    record Special(String set, String job, Set<Medieval.Style> climates) {
        boolean general() {
            return climates.size() == Medieval.Style.values().length;
        }
    }

    private static final Set<Medieval.Style> ALL = EnumSet.allOf(Medieval.Style.class), TEMPERATE = EnumSet.of(Medieval.Style.TEMPERATE),
            DESERT = EnumSet.of(Medieval.Style.DESERT), SAVANNA = EnumSet.of(Medieval.Style.SAVANNA), HOT = EnumSet.of(Medieval.Style.DESERT, Medieval.Style.SAVANNA);
    static final List<Special> SPECIALS = List.of(new Special("smith", "smith", ALL), new Special("baker", "baker", ALL),
            new Special("weaver", "weaver", TEMPERATE), new Special("herbalist", "herbalist", TEMPERATE),
            new Special("desert", "weaver", DESERT), new Special("desert_market", "stallkeeper", DESERT),
            new Special("savanna", "stallkeeper", SAVANNA), new Special("hot_herbalist", "herbalist", HOT));

    /** The special goods of a town: the climate's own first, then those sold everywhere, each list in the seed's order; at most {@link #MAX}. */
    static List<Special> specials(long seed, Medieval.Style style, Set<String> jobs) {
        List<Special> own = new ArrayList<>(), general = new ArrayList<>();
        for (Special s : SPECIALS) if (s.climates().contains(style) && jobs.contains(s.job())) (s.general() ? general : own).add(s);
        java.util.Random r = new java.util.Random(TownResidents.mix(seed, 31));
        java.util.Collections.shuffle(own, r);
        java.util.Collections.shuffle(general, r);
        own.addAll(general);
        return own.subList(0, Math.min(MAX, own.size()));
    }

    private static final Map<Long, List<Special>> CHOSEN = new ConcurrentHashMap<>();

    /** The trade sets of special goods this resident sells (its town's, for its job). */
    static List<Identifier> sets(ServerLevel level, TownResidents.Town town, net.minecraft.core.BlockPos at, String job) {
        List<Special> chosen = CHOSEN.computeIfAbsent(town.key(), k -> {
            var site = TownLands.at(level, at);
            Set<String> jobs = new HashSet<>();
            for (TownResidents.Person p : town.people()) jobs.add(p.job());
            return specials(town.key(), site == null ? Medieval.Style.TEMPERATE : site.style(), jobs);
        });
        List<Identifier> out = new ArrayList<>();
        for (Special s : chosen) if (s.job().equals(job)) out.add(Identifier.fromNamespaceAndPath(MODID, "town_goods/" + s.set()));
        return out;
    }

    /** The tests: forget the chosen goods (a made-up town reuses no key, but a test may change its climate). */
    static void forget() {
        CHOSEN.clear();
    }

    /** What special goods have been offered (the advancement "Made in Town" counts a purchase of one). */
    static final Set<Item> WARES = ConcurrentHashMap.newKeySet();

    /** A cloak takes the colour of the town's field. */
    static void dress(ServerLevel level, net.minecraft.core.BlockPos at, MerchantOffer offer) {
        WARES.add(offer.getResult().getItem());
        if (!offer.getResult().is(FINE_WOOL_CLOAK.get())) return;
        var site = TownLands.at(level, at);
        Heraldry arms = site == null ? Heraldry.DEFAULT : Heraldry.of(Towns.id(TownLands.start(site)));
        offer.getResult().set(DataComponents.DYED_COLOR, new DyedItemColor(arms.fieldRgb()));
    }

    static boolean ware(ItemStack s) {
        return WARES.contains(s.getItem()) || s.has(TOWN_FORGED.get());
    }

    // ---- town-forged ----

    /** The highest metal tier this player has reached (ToolParts.tier): bronze 2, iron 3, steel 4; 1 before the Bronze Age. */
    static int reached(ServerPlayer p) {
        String[] ages = {"steel_age/root", "iron_age/root", "bronze_age/root"};
        for (int i = 0; i < ages.length; i++) {
            var holder = p.level().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath(MODID, ages[i]));
            if (holder != null && p.getAdvancements().getOrStartProgress(holder).isDone()) return 4 - i;
        }
        return 1;
    }

    /** The offers this player is shown: town-forged parts of metals beyond their age are left out (the list itself when none are). */
    static MerchantOffers forPlayer(ServerPlayer p, MerchantOffers offers) {
        int tier = reached(p);
        MerchantOffers out = new MerchantOffers();
        for (MerchantOffer o : offers) if (!o.getResult().has(TOWN_FORGED.get()) || ToolParts.tier(o.getResult().getItem()) <= tier) out.add(o);
        return out.size() == offers.size() ? offers : out;
    }

    /** The Tool Station: a tool from any town-forged part is town-forged. */
    public static ItemStack inherit(ItemStack result, Container inputs) {
        for (int i = 0; i < inputs.getContainerSize(); i++)
            if (inputs.getItem(i).has(TOWN_FORGED.get())) {
                forge(result);
                break;
            }
        return result;
    }

    /** Marks a tool town-forged: a tenth more durability and mining speed. */
    public static void forge(ItemStack tool) {
        if (tool.isEmpty() || tool.has(TOWN_FORGED.get())) return;
        tool.set(TOWN_FORGED.get(), Unit.INSTANCE);
        if (tool.isDamageableItem()) tool.set(DataComponents.MAX_DAMAGE, Math.round(tool.getMaxDamage() * FORGED));
        Tool miner = tool.get(DataComponents.TOOL);
        if (miner != null) tool.set(DataComponents.TOOL, new Tool(miner.rules().stream()
                .map(rule -> new Tool.Rule(rule.blocks(), rule.speed().map(s -> s * FORGED), rule.correctForDrops())).toList(),
                miner.defaultMiningSpeed(), miner.damagePerBlock(), miner.canDestroyBlocksInCreative()));
    }

    @EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
    static final class Tooltip {
        private static final String[] PATTERNS = {"diamonds", "bands", "stars"};

        @SubscribeEvent
        static void onTooltip(ItemTooltipEvent event) {
            ItemStack s = event.getItemStack();
            List<Component> tip = event.getToolTip();
            if (tip.isEmpty()) return;
            if (s.has(TOWN_FORGED.get())) tip.add(1, Component.translatable(s.isDamageableItem() ? "tooltip.mechanical.town_forged.tool" : "tooltip.mechanical.town_forged.part")
                    .withStyle(ChatFormatting.GOLD));
            if (s.has(TownServices.REINFORCED.get())) tip.add(1, Component.translatable("tooltip.mechanical.reinforced").withStyle(ChatFormatting.GOLD));
            if (s.is(BEADED_NECKLACE.get())) tip.add(1, Component.translatable("tooltip.mechanical.beaded_necklace").withStyle(ChatFormatting.BLUE));
            if (s.is(WOVEN_RUG_ITEM.get())) {
                BlockItemStateProperties st = s.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
                Integer p = st.get(WovenRugBlock.PATTERN);
                tip.add(1, Component.translatable("tooltip.mechanical.woven_rug." + PATTERNS[p == null ? 0 : p]).withStyle(ChatFormatting.GRAY));
            }
        }
    }

    private TownGoods() {}
}
