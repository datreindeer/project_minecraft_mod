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
 * The Glider Cloak's wings: per side a bone arm with a wrist claw and a second spar, each with a flat membrane below it.
 * Folded, the arm rises over the shoulder and the long spar hangs down with the membrane drawn in over the back; gliding,
 * both stretch out and beat slowly. With the Steel-Frame Pack worn the wing roots move out beside it, so the pack shows
 * between the wings. Textured by scripts/gen_phantom_textures.py (entity/worn/glider_wings.png + _glow, 64x32).
 */
public class GliderWingsModel extends HumanoidModel<AvatarRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "glider_wings"), "main");
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/worn/glider_wings.png");
    public static final Identifier GLOW = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/worn/glider_wings_glow.png");
    private static final int ARM = 9, SPAR = 18, DROP = 18;
    /** Wing roots from the spine: close together, or just outside the pack (it is 5 wide each way). */
    private static final float ROOT = 1.0F, PACK_ROOT = 5.25F;

    private final ModelPart[] arm = new ModelPart[2], spar = new ModelPart[2], armSkin = new ModelPart[2], sparSkin = new ModelPart[2];

    public GliderWingsModel(ModelPart root) {
        super(root);
        for (int i = 0; i < 2; i++) {
            arm[i] = body.getChild("wing" + i);
            armSkin[i] = arm[i].getChild("skin");
            spar[i] = arm[i].getChild("spar");
            sparSkin[i] = spar[i].getChild("skin");
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
        head.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
        for (int i = 0; i < 2; i++) { // 0 the left wing (+x), 1 its mirror
            boolean right = i == 1;
            PartDefinition arm = body.addOrReplaceChild("wing" + i, box(right, 0, 20, 0, -1, -1, ARM, 2, 2), PartPose.ZERO);
            arm.addOrReplaceChild("skin", box(right, 0, 0, 0, 0, 0, ARM, DROP, 0), PartPose.ZERO);
            PartDefinition spar = arm.addOrReplaceChild("spar",
                    box(right, 0, 25, 0, -0.5F, -0.5F, SPAR, 1, 1), PartPose.offset(right ? -ARM : ARM, 0, 0));
            spar.addOrReplaceChild("skin", box(right, 18, 0, 0, 0, 0, SPAR, DROP, 0), PartPose.ZERO);
            // the knuckle at the wrist and the thumb claw hooking up from it
            spar.addOrReplaceChild("knuckle", box(right, 24, 20, -1.5F, -1.5F, -1.5F, 3, 3, 3), PartPose.ZERO);
            spar.addOrReplaceChild("claw", box(right, 38, 20, -0.5F, -4, -0.5F, 1, 3, 1),
                    PartPose.offsetAndRotation(0, 0, 0, 0, 0, right ? -0.5F : 0.5F));
        }
        for (String limb : new String[] {"right_arm", "left_arm", "right_leg", "left_leg"}) {
            root.addOrReplaceChild(limb, CubeListBuilder.create(), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    /** A box reaching {@code w} outwards from x; mirrored for the right wing. */
    private static CubeListBuilder box(boolean right, int u, int v, float x, float y, float z, int w, int h, int d) {
        return CubeListBuilder.create().texOffs(u, v).mirror(right).addBox(right ? -x - w : x, y, z, w, h, d);
    }

    @Override
    public void setupAnim(AvatarRenderState state) {
        super.setupAnim(state);
        boolean gliding = EquipmentClient.gliding(state), pack = EquipmentClient.pack(state);
        float beat = Mth.sin(state.ageInTicks * 0.16F);
        for (int i = 0; i < 2; i++) {
            float s = i == 1 ? -1 : 1;
            arm[i].x = s * (pack ? PACK_ROOT : ROOT);
            arm[i].y = 1.5F;
            arm[i].z = 3.6F + (EquipmentClient.chestArmored(state) ? 1.0F : 0.0F);
            arm[i].yRot = -s * (gliding ? 0.22F : 0.12F);
            arm[i].zRot = s * (gliding ? -0.3F + beat * 0.07F : -0.85F);
            spar[i].zRot = s * (gliding ? 0.42F + beat * 0.09F : 2.3F);
            // folded, the membranes are drawn together (more behind a pack, which sits where they would fold to)
            armSkin[i].yScale = gliding ? 1.0F : 0.12F;
            sparSkin[i].yScale = gliding ? 1.0F : pack ? 0.2F : 0.45F;
        }
    }
}
