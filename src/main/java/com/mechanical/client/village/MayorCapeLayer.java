package com.mechanical.client.village;

import com.mechanical.Mechanical;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The mayor's state cape and his old man's beard. The cape: crimson velvet lined with ermine, hung from a fur mantle round
 * the shoulders with a gold clasp at the throat; it falls in three hinged lengths, each a little wider than the one above,
 * so it flares toward the hem, sways while he stands and streams back as he walks. The beard: a long white beard under the
 * nose, its point lying on his chest. Texture: textures/entity/town/mayor_cape.png (scripts/gen_town_folk.py).
 */
public class MayorCapeLayer extends RenderLayer<VillagerArmsRenderState, VillagerArmsModel<VillagerArmsRenderState>> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "mayor_cape"), "main");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/mayor_cape.png");
    /** The velvet, tinted with the town's field; the gold work and crest, tinted with its metal, one sheet for each charge. */
    private static final Identifier CLOTH = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/mayor_cape_cloth.png");
    private static final Identifier[] METAL = java.util.Arrays.stream(com.mechanical.village.Heraldry.CHARGES)
            .map(c -> Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/mayor_cape_metal_" + c + ".png")).toArray(Identifier[]::new);
    private final ModelPart cape, beard;
    private final ModelPart top, middle, hem;

    public MayorCapeLayer(RenderLayerParent<VillagerArmsRenderState, VillagerArmsModel<VillagerArmsRenderState>> parent, EntityRendererProvider.Context context) {
        super(parent);
        ModelPart root = context.bakeLayer(LAYER);
        cape = root.getChild("cape");
        beard = root.getChild("beard");
        top = cape.getChild("top");
        middle = top.getChild("middle");
        hem = middle.getChild("hem");
    }

    /** Body-relative (the body pivots at the neck, its back at z 3): mantle, clasp and the three lengths; head-relative: the beard. */
    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition cape = root.addOrReplaceChild("cape", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5.0F, -1.2F, -3.6F, 10, 3, 7, new CubeDeformation(0.15F))   // the fur mantle round the shoulders
                .texOffs(34, 0).addBox(-1.0F, 0.0F, -4.1F, 2, 2, 1),                              // the gold clasp at the throat
                PartPose.ZERO);
        PartDefinition top = cape.addOrReplaceChild("top", CubeListBuilder.create().texOffs(0, 12).addBox(-5.0F, 0.0F, 0.0F, 10, 7, 1),
                PartPose.offset(0, 1.2F, 3.4F));
        PartDefinition middle = top.addOrReplaceChild("middle", CubeListBuilder.create().texOffs(0, 22).addBox(-5.5F, 0.0F, 0.0F, 11, 7, 1),
                PartPose.offset(0, 7.0F, 0));
        middle.addOrReplaceChild("hem", CubeListBuilder.create().texOffs(24, 12).addBox(-6.0F, 0.0F, 0.0F, 12, 6, 1),
                PartPose.offset(0, 7.0F, 0));
        PartDefinition beard = root.addOrReplaceChild("beard", CubeListBuilder.create()
                .texOffs(36, 3).addBox(-3.0F, -3.0F, -4.6F, 6, 5, 1)    // over the lower face and chin
                .texOffs(50, 3).addBox(-2.0F, 2.0F, -4.4F, 4, 3, 1),    // the point, below the chin
                PartPose.ZERO);
        beard.addOrReplaceChild("whiskers", CubeListBuilder.create() // white side whiskers down the cheeks into the beard
                .texOffs(36, 10).addBox(-4.6F, -5.0F, -4.0F, 1, 4, 3).texOffs(36, 10).mirror().addBox(3.6F, -5.0F, -4.0F, 1, 4, 3), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, VillagerArmsRenderState state, float yRot, float xRot) {
        if (state.isInvisible || state.isBaby) return;
        VillagerArmsModel<VillagerArmsRenderState> model = getParentModel();
        // walking streams the cape back, standing it sways a little; each length bends further than the one above
        float walk = Math.min(1.0F, state.walkAnimationSpeed * 1.6F), sway = Mth.sin(state.ageInTicks * 0.07F) * 0.03F;
        float flutter = Mth.sin(state.walkAnimationPos * 0.6662F) * 0.06F * walk;
        top.xRot = 0.05F + 0.45F * walk + sway;
        middle.xRot = 0.04F + 0.20F * walk + sway * 1.5F + flutter;
        hem.xRot = 0.03F + 0.15F * walk + sway * 2.0F + flutter * 1.5F;
        RenderType type = RenderTypes.entityCutout(TEXTURE);
        com.mechanical.village.Heraldry arms = state.arms != null ? state.arms : com.mechanical.village.Heraldry.DEFAULT;
        poseStack.pushPose();
        model.root().translateAndRotate(poseStack);
        poseStack.pushPose();
        model.body.translateAndRotate(poseStack);
        collector.submitModelPart(cape, poseStack, type, light, OverlayTexture.NO_OVERLAY, null, -1, state.outlineColor);
        collector.submitModelPart(cape, poseStack, RenderTypes.entityCutout(CLOTH), light, OverlayTexture.NO_OVERLAY, null, arms.fieldRgb(), state.outlineColor);
        collector.submitModelPart(cape, poseStack, RenderTypes.entityCutout(METAL[arms.charge()]), light, OverlayTexture.NO_OVERLAY, null, arms.metalRgb(),
                state.outlineColor);
        poseStack.popPose();
        poseStack.pushPose();
        model.head.translateAndRotate(poseStack);
        collector.submitModelPart(beard, poseStack, type, light, OverlayTexture.NO_OVERLAY, null, -1, state.outlineColor);
        poseStack.popPose();
        poseStack.popPose();
    }
}
