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
 * joints were solved for the hands to close on the work). Gardeners and woodcutters show a different tool set per frame (task).
 */
public class CapitalWorkerModel extends EntityModel<CapitalWorkerModel.State> {
    public static ModelLayerLocation layer(int job, int gender) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_worker"), CapitalWorkerPoses.JOBS[job] + (gender == 0 ? "_m" : "_f"));
    }

    public static class State extends LivingEntityRenderState {
        public int job, gender, skin, mode;
        /** A stable per-worker phase in 0..1, so a street's workers do not move in step. */
        public float phase;
    }

    private final int job, gender;
    private final boolean yoke;
    private final ModelPart body, head, rightArm, rightFore, leftArm, leftFore, rightLeg, leftLeg, toolR, toolL, aux;
    private final ModelPart[][] tasks = new ModelPart[3][4]; // tool_r, tool_l, aux: per task (null where the job has none)
    private final float[] v = new float[CapitalWorkerPoses.FIELDS];

    public CapitalWorkerModel(ModelPart root, int job, int gender) {
        super(root);
        this.job = job;
        this.gender = gender;
        yoke = CapitalWorkerPoses.JOBS[job].equals("watercarrier");
        body = root.getChild("body");
        head = body.getChild("head");
        rightArm = body.getChild("right_arm");
        rightFore = rightArm.getChild("right_fore");
        leftArm = body.getChild("left_arm");
        leftFore = leftArm.getChild("left_fore");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        toolR = rightFore.getChild("tool_r");
        toolL = leftFore.getChild("tool_l");
        aux = body.getChild("aux");
        ModelPart[] parents = {toolR, toolL, aux};
        String[] names = {"tool_r_t", "tool_l_t", "aux_t"};
        for (int p = 0; p < 3; p++)
            for (int t = 0; t < 4; t++) tasks[p][t] = parents[p].hasChild(names[p] + t) ? parents[p].getChild(names[p] + t) : null;
    }

    /** The key frames of a loop at time t (ticks), smoothly between frames, into v. */
    private void sample(float[][] frames, float t) {
        float total = 0;
        for (float[] f : frames) total += f[0];
        t = ((t % total) + total) % total;
        for (int i = 0; i < frames.length; i++) {
            float[] f = frames[i];
            if (t < f[0] || i == frames.length - 1) {
                float[] n = frames[(i + 1) % frames.length];
                float s = Mth.clamp(t / f[0], 0.0F, 1.0F);
                s = s * s * (3.0F - 2.0F * s);
                for (int k = 1; k < v.length; k++) v[k] = f[k] + (n[k] - f[k]) * s;
                return;
            }
            t -= f[0];
        }
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks + s.phase * 97.0F, ph = s.phase * Mth.TWO_PI;
        int mode = s.mode == 2 ? 2 : s.mode == 1 ? 1 : 0;
        sample(CapitalWorkerPoses.FRAMES[gender][job][mode], t);
        rightArm.setRotation(v[1], v[2], v[3]);
        rightFore.setRotation(v[4], v[5], v[6]);
        leftArm.setRotation(v[7], v[8], v[9]);
        leftFore.setRotation(v[10], v[11], v[12]);
        toolR.setRotation(v[18], v[19], v[20]);
        toolL.setRotation(v[21], v[22], v[23]);
        body.xRot += v[13];
        body.y += v[14] + Mth.sin(t * 0.07F + ph) * 0.15F;
        body.yRot += v[15];
        head.xRot += v[16];
        head.yRot += v[17];
        aux.y += v[24];
        aux.z += v[25];
        aux.xRot += v[26];
        rightLeg.xRot = v[27];
        leftLeg.xRot = v[28];
        float walk = mode == 1 ? Mth.clamp(s.walkAnimationSpeed, 0.0F, 1.0F) : 0.0F;
        if (walk > 0) {
            float c = Mth.cos(s.walkAnimationPos * 0.6662F);
            rightLeg.xRot += c * walk;
            leftLeg.xRot -= c * walk;
            body.y += Math.abs(c) * 0.6F * walk;
            if (yoke) aux.zRot += c * 0.07F * walk;
        }
        // the head follows whoever is near, a little at work
        float look = mode == 2 ? 0.25F : 1.0F;
        head.yRot += Mth.clamp(s.yRot, -45.0F, 45.0F) * Mth.DEG_TO_RAD * look;
        head.xRot += Mth.clamp(s.xRot, -25.0F, 25.0F) * Mth.DEG_TO_RAD * look;
        int task = Math.round(v[29]);
        for (ModelPart[] row : tasks)
            for (int k = 0; k < 4; k++) if (row[k] != null) row[k].visible = k == task;
    }
}
