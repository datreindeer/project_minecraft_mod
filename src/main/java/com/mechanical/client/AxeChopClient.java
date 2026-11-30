package com.mechanical.client;

import com.mechanical.FallenLogBlock;
import com.mechanical.FelledLogEntity;
import com.mechanical.Mechanical;
import com.mechanical.SawItem;
import com.mechanical.TreeCutBlock;
import com.mechanical.TreeChopping;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

/**
 * Chopping a fallen tree (a Fallen Log, a felled log, a stump) with an axe: a two-handed overhead blow, the axe high over
 * the head and down onto the log (TreeChopping's heavy WHACK swing, {@link TreeChopping#CHOP_TICKS} long, which every
 * client is sent). Third person here (from HumanoidModelMixin), first person in {@link FirstPersonHolds}. A standing
 * tree gets a level side swing instead ({@link TreeCutBlock}). And on a fallen or natural standing
 * tree the left button does what the right one does with an axe or saw (chop, saw) instead of breaking it: while it is
 * held there, the use key is held for it.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class AxeChopClient {
    /** The use key is held down by us (the attack key is on a fallen tree). */
    private static boolean mirroring;

    /** Is this the overhead chop's swing (its progress then is {@code swingAnimation})? */
    public static boolean chopping(HumanoidRenderState state) {
        return whack(state, TreeChopping.CHOP_TICKS);
    }

    /** Is this the level side swing into a standing trunk ({@link TreeCutBlock})? */
    public static boolean sideChopping(HumanoidRenderState state) {
        return whack(state, TreeCutBlock.SIDE_CHOP_TICKS);
    }

    private static boolean whack(HumanoidRenderState state, int ticks) {
        var swing = state.currentSwing;
        return swing != null && swing.hand() == InteractionHand.MAIN_HAND && swing.animation().type() == SwingAnimationType.WHACK
                && swing.animation().duration() == ticks && state.swingAnimation > 0;
    }

    /**
     * The strike of a side chop, by how far the player's middle is from the trunk's face (blocks): right arm xRot and
     * yRot, the axe turned in the hand about the arm (pitch, then turn), the bend at the waist, the shoulders put forward
     * (px), left arm xRot and yRot. Solved so the head bites the notch at chest height, the haft near level: choked up
     * across the body close in, straight out and bent into the blow farther off. Beyond the last row it can't reach.
     */
    private static final float[][] STRIKE = {
        {0.60F, -1.70F, 0.40F, 0.48F, 1.46F, 0.00F, 0.0F, -1.76F, 1.08F},
        {0.75F, -1.50F, 0.10F, 0.13F, 1.32F, 0.00F, 0.0F, -1.66F, 0.90F},
        {0.90F, -1.47F, 0.04F, -0.26F, 1.21F, 0.00F, 0.0F, -1.66F, 0.84F},
        {1.05F, -1.40F, -0.25F, -0.86F, 0.50F, 0.00F, 0.0F, -1.66F, 0.66F},
        {1.20F, -1.47F, -0.35F, -1.09F, 0.00F, 0.12F, 0.2F, -1.72F, 0.64F},
        {1.35F, -1.51F, -0.35F, -1.14F, 0.00F, 0.30F, 0.5F, -1.76F, 0.64F},
        {1.50F, -1.55F, -0.34F, -1.19F, 0.00F, 0.40F, 1.7F, -1.78F, 0.64F}};
    /** The notch's height over the feet that {@link #STRIKE} is solved for. */
    private static final float CHEST = 1.48F;
    /** Where the notch is: how far ahead of the player's middle, and how high over the feet. */
    private static final ContextKey<float[]> NOTCH = new ContextKey<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "side_chop_notch"));

    @SubscribeEvent
    static void renderStateModifiers(RegisterRenderStateModifiersEvent event) {
        event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
            @Override
            public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
                if (sideChopping(state) && TreeCutBlock.facingTrunk(avatar) && avatar.pick(5.0, 1.0F, false) instanceof BlockHitResult hit)
                    state.setRenderData(NOTCH, new float[] {(float) hit.getLocation().subtract(avatar.position()).horizontalDistance(),
                            (float) (hit.getBlockPos().getY() + 0.5 - avatar.getY())});
            }
        });
    }

    private static float strikeAt(float distance, int column) {
        int i = 1;
        while (i < STRIKE.length - 1 && distance > STRIKE[i][0]) i++;
        float[] a = STRIKE[i - 1], b = STRIKE[i];
        return Mth.lerp(Mth.clamp((distance - a[0]) / (b[0] - a[0]), 0, 1), a[column], b[column]);
    }

    /** The pose at the strike for the notch where it is: {@link #STRIKE}'s columns after the distance. */
    private static float[] strike(HumanoidRenderState state) {
        float[] notch = state.getRenderData(NOTCH);
        float distance = notch == null ? 0.9F : notch[0], height = notch == null ? CHEST : notch[1];
        float[] out = new float[STRIKE[0].length - 1];
        for (int c = 0; c < out.length; c++) out[c] = strikeAt(distance, c + 1);
        // a notch lower than the chest: the swing brought down to it, with a deeper bend; higher: raised as far as it goes
        float low = Mth.clamp(CHEST - height, -0.7F, 1.0F);
        float swing = low * (low < 0 ? 0.9F : Mth.clampedLerp((distance - 0.75F) / 0.6F, 1.4F, 0.9F));
        out[0] += swing;
        out[6] += swing;
        if (low > 0) {
            out[2] -= low * Mth.clampedLerp((distance - 0.75F) / 0.3F, 0.45F, 0.0F);
            out[4] = Mth.lerp(low, out[4], Math.max(out[4], distance > 1.3F ? 0.6F : 0.4F));
        }
        // never bent so far that the head goes into the bark (head: 4 px ahead of the neck, 0.94 px to a model px)
        out[4] = Math.min(out[4], (float) Math.asin(Mth.clamp((distance * 16 / 0.9375F - 4) / 12, 0, 1)));
        return out;
    }

    /** Both hands on the haft, the torso wound back to the right (r 1) and unwound into the trunk (0), the axe level. */
    private static void poseSideArms(HumanoidModel<?> model, HumanoidRenderState state, float r) {
        float[] s = strike(state);
        float body = Mth.lerp(r, -0.25F, 0.65F), sin = Mth.sin(body) * 5, cos = Mth.cos(body) * 5;
        float lean = s[4] * (1 - r), back = -12 * Mth.sin(lean), down = 12 * (1 - Mth.cos(lean));
        model.body.yRot = body;
        model.body.xRot = lean; // bent at the waist: the body turns about the neck, so neck and shoulders go ahead of the hips
        model.body.y += down;
        model.body.z += back;
        model.head.y += down;
        model.head.z += back;
        model.rightArm.x = -cos;
        model.leftArm.x = cos;
        model.rightArm.z = sin + back - s[5] * (1 - r);
        model.leftArm.z = -sin + back - s[5] * (1 - r);
        model.rightArm.y += down;
        model.leftArm.y += down;
        model.rightArm.xRot = Mth.lerp(r, s[0], -1.35F);
        model.rightArm.yRot = Mth.lerp(r, s[1], 1.2F);
        model.leftArm.xRot = Mth.lerp(r, s[6], -1.5F); // across the chest to the haft
        model.leftArm.yRot = Mth.lerp(r, s[7], 1.55F);
        model.rightArm.zRot = model.leftArm.zRot = 0;
    }

    /** The axe turned in the hand so its haft lies near level into the notch (mixin HeldToolMixin). */
    public static void turnAxe(HumanoidRenderState state, HumanoidArm arm, PoseStack pose) {
        if (!sideChopping(state) || state.swimAmount > 0 || arm != state.mainArm) return;
        float[] s = strike(state);
        float in = 1 - raise(state.swingAnimation);
        pose.rotate(Axis.ZP.rotation((arm == HumanoidArm.RIGHT ? 1 : -1) * s[3] * in));
        pose.rotate(Axis.XP.rotation(s[2] * in));
    }

    /** How far up the axe is over a chop's progress {@code p}: it comes down onto the log first (0: struck), rises over the head (1) and waits there for the next. */
    public static float raise(float p) {
        if (p < 0.12F) return 1 - smooth(p / 0.12F);
        if (p < 0.7F) return smooth((p - 0.12F) / 0.58F);
        return 1;
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** End of HumanoidModel#setupAnim: both arms up over the head with the axe, and down. */
    public static void poseArms(HumanoidModel<?> model, HumanoidRenderState state) {
        if (state.swimAmount > 0) return;
        if (sideChopping(state)) poseSideArms(model, state, raise(state.swingAnimation));
        if (!chopping(state)) return;
        float r = raise(state.swingAnimation);
        model.body.yRot = 0; // undo vanilla's swing twist and the arms it moved with it
        model.rightArm.x = -5;
        model.rightArm.z = 0;
        model.leftArm.x = 5;
        model.leftArm.z = 0;
        // both hands together on the handle: turned in when low and forward, tilted in when straight up
        float x = Mth.lerp(r, -0.7F, -2.9F), turn = 0.45F * (1 - r), tilt = 0.45F * r;
        model.rightArm.xRot = model.leftArm.xRot = x;
        model.rightArm.yRot = -turn;
        model.leftArm.yRot = turn;
        model.rightArm.zRot = tilt;
        model.leftArm.zRot = -tilt;
        model.body.xRot = 0.12F * (1 - r); // a little bend into the blow
    }

    /** A fallen tree, or a natural tree's trunk that the left button works instead of mining, under the crosshair. */
    private static boolean onTree(Minecraft mc) {
        HitResult hit = mc.hitResult;
        if (hit instanceof EntityHitResult e) return e.getEntity() instanceof FelledLogEntity;
        return hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK && (mc.level.getBlockState(b.getBlockPos()).getBlock() instanceof FallenLogBlock
                || !mc.player.isCreative() && TreeCutBlock.canCut(mc.player, b.getBlockPos()));
    }

    private static boolean cutter(Player player) {
        ItemStack held = player.getMainHandItem();
        return held.is(ItemTags.AXES) || held.getItem() instanceof SawItem;
    }

    private static boolean leftOnTree(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.gui.screen() == null && mc.options.keyAttack.isDown() && cutter(mc.player) && onTree(mc);
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (leftOnTree(mc)) {
            mc.options.keyUse.setDown(true);
            mirroring = true;
        } else if (mirroring) {
            mirroring = false;
            mc.options.keyUse.setDown(false);
        }
    }

    /** The left button on such a tree with an axe or saw doesn't hit or break it (the use key does its work). */
    @SubscribeEvent
    static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isAttack() && leftOnTree(Minecraft.getInstance())) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    private AxeChopClient() {}
}
