package com.mechanical.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mechanical.FallenLogBlock;
import com.mechanical.Mechanical;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * A log block drawn as textured boxes (FelledLogRenderer; TreeCutRenderer for a standing one), so a cut can be carved into it: the block's own face
 * textures (from its model) on whatever is left of each outer face, the saw kerf's texture on the walls and floor of the
 * cut. The cut is a slot 1/8 wide through the middle of the block, its plane across the log (normal along local z) or
 * along it (normal along local x), opening from the top or a side and reaching {@code depth} (0..1) in.
 */
public final class LogMesh {
    /** Half the kerf's width. */
    private static final float W = 1 / 16.0F;
    /** Per block state: each face's four corners (position, uv) and sprite, from the model; rebuilt if the model changes (a resource reload). */
    private record Face(float[][] pos, float[][] uv) {}
    private record Faces(BlockStateModel model, Face[] faces) {}
    private static final Map<BlockState, Faces> FACES = new HashMap<>();
    private static TextureAtlasSprite kerf;
    private static BlockStateModel kerfFrom;

    /** The way a cut opens: up, +x, -x, +z, -z (index in a cut code, see {@link #draw}). */
    private static final Direction[] OPENINGS = {Direction.UP, Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};

    /** Plane of a level cut into a standing log (normal y); it opens from a side. For 0 and 1 see {@link #draw}. */
    public static final int LEVEL = 2;

    private static final float[] SLOT = {0, 0.5F - W, 0.5F + W, 1};

    /** The cut code of a cut in {@code plane} opening towards {@code open} (see {@link #draw}). */
    public static int code(int plane, Direction open) {
        return plane * 8 + Math.max(0, List.of(OPENINGS).indexOf(open));
    }

    /**
     * Draws the unit block of {@code state} at the pose's origin with a cut: {@code code} = plane * 8 + opening (plane 0:
     * across the log, normal z; 1: along it, normal x; {@link #LEVEL}; opening an index into {@link #OPENINGS}),
     * {@code depth} 0..1.
     */
    public static void draw(PoseStack.Pose pose, VertexConsumer buffer, BlockState state, int code, float depth, int light) {
        carve(pose, buffer, state, code, SLOT, new float[] {0, depth <= 0.001F ? 0 : depth, 0}, light, null);
    }

    /**
     * As {@link #draw}, the kerf any profile: the block in slices along the plane's normal, slice i from {@code bounds[i]}
     * to {@code bounds[i + 1]} and cut {@code depths[i]} (0..1) in from the opening (the two outer slices uncut).
     * {@code shade}: for a block standing in the world (unturned pose), its faces shaded as the world's blocks are, so it
     * matches its neighbours; null: lit as an entity.
     */
    public static void carve(PoseStack.Pose pose, VertexConsumer buffer, BlockState state, int code, float[] bounds, float[] depths, int light,
            @Nullable CardinalLighting shade) {
        Face[] faces = faces(state);
        if (faces == null) return;
        int plane = code / 8, n = plane == 1 ? 0 : plane == LEVEL ? 1 : 2; // the axis normal to the kerf's plane
        Direction open = OPENINGS[Math.min(OPENINGS.length - 1, code % 8)];
        if (open.getAxis().ordinal() == n) open = n == 1 ? Direction.SOUTH : Direction.UP; // can't open along its own normal
        int o = open.getAxis().ordinal();
        boolean oPos = open.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        for (int i = 0; i < depths.length; i++) slice(pose, buffer, faces, light, shade, bounds, depths, i, n, o, oPos);
    }

