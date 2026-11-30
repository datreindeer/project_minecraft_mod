package com.mechanical.client;

import com.mechanical.Bronze;
import com.mechanical.Mechanical;
import com.mechanical.SawItem;
import com.mechanical.Smithing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * Sawing a fallen log with a saw (Bronze, Iron, Steel) ({@link SawItem}), drawn from the use time so the motion is in step with the
 * server's strokes. Third person (everyone: whether a player is using an item is synced): the saw arm drives the saw back
 * and forth down at the log, the other hand braced on it. First person: the held saw goes forward and back, tipped down.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class SawClient {
    /** ArmPose MECHANICAL_SAWING (META-INF/enumextensions.json): two-handed, so it poses both arms itself. */
    public static final EnumProxy<HumanoidModel.ArmPose> SAWING_POSE = new EnumProxy<>(HumanoidModel.ArmPose.class,
            true, true, (IArmPoseTransformer) SawClient::poseArms);

    /** ArmPose MECHANICAL_SAWING_TREE: the same at a standing trunk, the saw level at the cut. */
    public static final EnumProxy<HumanoidModel.ArmPose> SAWING_TREE_POSE = new EnumProxy<>(HumanoidModel.ArmPose.class,
            true, true, (IArmPoseTransformer) SawClient::poseArmsAtTree);

    /** Is the sawing at a standing trunk (not a fallen log)? Asked for any player, from where they look. */
    private static boolean atTree(LivingEntity entity) {
        return entity.pick(5.0, 1.0F, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && entity.level().getBlockState(hit.getBlockPos()).is(BlockTags.LOGS);
    }

    private static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        @Override
        public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
            if (!entity.isUsingItem() || entity.getUsedItemHand() != hand) return null;
            return (atTree(entity) ? SAWING_TREE_POSE : SAWING_POSE).getValue();
        }

        @Override
        public boolean applyForgeHandTransform(PoseStack poseStack, PlayerRenderState playerState, HumanoidArm arm, ItemStack item,
                float partialTick, float equipProcess, float swingProcess) {
            Player player = Minecraft.getInstance().player;
            if (player == null || !player.isUsingItem() || player.getUsedItemHand().asArm(player.getMainArm()) != arm) return false;
            int side = arm == HumanoidArm.RIGHT ? 1 : -1;
            float push = SawItem.push(player.getTicksUsingItem(partialTick), strokeTicks(item));
            poseStack.translate(side * 0.56F, -0.52F + equipProcess * -0.6F, -0.72F); // vanilla's held-item position
            if (atTree(player)) {
                poseStack.translate(side * -0.2F, 0.12F, 0.08F - 0.34F * push); // up at the cut, driving in and out
                poseStack.rotateDegrees(Axis.XP, -72.0F); // the blade laid level, into the trunk
                poseStack.rotateDegrees(Axis.YP, side * 20.0F);
            } else {
                poseStack.translate(side * -0.14F, -0.1F - 0.06F * push, 0.08F - 0.34F * push); // in front, driving forward and back
                poseStack.rotateDegrees(Axis.XP, -40.0F); // blade tipped forward, down at the log
            }
            return true;
        }
    };

    @SubscribeEvent
    static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(EXTENSIONS, Bronze.BRONZE_SAW.get(), Smithing.IRON_SAW.get(), Smithing.STEEL_SAW.get());
    }

    private static int strokeTicks(ItemStack stack) {
        return stack.getItem() instanceof SawItem saw ? saw.strokeTicks : SawItem.STROKE_TICKS;
    }

    /** Called for the saw arm only (the pose affects the other hand's too). */
    private static void poseArms(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        ModelPart saw = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        ModelPart brace = arm == HumanoidArm.RIGHT ? model.leftArm : model.rightArm;
        float push = SawItem.push(state.ticksUsingItem, strokeTicks(state.getUseItemStackForArm(arm)));
        // reaching down-forward to the log: pulled back the arm hangs lower and the shoulder draws back, pushed it reaches out
        saw.xRot = -0.6F - 0.5F * push;
        saw.yRot = -side * 0.12F;
        saw.zRot = 0;
        saw.z += 1.0F - 2.0F * push;
        // the other hand steadies the log beside the cut
        brace.xRot = -0.8F;
        brace.yRot = side * 0.45F;
        brace.zRot = 0;
    }

    /** How far (radians) {@link #poseArmsAtTree} raises the saw arm from hanging. */
    private static float raise(float push, float aim) {
        return 1.3F + 0.25F * push - aim;
    }

    private static float aim(float xRot) {
        return Mth.clamp(xRot, -40.0F, 55.0F) * Mth.DEG_TO_RAD * 0.8F;
    }

    /** The held saw turned back down by the arm's raise, in the hand's frame (mixin SawArmPoseMixin). */
    public static void levelSaw(Object renderState, PoseStack poseStack, ItemStack stack) {
        if (!(renderState instanceof HumanoidRenderState state)) return;
        float push = SawItem.push(state.ticksUsingItem, strokeTicks(stack));
        poseStack.rotate(Axis.XP.rotation(-raise(push, aim(state.xRot))));
    }

    /** At a standing trunk: both arms out level (following the look up or down to the cut), pushing and pulling. */
    private static void poseArmsAtTree(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        ModelPart saw = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        ModelPart brace = arm == HumanoidArm.RIGHT ? model.leftArm : model.rightArm;
        float push = SawItem.push(state.ticksUsingItem, strokeTicks(state.getUseItemStackForArm(arm)));
        float aim = aim(state.xRot);
        saw.xRot = -raise(push, aim);
        saw.yRot = -side * 0.1F;
        saw.zRot = 0;
        saw.z += 2.0F - 3.5F * push; // the shoulder draws well back on the pull
        // the other hand against the trunk above the cut
        brace.xRot = -1.65F + aim;
        brace.yRot = side * 0.4F;
        brace.zRot = 0;
    }

    private SawClient() {}
}
