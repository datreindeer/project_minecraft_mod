package com.mechanical.client.deepfolk;

import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.deepfolk.Muspel;
import com.mechanical.deepfolk.Surt;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The deep folk's models: parts and boxes from scripts/gen_deep_folk_textures.py (DeepFolkGeometry, with the skins it
 * paints), the poses here. The Dwarf walks with short heavy steps, his pickaxe carried before him and swung when he fights;
 * the Muspel goes hunched, flames flickering on its head, and raises its blazing hand to throw; Surt sits on his throne
 * with his sword planted until he wakes, and every attack has its own wind-up pose (Surt.DURATION).
 */
public class DeepFolkModel extends EntityModel<DeepFolkModel.State> {
    public static class State extends LivingEntityRenderState {
        public boolean aggressive, awake, flaming;
        public int action;
        public float progress, swing;
    }

    public enum Kind {
        DWARF(DeepFolkGeometry::dwarf), MUSPEL(DeepFolkGeometry::muspel), SURT(DeepFolkGeometry::surt);

        public final ModelLayerLocation layer = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "deepfolk_" + name().toLowerCase()), "main");
        public final java.util.function.Supplier<LayerDefinition> geometry;

        Kind(java.util.function.Supplier<LayerDefinition> geometry) {
            this.geometry = geometry;
        }
    }

    private final Kind kind;
    private final Function<String, @Nullable ModelPart> part;
    private final ModelPart head, body, rightArm, leftArm, rightLeg, leftLeg;

    public DeepFolkModel(ModelPart root, Kind kind) {
        super(root, RenderTypes::entityCutout);
        this.kind = kind;
        part = root.createPartLookup();
        head = part.apply("head");
        body = part.apply("body");
        rightArm = part.apply("right_arm");
        leftArm = part.apply("left_arm");
        rightLeg = part.apply("right_leg");
        leftLeg = part.apply("left_leg");
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks, spd = Math.min(s.walkAnimationSpeed, 1.0F), swing = Mth.cos(s.walkAnimationPos * 0.6662F) * spd;
        head.yRot = Mth.clamp(s.yRot, -50.0F, 50.0F) * Mth.DEG_TO_RAD;
        head.xRot = s.xRot * Mth.DEG_TO_RAD;
        switch (kind) {
            case DWARF -> dwarf(s, t, spd, swing);
            case MUSPEL -> muspel(s, t, spd);
            case SURT -> surt(s, t, spd);
        }
    }

    private void dwarf(State s, float t, float spd, float swing) {
        legs(1.2F * swing);
        float breathe = Mth.sin(t * 0.06F) * 0.02F;
        body.y += Math.abs(Mth.sin(s.walkAnimationPos * 0.6662F)) * spd * -0.6F; // a rolling gait
        body.zRot = Mth.sin(s.walkAnimationPos * 0.6662F) * 0.06F * spd;
        arms(-0.35F - 0.6F * swing * 0.5F, 0.8F * swing, 0.08F + breathe);
        ModelPart pick = part.apply("pick");
        pick.xRot = -0.25F; // carried level before him, the head a little up
        if (s.swing > 0) { // a pickaxe blow: up and over, down
            float a = Mth.sin(s.swing * Mth.PI);
            rightArm.xRot = -0.35F - 2.2F * a;
            pick.xRot = -0.25F + 0.6F * a;
        } else if (s.aggressive) {
            rightArm.xRot = -1.1F + Mth.sin(t * 0.2F) * 0.05F; // pick raised, ready
            pick.xRot = 0.1F;
        }
        head.zRot = Mth.sin(t * 0.03F) * 0.03F;
    }

    private void muspel(State s, float t, float spd) {
        float step = Mth.cos(s.walkAnimationPos * 0.7F) * spd;
        legs(0.9F * step);
        body.xRot = 0.32F + Mth.sin(t * 0.07F) * 0.03F; // hunched, breathing like a bellows
        head.xRot = head.xRot * 0.6F - 0.25F;
        ModelPart rf = part.apply("right_forearm"), lf = part.apply("left_forearm");
        arms(-0.35F - 0.5F * step, -0.35F + 0.5F * step, 0.18F);
        rf.xRot = -0.5F;
        lf.xRot = -0.5F;
        if (s.aggressive) {
            arms(-0.9F + Mth.sin(t * 0.25F) * 0.1F, -0.9F + Mth.sin(t * 0.25F + 1.5F) * 0.1F, 0.3F); // claws out
            rf.xRot = lf.xRot = -0.7F;
        }
        if (s.swing > 0) {
            float a = Mth.sin(s.swing * Mth.PI);
            rightArm.xRot = -0.9F - 1.4F * a;
            rightArm.yRot = 0.6F * a;
        }
        if (s.action == Muspel.THROW_WIND) { // the arm goes up and back, the hand blazing (particles)
            float p = Mth.clamp(s.progress, 0, 1);
            rightArm.xRot = Mth.lerp(p, -0.9F, -2.9F);
            rightArm.zRot = 0.25F;
            rf.xRot = Mth.lerp(p, -0.4F, -0.9F);
            body.xRot = 0.32F - 0.25F * p;
        }
        for (int i = 0; i < 6; i++) { // the flames lick and flicker
            ModelPart f = part.apply("flame" + i);
            f.yScale = 1.0F + 0.25F * Mth.sin(t * 0.5F + i * 1.9F) + 0.1F * Mth.sin(t * 1.3F + i);
            f.zRot += Mth.sin(t * 0.21F + i) * 0.12F;
            f.xRot += Mth.sin(t * 0.17F + i * 0.7F) * 0.08F;
        }
    }

    private void surt(State s, float t, float spd) {
        ModelPart rf = part.apply("right_forearm"), lf = part.apply("left_forearm"), rs = part.apply("right_shin"), ls = part.apply("left_shin");
        ModelPart sword = part.apply("sword"), beard = part.apply("beard");
        beard.xRot = Mth.sin(t * 0.05F) * 0.04F;
        float p = Mth.clamp(s.progress, 0, 1);
        if (!s.awake && s.action != Surt.RISE) {
            sit(rs, ls, rf, lf, sword, 1.0F, t);
            return;
        }
        float step = Mth.cos(s.walkAnimationPos * 0.4F) * spd;
        legs(0.55F * step);
        body.xRot = 0.1F;
        body.y += Mth.sin(t * 0.06F) * 0.3F;
        head.xRot = head.xRot * 0.5F - 0.05F;
        arms(-0.25F - 0.3F * step, -0.2F + 0.3F * step, 0.12F);
        sword.xRot = 0.75F; // the point carried low before him
        switch (s.action) {
            case Surt.RISE -> sit(rs, ls, rf, lf, sword, 1.0F - p, t);
            case Surt.SWEEP_WIND -> { // drawn back across his body
                body.yRot = 0.45F * p;
                rightArm.xRot = -1.4F * p - 0.2F;
                rightArm.yRot = 0.9F * p;
                rightArm.zRot = 0.3F;
                sword.xRot = Mth.lerp(p, 0.75F, 0.1F);
            }
            case Surt.SWEEP -> {
                float a = Mth.sin(Math.min(1, p * 2) * Mth.HALF_PI);
                body.yRot = Mth.lerp(a, 0.45F, -0.55F);
                rightArm.xRot = -1.6F;
                rightArm.yRot = Mth.lerp(a, 0.9F, -1.1F);
                sword.xRot = 0.1F;
            }
            case Surt.SLAM_WIND -> { // two hands, overhead
                rightArm.xRot = leftArm.xRot = Mth.lerp(p, -0.3F, -2.9F);
                rightArm.yRot = -0.25F * p;
                leftArm.yRot = 0.45F * p;
                rf.xRot = lf.xRot = -0.2F - 0.4F * p;
                sword.xRot = Mth.lerp(p, 0.75F, -0.6F);
                body.xRot = 0.1F - 0.2F * p;
            }
            case Surt.SLAM -> {
                float a = Math.min(1, p * 3);
                rightArm.xRot = leftArm.xRot = Mth.lerp(a, -2.9F, -0.7F);
                rightArm.yRot = -0.25F;
                leftArm.yRot = 0.45F;
                sword.xRot = Mth.lerp(a, -0.6F, 0.9F);
                body.xRot = 0.1F + 0.35F * a;
            }
            case Surt.RING_WIND -> { // the sword planted point down, both hands on the pommel
                rightArm.xRot = leftArm.xRot = -0.85F;
                rightArm.yRot = -0.35F;
                leftArm.yRot = 0.55F;
                rf.xRot = lf.xRot = -0.6F;
                sword.xRot = 2.2F;
                body.xRot = 0.25F + Mth.sin(t * 0.8F) * 0.02F;
                head.xRot = 0.2F;
            }
            case Surt.RING -> {
                float a = Math.min(1, p * 3);
                rightArm.xRot = Mth.lerp(a, -0.85F, -2.6F);
                leftArm.xRot = Mth.lerp(a, -0.85F, -2.4F);
                leftArm.zRot = -0.6F * a;
                sword.xRot = Mth.lerp(a, 2.2F, -0.2F);
                body.xRot = 0.25F - 0.4F * a;
            }
            case Surt.ROAR -> { // head thrown back, arms flung out
                float a = Mth.sin(Math.min(1, p * 2.5F) * Mth.HALF_PI);
                head.xRot = -0.7F * a;
                body.xRot = 0.1F - 0.3F * a;
                rightArm.zRot = 1.1F * a;
                leftArm.zRot = -1.1F * a;
                rightArm.xRot = leftArm.xRot = -0.4F * a;
                beard.xRot += 0.3F * a;
            }
            default -> {
                if (s.aggressive) rightArm.xRot -= 0.2F;
            }
        }
    }

    /** Sitting on his throne ({@code w} 1 = fully): hips down on the seat, knees up, hands resting, the sword planted. */
    private void sit(ModelPart rs, ModelPart ls, ModelPart rf, ModelPart lf, ModelPart sword, float w, float t) {
        float drop = 16.0F * w;
        for (ModelPart m : new ModelPart[] {body, rightLeg, leftLeg}) m.y += drop;
        rightLeg.xRot = leftLeg.xRot = -1.5F * w;
        rightLeg.yRot = 0.12F * w;
        leftLeg.yRot = -0.12F * w;
        rs.xRot = ls.xRot = 1.5F * w;
        body.xRot = 0.05F * w;
        rightArm.xRot = Mth.lerp(w, rightArm.xRot, -0.75F);
        leftArm.xRot = Mth.lerp(w, leftArm.xRot, -0.55F);
        rightArm.zRot = Mth.lerp(w, rightArm.zRot, 0.15F);
        leftArm.zRot = Mth.lerp(w, leftArm.zRot, -0.2F);
        rf.xRot = Mth.lerp(w, rf.xRot, -0.55F);
        lf.xRot = Mth.lerp(w, lf.xRot, -0.75F);
        sword.xRot = Mth.lerp(w, sword.xRot, 2.25F); // point on the floor before his feet
        head.xRot = Mth.lerp(w, head.xRot, 0.15F + Mth.sin(t * 0.02F) * 0.03F);
        head.yRot *= 1.0F - 0.7F * w;
    }

    private void legs(float swing) {
        rightLeg.xRot = swing;
        leftLeg.xRot = -swing;
    }

    /** Arm pitch (right, left), the arms held {@code out} from the sides. */
    private void arms(float right, float left, float out) {
        rightArm.xRot = right;
        leftArm.xRot = left;
        rightArm.zRot = out;
        leftArm.zRot = -out;
    }
}