    /**
     * What is left of slice {@code i}: the block's faces where it is on the outside, the kerf's floor where it is cut, and
     * the kerf's walls where a neighbouring slice is cut deeper.
     */
    private static void slice(PoseStack.Pose pose, VertexConsumer buffer, Face[] faces, int light, @Nullable CardinalLighting shade, float[] bounds, float[] depths, int i, int n, int o, boolean oPos) {
        float depth = depths[i];
        float[] min = {0, 0, 0}, max = {1, 1, 1};
        min[n] = bounds[i];
        max[n] = bounds[i + 1];
        if (oPos) max[o] = 1 - depth;
        else min[o] = depth;
        boolean solid = max[o] - min[o] > 0.001F;
        for (Direction d : Direction.values()) {
            int k = d.getAxis().ordinal();
            boolean pos = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            float plane = pos ? max[k] : min[k];
            boolean outer = plane <= 0.0001F || plane >= 0.9999F;
            if (k == n && !outer) { // against the next slice: kerf wall over what that one has cut away and this one hasn't
                float other = depths[i + (pos ? 1 : -1)];
                if (other - depth <= 0.001F) continue;
                float[] wMin = min.clone(), wMax = max.clone();
                wMin[o] = oPos ? 1 - other : depth;
                wMax[o] = oPos ? 1 - depth : other;
                quad(pose, buffer, light, shade, d, plane, wMin, wMax, null, kerf());
            } else if (!solid) {
                continue;
            } else if (outer) {
                quad(pose, buffer, light, shade, d, plane, min, max, faces[d.ordinal()], null);
            } else if (k == o && pos == oPos) {
                quad(pose, buffer, light, shade, d, plane, min, max, null, kerf());
            }
        }
    }

