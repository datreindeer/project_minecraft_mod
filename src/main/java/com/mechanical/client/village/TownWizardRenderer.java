package com.mechanical.client.village;

import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.people.TownWizard;
import com.mechanical.people.Wizard;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The town Wizard as a villager (the body, head and nose of {@link VillagerArmsModel}) in wizard clothes: a long robe,
 * sleeves and a round hat brim painted to the villager layout, then the pointed hat, the beard and the staff with its glowing
 * orb (a small model, held in the right hand and kept upright). Six robe colours, as the wanderers. Art: scripts/gen_wizards.py.
 */
public final class TownWizardRenderer {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "town_wizard"), "main");
    private static final Identifier PLAINS = Identifier.withDefaultNamespace("textures/entity/villager/type/plains.png");

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/wizard_" + name + ".png");
    }

    public static class State extends VillagerArmsRenderState {
        public int variant;
        /** 0 at rest to 1 with the staff raised. */
        public float cast;
    }

    public static class Renderer extends VillagerArmsRenderer<TownWizard, State> {
        public Renderer(EntityRendererProvider.Context context) {
            super(context);
            addLayer(new Overlays<>(this, List.of(PLAINS)));
            addLayer(new Clothes(this, context));
        }

        @Override
        public void extractRenderState(TownWizard wizard, State state, float partialTicks) {
            super.extractRenderState(wizard, state, partialTicks);
            state.variant = wizard.variant();
            int left = wizard.casting();
            float up = left <= 0 ? 0 : Math.min(1.0F, Math.min((Wizard.CAST_TICKS - left + partialTicks) / 8.0F, (left - partialTicks) / 6.0F));
            state.cast = Mth.clamp(up * up * (3 - 2 * up), 0.0F, 1.0F);
        }

        @Override
        public Identifier getTextureLocation(State state) {
            return VILLAGER_BASE;
        }

        @Override
        public State createRenderState() {
            return new State();
        }
    }

    /** The robe overlay, then the pointed hat and beard on the head and the staff in the right hand, the orb and runes full-bright. */
    private static final class Clothes extends RenderLayer<State, VillagerArmsModel<State>> {
        private static final Identifier[] CLOTHES = new Identifier[Wizard.VARIANTS.length], EXTRAS = new Identifier[CLOTHES.length], GLOWS = new Identifier[CLOTHES.length];

        static {
            for (int i = 0; i < CLOTHES.length; i++) {
                CLOTHES[i] = tex(Wizard.VARIANTS[i]);
                EXTRAS[i] = tex(Wizard.VARIANTS[i] + "_extras");
                GLOWS[i] = tex(Wizard.VARIANTS[i] + "_extras_glow");
            }
        }

        private final ModelPart head, staff;

        Clothes(RenderLayerParent<State, VillagerArmsModel<State>> parent, EntityRendererProvider.Context context) {
            super(parent);
            ModelPart root = context.bakeLayer(LAYER);
            head = root.getChild("head");
            staff = root.getChild("staff");
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State state, float yRot, float xRot) {
            if (state.isInvisible) return;
            VillagerArmsModel<State> model = getParentModel();
            renderColoredCutoutModel(model, CLOTHES[state.variant], pose, collector, light, state, -1, 2);
            if (state.isBaby) return;
            pose.pushPose();
            model.root().translateAndRotate(pose);
            pose.pushPose();
            model.head.translateAndRotate(pose);
            part(head, state, pose, collector, light);
            pose.popPose();
            pose.pushPose();
            model.rightArm.translateAndRotate(pose);
            // the staff stays upright whatever the arm does, and tips forward as he casts
            staff.xRot = -model.rightArm.xRot + 0.04F + state.cast * 0.7F;
            part(staff, state, pose, collector, light);
            pose.popPose();
            pose.popPose();
        }

        private void part(ModelPart part, State state, PoseStack pose, SubmitNodeCollector collector, int light) {
            collector.submitModelPart(part, pose, RenderTypes.entityCutout(EXTRAS[state.variant]), light, OverlayTexture.NO_OVERLAY, null, -1, state.outlineColor);
            collector.submitModelPart(part, pose, RenderTypes.eyes(GLOWS[state.variant]), light, OverlayTexture.NO_OVERLAY, null, -1, state.outlineColor);
        }
    }

    private TownWizardRenderer() {}
}
