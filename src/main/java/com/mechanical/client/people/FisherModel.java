package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.people.FisherFolk;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The fisher family (people/FisherFolk): one layer holding three body sets (f_ the Fisherman, w_ the Wife, c_ the Child; boxes and
 * skins from scripts/gen_fisher_art.py), of which the entity's kind is shown. The motion is here: a walk cycle, a breath, a looking
 * about, and the six tasks the server AI sets (see {@link FisherFolk.Task}):
 * <ul>
 * <li>IDLE: stand and walk about; the Fisherman now and then strokes his beard, the Wife wipes her hands on the apron.</li>
 * <li>FISH: the Fisherman holds the rod out over the water (right hand, the left on the hip) and the vanilla swing makes the cast
 * and the bite twitch; the Child dips its net; the Wife stands as idle.</li>
 * <li>MEND: both hands low in front at the belly, head bent, small work with the fingers.</li>
 * <li>TEND: both arms up in front, reaching to a drying rack, a small reach to and fro, face tipped up.</li>
 * <li>DIG: bent forward at the waist, the right arm tending the ground, the left bracing on the knee.</li>
 * <li>SIT: seated, legs straight forward, hands on the thighs (the Child kicks its feet).</li>
 * </ul>
 */
public class FisherModel extends EntityModel<FisherModel.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "fisher_folk"), "main");
    private static final String[] PREFIX = {"f_", "w_", "c_"};

    public static class State extends LivingEntityRenderState {
        public int kind;
        public FisherFolk.Task task = FisherFolk.Task.IDLE;
        /** The vanilla swing, 0..1 (the cast and the bites). */
        public float swing;
        /** A stable per-person phase in 0..1 (from the entity id). */
        public float phase;
    }

    /** The parts of one body set. Optional ones are null for the sets without them. */
    private static final class Rig {
        final ModelPart[] tops = new ModelPart[3];
        final ModelPart body, head, rArm, rFore, lArm, lFore, rLeg, lLeg;
        ModelPart beard, beard2, beard3, hat, flap, rod, line, skirt, hem, knot, tail1, tail2, braid, braid2, braid3, basket, fishA, fishB, net;

        Rig(ModelPart root, String p) {
            body = root.getChild(p + "body");
            head = body.getChild(p + "head");
            rArm = body.getChild(p + "right_arm");
            rFore = rArm.getChild(p + "right_forearm");
            lArm = body.getChild(p + "left_arm");
            lFore = lArm.getChild(p + "left_forearm");
            rLeg = root.getChild(p + "right_leg");
            lLeg = root.getChild(p + "left_leg");
            tops[0] = body;
            tops[1] = rLeg;
            tops[2] = lLeg;
            hat = head.hasChild(p + "hat") ? head.getChild(p + "hat") : null;
            if (hat != null && hat.hasChild(p + "flap")) flap = hat.getChild(p + "flap");
            if (head.hasChild(p + "beard")) {
                beard = head.getChild(p + "beard");
                beard2 = beard.getChild(p + "beard2");
                beard3 = beard2.getChild(p + "beard3");
            }
            if (rFore.hasChild(p + "rod")) {
                rod = rFore.getChild(p + "rod");
                line = rod.getChild(p + "line");
            }
            if (body.hasChild(p + "skirt")) {
                skirt = body.getChild(p + "skirt");
                hem = skirt.getChild(p + "hem");
                knot = head.getChild(p + "knot");
                tail1 = knot.getChild(p + "tail1");
                tail2 = knot.getChild(p + "tail2");
                braid = body.getChild(p + "braid");
                braid2 = braid.getChild(p + "braid2");
                braid3 = braid2.getChild(p + "braid3");
                basket = body.getChild(p + "basket");
                fishA = basket.getChild(p + "fishA");
                fishB = basket.getChild(p + "fishB");
            }
            if (lFore.hasChild(p + "net")) net = lFore.getChild(p + "net");
        }
    }

    private final Rig[] rigs = new Rig[3];

    public FisherModel(ModelPart root) {
        super(root);
        for (int k = 0; k < 3; k++) rigs[k] = new Rig(root, PREFIX[k]);
    }

    private static float smooth(float x) {
        return x * x * (3.0F - 2.0F * x);
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        int k = Mth.clamp(s.kind, 0, 2);
        for (int i = 0; i < 3; i++)
            for (ModelPart p : rigs[i].tops) p.visible = i == k;
        Rig r = rigs[k];
        boolean fisher = k == FisherFolk.FISHERMAN, wife = k == FisherFolk.WIFE, kid = k == FisherFolk.CHILD;
        FisherFolk.Task task = s.task;
        float t = s.ageInTicks, ph = s.phase * Mth.TWO_PI;
        float moving = smooth(Mth.clamp((s.walkAnimationSpeed - 0.04F) / 0.25F, 0.0F, 1.0F));
        float w = Mth.clamp(s.walkAnimationSpeed * 1.3F, 0.0F, 1.0F);
        float stride = s.walkAnimationPos * 0.6662F;
        float c = Mth.cos(stride);
        float breath = Mth.sin(t * 0.06F + ph);
        float restBodyX = fisher ? 0.14F : 0.0F; // the Fisherman's stoop, set in the geometry

        // ---- the pose of the arms, body and head for the task: x = swing forward (negative), z = out, f = forearm bend (negative = forward)
        float rax = breath * 0.015F, raz = (kid ? 0.05F : 0.08F) + breath * 0.01F, rfx = -0.12F, rfz = 0.0F;
        float lax = -breath * 0.015F, laz = -(kid ? 0.05F : 0.08F) - breath * 0.01F, lfx = -0.12F, lfz = 0.0F;
        float bx = 0.0F, by = 0.0F, bz = 0.0F, hx = 0.0F, hy = 0.0F, hz = 0.0F;
        float legStance = 0.0F, legTuck = 0.0F;
        float armBlend = task == FisherFolk.Task.IDLE ? moving : moving * 0.5F, rArmSwing = 1.0F, lArmSwing = 1.0F;
        float rodPitch = 0.4F; // the rod's own pitch in the world, up positive
        float netPitch = -0.55F; // the net pole's pitch in the world, down negative
        boolean sit = false;
        float swing = Mth.sin(s.swing * Mth.PI);

        switch (task) {
            case FISH -> {
                if (fisher) {
                    rax = -0.62F + breath * 0.015F;
                    rfx = -0.8F;
                    raz = 0.1F;
                    lax = 0.1F;
                    laz = -0.55F;
                    lfx = -0.2F;
                    lfz = 1.3F;
                    bx = -0.02F;
                    hx = 0.1F;
                    legStance = 0.08F;
                    rArmSwing = 0.25F;
                    lArmSwing = 0.0F;
                    // the cast and the bites: the arm flicks up and forward and back, the rod snaps up
                    rax -= 1.15F * swing;
                    rfx -= 0.25F * swing - 0.5F * Mth.sin(s.swing * Mth.TWO_PI);
                    bx += 0.1F * swing;
                    hx -= 0.2F * swing;
                    rodPitch = 0.4F + 1.0F * swing + Mth.sin(t * 0.07F + ph) * 0.025F;
                } else if (kid) {
                    rax = -0.5F;
                    lax = -0.95F + Mth.sin(t * 0.09F + ph) * 0.1F;
                    lfx = -0.25F;
                    hx = 0.3F;
                    netPitch = -0.95F + Mth.sin(t * 0.11F + ph) * 0.08F;
                    lArmSwing = 0.0F;
                    hx += swing * 0.2F;
                }
            }
            case MEND -> {
                rax = lax = -0.5F;
                rfx = lfx = -0.95F;
                raz = -0.1F;
                laz = 0.1F;
                rfx += Mth.sin(t * 0.27F + ph) * 0.07F;
                lfx += Mth.sin(t * 0.27F + ph + 2.2F) * 0.07F;
                rfz = Mth.sin(t * 0.13F + ph) * 0.05F;
                lfz = Mth.sin(t * 0.13F + ph + 1.5F) * 0.05F;
                bx = 0.1F;
                hx = 0.42F + Mth.sin(t * 0.03F + ph) * 0.04F;
                hy = Mth.sin(t * 0.04F + ph) * 0.18F; // looking from one hand to the other
                rArmSwing = lArmSwing = 0.0F;
                netPitch = -0.35F;
            }
            case TEND -> {
                float reach = Mth.sin(t * 0.11F + ph);
                rax = (kid ? -2.0F : -1.85F) + reach * 0.12F;
                lax = (kid ? -2.0F : -1.85F) + Mth.sin(t * 0.11F + ph + 2.5F) * 0.12F;
                rfx = -0.25F + reach * 0.1F;
                lfx = -0.25F + Mth.sin(t * 0.11F + ph + 2.5F) * 0.1F;
                raz = 0.12F;
                laz = -0.12F;
                bx = -0.04F;
                by = -0.3F; // up on the toes
                hx = -0.3F + Mth.sin(t * 0.04F + ph) * 0.03F;
                rArmSwing = lArmSwing = 0.0F;
                netPitch = -0.2F;
            }
            case DIG -> {
                float poke = Mth.sin(t * 0.22F + ph);
                bx = kid ? 0.95F : 1.15F;
                by = kid ? 0.6F : 1.2F;
                hx = -0.7F + Mth.sin(t * 0.05F + ph) * 0.04F;
                rax = -bx - 0.3F + poke * 0.14F;
                rfx = -0.25F + Mth.sin(t * 0.22F + ph + 1.0F) * 0.2F;
                lax = -bx + 0.2F;
                lfx = 0.0F;
                laz = -0.08F;
                legStance = 0.0F;
                legTuck = 0.2F;
                rArmSwing = lArmSwing = 0.0F;
                netPitch = -0.3F;
            }
            case SIT -> {
                sit = true;
                rax = lax = -0.55F;
                rfx = lfx = -0.6F;
                raz = 0.05F;
                laz = -0.05F;
                bx = 0.08F + breath * 0.01F;
                hx = fisher ? 0.14F : 0.0F;
                rArmSwing = lArmSwing = 0.0F;
                netPitch = -0.3F;
            }
            default -> { // IDLE
                if (fisher) { // strokes his beard now and then
                    float win = (float) Math.pow(Math.max(0.0F, Mth.sin(t * 0.013F + ph * 3.0F)), 6.0);
                    rax = Mth.lerp(win, rax, -1.0F);
                    rfx = Mth.lerp(win, rfx, -1.9F);
                    raz = Mth.lerp(win, raz, 0.0F);
                    hx += win * (0.1F + Mth.sin(t * 0.3F) * 0.03F);
                    rArmSwing = 1.0F - win;
                    hy -= win * 0.1F;
                    armBlend = moving * (1.0F - win);
                } else if (wife) { // her right hand through the basket handle; the left wipes on the apron
                    float win = (float) Math.pow(Math.max(0.0F, Mth.sin(t * 0.011F + ph * 4.0F)), 6.0);
                    raz = 0.1F;
                    rArmSwing = 0.2F;
                    lax = Mth.lerp(win, lax, -0.55F);
                    lfx = Mth.lerp(win, lfx, -1.3F);
                    laz = Mth.lerp(win, laz, 0.05F);
                    lfz = win * Mth.sin(t * 0.5F) * 0.12F;
                    armBlend = moving * (1.0F - win);
                } else { // the Child fidgets
                    by = Math.abs(Mth.sin(t * 0.11F + ph)) * 0.25F * (1.0F - moving);
                    lArmSwing = 0.4F;
                    hz = Mth.sin(t * 0.021F + ph * 2.0F) * 0.06F;
                }
            }
        }

        // ---- the walk: legs always, arms blended in
        float legR = c * 1.15F * w, legL = -c * 1.15F * w;
        float armR = -c * 0.9F * w * rArmSwing, armL = c * 0.9F * w * lArmSwing;
        float sway = Mth.sin(t * 0.021F + ph * 3.0F);
        float stand = sit ? 0.0F : 1.0F;
        r.rLeg.xRot = legR * stand - legTuck;
        r.lLeg.xRot = legL * stand + legTuck * 0.5F;
        r.rLeg.zRot = (legStance + 0.02F) * stand;
        r.lLeg.zRot = -(legStance + 0.02F) * stand;
        if (task == FisherFolk.Task.IDLE && moving < 0.5F) { // a weight shift on one leg
            if (sway > 0) r.lLeg.xRot -= 0.06F * sway;
            else r.rLeg.xRot -= 0.06F * -sway;
        }
        float walkLean = (fisher ? 0.04F : kid ? 0.0F : 0.02F) * moving;
        r.body.xRot += bx + walkLean;
        r.body.y += by + breath * 0.18F * (1.0F - moving) + Math.abs(c) * 0.5F * w * (kid ? 1.4F : 1.0F) * stand;
        r.body.x += sway * 0.2F * (1.0F - moving) * stand;
        r.body.zRot = bz + (kid ? Mth.sin(stride) * 0.05F * moving : 0.0F) + sway * 0.012F * (1.0F - moving);
        r.body.yRot = Mth.sin(stride) * 0.1F * moving;

        r.rArm.xRot = Mth.lerp(armBlend, rax, armR);
        r.lArm.xRot = Mth.lerp(armBlend, lax, armL);
        r.rArm.zRot = Mth.lerp(armBlend, raz, 0.06F);
        r.lArm.zRot = Mth.lerp(armBlend, laz, -0.06F);
        r.rFore.xRot = Mth.lerp(armBlend, rfx, -0.15F);
        r.lFore.xRot = Mth.lerp(armBlend, lfx, -0.15F);
        r.rFore.zRot = rfz;
        r.lFore.zRot = lfz;
        if (task == FisherFolk.Task.MEND) { // hands together in front of her
            r.rArm.yRot = 0.12F;
            r.lArm.yRot = -0.12F;
        }

        // ---- sitting: down on the edge, legs straight forward
        if (sit) {
            float drop = kid ? 3.5F : wife ? 10.5F : 10.0F;
            r.body.y += drop;
            r.rLeg.y += drop;
            r.lLeg.y += drop;
            r.rLeg.xRot = r.lLeg.xRot = -1.5F;
            r.rLeg.yRot = -0.08F;
            r.lLeg.yRot = 0.08F;
            r.rLeg.zRot = 0.0F;
            r.lLeg.zRot = 0.0F;
            if (kid) { // kicks its feet
                r.rLeg.xRot += Mth.sin(t * 0.13F + ph) * 0.16F;
                r.lLeg.xRot += Mth.sin(t * 0.13F + ph + Mth.PI) * 0.16F;
            } else if (fisher) {
                r.rLeg.xRot += Mth.sin(t * 0.04F + ph) * 0.04F;
            }
        }

        // ---- the head: turned to whoever it watches, a look about when nobody is near
        float look = Mth.clamp(s.yRot, -55.0F, 55.0F) * Mth.DEG_TO_RAD;
        float pitch = Mth.clamp(s.xRot, -30.0F, 30.0F) * Mth.DEG_TO_RAD;
        float idleW = Mth.clamp(1.0F - Math.abs(s.yRot) / 12.0F, 0.0F, 1.0F) * (task == FisherFolk.Task.IDLE || sit ? 1.0F : 0.4F);
        float scanRate = kid ? 0.06F : fisher ? 0.022F : 0.03F;
        float scan = (Mth.sin(t * scanRate + ph) + 0.4F * Mth.sin(t * scanRate * 0.43F + ph * 2.0F)) * (kid ? 0.55F : 0.4F) * idleW;
        r.head.yRot = look + scan + hy;
        r.head.xRot += pitch * (task == FisherFolk.Task.IDLE || sit ? 1.0F : 0.4F) + hx - (bx + walkLean) * (task == FisherFolk.Task.DIG ? 0.0F : 0.6F)
                + Mth.sin(t * 0.017F + ph) * 0.03F * idleW;
        r.head.zRot = hz;

        // ---- things that hang and stir
        float totalR = restBodyX + bx + walkLean + r.rArm.xRot + r.rFore.xRot;
        if (r.rod != null) {
            r.rod.visible = r.line.visible = fisher && task == FisherFolk.Task.FISH;
            r.rod.xRot = -rodPitch - totalR;
            r.line.xRot = rodPitch + Mth.sin(t * 0.05F + ph) * 0.03F + swing * 0.3F;
            r.line.zRot = Mth.sin(t * 0.07F + ph) * 0.03F;
        }
        if (r.net != null) {
            r.net.xRot = -netPitch - (restBodyX + bx + walkLean + r.lArm.xRot + r.lFore.xRot) + Mth.sin(t * 0.06F + ph) * 0.04F;
            r.net.zRot = -(r.lArm.zRot + r.lFore.zRot) * 0.5F;
        }
        if (r.hat != null && r.flap != null) {
            r.flap.xRot += Mth.sin(t * 0.05F + ph) * 0.03F + Mth.sin(stride) * 0.12F * moving + (task == FisherFolk.Task.DIG ? 0.25F : 0.0F);
            r.hat.zRot += Mth.sin(stride * 2.0F) * 0.02F * moving;
        }
        if (r.beard != null) {
            r.beard.xRot += Mth.sin(stride) * 0.05F * moving - bx * 0.5F;
            r.beard2.zRot += Mth.sin(t * 0.06F + ph) * 0.04F + Mth.cos(stride) * 0.05F * moving;
            r.beard3.zRot += Mth.sin(t * 0.06F + ph - 0.6F) * 0.06F;
        }
        if (r.skirt != null) {
            r.skirt.xRot = -bx * 0.8F + (sit ? -0.95F : 0.0F) + Mth.sin(t * 0.04F + ph) * 0.015F;
            r.hem.xRot = (sit ? -0.5F : 0.0F) + Mth.sin(stride) * 0.12F * moving + Mth.sin(t * 0.045F + ph * 2.0F) * 0.02F;
            r.hem.zRot = Mth.cos(stride) * 0.06F * moving;
            r.braid.xRot += Mth.sin(stride - 0.7F) * 0.2F * moving - bx * 0.9F + Mth.sin(t * 0.05F + ph) * 0.02F;
            r.braid2.xRot = Mth.sin(stride - 1.1F) * 0.12F * moving;
            r.braid3.xRot = Mth.sin(stride - 1.5F) * 0.15F * moving;
            r.braid.zRot = Mth.cos(stride) * 0.06F * moving;
            r.tail1.xRot += Mth.sin(stride * 2.0F) * 0.12F * moving + Mth.sin(t * 0.06F + ph) * 0.03F;
            r.tail2.xRot += Mth.sin(stride * 2.0F + 1.0F) * 0.12F * moving + Mth.sin(t * 0.06F + ph + 1.0F) * 0.03F;
            r.basket.xRot = -bx * 0.9F + (sit ? -0.3F : 0.0F);
            r.basket.zRot = Mth.cos(stride) * 0.05F * moving - 0.05F;
            r.fishA.zRot += Mth.sin(t * 0.07F + ph) * 0.03F;
            r.fishB.zRot += Mth.sin(t * 0.08F + ph + 1.0F) * 0.03F;
        }
    }
}
