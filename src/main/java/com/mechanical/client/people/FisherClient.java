package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.people.FisherFolk;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The fisher family on the client: one renderer, the skin and the body set follow the kind (textures/entity/fisher_folk_&lt;kind&gt;.png). */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class FisherClient {
    private static final Identifier[] SKINS = new Identifier[3];
    private static final float[] SHADOW = {0.4F, 0.35F, 0.22F};

    static {
        for (int k = 0; k < 3; k++) SKINS[k] = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/fisher_folk_" + k + ".png");
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(FisherFolk.TYPE.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(FisherModel.LAYER, FisherGeometry::fisherFolk);
    }

    private static final class Renderer extends MobRenderer<FisherFolk, FisherModel.State, FisherModel> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new FisherModel(context.bakeLayer(FisherModel.LAYER)), 0.4F);
        }

        @Override
        public FisherModel.State createRenderState() {
            return new FisherModel.State();
        }

        @Override
        public void extractRenderState(FisherFolk f, FisherModel.State state, float partialTicks) {
            super.extractRenderState(f, state, partialTicks);
            state.kind = f.kind();
            state.task = f.task();
            state.swing = f.getSwingAnimation(partialTicks);
            state.phase = (f.getId() * 0.6180339F) % 1.0F;
            state.shadowRadius = SHADOW[Mth.clamp(state.kind, 0, 2)];
        }

        @Override
        public Identifier getTextureLocation(FisherModel.State state) {
            return SKINS[Mth.clamp(state.kind, 0, 2)];
        }
    }

    private FisherClient() {}
}
