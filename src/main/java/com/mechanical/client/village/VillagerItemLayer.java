package com.mechanical.client.village;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.effects.SpearAnimations;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwingAnimationType;

/**
 * ItemInHandLayer for {@link VillagerArmsModel}: tools and weapons are held the vanilla way, sticking forward out of the fist;
 * anything else (a book, a map, a potion, bread, an emerald to trade) stands upright in the hand with its face to the front,
 * instead of lying flat like a tray as vanilla would show it.
 */
public class VillagerItemLayer<S extends VillagerArmsRenderState> extends ItemInHandLayer<S, VillagerArmsModel<S>> {
    public VillagerItemLayer(RenderLayerParent<S, VillagerArmsModel<S>> renderer) {
        super(renderer);
    }

    /** Held like a tool: anything that wears out (tools, weapons, rods, bows, hammers, chisels) except shears. */
    static boolean toolLike(ItemStack stack) {
        return stack.isDamageableItem() && !stack.is(Items.SHEARS);
    }

    @Override
    protected void submitArmWithItem(S state, ItemStackRenderState item, ItemStack itemStack, HumanoidArm arm, PoseStack poseStack,
            SubmitNodeCollector collector, int lightCoords) {
        if (item.isEmpty()) return;
        poseStack.pushPose();
        getParentModel().translateToHand(state, arm, poseStack);
        poseStack.rotateDegrees(Axis.XP, -90.0F);
        poseStack.rotateDegrees(Axis.YP, 180.0F);
        boolean left = arm == HumanoidArm.LEFT;
        boolean baby = state.isBaby;
        poseStack.translate((left ? -1 : 1) * (baby ? 0.0F : 1.0F) / 16.0F, (baby ? 1.0F : 2.0F) / 16.0F, (baby ? -4.5F : -10.0F) / 16.0F);
        if (state.currentSwing != null && state.currentSwing.hand().asArm(state.mainArm) == arm
                && state.currentSwing.animation().type() == SwingAnimationType.STAB) {
            SpearAnimations.thirdPersonAttackItem(state, poseStack);
        }
        float ticksUsingItem = state.ticksUsingItem(arm);
        if (ticksUsingItem != 0.0F) {
            (arm == HumanoidArm.RIGHT ? state.rightArmPose : state.leftArmPose).animateUseItem(state, poseStack, ticksUsingItem, arm, itemStack);
        }
        if (!toolLike(itemStack)) {
            // here the item's y axis points forward and z up: stand it up, face forward, in front of the fist
            poseStack.rotateDegrees(Axis.XP, 90.0F);
            poseStack.translate(0.0F, UPRIGHT_DROP / 16.0F, UPRIGHT_FORWARD / 16.0F);
        }
        item.submit(poseStack, collector, lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
        poseStack.popPose();
    }

    private static final float UPRIGHT_DROP = -2.0F;
    private static final float UPRIGHT_FORWARD = -1.5F;
}
