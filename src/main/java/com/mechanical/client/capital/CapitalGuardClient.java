package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalGuard;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Capital's guards on the client: one model, the guard's skin or the Captain's. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalGuardClient {
    private static final Identifier GUARD = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/capital/guard.png");
    private static final Identifier CAPTAIN = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/capital/captain.png");

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CapitalGuard.GUARD.get(), Renderer::new);
        event.registerEntityRenderer(CapitalGuard.CAPTAIN.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(CapitalGuardModel.LAYER, CapitalGuardGeometry::guard);
    }

    private static final class Renderer extends MobRenderer<CapitalGuard, CapitalGuardModel.State, CapitalGuardModel> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new CapitalGuardModel(context.bakeLayer(CapitalGuardModel.LAYER)), 0.5F);
        }

        @Override
        public CapitalGuardModel.State createRenderState() {
            return new CapitalGuardModel.State();
        }

        @Override
        public void extractRenderState(CapitalGuard guard, CapitalGuardModel.State state, float partialTicks) {
            super.extractRenderState(guard, state, partialTicks);
            state.captain = guard.captain();
        }

        @Override
        public Identifier getTextureLocation(CapitalGuardModel.State state) {
            return state.captain ? CAPTAIN : GUARD;
        }
    }

    private CapitalGuardClient() {}
}
