package com.mechanical.mixin;

import com.mechanical.client.SawClient;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third-person sawing at a standing trunk: the arm is raised to the cut, which would point the held saw at the sky; this
 * turns it in the hand to lie level into the kerf. An extended ArmPose can't override the method itself.
 */
@Mixin(HumanoidModel.ArmPose.class)
public abstract class SawArmPoseMixin {
    @Inject(method = "animateUseItem", at = @At("HEAD"))
    private <S extends ArmedEntityRenderState> void mechanical$levelSaw(S state, PoseStack poseStack, float ticksUsingItem, HumanoidArm arm,
            ItemStack stack, CallbackInfo ci) {
        if ((Object) this == SawClient.SAWING_TREE_POSE.getValue()) SawClient.levelSaw(state, poseStack, stack);
    }
}
