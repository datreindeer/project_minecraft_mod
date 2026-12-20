package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.rift.RiftBoss;
import com.mechanical.rift.RiftCreatures;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Sunless One on screen (boxes and skin: scripts/gen_rift_boss.py). */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class SunlessClient {
    private static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "sunless_one"), "main");
    private static final Identifier SKIN = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/rift/sunless_one.png");
    /** Glow layers, the n-th shown from phase n on: its fires, the seams of its armour, the eclipse on its cape. */
    private static final String[] GLOWS = {"glow", "fury", "wrath"};
    /** Drawn this much bigger than its boxes (painted two texels a pixel): some six blocks tall. */
    private static final float SIZE = 2.0F;
    private static final int RAYS = 12;
    /** How far the lids stand back from shut: at rest, and when it stares (scripts/gen_rift_boss.py OPEN, WIDE). */
    private static final float OPEN = 0.87F, WIDE = 1.25F;

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, SunlessGeometry::sunless);
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(RiftCreatures.SUNLESS.get(), Renderer::new);
    }

    public static class State extends LivingEntityRenderState {
        public int phase = 1;
        public float attack, casting;
        /** 0 the eye open, 1 shut: phase 3 while nothing can hurt him, and a blink now and then. */
        public float shut;
    }

    private static final class Model extends EntityModel<State> {
        private final ModelPart body, heart, skirt, tatter, tabard, cape, capeEnd, neck, head, lidUpper, lidLower, corona, halo;
        private final ModelPart rightArm, leftArm, rightFore, leftFore, rightClaws, leftClaws, rightChain, leftChain;
        private final ModelPart[] rays = new ModelPart[RAYS], flares = new ModelPart[RAYS];

        Model(ModelPart root) {
            super(root, RenderTypes::entityCutout);
            body = root.getChild("body");
            heart = body.getChild("heart");
            skirt = body.getChild("skirt");
            tatter = skirt.getChild("tatter");
            tabard = body.getChild("tabard");
            cape = body.getChild("cape");
            capeEnd = cape.getChild("cape_end");
            neck = body.getChild("neck");
            head = neck.getChild("head");
            lidUpper = head.getChild("lid_upper");
            lidLower = head.getChild("lid_lower");
            corona = head.getChild("corona");
            halo = head.getChild("halo");
            rightArm = body.getChild("right_arm");
            leftArm = body.getChild("left_arm");
            rightFore = rightArm.getChild("right_fore");
            leftFore = leftArm.getChild("left_fore");
            rightClaws = rightFore.getChild("right_claws");
            leftClaws = leftFore.getChild("left_claws");
            rightChain = rightFore.getChild("right_chain");
            leftChain = leftFore.getChild("left_chain");
            for (int i = 0; i < RAYS; i++) {
                rays[i] = corona.getChild("ray" + i);
                flares[i] = halo.getChild("flare" + i);
            }
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks, cast = s.casting, speed = Math.min(1.0F, s.walkAnimationSpeed), fury = s.phase - 1;
            float lean = 0.1F * speed - 0.2F * cast;
            body.y += Mth.sin(t * 0.05F);
            body.xRot += lean;
            float beat = 1.0F + 0.07F * Mth.sin(t * (0.16F + 0.09F * fury)) + 0.22F * cast;
            heart.xScale = heart.yScale = heart.zScale = beat;
            // the eye stays level over a leaning body, and looks where he looks
            neck.xRot -= lean * 0.5F;
            head.yRot = Mth.clamp(s.yRot, -45.0F, 45.0F) * Mth.DEG_TO_RAD;
            head.xRot = s.xRot * Mth.DEG_TO_RAD * 0.5F - lean * 0.5F;
            head.zRot = Mth.sin(t * 0.031F) * 0.06F;
            float open = Mth.lerp(s.shut, OPEN + (WIDE - OPEN) * cast, 0.0F);
            lidUpper.xRot = -open;
            lidLower.xRot = open;
            // the crown of flame turns, faster and wilder with every phase, stands out when he gathers light and
            // sinks while the eye is shut
            corona.zRot = t * (0.012F + 0.02F * fury) + cast * t * 0.05F;
            halo.zRot = -t * (0.02F + 0.02F * fury);
            for (int i = 0; i < RAYS; i++) {
                float flick = Mth.sin(t * (0.19F + 0.07F * fury) + i * 2.4F);
                rays[i].yScale = 1.0F + 0.16F * flick + 0.45F * cast + 0.1F * fury - 0.4F * s.shut;
                flares[i].yScale = 1.0F - 0.2F * flick + 0.3F * cast - 0.3F * s.shut;
            }
            float blow = Mth.sin(s.attack * Mth.PI), swing = Mth.cos(s.walkAnimationPos * 0.4F) * 0.3F * speed;
            rightArm.xRot += Mth.sin(t * 0.06F) * 0.08F - blow * 2.0F - cast * 1.25F + swing;
            leftArm.xRot += -Mth.sin(t * 0.06F) * 0.08F - cast * 1.25F - swing;
            rightArm.zRot += 0.55F * cast;
            leftArm.zRot -= 0.55F * cast;
            rightFore.xRot -= 0.5F * cast + blow * 0.4F;
            leftFore.xRot -= 0.5F * cast;
            // the claws spread when he gathers light or strikes; the broken chains hang straight down whatever the arm does
            rightClaws.xRot += 0.5F * cast + 0.4F * blow;
            leftClaws.xRot += 0.5F * cast;
            hang(rightChain, rightArm, rightFore, t);
            hang(leftChain, leftArm, leftFore, t + 40.0F);
            // the robe hangs straight under him and trails when he moves
            skirt.xRot += -lean + Mth.sin(t * 0.045F) * 0.05F + 0.15F * speed;
            tatter.xRot += Mth.sin(t * 0.045F - 1.0F) * 0.08F + 0.2F * speed;
            tabard.xRot += -lean + Mth.sin(t * 0.05F + 0.6F) * 0.06F + 0.1F * speed;
            cape.xRot += Mth.sin(t * 0.06F) * 0.07F + 0.3F * speed + 0.35F * cast;
            capeEnd.xRot += Mth.sin(t * 0.06F - 1.3F) * 0.14F + 0.2F * cast;
        }

        private void hang(ModelPart chain, ModelPart arm, ModelPart fore, float t) {
            chain.xRot = -(body.xRot + arm.xRot + fore.xRot) + Mth.sin(t * 0.07F) * 0.1F;
            chain.zRot = -arm.zRot;
        }
    }

    private static final class Renderer extends MobRenderer<RiftBoss, State, Model> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(LAYER)), 1.8F);
            for (int i = 0; i < GLOWS.length; i++) {
                int from = i + 1;
                RenderType glow = RenderTypes.eyes(
                        Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/rift/sunless_one_" + GLOWS[i] + ".png"));
                addLayer(new EyesLayer<State, Model>(this) {
                    @Override
                    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State state, float yRot, float xRot) {
                        if (state.phase >= from) super.submit(pose, collector, light, state, yRot, xRot);
                    }

                    @Override
                    public RenderType renderType() {
                        return glow;
                    }
                });
            }
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public void extractRenderState(RiftBoss boss, State state, float partialTicks) {
            super.extractRenderState(boss, state, partialTicks);
            state.phase = boss.phase();
            state.attack = boss.getSwingAnimation(partialTicks);
            state.casting = Mth.clamp(boss.casting() / 14.0F, 0, 1);
            float blink = state.ageInTicks % 170.0F;
            state.shut = state.phase < 3 ? (blink < 6.0F && boss.casting() == 0 ? Mth.sin(blink / 6.0F * Mth.PI) : 0.0F)
                    : boss.casting() == 0 ? 1.0F : Mth.clamp(1.0F - (RiftBoss.CHARGE_TICKS - boss.casting() + partialTicks) / 8.0F, 0, 1);
        }

        @Override
        protected void scale(State state, PoseStack pose) {
            pose.scale(SIZE, SIZE, SIZE);
        }

        @Override
        public Identifier getTextureLocation(State state) {
            return SKIN;
        }
    }

    private SunlessClient() {}
}
