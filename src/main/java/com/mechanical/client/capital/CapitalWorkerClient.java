package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalWorker;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.WeakHashMap;
import java.util.function.ToIntFunction;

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
        event.registerEntityRenderer(CapitalWorker.TYPE.get(), context -> {
            CapitalWorkerModel[] models = new CapitalWorkerModel[JOBS * 2];
            for (int j = 0; j < JOBS; j++)
                for (int g = 0; g < 2; g++) models[j * 2 + g] = new CapitalWorkerModel(context.bakeLayer(CapitalWorkerModel.layer(j, g)), j, g);
            return new Renderer(context, models, SKIN, w -> w.job().ordinal());
        });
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

    static class Renderer extends MobRenderer<CapitalWorker, CapitalWorkerModel.State, CapitalWorkerModel> {
        private final CapitalWorkerModel[] models;
        private final Identifier[][][] skins;
        private final ToIntFunction<CapitalWorker> job;
        /** Per worker: smoothed weights of the three modes and the age they were last updated at (NaN before the first frame). */
        private final WeakHashMap<CapitalWorker, float[]> blends = new WeakHashMap<>();

        /** models: job * 2 + gender; skins: [job][gender][skin]. */
        Renderer(EntityRendererProvider.Context context, CapitalWorkerModel[] models, Identifier[][][] skins, ToIntFunction<CapitalWorker> job) {
            super(context, models[0], 0.45F);
            this.models = models;
            this.skins = skins;
            this.job = job;
        }

        @Override
        public CapitalWorkerModel.State createRenderState() {
            return new CapitalWorkerModel.State();
        }

        @Override
        public void extractRenderState(CapitalWorker worker, CapitalWorkerModel.State state, float partialTicks) {
            super.extractRenderState(worker, state, partialTicks);
            state.job = job.applyAsInt(worker);
            state.gender = worker.female() ? 1 : 0;
            state.skin = Math.floorMod(worker.skin(), skins[state.job][state.gender].length);
            state.mode = worker.mode();
            state.placed = worker.placed();
            state.phase = (worker.getId() * 0.6180339F) % 1.0F;
            float age = worker.tickCount + partialTicks;
            int mode = Mth.clamp(state.mode, 0, 2);
            float[] b = blends.computeIfAbsent(worker, key -> new float[] {0.0F, 0.0F, 0.0F, Float.NaN});
            if (Float.isNaN(b[3])) b[mode] = 1.0F; // a worker seen for the first time starts in its pose
            float dt = Float.isNaN(b[3]) ? 0.0F : Mth.clamp(age - b[3], 0.0F, 10.0F);
            b[3] = age;
            float k = 1.0F - (float) Math.exp(-dt / 5.0F); // about a quarter of a second to settle into the next pose
            for (int i = 0; i < 3; i++) b[i] += ((i == mode ? 1.0F : 0.0F) - b[i]) * k;
            state.w0 = b[0];
            state.w1 = b[1];
            state.w2 = b[2];
        }

        @Override
        public void submit(CapitalWorkerModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
            model = models[state.job * 2 + state.gender];
            super.submit(state, poseStack, collector, camera);
        }

        @Override
        public Identifier getTextureLocation(CapitalWorkerModel.State state) {
            return skins[state.job][state.gender][state.skin];
        }
    }

    private CapitalWorkerClient() {}
}
