package com.mechanical.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mechanical.rift.RiftItems;
import com.mechanical.rift.UmbriteGear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * The worn Umbrite and Sunless armour: their own models in place of the plain armour boxes, one per piece (geometry and
 * skins: scripts/gen_umbrite_armor_model.py). The armour layer poses and textures them from the item's equipment asset;
 * their embers are drawn again full-bright by {@link EquipmentLayer} (players).
 */
public final class RiftArmorModel extends HumanoidModel<HumanoidRenderState> {
    /** One piece: its item, its model layer, the equipment layer it is worn on, and its glow texture. */
    public static final class Piece {
        private final Supplier<? extends Item> item;
        private final ModelLayerLocation layer;
        private final EquipmentClientInfo.LayerType type;
        private final Supplier<LayerDefinition> geometry;
        final Identifier glow;
        private RiftArmorModel model;

        private Piece(Supplier<? extends Item> item, String set, String slot, Supplier<LayerDefinition> geometry) {
            boolean legs = slot.equals("leggings");
            this.item = item;
            this.layer = new ModelLayerLocation(id("rift_armor_" + set + "_" + slot), "main");
            this.type = legs ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID;
            this.geometry = geometry;
            this.glow = id("textures/entity/armor_glow/" + (legs ? "humanoid_leggings/" : "humanoid/") + set + ".png");
        }

        RiftArmorModel model() {
            if (model == null) model = new RiftArmorModel(Minecraft.getInstance().getEntityModels().bakeLayer(layer));
            return model;
        }
    }

    private static final List<Piece> PIECES = new ArrayList<>(List.of(
            new Piece(UmbriteGear.HELMET, "umbrite", "helmet", RiftArmorGeometry::umbriteHelmet),
            new Piece(UmbriteGear.CHESTPLATE, "umbrite", "chestplate", RiftArmorGeometry::umbriteChestplate),
            new Piece(UmbriteGear.LEGGINGS, "umbrite", "leggings", RiftArmorGeometry::umbriteLeggings),
            new Piece(UmbriteGear.BOOTS, "umbrite", "boots", RiftArmorGeometry::umbriteBoots),
            new Piece(RiftItems.SUNLESS_HOOD, "sunless", "helmet", RiftArmorGeometry::sunlessHelmet),
            new Piece(RiftItems.SUNLESS_CUIRASS, "sunless", "chestplate", RiftArmorGeometry::sunlessChestplate),
            new Piece(RiftItems.SUNLESS_GREAVES, "sunless", "leggings", RiftArmorGeometry::sunlessLeggings),
            new Piece(RiftItems.SUNLESS_SABATONS, "sunless", "boots", RiftArmorGeometry::sunlessBoots)));

    private RiftArmorModel(ModelPart root) {
        super(root);
    }

    /** The Rift piece this stack is, or null. */
    static Piece piece(ItemStack stack) {
        if (stack.isEmpty()) return null;
        for (Piece p : PIECES) if (stack.is(p.item.get())) return p;
        return null;
    }

    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (Piece p : PIECES) event.registerLayerDefinition(p.layer, p.geometry);
    }

    static void registerExtensions(RegisterClientExtensionsEvent event) {
        for (Piece p : PIECES) {
            event.registerItem(new IClientItemExtensions() {
                @Override
                public Model getHumanoidArmorModel(ItemStack stack, EquipmentClientInfo.LayerType layerType, Model original) {
                    return layerType == p.type ? p.model() : original;
                }
            }, p.item.get());
        }
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, path);
    }
}
