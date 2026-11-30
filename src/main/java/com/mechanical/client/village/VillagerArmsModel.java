package com.mechanical.client.village;

import java.util.EnumSet;
import java.util.Set;

import com.mechanical.Mechanical;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.VillagerLikeModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/**
 * A villager with free arms: the vanilla head (10 high, nose, hat and hat rim for profession hats), body, robe and legs, but
 * two arms that swing and take the humanoid arm poses (empty, item, bow, block...) instead of the crossed-arms part. Every
 * box reads the vanilla villager texture layout, so villager.png, the biome type, profession and level overlays (and any
 * texture painted to the same layout) line up:
 * <ul>
 * <li>upper arm 4x8x4 at (44,22): the crossed arms' upper-arm boxes, the sleeve;</li>
 * <li>forearm 4x3x4 at (40,38): inside the crossed arms' bridge (8x4x4 at 40,38), the cuff of the sleeve;</li>
 * <li>hand 3x3x3 poking 2 px out of the cuff: its sides read the lowest rows of the head's sides (16,12 -> rows 15..17) and
 * its palm the head's left side (17..19, 15..17). No vanilla type, profession or level overlay paints those rows (they are
 * the jaw under every hat and beard), so the hand is always the bare skin of the base texture. The vanilla bridge is fully
 * covered by every biome's sleeve, which is why villagers never showed hands before.</li>
 * </ul>
 * The baby model keeps vanilla's baby layout and turns its two little crossed hands (at 36,15 and 16,15) into free sleeves
 * with a small bare hand read from the side of its head (baby overlays only paint the hat layer there).
 */
