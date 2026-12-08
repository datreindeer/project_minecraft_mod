package com.mechanical.client.capital;

import com.mechanical.Mechanical;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Melee Guild (capital/CapitalFighter), one layer per kind and gender. Boxes, skins and key frames come from
 * scripts/gen_capital_melee.py (CapitalFighterGeometry, CapitalFighterPoses); this plays them as CapitalWorkerModel does, with a slot per
 * act. Sparring and drill loops run on the world's clock (State.clock), without a personal phase, so partners stay in step.
 */
public class CapitalFighterModel extends EntityModel<CapitalFighterModel.State> {
    private static final int WEAPON = 1, TOOL = 2, DUMMY = 4, LIFT = 8, BENCH = 16, WRAP = 32;
    private static final int LIFT_SLOT = 2 + 5; // MeleeKind.Act.LIFT

    public static ModelLayerLocation layer(int kind, int gender) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_fighter"), CapitalFighterPoses.KINDS[kind] + (gender == 0 ? "_m" : "_f"));
    }

    public static class State extends LivingEntityRenderState {
        public int kind, gender, skin, act;
        public boolean inStep, placed;
        public float phase, clock;
        /** Smoothed weights of break, walking and work; they add up to 1. */
        public float w0 = 1.0F, w1, w2;
    }

    private final int kind, gender;
    private final float legLen;
    private final ModelPart body, head, rightArm, rightFore, leftArm, leftFore, rightLeg, leftLeg, rightShin, leftShin, toolR, toolL, aux;
    // null where the kind has none
    private final ModelPart apronLow, cloak, site, siteDummy, siteLift, siteBench, auxLift, wrapping, weaponR, weaponL, ownR, ownL;
    private final float[] v = new float[CapitalFighterPoses.FIELDS];
    private final float[] tmp = new float[CapitalFighterPoses.FIELDS];

    public CapitalFighterModel(ModelPart root, int kind, int gender) {
        super(root);
        this.kind = kind;
        this.gender = gender;
        legLen = gender == 0 ? 11.0F : 10.5F;
        body = root.getChild("body");
        head = body.getChild("head");
        rightArm = body.getChild("right_arm");
        rightFore = rightArm.getChild("right_fore");
        leftArm = body.getChild("left_arm");
        leftFore = leftArm.getChild("left_fore");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        rightShin = rightLeg.getChild("right_shin");
        leftShin = leftLeg.getChild("left_shin");
        toolR = rightFore.getChild("right_hand").getChild("tool_r");
        toolL = leftFore.getChild("left_hand").getChild("tool_l");
        aux = body.getChild("aux");
        apronLow = child(body, "apron_low");
        cloak = child(body, "cloak");
        site = child(root, "site");
        siteDummy = child(site, "site_dummy");
        siteLift = child(site, "site_lift");
        siteBench = child(site, "site_own");
        auxLift = child(aux, "aux_lift");
        wrapping = child(leftFore, "wrapping");
        weaponR = child(toolR, "tool_r_w");
        weaponL = child(toolL, "tool_l_w");
        ownR = child(toolR, "tool_r_o");
        ownL = child(toolL, "tool_l_o");
    }

    private static ModelPart child(ModelPart parent, String name) {
        return parent != null && parent.hasChild(name) ? parent.getChild(name) : null;
    }

    private static void show(ModelPart part, boolean on) {
        if (part != null) part.visible = on;
    }

    /** The key frames of a loop at time t (ticks), smoothly between frames, into out. */
    private static void sample(float[][] frames, float t, float[] out) {
        float total = 0;
        for (float[] f : frames) total += f[0];
        t = ((t % total) + total) % total;
        for (int i = 0; i < frames.length; i++) {
            float[] f = frames[i];
            if (t < f[0] || i == frames.length - 1) {
                float[] n = frames[(i + 1) % frames.length];
                float s = Mth.clamp(t / f[0], 0.0F, 1.0F);
                s = s * s * (3.0F - 2.0F * s);
                for (int k = 1; k < out.length; k++) out[k] = f[k] + (n[k] - f[k]) * s;
                return;
            }
            t -= f[0];
        }
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks + s.phase * 97.0F, ph = s.phase * Mth.TWO_PI;
        float tempo = 0.92F + 0.16F * ((s.phase * 7.3F) % 1.0F);
        float[] w = {s.w0, s.w1, s.w2};
        float sum = w[0] + w[1] + w[2];
        if (sum < 1.0E-4F) {
            w[0] = 1.0F;
            sum = 1.0F;
        }
        float[][][] slots = CapitalFighterPoses.FRAMES[gender][kind];
        int actSlot = slots[2 + s.act] != null ? 2 + s.act : 2;
        java.util.Arrays.fill(v, 0.0F);
        int lead = 0;
        for (int m = 0; m < 3; m++) {
            if (w[m] > w[lead]) lead = m;
            if (w[m] < 1.0E-3F) continue;
            sample(slots[m == 2 ? actSlot : m], m != 2 ? t : s.inStep ? s.clock : t * tempo, tmp);
            float k = w[m] / sum;
            for (int i = 1; i < v.length; i++) v[i] += tmp[i] * k;
        }
        float walk = Mth.clamp(s.walkAnimationSpeed, 0.0F, 1.0F) * Mth.clamp(w[1] / sum * 1.5F, 0.0F, 1.0F);
        float c = Mth.cos(s.walkAnimationPos * 0.6662F), sn = Mth.sin(s.walkAnimationPos * 0.6662F);

        rightArm.setRotation(v[1], v[2], v[3]);
        rightFore.setRotation(v[4], v[5], v[6]);
        leftArm.setRotation(v[7], v[8], v[9]);
        leftFore.setRotation(v[10], v[11], v[12]);
        toolR.setRotation(v[18], v[19], v[20]);
        toolL.setRotation(v[21], v[22], v[23]);

        float bob = Math.abs(c) * 0.6F * walk;
        float sink = Math.max(0.0F, v[14]) + bob; // the hips drop and the knees give, so the feet stay on the ground
        float still = s.inStep ? w[2] / sum : 0.0F; // no private sway while a partner's blade is to be met
        body.xRot += v[13];
        body.y += v[14] + bob + Mth.sin(t * 0.07F + ph) * 0.15F * (1.0F - still);
        body.yRot += v[15];
        head.xRot += v[16] + v[14] * 0.25F + Mth.sin(t * 0.09F + ph) * 0.02F;
        head.yRot += v[17];
        aux.y += v[24];
        aux.z += v[25];
        aux.xRot += v[26];

        float a = (float) Math.acos(Mth.clamp(1.0F - sink / legLen, 0.0F, 1.0F));
        float hipR = v[27] + c * walk, hipL = v[28] - c * walk;
        rightLeg.y += sink;
        leftLeg.y += sink;
        rightLeg.xRot = hipR - a;
        leftLeg.xRot = hipL - a;
        rightShin.xRot = Math.max(0.0F, hipR) * 1.2F + 0.1F + 2.0F * a + Math.max(0.0F, sn) * 0.9F * walk;
        leftShin.xRot = Math.max(0.0F, hipL) * 1.2F + 0.1F + 2.0F * a + Math.max(0.0F, -sn) * 0.9F * walk;

        float swing = -(hipR + hipL) * 0.2F;
        if (apronLow != null) {
            apronLow.xRot += -v[13] * 0.7F + swing;
            apronLow.zRot += (hipR - hipL) * 0.1F;
        }
        if (cloak != null) cloak.xRot += walk * 0.25F + Math.max(0.0F, -v[13]) + Mth.sin(t * 0.06F + ph) * 0.02F;

        float look = s.inStep ? 1.0F - w[2] / sum : 1.0F - 0.75F * w[2] / sum;
        head.yRot += Mth.clamp(s.yRot, -45.0F, 45.0F) * Mth.DEG_TO_RAD * look;
        head.xRot += Mth.clamp(s.xRot, -25.0F, 25.0F) * Mth.DEG_TO_RAD * look;

        int slot = lead == 2 ? actSlot : lead;
        int bits = CapitalFighterPoses.SHOW[kind][slot];
        int props = (bits | CapitalFighterPoses.SHOW[kind][actSlot]) & (DUMMY | LIFT | BENCH); // they stand through the breaks too
        show(weaponR, (bits & WEAPON) != 0);
        show(weaponL, (bits & WEAPON) != 0);
        show(ownR, (bits & TOOL) != 0);
        show(ownL, (bits & TOOL) != 0);
        show(wrapping, (bits & WRAP) != 0);
        show(auxLift, slot == LIFT_SLOT);
        show(siteDummy, (props & DUMMY) != 0);
        show(siteLift, (props & LIFT) != 0);
        show(siteBench, (props & BENCH) != 0);
        // set by the build at real furniture: none of its own; and it leans in to the real bench, which stands a cell off, not half
        if (s.placed && (props & BENCH) != 0) root.z -= 8.0F * w[2] / sum;
        if (site != null) { // the props grow out of the ground when it settles and sink back when it walks off
            float g = Mth.clamp((1.0F - w[1] / sum - 0.25F) / 0.5F, 0.0F, 1.0F);
            site.visible = g > 0.01F && !s.placed;
            site.yScale = Math.max(g, 0.01F);
        }
    }
}
