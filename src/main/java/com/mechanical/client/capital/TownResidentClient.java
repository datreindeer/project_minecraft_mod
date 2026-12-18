package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.CitizenRole;
import com.mechanical.village.TownResident;

import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The town lands' residents on the client: the Capital's workers and craftsfolk, models and skins, in one renderer (looks: workers' jobs, then citizens' roles). */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class TownResidentClient {
    private static final int JOBS = CapitalWorkerPoses.JOBS.length, ROLES = CapitalCitizenPoses.ROLES.length;
    private static final Identifier[][][] SKIN = new Identifier[JOBS + ROLES][2][];

    static {
        for (int j = 0; j < JOBS + ROLES; j++)
            for (int g = 0; g < 2; g++) {
                boolean worker = j < JOBS;
                SKIN[j][g] = new Identifier[worker ? 5 : CitizenRole.SKINS];
                for (int n = 0; n < SKIN[j][g].length; n++)
                    SKIN[j][g][n] = Identifier.fromNamespaceAndPath(Mechanical.MODID, worker
                            ? "textures/entity/capital/worker/" + CapitalWorkerPoses.JOBS[j] + (g == 0 ? "_m_" : "_f_") + n + ".png"
                            : "textures/entity/capital/citizens/" + CapitalCitizenPoses.ROLES[j - JOBS] + (g == 0 ? "_m_" : "_f_") + n + ".png");
            }
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(TownResident.TYPE.get(), context -> {
            CapitalWorkerModel[] models = new CapitalWorkerModel[(JOBS + ROLES) * 2];
            for (int g = 0; g < 2; g++) {
                for (int j = 0; j < JOBS; j++) models[j * 2 + g] = new CapitalWorkerModel(context.bakeLayer(CapitalWorkerModel.layer(j, g)), j, g);
                for (int r = 0; r < ROLES; r++)
                    models[(JOBS + r) * 2 + g] = new CapitalPlacesModel(context.bakeLayer(CapitalCitizenClient.layer(r, g)), r, g, CapitalCitizenPoses.FRAMES,
                            CapitalCitizenPoses.ROLES[r], CitizenRole.of(r).child());
            }
            var items = context.getItemModelResolver();
            CapitalWorkerClient.Renderer r = new CapitalWorkerClient.Renderer(context, models, SKIN, w -> Math.min(JOBS + ROLES - 1, w.variant() & 0xFF)) {
                {
                    addLayer(new Load(this));
                    addLayer(new Held(this));
                }

                @Override
                public void extractRenderState(com.mechanical.capital.CapitalWorker worker, CapitalWorkerModel.State state, float partialTicks) {
                    super.extractRenderState(worker, state, partialTicks);
                    items.updateForLiving(state.carried, worker.getMainHandItem(), net.minecraft.world.item.ItemDisplayContext.FIXED, worker);
                    items.updateForLiving(state.held, worker.getOffhandItem(), net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND, worker);
                    state.town = true;
                }
            };
            return r;
        });
    }

    /** A load carried between workplaces (sacks, a basket, a log): on the back, high between the shoulders, as the body leans and turns. */
    static final class Load extends net.minecraft.client.renderer.entity.layers.RenderLayer<CapitalWorkerModel.State, CapitalWorkerModel> {
        Load(net.minecraft.client.renderer.entity.RenderLayerParent<CapitalWorkerModel.State, CapitalWorkerModel> parent) {
            super(parent);
        }

        @Override
        public void submit(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector out, int light, CapitalWorkerModel.State state, float yRot, float xRot) {
            if (state.carried.isEmpty()) return;
            pose.pushPose();
            getParentModel().toBody(pose);
            pose.translate(0.0F, 0.32F, 0.30F); // a hand below the neck, against the back
            pose.rotate(com.mojang.math.Axis.XP.rotationDegrees(180)); // the model's y runs down
            pose.rotate(com.mojang.math.Axis.XP.rotationDegrees(-12)); // leaning on the back
            pose.scale(0.5F, 0.5F, 0.5F);
            state.carried.submit(pose, out, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
        }
    }

    /** What a resident has in hand off work (its offhand: bread, an ingot, a sheaf...), in the left fist as vanilla holds an item; not at work. */
    static final class Held extends net.minecraft.client.renderer.entity.layers.RenderLayer<CapitalWorkerModel.State, CapitalWorkerModel> {
        Held(net.minecraft.client.renderer.entity.RenderLayerParent<CapitalWorkerModel.State, CapitalWorkerModel> parent) {
            super(parent);
        }

        @Override
        public void submit(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector out, int light, CapitalWorkerModel.State state, float yRot, float xRot) {
            if (state.held.isEmpty() || state.isInvisible || state.hasPose(net.minecraft.world.entity.Pose.SLEEPING) || state.w2 >= 0.5F) return;
            pose.pushPose();
            getParentModel().toHand(pose, false);
            pose.rotate(com.mojang.math.Axis.XP.rotationDegrees(-90)); // as ItemInHandLayer
            pose.rotate(com.mojang.math.Axis.YP.rotationDegrees(180));
            pose.translate(-1.0F / 16.0F, 0.125F, -0.625F);
            state.held.submit(pose, out, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
        }
    }

    private TownResidentClient() {}
}