public class VillagerArmsModel<S extends VillagerArmsRenderState> extends HumanoidModel<S> implements VillagerLikeModel<S> {
    public static final ModelLayerLocation ADULT = layer("main");
    public static final ModelLayerLocation ADULT_NO_HAT = layer("no_hat");
    public static final ModelLayerLocation BABY = layer("baby");
    public static final ModelLayerLocation BABY_NO_HAT = layer("baby_no_hat");
    private static final Set<Direction> SIDES = EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);
    // Direction.UP is the face at the box's max y, the bottom in model space (y points down)
    private static final Set<Direction> PALM = EnumSet.of(Direction.UP);

    private final boolean baby;

    public VillagerArmsModel(ModelPart root) {
        super(root);
        this.baby = root.hasChild("bb_main");
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "villager_arms"), name);
    }

    public static MeshDefinition createAdultMesh() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -10, -4, 8, 10, 8), PartPose.ZERO);
        PartDefinition hat = head.addOrReplaceChild("hat",
                CubeListBuilder.create().texOffs(32, 0).addBox(-4, -10, -4, 8, 10, 8, new CubeDeformation(0.51F)), PartPose.ZERO);
        hat.addOrReplaceChild("hat_rim", CubeListBuilder.create().texOffs(30, 47).addBox(-8, -8, -6, 16, 16, 1),
                PartPose.rotation((float) (-Math.PI / 2), 0, 0));
        head.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(24, 0).addBox(-1, -1, -6, 2, 4, 2), PartPose.offset(0, -2, 0));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 20).addBox(-4, 0, -3, 8, 12, 6), PartPose.ZERO);
        body.addOrReplaceChild("jacket", CubeListBuilder.create().texOffs(0, 38).addBox(-4, 0, -3, 8, 20, 6, new CubeDeformation(0.5F)), PartPose.ZERO);
        root.addOrReplaceChild("right_arm", arm(false, -3), PartPose.offset(-5, 2, 0));
        root.addOrReplaceChild("left_arm", arm(true, -1), PartPose.offset(5, 2, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 22).addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(-2, 12, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(0, 22).mirror().addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(2, 12, 0));
        return mesh;
    }

    /** Sleeve (shoulder to elbow), cuff, and a narrower bare hand coming out of the cuff; x0 is the arm's inner/outer edge as in HumanoidModel. */
    private static CubeListBuilder arm(boolean mirror, float x0) {
        return CubeListBuilder.create().mirror(mirror)
                .texOffs(44, 22).addBox(x0, -2, -2, 4, 8, 4)
                .texOffs(40, 38).addBox(x0, 6, -2, 4, 3, 4)
                .texOffs(16, 12).addBox(x0 + 0.5F, 8, -1.5F, 3, 3, 3, SIDES)
                .texOffs(11, 15).addBox(x0 + 0.5F, 8, -1.5F, 3, 3, 3, PALM);
    }

    public static MeshDefinition createBabyMesh() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("right_arm", babyArm(36), PartPose.offset(-3.3F, 16.5F, 0));
        root.addOrReplaceChild("left_arm", babyArm(16), PartPose.offset(3.3F, 16.5F, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(8, 23).addBox(-1, -0.5F, -1, 2, 3, 2), PartPose.offset(-1, 21.5F, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(0, 23).addBox(-1, -0.5F, -1, 2, 3, 2), PartPose.offset(1, 21.5F, 0));
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -3.5F, 8, 8, 7), PartPose.offset(0, 16, 0));
        head.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(0, 30).addBox(-4, -4, -3.5F, 8, 8, 7, new CubeDeformation(0.3F)), PartPose.offset(0, -4, 0));
        head.addOrReplaceChild("hat_rim", CubeListBuilder.create().texOffs(0, 45).addBox(-7, -0.5F, -6, 14, 1, 12), PartPose.offset(0, -4.5F, 0));
        head.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(23, 0).addBox(-1, 0, -0.5F, 2, 2, 1), PartPose.offset(0, -2, -4));
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 15).addBox(-2, -2.75F, -1.5F, 4, 5, 3), PartPose.offset(0, 18.75F, 0));
        root.addOrReplaceChild("bb_main", CubeListBuilder.create().texOffs(16, 21).addBox(-2.5F, -8, -1.5F, 4, 6, 3, new CubeDeformation(0.2F)),
                PartPose.offset(0.5F, 24, 0));
        return mesh;
    }

    /** A baby's sleeve (vanilla's little crossed-hand box) and a small bare hand from the side of its head, which baby overlays leave bare. */
    private static CubeListBuilder babyArm(int u) {
        return CubeListBuilder.create().texOffs(u, 15).addBox(-1, -0.5F, -1, 2, 3, 2)
                .texOffs(0, 8).addBox(-0.75F, 2.5F, -0.75F, 1.5F, 1.5F, 1.5F);
    }

    private static MeshDefinition noHat(MeshDefinition mesh) {
        mesh.getRoot().clearChild("head").clearRecursively();
        return mesh;
    }

    public static LayerDefinition adult() {
        return LayerDefinition.create(createAdultMesh(), 64, 64);
    }

    public static LayerDefinition adultNoHat() {
        return LayerDefinition.create(noHat(createAdultMesh()), 64, 64);
    }

    public static LayerDefinition baby() {
        return LayerDefinition.create(createBabyMesh(), 64, 64);
    }

    public static LayerDefinition babyNoHat() {
        return LayerDefinition.create(noHat(createBabyMesh()), 64, 64);
    }

    @Override
    public void setupAnim(S state) {
        float speed = state.walkAnimationSpeed;
        // robed villagers take short steps: vanilla villager legs swing half as far as a humanoid's, so do the arms
        state.walkAnimationSpeed = speed * 0.5F;
        super.setupAnim(state);
        state.walkAnimationSpeed = speed;
        if (state.isUnhappy) {
            head.zRot = 0.3F * Mth.sin(0.45F * state.ageInTicks);
            head.xRot = 0.4F;
        }
    }

    @Override
    public void translateToHand(HumanoidRenderState state, HumanoidArm arm, PoseStack poseStack) {
        super.translateToHand(state, arm, poseStack);
        // ItemInHandLayer grips at the bottom front of a 12 px humanoid arm (a baby's at 4.5 below its shoulder): move the grip
        // into this hand, which ends 1 px lower and is 3 px deep
        poseStack.translate(0, (baby ? -1.0F : 1.0F) / 16.0F, 0.5F / 16.0F);
    }

    /** The crossed-arms item spot (VillagerLikeModel, used by vanilla layers): the main hand. */
    @Override
    public void translateToArms(S state, PoseStack poseStack) {
        translateToHand(state, state.mainArm, poseStack);
    }
}
