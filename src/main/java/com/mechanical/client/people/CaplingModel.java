package com.mechanical.client.people;

import com.mechanical.Mechanical;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Capling: a short-legged scout under a toadstool cap. Boxes and skins: scripts/gen_caplings.py (CaplingGeometry); the
 * motion here: a quick toddle (the walking-stick arm swings less), a cap that bobs behind the head, arms thrown up (and hops) when it is happy.
 */
public class CaplingModel extends EntityModel<CaplingModel.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capling"), "main");

    public static class State extends LivingEntityRenderState {
        /** Cap colour (0 to Capling.VARIANTS - 1). */
        public int variant;
        public boolean happy;
    }

    private final ModelPart body, head, cap, rightArm, leftArm, rightLeg, leftLeg;

    public CaplingModel(ModelPart root) {
        super(root, RenderTypes::entityCutout);
        body = root.getChild("body");
        head = root.getChild("head");
        cap = head.getChild("cap");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks, spd = Math.min(s.walkAnimationSpeed * 1.6F, 1.0F), gait = s.walkAnimationPos * 0.9F;
        head.yRot = Mth.clamp(s.yRot, -50.0F, 50.0F) * Mth.DEG_TO_RAD;
        head.xRot = s.xRot * Mth.DEG_TO_RAD;
        rightLeg.xRot = Mth.cos(gait) * 1.1F * spd;
        leftLeg.xRot = -Mth.cos(gait) * 1.1F * spd;
        // the cap wobbles a little on every step, and slowly even at rest
        cap.xRot = Mth.sin(gait * 2) * 0.08F * spd + Mth.sin(t * 0.07F) * 0.03F;
        cap.zRot = Mth.sin(gait) * 0.07F * spd;
        float hop = Math.abs(Mth.sin(gait)) * spd * -1.0F;
        body.y += hop;
        head.y += hop;
        rightArm.y += hop;
        leftArm.y += hop;
        if (s.happy) {
            float wave = Mth.sin(t * 0.7F) * 0.35F;
            rightArm.xRot = -2.5F + wave;
            leftArm.xRot = -2.5F - wave;
            rightArm.zRot = 0.3F;
            leftArm.zRot = -0.3F;
            cap.zRot += Mth.sin(t * 0.7F) * 0.12F;
        } else {
            rightArm.xRot = -Mth.cos(gait) * 0.3F * spd; // the stick arm swings less, so the stick keeps near the ground
            leftArm.xRot = Mth.cos(gait) * 0.9F * spd;
            rightArm.zRot = 0.06F + Mth.sin(t * 0.09F) * 0.03F;
            leftArm.zRot = -0.06F - Mth.sin(t * 0.09F) * 0.03F;
        }
    }
}
