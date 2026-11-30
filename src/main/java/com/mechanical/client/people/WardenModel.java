package com.mechanical.client.people;

import com.mechanical.Mechanical;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Warden of the Rift: a Watcher grown into something more. Antlers with burning tips, a crystal over his brow, a bone
 * half-mask, spiked shoulders, a long rune cape, a red heart that beats before his chest and a second ring of blades
 * turning behind the first. Boxes and skin: scripts/gen_corrupt_waystone.py (WardenGeometry); the rest is the Watcher's.
 */
public class WardenModel extends StoneWatcherModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "rift_warden"), "main");

    private final ModelPart diadem, cape, capeMid, capeEnd, heart, crownRing;

    public WardenModel(ModelPart root) {
        super(root);
        ModelPart hover = root.getChild("hover");
        diadem = hover.getChild("head").getChild("diadem");
        cape = hover.getChild("body").getChild("cape");
        capeMid = cape.getChild("cape_mid");
        capeEnd = capeMid.getChild("cape_end");
        heart = hover.getChild("heart");
        crownRing = hover.getChild("crown_ring");
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks, cast = s.cast;
        diadem.y += Mth.sin(t * 0.1F) * 0.9F - 2.0F * cast;
        diadem.yRot += t * (0.05F + 0.1F * cast);
        // the cape stirs in a wind that is not there, and streams out when he draws on his magic
        cape.xRot += Mth.sin(t * 0.06F) * 0.05F + 0.22F * cast;
        capeMid.xRot += Mth.sin(t * 0.06F - 0.9F) * 0.09F + 0.16F * cast;
        capeEnd.xRot += Mth.sin(t * 0.09F - 1.9F) * 0.16F + 0.14F * cast;
        // two quick beats and a rest
        float beat = (t % 24) / 24.0F;
        float swell = 1.0F + 0.28F * (float) (Math.exp(-Math.pow((beat - 0.1F) * 14, 2)) + 0.7 * Math.exp(-Math.pow((beat - 0.3F) * 14, 2)));
        heart.xScale = heart.yScale = heart.zScale = swell;
        heart.yRot = t * 0.04F;
        heart.y += Mth.sin(t * 0.08F) * 0.8F - 3.0F * cast;
        crownRing.zRot = -t * (0.014F + 0.03F * cast);
        crownRing.xScale = crownRing.yScale = 1.0F + 0.2F * cast;
    }
}
