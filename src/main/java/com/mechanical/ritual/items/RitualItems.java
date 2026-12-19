package com.mechanical.ritual.items;

import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.mechanical.Casting;
import com.mechanical.equipment.CloakItem;
import com.mojang.serialization.Codec;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Ritual Circles' boss loot (docs/ritual-circles-plan.md phase 6): 18 uniques that remember the ritual level they came from
 * ({@link #LEVEL}, I-V; see {@link #makeUnique}), and per boss two materials (repair its uniques), two curios with no use yet and a
 * trophy. Effects: {@link RitualEffects}. Art, models, lang and tags: scripts/gen_ritual_items.py.
 */
public final class RitualItems {
    /** The ritual level a unique was won at, 1-5; a stack without it counts as Level III. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> LEVEL = Casting.COMPONENTS.registerComponentType(
            "ritual_level", b -> b.persistent(Codec.intRange(1, 5)).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** Effects (chances, durations, heals, radii; cooldowns divide) per level I-V. */
    static final double[] EFFECT = {0.6, 0.8, 1.0, 1.2, 1.5};
    /**
     * Stats (attack damage, armour, toughness) per level: a gentler curve, so Level III sits about Iron and Level V about Steel
     * +15 % (steel sword 6.5, Rime Edge V 7.8), as the plan's calibration asks.
     */
    static final double[] STATS = {0.8, 0.9, 1.0, 1.1, 1.2};

    public enum Group { COLD, SAND, FOREST, SWAMP, MOUNTAIN, PLAINS;
        public final String id = name().toLowerCase(java.util.Locale.ROOT);
        /** Every drop of this boss: tag mechanical:ritual_boss_drops/<group>. */
        public final TagKey<Item> drops = tag("ritual_boss_drops/" + id);
        /** Its two materials: what its uniques are repaired with. */
        public final TagKey<Item> materials = tag("ritual_boss_drops/" + id + "_material");
    }

    public static final TagKey<Item> WEAPONS = tag("ritual_uniques/weapon");

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, path));
    }

    // ---------------------------------------------------------------- uniques
    // weapons: damage and attack speed at Level III (calibrated, see STATS); mining speed of the material (Rootbite fells trees half as fast again as iron)
    public static final DeferredItem<Item> RIME_EDGE = weapon("rime_edge", Group.COLD, false, 6.5F, 1.6F, 6);
    public static final DeferredItem<Item> GLASSWIND_BLADE = weapon("glasswind_blade", Group.SAND, false, 5.5F, 2.0F, 6);
    public static final DeferredItem<Item> ROOTBITE_AXE = weapon("rootbite_axe", Group.FOREST, true, 8F, 1.0F, 9);
    public static final DeferredItem<Item> BOGBOUND_DAGGER = weapon("bogbound_dagger", Group.SWAMP, false, 4F, 2.4F, 6);
    /** Two-handed in the story; slow as its drawback. */
    // shortcut: "two-handed" is only its slow swing; nothing stops an off-hand item yet, add a check if two-handed weapons become a system
    public static final DeferredItem<Item> COLOSSUS_MAUL = weapon("colossus_maul", Group.MOUNTAIN, false, 12F, 0.6F, 6);
    public static final DeferredItem<Item> BARROWBLADE = weapon("barrowblade", Group.PLAINS, false, 6.5F, 1.6F, 6);

    // cloaks: armour, toughness at Level III
    public static final DeferredItem<CloakItem> HOARFROST_MANTLE = cloak("hoarfrost_mantle", Group.COLD, 5, 2);
    public static final DeferredItem<CloakItem> MIRAGE_CLOAK = cloak("mirage_cloak", Group.SAND, 4, 0);
    public static final DeferredItem<CloakItem> SAPLING_CLOAK = cloak("sapling_cloak", Group.FOREST, 4, 0);
    public static final DeferredItem<CloakItem> MIRE_CLOAK = cloak("mire_cloak", Group.SWAMP, 4, 0);
    public static final DeferredItem<CloakItem> CHALK_PALE_SHROUD = cloak("chalk_pale_shroud", Group.PLAINS, 4, 0);

    // charms, ring, neck (the signatures, Level V only, and the Miner's Oath)
    public static final DeferredItem<Item> HEART_OF_WINTER = trinket("heart_of_winter", ItemAttributeModifiers.EMPTY);
    public static final DeferredItem<Item> SCARAB_SIGNET = trinket("scarab_signet", ItemAttributeModifiers.EMPTY);
    public static final DeferredItem<Item> HEARTWOOD_CHARM = trinket("heartwood_charm", ItemAttributeModifiers.EMPTY);
    /** Double breath: oxygen bonus 1 = half the bubbles lost. */
    public static final DeferredItem<Item> LANTERN_OF_THE_DROWNED = trinket("lantern_of_the_drowned", worn(Attributes.OXYGEN_BONUS, 1, AttributeModifier.Operation.ADD_VALUE));
    public static final DeferredItem<Item> MINERS_OATH = trinket("miners_oath", worn(Attributes.BLOCK_BREAK_SPEED, 0.15, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    public static final DeferredItem<Item> HEARTSTONE_AMULET = trinket("heartstone_amulet", worn(Attributes.KNOCKBACK_RESISTANCE, 1, AttributeModifier.Operation.ADD_VALUE));
    public static final DeferredItem<Item> CROWN_OF_THE_MOUND = trinket("crown_of_the_mound", ItemAttributeModifiers.EMPTY);

    public static final List<DeferredItem<? extends Item>> UNIQUES = List.of(RIME_EDGE, HOARFROST_MANTLE, HEART_OF_WINTER, GLASSWIND_BLADE, MIRAGE_CLOAK,
            SCARAB_SIGNET, ROOTBITE_AXE, SAPLING_CLOAK, HEARTWOOD_CHARM, BOGBOUND_DAGGER, MIRE_CLOAK, LANTERN_OF_THE_DROWNED, COLOSSUS_MAUL,
            MINERS_OATH, HEARTSTONE_AMULET, BARROWBLADE, CHALK_PALE_SHROUD, CROWN_OF_THE_MOUND);

    // ---------------------------------------------------------------- boss drops: materials, curios, trophies (plan "Boss details")
    public static final Map<Group, List<DeferredItem<Item>>> MATERIALS = new java.util.EnumMap<>(Group.class), CURIOS = new java.util.EnumMap<>(Group.class);
    public static final Map<Group, DeferredItem<Item>> TROPHIES = new java.util.EnumMap<>(Group.class);

    static {
        drops(Group.COLD, "hoar_shard", "rimed_bone", "frozen_tear", "wolf_fang_of_the_north", "hoarwights_crown");
        drops(Group.SAND, "fused_glass_shard", "sun_dried_linen", "scarab_husk", "salt_crown_fragment", "sun_scoured_death_mask");
        drops(Group.FOREST, "blighted_sap", "heartwood_splinter", "thorn_bundle", "rotleaf_wreath", "rootmothers_heartknot");
        drops(Group.SWAMP, "bog_pearl", "mire_moss", "leech_heart", "drowned_coin", "drowned_mothers_veil");
        drops(Group.MOUNTAIN, "rubble_core", "chiselled_rune_stone", "gargoyle_wing_scrap", "old_quarry_chisel", "stonehewns_face");
        drops(Group.PLAINS, "grave_iron", "barrow_chalk", "burial_coin", "bone_hairpin", "barrow_kings_skull");
    }

    private static void drops(Group group, String m1, String m2, String c1, String c2, String trophy) {
        MATERIALS.put(group, List.of(ITEMS.registerSimpleItem(m1, p -> p.rarity(Rarity.UNCOMMON)), ITEMS.registerSimpleItem(m2, p -> p.rarity(Rarity.UNCOMMON))));
        CURIOS.put(group, List.of(ITEMS.registerSimpleItem(c1), ITEMS.registerSimpleItem(c2)));
        TROPHIES.put(group, ITEMS.registerSimpleItem(trophy, p -> p.stacksTo(1).rarity(Rarity.EPIC).fireResistant().component(DataComponents.LORE,
                new ItemLore(List.of(Component.translatable("item.mechanical." + trophy + ".lore").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC))))));
    }

    private static DeferredItem<Item> weapon(String name, Group group, boolean axe, float damage, float speed, float mining) {
        ToolMaterial material = new ToolMaterial(BlockTags.INCORRECT_FOR_IRON_TOOL, 1800, mining, 0, 15, group.materials);
        return ITEMS.registerSimpleItem(name, p -> (axe ? p.axe(material, damage - 1, speed - 4) : p.sword(material, damage - 1, speed - 4))
                .rarity(Rarity.EPIC).fireResistant());
    }

    private static DeferredItem<CloakItem> cloak(String name, Group group, int armor, float toughness) {
        ArmorMaterial material = new ArmorMaterial(30, Map.of(ArmorType.HELMET, armor, ArmorType.CHESTPLATE, armor, ArmorType.LEGGINGS, armor,
                ArmorType.BOOTS, armor, ArmorType.BODY, armor), 15, SoundEvents.ARMOR_EQUIP_LEATHER, toughness, 0, group.materials,
                ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(MODID, name)));
        return ITEMS.registerItem(name, p -> new CloakItem(p, material, true), p -> CloakItem.properties(p, material).rarity(Rarity.EPIC).fireResistant());
    }

    private static ItemAttributeModifiers worn(Holder<Attribute> attribute, double amount, AttributeModifier.Operation op) {
        return ItemAttributeModifiers.builder().add(attribute, new AttributeModifier(Identifier.fromNamespaceAndPath(MODID, "ritual_unique"), amount, op),
                EquipmentSlotGroup.ARMOR).build();
    }

    private static DeferredItem<Item> trinket(String name, ItemAttributeModifiers attributes) {
        return ITEMS.registerSimpleItem(name, p -> p.stacksTo(1).rarity(Rarity.EPIC).fireResistant().attributes(attributes));
    }

    // ---------------------------------------------------------------- levels

    public static boolean isUnique(ItemStack stack) {
        for (DeferredItem<? extends Item> u : UNIQUES) if (stack.is(u.get())) return true;
        return false;
    }

    public static int level(ItemStack stack) {
        return stack.getOrDefault(LEVEL.get(), 3);
    }

    /** How strong this unique's effect is: x0.6 / 0.8 / 1.0 / 1.2 / 1.5 for Level I-V. */
    public static double scale(ItemStack stack) {
        return EFFECT[level(stack) - 1];
    }

    /**
     * A unique as won at a ritual of this level (1-5): the level remembered, rarity RARE for I-II and EPIC above, attack damage,
     * armour and toughness on the {@link #STATS} curve and its other worn stats (breath, mining speed) on the {@link #EFFECT} one.
     */
    public static ItemStack makeUnique(Item item, int level) {
        int lvl = Math.clamp(level, 1, 5);
        ItemStack stack = new ItemStack(item);
        stack.set(LEVEL.get(), lvl);
        stack.set(DataComponents.RARITY, lvl <= 2 ? Rarity.RARE : Rarity.EPIC);
        double stat = STATS[lvl - 1], effect = EFFECT[lvl - 1];
        List<ItemAttributeModifiers.Entry> scaled = new ArrayList<>();
        for (ItemAttributeModifiers.Entry e : stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers()) {
            double a = e.modifier().amount();
            if (e.attribute().is(Attributes.ATTACK_DAMAGE)) a = (1 + a) * stat - 1; // the bare hand's 1 is part of the damage shown
            else if (e.attribute().is(Attributes.ARMOR) || e.attribute().is(Attributes.ARMOR_TOUGHNESS)) a *= stat;
            else if (!e.attribute().is(Attributes.ATTACK_SPEED) && !e.attribute().is(Attributes.KNOCKBACK_RESISTANCE)) a *= effect;
            scaled.add(new ItemAttributeModifiers.Entry(e.attribute(), new AttributeModifier(e.modifier().id(), a, e.modifier().operation()), e.slot(), e.display()));
        }
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(scaled));
        return stack;
    }

    static String roman(int level) {
        return switch (level) { case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV"; default -> "V"; };
    }

    /** Loads the class (items and the component register in time) and the gametests. */
    public static void init(IEventBus modEventBus) {
        RitualItemsTest.init(modEventBus);
    }

    private RitualItems() {}
}
