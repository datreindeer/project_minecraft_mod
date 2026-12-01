package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.client.CorruptClient;
import com.mechanical.people.CorruptWatcher;
import com.mechanical.people.StoneWatcher;
import com.mechanical.people.StoneWatchers;
import com.mechanical.worldgen.Waystones;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** The Stone Watchers on the client: the renderer (a skin and a full-bright glow per waystone look) and the rune sparks. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class StoneWatcherClient {
    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/stone_watcher/" + name + ".png");
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(StoneWatchers.STONE_WATCHER.get(), Renderer::new);
        event.<StoneWatcher>registerEntityRenderer((net.minecraft.world.entity.EntityType) StoneWatchers.LOST_WATCHER.get(), Renderer::new);
        event.<StoneWatcher>registerEntityRenderer(StoneWatchers.CORRUPT_WATCHER.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(StoneWatcherModel.LAYER, StoneWatcherGeometry::watcher);
        event.registerLayerDefinition(WardenModel.LAYER, WardenGeometry::warden);
    }

    @SubscribeEvent
    static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(StoneWatchers.RUNE_MOTE.get(), RuneParticle::mote);
        event.registerSpriteSet(StoneWatchers.RUNE_ORBIT.get(), RuneParticle::orbit);
    }

    private static final class Renderer extends MobRenderer<StoneWatcher, StoneWatcherModel.State, StoneWatcherModel> {
        /** A skin per waystone look, then the Warden's per look. The corrupt ring wears the plain ones. */
        private static final String[] SKIN_NAMES = java.util.stream.Stream.concat(
                java.util.Arrays.stream(Waystones.Look.values()).map(Waystones.Look::getSerializedName),
                java.util.Arrays.stream(Waystones.Look.values()).map(l -> "warden_" + l.getSerializedName())).toArray(String[]::new);
        private static final Identifier[] SKINS = new Identifier[SKIN_NAMES.length];

        private final StoneWatcherModel plain, wardenModel;

        Renderer(EntityRendererProvider.Context context) {
            super(context, new StoneWatcherModel(context.bakeLayer(StoneWatcherModel.LAYER)), 0.45F);
            plain = model;
            wardenModel = new WardenModel(context.bakeLayer(WardenModel.LAYER));
            RenderType[] glows = new RenderType[SKINS.length];
            for (int i = 0; i < SKIN_NAMES.length; i++) {
                SKINS[i] = tex(SKIN_NAMES[i]);
                glows[i] = RenderTypes.eyes(tex(SKIN_NAMES[i] + "_glow"));
            }
            addLayer(new EyesLayer<StoneWatcherModel.State, StoneWatcherModel>(this) {
                @Override
                public RenderType renderType() {
                    return glows[0];
                }

                @Override
                public void submit(PoseStack pose, SubmitNodeCollector collector, int light, StoneWatcherModel.State state, float yRot, float xRot) {
                    collector.order(1).submitModel(getParentModel(), state, pose, glows[state.look], light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                }
            });
        }

        @Override
        public StoneWatcherModel.State createRenderState() {
            return new StoneWatcherModel.State();
        }

        @Override
        public void extractRenderState(StoneWatcher watcher, StoneWatcherModel.State state, float partialTicks) {
            super.extractRenderState(watcher, state, partialTicks);
            state.kneeling = watcher instanceof com.mechanical.people.LostWatcher;
            state.look = watcher.look().ordinal();
            // up over the first 12 ticks, down over the last 12
            int left = watcher.casting();
            float up = left <= 0 ? 0 : Math.min(1.0F, Math.min(StoneWatcher.CAST_TICKS - left + partialTicks, left - partialTicks) / 12.0F);
            state.cast = Mth.clamp(up * up * (3 - 2 * up), 0.0F, 1.0F);
            state.beams.clear();
            state.warden = false;
            if (watcher instanceof CorruptWatcher corrupt) {
                state.warden = corrupt.leader();
                if (state.warden) state.look += Waystones.Look.values().length;
                state.magic = corrupt.magic();
                state.pale = corrupt.pale();
                state.meet = state.warden ? 1 : CorruptWatcher.tug(corrupt.seat(), corrupt.level().getGameTime() + (double) partialTicks);
                Vec3 at = corrupt.getPosition(partialTicks);
                if (!state.warden) // its magic, into its own side of the stone
                    state.beams.add(CorruptWatcher.beamEnd(corrupt.stone(), at).subtract(at));
                else if (corrupt.level().getEntity(corrupt.draining()) instanceof net.minecraft.world.entity.player.Player p)
                    state.beams.add(p.getPosition(partialTicks).add(0, 1.1, 0).subtract(at));
            }
        }

        @Override
        public void submit(StoneWatcherModel.State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            model = state.warden ? wardenModel : plain;
            super.submit(state, pose, collector, camera);
            for (Vec3 to : state.beams) {
                Vec3 side = new Vec3(-to.z, 0, to.x).normalize().scale(0.55);
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 hand = side.scale(state.warden ? s * 1.2 : s).add(0, state.warden ? 2.5 : 2.05, 0);
                    CorruptClient.bolt(pose, collector, hand, to, state.warden ? 0.34F : 0.16F, to.hashCode() * 31L + s,
                            state.warden ? 0.1F : 0.065F, state.ageInTicks, state.meet, state.pale, state.magic);
                }
            }
        }

        @Override
        protected void scale(StoneWatcherModel.State state, PoseStack pose) {
            if (state.warden) pose.scale(1.28F, 1.28F, 1.28F);
        }

        /** The corrupt ring's beams reach far past the Watcher's own box. */
        @Override
        protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(StoneWatcher watcher, float partialTicks) {
            return watcher instanceof CorruptWatcher ? watcher.getBoundingBox().inflate(13, 12, 13) : super.getBoundingBoxForCulling(watcher, partialTicks);
        }

        @Override
        public Identifier getTextureLocation(StoneWatcherModel.State state) {
            return SKINS[state.look];
        }
    }

    private StoneWatcherClient() {}
}
