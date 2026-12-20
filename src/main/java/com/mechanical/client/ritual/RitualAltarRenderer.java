package com.mechanical.client.ritual;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.ritual.Ritual;
import com.mechanical.ritual.RitualAltarBlockEntity;
import com.mechanical.ritual.RitualBlocks;
import com.mechanical.ritual.RitualCircle;
import com.mechanical.ritual.RitualProps;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * A Ritual Circle, drawn whole from its altar as one sculpture of box models (scripts/gen_ritual_model.py) over the
 * circle's blocks, which only keep the collision: the floor's rings of flags and its kerb, the altar and the claws that
 * cup its bowl, the four obelisks hooked in over it with the chains that bind the Eye, the braziers, and a leaning stone
 * wherever a Ritual Ruin block stands within {@link #REACH} (found by looking, every five seconds). Over the bowl the
 * Eye, turned to whoever looks at it and drawn for him alone: shut while the circle waits (light leaking from between
 * its lids, tied to the bowl under it by a haze and rising motes), its lids parted like jaws on a burning iris with a
 * slit pupil while a ritual runs, a beam of light up out of it; once he has won it, dark, sunk and askew, ash sifting
 * off it, and nothing in the circle burns for him. While the
 * ritual is sealed, the barrier: a translucent wall in the circle's glow (its boss's colour) round the circle at {@link Ritual#BARRIER}, {@link Ritual#HEIGHT}
 * high, bright at the foot and fading up, with a dashed edge along its top and a faint lid.
 */
public class RitualAltarRenderer implements BlockEntityRenderer<RitualAltarBlockEntity, RitualAltarRenderer.State> {
    private static final Identifier WALL = art("ritual_barrier");
    /** The circle's models (scripts/gen_ritual_model.py): the stones are the four last. */
    private static final String[] PIECES = {"floor", "altar", "eye", "obelisk", "brazier", "stone_fang", "stone_twin", "stone_stub", "stone_fallen"};
    private static final int FLOOR = 0, ALTAR = 1, EYE = 2, OBELISK = 3, BRAZIER = 4, STONE = 5, REACH = RitualCircle.R;
    /** By piece and look (RitualProps.GLOW: 0 the Rift's ember, then Ritual.Group order): its skin and what burns on it. */
    private static final Identifier[][] SKIN = new Identifier[PIECES.length][7], LIT = new Identifier[PIECES.length][7];
    /**
     * The glow's deep and light colour (RGB), each group its boss's: ember; Hoarwight's ice blue; the Sun-Scoured King's
     * amber; the Rootmother's sickly yellow-green; the Drowned Mother's drowned green; the Stonehewn's forge orange; the
     * Barrow King's grave-green. Kept in step with GLOWS in scripts/gen_ritual_blocks.py.
     */
    private static final int[][] GLOW = {{0xFF4A1A, 0xFF8A4A}, {0x2E86FF, 0x9AD4FF}, {0xE88A14, 0xFFD27A}, {0x8AB814, 0xDCFA6E},
            {0x46B030, 0xA6FF78}, {0xFF5A12, 0xFFAA50}, {0x3F9A64, 0xA0FFBE}};

    static {
        for (int p = 0; p < PIECES.length; p++)
            for (int look = 0; look < 7; look++) {
                SKIN[p][look] = art("ritual/" + PIECES[p] + "_" + look);
                LIT[p][look] = art("ritual/" + PIECES[p] + "_" + look + "_glow");
            }
    }

    private static ModelLayerLocation layer(int piece) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "ritual_" + PIECES[piece]), "main");
    }

    /** The glow colour {@code k} (0 deep, 1 light) of glow {@code look} at alpha {@code a}. */
    private static int glow(int look, int k, int a) {
        return ARGB.color(a, GLOW[look][k]);
    }
    private static final int FULL = 15728880, SIDES = 72;
    /** The Eye's height over the altar block, and the blood's in its bowl; the Eye's height in its model (62 of its pixels up). */
    private static final float EYE_Y = 3.9F, BOWL_Y = 1.93F, EYE_IN_MODEL = 62 / 16F;

    private static Identifier art(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/" + name + ".png");
    }

    public static class State extends BlockEntityRenderState {
        /** 0 shut, 1 open, 2 cracked. */
        int eye;
        boolean sealed;
        float time;
        int look;
        /** Which way the Eye turns to look at the camera. */
        float eyeYaw;
        List<Stone> stones = List.of();
    }

    /** A leaning stone where a Ritual Ruin block stands: where from the altar block's corner, which model, turned and scaled how. */
    private record Stone(float x, float y, float z, int piece, float yaw, float scale, int look, int light) {}

    private record Scan(long at, List<Stone> stones) {}

    /** The Eye: its lids part by {@code open} (0 shut, 1 wide). */
    private static final class EyeModel extends Model<Float> {
        private final ModelPart up, low;

        EyeModel(ModelPart root) {
            super(root, RenderTypes::entityCutout);
            up = root.getChild("eye").getChild("lid_up");
            low = root.getChild("eye").getChild("lid_low");
        }

        @Override
        public void setupAnim(Float open) {
            super.setupAnim(open);
            up.xRot = -0.62F * open;
            low.xRot = 0.42F * open;
        }
    }

    private final ModelPart[] parts = new ModelPart[PIECES.length];
    private final EyeModel eyeModel;
    private final Map<RitualAltarBlockEntity, Scan> scans = new WeakHashMap<>();

    public RitualAltarRenderer(BlockEntityRendererProvider.Context context) {
        for (int p = 0; p < PIECES.length; p++) parts[p] = context.bakeLayer(layer(p));
        eyeModel = new EyeModel(parts[EYE]);
    }

    /** The stones of its ring: one for every Ritual Ruin block round the altar, looked for again every five seconds. */
    private List<Stone> stones(RitualAltarBlockEntity altar) {
        Level level = altar.getLevel();
        if (level == null) return List.of();
        Scan scan = scans.get(altar);
        if (scan != null && Math.abs(level.getGameTime() - scan.at) < 100) return scan.stones;
        List<Stone> out = new ArrayList<>();
        BlockPos o = altar.getBlockPos();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -REACH; dx <= REACH; dx++)
            for (int dz = -REACH; dz <= REACH; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > REACH + 0.5) continue;
                for (int dy = -7; dy <= 8; dy++) {
                    BlockState s = level.getBlockState(p.set(o.getX() + dx, o.getY() + dy, o.getZ() + dz));
                    if (!s.is(RitualBlocks.RUIN.get())) continue;
                    long seed = Mth.getSeed(p);
                    float r1 = (seed >> 8 & 255) / 255F, r2 = (seed >> 16 & 255) / 255F;
                    int shape = s.getValue(RitualProps.Ruin.SHAPE);
                    // 0 tall leaning: a fang, or two from one foot; 1 stub; 2 fallen; 3 shard: the small twin
                    int piece = STONE + (shape == 0 ? r1 < 0.7F ? 0 : 1 : shape == 1 ? 2 : shape == 2 ? 3 : 1);
                    // rubble inside the ring; out on it the tall ones tower
                    float scale = d < RitualCircle.RING - 0.75 ? 0.4F + 0.3F * r2 : shape == 0 ? 0.95F + 0.5F * r2 : 0.8F + 0.4F * r2;
                    // where the ground drops beside it a wide foot, loose rubble or a fallen length would hang in the air:
                    // there it is a lone fang no wider than its block
                    boolean ledge = false;
                    for (Direction side : Direction.Plane.HORIZONTAL) ledge |= !ground(level, p.relative(side).below());
                    if (piece == STONE + 3) // it lies in toward the altar, three blocks long
                        for (int k = 1; k <= 3 && d > 0; k++)
                            ledge |= !ground(level, p.offset(-(int) Math.round(dx / d * k), -1, -(int) Math.round(dz / d * k)));
                    if (ledge) {
                        piece = STONE;
                        scale = Math.min(scale, 0.9F);
                    }
                    out.add(new Stone(dx + 0.5F, dy, dz + 0.5F, piece, (float) Mth.atan2(dx, dz) + (r1 - 0.5F) * 0.6F, scale,
                            s.getValue(RitualProps.Ruin.LOOK), LightCoordsUtil.getLightCoords(level, p)));
                }
            }
        scan = new Scan(level.getGameTime(), List.copyOf(out));
        scans.put(altar, scan);
        return scan.stones;
    }

    private static boolean ground(Level level, BlockPos at) {
        return level.getBlockState(at).isFaceSturdy(level, at, Direction.UP);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(RitualAltarBlockEntity altar, State state, float partialTicks, Vec3 camera,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(altar, state, partialTicks, camera, breakProgress);
        var me = Minecraft.getInstance().player;
        state.eye = me != null && altar.usedBy().contains(me.getUUID()) ? 2 : altar.running() ? 1 : 0;
        state.sealed = altar.sealed();
        state.look = RitualProps.look(altar.group());
        state.time = (altar.getLevel() == null ? 0 : altar.getLevel().getGameTime() % 24000) + partialTicks;
        Vec3 centre = Vec3.atBottomCenterOf(altar.getBlockPos());
        state.eyeYaw = (float) Mth.atan2(centre.x - camera.x, centre.z - camera.z); // a model's front is -z
        state.stones = stones(altar);
    }

    /** One of the circle's models standing at (x, y, z) from the altar block's corner, its front turned by {@code yaw}. */
    private void piece(PoseStack pose, SubmitNodeCollector collector, int piece, int look, float x, float y, float z, float yaw, float scale,
            int light, int tint, int lit) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.rotate(new Quaternionf().rotationY(yaw));
        pose.scale(-scale, -scale, scale); // as an entity's model: y down, its feet at 24 pixels
        pose.translate(0, -1.501F, 0);
        collector.submitModelPart(parts[piece], pose, RenderTypes.entityCutout(SKIN[piece][look]), light, OverlayTexture.NO_OVERLAY, null, tint, 0);
        if (lit != 0) collector.submitModelPart(parts[piece], pose, RenderTypes.eyes(LIT[piece][look]), FULL, OverlayTexture.NO_OVERLAY, null, lit, 0);
        pose.popPose();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        float t = state.time;
        // what burns: dimmed and breathing while the circle waits, full while a ritual runs, dead once he has won it
        boolean spent = state.eye == 2, open = state.eye == 1;
        float burn = spent ? 0 : open ? 0.92F + 0.08F * Mth.sin(t * 0.25F) : 0.62F + 0.12F * Mth.sin(t * 0.06F);
        int lit = spent ? 0 : ARGB.colorFromFloat(1, burn, burn, burn), tint = spent ? ARGB.color(255, 190, 186, 182) : -1;
        int look = state.look, light = state.lightCoords;
        piece(pose, collector, FLOOR, look, 0.5F, 0, 0.5F, 0, 1, light, tint, lit);
        piece(pose, collector, ALTAR, look, 0.5F, 0, 0.5F, 0, 1, light, tint, lit);
        for (int k = 0; k < 4; k++) {
            float a = Mth.PI / 4 + k * Mth.HALF_PI, b = k * Mth.HALF_PI; // obelisks at (+-4, +-4), braziers at 7 on the sides
            piece(pose, collector, OBELISK, look, 0.5F + Mth.sin(a) * 5.657F, 0, 0.5F + Mth.cos(a) * 5.657F, a, 1, light, tint, lit);
            piece(pose, collector, BRAZIER, look, 0.5F + Mth.sin(b) * 7, 0, 0.5F + Mth.cos(b) * 7, b, 1, light, tint, lit);
        }
        for (Stone s : state.stones) piece(pose, collector, s.piece, s.look, s.x, s.y - 0.06F * s.scale, s.z, s.yaw, s.scale, s.light, tint, lit);
        // the Eye, turned to the camera, bobbing a little; once broken, sunk lower and hanging askew
        float y = spent ? EYE_Y - 0.35F : EYE_Y + Mth.sin(t * 0.05F) * 0.06F;
        pose.pushPose();
        pose.translate(0.5F, y, 0.5F);
        pose.rotate(new Quaternionf().rotationY(state.eyeYaw));
        if (spent) pose.rotate(new Quaternionf().rotationZ(0.24F));
        pose.scale(-1, -1, 1);
        pose.translate(0, EYE_IN_MODEL - 1.5F, 0); // the Eye's own middle at the origin: the model has it EYE_IN_MODEL over its feet at 1.5
        Float lids = open ? 0.9F + 0.1F * Mth.sin(t * 0.11F) : 0F;
        collector.submitModel(eyeModel, lids, pose, RenderTypes.entityCutout(SKIN[EYE][look]), light, OverlayTexture.NO_OVERLAY, tint, null, 0);
        if (!spent) collector.submitModel(eyeModel, lids, pose, RenderTypes.eyes(LIT[EYE][look]), FULL, OverlayTexture.NO_OVERLAY, lit, null, 0);
        pose.popPose();
        if (state.eye == 0) tether(pose, collector, camera, t, y, state.look);
        if (state.eye == 2) ash(pose, collector, camera, t, y);
        if (state.eye == 1) beam(pose, collector, t, y + 0.75F, state.look);
        if (state.sealed) wall(pose, collector, t, state.look);
    }

    /** What ties the shut Eye to its bowl: a faint haze rising from the blood, and embers drifting up it into the lid. */
    private static void tether(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, float t, float eyeY, int look) {
        float top = eyeY - 0.5F;
        pose.pushPose();
        pose.translate(0.5F, BOWL_Y, 0.5F);
        float pulse = 0.75F + 0.25F * Mth.sin(t * 0.06F);
        collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(WALL, true), (last, buffer) -> {
            int foot = glow(look, 0, (int) (70 * pulse)), head = glow(look, 1, (int) (26 * pulse));
            float scroll = -t * 0.02F, hh = top - BOWL_Y;
            for (int i = 0; i < 2; i++) { // two crossed sheets, seen from anywhere
                float ax = i == 0 ? 1 : 0, az = 1 - ax;
                for (float side : new float[] {1, -1}) {
                    wallVertex(last, buffer, -0.42F * ax * side, 0, -0.42F * az * side, 0, scroll, foot);
                    wallVertex(last, buffer, 0.42F * ax * side, 0, 0.42F * az * side, 1, scroll, foot);
                    wallVertex(last, buffer, 0.16F * ax * side, hh, 0.16F * az * side, 1, scroll + 1, head);
                    wallVertex(last, buffer, -0.16F * ax * side, hh, -0.16F * az * side, 0, scroll + 1, head);
                }
            }
        });
        pose.popPose();
        motes(pose, collector, camera, t, BOWL_Y + 0.05F, top, 0.03F, ARGB.red(GLOW[look][1]), ARGB.green(GLOW[look][1]), ARGB.blue(GLOW[look][1]));
    }

    /** Over a broken Eye: grey ash sifting down off it into the dead bowl. */
    private static void ash(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, float t, float eyeY) {
        motes(pose, collector, camera, t, eyeY - 0.1F, BOWL_Y + 0.05F, 0.025F, 150, 140, 132);
    }

    /** Six small specks travelling from {@code from} to {@code to} on a loop, swaying, fading in and out at the ends. */
    private static void motes(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, float t, float from, float to, float size,
            int r, int g, int b) {
        for (int i = 0; i < 6; i++) {
            float phase = (t * 0.012F + i / 6.0F) % 1F;
            float swayX = Mth.sin(t * 0.07F + i * 2.1F) * 0.22F, swayZ = Mth.cos(t * 0.05F + i * 1.3F) * 0.22F;
            pose.pushPose();
            pose.translate(0.5F + swayX, from + (to - from) * phase, 0.5F + swayZ);
            pose.rotate(new Quaternionf(camera.orientation));
            int c = ARGB.color((int) (230 * Mth.sin(phase * Mth.PI)), r, g, b);
            collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(WALL, true), (last, buffer) -> {
                wallVertex(last, buffer, -size, -size, 0, 0, 0, c);
                wallVertex(last, buffer, size, -size, 0, 1, 0, c);
                wallVertex(last, buffer, size, size, 0, 1, 1, c);
                wallVertex(last, buffer, -size, size, 0, 0, 1, c);
                wallVertex(last, buffer, -size, size, 0, 0, 1, c);
                wallVertex(last, buffer, size, size, 0, 1, 1, c);
                wallVertex(last, buffer, size, -size, 0, 1, 0, c);
                wallVertex(last, buffer, -size, -size, 0, 0, 0, c);
            });
            pose.popPose();
        }
    }

    /** A soft beam out of the open Eye's pupil up into the sky, slit-thin at the pupil, widening as it climbs. */
    private static void beam(PoseStack pose, SubmitNodeCollector collector, float t, float from, int look) {
        pose.pushPose();
        pose.translate(0.5F, from, 0.5F);
        pose.rotate(new Quaternionf().rotationY(t * 0.02F));
        collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(WALL, true), (last, buffer) -> {
            int foot = glow(look, 1, 110), top = glow(look, 0, 0);
            for (int i = 0; i < 6; i++) {
                double a = i / 6.0 * Math.PI * 2, b = (i + 1) / 6.0 * Math.PI * 2;
                float x0 = (float) Math.cos(a), z0 = (float) Math.sin(a), x1 = (float) Math.cos(b), z1 = (float) Math.sin(b);
                wallVertex(last, buffer, x0 * 0.08F, 0, z0 * 0.08F, 0, 0, foot);
                wallVertex(last, buffer, x1 * 0.08F, 0, z1 * 0.08F, 1, 0, foot);
                wallVertex(last, buffer, x1 * 1.4F, 40, z1 * 1.4F, 1, 4, top);
                wallVertex(last, buffer, x0 * 1.4F, 40, z0 * 1.4F, 0, 4, top);
            }
        });
        pose.popPose();
    }

    /** The barrier: a ring of faces, bright at the foot, fading up, a dashed bright band along the top, a faint lid. */
    private static void wall(PoseStack pose, SubmitNodeCollector collector, float t, int look) {
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        float r = (float) Ritual.BARRIER, hgt = (float) Ritual.HEIGHT, scroll = t * 0.01F;
        float pulse = 0.85F + 0.15F * Mth.sin(t * 0.12F);
        collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(WALL, true), (last, buffer) -> {
            int foot = glow(look, 0, (int) (115 * pulse)), top = glow(look, 1, 8);
            int dash = glow(look, 1, (int) (230 * pulse));
            for (int i = 0; i < SIDES; i++) {
                double a = i / (double) SIDES * Math.PI * 2, b = (i + 1) / (double) SIDES * Math.PI * 2;
                float x0 = (float) Math.cos(a) * r, z0 = (float) Math.sin(a) * r, x1 = (float) Math.cos(b) * r, z1 = (float) Math.sin(b) * r;
                float u0 = i / 8.0F, u1 = (i + 1) / 8.0F;
                // the wall, both faces (seen from in and out)
                for (int side = 0; side < 2; side++) {
                    float[][] q = side == 0 ? new float[][] {{x0, z0, u0}, {x1, z1, u1}} : new float[][] {{x1, z1, u1}, {x0, z0, u0}};
                    wallVertex(last, buffer, q[0][0], 0, q[0][1], q[0][2], scroll, foot);
                    wallVertex(last, buffer, q[1][0], 0, q[1][1], q[1][2], scroll, foot);
                    wallVertex(last, buffer, q[1][0], hgt, q[1][1], q[1][2], scroll + 4, top);
                    wallVertex(last, buffer, q[0][0], hgt, q[0][1], q[0][2], scroll + 4, top);
                }
                // dashes along the top edge: every other face, turning slowly
                if ((i + (int) (t * 0.1F)) % 2 == 0)
                    for (int side = 0; side < 2; side++) {
                        float[][] q = side == 0 ? new float[][] {{x0, z0}, {x1, z1}} : new float[][] {{x1, z1}, {x0, z0}};
                        wallVertex(last, buffer, q[0][0], hgt - 0.12F, q[0][1], 0, 0, dash);
                        wallVertex(last, buffer, q[1][0], hgt - 0.12F, q[1][1], 1, 0, dash);
                        wallVertex(last, buffer, q[1][0], hgt, q[1][1], 1, 0.1F, dash);
                        wallVertex(last, buffer, q[0][0], hgt, q[0][1], 0, 0.1F, dash);
                    }
                // a bright seam where it meets the floor
                for (int side = 0; side < 2; side++) {
                    float[][] q = side == 0 ? new float[][] {{x0, z0}, {x1, z1}} : new float[][] {{x1, z1}, {x0, z0}};
                    wallVertex(last, buffer, q[0][0], 0.02F, q[0][1], 0, 0, dash);
                    wallVertex(last, buffer, q[1][0], 0.02F, q[1][1], 1, 0, dash);
                    wallVertex(last, buffer, q[1][0], 0.3F, q[1][1], 1, 0.1F, foot);
                    wallVertex(last, buffer, q[0][0], 0.3F, q[0][1], 0, 0.1F, foot);
                }
                // the lid: a faint fan over the circle
                int lid = glow(look, 0, 14);
                wallVertex(last, buffer, 0, hgt, 0, 0.5F, 0.5F, lid);
                wallVertex(last, buffer, 0, hgt, 0, 0.5F, 0.5F, lid);
                wallVertex(last, buffer, x1, hgt, z1, 1, 0, lid);
                wallVertex(last, buffer, x0, hgt, z0, 0, 0, lid);
                wallVertex(last, buffer, x0, hgt, z0, 0, 0, lid); // seen from under it too
                wallVertex(last, buffer, x1, hgt, z1, 1, 0, lid);
                wallVertex(last, buffer, 0, hgt, 0, 0.5F, 0.5F, lid);
                wallVertex(last, buffer, 0, hgt, 0, 0.5F, 0.5F, lid);
            }
        });
        pose.popPose();
    }

    private static void wallVertex(PoseStack.Pose last, VertexConsumer buffer, float x, float y, float z, float u, float v, int colour) {
        buffer.addVertex(last, x, y, z).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL).setNormal(last, 0, 1, 0);
    }

    @Override
    public AABB getRenderBoundingBox(RitualAltarBlockEntity altar) {
        return new AABB(altar.getBlockPos()).inflate(REACH + 2, 9, REACH + 2).expandTowards(0, 44, 0);
    }

    @Override
    public int getViewDistance() {
        return 160; // a circle is a landmark
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(RitualBlocks.ALTAR_ENTITY.get(), RitualAltarRenderer::new);
        }

        @SubscribeEvent
        static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(layer(FLOOR), RitualGeometry::floor);
            event.registerLayerDefinition(layer(ALTAR), RitualGeometry::altar);
            event.registerLayerDefinition(layer(EYE), RitualGeometry::eye);
            event.registerLayerDefinition(layer(OBELISK), RitualGeometry::obelisk);
            event.registerLayerDefinition(layer(BRAZIER), RitualGeometry::brazier);
            event.registerLayerDefinition(layer(STONE), RitualGeometry::stone_fang);
            event.registerLayerDefinition(layer(STONE + 1), RitualGeometry::stone_twin);
            event.registerLayerDefinition(layer(STONE + 2), RitualGeometry::stone_stub);
            event.registerLayerDefinition(layer(STONE + 3), RitualGeometry::stone_fallen);
        }
    }
}
