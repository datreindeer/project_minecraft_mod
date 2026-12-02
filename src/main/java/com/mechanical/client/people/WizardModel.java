package com.mechanical.client.people;

import com.mechanical.Mechanical;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Wizard: long robe in two pieces that sway, a hat bent back, a long beard, a staff with a glowing orb held upright in the
 * right hand. Boxes and skins: scripts/gen_wizards.py (WizardGeometry); the motion here. The staff stays upright while he
 * walks; casting, the arm rises and the staff tips forward.
 */
public class WizardModel extends EntityModel<WizardModel.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "wizard"), "main");

    public static class State extends LivingEntityRenderState {
        public int variant;
        /** 0 at rest to 1 with the staff raised. */
        public float cast;
    }

    private final ModelPart body, head, hat2, hat3, hat4, rightArm, leftArm, staff, skirt1, skirt2, rightLeg, leftLeg;

    public WizardModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        ModelPart hat = head.getChild("hat");
        hat2 = hat.getChild("hat2");
        hat3 = hat2.getChild("hat3");
        hat4 = hat3.getChild("hat4");
        rightArm = body.getChild("right_arm");
        leftArm = body.getChild("left_arm");
        staff = rightArm.getChild("staff");
        skirt1 = body.getChild("skirt1");
        skirt2 = skirt1.getChild("skirt2");
        rightLeg = body.getChild("right_leg");
        leftLeg = body.getChild("left_leg");
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks, cast = s.cast;
        float speed = Math.min(s.walkAnimationSpeed, 1.0F), phase = s.walkAnimationPos * 0.6662F, swing = Mth.cos(phase) * speed;
        body.zRot = Mth.sin(phase) * 0.03F * speed;
        head.yRot = Mth.clamp(s.yRot, -70.0F, 70.0F) * Mth.DEG_TO_RAD;
        head.xRot = s.xRot * Mth.DEG_TO_RAD * 0.8F;
        // the hat's tip nods slowly, a little more when he walks
        float nod = Mth.sin(t * 0.07F) * 0.03F + swing * 0.05F;
        hat2.xRot += nod;
        hat3.xRot += nod * 1.4F;
        hat4.xRot += nod * 2.0F;
        // the robe swings behind his steps
        skirt1.xRot = Math.abs(swing) * 0.05F;
        skirt2.xRot = Math.abs(swing) * 0.08F + Mth.sin(t * 0.05F) * 0.015F;
        rightLeg.xRot = swing * 0.9F;
        leftLeg.xRot = -swing * 0.9F;
        // the left hand swings; the right holds the staff upright, and raises it, tipped forward, to cast
        leftArm.xRot = -swing * 0.5F - cast * 1.0F;
        leftArm.zRot = -0.05F - cast * 0.35F;
        rightArm.xRot = swing * 0.12F - 0.12F - cast * 1.2F;
        rightArm.zRot = 0.04F;
        staff.xRot = -rightArm.xRot + 0.04F + cast * 0.5F; // total tilt: upright, then forward
        body.xRot = cast * 0.08F;
    }
}
