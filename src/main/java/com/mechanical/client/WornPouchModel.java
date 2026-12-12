package com.mechanical.client;

import com.mechanical.Mechanical;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;

/**
 * The Leather Pouches worn in the Hip slots: a small drawstring bag hanging from the waist belt at the front of the right
 * hip (the satchel hangs on the left) for the first slot, and one behind the left hip for the second. Parts of the body, so it follows crouching; moved out over chest armour. Textured
 * by scripts/gen_equipment_textures.py (entity/worn/leather_pouch.png, 32x32; belt as the quiver's).
 */
public class WornPouchModel extends HumanoidModel<AvatarRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "worn_pouch"), "main");
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/worn/leather_pouch.png");
    private static final float POUCH_Z = -2.6F, BACK_POUCH_Z = 2.6F;

    /** The Rune Pouch: the same bag in its own leather, a glowing stone on its front (RUNE_GLOW, full-bright). */
    public static final Identifier RUNE_TEXTURE = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/worn/rune_pouch.png"),
            RUNE_GLOW = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/worn/rune_pouch_glow.png");

    private final ModelPart pouch, backPouch, belt, beltArmored;
    private final boolean runes;

    /** {@code runes}: draws the worn Rune Pouch, else the Leather Pouches (both kinds can hang on one belt). */
    public WornPouchModel(ModelPart root, boolean runes) {
        super(root);
        this.runes = runes;
        this.pouch = body.getChild("pouch");
        this.backPouch = body.getChild("back_pouch");
        this.belt = body.getChild("belt");
        this.beltArmored = body.getChild("belt_armored");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
        head.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);

        body.addOrReplaceChild("belt", CubeListBuilder.create().texOffs(0, 20).addBox(-4.0F, 10.0F, -2.0F, 8, 1, 4, new CubeDeformation(0.6F)), PartPose.ZERO);
        body.addOrReplaceChild("belt_armored", CubeListBuilder.create().texOffs(0, 20).addBox(-4.0F, 10.0F, -2.0F, 8, 1, 4, new CubeDeformation(1.1F)), PartPose.ZERO);

        // the bag (3x3x2) under its gathered, tied neck (2x1x1), hanging from the belt (x < 0 is the right side)
        body.addOrReplaceChild("pouch", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-1.5F, 1.0F, -1.0F, 3, 3, 2)
                .texOffs(0, 6).addBox(-1.0F, 0.0F, -0.5F, 2, 1, 1), PartPose.offsetAndRotation(-2.3F, 10.4F, POUCH_Z, -0.08F, 0.0F, 0.06F));
        // the second Hip slot's pouch: behind the left hip, turned round (its front faces backwards), hanging straight so it
        // stays inside the line of the left arm (x 1..4 of the body's 4) and clear of a quiver behind the right hip
        body.addOrReplaceChild("back_pouch", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-1.5F, 1.0F, -1.0F, 3, 3, 2)
                .texOffs(0, 6).addBox(-1.0F, 0.0F, -0.5F, 2, 1, 1), PartPose.offsetAndRotation(2.5F, 10.4F, BACK_POUCH_Z, -0.08F, (float) Math.PI, 0.0F));

        for (String limb : new String[] {"right_arm", "left_arm", "right_leg", "left_leg"}) {
            root.addOrReplaceChild(limb, CubeListBuilder.create(), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public void setupAnim(AvatarRenderState state) {
        super.setupAnim(state);
        boolean armored = EquipmentClient.chestArmored(state), cloak = EquipmentClient.cloak(state) != null;
        pouch.visible = EquipmentClient.pouch(state, false, runes);
        backPouch.visible = EquipmentClient.pouch(state, true, runes);
        pouch.z = POUCH_Z - (armored ? 1.0F : 0.0F);
        backPouch.z = BACK_POUCH_Z + (armored ? 1.0F : 0.0F) + (cloak ? 1.25F : 0.0F); // out over armour, behind a cape like the quiver
        // one belt: a worn quiver draws the same one (two would flicker in each other), and of two kinds of pouch the leather one
        boolean quiver = EquipmentClient.quiverArrows(state) >= 0 || runes && (EquipmentClient.pouch(state, false, false) || EquipmentClient.pouch(state, true, false));
        belt.visible = !armored && !quiver;
        beltArmored.visible = armored && !quiver;
        if (HoldPoses.rummagingWorn(state)) { // lifted off the belt towards the hands, its neck tipped open
            pouch.z -= 2.0F;
            pouch.y -= 1.5F;
            pouch.xRot = -0.5F;
        }
    }
}
