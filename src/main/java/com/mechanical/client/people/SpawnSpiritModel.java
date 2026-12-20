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
 * The Spawn Spirit: a pale blue apparition with long hair and a circlet, a wheel of light turning behind its head, bell
 * sleeves whose tails hang straight down, two ribbons, its robe thinning into a tail of light that sways under it, three
 * stars circling it. Boxes and skins: scripts/gen_spawn_monument.py (SpawnSpiritGeometry); the motion here. Drawn
 * translucent. While it draws the orbs' light its arms rise over its head, the wheel and the stars spin faster.
 */
public class SpawnSpiritModel extends EntityModel<SpawnSpiritModel.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "spawn_spirit"), "main");

    public static class State extends LivingEntityRenderState {
        /** 0 at rest to 1 with the arms fully raised. */
        public float cast;
    }

    private final ModelPart hover, head, halo, mane, maneEnd, motes;
    /** Right, then left. */
    private final ModelPart[] arm = new ModelPart[2], fore = new ModelPart[2], drape = new ModelPart[2],
            ribbon = new ModelPart[2], ribbonEnd = new ModelPart[2];
    private final ModelPart[] tail = new ModelPart[5], mote = new ModelPart[3];

    public SpawnSpiritModel(ModelPart root) {
        super(root, RenderTypes::entityTranslucent);
        hover = root.getChild("hover");
        ModelPart body = hover.getChild("body");
        head = hover.getChild("head");
        halo = head.getChild("halo");
        mane = head.getChild("mane");
        maneEnd = mane.getChild("mane_end");
        for (int i = 0; i < 2; i++) {
            String side = i == 0 ? "right" : "left";
            arm[i] = hover.getChild(side + "_arm");
            fore[i] = arm[i].getChild(side + "_fore");
            drape[i] = fore[i].getChild(side + "_drape");
            ribbon[i] = body.getChild("ribbon_" + side);
            ribbonEnd[i] = ribbon[i].getChild("ribbon_" + side + "_end");
        }
        motes = hover.getChild("motes");
        tail[0] = body.getChild("skirt");
        for (int i = 1; i < 5; i++) tail[i] = tail[i - 1].getChild("tail" + i);
        for (int i = 0; i < 3; i++) mote[i] = motes.getChild("mote" + i);
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks, cast = s.cast;
        hover.y += Mth.sin(t * 0.06F) * 1.2F - 1.0F * cast;
        head.yRot = Mth.clamp(s.yRot, -70.0F, 70.0F) * Mth.DEG_TO_RAD;
        head.xRot = s.xRot * Mth.DEG_TO_RAD - 0.3F * cast;
        mane.xRot += Mth.sin(t * 0.05F) * 0.06F + 0.1F * cast;
        maneEnd.xRot += Mth.sin(t * 0.05F - 0.9F) * 0.1F + 0.12F * cast;
        halo.zRot = t * 0.012F + cast * t * 0.03F;
        halo.xScale = halo.yScale = 1.0F + 0.03F * Mth.sin(t * 0.09F) + 0.14F * cast;
        // the tail of light swings like something in slow water, each piece a little behind the one above
        for (int i = 0; i < 5; i++) {
            tail[i].xRot += Mth.sin(t * 0.07F - i * 0.7F) * 0.07F;
            tail[i].zRot = Mth.sin(t * 0.05F - i * 0.9F) * 0.06F * (i + 1) * 0.5F;
        }
        // at rest the hands are held a little open, palms out, as if in greeting
        float sway = Mth.sin(t * 0.045F) * 0.06F;
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1.0F : -1.0F;
            arm[i].xRot += side * sway + cast * -2.0F;
            arm[i].zRot += side * cast * 0.55F;
            fore[i].xRot += -side * sway * 0.5F + cast * 0.3F;
            // the tail of each sleeve hangs straight down whatever the arm does
            drape[i].xRot = -(arm[i].xRot + fore[i].xRot) + Mth.sin(t * 0.06F + i) * 0.06F;
            drape[i].zRot = -arm[i].zRot;
            // the ribbons float behind it, each a little out of step
            ribbon[i].xRot += Mth.sin(t * 0.06F + i * 1.7F) * 0.12F + 0.25F * cast;
            ribbon[i].zRot += Mth.sin(t * 0.045F + i * 2.3F) * 0.08F;
            ribbonEnd[i].xRot += Mth.sin(t * 0.06F + i * 1.7F - 1.0F) * 0.18F;
        }
        motes.yRot = t * 0.045F + cast * t * 0.08F;
        for (int i = 0; i < 3; i++) {
            mote[i].y += Mth.sin(t * 0.08F + i * 2.1F) * 2.5F - 4.0F * cast;
            mote[i].xRot = t * 0.1F + i;
            mote[i].yRot = t * 0.13F;
        }
    }
}
