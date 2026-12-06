package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.GuardKind;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Capital's guards (capital/CapitalGuard), one layer per {@link GuardKind}. Boxes, skins and the solved hand poses are generated
 * by scripts/gen_capital_guard.py (CapitalGuardGeometry, CapitalGuardPoses); the motion is here, in three modes:
 * STAND (0): the weapon at its post, a slow breath, a weight shift, the head scanning when nobody is near, an occasional shrug;
 * PATROL (1): a relaxed stride from the walk animation, the weapon carried, the free arm swinging, the head alert;
 * MARCH (2): a fixed cadence from the world clock so a whole squad is in step, the weapon at one exact angle, the head fixed forward.
 * The stand pose blends into the carry or march pose by how fast he moves.
 */
public class CapitalGuardModel extends EntityModel<CapitalGuardModel.State> {
    public static ModelLayerLocation layer(GuardKind kind) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_guard"), kind.id);
    }

    public static class State extends LivingEntityRenderState {
        public GuardKind kind = GuardKind.GUARD;
        /** 0 stands at his post, 1 patrols alone, 2 marches in a squad. */
        public int mode;
        /** Place in the squad's column (0 leads). */
        public int slot;
        /** A stable per-guard phase in 0..1, so posted guards do not all look about together. */
        public float phase;
        /** World ticks modulo 20 plus the partial tick: one march cycle, the same for every guard. */
        public float clock;
        /** How fast his body is turning, degrees a tick (signed): the cloak swings out of a turn. */
        public float turn;
    }

    private static final float STEP = Mth.TWO_PI / 20.0F; // one march cycle (two steps) a second

    private final ModelPart body, head, rightArm, leftArm, rightFore, leftFore, rightLeg, leftLeg, weapon;
    private final ModelPart shield, cape, capeLow, plume, plumeTail, tassel, tailA, tailB; // optional, per kind
    private final ModelPart[] rags; // the General's torn cape hem, each strip its own part (empty for the others)
    private final ModelPart[] follow; // everything above the hips that rides the body's bob

    public CapitalGuardModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = root.getChild("head");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightFore = rightArm.getChild("right_forearm");
        leftFore = leftArm.getChild("left_forearm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        weapon = root.getChild("weapon");
        shield = opt(root, "shield");
        cape = opt(body, "cape");
        capeLow = cape == null ? null : opt(cape, "cape_low");
        plume = opt(head, "plume");
        plumeTail = plume == null ? null : opt(plume, "plume_tail");
        int nRags = 0;
        while (capeLow != null && capeLow.hasChild("rag" + nRags)) nRags++;
        rags = new ModelPart[nRags];
        for (int k = 0; k < nRags; k++) rags[k] = capeLow.getChild("rag" + k);
        tassel = opt(weapon, "tassel");
        tailA = opt(body, "tail_a");
        tailB = opt(body, "tail_b");
        follow = shield == null ? new ModelPart[] {body, head, rightArm, leftArm, weapon} : new ModelPart[] {body, head, rightArm, leftArm, weapon, shield};
    }

    private static ModelPart opt(ModelPart parent, String name) {
        return parent.hasChild(name) ? parent.getChild(name) : null;
    }

    private static float smooth(float x) {
        return x * x * (3.0F - 2.0F * x);
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks, ph = s.phase * Mth.TWO_PI;
        float[][] poses = CapitalGuardPoses.POSE[s.kind.ordinal()];
        int[] holds = CapitalGuardPoses.HOLD[s.kind.ordinal()];
        boolean march = s.mode == 2;
        float moving = smooth(Mth.clamp((s.walkAnimationSpeed - 0.04F) / 0.3F, 0.0F, 1.0F));
        float[] a = poses[0], b = poses[march ? 2 : 1];
        int hold = holds[march ? 2 : 1];
        // the weapon and both arms, blended from the stand pose to the carry (march) pose
        weapon.setPos(Mth.lerp(moving, a[0], b[0]), Mth.lerp(moving, a[1], b[1]), Mth.lerp(moving, a[2], b[2]));
        weapon.setRotation(Mth.lerp(moving, a[3], b[3]), Mth.lerp(moving, a[4], b[4]), Mth.lerp(moving, a[5], b[5]));
        rightArm.setRotation(Mth.lerp(moving, a[6], b[6]), Mth.lerp(moving, a[7], b[7]), Mth.lerp(moving, a[8], b[8]));
        rightFore.xRot = Mth.lerp(moving, a[9], b[9]);
        leftArm.setRotation(Mth.lerp(moving, a[10], b[10]), Mth.lerp(moving, a[11], b[11]), Mth.lerp(moving, a[12], b[12]));
        leftFore.xRot = Mth.lerp(moving, a[13], b[13]);

        // the stride: the walk animation on patrol, the world clock in a squad
        float stride = march ? s.clock * STEP : s.walkAnimationPos * 0.6662F;
        float walk = Mth.clamp(s.walkAnimationSpeed, 0.0F, 1.0F);
        float legAmp = march ? 0.75F * moving : 1.0F * walk;
        float armAmp = march ? 0.9F * moving : 0.6F * moving;
        float c = Mth.cos(stride);
        rightLeg.xRot = c * legAmp;
        leftLeg.xRot = -c * legAmp;
        if ((hold & 1) == 0) {
            rightArm.xRot += -c * armAmp;
            rightFore.xRot -= 0.5F * moving * Math.max(0.0F, c) * (armAmp > 0.0F ? 1.0F : 0.0F) + 0.1F * moving; // the elbow bends as the arm swings forward
        }
        if ((hold & 2) == 0) {
            leftArm.xRot += c * armAmp;
            leftFore.xRot -= 0.5F * moving * Math.max(0.0F, -c) * (armAmp > 0.0F ? 1.0F : 0.0F) + 0.1F * moving;
        }

        // posted: a breath, a weight shift to one leg, a shrug now and then
        float rest = 1.0F - moving;
        float sway = Mth.sin(t * 0.021F + ph * 3.0F);
        float shrug = (float) Math.pow(Math.max(0.0F, Mth.sin(t * 0.019F + ph * 5.0F)), 12.0);
        float dx = sway * 0.35F * rest;
        float dy = Mth.sin(t * 0.06F + ph) * 0.3F * rest - shrug * 0.45F * rest;
        dy += Math.abs(c) * (march ? 1.1F : 0.7F) * moving; // each footfall dips the body
        if (sway > 0) leftLeg.xRot -= 0.09F * sway * rest;
        else rightLeg.xRot -= 0.09F * -sway * rest;
        if ((hold & 1) == 0) rightArm.xRot += Mth.sin(t * 0.05F + ph) * 0.02F * rest + shrug * 0.1F * rest;
        if ((hold & 2) == 0) leftArm.xRot += Mth.sin(t * 0.05F + ph + 1.0F) * 0.02F * rest + shrug * 0.1F * rest;
        weapon.xRot += shrug * 0.03F * rest;
        // weapon work, always together with the hands that hold it so nothing comes loose: a polearm's butt tapping the ground now and
        // then at his post, the carried weapon swaying in time with the stride on patrol
        float tap = CapitalGuardPoses.GROUND[s.kind.ordinal()] ? (float) Math.pow(Math.max(0.0F, Mth.sin(t * 0.031F + ph * 7.0F)), 40.0) * rest : 0.0F;
        float sway2 = Mth.sin(stride) * 0.035F * moving * (march ? 0.0F : 1.0F);
        float dTilt = tap * 0.05F + sway2;
        weapon.xRot += dTilt;
        if ((hold & 1) != 0) rightArm.xRot += dTilt;
        if ((hold & 2) != 0) leftArm.xRot += dTilt;
        // the crossbowman sweeps the field with his crossbow while he scans
        float sweepScan = s.kind == GuardKind.CROSSBOWMAN ? (Mth.sin(t * 0.03F + ph) + 0.4F * Mth.sin(t * 0.013F + ph * 2.0F)) * 0.09F * rest : 0.0F;
        if (sweepScan != 0.0F) {
            weapon.yRot += sweepScan;
            rightArm.yRot += sweepScan;
            leftArm.yRot += sweepScan;
        }
        for (ModelPart p : follow) {
            p.x += dx;
            p.y += dy;
        }

        // the head: turned to whoever he watches, scanning when nobody is near, fixed forward in the squad
        float lookW = march ? 0.2F : 1.0F;
        float yaw = Mth.clamp(s.yRot, -50.0F, 50.0F) * Mth.DEG_TO_RAD * lookW;
        float pitch = Mth.clamp(s.xRot, -30.0F, 30.0F) * Mth.DEG_TO_RAD * lookW;
        float idle = march ? 0.0F : Mth.clamp(1.0F - Math.abs(s.yRot) / 12.0F, 0.0F, 1.0F);
        float rate = moving > 0.5F ? 0.07F : 0.03F;
        float scan = (Mth.sin(t * rate + ph) + 0.4F * Mth.sin(t * rate * 0.43F + ph * 2.0F)) * (moving > 0.5F ? 0.5F : 0.45F) * idle;
        head.yRot = yaw + scan + sweepScan * 2.0F;
        head.xRot = pitch + (march ? 0.0F : Mth.sin(t * 0.017F + ph) * 0.03F * idle);

        // cloth: the cape stirs and swings with his pace, the plume follows
        float swing = moving * (march ? 0.35F : 0.45F);
        if (cape != null) cape.xRot += Mth.sin(t * 0.04F + ph) * 0.03F + swing;
        if (capeLow != null) capeLow.xRot += Mth.sin(t * 0.04F - 0.8F + ph) * 0.04F + swing * 0.5F;
        float turn = Mth.clamp(s.turn, -12.0F, 12.0F);
        if (cape != null) cape.zRot += turn * 0.025F;
        if (capeLow != null) capeLow.zRot += turn * 0.04F;
        if (tassel != null) {
            tassel.xRot += Mth.sin(t * 0.07F + ph) * 0.05F + moving * 0.25F * (1.0F + Mth.sin(stride));
            tassel.zRot += turn * 0.04F;
        }
        if (tailA != null) tailA.xRot -= Mth.sin(t * 0.05F + ph) * 0.03F + moving * 0.12F + Math.abs(turn) * 0.01F;
        if (tailB != null) tailB.xRot -= Mth.sin(t * 0.05F + ph + 1.3F) * 0.04F + moving * 0.15F;
        // each torn strip of the General's hem flutters on its own: its own phase, some lifting away from the legs as he walks
        for (int k = 0; k < rags.length; k++) {
            float p = ph + k * 1.7F;
            rags[k].xRot += Mth.sin(t * (0.09F + 0.013F * k) + p) * 0.07F + moving * (0.18F + 0.07F * (k % 3)) * (1.0F + 0.5F * Mth.sin(stride + k));
            rags[k].zRot += Mth.sin(t * 0.06F + p * 1.3F) * 0.04F + turn * 0.015F * (k - 2);
        }
        if (plume != null) plume.xRot += Mth.sin(t * 0.05F + ph) * 0.03F - moving * 0.15F;
        if (plumeTail != null) plumeTail.xRot += Mth.sin(t * 0.06F - 0.6F + ph) * 0.06F + moving * 0.25F;
    }
}
