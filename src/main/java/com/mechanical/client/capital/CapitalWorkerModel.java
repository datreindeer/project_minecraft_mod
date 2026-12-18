package com.mechanical.client.capital;

import com.mechanical.Mechanical;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Capital's workers (capital/CapitalWorker), one layer per job and gender. Boxes and skins come from scripts/gen_capital_workers.py
 * (CapitalWorkerGeometry); the motion is the generated key frames (CapitalWorkerPoses), played in a loop per mode: 0 the break (rest,
 * wipe the brow, stretch, look about), 1 walking with the tools carried (a stride on top of one carry pose), 2 the work loop (the arms'
 * joints were solved for the hands to close on the work). The renderer hands in smoothed weights per mode (State.w0..w2) so a worker
 * eases from one pose into the next; the three loops are sampled and mixed. On top of the keys: knees that bend when the body sinks into
 * a blow and in the stride, wrists, a head that bobs with the blow, aprons and skirts that swing. Gardeners, woodcutters and stable hands
 * show a different tool set per frame (task). The worksite (part "site": anvil, bench, horse...) stands on the ground at the post and
 * sinks away when the worker walks off; the washing line (site_w) is shown at work only.
 */
public class CapitalWorkerModel extends EntityModel<CapitalWorkerModel.State> {
    public static ModelLayerLocation layer(int job, int gender) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_worker"), CapitalWorkerPoses.JOBS[job] + (gender == 0 ? "_m" : "_f"));
    }

    public static class State extends LivingEntityRenderState {
        public int job, gender, skin, mode;
        public boolean placed;
        /** A stable per-worker phase in 0..1, so a street's workers do not move in step. */
        public float phase;
        /** Smoothed weights of the three modes (break, walking, work); they add up to 1. */
        public float w0 = 1.0F, w1, w2;
        /** What it carries on its back (the town residents' loads). */
        public final net.minecraft.client.renderer.item.ItemStackRenderState carried = new net.minecraft.client.renderer.item.ItemStackRenderState();
        /** A town resident: its trade's tools only at work; off work what it has in its left hand (held), else nothing. */
        public boolean town;
        public final net.minecraft.client.renderer.item.ItemStackRenderState held = new net.minecraft.client.renderer.item.ItemStackRenderState();
    }

    private final int job, gender;
    private final boolean yoke, basket;
    private final float legLen;
    private final ModelPart body, head, rightArm, rightFore, rightHand, leftArm, leftFore, leftHand, rightLeg, leftLeg, rightShin, leftShin, toolR, toolL, aux;
    private final ModelPart apronLow, skirt, site, siteWork; // null where the job has none
    private final ModelPart[][] tasks = new ModelPart[4][4]; // tool_r, tool_l, aux, site: per task (null where the job has none)
    final float[] v = new float[CapitalWorkerPoses.FIELDS]; // the mixed key frame of the last setupAnim
    private final float[][][][][] frames;
    private final float[] tmp = new float[CapitalWorkerPoses.FIELDS];

    public CapitalWorkerModel(ModelPart root, int job, int gender) {
        this(root, job, gender, CapitalWorkerPoses.FRAMES, CapitalWorkerPoses.JOBS[job]);
    }

    /** For other people built the same way (CapitalPlacesModel): their key frames and what the job is called. */
    CapitalWorkerModel(ModelPart root, int job, int gender, float[][][][][] frames, String name) {
        super(root);
        this.frames = frames;
        this.job = job;
        this.gender = gender;
        legLen = gender == 0 ? 11.0F : 10.5F;
        yoke = name.equals("watercarrier");
        basket = name.equals("seller");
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
        apronLow = body.hasChild("apron_low") ? body.getChild("apron_low") : null;
        skirt = body.hasChild("skirt") ? body.getChild("skirt") : null;
        site = root.hasChild("site") ? root.getChild("site") : null;
        siteWork = site != null && site.hasChild("site_w") ? site.getChild("site_w") : null;
        ModelPart[] parents = {toolR, toolL, aux, site};
        String[] names = {"tool_r_t", "tool_l_t", "aux_t", "site_t"};
        for (int p = 0; p < 4; p++)
            for (int t = 0; t < 4; t++)
                tasks[p][t] = parents[p] != null && parents[p].hasChild(names[p] + t) ? parents[p].getChild(names[p] + t) : null;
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

    /** Moves the pose to the body (its pivot at the neck, as it leans and turns): where a load on the back is drawn from. */
    public void toBody(com.mojang.blaze3d.vertex.PoseStack pose) {
        root().translateAndRotate(pose);
        body.translateAndRotate(pose);
    }

    /** Moves the pose to where vanilla's ItemInHandLayer takes an arm's pivot to be (as TownWatchModel.translateToHand: same body). */
    public void toHand(com.mojang.blaze3d.vertex.PoseStack pose, boolean right) {
        root().translateAndRotate(pose);
        body.translateAndRotate(pose);
        (right ? rightArm : leftArm).translateAndRotate(pose);
        (right ? rightFore : leftFore).translateAndRotate(pose);
        (right ? rightHand : leftHand).translateAndRotate(pose);
        pose.translate((right ? 1.0F : -1.0F) / 16.0F, -8.0F / 16.0F, 0.0F);
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks + s.phase * 97.0F, ph = s.phase * Mth.TWO_PI;
        float tempo = 0.92F + 0.16F * ((s.phase * 7.3F) % 1.0F); // a street's workers do not keep one rhythm
        float[] w = {s.w0, s.w1, s.w2};
        float sum = w[0] + w[1] + w[2];
        if (sum < 1.0E-4F) {
            w[0] = 1.0F;
            sum = 1.0F;
        }
        java.util.Arrays.fill(v, 0.0F);
        int lead = 0;
        float task = 0;
        for (int m = 0; m < 3; m++) {
            if (w[m] > w[lead]) lead = m;
            if (w[m] < 1.0E-3F) continue;
            sample(frames[gender][job][m], m == 2 ? t * tempo : t, tmp);
            float k = w[m] / sum;
            for (int i = 1; i < v.length; i++) v[i] += tmp[i] * k;
            if (m == lead || task == 0) task = tmp[29];
        }
        if (w[lead] > 0.5F) { // the dominant mode's tool set, not an average of the sets
            sample(frames[gender][job][lead], lead == 2 ? t * tempo : t, tmp);
            task = tmp[29];
        }
        float walk = Mth.clamp(s.walkAnimationSpeed, 0.0F, 1.0F) * Mth.clamp(w[1] / sum * 1.5F, 0.0F, 1.0F);
        float c = Mth.cos(s.walkAnimationPos * 0.6662F), sn = Mth.sin(s.walkAnimationPos * 0.6662F);

        rightArm.setRotation(v[1], v[2], v[3]);
        rightFore.setRotation(v[4], v[5], v[6]);
        leftArm.setRotation(v[7], v[8], v[9]);
        leftFore.setRotation(v[10], v[11], v[12]);
        // the wrist takes part of the tool's angle; the tool keeps the angle the arm was solved for
        float wr = Mth.clamp(v[18] * 0.4F, -0.5F, 0.5F), wl = Mth.clamp(v[21] * 0.4F, -0.5F, 0.5F);
        rightHand.setRotation(wr, 0.0F, 0.0F);
        leftHand.setRotation(wl, 0.0F, 0.0F);
        toolR.setRotation(v[18] - wr, v[19], v[20]);
        toolL.setRotation(v[21] - wl, v[22], v[23]);

        float bob = Math.abs(c) * 0.6F * walk;
        float sink = Math.max(0.0F, v[14]) + bob; // how far the hips drop: the knees give so the feet stay on the ground
        body.xRot += v[13];
        body.y += v[14] + bob + Mth.sin(t * 0.07F + ph) * 0.15F;
        body.yRot += v[15] + Mth.sin(t * 0.05F + ph) * 0.02F * w[0] / sum; // a blow turns the torso into it
        head.xRot += v[16] + v[14] * 0.25F + Mth.sin(t * 0.09F + ph) * 0.02F; // and the head nods with it
        head.yRot += v[17];
        aux.y += v[24];
        aux.z += v[25];
        aux.xRot += v[26];
        if (yoke) aux.zRot += c * 0.07F * walk;

        float a = (float) Math.acos(Mth.clamp(1.0F - sink / legLen, 0.0F, 1.0F));
        float hipR = v[27] + c * walk, hipL = v[28] - c * walk;
        rightLeg.y += sink;
        leftLeg.y += sink;
        rightLeg.xRot = hipR - a;
        leftLeg.xRot = hipL - a;
        rightShin.xRot = Math.max(0.0F, hipR) * 1.2F + 0.1F + 2.0F * a + Math.max(0.0F, sn) * 0.9F * walk;
        leftShin.xRot = Math.max(0.0F, hipL) * 1.2F + 0.1F + 2.0F * a + Math.max(0.0F, -sn) * 0.9F * walk;

        // cloth hangs: a lean does not tip it, the stride swings it
        float swing = -(hipR + hipL) * 0.2F;
        if (apronLow != null) {
            apronLow.xRot += -v[13] * 0.7F + swing + Mth.sin(t * 0.11F + ph) * 0.03F;
            apronLow.zRot += (hipR - hipL) * 0.1F;
        }
        if (skirt != null) {
            skirt.xRot += -v[13] * 0.6F + swing * 1.2F + Mth.sin(t * 0.09F + ph) * 0.02F;
            skirt.zRot += (hipR - hipL) * 0.14F;
        }

        // the head follows whoever is near, a little at work
        float look = 1.0F - 0.75F * w[2] / sum;
        head.yRot += Mth.clamp(s.yRot, -45.0F, 45.0F) * Mth.DEG_TO_RAD * look;
        head.xRot += Mth.clamp(s.xRot, -25.0F, 25.0F) * Mth.DEG_TO_RAD * look;

        int tk = Math.round(task);
        for (ModelPart[] row : tasks)
            for (int k = 0; k < 4; k++) if (row[k] != null) row[k].visible = k == tk;
        boolean asleep = s.hasPose(net.minecraft.world.entity.Pose.SLEEPING); // a town resident in its bed: lies still, nothing in hand
        boolean tools = !s.town || w[2] / sum >= 0.5F;
        toolR.visible = toolL.visible = aux.visible = !asleep && tools;
        if (basket && s.town) toolL.visible = false; // a town's stall keeper has his goods on the counter: the basket on his arm only cut through it
        if (!tools) { // empty hands on the way: the arms swing loose in the stride instead of closing on tools that are not there
            float k = w[1] / sum, hold = s.held.isEmpty() ? 0.0F : 1.0F; // a thing in the left hand is carried before the body
            rightArm.setRotation(Mth.lerp(k, rightArm.xRot, -c * 0.6F * walk), Mth.lerp(k, rightArm.yRot, 0.0F), Mth.lerp(k, rightArm.zRot, 0.06F));
            rightFore.setRotation(Mth.lerp(k, rightFore.xRot, -0.15F), Mth.lerp(k, rightFore.yRot, 0.0F), Mth.lerp(k, rightFore.zRot, 0.0F));
            leftArm.setRotation(Mth.lerp(k, leftArm.xRot, (1.0F - hold) * c * 0.6F * walk - 0.15F * hold), Mth.lerp(k, leftArm.yRot, 0.0F), Mth.lerp(k, leftArm.zRot, -0.06F));
            leftFore.setRotation(Mth.lerp(k, leftFore.xRot, -0.15F - 0.75F * hold), Mth.lerp(k, leftFore.yRot, 0.0F), Mth.lerp(k, leftFore.zRot, 0.0F));
        }
        if (asleep) {
            allParts().forEach(ModelPart::resetPose);
            if (site != null) site.visible = false;
            return;
        }
        if (site != null) { // the worksite grows out of the ground when the worker settles and sinks back when it walks off
            float g = smooth((1.0F - w[1] / sum - 0.25F) / 0.5F);
            site.visible = g > 0.01F && !s.placed; // set at real furniture: none of its own
            site.yScale = Math.max(g, 0.01F);
            if (siteWork != null) {
                float l = smooth((w[2] / sum - 0.4F) / 0.5F);
                siteWork.visible = l > 0.01F;
                siteWork.yScale = Math.max(l, 0.01F);
            }
        }
    }
}
