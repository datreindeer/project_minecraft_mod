package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.MageKind;
import com.mechanical.client.people.WizardModel;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Mage Guild's mages (capital/CapitalMage), one layer per kind and gender: the Wizard's boxes with a hat, a hood or a bare head, and a
 * staff, a held flask or book, or free hands (scripts/gen_capital_mages.py, CapitalMageGeometry; which a layer has is read off its parts).
 * The motion is the Wizard's walk and idle; casting raises the staff (the orb flares now and then) or both hands (a small wisp over the
 * left); the archivist reads from a floating book while resting. Keep {@link #setupAnim} in step with pose() in the script.
 */
public class CapitalMageModel extends EntityModel<CapitalMageModel.State> {
    public static ModelLayerLocation layer(int kind, int gender) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_mage"), CapitalMageGeometry.KINDS[kind] + (gender == 0 ? "_m" : "_f"));
    }

    public static class State extends LivingEntityRenderState {
        public int kind, gender, skin;
        /** A stable per-mage phase in 0..1, so neighbours do not move in step. */
        public float phase;
        /** Smoothed weights of the three modes (rest, walking, casting); they add up to 1. */
        public float w0 = 1.0F, w1, w2;
    }

    private final boolean free;
    private final ModelPart body, head, robeFront, robeBack, hemFront, hemBack, rightLeg, leftLeg, rightArm, rightFore, leftArm, leftFore;
    // each null where the layer has none
    private final ModelPart staff, orb, halo, beard2, beard3, hat3, hat4, hat5, book, wisp;

    public CapitalMageModel(ModelPart root, int kind, int gender) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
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
        staff = child(rightFore, "staff");
        orb = child(staff, "orb");
        halo = child(orb, "halo");
        beard2 = child(child(head, "beard"), "beard2");
        beard3 = child(beard2, "beard3");
        hat3 = child(child(child(head, "hat"), "hat2"), "hat3");
        hat4 = child(hat3, "hat4");
        hat5 = child(hat4, "hat5");
        book = child(body, "book");
        wisp = child(body, "wisp");
        free = staff == null && child(rightFore, "prop") == null;
    }

    private static ModelPart child(ModelPart parent, String name) {
        return parent != null && parent.hasChild(name) ? parent.getChild(name) : null;
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s); // back to the rest pose
        float t = s.ageInTicks + s.phase * 97.0F;
        float speed = Math.min(s.walkAnimationSpeed, 1.0F) * Mth.clamp(s.w1 * 1.5F, 0.0F, 1.0F), step = s.walkAnimationPos * 0.6662F;
        float sw = Mth.cos(step) * speed, sn = Mth.sin(step) * speed, idle = 1.0F - speed;
        float cast = s.w2, study = book != null && s.kind == MageKind.ARCHIVIST.ordinal() ? s.w0 : 0.0F;
        float c = staff != null ? cast * (0.5F + 0.2F * Mth.sin(t * 0.05F)) : cast * (0.85F + 0.15F * Mth.sin(t * 0.09F));

        float open = Math.abs(sw) * 0.46F, lean = c * 0.08F;
        rightLeg.xRot += sw * 0.5F;
        leftLeg.xRot -= sw * 0.5F;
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
        if (staff != null) {
            float tick = t % 150.0F;
            float tap = tick < 18.0F ? Math.max(0.0F, Mth.sin(tick / 18.0F * Mth.PI)) : 0.0F;
            leftArm.xRot += sw * 0.5F - c * 1.15F;
            leftArm.zRot += -breathe * 0.03F - c * 0.15F;
            leftFore.xRot += -Math.abs(sw) * 0.2F - c * 0.45F;
            rightArm.xRot += -Math.max(0.0F, sw) * 0.42F - tap * 0.12F * idle - c * 1.45F;
            rightArm.zRot += breathe * 0.03F;
            rightFore.xRot += c * 0.85F;
            // the staff stands upright (tipped forward as he casts) whatever the body and arm do
            float[] chain = WizardModel.mul(WizardModel.mul(WizardModel.rot(body), WizardModel.rot(rightArm)), WizardModel.rot(rightFore));
            float[] want = WizardModel.mul(WizardModel.transpose(chain), WizardModel.rot(c * 0.6F, 0, 0));
            staff.xRot = (float) Math.atan2(want[7], want[8]);
            staff.yRot = (float) Math.asin(Mth.clamp(-want[6], -1.0F, 1.0F));
            staff.zRot = (float) Math.atan2(want[3], want[0]);
            float flare = cast * (float) Math.pow(Math.max(0.0F, Mth.sin(t * 0.07F)), 3);
            orb.xScale = orb.yScale = orb.zScale = 1.0F + flare * 0.45F;
            halo.visible = flare > 0.05F;
            halo.xScale = halo.yScale = halo.zScale = 0.7F + flare * 0.5F;
        } else {
            leftArm.xRot += sw * 0.5F - c * 0.7F - study * 0.5F;
            leftArm.zRot += -breathe * 0.03F - c * 0.09F;
            leftFore.xRot += -Math.abs(sw) * 0.2F - c * 0.8F - study * 0.9F;
            if (free) {
                rightArm.xRot += -sw * 0.5F - c * 0.7F;
                rightArm.zRot += breathe * 0.03F + c * 0.09F;
                rightFore.xRot += -Math.abs(sw) * 0.2F - c * 0.8F - Mth.sin(t * 0.13F) * 0.12F * cast;
            } else {
                rightArm.xRot -= c * 0.15F;
                rightArm.zRot += breathe * 0.03F;
            }
        }
        if (wisp != null) {
            wisp.visible = cast > 0.5F;
            wisp.xScale = wisp.yScale = wisp.zScale = cast * (0.85F + 0.15F * Mth.sin(t * 0.3F));
            wisp.yRot += t * 0.1F;
        }
        if (book != null) book.y += Mth.sin(t * 0.08F) * 0.5F;

        // the head follows whoever is near, less at work
        float look = 1.0F - 0.75F * s.w2;
        head.yRot = Mth.clamp(s.yRot, -45.0F, 45.0F) * Mth.DEG_TO_RAD * look - study * 0.3F;
        head.xRot = Mth.clamp(s.xRot, -25.0F, 25.0F) * Mth.DEG_TO_RAD * look + Mth.sin(t * 0.05F) * 0.03F * idle + study * 0.22F;
        if (beard2 != null) {
            beard2.xRot += -Math.abs(sw) * 0.12F;
            beard2.zRot += Mth.sin(t * 0.06F) * 0.05F * idle + sn * 0.08F;
            beard3.xRot += -Math.abs(sw) * 0.12F;
            beard3.zRot += Mth.sin(t * 0.06F - 0.6F) * 0.07F * idle + sn * 0.1F;
        }
        if (hat3 != null) {
            float nod = Mth.sin(t * 0.07F) * 0.04F + Math.abs(sw) * 0.06F;
            ModelPart[] tip = {hat3, hat4, hat5};
            for (int i = 0; i < tip.length; i++) {
                tip[i].xRot += nod * (1 + i * 0.6F);
                tip[i].zRot += (Mth.sin(t * 0.05F + i * 0.5F) * 0.04F + sn * 0.05F) * (1 + i);
            }
        }
    }
}
