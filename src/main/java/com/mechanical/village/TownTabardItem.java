package com.mechanical.village;

import java.util.Map;

import com.mechanical.Mechanical;
import com.mechanical.equipment.CloakItem;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;

/**
 * The Town Tabard (mayor's quest reward): the town's red and gold over your armour, in the Cloak slot. Guards near you take
 * it for one of their own: they set on whatever hurts you, and on the monsters you fight (TownFolk).
 */
public class TownTabardItem extends CloakItem implements MayorQuests.TownReward {
    static final ArmorMaterial MATERIAL = new ArmorMaterial(12, Map.of(ArmorType.HELMET, 1, ArmorType.CHESTPLATE, 2, ArmorType.LEGGINGS, 1,
            ArmorType.BOOTS, 1, ArmorType.BODY, 2), 15, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Mechanical.MODID, "repairs_town_tabard")),
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Mechanical.MODID, "town_tabard")));

    public TownTabardItem(Properties properties) {
        super(properties, MATERIAL, false);
    }
}
