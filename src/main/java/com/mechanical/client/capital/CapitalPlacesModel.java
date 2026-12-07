package com.mechanical.client.capital;

import com.mechanical.Mechanical;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;

/**
 * The Capital's townspeople (capital/CapitalTownsperson): the worker's model and motion with CapitalPlacesPoses, plus what they need on
 * top: sitting (a key frame whose hip angle is past -1.2: on a bench the shins hang, on the ground they lie flat unless the knee is
 * up), the money counter's scale beam (tilted by the frame's aux rotation), the potter's wheel and the urchin's child-sized head.
 */
public class CapitalPlacesModel extends CapitalWorkerModel {
    public static ModelLayerLocation placesLayer(int role, int gender) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_townsperson"), CapitalPlacesPoses.ROLES[role] + (gender == 0 ? "_m" : "_f"));
    }

    private final ModelPart bodyPart, headPart, beam, wheel, skirtPart, apronPart;
    private final ModelPart[] legs = new ModelPart[2], shins = new ModelPart[2];
    private final boolean child;

    public CapitalPlacesModel(ModelPart root, int role, int gender) {
        this(root, role, gender, CapitalPlacesPoses.FRAMES, CapitalPlacesPoses.ROLES[role], CapitalPlacesPoses.ROLES[role].equals("urchin"));
    }

    /** For the citizens (CapitalCitizenClient): their own key frames, and whether this one is a child. */
    CapitalPlacesModel(ModelPart root, int role, int gender, float[][][][][] frames, String name, boolean child) {
        super(root, role, gender, frames, name);
        this.child = child;
        bodyPart = root.getChild("body");
        headPart = bodyPart.getChild("head");
        skirtPart = bodyPart.hasChild("skirt") ? bodyPart.getChild("skirt") : null;
        apronPart = bodyPart.hasChild("apron_low") ? bodyPart.getChild("apron_low") : null;
        beam = root.hasChild("site") && root.getChild("site").hasChild("beam") ? root.getChild("site").getChild("beam") : null;
        wheel = root.hasChild("site") && root.getChild("site").hasChild("wheel") ? root.getChild("site").getChild("wheel") : null;
        legs[0] = root.getChild("right_leg");
        legs[1] = root.getChild("left_leg");
        shins[0] = legs[0].getChild("right_shin");
        shins[1] = legs[1].getChild("left_shin");
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        boolean sits = false;
        for (int i = 0; i < 2; i++) {
            float hip = v[27 + i];
            if (hip < -1.2F) {
                sits = true;
                legs[i].xRot = hip;
                shins[i].xRot = v[14] > 7.0F && hip > -1.8F ? 0.1F : -hip;
            }
        }
        if (sits) { // cloth lies along the thighs
            if (skirtPart != null) skirtPart.xRot = -1.25F;
            if (apronPart != null) apronPart.xRot = -1.4F;
        }
        if (beam != null) beam.zRot = v[26];
        if (wheel != null && s.w2 > 0.5F) wheel.yRot = s.ageInTicks * 0.45F;
        if (child) headPart.xScale = headPart.yScale = headPart.zScale = 1.14F;
    }
}
