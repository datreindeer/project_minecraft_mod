package com.mechanical.client;

import com.mechanical.equipment.CloakItem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.player.PlayerCapeModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.util.LightCoordsUtil;

/**
 * What a player wears in the accessory slots, drawn on their model (data from EquipmentClient's render-state modifier):
 * <ul>
 * <li>a cloak ({@link CloakItem}): its humanoid equipment layer over body and shoulders (a size above chest armour),
 * then a cape like a skin cape (textures/entity/cloak/&lt;id&gt;.png, pushed out over chest armour) or, for the Glider
 * Cloak, its wings ({@link GliderWingsModel});</li>
 * <li>the Leather Satchel ({@link WornSatchelModel}), the Quiver ({@link WornQuiverModel}) and the Leather and Rune Pouches ({@link WornPouchModel}) of the two Hip slots;</li>
 * <li>the Miner's ore sack ({@link MinerSackModel}, people.TribespersonRenderer adds this layer too);</li>
 * <li>a tribesperson's gear: hood, mantle, cloak, necklace, braids, beard, feathers ({@link TribeGearModel}).</li>
 * </ul>
 * And the Warden's Lantern of the Charm slot ({@link WornLanternModel}), its souls full-bright when lit.
 * And the embers of worn Rift armour ({@link RiftArmorModel}), full-bright.
 */
public class EquipmentLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private final HumanoidModel<AvatarRenderState> cloakBody;
    private final HumanoidModel<AvatarRenderState> cape;
    private final GliderWingsModel wings;
    private final WornSatchelModel satchel;
    private final WornPackModel pack;
    private final WornQuiverModel quiver;
    private final WornPouchModel pouch, runePouch;
    private final MinerSackModel minerSack;
    private final TribeGearModel tribeGear;
    private final WornLanternModel lantern;
    private final EquipmentLayerRenderer equipmentRenderer;

    public EquipmentLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer, EntityModelSet models, EquipmentLayerRenderer equipmentRenderer) {
        super(renderer);
        this.cloakBody = new HumanoidModel<>(models.bakeLayer(EquipmentClient.CLOAK_BODY));
        this.cape = new PlayerCapeModel(models.bakeLayer(ModelLayers.PLAYER_CAPE));
        this.wings = new GliderWingsModel(models.bakeLayer(GliderWingsModel.LAYER));
        this.satchel = new WornSatchelModel(models.bakeLayer(WornSatchelModel.LAYER));
        this.pack = new WornPackModel(models.bakeLayer(WornPackModel.LAYER));
        this.quiver = new WornQuiverModel(models.bakeLayer(WornQuiverModel.LAYER));
        this.pouch = new WornPouchModel(models.bakeLayer(WornPouchModel.LAYER), false);
        this.runePouch = new WornPouchModel(models.bakeLayer(WornPouchModel.LAYER), true);
        this.minerSack = new MinerSackModel(models.bakeLayer(MinerSackModel.LAYER));
        this.tribeGear = new TribeGearModel(models.bakeLayer(TribeGearModel.LAYER));
        this.lantern = new WornLanternModel(models.bakeLayer(WornLanternModel.LAYER));
        this.equipmentRenderer = equipmentRenderer;
        // only body and arms, like a chest piece
        cloakBody.head.visible = cloakBody.hat.visible = cloakBody.rightLeg.visible = cloakBody.leftLeg.visible = false;
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        if (state.isInvisible) return;
        for (ItemStack worn : new ItemStack[] {state.headEquipment, state.chestEquipment, state.legsEquipment, state.feetEquipment}) {
            RiftArmorModel.Piece piece = RiftArmorModel.piece(worn);
            // the armour's own render type (it is drawn a hair toward the camera, so an eyes layer would hide behind it), fully lit
            if (piece != null) collector.order(4).submitModel(piece.model(), state, poseStack, RenderTypes.armorCutoutNoCull(piece.glow),
                    LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor);
        }
        ItemStack cloak = EquipmentClient.cloak(state);
        if (cloak != null && cloak.getItem() instanceof CloakItem item) {
            equipmentRenderer.renderLayers(EquipmentClientInfo.LayerType.HUMANOID, item.asset(), cloakBody, state, cloak, poseStack, collector, light, state.outlineColor);
            if (item.hasCape()) {
                poseStack.pushPose();
                if (EquipmentClient.chestArmored(state)) poseStack.translate(0.0F, -0.053125F, 0.06875F); // as vanilla's CapeLayer
                collector.submitModel(cape, state, poseStack, RenderTypes.entityCutout(capeTexture(cloak)), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                poseStack.popPose();
            } else {
                var type = cloak.hasFoil() ? RenderTypes.armorCutoutNoCullGlint(GliderWingsModel.TEXTURE) : RenderTypes.entityCutout(GliderWingsModel.TEXTURE);
                collector.submitModel(wings, state, poseStack, type, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                collector.order(1).submitModel(wings, state, poseStack, RenderTypes.eyes(GliderWingsModel.GLOW), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
            }
        }
        if (EquipmentClient.satchel(state)) {
            collector.submitModel(satchel, state, poseStack, RenderTypes.entityCutout(WornSatchelModel.TEXTURE), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        }
        if (EquipmentClient.pack(state)) {
            collector.submitModel(pack, state, poseStack, RenderTypes.entityCutout(WornPackModel.TEXTURE), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        }
        if (EquipmentClient.pouch(state, false, false) || EquipmentClient.pouch(state, true, false)) {
            collector.submitModel(pouch, state, poseStack, RenderTypes.entityCutout(WornPouchModel.TEXTURE), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        }
        if (EquipmentClient.pouch(state, false, true) || EquipmentClient.pouch(state, true, true)) {
            collector.submitModel(runePouch, state, poseStack, RenderTypes.entityCutout(WornPouchModel.RUNE_TEXTURE), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
            collector.order(1).submitModel(runePouch, state, poseStack, RenderTypes.eyes(WornPouchModel.RUNE_GLOW), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        }
        Identifier gear = EquipmentClient.tribeGear(state);
        if (gear != null) {
            collector.submitModel(tribeGear, state, poseStack, RenderTypes.entityCutout(gear), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        }
        if (EquipmentClient.minerSack(state)) {
            collector.submitModel(minerSack, state, poseStack, RenderTypes.entityCutout(MinerSackModel.TEXTURE), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        }
        Boolean lit = EquipmentClient.lantern(state);
        if (lit != null) {
            // a lit one lights its own iron (block light 12, as the light it gives)
            collector.submitModel(lantern, state, poseStack, RenderTypes.entityCutout(lit ? WornLanternModel.TEXTURE : WornLanternModel.SNUFFED),
                    lit ? LightCoordsUtil.withBlock(light, Math.max(12, LightCoordsUtil.block(light))) : light, OverlayTexture.NO_OVERLAY, state.outlineColor);
            // the souls going round inside the glass, full-bright
            if (lit) collector.order(1).submitModel(lantern, state, poseStack, RenderTypes.eyes(WornLanternModel.glow(state.ageInTicks)), light,
                    OverlayTexture.NO_OVERLAY, state.outlineColor);
        }
        if (EquipmentClient.quiverArrows(state) >= 0) {
            collector.submitModel(quiver, state, poseStack, RenderTypes.entityCutout(WornQuiverModel.TEXTURE), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        }
    }

    private static Identifier capeTexture(ItemStack cloak) {
        Identifier id = BuiltInRegistries.ITEM.getKey(cloak.getItem());
        return id.withPath(p -> "textures/entity/cloak/" + p + ".png");
    }
}
