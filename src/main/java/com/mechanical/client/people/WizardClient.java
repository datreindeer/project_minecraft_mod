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
            float[] c = castState(wizard, partialTicks);
            state.cast = c[0];
            state.flare = c[1];
            state.recoil = c[2];
            state.hurt = c[3];
            state.seed = c[4];
        }

        @Override
        public Identifier getTextureLocation(WizardModel.State state) {
            return SKINS[state.variant];
        }
    }

    /**
     * {cast, flare, recoil, hurt, seed} from the synced countdown (Wizard.casting()): the staff rises over the wind-up to the
     * throw (FIRE_AT ticks left), the orb flares round the throw, a recoil follows and the arms come down over the last ticks;
     * then the hurt flinch and a per-wizard idle offset. Shared with the town Wizard's renderer.
     */
    public static float[] castState(Wizard wizard, float partialTicks) {
        int left = wizard.casting();
        float wind = Wizard.CAST_TICKS - Wizard.FIRE_AT, e = left <= 0 ? -1 : Wizard.CAST_TICKS - left + partialTicks;
        float up = Mth.clamp(e < 0 ? 0 : e < wind ? e / wind : 1.0F - (e - wind) / Wizard.FIRE_AT, 0.0F, 1.0F);
        return new float[] {up * up * (3 - 2 * up),
                e < 0 ? 0 : Mth.clamp(1.0F - Math.abs(e - wind) / 4.0F, 0.0F, 1.0F),
                e < wind ? 0 : Mth.sin(Mth.clamp((e - wind) / 5.0F, 0.0F, 1.0F) * Mth.PI),
                wizard.hurtTime > 0 ? Math.max(0.0F, (wizard.hurtTime - partialTicks) / 10.0F) : 0.0F,
                Math.floorMod(wizard.getId() * 37, 150)};
    }

    private WizardClient() {}
}
