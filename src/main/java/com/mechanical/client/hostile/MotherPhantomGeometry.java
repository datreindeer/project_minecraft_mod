package com.mechanical.client.hostile;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

/** The Mother Phantom's boxes. Written by scripts/gen_mother_phantom.py: change them there. */
final class MotherPhantomGeometry {
    static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        var body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 23).addBox(-5, -3.5F, -9, 10, 7, 10),
                PartPose.offsetAndRotation(0, 16.5F, 0, 0, 0, 0));
        var hip = body.addOrReplaceChild("hip", CubeListBuilder.create().texOffs(40, 23).addBox(-4, -3, 0, 8, 6, 8),
                PartPose.offsetAndRotation(0, 0, 1, -0.06F, 0, 0));
        var fin = body.addOrReplaceChild("fin", CubeListBuilder.create().texOffs(0, 0).addBox(0, -5, 0, 0, 5, 18),
                PartPose.offsetAndRotation(0, -3.5F, -8, 0, 0, 0));
        var neck = body.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(160, 23).addBox(-3, -2.5F, -6, 6, 5, 7).texOffs(146, 40).addBox(0, -5.5F, -5, 0, 3, 5),
                PartPose.offsetAndRotation(0, -0.5F, -8.5F, 0.12F, 0, 0));
        var head = neck.addOrReplaceChild("head", CubeListBuilder.create().texOffs(72, 23).addBox(-5, -3.5F, -8, 10, 5, 8).texOffs(224, 40).addBox(-3, -0.5F, -12, 6, 2, 4).texOffs(72, 51).addBox(-2, -0.5F, -14, 4, 2, 2),
                PartPose.offsetAndRotation(0, -0.5F, -5.5F, 0.1F, 0, 0));
        var jaw = head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(38, 40).addBox(-4, 0, -7, 8, 2, 7).texOffs(204, 40).addBox(-2.5F, 0, -12, 5, 1, 5).texOffs(110, 40).addBox(-1.5F, -0.7F, -9, 3, 1, 7),
                PartPose.offsetAndRotation(0, 1.5F, -1, 0.18F, 0, 0));
        var tail1 = hip.addOrReplaceChild("tail1", CubeListBuilder.create().texOffs(186, 23).addBox(-2.5F, -1.5F, 0, 5, 4, 8),
                PartPose.offsetAndRotation(0, -1.2F, 7.5F, -0.08F, 0, 0));
        var tail2 = tail1.addOrReplaceChild("tail2", CubeListBuilder.create().texOffs(212, 23).addBox(-1.5F, -1, 0, 3, 3, 9),
                PartPose.offsetAndRotation(0, 0.2F, 7.5F, -0.06F, 0, 0));
        var tail3 = tail2.addOrReplaceChild("tail3", CubeListBuilder.create().texOffs(18, 40).addBox(-1, -0.5F, 0, 2, 2, 8).texOffs(108, 23).addBox(-7, 0.5F, 3, 14, 0, 12),
                PartPose.offsetAndRotation(0, 0.2F, 8.5F, -0.04F, 0, 0));
        var left_horn = head.addOrReplaceChild("left_horn", CubeListBuilder.create().texOffs(92, 40).addBox(-1, -1, 0, 2, 2, 7),
                PartPose.offsetAndRotation(4, -2.8F, -2.5F, 0.45F, 0.42F, 0));
        var left_horn_tip = left_horn.addOrReplaceChild("left_horn_tip", CubeListBuilder.create().texOffs(156, 40).addBox(-0.5F, -0.5F, 0, 1, 1, 6),
                PartPose.offsetAndRotation(0, 0, 6.5F, -0.5F, -0.3F, 0));
        var left_spur = head.addOrReplaceChild("left_spur", CubeListBuilder.create().texOffs(244, 40).addBox(-0.5F, -0.5F, 0, 1, 1, 5),
                PartPose.offsetAndRotation(4.6F, 0.4F, -3, 0.1F, 0.6F, 0));
        var left_brow = head.addOrReplaceChild("left_brow", CubeListBuilder.create().texOffs(44, 51).addBox(-2.5F, -0.5F, -1, 5, 1, 3),
                PartPose.offsetAndRotation(2.9F, -2.6F, -8, 0.1F, 0, -0.28F));
        var left_fang = head.addOrReplaceChild("left_fang", CubeListBuilder.create().texOffs(0, 51).addBox(-0.5F, 0, -0.5F, 1, 4, 1),
                PartPose.offsetAndRotation(2.4F, 1, -12.3F, -0.3F, 0, -0.1F));
        var left_fang_tip = left_fang.addOrReplaceChild("left_fang_tip", CubeListBuilder.create().texOffs(100, 51).addBox(-0.5F, 0, -0.5F, 1, 3, 1),
                PartPose.offsetAndRotation(0, 3.6F, 0, 0.5F, 0, 0));
        var left_row = head.addOrReplaceChild("left_row", CubeListBuilder.create().texOffs(0, 40).addBox(0, 0, 0, 0, 2, 9),
                PartPose.offsetAndRotation(2.9F, 1.4F, -11.5F, 0, 0, 0));
        var left_low_row = jaw.addOrReplaceChild("left_low_row", CubeListBuilder.create().texOffs(236, 23).addBox(0, -2, 0, 0, 2, 9),
                PartPose.offsetAndRotation(2.4F, 0.1F, -11, 0, 0, 0));
        var left_low_tooth = jaw.addOrReplaceChild("left_low_tooth", CubeListBuilder.create().texOffs(104, 51).addBox(-0.5F, -3, -0.5F, 1, 3, 1),
                PartPose.offsetAndRotation(1.8F, 0.2F, -11.4F, 0.2F, 0, 0));
        var left_wing = body.addOrReplaceChild("left_wing", CubeListBuilder.create().texOffs(170, 40).addBox(0, -1, -1, 14, 3, 3).texOffs(68, 40).addBox(-1, -1.5F, -2, 7, 4, 5).texOffs(36, 0).addBox(-4, 0.5F, 0, 18, 0, 20),
                PartPose.offsetAndRotation(4.5F, -2.5F, -7, 0, 0.2F, -0.1F));
        var left_wing_mid = left_wing.addOrReplaceChild("left_wing_mid", CubeListBuilder.create().texOffs(4, 51).addBox(0, -0.5F, -1, 18, 2, 2).texOffs(112, 0).addBox(0, 0.3F, 0, 18, 0, 20),
                PartPose.offsetAndRotation(14, 0, 0, 0, -0.34F, 0.06F));
        var left_claw = left_wing_mid.addOrReplaceChild("left_claw", CubeListBuilder.create().texOffs(84, 51).addBox(-0.5F, -0.5F, -3, 1, 1, 3),
                PartPose.offsetAndRotation(17, 0, -1, 0.35F, -0.25F, 0));
        var left_claw_tip = left_claw.addOrReplaceChild("left_claw_tip", CubeListBuilder.create().texOffs(92, 51).addBox(-0.5F, -0.5F, -3, 1, 1, 3),
                PartPose.offsetAndRotation(0, 0, -2.6F, 0.75F, 0, 0));
        var left_wing_tip = left_wing_mid.addOrReplaceChild("left_wing_tip", CubeListBuilder.create().texOffs(108, 51).addBox(0, 0, -0.5F, 13, 1, 1).texOffs(188, 0).addBox(0, 0.1F, 0, 13, 0, 18),
                PartPose.offsetAndRotation(18, 0, 0, 0, -0.3F, 0.06F));
        var left_leg = hip.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(130, 40).addBox(-1, 0, 0, 2, 2, 6).texOffs(60, 51).addBox(-1.5F, 1, 6, 3, 1, 3),
                PartPose.offsetAndRotation(2.6F, 2.2F, 4, -0.35F, 0.12F, 0));
        var right_horn = head.addOrReplaceChild("right_horn", CubeListBuilder.create().texOffs(92, 40).mirror().addBox(-1, -1, 0, 2, 2, 7),
                PartPose.offsetAndRotation(-4, -2.8F, -2.5F, 0.45F, -0.42F, 0));
        var right_horn_tip = right_horn.addOrReplaceChild("right_horn_tip", CubeListBuilder.create().texOffs(156, 40).mirror().addBox(-0.5F, -0.5F, 0, 1, 1, 6),
                PartPose.offsetAndRotation(0, 0, 6.5F, -0.5F, 0.3F, 0));
        var right_spur = head.addOrReplaceChild("right_spur", CubeListBuilder.create().texOffs(244, 40).mirror().addBox(-0.5F, -0.5F, 0, 1, 1, 5),
                PartPose.offsetAndRotation(-4.6F, 0.4F, -3, 0.1F, -0.6F, 0));
        var right_brow = head.addOrReplaceChild("right_brow", CubeListBuilder.create().texOffs(44, 51).mirror().addBox(-2.5F, -0.5F, -1, 5, 1, 3),
                PartPose.offsetAndRotation(-2.9F, -2.6F, -8, 0.1F, 0, 0.28F));
        var right_fang = head.addOrReplaceChild("right_fang", CubeListBuilder.create().texOffs(0, 51).mirror().addBox(-0.5F, 0, -0.5F, 1, 4, 1),
                PartPose.offsetAndRotation(-2.4F, 1, -12.3F, -0.3F, 0, 0.1F));
        var right_fang_tip = right_fang.addOrReplaceChild("right_fang_tip", CubeListBuilder.create().texOffs(100, 51).mirror().addBox(-0.5F, 0, -0.5F, 1, 3, 1),
                PartPose.offsetAndRotation(0, 3.6F, 0, 0.5F, 0, 0));
        var right_row = head.addOrReplaceChild("right_row", CubeListBuilder.create().texOffs(0, 40).mirror().addBox(0, 0, 0, 0, 2, 9),
                PartPose.offsetAndRotation(-2.9F, 1.4F, -11.5F, 0, 0, 0));
        var right_low_row = jaw.addOrReplaceChild("right_low_row", CubeListBuilder.create().texOffs(236, 23).mirror().addBox(0, -2, 0, 0, 2, 9),
                PartPose.offsetAndRotation(-2.4F, 0.1F, -11, 0, 0, 0));
        var right_low_tooth = jaw.addOrReplaceChild("right_low_tooth", CubeListBuilder.create().texOffs(104, 51).mirror().addBox(-0.5F, -3, -0.5F, 1, 3, 1),
                PartPose.offsetAndRotation(-1.8F, 0.2F, -11.4F, 0.2F, 0, 0));
        var right_wing = body.addOrReplaceChild("right_wing", CubeListBuilder.create().texOffs(170, 40).mirror().addBox(-14, -1, -1, 14, 3, 3).texOffs(68, 40).mirror().addBox(-6, -1.5F, -2, 7, 4, 5).texOffs(36, 0).mirror().addBox(-14, 0.5F, 0, 18, 0, 20),
                PartPose.offsetAndRotation(-4.5F, -2.5F, -7, 0, -0.2F, 0.1F));
        var right_wing_mid = right_wing.addOrReplaceChild("right_wing_mid", CubeListBuilder.create().texOffs(4, 51).mirror().addBox(-18, -0.5F, -1, 18, 2, 2).texOffs(112, 0).mirror().addBox(-18, 0.3F, 0, 18, 0, 20),
                PartPose.offsetAndRotation(-14, 0, 0, 0, 0.34F, -0.06F));
        var right_claw = right_wing_mid.addOrReplaceChild("right_claw", CubeListBuilder.create().texOffs(84, 51).mirror().addBox(-0.5F, -0.5F, -3, 1, 1, 3),
                PartPose.offsetAndRotation(-17, 0, -1, 0.35F, 0.25F, 0));
        var right_claw_tip = right_claw.addOrReplaceChild("right_claw_tip", CubeListBuilder.create().texOffs(92, 51).mirror().addBox(-0.5F, -0.5F, -3, 1, 1, 3),
                PartPose.offsetAndRotation(0, 0, -2.6F, 0.75F, 0, 0));
        var right_wing_tip = right_wing_mid.addOrReplaceChild("right_wing_tip", CubeListBuilder.create().texOffs(108, 51).mirror().addBox(-13, 0, -0.5F, 13, 1, 1).texOffs(188, 0).mirror().addBox(-13, 0.1F, 0, 13, 0, 18),
                PartPose.offsetAndRotation(-18, 0, 0, 0, 0.3F, -0.06F));
        var right_leg = hip.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(130, 40).mirror().addBox(-1, 0, 0, 2, 2, 6).texOffs(60, 51).mirror().addBox(-1.5F, 1, 6, 3, 1, 3),
                PartPose.offsetAndRotation(-2.6F, 2.2F, 4, -0.35F, -0.12F, 0));
        return LayerDefinition.create(mesh, 256, 128);
    }

    private MotherPhantomGeometry() {}
}
