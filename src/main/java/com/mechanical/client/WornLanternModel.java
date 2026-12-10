package com.mechanical.client;

import com.mechanical.Mechanical;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Warden's Lantern worn in the Charm slot (people.WardensLantern): hung by a strap and hook from the belt at the left
 * hip, below the hand so the arm never hides it, and swinging as its bearer walks. Built at double size and scaled down,
 * so the glass has room for the souls going round inside (wardens_lantern_glow_0..7, drawn full-bright, one frame per 3
 * ticks); lit, its iron is lit by its own light and it lights its bearer and the ground (client.DynamicLights). A part of the body, so it follows crouching; moved out over armour
 * and a quiver on the left hip. Textured by scripts/gen_ward_curse.py (64x64).
 */
public class WornLanternModel extends HumanoidModel<AvatarRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "worn_lantern"), "main");
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/worn/wardens_lantern.png");
    public static final Identifier SNUFFED = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/worn/wardens_lantern_snuffed.png");
    private static final Identifier[] GLOW = new Identifier[8];
    private static final float SCALE = 0.55F, X = 6.8F;

    static {
        for (int i = 0; i < GLOW.length; i++)
            GLOW[i] = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/worn/wardens_lantern_glow_" + i + ".png");
    }

    private final ModelPart lantern;

    public WornLanternModel(ModelPart root) {
        super(root);
        this.lantern = body.getChild("lantern");
    }

    static Identifier glow(float ageInTicks) {
        return GLOW[Math.floorMod((int) (ageInTicks / 3), GLOW.length)];
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
        head.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
        // at double size, hanging from its hook at the pivot: strap to the belt, hook, knob, cap, glass, base
        body.addOrReplaceChild("lantern", CubeListBuilder.create()
                .texOffs(48, 8).addBox(-5.0F, -1.0F, -0.5F, 5, 1, 1)
                .texOffs(48, 0).addBox(-1.0F, 0.0F, -1.0F, 2, 3, 2)
                .texOffs(32, 0).addBox(-2.0F, 3.0F, -2.0F, 4, 2, 4)
                .texOffs(0, 18).addBox(-5.0F, 5.0F, -5.0F, 10, 2, 10)
                .texOffs(0, 0).addBox(-4.0F, 7.0F, -4.0F, 8, 10, 8)
                .texOffs(0, 30).addBox(-5.0F, 17.0F, -5.0F, 10, 2, 10),
                PartPose.offset(X, 11.6F, 0.0F).withScale(SCALE));
        for (String limb : new String[] {"right_arm", "left_arm", "right_leg", "left_leg"}) {
            root.addOrReplaceChild(limb, CubeListBuilder.create(), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** Swings forward and back with the walk (never sideways into the leg); hangs further out over armour and a left quiver. */
    @Override
    public void setupAnim(AvatarRenderState state) {
        super.setupAnim(state);
        lantern.x = X + (EquipmentClient.chestArmored(state) ? 0.9F : 0.0F) + (EquipmentClient.quiverLeft(state) ? 0.8F : 0.0F);
        float walk = state.walkAnimationPos * 0.6662F, speed = Math.min(1.0F, state.walkAnimationSpeed);
        lantern.xRot = 0.35F * Mth.sin(walk) * speed + 0.03F * Mth.sin(state.ageInTicks * 0.05F);
        lantern.zRot = -0.04F - 0.06F * speed;
    }
}
