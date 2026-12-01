package com.mechanical.client;

import com.mechanical.Mechanical;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Cave sounds (docs/caves-upgrade-plan.md phase 3), client-side only, while CaveDarkness counts you as under ground: water
 * dripping somewhere near with its echo answering off the rock, pebbles trickling down, and deeper down the far rumble of
 * a rockfall. The deeper you are ({@link #depth}: 0 at y {@link #SHALLOW}, 1 at y {@link #DEEP}), the more often, and the
 * more of it is rumble. Vanilla sound events only, queued through NightAmbience.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CaveAmbience {
    static final int SHALLOW = 40, DEEP = -60;
    /** Ticks between sounds: GAP_SHALLOW near the surface down to GAP_DEEP at the bottom, plus up to as much again. */
    static final int GAP_SHALLOW = 240, GAP_DEEP = 80;
    private static final SoundEvent DRIP = SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, PLINK = SoundEvents.POINTED_DRIPSTONE_DRIP_WATER_INTO_CAULDRON;
    private static int ticks, next = GAP_SHALLOW;

    /** 0 at y SHALLOW and above, 1 at y DEEP and below. */
    static float depth(double y) {
        return Mth.clamp((float) (SHALLOW - y) / (SHALLOW - DEEP), 0F, 1F);
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null || mc.isPaused() || ++ticks < next) return;
        RandomSource random = player.getRandom();
        float f = depth(player.getY());
        int gap = Math.round(Mth.lerp(f, GAP_SHALLOW, GAP_DEEP));
        next = ticks + gap + random.nextInt(gap);
        if (!CaveDarkness.underground() || player.isUnderWater()) return;
        double angle = random.nextDouble() * Math.PI * 2, dist = 5 + random.nextDouble() * 10;
        Vec3 at = player.position().add(Math.cos(angle) * dist, 1 + random.nextDouble() * 3, Math.sin(angle) * dist);
        float roll = random.nextFloat();
        if (roll < 0.15F + 0.25F * f && player.getY() < 10) { // a rockfall far off: a low boom, then stones running out
            Vec3 far = player.position().add(Math.cos(angle) * 40, -4, Math.sin(angle) * 40);
            NightAmbience.schedule(0, far, SoundEvents.GENERIC_EXPLODE.value(), 0.1F + 0.12F * f, 0.3F + random.nextFloat() * 0.12F);
            for (int i = 0; i < 4; i++) NightAmbience.schedule(14 + i * (3 + random.nextInt(4)), far, SoundEvents.GRAVEL_FALL, 0.5F, 0.5F + random.nextFloat() * 0.2F);
        } else if (roll < 0.35F + 0.2F * f) { // pebbles trickling down
            for (int i = 0; i < 2 + random.nextInt(3); i++) NightAmbience.schedule(i * (2 + random.nextInt(4)), at, SoundEvents.STONE_FALL, 0.25F, 1.2F + random.nextFloat() * 0.4F);
        } else { // a drip, and its echo coming back off the walls, fainter each time
            SoundEvent drip = random.nextInt(4) == 0 ? PLINK : DRIP;
            float pitch = 0.8F + random.nextFloat() * 0.4F, vol = 0.5F;
            for (int i = 0; i < 3; i++) {
                NightAmbience.schedule(i * (6 + Math.round(4 * f)), at.add(at.subtract(player.position()).scale(i * 0.6)), drip, vol, pitch);
                vol *= 0.4F;
            }
        }
    }

    private CaveAmbience() {}
}
