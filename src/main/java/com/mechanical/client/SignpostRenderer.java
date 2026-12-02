package com.mechanical.client;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.worldgen.Signposts;
import com.mechanical.worldgen.Signposts.Dest;
import com.mechanical.worldgen.Signposts.Part;
import com.mechanical.worldgen.Signposts.SignpostBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The arms of a Signpost (Signposts.SignpostBlockEntity): each an arrow-ended plank (the {@code arm_*} states of the block,
 * three lengths, drawn as moving blocks), turned about the post to the true bearing of its place, with the place's name and
 * the distance burned into both faces. The shortest arm that holds the text at full size is used; a very long name shrinks to fit the longest.
 * Arm geometry: scripts/gen_signpost.py (an arm lies along +x from the post's axis, x = 0 in the model, its plank 8 px high and 2 thick).
 */
public class SignpostRenderer implements BlockEntityRenderer<SignpostBlockEntity, SignpostRenderer.State> {
    /** Arm lengths from the post's axis (px) of the three arm models, and the text space on the plank: from 4 px to 4 px short of the tip. */
    static final int[] LENGTH = {20, 26, 32};
    static final float TEXT_FROM = 4, TEXT_SHORT = 4, PLANK = 8;
    /** Text scale: px of model per px of font, at most; a font px of 1 is 0.376 px, a letter about 3 px high. */
    static final float TEXT_PX = 0.376F;
    /** Height of each arm's bottom edge (px above the post's foot) for 1, 2 and 3 arms, top arm first. */
    static final float[][] SLOTS = {{17}, {20, 10}, {21, 12, 3}};

    public static class State extends BlockEntityRenderState {
        final List<Dest> dests = new ArrayList<>();
        int sx, sz;
        final List<MovingBlockRenderState> arms = new ArrayList<>();
    }

    private final Font font;

    public SignpostRenderer(BlockEntityRendererProvider.Context context) {
        font = context.font();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SignpostBlockEntity post, State state, float partialTicks, Vec3 camera,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(post, state, partialTicks, camera, breakProgress);
        state.dests.clear();
        state.dests.addAll(post.dests());
        state.sx = post.getBlockPos().getX();
        state.sz = post.getBlockPos().getZ();
        state.arms.clear();
        for (int i = 0; i < state.dests.size(); i++) {
            MovingBlockRenderState arm = new MovingBlockRenderState();
            arm.blockPos = post.getBlockPos();
            arm.randomSeedPos = post.getBlockPos();
            if (post.getLevel() instanceof ClientLevel level) {
                arm.biome = level.getBiome(post.getBlockPos());
                arm.cardinalLighting = level.cardinalLighting();
                arm.lightEngine = level.getLightEngine();
            }
            state.arms.add(arm);
        }
    }

    /** The label's two lines: the place and the distance. */
    private static FormattedCharSequence[] lines(Dest d, int sx, int sz) {
        int m = (int) Math.round(d.distance(sx, sz));
        Component far = m >= 1000 ? Component.translatable("block.mechanical.signpost.km", String.format(java.util.Locale.ROOT, "%.1f", m / 1000.0))
                : Component.translatable("block.mechanical.signpost.m", m);
        return new FormattedCharSequence[] {d.label().getVisualOrderText(), far.getVisualOrderText()};
    }

    /** Index of the arm model for text {@code width} font px wide: the shortest that fits at full size, else the longest. */
    static int armFor(float width) {
        for (int i = 0; i < LENGTH.length; i++) if (width * TEXT_PX <= LENGTH[i] - TEXT_SHORT - TEXT_FROM) return i;
        return LENGTH.length - 1;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        int n = state.dests.size();
        if (n == 0) return;
        float[] slots = SLOTS[Math.min(n, SLOTS.length) - 1];
        for (int i = 0; i < n && i < SLOTS.length; i++) {
            Dest d = state.dests.get(i);
            FormattedCharSequence[] lines = lines(d, state.sx, state.sz);
            float width = Math.max(font.width(lines[0]), font.width(lines[1]));
            int model = armFor(width);
            float room = LENGTH[model] - TEXT_SHORT - TEXT_FROM;
            float px = Math.min(TEXT_PX, room / Math.max(1, width)); // px of model per px of font
            float bottom = slots[i];

            pose.pushPose();
            pose.translate(0.5F, bottom / 16, 0.5F);
            pose.rotateDegrees(Axis.YP, Signposts.yaw(d.x() + 0.5 - (state.sx + 0.5), d.z() + 0.5 - (state.sz + 0.5)));
            MovingBlockRenderState arm = state.arms.get(i);
            arm.blockState = Signposts.lower().setValue(Signposts.PART, Part.values()[Part.ARM_SHORT.ordinal() + model]);
            pose.pushPose();
            pose.translate(0, 0, -0.5F); // the model is centred on z = 8
            collector.submitMovingBlock(pose, arm, 0);
            pose.popPose();

            float centre = (TEXT_FROM + room / 2) / 16, s = px / 16;
            int colour = Signposts.colour(d.kind());
            for (int face = 0; face < 2; face++) {
                pose.pushPose();
                pose.translate(centre, PLANK / 2 / 16, 0);
                if (face == 1) pose.rotateDegrees(Axis.YP, 180); // the far face reads the right way round too
                pose.translate(0, 0, 1.0F / 16 + 0.002F);
                pose.scale(s, -s, s);
                for (int line = 0; line < 2; line++)
                    collector.submitText(pose, -font.width(lines[line]) / 2.0F, (line - 1) * 9 + 0.5F, lines[line], false, Font.DisplayMode.POLYGON_OFFSET,
                            state.lightCoords, colour, 0, 0);
                pose.popPose();
            }
            pose.popPose();
        }
    }

    /** Arms reach two blocks from the post and stand up to two blocks high. */
    @Override
    public AABB getRenderBoundingBox(SignpostBlockEntity post) {
        var p = post.getBlockPos();
        return new AABB(p.getX() - 2.2, p.getY(), p.getZ() - 2.2, p.getX() + 3.2, p.getY() + 2, p.getZ() + 3.2);
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(Signposts.SIGNPOST_ENTITY.get(), SignpostRenderer::new);
        }
    }
}
