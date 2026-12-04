package com.mechanical.client.capital;

import com.mechanical.Mechanical;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Capital's guards (capital/CapitalGuard): a knight standing at his post, the longsword planted point down before him
 * with both hands on the grip. The guard wears a kite shield on his back and a comb on the helm; the Captain a plume and
 * his mantle with the great cape. Boxes and skins: scripts/gen_capital_guard.py (CapitalGuardGeometry); the motion here:
 * a slow breath, the head turned to whoever he watches, the cape stirring, legs that walk him back to his post.
 */
public class CapitalGuardModel extends EntityModel<CapitalGuardModel.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_guard"), "main");

    public static class State extends LivingEntityRenderState {
        public boolean captain;
    }

    private final ModelPart body, head, rightArm, leftArm, rightLeg, leftLeg, sword, shield, mantle, cape, capeLow, comb, plume;

    public CapitalGuardModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = root.getChild("head");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        sword = root.getChild("sword");
        shield = body.getChild("shield");
        mantle = body.getChild("mantle");
        cape = body.getChild("cape");
        capeLow = cape.getChild("cape_low");
        comb = head.getChild("comb");
        plume = head.getChild("plume");
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        shield.visible = comb.visible = !s.captain;
        mantle.visible = cape.visible = plume.visible = s.captain;
        float t = s.ageInTicks;
        head.yRot = Mth.clamp(s.yRot, -50.0F, 50.0F) * Mth.DEG_TO_RAD;
        head.xRot = Mth.clamp(s.xRot, -30.0F, 30.0F) * Mth.DEG_TO_RAD;
        // a slow breath lifting the chest and the hands on the grip a little
        float breath = Mth.sin(t * 0.06F) * 0.35F;
        for (ModelPart p : new ModelPart[] {body, head, rightArm, leftArm, sword}) p.y += breath;
        // walking back to his post
        float walk = s.walkAnimationSpeed, pos = s.walkAnimationPos;
        rightLeg.xRot = Mth.cos(pos * 0.6662F) * 1.2F * walk;
        leftLeg.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.2F * walk;
        cape.xRot += Mth.sin(t * 0.04F) * 0.03F + walk * 0.4F;
        capeLow.xRot += Mth.sin(t * 0.04F - 0.8F) * 0.04F + walk * 0.2F;
    }
}
