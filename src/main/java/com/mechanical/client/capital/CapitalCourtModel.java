package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.CourtKind;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Capital's royal family and castle servants (capital/CapitalCourt), one layer per {@link CourtKind}. Boxes and skins are generated
 * by scripts/gen_capital_court.py (CapitalCourtGeometry), and so are the poses (CapitalCourtPoses); this class is the one animator for
 * every kind. Three poses per kind, blended by smoothed weights the renderer keeps: stand (mode 0), carry (mode 1, walking with the prop),
 * work (mode 2, a stationary task). Props are parts that show in the poses that use them. On top: per-pose idle and work oscillations,
 * the walk (legs, free arms, dip, hop), a breath and head scan, and swaying cloth (cape, robe, skirts, braids, coat tails, keys).
 * The python script draws its previews with the same formulas.
 */
public class CapitalCourtModel extends EntityModel<CapitalCourtModel.State> {
    public static ModelLayerLocation layer(CourtKind kind) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_court"), kind.id);
    }

    public static class State extends LivingEntityRenderState {
        public CourtKind kind = CourtKind.KING;
        /** Smoothed weight of the carry pose (mode 1) and the work pose (mode 2); the stand pose is what is left. */
        public float carry, work;
        /** The entity id: a stable per-person phase so neighbours do not animate in step. */
        public int phase;
    }

    private final CourtKind kind;
    private final ModelPart body, head, rightArm, leftArm, rightLeg, leftLeg;
    private final ModelPart[] parts, cloth;

    public CapitalCourtModel(ModelPart root, CourtKind kind) {
        super(root);
        this.kind = kind;
        int ki = kind.ordinal();
        body = root.getChild("body");
        head = find(root, "body/head");
        rightArm = find(root, "body/right_arm");
        leftArm = find(root, "body/left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        String[] names = CapitalCourtPoses.PARTS[ki];
        parts = new ModelPart[names.length];
        for (int i = 0; i < names.length; i++) parts[i] = find(root, names[i]);
        String[] cn = CapitalCourtPoses.CLOTH_PARTS[ki];
        cloth = new ModelPart[cn.length];
        for (int i = 0; i < cn.length; i++) cloth[i] = find(root, cn[i]);
    }

    private static ModelPart find(ModelPart root, String path) {
        ModelPart p = root;
        for (String n : path.split("/")) p = p.getChild(n);
        return p;
    }

    private static float smooth(float x) {
        return x * x * (3.0F - 2.0F * x);
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        int ki = kind.ordinal();
        float t = s.ageInTicks, ph = ((s.phase * 0.6180339F) % 1.0F) * Mth.TWO_PI;
        float stand = Math.max(0.0F, 1.0F - s.carry - s.work);
        float tot = Math.max(1.0E-6F, stand + s.carry + s.work);
        float w0 = stand / tot, w1 = s.carry / tot, w2 = s.work / tot;
        int dom = w0 >= w1 && w0 >= w2 ? 0 : w1 >= w2 ? 1 : 2;

        // the poses, blended: every animated part's rotation, props shown by the pose that is strongest
        float[][] poses = CapitalCourtPoses.POSE[ki];
        float[] p0 = poses[0], p1 = poses[1], p2 = poses[2];
        for (int i = 0; i < parts.length; i++) {
            int o = i * 4;
            ModelPart p = parts[i];
            p.xRot = p0[o + 1] * w0 + p1[o + 1] * w1 + p2[o + 1] * w2;
            p.yRot = p0[o + 2] * w0 + p1[o + 2] * w1 + p2[o + 2] * w2;
            p.zRot = p0[o + 3] * w0 + p1[o + 3] * w1 + p2[o + 3] * w2;
            p.visible = poses[dom][o] > 0.5F;
        }

        // idle and work oscillations of the weighted poses
        float dx = 0.0F, dy = 0.0F;
        float[][] osc = CapitalCourtPoses.OSC[ki];
        for (int k = 0; k < 3; k++) {
            float w = k == 0 ? w0 : k == 1 ? w1 : w2;
            float[] o = osc[k];
            if (w <= 0.001F || o.length < 3) continue;
            float a = t * o[0] + ph;
            float sn = Mth.sin(a), cs = Mth.cos(a);
            dy -= o[1] * Math.abs(sn) * w;
            dx += o[2] * Mth.sin(a * 0.5F) * w;
            for (int j = 3; j + 7 <= o.length; j += 7) {
                ModelPart mp = parts[(int) o[j]];
                mp.xRot += w * (o[j + 1] * sn + o[j + 4] * cs);
                mp.yRot += w * (o[j + 2] * sn + o[j + 5] * cs);
                mp.zRot += w * (o[j + 3] * sn + o[j + 6] * cs);
            }
        }

        // the walk: legs, free arms, a dip on each footfall, a hop for the children
        float[] wk = CapitalCourtPoses.WALK[ki];
        float moving = smooth(Mth.clamp((s.walkAnimationSpeed - 0.03F) / 0.2F, 0.0F, 1.0F));
        float stride = s.walkAnimationPos * 0.6662F * wk[1];
        float c = Mth.cos(stride);
        rightLeg.xRot += c * wk[0] * moving;
        leftLeg.xRot -= c * wk[0] * moving;
        float aR = w0 * wk[4] + w1 * wk[6] + w2 * wk[8];
        float aL = w0 * wk[5] + w1 * wk[7] + w2 * wk[9];
        rightArm.xRot += -c * aR * moving;
        leftArm.xRot += c * aL * moving;
        dy += Math.abs(c) * wk[2] * moving * 0.5F;
        dy -= wk[3] * Math.abs(Mth.sin(stride)) * moving * 0.5F;
        body.x += dx;
        body.y += dy;

        // the head: turned to whoever is watched (clamped), a slow scan when nobody is near
        float yaw = Mth.clamp(s.yRot, -50.0F, 50.0F) * Mth.DEG_TO_RAD;
        float pitch = Mth.clamp(s.xRot, -30.0F, 30.0F) * Mth.DEG_TO_RAD;
        float idle = Mth.clamp(1.0F - Math.abs(s.yRot) / 12.0F, 0.0F, 1.0F) * (1.0F - w2);
        float rate = moving > 0.5F ? 0.07F : 0.03F;
        float scan = (Mth.sin(t * rate + ph) + 0.4F * Mth.sin(t * rate * 0.43F + ph * 2.0F)) * 0.3F * idle;
        head.yRot += yaw * (1.0F - 0.6F * w2) + scan;
        head.xRot += pitch * (1.0F - 0.6F * w2) + Mth.sin(t * 0.017F + ph) * 0.03F * idle;

        // cloth
        float[][] cl = CapitalCourtPoses.CLOTH[ki];
        for (int i = 0; i < cloth.length; i++) {
            float[] cr = cl[i];
            float a = cr[1] * Mth.sin(t * 0.04F + ph - cr[4]) + moving * (cr[2] + cr[3] * Mth.cos(stride - cr[4] * 2.0F));
            int ax = (int) cr[0];
            if (ax == 0) cloth[i].xRot += a;
            else if (ax == 1) cloth[i].yRot += a;
            else cloth[i].zRot += a;
        }
    }
}
