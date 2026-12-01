package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.client.CorruptClient;
import com.mechanical.people.CorruptWatcher;
import com.mechanical.people.RiftWretch;
import com.mechanical.people.StoneWatchers;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Rift Wretch's renderer, held by a Warden or loose (rift/RiftFlyer). The corrupt Watchers use the Watcher's own (StoneWatcherClient), which draws their beams. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CorruptEntityClient {
    private static final Identifier SKIN = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/rift_wretch.png");
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/rift_wretch_glow.png");

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(StoneWatchers.RIFT_WRETCH.get(), Wretch::new);
        event.registerEntityRenderer(com.mechanical.rift.RiftCreatures.FREE_WRETCH.get(), Wretch::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(RiftWretchModel.LAYER, RiftWretchGeometry::wretch);
    }

    /** The Warden's hands, from where he stands. */
    static Vec3 hands(CorruptWatcher w, float partialTicks) {
        return w.getPosition(partialTicks).add(0, 2.2, 0);
    }

    private static final class Wretch extends MobRenderer<net.minecraft.world.entity.Mob, RiftWretchModel.State, RiftWretchModel> {
        Wretch(EntityRendererProvider.Context context) {
            super(context, new RiftWretchModel(context.bakeLayer(RiftWretchModel.LAYER)), 0.3F);
            RenderType glow = RenderTypes.eyes(GLOW);
            addLayer(new EyesLayer<RiftWretchModel.State, RiftWretchModel>(this) {
                @Override
                public RenderType renderType() {
                    return glow;
                }
            });
        }

        @Override
        public RiftWretchModel.State createRenderState() {
            return new RiftWretchModel.State();
        }

        @Override
        public void extractRenderState(net.minecraft.world.entity.Mob mob, RiftWretchModel.State state, float partialTicks) {
            super.extractRenderState(mob, state, partialTicks);
            state.beam = null;
            state.free = !(mob instanceof RiftWretch);
            state.drained = state.free ? 0 : 1.0F - mob.getHealth() / mob.getMaxHealth();
            if (!(mob instanceof RiftWretch wretch)) return;
            Entity captor = wretch.level().getEntity(wretch.captor());
            if (captor instanceof CorruptWatcher w && wretch.tickCount > RiftWretch.FREE_TICKS) {
                state.beam = hands(w, partialTicks).subtract(wretch.getPosition(partialTicks));
                state.magic = w.magic();
                state.pale = w.pale();
            }
        }

        @Override
        public void submit(RiftWretchModel.State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            super.submit(state, pose, collector, camera);
            if (state.beam == null) return;
            // two bolts hold it, one from each of the Warden's hands, thickening as the life runs out
            Vec3 chest = new Vec3(0, 0.45, 0), side = new Vec3(-state.beam.z, 0, state.beam.x).normalize().scale(0.45);
            for (int s = -1; s <= 1; s += 2)
                CorruptClient.bolt(pose, collector, state.beam.add(side.scale(s)), chest, 0.22F, state.beam.hashCode() * 31L + s,
                        0.05F + 0.05F * state.drained, state.ageInTicks, 1, state.pale, state.magic);
        }

        @Override
        protected void scale(RiftWretchModel.State state, PoseStack pose) {
            // it swells and shudders before it bursts
            float over = Math.max(0, state.drained - 0.75F) * 4;
            float s = (state.free ? 1.25F : 0.8F) + over * 0.3F * (1 + (float) Math.sin(state.ageInTicks * 2.2F) * 0.35F);
            pose.scale(s, s, s);
        }

        @Override
        public Identifier getTextureLocation(RiftWretchModel.State state) {
            return SKIN;
        }
    }

    private CorruptEntityClient() {}
}
