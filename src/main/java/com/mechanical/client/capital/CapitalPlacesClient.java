package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalTownsperson;
import com.mechanical.capital.TownRole;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Capital's townspeople on the client: the workers' renderer with their models and skins; the urchin drawn child-sized. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalPlacesClient {
    private static final int ROLES = CapitalPlacesPoses.ROLES.length;
    private static final Identifier[][][] SKIN = new Identifier[ROLES][2][TownRole.SKINS];

    static {
        for (int r = 0; r < ROLES; r++)
            for (int g = 0; g < 2; g++)
                for (int n = 0; n < TownRole.SKINS; n++)
                    SKIN[r][g][n] = Identifier.fromNamespaceAndPath(Mechanical.MODID,
                            "textures/entity/capital/places/" + CapitalPlacesPoses.ROLES[r] + (g == 0 ? "_m_" : "_f_") + n + ".png");
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CapitalTownsperson.TOWN.get(), context -> {
            CapitalWorkerModel[] models = new CapitalWorkerModel[ROLES * 2];
            for (int r = 0; r < ROLES; r++)
                for (int g = 0; g < 2; g++) models[r * 2 + g] = new CapitalPlacesModel(context.bakeLayer(CapitalPlacesModel.placesLayer(r, g)), r, g);
            return new CapitalWorkerClient.Renderer(context, models, SKIN, w -> ((CapitalTownsperson) w).role().ordinal()) {
                @Override
                protected void scale(CapitalWorkerModel.State state, PoseStack poseStack) {
                    if (state.job == TownRole.URCHIN.ordinal()) poseStack.scale(0.7F, 0.7F, 0.7F);
                }
            };
        });
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (int r = 0; r < ROLES; r++) {
            for (int g = 0; g < 2; g++) {
                int role = r, gender = g;
                event.registerLayerDefinition(CapitalPlacesModel.placesLayer(role, gender), () -> CapitalPlacesGeometry.of(role, gender));
            }
        }
    }

    private CapitalPlacesClient() {}
}
