package com.mechanical.client.people;

import com.mechanical.Mechanical;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The thing out of the stone: a gaunt, horned, bat-winged wretch with the corruption burning through its ribs. Boxes and
 * skin: scripts/gen_corrupt_waystone.py (RiftWretchGeometry). It beats its wings fast and, held and drained, thrashes.
 */
public class RiftWretchModel extends EntityModel<RiftWretchModel.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "rift_wretch"), "main");

    public static class State extends LivingEntityRenderState {
        /** 0 whole to 1 drained empty. */
        public float drained;
        /** The beam to the Warden's hands from the wretch's chest, or null while it is still free. */
        public net.minecraft.world.phys.Vec3 beam;
        /** Its captor's colours. */
        public int magic, pale;
        /** Loose (rift/RiftFlyer) and so drawn bigger. */
        public boolean free;
    }

    private final ModelPart torso, head, jaw, rightWing, leftWing, rightTip, leftTip, rightArm, leftArm, rightLeg, leftLeg, tail, tailEnd;

    public RiftWretchModel(ModelPart root) {
        super(root, RenderTypes::entityCutout);
        torso = root.getChild("torso");
        head = torso.getChild("head");
        jaw = head.getChild("jaw");
        rightWing = torso.getChild("right_wing");
        leftWing = torso.getChild("left_wing");
        rightTip = rightWing.getChild("right_tip");
        leftTip = leftWing.getChild("left_tip");
        rightArm = torso.getChild("right_arm");
        leftArm = torso.getChild("left_arm");
        rightLeg = torso.getChild("right_leg");
        leftLeg = torso.getChild("left_leg");
        tail = torso.getChild("tail");
        tailEnd = tail.getChild("tail_end");
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks, held = s.beam == null ? 0 : 1, flap = Mth.sin(t * (0.9F + 0.5F * held));
        float limp = s.drained * s.drained;
        torso.y += Mth.sin(t * 0.3F) * 1.2F;
        torso.xRot += 0.35F - 0.75F * held; // held, it is arched back toward the Warden
        torso.zRot = held * Mth.sin(t * 0.8F) * 0.22F * (1 - limp);
        // the long-fingered wings beat up and down, the tips a little behind, and sweep back a touch on the down stroke
        float beat = flap * 0.6F * (1 - 0.6F * limp), lag = Mth.sin(t * (0.9F + 0.5F * held) - 0.9F) * 0.45F * (1 - 0.6F * limp);
        rightWing.zRot += beat;
        leftWing.zRot -= beat;
        rightWing.yRot = 0.2F + flap * 0.15F;
        leftWing.yRot = -rightWing.yRot;
        rightTip.zRot += lag;
        leftTip.zRot -= lag;
        head.xRot += -0.2F - 0.5F * held + held * Mth.sin(t * 1.3F) * 0.15F;
        head.yRot = held * Mth.sin(t * 0.95F) * 0.35F;
        jaw.xRot = 0.15F + held * (0.45F + 0.2F * Mth.sin(t * 1.7F)); // screaming
        rightArm.xRot = -0.5F + Mth.sin(t * 0.7F) * (0.3F + 0.6F * held);
        leftArm.xRot = -0.5F + Mth.sin(t * 0.7F + 2.1F) * (0.3F + 0.6F * held);
        rightArm.zRot = 0.3F + 0.5F * held;
        leftArm.zRot = -rightArm.zRot;
        rightLeg.xRot = 0.5F + Mth.sin(t * 0.6F + 1.0F) * (0.2F + 0.5F * held);
        leftLeg.xRot = 0.5F + Mth.sin(t * 0.6F + 3.4F) * (0.2F + 0.5F * held);
        tail.xRot += Mth.sin(t * 0.35F) * 0.25F;
        tail.yRot = Mth.sin(t * 0.5F) * 0.4F;
        tailEnd.yRot = Mth.sin(t * 0.5F - 1.1F) * 0.6F;
    }
}