    /** One face: the rect min..max on the plane normal to {@code d}; uv from the block's face (by position) or the whole kerf sprite. */
    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, int light, @Nullable CardinalLighting shade, Direction d, float plane, float[] min, float[] max, Face face, TextureAtlasSprite sprite) {
        if (face == null && sprite == null) return;
        int k = d.getAxis().ordinal(), u = (k + 1) % 3, v = (k + 2) % 3;
        boolean pos = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        float[][] corners = {{min[u], min[v]}, {max[u], min[v]}, {max[u], max[v]}, {min[u], max[v]}};
        // shaded as a block: the face's own shade in the colour, and a normal up so the entity light adds none of its own
        float nx = shade == null ? d.getStepX() : 0, ny = shade == null ? d.getStepY() : 1, nz = shade == null ? d.getStepZ() : 0;
        int grey = shade == null ? 255 : Math.round(shade.byFace(d) * 255);
        int colour = 0xFF000000 | grey << 16 | grey << 8 | grey;
        for (int i = 0; i < 4; i++) {
            float[] c = corners[pos ? i : 3 - i]; // counter-clockwise seen from outside
            float[] p = new float[3];
            p[k] = plane;
            p[u] = c[0];
            p[v] = c[1];
            float tu, tv;
            if (face != null) {
                float[] t = uvAt(face, u, v, c[0], c[1]);
                tu = t[0];
                tv = t[1];
            } else { // the kerf sprite over the face, its height along the cut's depth
                tu = sprite.getU(c[0]);
                tv = sprite.getV(c[1]);
            }
            buffer.addVertex(pose, p[0], p[1], p[2]).setColor(colour).setUv(tu, tv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        }
    }

    /** The block face's uv at (a, b) on its plane (axes u, v): bilinear between its corners. */
    private static float[] uvAt(Face f, int u, int v, float a, float b) {
        float aMin = Float.MAX_VALUE, aMax = -Float.MAX_VALUE, bMin = Float.MAX_VALUE, bMax = -Float.MAX_VALUE;
        for (float[] p : f.pos) {
            aMin = Math.min(aMin, p[u]);
            aMax = Math.max(aMax, p[u]);
            bMin = Math.min(bMin, p[v]);
            bMax = Math.max(bMax, p[v]);
        }
        float s = aMax - aMin < 1.0E-4F ? 0 : (a - aMin) / (aMax - aMin), t = bMax - bMin < 1.0E-4F ? 0 : (b - bMin) / (bMax - bMin);
        float[][] corner = new float[4][]; // (aMin,bMin), (aMax,bMin), (aMax,bMax), (aMin,bMax)
        for (int i = 0; i < 4; i++) {
            float[] p = f.pos[i];
            boolean hiA = p[u] > (aMin + aMax) / 2, hiB = p[v] > (bMin + bMax) / 2;
            corner[hiA ? (hiB ? 2 : 1) : (hiB ? 3 : 0)] = f.uv[i];
        }
        for (float[] c : corner) if (c == null) return f.uv[0];
        float u0 = corner[0][0] + (corner[1][0] - corner[0][0]) * s, v0 = corner[0][1] + (corner[1][1] - corner[0][1]) * s;
        float u1 = corner[3][0] + (corner[2][0] - corner[3][0]) * s, v1 = corner[3][1] + (corner[2][1] - corner[3][1]) * s;
        return new float[] {u0 + (u1 - u0) * t, v0 + (v1 - v0) * t};
    }

    private static List<BakedQuad> quads(BlockStateModel model, Direction d) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(RandomSource.create(42L), parts);
        List<BakedQuad> out = new ArrayList<>();
        for (BlockStateModelPart part : parts) out.addAll(part.getQuads(d));
        return out;
    }

    /** Each face of the block's model (the face quad covering most of it), or null without a model. */
    private static Face[] faces(BlockState state) {
        BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
        if (model == null) return null;
        Faces cached = FACES.get(state);
        if (cached != null && cached.model == model) return cached.faces;
        Face[] faces = new Face[6];
        for (Direction d : Direction.values()) {
            List<BakedQuad> qs = new ArrayList<>(quads(model, d));
            if (qs.isEmpty()) for (BakedQuad q : quads(model, null)) if (q.direction() == d) qs.add(q);
            BakedQuad best = null;
            float bestArea = -1;
            for (BakedQuad q : qs) {
                float area = area(q, d);
                if (area > bestArea) {
                    bestArea = area;
                    best = q;
                }
            }
            if (best == null) continue;
            float[][] pos = new float[4][3], uv = new float[4][2];
            for (int i = 0; i < 4; i++) {
                var p = best.position(i);
                pos[i] = new float[] {p.x(), p.y(), p.z()};
                long packed = best.packedUV(i);
                uv[i] = new float[] {UVPair.unpackU(packed), UVPair.unpackV(packed)};
            }
            faces[d.ordinal()] = new Face(pos, uv);
        }
        FACES.put(state, new Faces(model, faces));
        return faces;
    }

    private static float area(BakedQuad q, Direction d) {
        int k = d.getAxis().ordinal(), u = (k + 1) % 3, v = (k + 2) % 3;
        float aMin = Float.MAX_VALUE, aMax = -Float.MAX_VALUE, bMin = Float.MAX_VALUE, bMax = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            var p = q.position(i);
            float[] c = {p.x(), p.y(), p.z()};
            aMin = Math.min(aMin, c[u]);
            aMax = Math.max(aMax, c[u]);
            bMin = Math.min(bMin, c[v]);
            bMax = Math.max(bMax, c[v]);
        }
        return (aMax - aMin) * (bMax - bMin);
    }

    /** The saw kerf's sprite (from the sawn Fallen Log model, which uses it), found once per model set. */
    private static TextureAtlasSprite kerf() {
        BlockState sawn = Mechanical.FALLEN_LOGS.get("oak").get().defaultBlockState().setValue(FallenLogBlock.SAWN, 4);
        BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(sawn);
        if (kerf != null && kerfFrom == model) return kerf;
        kerfFrom = model;
        kerf = null;
        for (Direction d : Direction.values()) for (BakedQuad q : quads(model, d)) if (isKerf(q)) kerf = q.materialInfo().sprite();
        if (kerf == null) for (BakedQuad q : quads(model, null)) if (isKerf(q)) kerf = q.materialInfo().sprite();
        if (kerf == null) kerf = model.particleMaterial().sprite();
        return kerf;
    }

    private static boolean isKerf(BakedQuad q) {
        return q.materialInfo().sprite().contents().name().getPath().contains("saw_kerf");
    }

    private LogMesh() {}
}
