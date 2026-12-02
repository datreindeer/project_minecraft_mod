package com.mechanical.client.folklore;

import com.mechanical.Mechanical;
import com.mechanical.folklore.Beings;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.monster.enderman.EndermanModel;
import net.minecraft.client.renderer.entity.EndermanRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EnderEyesLayer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.EndermanRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Ember Enderman on the client (folklore.EmberEnderman): the Enderman's body with two swept-back ember horns, a charred
 * skin and a glow layer (eyes, cracks, the mouth, smouldering hands and feet, the horn tips) drawn full-bright. Textures from
 * scripts/gen_ember_enderman.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class EmberEndermanClient {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "ember_enderman"), "main");
    static final Identifier SKIN = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/folklore/ember_enderman.png");
    static final RenderType GLOW = RenderTypes.eyes(Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/folklore/ember_enderman_glow.png"));

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Beings.EMBER_ENDERMAN.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, EmberEndermanClient::createBodyLayer);
    }

    /** Vanilla's Enderman (EndermanModel#createBodyLayer) plus the horns, on a 64x64 sheet (horns at y 32). */
    static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, -14.0F);
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8), PartPose.offset(0, -13, 0));
        head.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(0, 16).addBox(-4, -8, -4, 8, 8, 8, new CubeDeformation(-0.5F)), PartPose.ZERO);
        for (int side : new int[] {-1, 1}) {
            CubeListBuilder base = CubeListBuilder.create().texOffs(0, 32), tip = CubeListBuilder.create().texOffs(8, 32);
            if (side > 0) {
                base.mirror();
                tip.mirror();
            }
            PartDefinition horn = head.addOrReplaceChild(side < 0 ? "right_horn" : "left_horn", base.addBox(-1, -4, -1, 2, 4, 2),
                    PartPose.offsetAndRotation(side * 3.0F, -7.5F, 0.5F, -0.35F, 0, side * 0.55F));
            PartDefinition mid = horn.addOrReplaceChild("mid", CubeListBuilder.create().texOffs(16, 32).mirror(side > 0).addBox(-0.5F, -4, -0.5F, 1, 4, 1),
                    PartPose.offsetAndRotation(0, -3.6F, 0, -0.35F, 0, side * -0.25F));
            mid.addOrReplaceChild("tip", tip.addBox(-0.5F, -3, -0.5F, 1, 3, 1), PartPose.offsetAndRotation(0, -3.8F, 0, -0.4F, 0, side * -0.3F));
        }
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(32, 16).addBox(-4, 0, -2, 8, 12, 4), PartPose.offset(0, -14, 0));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(56, 0).addBox(-1, -2, -1, 2, 30, 2), PartPose.offset(-5, -12, 0));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(56, 0).mirror().addBox(-1, -2, -1, 2, 30, 2), PartPose.offset(5, -12, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(56, 0).addBox(-1, 0, -1, 2, 30, 2), PartPose.offset(-2, -5, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(56, 0).mirror().addBox(-1, 0, -1, 2, 30, 2), PartPose.offset(2, -5, 0));
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** Vanilla's Enderman renderer (creepy shake, carried block) with the horned model, charred skin and ember glow. */
    static final class Renderer extends EndermanRenderer {
        Renderer(EntityRendererProvider.Context context) {
            super(context);
            model = new EndermanModel<>(context.bakeLayer(LAYER));
            layers.removeIf(l -> l instanceof EnderEyesLayer);
            addLayer(new EyesLayer<>(this) {
                @Override
                public RenderType renderType() {
                    return GLOW;
                }
            });
        }

        @Override
        public Identifier getTextureLocation(EndermanRenderState state) {
            return SKIN;
        }
    }

    private EmberEndermanClient() {}
}
