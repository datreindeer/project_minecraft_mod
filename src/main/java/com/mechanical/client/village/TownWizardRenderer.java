package com.mechanical.client.village;

import java.util.List;

import org.joml.Quaternionf;

import com.mechanical.Mechanical;
import com.mechanical.client.people.WizardClient;
import com.mechanical.client.people.WizardModel;
import com.mechanical.people.TownWizard;
import com.mechanical.people.Wizard;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The town Wizard as a villager (the body, head and nose of {@link VillagerArmsModel}) in wizard clothes: a long robe,
 * sleeves, white brows and bright eyes painted to the villager layout, then the brimmed pointed hat and the beard on the
 * head and the walking staff through the right fist (a small model of their own, the orb and runes full-bright). Six robe
 * colours, as the wanderers. Art and the rest pose: scripts/gen_wizards.py (TOWN_ARM, TOWN_HAND, keep in step).
 * <p>
 * Motion as the wandering Wizard's: the right arm holds the staff out at the hip and walks it (lifted forward, planted), taps
 * it now and then at rest, raises it toward the target to cast; the staff is turned back each frame to stand upright (or tip
 * forward with the cast); hat tip and beard sway; a flinch when hurt.
 */
public final class TownWizardRenderer {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "town_wizard"), "main");
    private static final Identifier PLAINS = Identifier.withDefaultNamespace("textures/entity/villager/type/plains.png");
    /** The right arm's rest pose holding the staff, and the hand's centre in the arm (pixels). */
    static final float ARM_X = -0.62F, ARM_Z = 0.14F, HAND_X = -1.0F, HAND_Y = 9.5F;

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/wizard_" + name + ".png");
    }

    public static class State extends VillagerArmsRenderState {
        public int variant;
        public float cast, flare, recoil, hurt, seed;
    }

    /** The villager with free arms, the right one holding the staff. */
    static final class TownWizardModel extends VillagerArmsModel<State> {
        TownWizardModel(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            if (s.isBaby) return;
            float speed = Math.min(s.walkAnimationSpeed, 1.0F), sw = Mth.cos(s.walkAnimationPos * 0.6662F) * speed, idle = 1.0F - speed;
            float tick = (s.ageInTicks + s.seed) % 150.0F;
            float tap = tick < 18.0F ? Math.max(0.0F, Mth.sin(tick / 18.0F * Mth.PI)) : 0.0F;
            rightArm.xRot = ARM_X - Math.max(0.0F, sw) * 0.35F - tap * 0.12F * idle - s.cast * 1.0F + s.recoil * 0.35F - s.hurt * 0.15F;
            rightArm.yRot = 0.0F;
            rightArm.zRot = ARM_Z + s.hurt * 0.2F;
            leftArm.xRot += -s.cast * 1.2F - s.hurt * 0.3F;
            leftArm.zRot += -s.cast * 0.15F - s.hurt * 0.25F;
            head.xRot -= s.hurt * 0.25F;
        }
    }

    public static class Renderer extends VillagerArmsRenderer<TownWizard, State> {
        public Renderer(EntityRendererProvider.Context context) {
            super(context, new TownWizardModel(context.bakeLayer(VillagerArmsModel.ADULT)), new TownWizardModel(context.bakeLayer(VillagerArmsModel.BABY)));
            addLayer(new Overlays<>(this, List.of(PLAINS)));
            addLayer(new Clothes(this, context));
        }

        @Override
        public void extractRenderState(TownWizard wizard, State state, float partialTicks) {
            super.extractRenderState(wizard, state, partialTicks);
            state.variant = wizard.variant();
            float[] c = WizardClient.castState(wizard, partialTicks);
            state.cast = c[0];
            state.flare = c[1];
            state.recoil = c[2];
            state.hurt = c[3];
            state.seed = c[4];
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

    /** Hat and beard: ride on the villager head; the hat tip and the beard sway. */
    private static final class HeadExtras extends Model<State> {
        private final ModelPart beard2, beard3, hat3, hat4, hat5;

        HeadExtras(ModelPart head) {
            super(head, RenderTypes::entityCutout);
            beard2 = head.getChild("beard").getChild("beard2");
            beard3 = beard2.getChild("beard3");
            hat3 = head.getChild("hat").getChild("hat2").getChild("hat3");
            hat4 = hat3.getChild("hat4");
            hat5 = hat4.getChild("hat5");
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks, speed = Math.min(s.walkAnimationSpeed, 1.0F), idle = 1.0F - speed;
            float sw = Mth.cos(s.walkAnimationPos * 0.6662F) * speed, sn = Mth.sin(s.walkAnimationPos * 0.6662F) * speed;
            beard2.xRot += -Math.abs(sw) * 0.1F;
            beard2.zRot += Mth.sin(t * 0.06F) * 0.05F * idle + sn * 0.07F;
            beard3.xRot += -Math.abs(sw) * 0.1F;
            beard3.zRot += Mth.sin(t * 0.06F - 0.6F) * 0.07F * idle + sn * 0.09F;
            float nod = Mth.sin(t * 0.07F) * 0.04F + Math.abs(sw) * 0.05F;
            ModelPart[] tip = {hat3, hat4, hat5};
            for (int i = 0; i < tip.length; i++) {
                tip[i].xRot += nod * (1 + i * 0.6F);
                tip[i].zRot += (Mth.sin(t * 0.05F + i * 0.5F) * 0.04F + sn * 0.04F) * (1 + i);
            }
        }
    }

    /** The staff: the orb swells and its halo shows as it flares. */
    private static final class StaffModel extends Model<State> {
        private final ModelPart orb, halo;

        StaffModel(ModelPart staff) {
            super(staff, RenderTypes::entityCutout);
            orb = staff.getChild("orb");
            halo = orb.getChild("halo");
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            orb.xScale = orb.yScale = orb.zScale = 1.0F + s.flare * 0.45F;
            halo.visible = s.flare > 0.05F;
            halo.xScale = halo.yScale = halo.zScale = 0.7F + s.flare * 0.5F;
        }
    }

    /** The robe overlay, then the hat and beard on the head and the staff in the right hand, the orb and runes full-bright. */
    private static final class Clothes extends RenderLayer<State, VillagerArmsModel<State>> {
        private static final Identifier[] CLOTHES = new Identifier[Wizard.VARIANTS.length], EXTRAS = new Identifier[CLOTHES.length], GLOWS = new Identifier[CLOTHES.length];

        static {
            for (int i = 0; i < CLOTHES.length; i++) {
                CLOTHES[i] = tex(Wizard.VARIANTS[i]);
                EXTRAS[i] = tex(Wizard.VARIANTS[i] + "_extras");
                GLOWS[i] = tex(Wizard.VARIANTS[i] + "_extras_glow");
            }
        }

        private final HeadExtras head;
        private final StaffModel staff;

        Clothes(RenderLayerParent<State, VillagerArmsModel<State>> parent, EntityRendererProvider.Context context) {
            super(parent);
            ModelPart root = context.bakeLayer(LAYER);
            head = new HeadExtras(root.getChild("head"));
            staff = new StaffModel(root.getChild("staff"));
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
            draw(head, state, pose, collector, light);
            pose.popPose();
            pose.pushPose();
            ModelPart arm = model.rightArm;
            arm.translateAndRotate(pose);
            pose.translate(HAND_X / 16.0F, HAND_Y / 16.0F, 0.0F);
            // undo the arm's turn so the staff stands upright in the hand, tipped forward as he casts
            float[] want = WizardModel.mul(WizardModel.transpose(WizardModel.rot(arm)), WizardModel.rot(state.cast * 0.95F - state.recoil * 0.35F, 0, 0));
            pose.rotate(new Quaternionf().rotationZYX((float) Math.atan2(want[3], want[0]), (float) Math.asin(Mth.clamp(-want[6], -1.0F, 1.0F)),
                    (float) Math.atan2(want[7], want[8])));
            draw(staff, state, pose, collector, light);
            pose.popPose();
            pose.popPose();
        }

        private void draw(Model<State> part, State state, PoseStack pose, SubmitNodeCollector collector, int light) {
            int overlay = LivingEntityRenderer.getOverlayCoords(state, 0.0F);
            collector.submitModel(part, state, pose, RenderTypes.entityCutout(EXTRAS[state.variant]), light, overlay, -1, null, state.outlineColor);
            collector.submitModel(part, state, pose, RenderTypes.eyes(GLOWS[state.variant]), light, overlay, -1, null, state.outlineColor);
        }
    }

    private TownWizardRenderer() {}
}
