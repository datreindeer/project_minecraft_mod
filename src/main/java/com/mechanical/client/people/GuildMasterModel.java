package com.mechanical.client.people;

import com.mechanical.Mechanical;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Guild Master (people.GuildMaster): the Wizard's boxes and motion (WizardModel) with a high collar, stoles and a long
 * cape in three hinged lengths (GuildMasterGeometry, scripts/gen_wizards.py build_guild). The cape sways while he stands,
 * streams back as he walks, each length bending further than the one above, and hangs plumb when he leans to cast. Keep in
 * step with gen_wizards.guild_pose (the preview).
 */
public class GuildMasterModel extends WizardModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "guild_master"), "main");

    private final ModelPart capeTop, capeMid, capeHem;

    public GuildMasterModel(ModelPart root) {
        super(root);
        capeTop = root.getChild("body").getChild("cape_top");
        capeMid = capeTop.getChild("cape_mid");
        capeHem = capeMid.getChild("cape_hem");
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float walk = Math.min(1.0F, s.walkAnimationSpeed * 1.6F), sway = Mth.sin(s.ageInTicks * 0.07F) * 0.03F;
        float flutter = Mth.sin(s.walkAnimationPos * 0.6662F) * 0.06F * walk;
        float lean = s.cast * 0.1F - s.recoil * 0.06F - s.hurt * 0.14F;
        capeTop.xRot += 0.4F * walk + sway - lean;
        capeMid.xRot += 0.18F * walk + sway * 1.5F + flutter;
        capeHem.xRot += 0.14F * walk + sway * 2.0F + flutter * 1.5F;
    }
}
