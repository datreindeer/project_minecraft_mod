package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalWorker;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import com.mojang.blaze3d.vertex.PoseStack;

/** The Capital's workers on the client: one renderer that picks the model of the worker's job and gender and its skin. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalWorkerClient {
    private static final int JOBS = CapitalWorkerPoses.JOBS.length, SKINS = 5;
    private static final Identifier[][][] SKIN = new Identifier[JOBS][2][SKINS];

    static {
        for (int j = 0; j < JOBS; j++)
            for (int g = 0; g < 2; g++)
                for (int n = 0; n < SKINS; n++)
                    SKIN[j][g][n] = Identifier.fromNamespaceAndPath(Mechanical.MODID,
                            "textures/entity/capital/worker/" + CapitalWorkerPoses.JOBS[j] + (g == 0 ? "_m_" : "_f_") + n + ".png");
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CapitalWorker.TYPE.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (int j = 0; j < JOBS; j++) {
            for (int g = 0; g < 2; g++) {
                int job = j, gender = g;
                event.registerLayerDefinition(CapitalWorkerModel.layer(job, gender), () -> CapitalWorkerGeometry.of(job, gender));
            }
        }
    }

    private static final class Renderer extends MobRenderer<CapitalWorker, CapitalWorkerModel.State, CapitalWorkerModel> {
        private final CapitalWorkerModel[] models = new CapitalWorkerModel[JOBS * 2];

        Renderer(EntityRendererProvider.Context context) {
            super(context, new CapitalWorkerModel(context.bakeLayer(CapitalWorkerModel.layer(0, 0)), 0, 0), 0.45F);
            for (int j = 0; j < JOBS; j++)
                for (int g = 0; g < 2; g++) models[j * 2 + g] = new CapitalWorkerModel(context.bakeLayer(CapitalWorkerModel.layer(j, g)), j, g);
        }

        @Override
        public CapitalWorkerModel.State createRenderState() {
            return new CapitalWorkerModel.State();
        }

        @Override
        public void extractRenderState(CapitalWorker worker, CapitalWorkerModel.State state, float partialTicks) {
            super.extractRenderState(worker, state, partialTicks);
            state.job = worker.job().ordinal();
            state.gender = worker.female() ? 1 : 0;
            state.skin = Math.floorMod(worker.skin(), SKINS);
            state.mode = worker.mode();
            state.phase = (worker.getId() * 0.6180339F) % 1.0F;
        }

        @Override
        public void submit(CapitalWorkerModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
            model = models[state.job * 2 + state.gender];
            super.submit(state, poseStack, collector, camera);
        }

        @Override
        public Identifier getTextureLocation(CapitalWorkerModel.State state) {
            return SKIN[state.job][state.gender][state.skin];
        }
    }

    private CapitalWorkerClient() {}
}
