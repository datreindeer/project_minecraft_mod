package com.mechanical.client.hostile;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mechanical.Undead;
import com.mechanical.client.CarcassRenderer;
import com.mechanical.hostile.DraugrGoals;
import com.mechanical.hostile.NightMagic;
import com.mechanical.hostile.RunicDraugr;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The Draugr on screen: vanilla's zombie, husk, drowned and zombie villager with bodies of their own, one per {@link Undead.ZombieLook} (boxes and skins:
 * scripts/gen_draugr.py) and its own way of moving: stooped, the left leg dragging, climbing out of the ground, sniffing,
 * drawing back and throwing itself forward ({@link DraugrGoals}, told by the entity's pose), reeling when hurt, falling.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class DraugrClient {
    /** The bodies by name (scripts/gen_draugr.py): one per look, one each for the husk, the drowned and the risen villager. */
    private static final Map<String, Supplier<LayerDefinition>> BODIES = Map.ofEntries(Map.entry("thrall", DraugrGeometry::thrall), Map.entry("bearded", DraugrGeometry::bearded),
            Map.entry("ribbed", DraugrGeometry::ribbed), Map.entry("helmed", DraugrGeometry::helmed), Map.entry("shieldmaiden", DraugrGeometry::shieldmaiden),
            Map.entry("brute", DraugrGeometry::brute), Map.entry("gaunt", DraugrGeometry::gaunt), Map.entry("warrior", DraugrGeometry::warrior),
            Map.entry("runic", DraugrGeometry::runic), Map.entry("husk", DraugrGeometry::husk), Map.entry("drowned", DraugrGeometry::drowned), Map.entry("villager", DraugrGeometry::villager));

    private static ModelLayerLocation layer(String body) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "draugr_" + body), "main");
    }

    private static String body(Zombie zombie) {
        return zombie instanceof RunicDraugr ? "runic" : zombie.getType() == EntityTypes.HUSK ? "husk" : zombie.getType() == EntityTypes.DROWNED ? "drowned" : zombie.getType() == EntityTypes.ZOMBIE_VILLAGER ? "villager"
                : Undead.zombieLook(zombie).name().toLowerCase(Locale.ROOT);
    }

    @SubscribeEvent
    static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        BODIES.forEach((body, boxes) -> event.registerLayerDefinition(layer(body), boxes));
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EntityTypes.ZOMBIE, Renderer::new);
        event.registerEntityRenderer(EntityTypes.HUSK, Renderer::new);
        event.registerEntityRenderer(EntityTypes.DROWNED, Renderer::new);
        event.registerEntityRenderer(EntityTypes.ZOMBIE_VILLAGER, Renderer::new);
        event.registerEntityRenderer(NightMagic.RUNIC_DRAUGR.get(), Renderer::new);
        CarcassRenderer.ON_BACK.addAll(Undead.DRAUGR);
        CarcassRenderer.ON_BACK.add(NightMagic.RUNIC_DRAUGR.get());
    }

    static class State extends ZombieRenderState {
        String body = "thrall";
        boolean crawler;
        /** 0..1: how much it is after someone; how hard it was just hit. */
        float chase, hurt;
        /** Ticks in the present pose (DraugrGoals), and which of the blows this swing is. */
        float since;
        int blow, seed;
    }

    /** What the client remembers of one draugr between frames. */
    private static final class Track {
        Pose pose = Pose.STANDING;
        int from, seen, blows;
        float chase, chaseO, swing;
        boolean crawler;
    }

    private static final Map<Zombie, Track> TRACKS = new WeakHashMap<>();

    /** A body; also worn armour over it, which has vanilla's parts only and so moves along. */
    static final class Model extends HumanoidModel<State> {
        private final ModelPart jaw, beard, beardEnd, braid, hairBack, hairRight, skirtFront, skirtBack, mantleBack, noose, shield;
        private final ModelPart[] forearm = new ModelPart[2], shin = new ModelPart[2], foot = new ModelPart[2];

        Model(ModelPart root) {
            super(root);
            var part = root.createPartLookup();
            jaw = part.apply("jaw");
            beard = part.apply("beard");
            beardEnd = part.apply("beard_end");
            braid = part.apply("braid");
            hairBack = part.apply("hair_back");
            hairRight = part.apply("hair_right");
            skirtFront = part.apply("skirt_front");
            skirtBack = part.apply("skirt_back");
            mantleBack = part.apply("mantle_back");
            noose = part.apply("noose_end");
            shield = part.apply("shield");
            for (int i = 0; i < 2; i++) {
                String side = i == 0 ? "right" : "left";
                forearm[i] = part.apply(side + "_forearm");
                shin[i] = part.apply(side + "_shin");
                foot[i] = part.apply(side + "_foot");
            }
        }

        /** Vanilla's layers know the upper arm only: a held thing sits in the hand at the end of the forearm. */
        @Override
        public void translateToHand(HumanoidRenderState state, HumanoidArm arm, PoseStack pose) {
            super.translateToHand(state, arm, pose);
            ModelPart fore = forearm[arm == HumanoidArm.RIGHT ? 0 : 1];
            if (fore == null) return;
            fore.translateAndRotate(pose);
            pose.translate(0, -2.6F / 16, 0); // the hand hangs lower than on a vanilla arm, less what the elbow took
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            rightLeg.visible = leftLeg.visible = !s.crawler;
            if (CarcassRenderer.isCarcass(s)) {
                if (s.crawler) slump(s, 1, true);
                else dead(s, 1);
                return;
            }
            if (CarcassRenderer.isHung(s) || s.swimAmount > 0 || s.isPassenger) return;
            if (s.crawler) {
                if (s.deathTime > 0) slump(s, fall(s), false);
                else crawl(s);
                return;
            }
            boolean spear = s.rightArmPose != ArmPose.EMPTY || s.leftArmPose != ArmPose.EMPTY;
            float rx = rightArm.xRot, ry = rightArm.yRot, rz = rightArm.zRot, lx = leftArm.xRot, ly = leftArm.yRot, lz = leftArm.zRot;
            alive(s);
            if (spear) { // vanilla's two hands on the shaft, or the trident raised
                rightArm.setRotation(rx, ry, rz);
                leftArm.setRotation(lx, ly, lz);
                bend(forearm[0], 0);
                bend(forearm[1], 0);
            }
            if (s.deathTime > 0) dead(s, fall(s));
        }

        /** The draug's own stroke: both arms ahead, the legs trailing (as vanilla's). */
        @Override
        protected void setupSwimAnimation(State s, float pos, float swim) {
            float wave = swim * 0.35F * Mth.sin(0.1F * s.ageInTicks);
            rightArm.xRot = Mth.rotLerpRad(swim, rightArm.xRot, -2.5F) + wave;
            leftArm.xRot = Mth.rotLerpRad(swim, leftArm.xRot, -2.5F) - wave;
            rightArm.zRot = Mth.rotLerpRad(swim, rightArm.zRot, -0.15F);
            leftArm.zRot = Mth.rotLerpRad(swim, leftArm.zRot, 0.15F);
            rightLeg.xRot += wave * 1.6F;
            leftLeg.xRot -= wave * 1.6F;
            head.xRot = 0;
        }

        private static void bend(ModelPart part, float x) {
            if (part != null) part.xRot = x;
        }

        private void alive(State s) {
            float age = s.ageInTicks + s.seed % 97, a = s.walkAnimationPos * 0.6662F, v = Math.min(1, s.walkAnimationSpeed * 1.7F), chase = s.chase;
            float lean = 0.3F + 0.12F * chase * v, twist = 0.14F * v * Mth.cos(a), roll = 0.05F + 0.09F * v * Mth.sin(a);
            // the limp: weight rolls onto the good right leg, the left trails behind with the foot turned out
            float drop = 0.5F + v * 1.1F * (0.5F - 0.5F * Mth.sin(a + 0.6F));
            float thighR = -0.2F + Mth.cos(a) * 0.95F * v, kneeR = 0.36F + 0.8F * v * Math.max(0, Mth.sin(a));
            float thighL = -0.06F + v * (0.28F - Mth.cos(a) * 0.5F), kneeL = 0.24F + 0.12F * v;
            float footL = v * 0.45F;
            // arms dangle from the stoop; after someone, the right one gropes ahead
            float armR = -0.12F - 0.35F * v * Mth.cos(a) + 0.04F * Mth.sin(age * 0.07F), armL = -0.05F + 0.25F * v * Mth.cos(a) + 0.04F * Mth.cos(age * 0.06F);
            float elbowR = -0.3F, elbowL = -0.2F, outR = 0.06F, outL = 0.08F;
            armR = Mth.lerp(chase, armR, -1.15F + 0.1F * Mth.sin(age * 0.21F));
            elbowR = Mth.lerp(chase, elbowR, -0.35F - 0.12F * Mth.sin(age * 0.21F + 1));
            armL = Mth.lerp(chase, armL, -0.62F + 0.22F * v * Mth.cos(a));
            elbowL = Mth.lerp(chase, elbowL, -0.75F);
            float mouth = 0.14F + 0.22F * chase + 0.05F * Mth.sin(age * 0.09F), nod = 0, shake = 0;
            float tilt = 0.1F; // the neck never healed; now and then it jerks
            float tic = age % 137;
            if (tic < 7) tilt += 0.32F * Mth.sin(tic / 7 * Mth.PI * 2);
            float sink = 0, palmR = 0, palmL = 0;

            if (s.pose == Pose.SNIFFING) { // head up, scenting this way and that
                float in = ease(s.since, 6) * ease(DraugrGoals.SNIFF_TICKS - s.since, 6);
                lean = Mth.lerp(in, lean, 0.12F);
                nod = -0.55F * in + 0.07F * in * Mth.sin(s.since * 1.5F);
                shake = 0.6F * in * Mth.sin(s.since * 0.2F);
                mouth = Mth.lerp(in, mouth, 0.06F);
            } else if (s.pose == Pose.ROARING) { // drawn back, about to throw itself
                float in = ease(s.since, 6), shiver = 0.04F * in * Mth.sin(s.since * 2.4F);
                lean = Mth.lerp(in, lean, 0.02F) + shiver;
                drop = Mth.lerp(in, drop, 2.4F);
                thighR = Mth.lerp(in, thighR, -0.75F);
                kneeR = Mth.lerp(in, kneeR, 1.15F);
                thighL = Mth.lerp(in, thighL, -0.2F);
                kneeL = Mth.lerp(in, kneeL, 1.0F);
                footL = Mth.lerp(in, footL, 0);
                armR = Mth.lerp(in, armR, 0.75F);
                armL = Mth.lerp(in, armL, 0.75F);
                elbowR = Mth.lerp(in, elbowR, -1.5F);
                elbowL = Mth.lerp(in, elbowL, -1.5F);
                outR = outL = Mth.lerp(in, outR, 0.5F);
                mouth = Mth.lerp(in, mouth, 0.75F);
            } else if (s.pose == Pose.LONG_JUMPING) { // in the air, stretched out, both hands first
                float in = ease(s.since, 3);
                lean = Mth.lerp(in, 0.02F, 1.0F);
                drop = 0;
                thighR = Mth.lerp(in, -0.75F, 0.5F);
                kneeR = Mth.lerp(in, 1.15F, 0.35F);
                thighL = Mth.lerp(in, -0.2F, 0.85F);
                kneeL = Mth.lerp(in, 1.0F, 0.2F);
                footL = 0.5F * in;
                armR = Mth.lerp(in, 0.75F, -2.0F);
                armL = Mth.lerp(in, 0.75F, -1.8F);
                elbowR = elbowL = Mth.lerp(in, -1.5F, -0.25F);
                outR = outL = 0.12F;
                mouth = 0.8F;
            } else if (s.pose == Pose.EMERGING) { // a hand, then the other, then it heaves itself up out of the earth
                float p = Mth.clamp(s.since / DraugrGoals.EMERGE_TICKS, 0, 1), grope = 0.25F * Mth.sin(s.since * 0.45F);
                sink = p < 0.35F ? Mth.lerp(p / 0.35F, 38, 27) : 27 * (1 - Mth.smoothstep((p - 0.35F) / 0.65F));
                float one = 1 - ease2(p, 0.45F, 0.65F), two = ease2(p, 0.2F, 0.35F) * (1 - ease2(p, 0.55F, 0.75F)), up = ease2(p, 0.75F, 1);
                armR = Mth.lerp(one, Mth.lerp(up, -1.0F, armR), -3.0F + grope);
                armL = Mth.lerp(two, Mth.lerp(up, -1.0F, armL), -2.9F - grope);
                elbowR = Mth.lerp(one, -0.4F, -0.15F - Math.abs(grope));
                elbowL = Mth.lerp(two, -0.4F, -0.15F - Math.abs(grope));
                palmR = 1.3F * one; // the hand turned, its fingers spread against the sky
                palmL = -1.3F * two;
                lean = Mth.lerp(up, 0.75F, lean);
                nod = -0.5F * (1 - up);
                mouth = 0.5F;
            }

            if (s.pose == Pose.SLIDING) { // the guard broken: it reels about with its arms flung wide
                float in = ease(s.since, 4) * ease(DraugrGoals.STUN - s.since, 8);
                lean = Mth.lerp(in, lean, -0.1F);
                roll += in * 0.16F * Mth.sin(s.since * 0.22F);
                nod = 0.35F * in;
                armR = Mth.lerp(in, armR, 0.25F);
                armL = Mth.lerp(in, armL, 0.3F);
                outR = outL = Mth.lerp(in, outR, 0.75F);
                kneeR += 0.3F * in;
                kneeL += 0.3F * in;
                mouth = 0.5F;
            }
            float seat = 0.4F, guard = 0;
            switch (s.body) {
                case "gaunt" -> { // no limp in this one; after something it runs on all fours, elbows high
                    if (s.pose != Pose.LONG_JUMPING && s.pose != Pose.EMERGING && s.pose != Pose.SNIFFING) {
                        float g = Math.max(chase, s.pose == Pose.ROARING ? 1 : 0), low = s.pose == Pose.ROARING ? ease(s.since, 5) : 0;
                        lean = Mth.lerp(g, 0.5F, 1.12F) + 0.08F * g * v * Mth.sin(a);
                        drop = Mth.lerp(g, 1.0F, 3.2F) + low;
                        seat = 1;
                        thighR = Mth.lerp(g, -0.45F + Mth.cos(a) * 0.8F * v, -0.65F + Mth.cos(a) * 0.75F * v);
                        thighL = Mth.lerp(g, -0.45F - Mth.cos(a) * 0.8F * v, -0.65F + Mth.cos(a + 0.7F) * 0.75F * v);
                        kneeR = kneeL = Mth.lerp(g, 0.8F, 1.35F) + 0.2F * low;
                        footL = 0;
                        armR = Mth.lerp(g, -0.1F, 0.4F - Mth.cos(a) * 0.65F * v);
                        armL = Mth.lerp(g, -0.05F, 0.4F - Mth.cos(a + 0.7F) * 0.65F * v);
                        elbowR = elbowL = Mth.lerp(g, -0.55F, -1.4F) - 0.15F * low;
                        outR = outL = Mth.lerp(g, 0.1F, 0.3F);
                        nod = -0.1F * g;
                        roll *= 1 - g;
                    }
                }
                case "brute" -> {
                    roll = 0.03F + 0.12F * v * Mth.sin(a);
                    footL = 0;
                    thighL = -0.1F - Mth.cos(a) * 0.7F * v;
                    thighR = -0.1F + Mth.cos(a) * 0.7F * v;
                    if (s.pose == Pose.STANDING) { // the great arm swings like a log
                        armR = -0.1F - 0.3F * v * Mth.cos(a);
                        elbowR = -0.25F;
                        outR = 0.12F;
                    } else if (s.pose == Pose.ROARING) {
                        float in = Mth.smoothstep(Mth.clamp(s.since / (DraugrGoals.SLAM_WIND - 4F), 0, 1));
                        lean = Mth.lerp(in, 0.3F, -0.22F);
                        drop = 0.5F;
                        armR = Mth.lerp(in, -0.1F, -3.0F) + 0.05F * in * Mth.sin(s.since * 2);
                        elbowR = Mth.lerp(in, -0.25F, -0.7F);
                        armL = Mth.lerp(in, 0, -0.9F);
                        outR = outL = 0.15F;
                        thighR = -0.3F * in;
                        thighL = 0.3F * in;
                        kneeR = kneeL = 0.3F;
                    } else if (s.pose == Pose.DIGGING) { // down
                        float in = ease(s.since, 2) * ease(DraugrGoals.SLAM_REST - s.since, 6);
                        lean = Mth.lerp(in, 0.3F, 1.0F);
                        drop = Mth.lerp(in, 0.5F, 3.5F);
                        armR = Mth.lerp(in, -0.1F, -0.75F);
                        elbowR = -0.1F;
                        armL = Mth.lerp(in, 0, 0.4F);
                        outR = outL = 0.1F;
                        thighR = -0.9F * in;
                        kneeR = 1.1F * in;
                        thighL = 0.2F * in;
                        kneeL = 0.5F * in;
                    }
                }
                case "runic" -> { // the rune held up until it burns
                    if (s.pose == Pose.ROARING) {
                        float in = ease(s.since, 10), hum = 0.04F * in * Mth.sin(s.since * 1.6F);
                        lean = Mth.lerp(in, 0.3F, -0.08F);
                        drop = 0.6F;
                        thighR = 0.25F * in;
                        thighL = -0.3F * in;
                        kneeR = kneeL = 0.3F * in;
                        armR = Mth.lerp(in, -0.2F, -2.85F) + hum;
                        elbowR = -0.2F;
                        outR = 0.15F;
                        armL = Mth.lerp(in, -0.2F, -1.1F);
                        elbowL = Mth.lerp(in, -0.4F, -0.7F);
                        nod = -0.25F * in;
                        mouth = 0.6F;
                    }
                }
                case "warrior" -> { // upright, what is left of a drilled man; the shield comes up as soon as there is a foe
                    lean *= 0.6F;
                    if (s.pose == Pose.STANDING) {
                        guard = chase * (1 - Math.min(1, s.swingAnimation * 5) * (1 - ease2(s.swingAnimation, 0.7F, 1)));
                        armR = Mth.lerp(chase, armR, -0.55F + 0.06F * Mth.sin(age * 0.15F));
                        elbowR = Mth.lerp(chase, elbowR, -0.9F);
                        armL = Mth.lerp(guard, armL, -1.1F);
                        elbowL = Mth.lerp(guard, elbowL, -0.5F);
                        outL = Mth.lerp(guard, outL, -0.25F);
                    }
                }
                default -> {}
            }
            if (shield != null) {
                shield.x = Mth.lerp(guard, 6.5F, 2.2F);
                shield.y = Mth.lerp(guard, 6, 4);
                shield.z = Mth.lerp(guard, 0, -7.5F);
                shield.yRot = Mth.lerp(guard, -1.4F, -0.12F);
                shield.xRot = -lean * guard + (1 - guard) * 0.1F;
            }

            float p = s.swingAnimation;
            if (p > 0 && s.pose != Pose.LONG_JUMPING) { // the blow lands at once: up fast, then through
                float in = Math.min(1, p * 6), through = outCubic(p), out = 1 - ease2(p, 0.75F, 1), w = in * out;
                if (s.blow != 2 || shield != null) { // a claw from the side, right and left by turns
                    boolean right = s.blow == 0 || shield != null;
                    float arm = Mth.lerp(through, -2.5F, -0.35F);
                    twist += (right ? 1 : -1) * Mth.lerp(through, 0.5F, -0.55F) * w;
                    if (right) {
                        armR = Mth.lerp(w, armR, arm);
                        elbowR = Mth.lerp(w, elbowR, -0.3F);
                        outR = Mth.lerp(w, outR, Mth.lerp(through, 0.5F, -0.5F));
                    } else {
                        armL = Mth.lerp(w, armL, arm);
                        elbowL = Mth.lerp(w, elbowL, -0.3F);
                        outL = Mth.lerp(w, outL, Mth.lerp(through, 0.5F, -0.5F));
                    }
                    lean += 0.2F * through * w;
                } else { // both fists from over the head; also what it does to a torch
                    armR = armL = Mth.lerp(w, armR, Mth.lerp(through, -3.0F, -0.5F));
                    elbowR = elbowL = Mth.lerp(w, elbowR, Mth.lerp(through, -0.7F, -0.1F));
                    outR = outL = Mth.lerp(w, outR, -0.12F);
                    lean += Mth.lerp(through, -0.3F, 0.4F) * w;
                }
                mouth = Mth.lerp(w, mouth, 0.65F);
            }

            if (s.hurt > 0) { // it reels, the struck side thrown back
                float k = s.hurt * s.hurt, side = s.blow == 0 ? 1 : -1;
                lean -= 0.45F * k;
                twist += side * 0.45F * k;
                nod -= 0.3F * k;
                armR += 0.3F * k;
                armL += 0.3F * k;
                outR += 0.35F * k;
                outL += 0.35F * k;
                kneeL += 0.3F * k;
                mouth += 0.3F * k;
            }

            root.y += sink;
            torso(lean, twist, roll, drop, seat);
            head.xRot = Math.min(0.9F, head.xRot + nod);
            head.yRot = Mth.clamp(head.yRot + shake, -1.2F, 1.2F);
            head.zRot = tilt;
            head.y += 0.6F;
            head.z -= 0.8F;
            bend(jaw, mouth);
            rightArm.setRotation(armR, twist * 0.6F + palmR, outR);
            leftArm.setRotation(armL, twist * 0.6F + palmL, -outL);
            bend(forearm[0], elbowR);
            bend(forearm[1], elbowL);
            leg(rightLeg, 0, thighR, kneeR, 0, 0.1F);
            leg(leftLeg, 1, thighL, kneeL, footL, -0.18F - 0.2F * v);
            loose(s, lean, Math.min(thighR, thighL), v, age);
        }

        /** A knee only bends back; the foot stays flat but for {@code point}. */
        private void leg(ModelPart thigh, int i, float x, float knee, float point, float out) {
            thigh.setRotation(x, out, 0.02F * Math.signum(-thigh.x));
            if (shin[i] == null) return; // worn armour
            shin[i].xRot = knee;
            foot[i].xRot = Mth.clamp(-x - knee, -1.2F, 0.5F) + point;
        }

        /** Leans the body over its hips: the neck, the head and the shoulders follow. */
        private void torso(float lean, float twist, float roll, float drop, float seat) {
            Quaternionf turn = new Quaternionf().rotationZYX(roll, twist, lean);
            body.setRotation(lean, twist, roll);
            Vector3f neck = turn.transform(new Vector3f(0, -12, 0)).add(0, 12 + drop, 0);
            body.setPos(neck.x, neck.y, neck.z);
            Vector3f h = turn.transform(at(head)).add(neck), r = turn.transform(at(rightArm)).add(neck), l = turn.transform(at(leftArm)).add(neck);
            head.setPos(h.x, h.y, h.z);
            rightArm.setPos(r.x, r.y, r.z);
            leftArm.setPos(l.x, l.y, l.z);
            rightLeg.y = leftLeg.y = 12 + drop * seat;
        }

        /** Where a part sits on the upright body (the neck is the origin there). */
        private static Vector3f at(ModelPart part) {
            return new Vector3f(part.getInitialPose().x(), part.getInitialPose().y(), part.getInitialPose().z());
        }

        /** Legless: flat on its belly, it hauls itself along arm over arm, the head up. */
        private void crawl(State s) {
            float age = s.ageInTicks + s.seed % 97, a = s.walkAnimationPos * 0.9F, v = Math.min(1, s.walkAnimationSpeed * 2.2F), p = s.swingAnimation;
            float reach = Mth.sin(a) * v;
            torso(1.36F - 0.05F * Math.abs(reach) - 0.25F * s.hurt, 0.16F * reach, 0.1F * reach, 9.5F, 1);
            head.xRot = Mth.clamp(head.xRot - 0.35F, -1.1F, 0.4F);
            head.zRot = 0.14F + 0.05F * Mth.sin(age * 0.1F);
            head.y -= 0.5F;
            bend(jaw, 0.35F + 0.1F * Mth.sin(age * 0.13F));
            // ahead and flat to pull, then in under the shoulder
            rightArm.setRotation(-2.05F - 0.6F * reach, 0, 0.35F);
            leftArm.setRotation(-2.05F + 0.6F * reach, 0, -0.35F);
            bend(forearm[0], 0.45F + 0.35F * reach);
            bend(forearm[1], 0.45F - 0.35F * reach);
            if (p > 0) { // a hand snatching at the ankles
                float w = Mth.sin(p * Mth.PI);
                (s.blow == 1 ? leftArm : rightArm).xRot = Mth.lerp(w, -2.05F, -2.9F + 1.5F * p);
            }
            if (skirtFront != null) {
                skirtFront.xRot = 0.05F;
                skirtBack.xRot = 0.1F + 0.06F * reach;
            }
            if (beard != null) beard.xRot = 0.2F;
            if (mantleBack != null) mantleBack.xRot = 0.05F;
        }

        /** Hair, beard, skirt and cape hang straight down whatever the body does, and sway. */
        private void loose(State s, float lean, float thigh, float v, float age) {
            float sway = 0.05F * Mth.sin(age * 0.08F) + 0.12F * v * Mth.sin(s.walkAnimationPos * 0.6662F);
            if (hairBack != null) hairBack.xRot = Math.max(0.04F, -head.xRot + 0.1F);
            if (hairRight != null) hairRight.zRot = -head.zRot + sway * 0.6F;
            if (beard != null) {
                beard.xRot = -0.1F - Math.max(0, head.xRot) - jaw.xRot * 0.8F;
                beard.zRot = -head.zRot + sway;
                beardEnd.zRot = sway;
            }
            if (braid != null) {
                braid.xRot = -Math.max(-0.3F, head.xRot);
                braid.zRot = -head.zRot + sway;
            }
            if (mantleBack != null) mantleBack.xRot = Math.max(0.05F, 0.28F * v + 0.04F * Mth.sin(age * 0.1F));
            if (noose != null) {
                noose.xRot = -lean;
                noose.zRot = sway;
            }
            if (skirtFront == null) return;
            skirtFront.xRot = Math.min(-lean, thigh - lean) * 0.9F;
            skirtBack.xRot = Math.max(-lean * 0.7F, 0.3F * v - lean * 0.5F);
        }

        /** How far it has fallen, 0..1. */
        static float fall(State s) {
            return Mth.clamp((s.deathTime - 1) / 14, 0, 1);
        }

        /** The end: the knees go, or it is thrown over, or it turns as it falls; all end on their back, limbs as they fell. */
        private void dead(State s, float f) {
            int how = s.seed % 3;
            float buckle = how == 0 ? Mth.sin(Math.min(1, f * 1.3F) * Mth.PI) : 0, w = Mth.smoothstep(f);
            float spreadR = 0.25F + (s.seed / 3 % 5) * 0.28F, spreadL = 0.25F + (s.seed / 15 % 5) * 0.28F;
            torso(Mth.lerp(w, 0.3F, 0) + 0.5F * buckle, how == 2 ? 0.6F * (1 - w) * f : 0, 0, 3 * buckle, 0.4F);
            head.setRotation(0.1F, (s.seed % 2 == 0 ? 0.9F : -0.8F) * w, 0.15F);
            bend(jaw, 0.55F);
            rightArm.setRotation(0.05F, 0, spreadR * w);
            leftArm.setRotation(0.05F, 0, -spreadL * w);
            bend(forearm[0], -0.5F * (s.seed % 4) * 0.5F);
            bend(forearm[1], -0.3F * (s.seed / 4 % 4) * 0.5F);
            leg(rightLeg, 0, -0.1F - 1.2F * buckle, 0.1F + 2.0F * buckle, 0.4F * w, 0.25F * w);
            leg(leftLeg, 1, -0.35F * w - 1.0F * buckle, 0.75F * w + 1.4F * buckle, 0.4F * w, -0.35F * w);
            bend(skirtFront, 0);
            bend(skirtBack, 0);
        }

        /** The legless one stays on its belly, head and arms going down. A body left lying ({@code laid}) is tipped onto its back by CarcassRenderer: turned back here. */
        private void slump(State s, float f, boolean laid) {
            float w = Mth.smoothstep(f), tip = laid ? Mth.HALF_PI : 0;
            torso(Mth.lerp(w, 1.36F, 1.46F) + tip, 0, 0, laid ? 0 : 9.5F, 1);
            head.setRotation(Mth.lerp(w, -0.35F, 0.25F), (s.seed % 2 == 0 ? 0.5F : -0.5F) * w, (s.seed % 2 == 0 ? 0.45F : -0.45F) * w);
            rightArm.setRotation(Mth.lerp(w, -2.05F, -1.75F), 0, Mth.lerp(w, 0.35F, 0.2F + (s.seed / 3 % 4) * 0.2F));
            leftArm.setRotation(Mth.lerp(w, -2.05F, -1.75F), 0, -Mth.lerp(w, 0.35F, 0.2F + (s.seed / 15 % 4) * 0.2F));
            bend(forearm[0], 0.45F - 0.4F * w);
            bend(forearm[1], 0.45F - 0.4F * w);
            bend(jaw, 0.4F);
            bend(skirtFront, 0.05F);
            bend(skirtBack, 0.1F);
            if (laid) for (ModelPart p : new ModelPart[] {head, rightArm, leftArm}) {
                Vector3f a = new Quaternionf().rotationX(tip).mul(new Quaternionf().rotationZYX(p.zRot, p.yRot, p.xRot)).getEulerAnglesZYX(new Vector3f());
                p.setRotation(a.x, a.y, a.z);
            }
        }

        private static float ease(float t, float over) {
            return Mth.smoothstep(Mth.clamp(t / over, 0, 1));
        }

        private static float ease2(float p, float from, float to) {
            return Mth.smoothstep(Mth.clamp((p - from) / (to - from), 0, 1));
        }

        private static float outCubic(float p) {
            return 1 - (1 - p) * (1 - p) * (1 - p);
        }
    }

    static final class Renderer extends MobRenderer<Zombie, State, Model> {
        private final Map<String, Model> models = new HashMap<>();
        private final Map<String, Identifier> skins = new HashMap<>();
        private final Map<String, RenderType> glows = new HashMap<>();

        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(layer("thrall"))), 0.5F);
            for (String body : BODIES.keySet()) {
                String file = "textures/entity/undead/draugr_" + body;
                models.put(body, new Model(context.bakeLayer(layer(body))));
                skins.put(body, Identifier.fromNamespaceAndPath(Mechanical.MODID, file + ".png"));
                glows.put(body, RenderTypes.eyes(Identifier.fromNamespaceAndPath(Mechanical.MODID, file + "_glow.png")));
            }
            addLayer(new CustomHeadLayer<>(this, context.getModelSet(), context.getPlayerSkinRenderCache(), CustomHeadLayer.Transforms.DEFAULT));
            addLayer(new ItemInHandLayer<>(this));
            addLayer(new HumanoidArmorLayer<>(this, ArmorModelSet.bake(ModelLayers.ZOMBIE_ARMOR, context.getModelSet(), Model::new), context.getEquipmentRenderer()));
            addLayer(new RenderLayer<State, Model>(this) { // the cold in its eyes goes out when it falls
                @Override
                public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State s, float yRot, float xRot) {
                    if (s.deathTime > 8 || s.isInvisible || CarcassRenderer.isCarcass(s) || CarcassRenderer.isHung(s)) return;
                    collector.order(1).submitModel(getParentModel(), s, pose, glows.get(s.body), light, OverlayTexture.NO_OVERLAY, s.outlineColor);
                }
            });
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public Identifier getTextureLocation(State state) {
            return skins.get(state.body);
        }

        @Override
        public void extractRenderState(Zombie zombie, State s, float partialTicks) {
            super.extractRenderState(zombie, s, partialTicks);
            HumanoidMobRenderer.extractHumanoidRenderState(zombie, s, partialTicks, itemModelResolver);
            s.rightArmPose = HumanoidMobRenderer.usesSpearPose(zombie.getItemHeldByArm(HumanoidArm.RIGHT), HumanoidArm.RIGHT, zombie) ? HumanoidModel.ArmPose.SPEAR : HumanoidModel.ArmPose.EMPTY;
            s.leftArmPose = HumanoidMobRenderer.usesSpearPose(zombie.getItemHeldByArm(HumanoidArm.LEFT), HumanoidArm.LEFT, zombie) ? HumanoidModel.ArmPose.SPEAR : HumanoidModel.ArmPose.EMPTY;
            s.isAggressive = zombie.isAggressive();
            s.isConverting = zombie.isUnderWaterConverting() || zombie instanceof ZombieVillager villager && villager.isConverting();
            s.body = body(zombie);
            if (zombie.getMainArm() == HumanoidArm.RIGHT && s.isAggressive && zombie.getMainHandItem().is(Items.TRIDENT)) s.rightArmPose = HumanoidModel.ArmPose.THROW_TRIDENT;
            s.seed = zombie.getUUID().hashCode() >>> 1;
            s.hurt = zombie.hurtTime > 0 && zombie.deathTime == 0 ? Math.max(0, zombie.hurtTime - partialTicks) / 10 : 0;
            Track t = TRACKS.computeIfAbsent(zombie, z -> new Track());
            if (zombie.getPose() != t.pose) {
                t.pose = zombie.getPose();
                t.from = zombie.tickCount;
            }
            for (int steps = Math.min(5, zombie.tickCount - t.seen); steps > 0; steps--) {
                t.chaseO = t.chase;
                t.chase = Mth.approach(t.chase, s.isAggressive ? 1 : 0, 0.08F);
            }
            t.seen = zombie.tickCount;
            if (zombie.isAlive()) t.crawler = s.pose == Pose.SITTING; // the dying keep what they were
            s.crawler = t.crawler || DraugrGoals.isCrawler(zombie); // a carcass's copy knows its tags
            if (s.swingAnimation > 0 && t.swing == 0) t.blows++;
            t.swing = s.swingAnimation;
            s.since = zombie.tickCount - t.from + partialTicks;
            s.chase = Mth.lerp(partialTicks, t.chaseO, t.chase);
            s.blow = s.swingAnimation > 0 && t.chase == 0 ? 2 : (t.blows + s.seed) % 3;
        }

        @Override
        protected boolean isShaking(State s) {
            return super.isShaking(s) || s.isConverting;
        }

        @Override
        public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            model = models.get(s.body);
            super.submit(s, pose, collector, camera);
        }

        /** Over on its back, to lie where and as its body is left lying (CarcassRenderer). */
        @Override
        protected void setupRotations(State s, PoseStack pose, float bodyRot, float entityScale) {
            float death = s.deathTime;
            s.deathTime = 0;
            super.setupRotations(s, pose, bodyRot, entityScale);
            s.deathTime = death;
            if (s.swimAmount > 0) pose.rotateAround(Axis.XP.rotationDegrees(Mth.lerp(s.swimAmount, 0, -10 - s.xRot)), 0, s.boundingBoxHeight / 2 / entityScale, 0);
            if (death <= 0 || s.crawler) return;
            float f = Model.fall(s);
            float over = s.seed % 3 == 0 ? Mth.clamp((f - 0.3F) / 0.7F, 0, 1) : f;
            over *= over;
            pose.translate(0, 0.12F * over, -s.boundingBoxHeight / 2 * over);
            pose.rotateDegrees(Axis.XP, 90 * over);
        }
    }

    private DraugrClient() {}
}
