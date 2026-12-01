package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.people.SpawnSpirit;
import com.mechanical.worldgen.SpawnMonument;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Spawn Spirit on the client: translucent skin, lit as if by its own light, and a full-bright glow over it. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class SpawnSpiritClient {
    private static final Identifier SKIN = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/spawn_spirit.png");

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SpawnMonument.SPIRIT.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SpawnSpiritModel.LAYER, SpawnSpiritGeometry::spirit);
    }

    private static final class Renderer extends MobRenderer<SpawnSpirit, SpawnSpiritModel.State, SpawnSpiritModel> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new SpawnSpiritModel(context.bakeLayer(SpawnSpiritModel.LAYER)), 0.0F);
            RenderType glow = RenderTypes.eyes(Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/spawn_spirit_glow.png"));
            addLayer(new EyesLayer<SpawnSpiritModel.State, SpawnSpiritModel>(this) {
                @Override
                public RenderType renderType() {
                    return glow;
                }
            });
        }

        @Override
        public SpawnSpiritModel.State createRenderState() {
            return new SpawnSpiritModel.State();
        }

        @Override
        public void extractRenderState(SpawnSpirit spirit, SpawnSpiritModel.State state, float partialTicks) {
            super.extractRenderState(spirit, state, partialTicks);
            // up over the first 15 ticks, down over the last 15
            int left = spirit.casting();
            float up = left <= 0 ? 0 : Math.min(1.0F, Math.min(SpawnSpirit.CAST_TICKS - left + partialTicks, left - partialTicks) / 15.0F);
            state.cast = Mth.clamp(up * up * (3 - 2 * up), 0.0F, 1.0F);
        }

        /** Its own light: never dark, even at night. */
        @Override
        protected int getBlockLightLevel(SpawnSpirit spirit, BlockPos pos) {
            return 15;
        }

        @Override
        public Identifier getTextureLocation(SpawnSpiritModel.State state) {
            return SKIN;
        }
    }

    private SpawnSpiritClient() {}
}
