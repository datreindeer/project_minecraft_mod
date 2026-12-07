package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalCitizen;
import com.mechanical.capital.CitizenRole;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Capital's citizens on the client: the townspeople's model (it sits) with their own boxes, frames and skins. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalCitizenClient {
    private static final int ROLES = CapitalCitizenPoses.ROLES.length;
    private static final Identifier[][][] SKIN = new Identifier[ROLES][2][CitizenRole.SKINS];

    static {
        for (int r = 0; r < ROLES; r++)
            for (int g = 0; g < 2; g++)
                for (int n = 0; n < CitizenRole.SKINS; n++)
                    SKIN[r][g][n] = Identifier.fromNamespaceAndPath(Mechanical.MODID,
                            "textures/entity/capital/citizens/" + CapitalCitizenPoses.ROLES[r] + (g == 0 ? "_m_" : "_f_") + n + ".png");
    }

    private static ModelLayerLocation layer(int role, int gender) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_citizen"), CapitalCitizenPoses.ROLES[role] + (gender == 0 ? "_m" : "_f"));
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CapitalCitizen.CITIZEN.get(), context -> {
            CapitalWorkerModel[] models = new CapitalWorkerModel[ROLES * 2];
            for (int r = 0; r < ROLES; r++)
                for (int g = 0; g < 2; g++)
                    models[r * 2 + g] = new CapitalPlacesModel(context.bakeLayer(layer(r, g)), r, g, CapitalCitizenPoses.FRAMES,
                            CapitalCitizenPoses.ROLES[r], CitizenRole.of(r).child());
            return new CapitalWorkerClient.Renderer(context, models, SKIN, w -> ((CapitalCitizen) w).role().ordinal()) {
                @Override
                protected void scale(CapitalWorkerModel.State state, PoseStack poseStack) {
                    if (CitizenRole.of(state.job).child()) poseStack.scale(0.7F, 0.7F, 0.7F);
                }
            };
        });
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (int r = 0; r < ROLES; r++) {
            for (int g = 0; g < 2; g++) {
                int role = r, gender = g;
                event.registerLayerDefinition(layer(role, gender), () -> CapitalCitizenGeometry.of(role, gender));
            }
        }
    }

    private CapitalCitizenClient() {}
}
