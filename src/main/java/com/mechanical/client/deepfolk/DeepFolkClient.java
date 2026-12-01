package com.mechanical.client.deepfolk;

import java.util.function.Predicate;

import com.mechanical.Mechanical;
import com.mechanical.client.deepfolk.DeepFolkModel.Kind;
import com.mechanical.deepfolk.DeepFolk;
import com.mechanical.deepfolk.Dwarf;
import com.mechanical.deepfolk.Muspel;
import com.mechanical.deepfolk.Surt;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The deep folk on the client (deepfolk.DeepFolk): each its own model ({@link DeepFolkModel}) and skin, with full-bright
 * glow layers: the Dwarf's helmet lamp, the Muspel's cracks, eyes and flames, Surt's eyes, cracks, beard and crown, and
 * his blade alight in his second phase. Muspels and Surt are drawn as bright as fire whatever the light.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class DeepFolkClient {
    static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/deepfolk/" + name + ".png");
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(DeepFolk.DWARF.get(), c -> new FolkRenderer<Dwarf>(c, Kind.DWARF, "dwarf", 0.85F, 0.45F, false)
                .glowing(tex("dwarf_glow"), s -> true));
        event.registerEntityRenderer(DeepFolk.MUSPEL.get(), c -> new FolkRenderer<Muspel>(c, Kind.MUSPEL, "muspel", 1.0F, 0.4F, true)
                .glowing(tex("muspel_glow"), s -> true));
        event.registerEntityRenderer(DeepFolk.SURT.get(), c -> new FolkRenderer<Surt>(c, Kind.SURT, "surt", 2.0F, 1.6F, true)
                .glowing(tex("surt_glow"), s -> true).glowing(tex("surt_flame"), s -> s.flaming));
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (Kind k : Kind.values()) event.registerLayerDefinition(k.layer, k.geometry);
    }

    static class FolkRenderer<T extends Mob> extends MobRenderer<T, DeepFolkModel.State, DeepFolkModel> {
        private final Identifier texture;
        private final float size;
        private final boolean fire;

        FolkRenderer(EntityRendererProvider.Context c, Kind kind, String name, float size, float shadow, boolean fire) {
            super(c, new DeepFolkModel(c.bakeLayer(kind.layer), kind), shadow);
            this.texture = tex(name);
            this.size = size;
            this.fire = fire;
        }

        /** Adds a layer drawn full bright while {@code when} holds. */
        FolkRenderer<T> glowing(Identifier glow, Predicate<DeepFolkModel.State> when) {
            RenderType eyes = RenderTypes.eyes(glow);
            addLayer(new EyesLayer<>(this) {
                @Override
                public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, DeepFolkModel.State state, float yRot, float xRot) {
                    if (when.test(state)) super.submit(poseStack, collector, lightCoords, state, yRot, xRot);
                }

                @Override
                public RenderType renderType() {
                    return eyes;
                }
            });
            return this;
        }

        @Override
        public DeepFolkModel.State createRenderState() {
            return new DeepFolkModel.State();
        }

        @Override
        public void extractRenderState(T entity, DeepFolkModel.State state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.aggressive = entity.isAggressive();
            state.swing = entity.getSwingAnimation(partialTicks);
            state.action = 0;
            state.progress = 0;
            if (entity instanceof Muspel m) {
                state.action = m.action();
                state.progress = m.action() == Muspel.THROW_WIND ? (m.tickCount - m.actionStart + partialTicks) / Muspel.WIND_TICKS : 0;
            } else if (entity instanceof Surt s) {
                state.action = s.action();
                state.progress = s.actionProgress(partialTicks);
                state.awake = s.isAwake();
                state.flaming = s.isFlaming();
            }
        }

        @Override
        protected int getBlockLightLevel(T entity, BlockPos pos) {
            return fire ? 15 : super.getBlockLightLevel(entity, pos);
        }

        @Override
        public Identifier getTextureLocation(DeepFolkModel.State state) {
            return texture;
        }

        @Override
        protected void scale(DeepFolkModel.State state, PoseStack poseStack) {
            poseStack.scale(size, size, size);
        }
    }

    private DeepFolkClient() {}
}
