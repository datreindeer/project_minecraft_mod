package com.mechanical.rift;

import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.Map;

import com.mechanical.HotMetalItem;
import com.mechanical.Ironworking;
import com.mechanical.KnifeItem;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * What is forged from the Rift's metal, as steel is ({@link com.mechanical.Smithing}): a hot Umbrite Ingot, worked with the
 * Steel Smithing Hammer, gives parts for dynamic tools (Tool Station) and plates for armour (Armor Station, each piece on a {@link #HARNESS}). Hard to come by,
 * so it beats netherite; only the Rift's uniques, which are only found, are better. Lava does not burn it. Data: scripts/gen_umbrite_gear.py.
 */
public final class UmbriteGear {
    public static final DeferredItem<HotMetalItem> HOT_UMBRITE_INGOT = ITEMS.registerItem("hot_umbrite_ingot",
            p -> new HotMetalItem(p, RiftItems.UMBRITE_INGOT), p -> p.durability(Ironworking.HOT_SECONDS).rarity(net.minecraft.world.item.Rarity.RARE));

    // ---- forged parts
    public static final DeferredItem<Item> PLATE = part("umbrite_plate");
    public static final DeferredItem<Item> TOOL_ROD = part("umbrite_tool_rod");
    public static final DeferredItem<Item> PICKAXE_HEAD = part("umbrite_pickaxe_head");
    public static final DeferredItem<Item> AXE_HEAD = part("umbrite_axe_head");
    public static final DeferredItem<Item> SHOVEL_HEAD = part("umbrite_shovel_head");
    public static final DeferredItem<Item> HOE_HEAD = part("umbrite_hoe_head");
    public static final DeferredItem<Item> KNIFE_BLADE = part("umbrite_knife_blade");
    public static final DeferredItem<Item> SWORD_BLADE = part("umbrite_sword_blade");
    public static final DeferredItem<Item> SPEAR_HEAD = part("umbrite_spear_head");

    /** The frame every piece of Umbrite armour is built on, tied from Ashen Hide, Wraith Thread and Shackle Iron. */
    public static final DeferredItem<Item> HARNESS = ITEMS.registerSimpleItem("umbrite_harness",
            p -> RiftItems.lore(p.rarity(net.minecraft.world.item.Rarity.UNCOMMON), "umbrite_harness", net.minecraft.ChatFormatting.DARK_GRAY));

    // ---- dynamic tools: the numbers are for the Tool Station's default parts
    public static final ToolMaterial MATERIAL = new ToolMaterial(BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 3500, 10.0F, 4.5F, 18, RiftItems.REPAIR);
    public static final DeferredItem<Item> PICKAXE = ITEMS.registerSimpleItem("umbrite_pickaxe", p -> p.pickaxe(MATERIAL, 1.0F, -2.8F).fireResistant().rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<Item> AXE = ITEMS.registerSimpleItem("umbrite_axe", p -> p.axe(MATERIAL, 6.0F, -3.1F).fireResistant().rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<Item> SHOVEL = ITEMS.registerSimpleItem("umbrite_shovel", p -> p.shovel(MATERIAL, 1.5F, -3.0F).fireResistant().rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<Item> HOE = ITEMS.registerSimpleItem("umbrite_hoe", p -> p.hoe(MATERIAL, -4.5F, 0.0F).fireResistant().rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<Item> SWORD = ITEMS.registerSimpleItem("umbrite_sword", p -> p.sword(MATERIAL, 3.0F, -2.4F).fireResistant().rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<Item> SPEAR = ITEMS.registerSimpleItem("umbrite_spear",
            p -> p.spear(MATERIAL, 1.0F, 1.07F, 0.52F, 2.22F, 10.0F, 6.5F, 5.1F, 10.5F, 4.6F).fireResistant().rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<KnifeItem> KNIFE = ITEMS.registerItem("umbrite_knife", p -> new KnifeItem(p, 3.2F, 2.0F, KnifeItem.IRON),
            p -> p.sword(MATERIAL, 1.5F, -2.0F).fireResistant().rarity(net.minecraft.world.item.Rarity.RARE));

    // ---- armour: netherite's protection and then some wear; the Sunless set is tougher still
    public static final ArmorMaterial ARMOR = new ArmorMaterial(45, Map.of(ArmorType.HELMET, 3, ArmorType.CHESTPLATE, 8,
            ArmorType.LEGGINGS, 6, ArmorType.BOOTS, 3, ArmorType.BODY, 9), 14, SoundEvents.ARMOR_EQUIP_NETHERITE, 3.0F, 0.1F, RiftItems.REPAIR,
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(MODID, "umbrite")));
    public static final DeferredItem<Item> HELMET = armor("umbrite_helmet", ArmorType.HELMET);
    public static final DeferredItem<Item> CHESTPLATE = armor("umbrite_chestplate", ArmorType.CHESTPLATE);
    public static final DeferredItem<Item> LEGGINGS = armor("umbrite_leggings", ArmorType.LEGGINGS);
    public static final DeferredItem<Item> BOOTS = armor("umbrite_boots", ArmorType.BOOTS);

    private static DeferredItem<Item> part(String name) {
        return ITEMS.registerSimpleItem(name, p -> p.rarity(net.minecraft.world.item.Rarity.UNCOMMON));
    }

    private static DeferredItem<Item> armor(String name, ArmorType type) {
        return ITEMS.registerSimpleItem(name, p -> p.humanoidArmor(ARMOR, type).fireResistant().rarity(net.minecraft.world.item.Rarity.RARE));
    }

    public static void init() {} // loads the class, so the items are registered in time

    private UmbriteGear() {}
}
