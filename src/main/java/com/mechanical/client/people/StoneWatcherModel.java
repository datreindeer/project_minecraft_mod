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
 * The Stone Watcher: a hooded, faceless keeper that hovers clear of the ground, its robe ending in tatters, a ring of
 * shards turning behind its head and rune tablets circling it. Boxes and skins: scripts/gen_stone_watchers.py
 * (StoneWatcherGeometry); the motion here. While it feeds its stone, both arms go up and everything turns faster.
 */
public class StoneWatcherModel extends EntityModel<StoneWatcherModel.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "stone_watcher"), "main");
    private static final int TABLETS = 4;

    public static class State extends LivingEntityRenderState {
        public int look;
        /** 0 at rest to 1 with the arms fully raised. */
        public float cast;
        /** Corrupt Watchers only: where the dark beams from the hands go, from the feet; and whether this is the Warden. */
        public final java.util.List<net.minecraft.world.phys.Vec3> beams = new java.util.ArrayList<>();
        public boolean warden;
        /** The Lost Watcher: down on its knees, its magic all but gone. */
        public boolean kneeling;
        /** Corrupt Watchers only: the biome colour of their magic, its pale thread, and where the stone pushes back. */
        public int magic, pale;
        public float meet = 1;
    }

    private final ModelPart hover, body, head, skirt, hem, rightArm, leftArm, halo, ring;
    private final ModelPart[] tablets = new ModelPart[TABLETS], tatters;

    public StoneWatcherModel(ModelPart root) {
        super(root, RenderTypes::entityCutout);
        hover = root.getChild("hover");
        body = hover.getChild("body");
        head = hover.getChild("head");
        rightArm = hover.getChild("right_arm");
        leftArm = hover.getChild("left_arm");
        halo = hover.getChild("halo");
        ring = hover.getChild("ring");
        skirt = body.getChild("skirt");
        hem = skirt.getChild("hem");
        tatters = new ModelPart[] {hem.getChild("tatter_front"), hem.getChild("tatter_back")};
        for (int i = 0; i < TABLETS; i++) tablets[i] = ring.getChild("tablet" + i);
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        float t = s.ageInTicks, walk = Math.min(s.walkAnimationSpeed, 1.0F), cast = s.cast;
        hover.y += Mth.sin(t * 0.07F) * 1.1F - 1.5F * cast;
        head.yRot = Mth.clamp(s.yRot, -60.0F, 60.0F) * Mth.DEG_TO_RAD;
        head.xRot = s.xRot * Mth.DEG_TO_RAD - 0.25F * cast;
        body.xRot = 0.1F * walk;
        skirt.xRot = 0.22F * walk + Mth.sin(t * 0.05F) * 0.03F;
        hem.xRot = 0.2F * walk + Mth.sin(t * 0.05F - 1.0F) * 0.05F;
        tatters[0].xRot = Mth.sin(t * 0.11F) * 0.14F + 0.2F * walk;
        tatters[1].xRot = Mth.sin(t * 0.11F + 2.0F) * 0.14F + 0.3F * walk;
        float sway = Mth.sin(t * 0.045F) * 0.05F;
        // at rest: the staff held a little forward in the left hand, the right hand open before it
        leftArm.xRot = Mth.lerp(cast, -0.35F + sway, -2.35F + Mth.sin(t * 0.3F) * 0.06F);
        rightArm.xRot = Mth.lerp(cast, -0.55F - sway, -2.35F - Mth.sin(t * 0.3F) * 0.06F);
        leftArm.zRot = -0.1F - 0.3F * cast;
        rightArm.zRot = 0.1F + 0.3F * cast;
        rightArm.yRot = -0.25F * (1.0F - cast);
        // the shard ring turns behind the head, the tablets circle the whole Watcher and rise when it casts
        halo.zRot = t * 0.025F + cast * Mth.sin(t * 0.09F) * 0.6F;
        float size = 1.0F + 0.25F * cast + 0.03F * Mth.sin(t * 0.13F);
        halo.xScale = halo.yScale = size;
        ring.yRot = t * 0.035F + cast * t * 0.09F;
        for (int i = 0; i < TABLETS; i++) {
            tablets[i].y += Mth.sin(t * 0.09F + i * Mth.HALF_PI) * 2.0F - 6.0F * cast;
            tablets[i].zRot = Mth.sin(t * 0.06F + i * 1.9F) * 0.2F;
        }
        ring.visible = !s.kneeling;
        if (s.kneeling) { // sunk to the ground, bowed, hands in its lap; the shard ring barely turns and has slipped
            float breath = Mth.sin(t * 0.045F);
            hover.y += 8.5F - Mth.sin(t * 0.07F) * 1.1F + breath * 0.25F;
            body.xRot = 0.38F + breath * 0.025F;
            skirt.xRot = -1.15F;
            hem.xRot = -0.35F;
            tatters[0].xRot = -0.1F;
            tatters[1].xRot = -0.2F;
            head.y += 2.0F;
            head.z -= 3.5F;
            head.xRot = 0.62F + breath * 0.03F;
            head.yRot *= 0.3F;
            leftArm.y += 2.0F;
            rightArm.y += 2.0F;
            leftArm.z -= 2.5F;
            rightArm.z -= 2.5F;
            leftArm.xRot = -0.55F;
            rightArm.xRot = -0.5F;
            leftArm.zRot = 0.12F;
            rightArm.zRot = -0.12F;
            halo.zRot = t * 0.004F + 0.5F;
            halo.xScale = halo.yScale = 0.82F;
            halo.y += 3.0F;
        }
    }
}
