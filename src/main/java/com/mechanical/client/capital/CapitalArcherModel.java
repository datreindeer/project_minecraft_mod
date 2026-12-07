package com.mechanical.client.capital;

import com.mechanical.Mechanical;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import static com.mechanical.client.capital.CapitalArcherPoses.*;

/**
 * The Archery Guild (capital/CapitalArcher), one layer per kind and gender; boxes and key frames from scripts/gen_capital_archers.py,
 * whose preview does the same maths as this. On top of the workers' scheme: a stance that turns hips and shoulders together (an archer
 * stands side on), a bow whose limbs bend and whose string runs from the limb tips to the draw hand, a crossbow carried on the body with
 * its string hauled to the nut, arrows shown on the string or in the hand, and the falcon's wings and head. The straw target does not move.
 */
public class CapitalArcherModel extends EntityModel<CapitalArcherModel.State> {
    private static final float REST_BEND = 0.17F, DRAW_BEND = 0.15F, BRACE = 3.0F, FULL_PULL = 12.0F, STRING_LEN = 12.0F;
    private static final float XBOW_TIP_X = 6.0F, XBOW_TIP_Z = -7.0F, XBOW_LATCH_Z = 0.0F;

    public static ModelLayerLocation layer(int kind, int gender) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_archer"), KINDS[kind] + (gender == 0 ? "_m" : "_f"));
    }

    public static class State extends LivingEntityRenderState {
        public int kind, gender, skin, mode;
        /** A stable per-archer phase in 0..1, so the line does not loose as one. */
        public float phase;
        /** Smoothed weights of the three modes (break, walking, work). */
        public float w0 = 1.0F, w1, w2;
    }

    private final int kind, gender;
    private final float legLen, bowSeg;
    // all null on the straw target
    private final ModelPart body, head, rightArm, rightFore, rightHand, leftArm, leftFore, leftHand, rightLeg, leftLeg, rightShin, leftShin, toolR, toolL;
    // null where the kind has none
    private final ModelPart apronLow, tails, cloak, site, bow, limbUp, limbLo, tipUp, tipLo, xbow, stringA, stringB, onString, handArrow, falconHead, wingR, wingL;
    private final float[] v = new float[FIELDS], tmp = new float[FIELDS];

    private static ModelPart child(ModelPart p, String name) {
        return p != null && p.hasChild(name) ? p.getChild(name) : null;
    }

    public CapitalArcherModel(ModelPart root, int kind, int gender) {
        super(root);
        this.kind = kind;
        this.gender = gender;
        legLen = gender == 0 ? 11.0F : 10.5F;
        bowSeg = KINDS[kind].equals("guildmaster") ? 6.5F : KINDS[kind].equals("recruit") ? 5.0F : 6.0F;
        body = child(root, "body");
        head = child(body, "head");
        rightArm = child(body, "right_arm");
        rightFore = child(rightArm, "right_fore");
        rightHand = child(rightFore, "right_hand");
        leftArm = child(body, "left_arm");
        leftFore = child(leftArm, "left_fore");
        leftHand = child(leftFore, "left_hand");
        rightLeg = child(root, "right_leg");
        leftLeg = child(root, "left_leg");
        rightShin = child(rightLeg, "right_shin");
        leftShin = child(leftLeg, "left_shin");
        toolR = child(rightHand, "tool_r");
        toolL = child(leftHand, "tool_l");
        apronLow = child(body, "apron_low");
        tails = child(body, "tails");
        cloak = child(body, "cloak");
        site = child(root, "site");
        bow = child(toolL, "bow");
        limbUp = child(bow, "limb_up");
        limbLo = child(bow, "limb_lo");
        tipUp = child(limbUp, "tip_up");
        tipLo = child(limbLo, "tip_lo");
        xbow = child(body, "xbow");
        ModelPart weapon = bow != null ? bow : xbow;
        stringA = child(weapon, "string_a");
        stringB = child(weapon, "string_b");
        onString = child(weapon, "on_string");
        handArrow = child(toolR, "harrow");
        ModelPart falcon = child(toolL, "falcon");
        falconHead = child(falcon, "falcon_head");
        wingR = child(falcon, "wing_r");
        wingL = child(falcon, "wing_l");
    }

    /** The key frames of a loop at time t (ticks), smoothly between frames, into out; which arrow shows does not blend. */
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
                out[ARROW] = f[ARROW];
                return;
            }
            t -= f[0];
        }
    }

    private static Quaternionf rot(ModelPart p) {
        return new Quaternionf().rotationZYX(p.zRot, p.yRot, p.xRot);
    }

    /** Where the last part of a chain (each a child of the one before, the first of the body) has its pivot, in body space; q gets its rotation. */
    private static Vector3f chain(Quaternionf q, ModelPart... parts) {
        Vector3f at = new Vector3f();
        q.identity();
        for (ModelPart p : parts) {
            at.add(q.transform(new Vector3f(p.x, p.y, p.z)));
            q.mul(rot(p));
        }
        return at;
    }

    private static void string(ModelPart s, Vector3f tip, Vector3f nock) {
        Vector3f d = new Vector3f(nock).sub(tip);
        float len = Math.max(d.length(), 0.01F);
        d.div(len);
        s.setPos(tip.x, tip.y, tip.z);
        s.setRotation((float) Math.asin(Mth.clamp(d.z, -1.0F, 1.0F)), 0.0F, (float) Math.atan2(-d.x, d.y));
        s.yScale = len / STRING_LEN;
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        if (body == null) return; // the straw target
        float t = s.ageInTicks + s.phase * 197.0F, ph = s.phase * Mth.TWO_PI;
        float[] w = {s.w0, s.w1, s.w2};
        float sum = w[0] + w[1] + w[2];
        if (sum < 1.0E-4F) {
            w[0] = 1.0F;
            sum = 1.0F;
        }
        int lead = w[1] > w[0] ? 1 : 0;
        if (w[2] > w[lead]) lead = 2;
        java.util.Arrays.fill(v, 0.0F);
        float arrow = 0;
        for (int m = 0; m < 3; m++) {
            if (w[m] < 1.0E-3F) continue;
            sample(FRAMES[gender][kind][m], t, tmp);
            for (int i = 1; i < v.length; i++) v[i] += tmp[i] * w[m] / sum;
            if (m == lead) arrow = tmp[ARROW];
        }
        float walk = Mth.clamp(s.walkAnimationSpeed, 0.0F, 1.0F) * Mth.clamp(w[1] / sum * 1.5F, 0.0F, 1.0F);
        float c = Mth.cos(s.walkAnimationPos * 0.6662F), sn = Mth.sin(s.walkAnimationPos * 0.6662F);
        float turn = v[TURN];

        rightArm.setRotation(v[1], v[2], v[3]);
        rightFore.setRotation(v[4], v[5], v[6]);
        leftArm.setRotation(v[7], v[8], v[9]);
        leftFore.setRotation(v[10], v[11], v[12]);
        toolR.setRotation(v[18], v[19], v[20]);
        toolL.setRotation(v[21], v[22], v[23]);

        float bob = Math.abs(c) * 0.6F * walk;
        float sink = Math.max(0.0F, v[14]) + bob;
        body.xRot += v[13];
        body.y += v[14] + bob + Mth.sin(t * 0.07F + ph) * 0.15F;
        body.yRot += turn + v[15];
        head.xRot += v[16];
        head.yRot += v[17];

        // the legs stand under the turned hips, a little apart when side on
        float a = (float) Math.acos(Mth.clamp(1.0F - sink / legLen, 0.0F, 1.0F));
        float hipR = v[27] + c * walk, hipL = v[28] - c * walk;
        float cos = Mth.cos(turn), sin = Mth.sin(turn), apart = 0.06F * Mth.clamp(turn, 0.0F, 1.0F);
        for (ModelPart leg : new ModelPart[] {rightLeg, leftLeg}) {
            float px = leg.x, pz = leg.z;
            leg.x = px * cos + pz * sin;
            leg.z = -px * sin + pz * cos;
            leg.y += sink;
            leg.yRot = turn;
        }
        rightLeg.zRot = apart;
        leftLeg.zRot = -apart;
        rightLeg.xRot = hipR - a;
        leftLeg.xRot = hipL - a;
        rightShin.xRot = Math.max(0.0F, hipR) * 1.2F + 0.1F + 2.0F * a + Math.max(0.0F, sn) * 0.9F * walk;
        leftShin.xRot = Math.max(0.0F, hipL) * 1.2F + 0.1F + 2.0F * a + Math.max(0.0F, -sn) * 0.9F * walk;

        float swing = -(hipR + hipL) * 0.2F;
        if (apronLow != null) apronLow.xRot += -v[13] * 0.7F + swing;
        if (tails != null) tails.xRot += -v[13] * 0.6F + swing + Mth.sin(t * 0.09F + ph) * 0.02F;
        if (cloak != null) cloak.xRot += 0.1F + walk * 0.25F + Mth.sin(t * 0.06F + ph) * 0.03F;

        if (bow != null) {
            bow.yRot = v[BRY];
            Quaternionf q = new Quaternionf(), unused = new Quaternionf();
            Vector3f grip = chain(q, leftArm, leftFore, leftHand, toolL);
            q.mul(rot(bow));
            Vector3f pull = chain(unused, rightArm, rightFore, rightHand, toolR).sub(grip);
            q.conjugate().transform(pull); // the draw hand as the bow sees it
            float bend = REST_BEND + DRAW_BEND * Mth.clamp((-(-BRACE + (pull.x + BRACE) * v[GRAB]) - BRACE) / FULL_PULL, 0.0F, 1.0F);
            limbUp.zRot = tipUp.zRot = -bend;
            limbLo.zRot = tipLo.zRot = bend;
            float tx = -(bowSeg * Mth.sin(bend) + (bowSeg - 0.5F) * Mth.sin(2 * bend));
            float ty = 1.5F + bowSeg * Mth.cos(bend) + (bowSeg - 0.5F) * Mth.cos(2 * bend);
            Vector3f nock = new Vector3f(tx, 0.0F, 0.0F).lerp(pull, v[GRAB]);
            string(stringA, new Vector3f(tx, -ty, 0.0F), nock);
            string(stringB, new Vector3f(tx, ty, 0.0F), nock);
            if (onString != null) onString.setPos(nock.x, nock.y, nock.z);
        }
        if (xbow != null) {
            xbow.x += v[XX];
            xbow.y += v[XY];
            xbow.z += v[XZ];
            xbow.setRotation(v[XRX], v[XRY], v[XRZ]);
            float z = XBOW_TIP_Z + (XBOW_LATCH_Z - XBOW_TIP_Z) * v[LATCH];
            if (lead == 2 && v[LATCH] < 1.0F && v[13] > 0.3F) { // hauling: the string is where the hands are
                Vector3f pull = chain(new Quaternionf(), rightArm, rightFore, rightHand, toolR).sub(xbow.x, xbow.y, xbow.z);
                rot(xbow).conjugate().transform(pull);
                z = Mth.clamp(pull.z, XBOW_TIP_Z, XBOW_LATCH_Z);
            }
            Vector3f nock = new Vector3f(0.0F, -0.5F, z);
            string(stringA, new Vector3f(-XBOW_TIP_X, 0.25F, XBOW_TIP_Z), nock);
            string(stringB, new Vector3f(XBOW_TIP_X, 0.25F, XBOW_TIP_Z), nock);
            onString.setPos(0.0F, -1.0F, z);
        }
        if (onString != null) onString.visible = arrow > 1.5F;
        if (handArrow != null) handArrow.visible = arrow > 0.5F && arrow < 1.5F;
        if (falconHead != null) {
            falconHead.yRot += Mth.sin(Mth.floor(t / 23.0F) * 2.4F + ph) * 0.9F; // a bird's head moves in jumps
            wingR.zRot += 2.1F * v[FLAP] + Mth.sin(t * 1.3F) * 0.3F * v[FLAP];
            wingL.zRot -= 2.1F * v[FLAP] + Mth.sin(t * 1.3F) * 0.3F * v[FLAP];
        }

        // the head follows whoever is near, hardly at all at work
        float look = 1.0F - 0.85F * w[2] / sum;
        head.yRot += Mth.clamp(s.yRot, -45.0F, 45.0F) * Mth.DEG_TO_RAD * look;
        head.xRot += Mth.clamp(s.xRot, -25.0F, 25.0F) * Mth.DEG_TO_RAD * look;

        if (site != null) { // the bench grows out of the ground when they settle and sinks back when they walk off
            float g = Mth.clamp((1.0F - w[1] / sum - 0.25F) / 0.5F, 0.0F, 1.0F);
            site.visible = g > 0.01F;
            site.yScale = Math.max(g, 0.01F);
        }
    }
}
