package com.mechanical.client.people;

import com.mechanical.Mechanical;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Wizard: robe in a front and a back panel over the legs, pointed hat bent back, three-tier beard, arms with an elbow and a
 * walking staff through the right fist. Boxes, skins and the rest pose (the holding pose): scripts/gen_wizards.py
 * (WizardGeometry); the motion here, added on top of the rest pose. Keep in step with gen_wizards.wizard_pose (the preview).
 * <ul>
 * <li>walk: short steps, the robe panels swing out over the stepping leg (never letting it through), hems lag, body bobs and
 * sways, the left arm swings, the right walks the staff: lifted forward as the left foot steps, planted again;</li>
 * <li>idle: breathing, beard and hat tip sway, now and then a tap of the staff;</li>
 * <li>casting: both arms rise over the wind-up, the staff tips toward the target, the orb flares at the throw, then a recoil;</li>
 * <li>hurt: a flinch back.</li>
 * </ul>
 * The staff is solved each frame so it stands upright in the world (or tips forward as much as the cast asks) whatever the
 * body and arm do.
 */
public class WizardModel extends EntityModel<WizardModel.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "wizard"), "main");

    public static class State extends LivingEntityRenderState {
        public int variant;
        /** 0 at rest to 1 with the staff raised. */
        public float cast;
        /** The orb's flare at the throw, 0..1. */
        public float flare;
        /** The kick after the throw, 0..1. */
        public float recoil;
        /** 1 just hurt, falling to 0. */
        public float hurt;
        /** A per-wizard offset so a crowd does not tap in step. */
        public float seed;
    }

    private final ModelPart body, head, beard2, beard3, hat3, hat4, hat5, robeFront, robeBack, hemFront, hemBack, rightLeg, leftLeg,
            rightArm, rightFore, leftArm, leftFore, staff, orb, halo;

    public WizardModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        beard2 = head.getChild("beard").getChild("beard2");
        beard3 = beard2.getChild("beard3");
        hat3 = head.getChild("hat").getChild("hat2").getChild("hat3");
        hat4 = hat3.getChild("hat4");
        hat5 = hat4.getChild("hat5");
        robeFront = body.getChild("robe_front");
        robeBack = body.getChild("robe_back");
        hemFront = robeFront.getChild("hem_front");
        hemBack = robeBack.getChild("hem_back");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        rightArm = body.getChild("right_arm");
        rightFore = rightArm.getChild("right_forearm");
        leftArm = body.getChild("left_arm");
        leftFore = leftArm.getChild("left_forearm");
        staff = rightFore.getChild("staff");
        orb = staff.getChild("orb");
        halo = orb.getChild("halo");
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s); // back to the rest (holding) pose
        float t = s.ageInTicks, cast = s.cast, recoil = s.recoil, hurt = s.hurt;
        float speed = Math.min(s.walkAnimationSpeed, 1.0F), phase = s.walkAnimationPos * 0.6662F;
        float sw = Mth.cos(phase) * speed, sn = Mth.sin(phase) * speed, idle = 1.0F - speed;

        // legs take short steps; the panels open over them, the hems lag behind
        float leg = sw * 0.5F, open = Math.abs(sw) * 0.46F;
        rightLeg.xRot += leg;
        leftLeg.xRot -= leg;
        float lean = cast * 0.1F - recoil * 0.06F - hurt * 0.14F;
        robeFront.xRot += -open - lean;
        robeBack.xRot += open * 0.8F - lean;
        robeFront.zRot += sn * 0.03F;
        robeBack.zRot += sn * 0.03F;
        hemFront.xRot += -open * 0.25F - Mth.sin(t * 0.09F) * 0.02F * idle;
        hemBack.xRot += open * 0.35F + Mth.sin(t * 0.09F + 1) * 0.02F * idle;

        body.y += Math.abs(sw) * 0.7F + Mth.sin(t * 0.08F) * 0.2F * idle;
        body.xRot += lean;
        body.yRot += sn * 0.05F;
        body.zRot += sn * 0.025F;

        float breathe = Mth.sin(t * 0.08F) * idle;
        leftArm.xRot += sw * 0.5F - cast * 1.15F - hurt * 0.3F;
        leftArm.zRot += -breathe * 0.03F - cast * 0.15F - hurt * 0.25F;
        leftFore.xRot += -Math.abs(sw) * 0.2F - cast * 0.45F;
        // the right arm walks the staff: forward and lifted as the left foot steps, then planted; a tap now and then at rest
        float tick = (t + s.seed) % 150.0F;
        float tap = tick < 18.0F ? Math.max(0.0F, Mth.sin(tick / 18.0F * Mth.PI)) : 0.0F;
        rightArm.xRot += -Math.max(0.0F, sw) * 0.42F - tap * 0.12F * idle - cast * 1.45F + recoil * 0.4F - hurt * 0.15F;
        rightArm.zRot += breathe * 0.03F + hurt * 0.2F;
        rightFore.xRot += cast * 0.85F;
        solveStaff(cast * 0.95F - recoil * 0.35F);
        float glow = 1.0F + s.flare * 0.45F;
        orb.xScale = orb.yScale = orb.zScale = glow;
        halo.visible = s.flare > 0.05F;
        halo.xScale = halo.yScale = halo.zScale = 0.7F + s.flare * 0.5F;

        // the head looks where he looks; hat and beard ride on it, and sway
        head.yRot = Mth.clamp(s.yRot, -70.0F, 70.0F) * Mth.DEG_TO_RAD;
        head.xRot = s.xRot * Mth.DEG_TO_RAD * 0.8F + Mth.sin(t * 0.05F) * 0.03F * idle - hurt * 0.25F;
        beard2.xRot += -Math.abs(sw) * 0.12F;
        beard2.zRot += Mth.sin(t * 0.06F) * 0.05F * idle + sn * 0.08F;
        beard3.xRot += -Math.abs(sw) * 0.12F;
        beard3.zRot += Mth.sin(t * 0.06F - 0.6F) * 0.07F * idle + sn * 0.1F;
        float nod = Mth.sin(t * 0.07F) * 0.04F + Math.abs(sw) * 0.06F;
        ModelPart[] tip = {hat3, hat4, hat5};
        for (int i = 0; i < tip.length; i++) {
            tip[i].xRot += nod * (1 + i * 0.6F);
            tip[i].zRot += (Mth.sin(t * 0.05F + i * 0.5F) * 0.04F + sn * 0.05F) * (1 + i);
        }
    }

    /** Turns the staff (child of body, arm, forearm) so that in the body's parent frame it is upright, tipped forward by tilt. */
    private void solveStaff(float tilt) {
        float[] chain = mul(mul(rot(body), rot(rightArm)), rot(rightFore));
        float[] want = mul(transpose(chain), rot(tilt, 0, 0));
        staff.xRot = (float) Math.atan2(want[7], want[8]);
        staff.yRot = (float) Math.asin(Mth.clamp(-want[6], -1.0F, 1.0F));
        staff.zRot = (float) Math.atan2(want[3], want[0]);
    }

    // 3x3 row-major rotation matrices, ModelPart order: Rz * Ry * Rx

    public static float[] rot(ModelPart p) {
        return rot(p.xRot, p.yRot, p.zRot);
    }

    public static float[] rot(float x, float y, float z) {
        float cx = Mth.cos(x), sx = Mth.sin(x), cy = Mth.cos(y), sy = Mth.sin(y), cz = Mth.cos(z), sz = Mth.sin(z);
        float[] rx = {1, 0, 0, 0, cx, -sx, 0, sx, cx}, ry = {cy, 0, sy, 0, 1, 0, -sy, 0, cy}, rz = {cz, -sz, 0, sz, cz, 0, 0, 0, 1};
        return mul(mul(rz, ry), rx);
    }

    public static float[] mul(float[] a, float[] b) {
        float[] r = new float[9];
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++)
                r[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j];
        return r;
    }

    public static float[] transpose(float[] a) {
        return new float[] {a[0], a[3], a[6], a[1], a[4], a[7], a[2], a[5], a[8]};
    }
}
