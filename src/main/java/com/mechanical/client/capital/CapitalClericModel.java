package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.ClericKind;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The clergy (capital/CapitalCleric), one layer per kind and gender (CapitalClericGeometry) playing the generated key frames
 * (CapitalClericPoses) of its activity, mixed over the three modes. On top: kneeling and cross-legged sitting (the long robe shortens and
 * folds on the ground), an open mouth while singing, the props of the activity, and the standing props (lectern, headstone, shrine, bell
 * frame: part "site"), which sink away when it walks off. Keep {@link #setupAnim} in step with posed() in scripts/gen_capital_clerics.py.
 */
public class CapitalClericModel extends EntityModel<CapitalClericModel.State> {
    public static ModelLayerLocation layer(ClericKind kind, int gender) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_cleric"), kind.id + (gender == 0 ? "_m" : "_f"));
    }

    public static class State extends LivingEntityRenderState {
        public ClericKind kind = ClericKind.ARCHBISHOP;
        public int gender, skin, activity;
        /** Set at real furniture: the standing props are left out. */
        public boolean placed;
        /** A stable per-person phase in 0..1, so neighbours do not move in step. */
        public float phase;
        /** Smoothed weights of the three modes (rest, walking, work); they add up to 1. */
        public float w0 = 1.0F, w1, w2;
    }

    private final ClericKind kind;
    private final int gender;
    private final float legLen;
    private final ModelPart body, head, rightArm, rightFore, rightHand, leftArm, leftFore, leftHand, rightLeg, leftLeg, rightShin, leftShin, toolR, toolL, aux, site;
    // each null where the layer has none
    private final ModelPart robe, robeLow, pool, lap, cape, apronLow, beard, mouth, sally;
    private final ModelPart[][] acts = new ModelPart[4][3]; // tool_r, tool_l, aux, site: per activity

    private final float[] v = new float[CapitalClericPoses.FIELDS];
    private final float[] tmp = new float[CapitalClericPoses.FIELDS];

    public CapitalClericModel(ModelPart root, ClericKind kind, int gender) {
        super(root);
        this.kind = kind;
        this.gender = gender;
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
        toolR = rightHand.getChild("tool_r");
        toolL = leftHand.getChild("tool_l");
        aux = body.getChild("aux");
        site = root.getChild("site");
        robe = child(body, "robe");
        robeLow = child(robe, "robe_low");
        pool = child(root, "pool");
        lap = child(root, "lap");
        cape = child(body, "cape");
        apronLow = child(body, "apron_low");
        beard = child(head, "long_beard");
        mouth = child(head, "mouth");
        ModelPart[] parents = {toolR, toolL, aux, site};
        String[] names = {"tool_r_a", "tool_l_a", "aux_a", "site_a"};
        for (int p = 0; p < 4; p++)
            for (int a = 0; a < 3; a++) acts[p][a] = child(parents[p], names[p] + a);
        ModelPart bell = null;
        for (ModelPart s : acts[3]) if (bell == null) bell = child(s, "sally");
        sally = bell;
    }

    private static ModelPart child(ModelPart parent, String name) {
        return parent != null && parent.hasChild(name) ? parent.getChild(name) : null;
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

    private static float smooth(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks + s.phase * 97.0F, ph = s.phase * Mth.TWO_PI;
        // a choir keeps one time; everyone else their own
        float work = kind == ClericKind.CHORISTER || kind == ClericKind.CHOIRCHILD ? s.ageInTicks : t;
        float[] w = {s.w0, s.w1, s.w2};
        float sum = w[0] + w[1] + w[2];
        if (sum < 1.0E-4F) {
            w[0] = 1.0F;
            sum = 1.0F;
        }
        java.util.Arrays.fill(v, 0.0F);
        float[][][] modes = CapitalClericPoses.FRAMES[kind.ordinal() * 2 + gender][s.activity];
        for (int m = 0; m < 3; m++) {
            if (w[m] < 1.0E-3F) continue;
            sample(modes[m], m == 2 ? work : t, tmp);
            for (int i = 1; i < v.length; i++) v[i] += tmp[i] * w[m] / sum;
        }
        float walking = w[1] / sum;
        float walk = Mth.clamp(s.walkAnimationSpeed, 0.0F, 1.0F) * Mth.clamp(walking * 1.5F, 0.0F, 1.0F);
        float c = Mth.cos(s.walkAnimationPos * 0.6662F), sn = Mth.sin(s.walkAnimationPos * 0.6662F);
        float kneel = v[30], cross = v[31];

        rightArm.setRotation(v[1], v[2], v[3]);
        rightFore.setRotation(v[4], v[5], v[6]);
        leftArm.setRotation(v[7], v[8], v[9]);
        leftFore.setRotation(v[10], v[11], v[12]);
        // the wrist takes part of a plain forward turn; a standing staff keeps its line
        float wr = Math.abs(v[19]) + Math.abs(v[20]) < 0.01F ? v[18] * 0.4F : 0.0F;
        float wl = Math.abs(v[22]) + Math.abs(v[23]) < 0.01F ? v[21] * 0.4F : 0.0F;
        rightHand.setRotation(wr, 0.0F, 0.0F);
        leftHand.setRotation(wl, 0.0F, 0.0F);
        toolR.setRotation(v[18] - wr, v[19], v[20]);
        toolL.setRotation(v[21] - wl, v[22], v[23]);

        float bob = Math.abs(c) * 0.4F * walk;
        float low = 7.0F * kneel + (legLen - 2.0F) * cross;
        float sink = Math.max(0.0F, v[14]) + bob;
        body.xRot += v[13];
        body.y += v[14] + low + bob + Mth.sin(t * 0.06F + ph) * 0.12F;
        body.yRot += v[15];
        head.xRot += v[16] + Mth.sin(t * 0.07F + ph) * 0.015F;
        head.yRot += v[17];
        if (sally != null) {
            sally.y += v[24]; // the bell rope's grip rides with the hands
        } else {
            aux.y += v[24];
            aux.z += v[25];
        }
        aux.xRot += v[26];

        // legs: the workers' knee rule, blended into kneeling back and sitting cross-legged; robed legs take short steps
        float stride = robeLow != null ? 0.5F : 1.0F;
        float give = (float) Math.acos(Mth.clamp(1.0F - sink / legLen, 0.0F, 1.0F));
        float hipR = v[27] + c * walk * stride, hipL = v[28] - c * walk * stride;
        float up = 1.0F - kneel - cross;
        rightLeg.y += sink + low;
        leftLeg.y += sink + low;
        rightLeg.xRot = (hipR - give) * up - 0.95F * kneel - 1.5F * cross;
        leftLeg.xRot = (hipL - give) * up - 0.95F * kneel - 1.5F * cross;
        rightLeg.yRot = 0.7F * cross;
        leftLeg.yRot = -0.7F * cross;
        rightShin.xRot = (Math.max(0.0F, hipR) * 1.2F + 0.1F + 2.0F * give + Math.max(0.0F, sn) * 0.7F * walk * stride) * up + 2.5F * kneel + 0.1F * cross;
        leftShin.xRot = (Math.max(0.0F, hipL) * 1.2F + 0.1F + 2.0F * give + Math.max(0.0F, -sn) * 0.7F * walk * stride) * up + 2.5F * kneel + 0.1F * cross;
        rightShin.zRot = -2.2F * cross;
        leftShin.zRot = 2.2F * cross;

        float swing = -(hipR + hipL) * 0.2F;
        if (robe != null) {
            robe.xRot += -v[13] * 0.85F - 0.18F * kneel + swing;
            robe.zRot += (hipR - hipL) * 0.07F;
            if (robeLow != null) {
                float room = legLen - sink - low - 0.25F;
                robe.yScale = Mth.clamp(room / 5.5F, 0.2F, 1.0F);
                float hem = (room - 5.5F) / (legLen - 6.25F);
                robeLow.visible = hem >= 0.05F;
                robeLow.yScale = Mth.clamp(hem, 0.05F, 1.0F);
                robeLow.xRot += Math.abs(c) * 0.08F * walk;
            } else { // the paladin's tabard
                robe.yScale = Mth.clamp((legLen - sink - low) / 5.5F, 0.3F, 1.0F);
            }
        }
        if (pool != null) pool.visible = kneel > 0.5F;
        if (lap != null) lap.visible = cross > 0.5F;
        if (cape != null) {
            cape.xRot += -v[13] * 0.8F + 0.5F * cross + 0.2F * kneel + 0.15F * walk;
            cape.yScale = 1.0F - 0.35F * cross - 0.15F * kneel;
        }
        if (apronLow != null) apronLow.xRot += -v[13] * 0.7F + swing;
        if (beard != null) beard.xRot += -v[16] * 0.7F;
        if (mouth != null) mouth.visible = v[32] > 0.5F;
        if (kind == ClericKind.CHOIRCHILD) head.xScale = head.yScale = head.zScale = 1.22F;
        else if (kind == ClericKind.ACOLYTE) head.xScale = head.yScale = head.zScale = 1.12F;

        // the head follows whoever is near, hardly at work
        float look = 1.0F - 0.8F * w[2] / sum;
        head.yRot += Mth.clamp(s.yRot, -45.0F, 45.0F) * Mth.DEG_TO_RAD * look;
        head.xRot += Mth.clamp(s.xRot, -25.0F, 25.0F) * Mth.DEG_TO_RAD * look;

        for (ModelPart[] row : acts)
            for (int a = 0; a < row.length; a++) if (row[a] != null) row[a].visible = a == s.activity;
        float grown = smooth((1.0F - walking - 0.25F) / 0.5F); // the standing props rise when it settles and sink when it walks off
        site.visible = grown > 0.01F && !s.placed;
        site.yScale = Math.max(grown, 0.01F);
    }
}
