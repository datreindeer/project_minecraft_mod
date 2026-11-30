package com.mechanical.mixin;

import com.mechanical.client.AxeChopClient;
import com.mechanical.client.SawClient;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third person at a standing trunk: the arms are raised to the cut, which would point the held tool at the sky, so the saw
 * and the axe are turned in the hand just before they are drawn. An arm pose alone can't do it (there is no elbow).
 */
@Mixin(ItemInHandLayer.class)
public abstract class HeldToolMixin {
    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void mechanical$turnTool(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm, PoseStack poseStack,
            SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (!(state instanceof HumanoidRenderState humanoid)) return;
        HumanoidModel.ArmPose pose = arm == HumanoidArm.RIGHT ? humanoid.rightArmPose : humanoid.leftArmPose;
        if (pose == SawClient.SAWING_TREE_POSE.getValue()) SawClient.levelSaw(humanoid, poseStack, stack);
        AxeChopClient.turnAxe(humanoid, arm, poseStack);
    }
}
