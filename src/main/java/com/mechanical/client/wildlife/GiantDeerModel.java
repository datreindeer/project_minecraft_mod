package com.mechanical.client.wildlife;

import com.mechanical.client.CarcassRenderer;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Giant deer (Megaloceros), an old lord of the forest drawn twice the model's size: a deep chest under a dark shoulder
 * hump, hind legs angled at stifle and hock, cloven hooves, a neck in two parts with a throat mane, a jaw that opens
 * when it bellows, and two great antlers: a beam sweeping out and up into a cupped palm of three plates with tines
 * fanning from its rim, runes carved across the palms, beard lichen hanging from them (it sways).
 * The parts, boxes and skins (textures/entity/wildlife/giant_deer.png, 256x256 layout painted two texels a pixel, and
 * its glow layers) all come from scripts/gen_giant_deer.py, which also draws the poses below for its pictures: keep its
 * pose tables in step with this.
 */
public class GiantDeerModel extends EntityModel<WildAnimalRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath("mechanical", "giant_deer"), "main");

    private static final float DEG = Mth.DEG_TO_RAD;
    /** Antler sweep: how far the head cocks aside in the wind-up, and swings across to the other side. */
    private static final float SWEEP_COCK = 0.7F, SWEEP_SWING = 0.8F;
    /** Rear-up stomp: how far it rears (radians), pivoting on the hind hooves (model y, z). */
    private static final float REAR = 0.7F, HOOF_Y = 24.0F, HOOF_Z = 11.125F;
    /** Long, slow strides. */
    private static final float GAIT = 0.5F;
    /** Lying down: how far the body drops for the chest to rest on the ground. */
    private static final float LIE = 11.5F;

    private final ModelPart whole, body, tail, neck, neckUpper, head, jaw, leftEar, rightEar;
    private final ModelPart leftFrontLeg, rightFrontLeg, leftHindLeg, rightHindLeg;
    private final ModelPart leftFrontLower, rightFrontLower, leftHindShank, rightHindShank, leftHindLower, rightHindLower;
    private final ModelPart[] legs, lichen;

    public GiantDeerModel(ModelPart root) {
        super(root);
        this.whole = root;
        this.body = root.getChild("body");
        this.tail = body.getChild("tail");
        this.neck = body.getChild("neck");
        this.neckUpper = neck.getChild("neck_upper");
        this.head = neckUpper.getChild("head");
        this.jaw = head.getChild("jaw");
        this.leftEar = head.getChild("left_ear");
        this.rightEar = head.getChild("right_ear");
        this.leftFrontLeg = root.getChild("left_front_leg");
        this.rightFrontLeg = root.getChild("right_front_leg");
        this.leftHindLeg = root.getChild("left_hind_leg");
        this.rightHindLeg = root.getChild("right_hind_leg");
        this.leftFrontLower = leftFrontLeg.getChild("left_front_lower");
        this.rightFrontLower = rightFrontLeg.getChild("right_front_lower");
        this.leftHindShank = leftHindLeg.getChild("left_hind_shank");
        this.rightHindShank = rightHindLeg.getChild("right_hind_shank");
        this.leftHindLower = leftHindShank.getChild("left_hind_lower");
        this.rightHindLower = rightHindShank.getChild("right_hind_lower");
        this.legs = new ModelPart[] {leftFrontLeg, rightFrontLeg, leftHindLeg, rightHindLeg};
        var part = root.createPartLookup();
        this.lichen = java.util.stream.Stream.of("left_", "right_")
                .flatMap(side -> java.util.stream.IntStream.range(0, 3).mapToObj(i -> part.apply(side + "lichen" + i)))
                .toArray(ModelPart[]::new);
    }

    public static LayerDefinition createBodyLayer() {
        return GiantDeerGeometry.createBodyLayer();
    }

    /** Every angle below is added to the part's rest pose, which super.setupAnim has just restored. */
    @Override
    public void setupAnim(WildAnimalRenderState state) {
        super.setupAnim(state);

        if (CarcassRenderer.isCarcass(state)) {
            for (ModelPart leg : legs) leg.zRot = CarcassRenderer.LIMB_SAG;
            neck.xRot += 0.6F;
            neckUpper.xRot += 0.5F;
            head.xRot += 0.4F;
            jaw.xRot += 0.25F;
            leftEar.zRot += 0.3F;
            rightEar.zRot -= 0.3F;
            tail.xRot -= 0.2F;
            return;
        }

        float age = state.ageInTicks;
        if (state.dozing) {
            // lying down: the chest on the ground, legs folded at knee, stifle and hock, the heavy head and antlers
            // resting low and turned aside
            body.y += LIE;
            for (ModelPart leg : legs) leg.y += LIE;
            leftFrontLeg.xRot = rightFrontLeg.xRot = -1.45F;
            leftFrontLower.xRot += 2.85F;
            rightFrontLower.xRot += 2.85F;
            leftHindLeg.xRot = rightHindLeg.xRot = -1.0F;
            leftHindLeg.yRot = -0.35F;
            rightHindLeg.yRot = 0.35F;
            leftHindShank.xRot += 1.5F;
            rightHindShank.xRot += 1.5F;
            leftHindLower.xRot -= 2.1F;
            rightHindLower.xRot -= 2.1F;
            neck.xRot += 0.6F;
            neck.yRot = 0.4F;
            neckUpper.xRot += 0.2F;
            head.xRot -= 0.75F;
            body.y += Mth.sin(age * 0.06F) * 0.2F;
            sway(age, 0.0F);
            return;
        }

        float speed = Math.min(state.walkAnimationSpeed, 1.0F);
        float phase = state.walkAnimationPos * GAIT;
        float swing = Mth.cos(phase) * 0.8F * speed;
        float liftA = Math.max(0.0F, Mth.sin(phase)) * speed;
        float liftB = Math.max(0.0F, -Mth.sin(phase)) * speed;
        leftFrontLeg.xRot = swing;
        rightHindLeg.xRot = swing * 0.8F;
        rightFrontLeg.xRot = -swing;
        leftHindLeg.xRot = -swing * 0.8F;
        leftFrontLower.xRot += liftA * 1.2F;
        rightHindLower.xRot += liftA * 0.6F;
        rightFrontLower.xRot += liftB * 1.2F;
        leftHindLower.xRot += liftB * 0.6F;
        body.y += Mth.cos(phase * 2.0F) * 0.5F * speed;

        // The weight of the antlers: head turns are slow and shared down the neck, with a heavy nod in the stride.
        float yaw = Mth.clamp(state.yRot, -45.0F, 45.0F) * DEG;
        float pitch = Mth.clamp(state.xRot, -20.0F, 20.0F) * DEG;
        float neck0 = neck.xRot, upper0 = neckUpper.xRot, head0 = head.xRot;
        float graze = state.grazeAmount;
        if (state.charging) {
            // neck lowered, nose down, bellowing: the palms point at the target like a plough
            neck.xRot += 0.5F + Mth.sin(age * 0.5F) * 0.05F;
            neck.y += 1.0F;
            neckUpper.xRot += 0.3F;
            head.xRot += 0.3F;
            jaw.xRot += 0.3F + Mth.sin(age * 0.8F) * 0.1F;
            yaw *= 0.3F;
        } else {
            neck.xRot += pitch * 0.3F + Mth.cos(phase * 2.0F) * 0.07F * speed;
            neckUpper.xRot += pitch * 0.2F;
            head.xRot += pitch * 0.5F;
            if (graze > 0.0F) {
                neck.xRot = Mth.lerp(graze, neck.xRot, neck0 + 1.05F);
                neck.y += graze * 2.0F;
                neckUpper.xRot = Mth.lerp(graze, neckUpper.xRot, upper0 + 0.75F);
                head.xRot = Mth.lerp(graze, head.xRot, head0 - 0.75F + Mth.sin(age * 0.5F) * 0.04F);
                jaw.xRot += graze * Math.max(0.0F, Mth.sin(age * 0.6F)) * 0.12F; // chewing
                yaw *= 1.0F - graze;
            }
        }
        neck.yRot = yaw * 0.35F;
        neckUpper.yRot = yaw * 0.25F;
        head.yRot = yaw * 0.4F;

        float sweep = state.sweep;
        if (sweep > 0.0F) {
            // antler sweep (hit at 0.7): the head drops and cocks to one side (the tell), then swings hard across
            float wind = ease(Math.min(sweep / 0.6F, 1.0F));
            float swingAcross = ease(Mth.clamp((sweep - 0.6F) / 0.15F, 0.0F, 1.0F));
            float settle = 1.0F - Mth.clamp((sweep - 0.75F) / 0.25F, 0.0F, 1.0F);
            float low = wind * settle;
            float turn = Mth.lerp(swingAcross, SWEEP_COCK * wind, -SWEEP_SWING) * settle;
            neck.xRot = Mth.lerp(low, neck.xRot, neck0 + 0.7F);
            neckUpper.xRot = Mth.lerp(low, neckUpper.xRot, upper0 + 0.3F);
            head.xRot = Mth.lerp(low, head.xRot, head0 + 0.3F);
            jaw.xRot += low * 0.45F;
            neck.yRot = turn * 0.5F;
            neckUpper.yRot = turn * 0.2F;
            head.yRot = turn * 0.4F;
            head.zRot = -turn * 0.35F;
        }
        // rear-up stomp (state.stand is its progress; the forehooves land at 10/16)
        float st = state.stand;
        float rear = st <= 0.0F ? 0.0F : st < 0.5F ? ease(st / 0.5F) : st < 0.56F ? 1.0F : Mth.clamp(1.0F - (st - 0.56F) / 0.065F, 0.0F, 1.0F);
        if (rear > 0.0F) {
            float a = -REAR * rear;
            whole.xRot = a;
            // keep the hind hooves where they are: the whole deer pivots on them
            whole.y = HOOF_Y - (HOOF_Y * Mth.cos(a) - HOOF_Z * Mth.sin(a));
            whole.z = HOOF_Z - (HOOF_Y * Mth.sin(a) + HOOF_Z * Mth.cos(a));
            leftFrontLeg.xRot = Mth.lerp(rear, leftFrontLeg.xRot, -0.9F);
            rightFrontLeg.xRot = Mth.lerp(rear, rightFrontLeg.xRot, -0.9F);
            leftFrontLower.xRot = Mth.lerp(rear, leftFrontLower.xRot, 1.6F);
            rightFrontLower.xRot = Mth.lerp(rear, rightFrontLower.xRot, 1.6F);
            neck.xRot -= 0.3F * rear;
            jaw.xRot += 0.35F * rear;
        }

        float flick = Mth.sin(age * 0.05F) > 0.95F ? Mth.sin(age * 1.6F) * 0.3F : 0.0F;
        leftEar.zRot += flick;
        rightEar.zRot -= flick;
        leftEar.xRot -= speed * 0.4F + (state.charging ? 0.6F : 0.0F);
        rightEar.xRot = leftEar.xRot;
        tail.xRot += speed * 0.6F;
        tail.zRot = Mth.sin(age * 0.2F) * 0.15F;
        sway(age, speed);
    }

    /** The beard lichen on the antlers: each strand swings a little on its own, and trails behind when the deer moves. */
    private void sway(float age, float speed) {
        for (int i = 0; i < lichen.length; i++) {
            lichen[i].zRot += Mth.sin(age * 0.07F + i * 1.7F) * 0.06F;
            lichen[i].xRot += Mth.cos(age * 0.05F + i) * 0.04F + speed * 0.3F;
        }
    }

    private static float ease(float t) {
        return t * t * (3.0F - 2.0F * t);
    }
}
