package com.mechanical.client;

import static com.mechanical.magic.BaseSpells.*;

import com.mechanical.Mechanical;
import com.mechanical.magic.Spell;
import com.mechanical.magic.SpellParticles;
import com.mechanical.magic.Spells;
import com.mechanical.magic.StaffStats;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Channelled spells as every nearby client sees them, from the synced {@link Spells#CHANNEL} mark alone (no packets of
 * their own): the Arcane Beam from the staff's head to whatever the caster looks at, Life Drain's tether from the drained
 * one back to the staff. Drawn each tick with short-lived still particles, so the line follows the caster's aim.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class SpellVisuals {
    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused() || mc.player == null) return;
        for (Player p : level.players()) {
            int mark = p.getData(Spells.CHANNEL);
            if (mark == 0 || p.distanceToSqr(mc.player) > 64 * 64) continue;
            ItemStack staff = p.isUsingItem() ? p.getUseItem() : StaffStats.heldStaff(p);
            Spell spell = staff == null ? null : Spells.base(staff);
            if (spell == null) continue;
            Vec3 tip = head(mc, p);
            switch (spell.id()) {
                case "arcane_beam" -> beam(level, p, tip, firstPerson(mc, p));
                case "life_drain" -> tether(level, tip, mark >= 2 && level.getEntity(mark - 2) instanceof LivingEntity l ? l : null, firstPerson(mc, p));
                default -> {}
            }
        }
    }

    /** The staff's head: in first person low right of the view, else above the caster's right hand. */
    static Vec3 head(Minecraft mc, Player p) {
        float yaw = p.getViewYRot(1) * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        if (firstPerson(mc, p)) {
            Vec3 look = p.getViewVector(1);
            Vec3 up = right.cross(look).normalize();
            return p.getEyePosition(1).add(look.scale(1.0)).add(right.scale(0.72)).add(up.scale(0.1));
        }
        float body = p.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 side = new Vec3(-Mth.cos(body), 0, -Mth.sin(body)), ahead = new Vec3(-Mth.sin(body), 0, Mth.cos(body));
        return p.position().add(side.scale(0.38)).add(ahead.scale(0.28)).add(0, 1.9, 0);
    }

    static boolean firstPerson(Minecraft mc, Player p) {
        return p == mc.player && mc.getCameraEntity() == p && mc.options.getCameraType().isFirstPerson();
    }

    /** Particles within a few blocks of the eye would swell to fill a first-person view: shrink them there. */
    private static float near(boolean fp, double fromTip) {
        return fp ? (float) Math.clamp(fromTip / 3.0, 0.3, 1.0) : 1;
    }

    /** Arcane Beam: a white-violet core, a violet sheath, two indigo strands winding round it, a bloom at both ends. */
    private static void beam(ClientLevel level, Player p, Vec3 tip, boolean fp) {
        RandomSource r = level.getRandom();
        HitResult hit = Spells.ray(p, BEAM_RANGE);
        Vec3 end = hit.getType() == HitResult.Type.MISS ? p.getEyePosition().add(p.getViewVector(1).scale(BEAM_RANGE)) : hit.getLocation();
        if (Spells.struck(hit) instanceof LivingEntity target) end = end.lerp(target.getBoundingBox().getCenter(), 0.5);
        Vec3 along = end.subtract(tip);
        double length = along.length();
        Vec3 dir = along.normalize();
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir);
        float time = level.getGameTime() + r.nextFloat();
        int steps = (int) (length / 0.16);
        for (int i = 1; i <= steps; i++) {
            double d = i * 0.16;
            Vec3 at = tip.add(dir.scale(d));
            float n = near(fp, d);
            add(level, SpellParticles.glow(ARCANE_CORE, 1.3F * n), at);
            if (i % 2 == 0) add(level, SpellParticles.glow(ARCANE, 2.6F * n), at);
            double turn = time * 0.7 - d * 2.4;
            for (int strand = 0; strand < 2; strand++) {
                if ((i + strand) % 2 != 0) continue;
                double a = turn + strand * Math.PI;
                add(level, SpellParticles.glow(ARCANE_DEEP, 1.1F * n), at.add(side.scale(Math.cos(a) * 0.13 * n)).add(up.scale(Math.sin(a) * 0.13 * n)));
            }
        }
        float bloom = fp ? 0.3F : 1;
        add(level, SpellParticles.glow(ARCANE, (4 + Mth.sin(time * 0.8F)) * bloom), tip);
        add(level, SpellParticles.glow(ARCANE_CORE, 2.2F * bloom), tip);
        add(level, SpellParticles.glow(ARCANE, 4.5F), end);
        add(level, SpellParticles.glow(ARCANE_CORE, 2.5F), end);
        for (int i = 0; i < 2; i++)
            level.addParticle(SpellParticles.spark(i == 0 ? ARCANE_CORE : ARCANE), end.x, end.y, end.z, jitter(r, 0.12) - dir.x * 0.05,
                    jitter(r, 0.12) + 0.03, jitter(r, 0.12) - dir.z * 0.05);
        if (!fp && r.nextInt(3) == 0) level.addParticle(SpellParticles.spark(ARCANE_CORE), tip.x, tip.y, tip.z, jitter(r, 0.02), 0.02, jitter(r, 0.02));
    }

    /**
     * Life Drain: a sagging, writhing cord of grave-green and shadow from the drained one to the staff, red beads of life
     * crawling along it to the caster, soul wisps lifting off the victim. Without a target, pale wisps curl at the staff.
     */
    private static void tether(ClientLevel level, Vec3 tip, LivingEntity target, boolean fp) {
        RandomSource r = level.getRandom();
        float time = level.getGameTime() + r.nextFloat();
        if (target == null) {
            float bloom = fp ? 0.3F : 1;
            level.addParticle(SpellParticles.glow(DEATH, 1.6F * bloom), tip.x, tip.y, tip.z, jitter(r, 0.02), 0.015, jitter(r, 0.02));
            if (r.nextInt(3) == 0) level.addParticle(SpellParticles.glow(DEATH_DARK, 2.2F * bloom), tip.x, tip.y, tip.z, jitter(r, 0.01), 0.01, jitter(r, 0.01));
            return;
        }
        Vec3 from = target.getBoundingBox().getCenter().add(0, target.getBbHeight() * 0.1, 0);
        Vec3 along = tip.subtract(from);
        double length = along.length();
        Vec3 dir = along.normalize();
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir);
        int steps = (int) (length / 0.14);
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            Vec3 at = cord(from, tip, side, up, length, t, time);
            float n = near(fp, (1 - t) * length);
            add(level, SpellParticles.glow(DEATH_DARK, 2.4F * n), at);
            if (i % 2 == 0) add(level, SpellParticles.glow(DEATH, 1.4F * n), at);
            if (i % 3 == 0) add(level, SpellParticles.glow(DEATH_CORE, 0.9F * n), at);
        }
        // beads of life crawling to the caster
        for (int k = 0; k < 4; k++) {
            double t = ((time * 0.045 + k / 4.0) % 1.0);
            Vec3 at = cord(from, tip, side, up, length, t, time);
            float n = near(fp, (1 - t) * length);
            add(level, SpellParticles.glow(LIFE, 2.2F * n), at);
            add(level, SpellParticles.glow(0xFF8A8A, 1.0F * n), at);
        }
        if (r.nextInt(2) == 0) level.addParticle(SpellParticles.glow(LIFE, 1.6F), from.x + jitter(r, target.getBbWidth() * 0.4),
                from.y + jitter(r, target.getBbHeight() * 0.35), from.z + jitter(r, target.getBbWidth() * 0.4), dir.x * 0.04, dir.y * 0.04 + 0.01, dir.z * 0.04);
        if (r.nextInt(5) == 0) level.addParticle(ParticleTypes.SCULK_SOUL, from.x + jitter(r, 0.3), from.y + jitter(r, 0.4), from.z + jitter(r, 0.3), 0, 0.03, 0);
        float bloom = fp ? 0.3F : 1;
        add(level, SpellParticles.glow(DEATH, 3.2F * bloom), tip);
        add(level, SpellParticles.glow(LIFE, 1.6F * bloom), tip);
    }

    /** A point on the cord: it sags a little and writhes, its ends held fast. */
    private static Vec3 cord(Vec3 from, Vec3 to, Vec3 side, Vec3 up, double length, double t, float time) {
        double hold = Math.sin(Math.PI * t);
        double wave = Math.sin(t * length * 1.6 - time * 0.45) * 0.14 * hold;
        double sag = -0.18 * hold * Math.min(1, length / 8);
        return from.lerp(to, t).add(side.scale(wave)).add(up.scale(Math.cos(t * length * 1.1 - time * 0.3) * 0.07 * hold)).add(0, sag, 0);
    }

    private static void add(ClientLevel level, net.minecraft.core.particles.ParticleOptions particle, Vec3 at) {
        level.addParticle(particle, at.x, at.y, at.z, 0, 0, 0);
    }

    private static double jitter(RandomSource r, double spread) {
        return (r.nextDouble() - 0.5) * 2 * spread;
    }

    private SpellVisuals() {}
}
