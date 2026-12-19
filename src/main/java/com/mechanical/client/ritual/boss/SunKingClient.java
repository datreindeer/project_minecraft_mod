package com.mechanical.client.ritual.boss;

import com.mechanical.Mechanical;
import com.mechanical.ritual.boss.SunKingEntities;
import com.mechanical.ritual.boss.SunKingHazard;
import com.mechanical.ritual.boss.SunScouredKing;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HuskRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.SilverfishRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Sun-Scoured King on the client (ritual.boss.SunScouredKing): one model for all five levels, grown by the level and
 * showing the level's extras (the sarcophagus and bindings of Level I-II, the streamers of IV+, the sun orbs and the
 * golden-white skin of V), posed for each tell. Also his Scarabs and Mummies (vanilla bodies, own skins), his glass shards
 * (the Dune Glass item in flight) and the sand on the floor (dunes, burial mounds). Geometry and skins: scripts/gen_sun_king.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class SunKingClient {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(id("sun_scoured_king"), "main");
    private static final Identifier SKIN = id("textures/entity/ritual/sun_scoured_king.png"), SKIN_TRUE = id("textures/entity/ritual/sun_scoured_king_true.png"),
            GLOW = id("textures/entity/ritual/sun_scoured_king_glow.png"), GLOW_TRUE = id("textures/entity/ritual/sun_scoured_king_true_glow.png"),
            SCARAB = id("textures/entity/ritual/sun_king_scarab.png"), MUMMY = id("textures/entity/ritual/sun_king_mummy.png");

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, path);
    }

    static class State extends LivingEntityRenderState {
        int level = 1, action;
        float progress, size = 1, sarcYaw;
    }

    static class Model extends EntityModel<State> {
        private final ModelPart body, head, backStrips, bindings, sarcophagus, rightLeg, leftLeg;
        private final ModelPart[] arm = new ModelPart[2], fore = new ModelPart[2], orb = new ModelPart[2], streamer = new ModelPart[2];

        Model(ModelPart root) {
            super(root);
            body = root.getChild("body");
            head = body.getChild("head");
            backStrips = body.getChild("back_strips");
            bindings = body.getChild("bindings");
            sarcophagus = root.getChild("sarcophagus");
            rightLeg = root.getChild("right_leg");
            leftLeg = root.getChild("left_leg");
            for (int i = 0; i < 2; i++) { // 0 right, 1 left
                String side = i == 0 ? "right" : "left";
                arm[i] = body.getChild(side + "_arm");
                fore[i] = arm[i].getChild(side + "_forearm");
                orb[i] = fore[i].getChild(side + "_orb");
                streamer[i] = fore[i].getChild(side + "_streamer");
            }
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            int lvl = s.level, a = s.action;
            float t = s.ageInTicks, p = s.progress;
            sarcophagus.visible = lvl <= 2;
            sarcophagus.yRot = s.sarcYaw;
            bindings.visible = lvl == 1;
            streamer[0].visible = streamer[1].visible = lvl >= 4;
            orb[1].visible = lvl == 5;
            orb[0].visible = lvl == 5 || a == SunScouredKing.SHARDS_TELL || a == SunScouredKing.SHARDS;
            float breathe = Mth.sin(t * 0.07F);
            head.yRot = Mth.clamp(s.yRot, -40, 40) * Mth.DEG_TO_RAD;
            head.xRot = s.xRot * Mth.DEG_TO_RAD * 0.5F;
            body.xRot = 0.03F * breathe;
            backStrips.xRot += 0.06F * Mth.sin(t * 0.09F) + (lvl >= 4 ? 0.25F : 0);
            for (int i = 0; i < 2; i++) {
                float sg = i == 0 ? 1 : -1; // zRot outwards: + for the right arm
                streamer[i].xRot += 0.25F * Mth.sin(t * 0.21F + i * 1.7F);
                streamer[i].yRot = sg * 0.25F * Mth.sin(t * 0.13F + i);
                arm[i].xRot = -0.12F + 0.04F * breathe;
                arm[i].zRot = sg * 0.1F;
                fore[i].xRot = -0.3F;
            }
            if (lvl == 1) { // sealed: arms crossed on the chest under the bindings
                arm[0].xRot = arm[1].xRot = -0.6F;
                arm[0].zRot = 0.15F;
                arm[1].zRot = -0.15F;
                fore[0].xRot = -1.75F;
                fore[0].yRot = -1.3F;
                fore[1].xRot = -1.95F;
                fore[1].yRot = 1.3F;
                head.xRot += 0.15F;
                if (a == SunScouredKing.BURST_TELL) { // straining against the linen, head thrown back
                    float e = ease(p);
                    head.xRot -= 0.6F * e;
                    body.zRot = Mth.sin(t * 2.1F) * 0.04F * e;
                    body.xRot -= 0.12F * e;
                } else if (a == SunScouredKing.BURST) {
                    body.xRot += 0.15F * (1 - p);
                }
                return;
            }
            if (lvl >= 4 && a == SunScouredKing.IDLE) { // the stride; the right arm reaching out before him
                float sw = Mth.cos(s.walkAnimationPos * 0.55F) * 0.75F * Math.min(1, s.walkAnimationSpeed);
                rightLeg.xRot = sw;
                leftLeg.xRot = -sw;
                arm[0].xRot = -1.25F - 0.1F * sw;
                fore[0].xRot = -0.25F;
                arm[1].xRot = sw * 0.6F;
                body.xRot += 0.1F;
            }
            switch (a) {
                case SunScouredKing.BURST_TELL -> { // arms spread wide, the chest thrown open: the sand flows into him
                    float e = ease(p);
                    for (int i = 0; i < 2; i++) {
                        float sg = i == 0 ? 1 : -1;
                        arm[i].zRot = sg * (0.1F + 1.25F * e);
                        arm[i].xRot = -0.3F * e;
                        fore[i].xRot = -0.3F - 0.4F * e;
                    }
                    body.xRot -= 0.25F * e;
                    head.xRot -= 0.45F * e;
                    body.zRot = Mth.sin(t * 1.7F) * 0.025F * e;
                }
                case SunScouredKing.BURST -> { // thrust down and out, leaning in
                    float e = 1 - ease(p);
                    for (int i = 0; i < 2; i++) {
                        float sg = i == 0 ? 1 : -1;
                        arm[i].zRot = sg * (0.1F + 0.6F * e);
                        arm[i].xRot = -0.6F * e;
                        fore[i].xRot = -0.1F;
                    }
                    body.xRot += 0.3F * e;
                }
                case SunScouredKing.SHARDS_TELL -> { // the right hand drawn back over the shoulder, glowing
                    float e = ease(p);
                    arm[0].xRot = -0.12F - 2.5F * e;
                    arm[0].zRot = 0.1F - 0.45F * e; // raised, minus is outward: past the crown, not through it
                    fore[0].xRot = -0.3F - 0.5F * e;
                    body.yRot = 0.3F * e;
                    arm[1].xRot = -0.9F * e;
                }
                case SunScouredKing.SHARDS -> { // the sweep: arm flung forward, twice
                    float sweep = ease(Math.min(1, (p % 0.45F) / 0.2F));
                    arm[0].xRot = -2.6F + 1.3F * sweep;
                    arm[0].yRot = 0.6F * sweep;
                    arm[0].zRot = -0.3F * (1 - sweep);
                    fore[0].xRot = -0.2F;
                    body.yRot = 0.3F - 0.55F * sweep;
                    arm[1].xRot = -0.6F;
                }
                case SunScouredKing.SUMMON, SunScouredKing.CALL -> { // both hands held out over the sand, calling it up
                    float e = ease(Math.min(1, p * 2.5F));
                    for (int i = 0; i < 2; i++) {
                        arm[i].xRot = -1.35F * e + Mth.sin(t * 0.6F + i * 3.1F) * 0.12F * e;
                        fore[i].xRot = -0.15F;
                    }
                    head.xRot += 0.35F * e;
                    body.xRot += 0.15F * e;
                }
                case SunScouredKing.BURIAL_TELL -> { // points at them, then the fist closes and drags down
                    float point = ease(Math.min(1, p * 3)), drag = p > 0.75F ? ease((p - 0.75F) / 0.25F) : 0;
                    arm[0].xRot = -1.6F * point + 1.0F * drag;
                    arm[0].yRot = -0.15F;
                    fore[0].xRot = -0.1F;
                    body.xRot += 0.2F * drag;
                    head.xRot += 0.2F * drag;
                }
                case SunScouredKing.SUNFALL_LOCK, SunScouredKing.SUNFALL, SunScouredKing.ROAR -> { // both arms to the sky
                    float e = a == SunScouredKing.SUNFALL ? 1 : ease(Math.min(1, p * 1.6F));
                    for (int i = 0; i < 2; i++) {
                        float sg = i == 0 ? 1 : -1;
                        arm[i].xRot = -2.85F * e;
                        arm[i].zRot = sg * (0.1F - (0.1F + (a == SunScouredKing.ROAR ? 0.7F : 0.4F)) * e); // raised, minus is outward: the hands open wide over the crown, not across the face
                        fore[i].xRot = -0.2F;
                    }
                    head.xRot -= 0.45F * e;
                    body.xRot -= 0.15F * e;
                    if (a != SunScouredKing.SUNFALL_LOCK) body.zRot = Mth.sin(t * 1.3F) * 0.03F;
                }
                default -> {}
            }
        }

        private static float ease(float x) {
            x = Mth.clamp(x, 0, 1);
            return x * x * (3 - 2 * x);
        }
    }

    static class Renderer extends MobRenderer<SunScouredKing, State, Model> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(LAYER)), 0.5F);
            addLayer(new RenderLayer<>(this) {
                @Override
                public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State s, float yRot, float xRot) {
                    collector.order(1).submitModel(getParentModel(), s, pose, RenderTypes.eyes(s.level == 5 ? GLOW_TRUE : GLOW), light,
                            OverlayTexture.NO_OVERLAY, s.outlineColor);
                }
            });
        }

        @Override
        public Identifier getTextureLocation(State s) {
            return s.level == 5 ? SKIN_TRUE : SKIN;
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public void extractRenderState(SunScouredKing king, State s, float partial) {
            super.extractRenderState(king, s, partial);
            s.level = king.ritualLevel();
            s.size = SunScouredKing.sizeFor(s.level);
            s.action = king.action();
            s.progress = king.actionProgress(partial);
            s.sarcYaw = Mth.wrapDegrees(king.homeYaw() - s.bodyRot) * Mth.DEG_TO_RAD; // the sarcophagus keeps its place as he turns
        }

        @Override
        protected void scale(State s, PoseStack pose) {
            pose.scale(s.size, s.size, s.size);
        }

        @Override
        protected float getShadowRadius(State s) {
            return super.getShadowRadius(s) * s.size;
        }

        /** His crown and the sarcophagus reach well above his box. */
        @Override
        protected boolean affectedByCulling(SunScouredKing king) {
            return false;
        }
    }

    static class HazardState extends EntityRenderState {
        final MovingBlockRenderState block = new MovingBlockRenderState();
        int kind;
        float seed;
    }

    /** Dunes: low drifts of sand, uneven; a burial mound: a heap round the buried one's legs. Whirls are only their dust. */
    static class HazardRenderer extends EntityRenderer<SunKingHazard, HazardState> {
        HazardRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public HazardState createRenderState() {
            return new HazardState();
        }

        @Override
        protected boolean affectedByCulling(SunKingHazard hazard) {
            return false;
        }

        @Override
        public void extractRenderState(SunKingHazard hazard, HazardState s, float partial) {
            super.extractRenderState(hazard, s, partial);
            s.kind = hazard.kind();
            s.seed = hazard.getId() * 0.731F;
            s.block.blockState = Blocks.SAND.defaultBlockState();
            s.block.blockPos = hazard.blockPosition().above();
            s.block.randomSeedPos = hazard.blockPosition();
            if (hazard.level() instanceof ClientLevel level) {
                s.block.biome = level.getBiome(hazard.blockPosition());
                s.block.cardinalLighting = level.cardinalLighting();
                s.block.lightEngine = level.getLightEngine();
            }
        }

        @Override
        public void submit(HazardState s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            if (s.kind == SunKingHazard.DUNE) {
                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                    if (x * x + z * z > 6) continue;
                    float hgt = 0.06F + 0.16F * (0.5F + 0.5F * Mth.sin(x * 1.7F + z * 0.9F + s.seed)) * (1 - (x * x + z * z) / 8F);
                    heap(s, pose, collector, x - 0.5F, z - 0.5F, 1, hgt);
                }
            } else if (s.kind == SunKingHazard.MOUND) {
                heap(s, pose, collector, -0.7F, -0.7F, 1.4F, 0.75F);
                heap(s, pose, collector, -0.45F, -0.45F, 0.9F, 1.05F);
            }
            super.submit(s, pose, collector, camera);
        }

        private static void heap(HazardState s, PoseStack pose, SubmitNodeCollector collector, float x, float z, float w, float hgt) {
            pose.pushPose();
            pose.translate(x, -0.02F, z);
            pose.scale(w, hgt, w);
            collector.submitMovingBlock(pose, s.block, s.outlineColor);
            pose.popPose();
        }
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SunKingEntities.KING.get(), Renderer::new);
        event.registerEntityRenderer(SunKingEntities.SCARAB.get(), c -> new SilverfishRenderer(c) {
            @Override
            public Identifier getTextureLocation(LivingEntityRenderState s) {
                return SCARAB;
            }
        });
        event.registerEntityRenderer(SunKingEntities.MUMMY.get(), c -> new HuskRenderer(c) {
            @Override
            public Identifier getTextureLocation(ZombieRenderState s) {
                return MUMMY;
            }
        });
        event.registerEntityRenderer(SunKingEntities.SHARD.get(), c -> new ThrownItemRenderer<>(c, 1.0F, true));
        event.registerEntityRenderer(SunKingEntities.HAZARD.get(), HazardRenderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, SunKingGeometry::create);
    }

    private SunKingClient() {}
}
