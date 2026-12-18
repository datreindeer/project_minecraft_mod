package com.mechanical.client.village;

import com.mechanical.Mechanical;
import com.mechanical.village.Heraldry;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;

/**
 * A town land's watchman (village/TownWatch) on the town's people's body: the Capital workers' figure (torso that bobs from the hips,
 * head, upper arm, forearm and hand, thigh and shin), boxes and skins from scripts/gen_town_watch.py (TownWatchGeometry), one layer per
 * gender. The fighting is vanilla's: an invisible {@link HumanoidModel} works out the arms for the blow, the drawn bow, the crossbow
 * wound and levelled, the spear and the raised shield, and its arm, head and body angles are laid onto this body; the elbows bend on
 * a hanging or carrying arm and stay straight when the pose aims, the knees take the stride, the mail skirt and the tabard's flap
 * swing with the legs. Held items are the real ones (ItemInHandLayer through {@link #translateToHand}). Abed he lies still.
 */
public class TownWatchModel extends EntityModel<TownWatchModel.State> implements ArmedModel<TownWatchModel.State> {
    public static ModelLayerLocation layer(int gender) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "town_watchman"), gender == 0 ? "m" : "f");
    }

    public static class State extends HumanoidRenderState {
        public Heraldry arms;
        public int gender, skin;
        /** The night watch's lantern, drawn as the block held by its handle in {@link #lanternArm}'s fist (the item is a flat sprite, edge-on from the front). */
        public final net.minecraft.client.renderer.block.BlockModelRenderState lantern = new net.minecraft.client.renderer.block.BlockModelRenderState();
        public net.minecraft.world.entity.HumanoidArm lanternArm = net.minecraft.world.entity.HumanoidArm.LEFT;
        /** A spear at rest (no foe): stood upright in the fist beside him, drawn from {@link #spearArm}'s fist, not the item's slant through his body. */
        public final net.minecraft.client.renderer.item.ItemStackRenderState spear = new net.minecraft.client.renderer.item.ItemStackRenderState();
        public net.minecraft.world.entity.HumanoidArm spearArm = net.minecraft.world.entity.HumanoidArm.RIGHT;
    }

    private final HumanoidModel<State> rig = new HumanoidModel<>(LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F), 64, 64).bakeRoot());
    private final float legLen;
    private final ModelPart body, head, rightArm, rightFore, rightHand, leftArm, leftFore, leftHand, rightLeg, leftLeg, rightShin, leftShin, skirt;

    public TownWatchModel(ModelPart root, int gender) {
        super(root);
        legLen = gender == 0 ? 11.0F : 10.5F;
        body = root.getChild("body");
        head = body.getChild("head");
        rightArm = body.getChild("right_arm");
        rightFore = rightArm.getChild("right_fore");
        rightHand = rightFore.getChild("right_hand");
        leftArm = body.getChild("left_arm");
        leftFore = leftArm.getChild("left_fore");
        leftHand = leftFore.getChild("left_hand");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        rightShin = rightLeg.getChild("right_shin");
        leftShin = leftLeg.getChild("left_shin");
        skirt = body.getChild("apron_low");
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        if (s.hasPose(Pose.SLEEPING)) return; // abed: lies still, as the town's residents do
        rig.setupAnim(s);
        // the look and the blow's twist; the arms hang from the body, so they take its turn off theirs
        head.xRot = rig.head.xRot;
        body.yRot = rig.body.yRot;
        head.yRot = rig.head.yRot - body.yRot;
        arm(rightArm, rig.rightArm);
        arm(leftArm, rig.leftArm);
        rightFore.xRot = elbow(s, HumanoidArm.RIGHT, rightArm);
        leftFore.xRot = elbow(s, HumanoidArm.LEFT, leftArm);
        // the spear at rest: its arm down at his side and a little out, the forearm a touch forward, so the grounded shaft stands
        // beside his hip; the shield arm still at the other side, the shield side-on along it; the lantern held out before him
        if (!s.spear.isEmpty()) {
            hold(s.spearArm, -0.2F, 0.22F, -0.45F);
            hold(s.spearArm.getOpposite(), -0.08F, 0.12F, -0.2F);
        }
        if (!s.lantern.isEmpty()) hold(s.lanternArm, -1.3F, 0.1F, -1.0F); // the upper arm forward, the forearm up: the fist at his shoulder, the lantern under it before his chest

        // the stride: the hips dip at each footfall and the knees give so the feet stay down; the forward knee bends as the leg swings
        float walk = Mth.clamp(s.walkAnimationSpeed, 0.0F, 1.0F);
        float c = Mth.cos(s.walkAnimationPos * 0.6662F), sn = Mth.sin(s.walkAnimationPos * 0.6662F);
        float breath = Mth.sin(s.ageInTicks * 0.07F) * 0.15F * (1.0F - walk);
        float bob = Math.abs(c) * 0.6F * walk;
        body.y += bob + breath;
        rightLeg.y += bob;
        leftLeg.y += bob;
        float a = (float) Math.acos(Mth.clamp(1.0F - bob / legLen, 0.0F, 1.0F));
        float hipR = rig.rightLeg.xRot * 0.75F, hipL = rig.leftLeg.xRot * 0.75F;
        rightLeg.xRot = hipR - a;
        leftLeg.xRot = hipL - a;
        rightShin.xRot = Math.max(0.0F, hipR) * 1.2F + 0.1F + 2.0F * a + Math.max(0.0F, sn) * 0.9F * walk;
        leftShin.xRot = Math.max(0.0F, hipL) * 1.2F + 0.1F + 2.0F * a + Math.max(0.0F, -sn) * 0.9F * walk;
        // the mail skirt and the flap: lifted by the leg that swings forward, tipped by the stride
        skirt.xRot += Math.min(0.0F, Math.min(rightLeg.xRot, leftLeg.xRot)) * 0.6F + Mth.sin(s.ageInTicks * 0.09F) * 0.02F;
        skirt.zRot += (hipR - hipL) * 0.1F;
    }

    /** An arm held still: its lift forward, how far out from the side, the elbow's bend. */
    private void hold(HumanoidArm side, float lift, float out, float bend) {
        boolean right = side == HumanoidArm.RIGHT;
        (right ? rightArm : leftArm).setRotation(lift, 0.0F, right ? out : -out);
        (right ? rightFore : leftFore).xRot = bend;
    }

    /** The rig's arm angles on an arm that hangs from the turned body (the rig's arms already carry the body's turn). */
    private void arm(ModelPart arm, ModelPart from) {
        arm.setRotation(from.xRot, from.yRot - body.yRot, from.zRot);
    }

    /**
     * How far the elbow bends (the forearm's x rotation): straight when the arm aims (bow, crossbow, spear, shield, a blow); a hanging
     * arm bends a little, more as it swings forward; a hand that carries a blade or a bow bends it a little more, the point up.
     */
    private static float elbow(State s, HumanoidArm side, ModelPart arm) {
        HumanoidModel.ArmPose pose = s.getArmPose(side);
        boolean swinging = s.swingAnimation > 0.0F && s.currentSwing != null && s.currentSwing.hand().asArm(s.mainArm) == side;
        if (swinging || pose != HumanoidModel.ArmPose.EMPTY && pose != HumanoidModel.ArmPose.ITEM) return 0.0F;
        float forward = Math.max(0.0F, -arm.xRot);
        return -(pose == HumanoidModel.ArmPose.ITEM ? 0.3F : 0.12F) - forward * 0.45F;
    }

    @Override
    public void translateToHand(State state, HumanoidArm arm, PoseStack pose) {
        boolean right = arm == HumanoidArm.RIGHT;
        root().translateAndRotate(pose);
        body.translateAndRotate(pose);
        (right ? rightArm : leftArm).translateAndRotate(pose);
        (right ? rightFore : leftFore).translateAndRotate(pose);
        (right ? rightHand : leftHand).translateAndRotate(pose);
        // ItemInHandLayer then moves to where a vanilla arm's fist is (its box's centre, 10 px down): put that on this fist
        pose.translate((right ? 1.0F : -1.0F) / 16.0F, -8.0F / 16.0F, 0.0F);
    }
}
