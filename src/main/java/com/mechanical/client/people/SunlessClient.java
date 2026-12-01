package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.rift.RiftBoss;
import com.mechanical.rift.RiftCreatures;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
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
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/rift/sunless_one_glow.png");
    /** Drawn this much bigger than its boxes: some six blocks tall. */
    private static final float SIZE = 1.45F;
    private static final int RAYS = 16;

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
    }

    private static final class Model extends EntityModel<State> {
        private final ModelPart body, skirt, tatter, cape, capeEnd, head, corona, rightArm, leftArm, rightFore, leftFore;
        private final ModelPart[] rays = new ModelPart[RAYS];

        Model(ModelPart root) {
            super(root, RenderTypes::entityCutout);
            body = root.getChild("body");
            skirt = body.getChild("skirt");
            tatter = skirt.getChild("tatter");
            cape = body.getChild("cape");
            capeEnd = cape.getChild("cape_end");
            head = body.getChild("neck").getChild("head");
            corona = head.getChild("corona");
            rightArm = body.getChild("right_arm");
            leftArm = body.getChild("left_arm");
            rightFore = rightArm.getChild("right_fore");
            leftFore = leftArm.getChild("left_fore");
            for (int i = 0; i < RAYS; i++) rays[i] = corona.getChild("ray" + i);
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks, cast = s.casting, speed = Math.min(1.0F, s.walkAnimationSpeed), fury = s.phase - 1;
            body.y += Mth.sin(t * 0.05F) * 1.6F;
            body.xRot += 0.1F * speed - 0.2F * cast;
            head.yRot = Mth.clamp(s.yRot, -45.0F, 45.0F) * Mth.DEG_TO_RAD;
            head.xRot = s.xRot * Mth.DEG_TO_RAD * 0.5F;
            head.zRot = Mth.sin(t * 0.031F) * 0.06F;
            // the crown of flame turns, faster and wilder with every phase, and stands out when he gathers light
            corona.zRot = t * (0.012F + 0.02F * fury) + cast * t * 0.05F;
            for (int i = 0; i < RAYS; i++)
                rays[i].yScale = 1.0F + 0.16F * Mth.sin(t * (0.19F + 0.07F * fury) + i * 2.4F) + 0.45F * cast + 0.1F * fury;
            float blow = Mth.sin(s.attack * Mth.PI);
            rightArm.xRot += Mth.sin(t * 0.06F) * 0.08F - blow * 2.0F - cast * 1.25F + Mth.cos(s.walkAnimationPos * 0.4F) * 0.3F * speed;
            leftArm.xRot += -Mth.sin(t * 0.06F) * 0.08F - cast * 1.25F - Mth.cos(s.walkAnimationPos * 0.4F) * 0.3F * speed;
            rightArm.zRot += 0.55F * cast;
            leftArm.zRot -= 0.55F * cast;
            rightFore.xRot -= 0.5F * cast + blow * 0.4F;
            leftFore.xRot -= 0.5F * cast;
            skirt.xRot += Mth.sin(t * 0.045F) * 0.05F + 0.15F * speed;
            tatter.xRot += Mth.sin(t * 0.045F - 1.0F) * 0.08F + 0.2F * speed;
            cape.xRot += Mth.sin(t * 0.06F) * 0.07F + 0.3F * speed + 0.35F * cast;
            capeEnd.xRot += Mth.sin(t * 0.06F - 1.3F) * 0.14F + 0.2F * cast;
        }
    }

    private static final class Renderer extends MobRenderer<RiftBoss, State, Model> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(LAYER)), 1.8F);
            RenderType glow = RenderTypes.eyes(GLOW);
            addLayer(new EyesLayer<State, Model>(this) {
                @Override
                public RenderType renderType() {
                    return glow;
                }
            });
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
