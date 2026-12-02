package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.people.Wizard;
import com.mechanical.people.Wizards;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Wizard on the client: a skin per robe colour and a full-bright glow (the staff's orb, the runes on the hem, the hat's star) over it. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class WizardClient {
    private static final Identifier[] SKINS = new Identifier[Wizard.VARIANTS.length];
    private static final RenderType[] GLOWS = new RenderType[Wizard.VARIANTS.length];

    static {
        for (int i = 0; i < SKINS.length; i++) {
            SKINS[i] = tex(Wizard.VARIANTS[i]);
            GLOWS[i] = RenderTypes.eyes(tex(Wizard.VARIANTS[i] + "_glow"));
        }
    }

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/wizard/" + name + ".png");
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Wizards.WIZARD.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(WizardModel.LAYER, WizardGeometry::wizard);
    }

    private static final class Renderer extends MobRenderer<Wizard, WizardModel.State, WizardModel> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new WizardModel(context.bakeLayer(WizardModel.LAYER)), 0.45F);
            addLayer(new EyesLayer<WizardModel.State, WizardModel>(this) {
                @Override
                public RenderType renderType() {
                    return GLOWS[0];
                }

                @Override
                public void submit(PoseStack pose, SubmitNodeCollector collector, int light, WizardModel.State state, float yRot, float xRot) {
                    collector.order(1).submitModel(getParentModel(), state, pose, GLOWS[state.variant], light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                }
            });
        }

        @Override
        public WizardModel.State createRenderState() {
            return new WizardModel.State();
        }

        @Override
        public void extractRenderState(Wizard wizard, WizardModel.State state, float partialTicks) {
            super.extractRenderState(wizard, state, partialTicks);
            state.variant = wizard.variant();
            // up over the first 8 ticks, down over the last 6
            int left = wizard.casting();
            float up = left <= 0 ? 0 : Math.min(1.0F, Math.min((Wizard.CAST_TICKS - left + partialTicks) / 8.0F, (left - partialTicks) / 6.0F));
            state.cast = Mth.clamp(up * up * (3 - 2 * up), 0.0F, 1.0F);
        }

        @Override
        public Identifier getTextureLocation(WizardModel.State state) {
            return SKINS[state.variant];
        }
    }

    private WizardClient() {}
}
