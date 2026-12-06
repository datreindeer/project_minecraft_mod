package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalCommoner;
import com.mechanical.capital.CapitalCommonerLook;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Capital's common folk (capital/CapitalCommoner): one layer holding four body sets (man, woman, boy, girl; boxes and skins from
 * scripts/gen_capital_commoners.py), of which the entity's group is shown. The motion is here: idle poses chosen per variant (arms
 * crossed, hands behind the back, on the hips, clasped, a scratch of the head...) with a breath, a weight shift and a looking about;
 * a gait per variant (brisk, slouched, slow, bouncy) with a per-person phase; chatting (nods and gestures, taking turns), sitting
 * down, spinning and running about for the children; elders stoop.
 */
public class CapitalCommonerModel extends EntityModel<CapitalCommonerModel.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_commoner"), "main");
    private static final String[] PREFIX = {"m_", "w_", "b_", "g_"};

    public static class State extends LivingEntityRenderState {
        public int variant;
        public int act;
        /** A stable per-person phase in 0..1 (from the entity id). */
        public float phase;
        public boolean elder;
    }

    /** The parts of one body set. Optional ones are null for the sets without them. */
    private record Set(ModelPart body, ModelPart head, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg, ModelPart tail, ModelPart skirt,
            ModelPart hem, ModelPart braid, ModelPart hairBack, ModelPart rightPig, ModelPart leftPig) {}

    private final ModelPart[] roots = new ModelPart[4 * 3]; // per group: body, right leg, left leg (the set's three root parts)
    private final Set[] sets = new Set[4];

    public CapitalCommonerModel(ModelPart root) {
        super(root);
        for (int g = 0; g < 4; g++) {
            String p = PREFIX[g];
            ModelPart body = root.getChild(p + "body");
            ModelPart head = body.getChild(p + "head");
            roots[g * 3] = body;
            roots[g * 3 + 1] = root.getChild(p + "right_leg");
            roots[g * 3 + 2] = root.getChild(p + "left_leg");
            boolean skirt = body.hasChild(p + "skirt");
            sets[g] = new Set(body, head, body.getChild(p + "right_arm"), body.getChild(p + "left_arm"), roots[g * 3 + 1], roots[g * 3 + 2],
                    skirt ? null : body.getChild(p + "tail"), skirt ? body.getChild(p + "skirt") : null, skirt ? body.getChild(p + "skirt").getChild(p + "hem") : null,
                    body.getChild(p + "braid"), body.getChild(p + "hair_back"), head.getChild(p + "right_pig"), head.getChild(p + "left_pig"));
        }
    }

    private static float smooth(float x) {
        return x * x * (3.0F - 2.0F * x);
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        int v = Math.max(0, s.variant), g = CapitalCommoner.group(v);
        for (int i = 0; i < 4; i++)
            for (int k = 0; k < 3; k++) roots[i * 3 + k].visible = i == g;
        Set m = sets[g];
        boolean kid = g >= 2, elder = s.elder;
        int gait = elder ? 2 : CapitalCommoner.gait(v);
        float t = s.ageInTicks, ph = s.phase * Mth.TWO_PI;
        float[] pose = (kid ? CapitalCommonerLook.CHILD_POSE : CapitalCommonerLook.ADULT_POSE)[CapitalCommoner.pose(v) % CapitalCommonerLook.POSES];
        int idle = CapitalCommoner.pose(v) % CapitalCommonerLook.POSES;
        boolean scratch = idle == 4;

        // gait per variant: stride frequency, leg and arm swing, bob, forward lean
        float freq, legAmp, armAmp, bob, lean;
        switch (gait) {
            case 0 -> { freq = 0.80F; legAmp = 1.1F; armAmp = 0.9F; bob = 0.55F; lean = 0.04F; }
            case 1 -> { freq = 0.62F; legAmp = 0.8F; armAmp = 0.3F; bob = 0.3F; lean = 0.2F; }
            case 2 -> { freq = 0.50F; legAmp = 0.65F; armAmp = 0.3F; bob = 0.2F; lean = 0.2F; }
            default -> { freq = 1.00F; legAmp = 1.2F; armAmp = 1.1F; bob = 1.3F; lean = 0.08F; }
        }
        if (s.act == CapitalCommoner.PLAY) { freq *= 1.25F; armAmp *= 1.3F; bob *= 1.2F; }
        float moving = smooth(Mth.clamp((s.walkAnimationSpeed - 0.04F) / 0.25F, 0.0F, 1.0F));
        float rest = 1.0F - moving;
        float stride = s.walkAnimationPos * freq * 1.1F + ph * 0.0F;
        float c = Mth.cos(stride);
        float w = Mth.clamp(s.walkAnimationSpeed * 1.4F, 0.0F, 1.0F);
        boolean sit = s.act == CapitalCommoner.SIT, spin = s.act == CapitalCommoner.SPIN, chat = s.act == CapitalCommoner.CHAT;
        float stoop = (elder ? 0.30F : 0.0F) + lean * moving + (gait == 1 ? 0.1F : 0.0F);

        // legs: the stride, a weight shift on one leg when standing
        float sway = Mth.sin(t * 0.021F + ph * 3.0F);
        m.rightLeg.xRot = c * legAmp * w * moving;
        m.leftLeg.xRot = -c * legAmp * w * moving;
        if (sway > 0) m.leftLeg.xRot -= 0.08F * sway * rest;
        else m.rightLeg.xRot -= 0.08F * -sway * rest;
        m.rightLeg.zRot = 0.02F * rest;
        m.leftLeg.zRot = -0.02F * rest;

        // the body: a breath, the bob of each step, a lean, a sway of the shoulders in the stride
        float dy = Mth.sin(t * 0.06F + ph) * 0.22F * rest + Math.abs(c) * bob * w * moving;
        float dx = sway * 0.25F * rest * (kid ? 0.5F : 1.0F);
        m.body.x += dx;
        m.body.y += dy;
        m.body.xRot = stoop;
        m.body.zRot = (gait == 3 ? Mth.sin(stride) * 0.06F : gait == 1 ? Mth.sin(stride) * 0.04F : 0.0F) * moving + sway * 0.012F * rest;
        m.body.yRot = Mth.sin(stride) * 0.1F * moving * (kid ? 1.4F : 1.0F);

        // arms: the idle pose, blended into the swing of the walk
        float rx = pose[0], ry = pose[1], rz = pose[2], lx = pose[3], ly = pose[4], lz = pose[5];
        if (scratch) { // arm up for a moment now and then, the hand moving; otherwise hanging
            float win = (float) Math.pow(Math.max(0.0F, Mth.sin(t * 0.017F + ph * 5.0F)), 4.0);
            float sx = Mth.lerp(win, 0.03F, pose[0]) + Mth.sin(t * 0.8F) * 0.12F * win;
            rx = sx;
            ry = Mth.lerp(win, 0.0F, pose[1]);
            rz = Mth.lerp(win, 0.07F, pose[2]);
        }
        float breath = Mth.sin(t * 0.05F + ph) * 0.02F * rest;
        float swingR = -c * armAmp * w, swingL = c * armAmp * w;
        m.rightArm.xRot = Mth.lerp(moving, rx + breath, swingR);
        m.leftArm.xRot = Mth.lerp(moving, lx - breath, swingL);
        m.rightArm.yRot = Mth.lerp(moving, ry, 0.0F);
        m.leftArm.yRot = Mth.lerp(moving, ly, 0.0F);
        m.rightArm.zRot = Mth.lerp(moving, rz, 0.06F + 0.1F * Mth.abs(c) * w);
        m.leftArm.zRot = Mth.lerp(moving, lz, -0.06F - 0.1F * Mth.abs(c) * w);
        if (gait == 1) { // shoulders drooping and arms hanging forward
            m.rightArm.xRot += 0.15F * moving;
            m.leftArm.xRot += 0.15F * moving;
        }

        // the head: turned to whoever it watches, looking about when nobody is near, a nod
        float look = Mth.clamp(s.yRot, -55.0F, 55.0F) * Mth.DEG_TO_RAD;
        float pitch = Mth.clamp(s.xRot, -30.0F, 30.0F) * Mth.DEG_TO_RAD;
        float idleW = Mth.clamp(1.0F - Math.abs(s.yRot) / 12.0F, 0.0F, 1.0F) * (sit || spin ? 0.3F : 1.0F);
        float scanRate = kid ? 0.06F : elder ? 0.025F : 0.03F;
        float scan = (Mth.sin(t * scanRate + ph) + 0.4F * Mth.sin(t * scanRate * 0.43F + ph * 2.0F)) * (kid ? 0.55F : 0.42F) * idleW;
        m.head.yRot = look + scan;
        m.head.xRot = pitch + Mth.sin(t * 0.017F + ph) * 0.03F * idleW - stoop * 0.6F + (elder ? 0.12F : 0.0F);
        m.head.zRot = kid ? Mth.sin(t * 0.021F + ph * 2.0F) * 0.05F * idleW : 0.0F;

        if (chat) { // taking turns: the speaker gestures and nods a little, the listener nods now and then
            boolean speaking = Mth.sin(t * 0.045F + ph * 2.0F) > 0.0F;
            float nod = (float) Math.pow(Math.max(0.0F, Mth.sin(t * 0.11F + ph)), 6.0);
            if (speaking) {
                float sp = Mth.sin(t * 0.28F);
                m.rightArm.xRot = -0.7F + sp * 0.28F;
                m.rightArm.zRot = 0.2F;
                m.rightArm.yRot = -0.2F;
                m.head.xRot += 0.05F + Mth.sin(t * 0.35F) * 0.05F;
                m.head.yRot += Mth.sin(t * 0.13F) * 0.1F;
            } else {
                m.head.xRot += nod * 0.18F;
            }
            m.leftArm.xRot += 0.0F;
        }
        if (spin) {
            m.rightArm.xRot = 0.0F;
            m.leftArm.xRot = 0.0F;
            m.rightArm.zRot = 1.45F;
            m.leftArm.zRot = -1.45F;
            m.rightArm.yRot = m.leftArm.yRot = 0.0F;
            m.head.zRot = 0.18F;
            m.head.xRot = -0.2F;
            m.body.zRot = 0.0F;
        }
        if (sit) { // on the ground, legs out in front, hands on the knees
            float drop = kid ? 4.5F : 10.0F;
            m.body.y += drop;
            m.rightLeg.y += drop;
            m.leftLeg.y += drop;
            m.rightLeg.xRot = m.leftLeg.xRot = -1.45F;
            m.rightLeg.yRot = -0.12F;
            m.leftLeg.yRot = 0.12F;
            m.rightArm.xRot = -0.85F + breath;
            m.leftArm.xRot = -0.85F - breath;
            m.rightArm.zRot = 0.12F;
            m.leftArm.zRot = -0.12F;
            m.rightArm.yRot = m.leftArm.yRot = 0.0F;
            m.body.xRot = stoop * 0.5F + 0.06F;
        }

        // cloth and hair stir with the stride
        if (m.skirt != null) {
            m.skirt.xRot = (sit ? -0.9F : 0.0F) + Mth.sin(t * 0.04F + ph) * 0.015F;
            m.hem.xRot = (sit ? -0.5F : 0.0F) + Mth.sin(stride) * 0.12F * moving + Mth.sin(t * 0.045F + ph * 2.0F) * 0.02F;
            m.hem.zRot = Mth.cos(stride) * 0.06F * moving;
        }
        if (m.tail != null) m.tail.xRot = Mth.sin(stride) * 0.08F * moving + (sit ? -0.8F : 0.0F);
        m.braid.xRot = Mth.sin(stride - 0.7F) * 0.2F * moving + 0.04F + Mth.sin(t * 0.05F + ph) * 0.02F;
        m.braid.zRot = Mth.cos(stride) * 0.08F * moving;
        m.hairBack.xRot = 0.06F + moving * (0.12F + Mth.sin(stride - 0.5F) * 0.08F);
        m.rightPig.zRot = 0.12F + Mth.sin(stride * 2.0F) * 0.18F * moving + Mth.sin(t * 0.05F + ph) * 0.03F;
        m.leftPig.zRot = -0.12F - Mth.sin(stride * 2.0F + 0.8F) * 0.18F * moving - Mth.sin(t * 0.05F + ph) * 0.03F;
        if (spin) {
            m.rightPig.zRot += 0.5F;
            m.leftPig.zRot -= 0.5F;
            m.braid.xRot += 0.4F;
        }
    }
}
