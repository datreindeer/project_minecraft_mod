package com.mechanical.client.people;

import com.mechanical.Mechanical;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Eldrin, the old scholar (scripts/gen_eldrin.py makes the boxes and the skin): stooped over his open book, breathing,
 * the beard stirring; he reads until someone comes near and then looks up, and now and then turns a page.
 */
public class EldrinModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "eldrin"), "main");

    private final ModelPart body, head, beard2, beard3, rightArm, rightFore;

    public EldrinModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        beard2 = head.getChild("beard").getChild("beard2");
        beard3 = beard2.getChild("beard3");
        rightArm = body.getChild("right_arm");
        rightFore = rightArm.getChild("right_forearm");
    }

    @Override
    public void setupAnim(LivingEntityRenderState s) {
        super.setupAnim(s);
        float t = s.ageInTicks;
        body.y += Mth.sin(t * 0.07F) * 0.15F;
        head.yRot = Mth.clamp(s.yRot, -60.0F, 60.0F) * Mth.DEG_TO_RAD;
        head.xRot += s.xRot * Mth.DEG_TO_RAD * 0.8F + Mth.sin(t * 0.045F) * 0.04F;
        beard2.zRot += Mth.sin(t * 0.06F) * 0.04F;
        beard3.zRot += Mth.sin(t * 0.06F - 0.6F) * 0.06F;
        // a page turned: the right hand lifts from the book and sweeps across
        float tick = t % 200.0F;
        float turn = tick < 24.0F ? Mth.sin(tick / 24.0F * Mth.PI) : 0.0F;
        rightArm.xRot -= turn * 0.2F;
        rightFore.zRot += turn * 0.5F;
    }
}
