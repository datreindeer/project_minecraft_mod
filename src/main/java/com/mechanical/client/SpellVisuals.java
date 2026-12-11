package com.mechanical.client;

import static com.mechanical.magic.BaseSpells.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.magic.Spell;
import com.mechanical.magic.SpellFx;
import com.mechanical.magic.SpellParticles;
import com.mechanical.magic.Spells;
import com.mechanical.magic.StaffStats;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/**
 * Channelled spells as every nearby client sees them, from the synced {@link Spells#CHANNEL} mark alone (no packets of
 * their own): the Arcane Beam from the staff's head to whatever the caster looks at, Life Drain's tether from the drained
 * one back to the staff. Drawn each tick with short-lived still particles, so the line follows the caster's aim.
 * The instant spells' shapes come as a {@link SpellFx} and play out over a few ticks: Stone Spike's rising rocks, Gust's
 * spiralling wind, Chain Spark's flickering arcs and Thorn Lash's whip.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class SpellVisuals {
    /** One playing shape: drawn once a tick with its age, done when it returns false. */
    @FunctionalInterface
    private interface Fx {
        boolean draw(ClientLevel level, RandomSource r, int age);
    }

    private static final List<Fx> FX = new ArrayList<>();
    private static final List<int[]> AGES = new ArrayList<>();

    @SubscribeEvent
    static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(SpellFx.TYPE, (payload, context) -> start(payload));
    }

    private static void start(SpellFx fx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || fx.points().isEmpty()) return;
        List<Vec3> pts = fx.points();
        Fx shape = switch (fx.spell()) {
            case "stone_spike" -> spikes(mc.level, pts.get(0));
            case "gust" -> pts.size() < 2 ? null : gust(pts.get(0), pts.get(1).normalize());
            case "chain_spark" -> pts.size() < 2 ? null : arcs(pts);
            case "thorn_lash" -> pts.size() < 2 ? null : lash(pts.get(0), pts.get(1));
            case "daze" -> pts.size() < 2 ? null : daze(pts.get(0), pts.get(1), pts.size() > 2 ? (int) pts.get(2).x : -1, pts.size() > 2 ? (int) pts.get(2).y : 0);
            default -> null;
        };
        if (shape == null) return;
        FX.add(shape);
        AGES.add(new int[1]);
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            FX.clear();
            AGES.clear();
        }
        if (level == null || mc.isPaused() || mc.player == null) return;
        for (int i = FX.size() - 1; i >= 0; i--)
            if (!FX.get(i).draw(level, level.getRandom(), AGES.get(i)[0]++)) {
                FX.remove(i);
                AGES.remove(i);
            }
        for (Player p : level.players()) {
            int mark = p.getData(Spells.CHANNEL);
            if (mark == 0 || p.distanceToSqr(mc.player) > 64 * 64) continue;
            ItemStack staff = p.isUsingItem() ? p.getUseItem() : StaffStats.heldStaff(p);
            Spell spell = staff == null ? null : Spells.base(staff);
            if (spell == null) continue;
            Vec3 tip = head(mc, p);
            switch (spell.id()) {
                case "arcane_beam" -> beam(level, p, tip, firstPerson(mc, p));
                case "water_jet" -> jet(level, p, tip, firstPerson(mc, p));
                case "sunbeam" -> sunbeam(level, p, tip, firstPerson(mc, p));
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

    /** Where a channel's ray ends: the struck one's middle, the block, or full reach into the air. */
    private static Vec3 rayEnd(Player p, double range) {
        HitResult hit = Spells.ray(p, range);
        Vec3 end = hit.getType() == HitResult.Type.MISS ? p.getEyePosition().add(p.getViewVector(1).scale(range)) : hit.getLocation();
        return Spells.struck(hit) instanceof LivingEntity target ? end.lerp(target.getBoundingBox().getCenter(), 0.5) : end;
    }

    /**
     * Water Jet: a rope of water arcing a little under its own weight, a pale foamy core in clear blue with deeper blue
     * eddies rolling along it, drops falling off it, and spray and splashes bursting where it strikes.
     */
    private static void jet(ClientLevel level, Player p, Vec3 tip, boolean fp) {
        RandomSource r = level.getRandom();
        Vec3 end = rayEnd(p, JET_RANGE);
        Vec3 along = end.subtract(tip);
        double length = along.length();
        Vec3 dir = along.normalize();
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir);
        float time = level.getGameTime() + r.nextFloat();
        double sag = 0.35 * Math.min(1, length / JET_RANGE);
        int steps = (int) (length / 0.12);
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps, d = t * length;
            double swell = 0.6 + 0.4 * t; // the stream spreads as it goes
            Vec3 at = tip.lerp(end, t).add(0, -sag * 4 * t * (1 - t), 0);
            float n = near(fp, d);
            add(level, SpellParticles.glow(WATER_CORE, 1.0F * n), at);
            if (i % 2 == 0) add(level, SpellParticles.glow(WATER, 2.2F * (float) swell * n), at);
            if (i % 3 == 0) { // eddies rolling down the stream
                double a = d * 3.1 - time * 1.3;
                add(level, SpellParticles.glow(WATER_DEEP, 1.4F * n), at.add(side.scale(Math.cos(a) * 0.1 * swell * n)).add(up.scale(Math.sin(a) * 0.1 * swell * n)));
            }
            if (!fp && r.nextInt(30) == 0) level.addParticle(ParticleTypes.FALLING_WATER, at.x + jitter(r, 0.08), at.y - 0.05, at.z + jitter(r, 0.08), 0, 0, 0);
        }
        // the spray where it lands: foam thrown back and out, splashes and drops
        for (int i = 0; i < 3; i++)
            level.addParticle(SpellParticles.glow(i == 0 ? WATER_CORE : WATER, 1.6F + r.nextFloat()), end.x, end.y, end.z,
                    -dir.x * 0.08 + jitter(r, 0.08), 0.04 + r.nextFloat() * 0.06, -dir.z * 0.08 + jitter(r, 0.08));
        for (int i = 0; i < 4; i++)
            level.addParticle(ParticleTypes.SPLASH, end.x + jitter(r, 0.25), end.y + jitter(r, 0.2), end.z + jitter(r, 0.25), jitter(r, 0.1), 0.1, jitter(r, 0.1));
        if (r.nextInt(2) == 0) level.addParticle(ParticleTypes.FALLING_WATER, end.x + jitter(r, 0.3), end.y - 0.1, end.z + jitter(r, 0.3), 0, 0, 0);
        float bloom = fp ? 0.3F : 1;
        add(level, SpellParticles.glow(WATER, 2.6F * bloom), tip);
        add(level, SpellParticles.glow(WATER_CORE, 1.3F * bloom), tip);
        add(level, SpellParticles.glow(WATER, 3.2F), end);
    }

    /**
     * Sunbeam: a straight shaft of warm light, a white-gold core in a gold sheath, slow rings of light running down it,
     * motes of sunlight lifting off; a small sun at the staff's head and a flare where it strikes.
     */
    private static void sunbeam(ClientLevel level, Player p, Vec3 tip, boolean fp) {
        RandomSource r = level.getRandom();
        Vec3 end = rayEnd(p, SUN_RANGE);
        Vec3 along = end.subtract(tip);
        double length = along.length();
        Vec3 dir = along.normalize();
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir);
        float time = level.getGameTime() + r.nextFloat();
        int steps = (int) (length / 0.15);
        for (int i = 1; i <= steps; i++) {
            double d = i * 0.15;
            Vec3 at = tip.add(dir.scale(d));
            float n = near(fp, d);
            add(level, SpellParticles.glow(LIGHT_CORE, 1.4F * n), at);
            if (i % 2 == 0) add(level, SpellParticles.glow(LIGHT, 2.9F * n), at);
            if (i % 4 == 0) add(level, SpellParticles.glow(LIGHT_DEEP, 3.6F * n), at);
            if (!fp && r.nextInt(14) == 0)
                level.addParticle(SpellParticles.spark(LIGHT_CORE), at.x + jitter(r, 0.15), at.y + jitter(r, 0.15), at.z + jitter(r, 0.15), 0, 0.015, 0);
        }
        // rings of light running from the staff to the target
        for (double d = (time * 0.35) % 1.2; d < length; d += 1.2) {
            Vec3 c = tip.add(dir.scale(d));
            float n = near(fp, d);
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                add(level, SpellParticles.glow(LIGHT, 0.9F * n), c.add(side.scale(Math.cos(a) * 0.16 * n)).add(up.scale(Math.sin(a) * 0.16 * n)));
            }
        }
        float bloom = fp ? 0.3F : 1;
        add(level, SpellParticles.glow(LIGHT, (4 + Mth.sin(time * 0.5F) * 0.6F) * bloom), tip);
        add(level, SpellParticles.glow(LIGHT_CORE, 2.4F * bloom), tip);
        add(level, SpellParticles.glow(LIGHT, 5), end);
        add(level, SpellParticles.glow(LIGHT_CORE, 2.8F), end);
        for (int i = 0; i < 2; i++)
            level.addParticle(SpellParticles.spark(i == 0 ? LIGHT_CORE : LIGHT), end.x, end.y, end.z, jitter(r, 0.1) - dir.x * 0.04, 0.04, jitter(r, 0.1) - dir.z * 0.04);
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

    // ---- the instant spells ----

    /** Particles close to the camera would fill the view (the caster's own spell in first person): shrink them there. */
    private static float near(Vec3 at) {
        Minecraft mc = Minecraft.getInstance();
        return (float) Math.clamp(mc.gameRenderer.mainCamera().position().distanceTo(at) / 2.5, 0.25, 1.0);
    }

    private static void glow(ClientLevel level, int rgb, float size, Vec3 at) {
        add(level, SpellParticles.glow(rgb, size * near(at)), at);
    }

    /**
     * Stone Spike: a ring of stone spikes bursts up round the spot (a tall one in the middle, five smaller ones leaning out),
     * holds a moment and sinks back; the ground's own block sprays up and crumbles. The spikes are of the ground when it is
     * rock (stone, sandstone, deepslate), else of stone.
     */
    private static Fx spikes(ClientLevel level, Vec3 spot) {
        RandomSource r = level.getRandom();
        BlockPos below = BlockPos.containing(spot.x, spot.y - 0.5, spot.z);
        BlockState ground = level.getBlockState(below);
        if (ground.isAir()) ground = Blocks.STONE.defaultBlockState();
        BlockState rock = ground.is(BlockTags.MINEABLE_WITH_PICKAXE) && ground.isSolidRender() ? ground : Blocks.STONE.defaultBlockState();
        Minecraft mc = Minecraft.getInstance();
        SpikeChip.spike(mc, level, rock, spot, 0, 0, 2.4, 0.5, 0);
        int n = 5;
        double turn = r.nextDouble() * Math.PI * 2;
        for (int k = 0; k < n; k++) {
            double a = turn + k * Math.PI * 2 / n + jitter(r, 0.3), out = 0.7 + r.nextDouble() * 0.4, lean = 0.2 + r.nextDouble() * 0.15;
            Vec3 base = spot.add(Math.cos(a) * out, 0, Math.sin(a) * out);
            SpikeChip.spike(mc, level, rock, base, Math.cos(a) * lean, Math.sin(a) * lean, 1.1 + r.nextDouble() * 0.8, 0.3 + r.nextDouble() * 0.12, 1 + r.nextInt(2));
        }
        BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, ground);
        for (int i = 0; i < 40; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = r.nextDouble() * 1.3;
            level.addParticle(dust, spot.x + Math.cos(a) * d, spot.y + 0.1, spot.z + Math.sin(a) * d, Math.cos(a) * 0.12, 0.2 + r.nextDouble() * 0.25, Math.sin(a) * 0.12);
        }
        for (int i = 0; i < 8; i++)
            level.addParticle(new BlockParticleOption(ParticleTypes.DUST_PILLAR, ground), spot.x + jitter(r, 0.9), spot.y + 0.1, spot.z + jitter(r, 0.9), 0, 0.4, 0);
        int sink = SpikeChip.RISE + SpikeChip.HOLD + 1;
        return (l, rand, age) -> {
            if (age == sink || age == sink + 3) // the spikes crumble as they go back down
                for (int i = 0; i < 14; i++)
                    l.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, rock), spot.x + jitter(rand, 0.9), spot.y + 0.2 + rand.nextDouble() * 0.8,
                            spot.z + jitter(rand, 0.9), jitter(rand, 0.05), 0.05, jitter(rand, 0.05));
            return age < sink + 4;
        };
    }

    /** Gust: four spiralling streams of pale air rolling out along a widening cone, puffs of wind in them, ~6 blocks. */
    private static Fx gust(Vec3 tip, Vec3 dir) {
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir);
        Vec3 s = side;
        return (level, r, age) -> {
            if (age > 7) return false;
            double front = GUST_RANGE * Math.min(1, (age + 1) / 5.0);
            for (double d = Math.max(0.4, front - 1.6); d <= front; d += 0.14) {
                double radius = 0.15 + d * 0.42;
                for (int arm = 0; arm < 4; arm++) {
                    double a = arm * Math.PI / 2 + d * 1.7 + age * 0.5;
                    Vec3 at = tip.add(dir.scale(d)).add(s.scale(Math.cos(a) * radius)).add(up.scale(Math.sin(a) * radius));
                    Vec3 drift = dir.scale(0.06).add(s.scale(-Math.sin(a) * 0.03)).add(up.scale(Math.cos(a) * 0.03));
                    float n = near(at);
                    level.addParticle(SpellParticles.glow(arm == 0 ? WIND_CORE : WIND, 1.1F * n), at.x, at.y, at.z, drift.x, drift.y, drift.z);
                    if (r.nextInt(5) == 0) level.addParticle(SpellParticles.glow(WIND_DEEP, 1.6F * n), at.x, at.y, at.z, drift.x, drift.y, drift.z);
                }
            }
            if (age >= 1 && age <= 4) {
                Vec3 at = tip.add(dir.scale(1.5 + age * 1.1)).add(s.scale(jitter(r, 0.4))).add(up.scale(jitter(r, 0.3)));
                level.addParticle(age == 3 ? ParticleTypes.GUST : ParticleTypes.SMALL_GUST, at.x, at.y, at.z, 0, 0, 0);
            }
            return true;
        };
    }

    /** Chain Spark: jagged, forking arcs from the staff to each one struck in turn, new jags every tick, gone in six. */
    private static Fx arcs(List<Vec3> path) {
        return (level, r, age) -> {
            if (age > 5) return false;
            float fade = age < 3 ? 1 : 0.65F;
            for (int i = 0; i + 1 < path.size(); i++) {
                Vec3 a = path.get(i), b = path.get(i + 1);
                List<Vec3> nodes = jag(r, a, b, 0.28);
                for (int k = 0; k + 1 < nodes.size(); k++) {
                    bolt(level, nodes.get(k), nodes.get(k + 1), fade);
                    if (k > 0 && r.nextInt(4) == 0) { // a short fork off the arc
                        Vec3 fork = nodes.get(k).add(jitter(r, 0.6), jitter(r, 0.6), jitter(r, 0.6));
                        bolt(level, nodes.get(k), fork, fade * 0.6F);
                    }
                }
                glow(level, SPARK, 3.4F * fade, b);
                glow(level, SPARK_CORE, 1.8F * fade, b);
                if (age < 3 && r.nextInt(2) == 0) level.addParticle(ParticleTypes.ELECTRIC_SPARK, b.x, b.y, b.z, jitter(r, 0.3), jitter(r, 0.3), jitter(r, 0.3));
            }
            return true;
        };
    }

    /** Nodes from {@code a} to {@code b} about every 0.55 blocks, the inner ones thrown sideways. */
    private static List<Vec3> jag(RandomSource r, Vec3 a, Vec3 b, double spread) {
        int n = Math.max(2, (int) (a.distanceTo(b) / 0.55));
        List<Vec3> nodes = new ArrayList<>(n + 1);
        for (int i = 0; i <= n; i++) {
            Vec3 p = a.lerp(b, (double) i / n);
            nodes.add(i == 0 || i == n ? p : p.add(jitter(r, spread), jitter(r, spread), jitter(r, spread)));
        }
        return nodes;
    }

    /** One straight piece of an arc: a white-hot thread in a yellow sheath and a blue haze. */
    private static void bolt(ClientLevel level, Vec3 a, Vec3 b, float fade) {
        int steps = Math.max(1, (int) (a.distanceTo(b) / 0.07));
        for (int i = 0; i <= steps; i++) {
            Vec3 p = a.lerp(b, (double) i / steps);
            glow(level, SPARK_CORE, 0.7F * fade, p);
            if (i % 2 == 0) glow(level, SPARK, 1.5F * fade, p);
            if (i % 5 == 0) glow(level, SPARK_HAZE, 2.8F * fade, p);
        }
    }

    /**
     * Thorn Lash: a dark green vine cracks out from the staff to the target like a whip (a wave rolls along it), pale
     * thorns on alternate sides, young leaves torn off it; it holds a moment and draws back.
     */
    private static Fx lash(Vec3 tip, Vec3 end) {
        Vec3 along = end.subtract(tip);
        double length = along.length();
        Vec3 dir = along.normalize();
        Vec3 side0 = dir.cross(new Vec3(0, 1, 0));
        Vec3 side = side0.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side0.normalize();
        Vec3 up = side.cross(dir);
        return (level, r, age) -> {
            if (age > 14) return false;
            double reach = age < 3 ? (age + 1) / 3.0 : age < 10 ? 1 : 1 - (age - 9) / 5.5;
            int steps = (int) (length * reach / 0.1);
            for (int i = 0; i <= steps; i++) {
                double t = i * 0.1 / length;
                double swing = Math.sin(t * Math.PI * 2.2 - age * 1.4) * 0.28 * Math.sin(Math.PI * Math.min(1, t / Math.max(0.01, reach)));
                Vec3 at = tip.add(dir.scale(t * length)).add(side.scale(swing)).add(up.scale(swing * 0.4 - 0.15 * Math.sin(Math.PI * t)));
                glow(level, NATURE_DARK, 2.3F, at);
                if (i % 2 == 0) glow(level, NATURE, 1.3F, at);
                if (i % 6 == 3) glow(level, NATURE_CORE, 0.8F, at);
                if (i % 4 == 2) { // a thorn, on alternate sides
                    Vec3 out = (i / 4) % 2 == 0 ? side.add(up.scale(0.5)) : side.scale(-1).add(up.scale(0.5));
                    Vec3 thorn = at.add(out.normalize().scale(0.13));
                    add(level, SpellParticles.shard(THORN, 0.9F * near(thorn)), thorn);
                }
                if (r.nextInt(40) == 0)
                    level.addParticle(ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFF000000 | (r.nextBoolean() ? NATURE : NATURE_CORE)), at.x, at.y, at.z, 0, 0, 0);
            }
            Vec3 head = tip.add(dir.scale(length * reach));
            glow(level, NATURE_CORE, 1.6F, head);
            return true;
        };
    }

    /**
     * Daze: three ripples of rose light roll from the staff to the target's head; then pale stars and pink motes circle
     * above its head while the daze lasts (or just the ripples, into the air).
     */
    private static Fx daze(Vec3 tip, Vec3 to, int id, int ticks) {
        Vec3 along = to.subtract(tip);
        double length = along.length();
        Vec3 dir = along.normalize();
        Vec3 side0 = dir.cross(new Vec3(0, 1, 0));
        Vec3 side = side0.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side0.normalize();
        Vec3 up = side.cross(dir);
        return (level, r, age) -> {
            for (int wave = 0; wave < 3; wave++) { // the ripples, one after another, widening as they go
                double t = (age - wave * 1.5) / 4.0;
                if (t < 0 || t > 1) continue;
                Vec3 c = tip.add(dir.scale(t * length));
                double radius = 0.2 + 0.35 * t;
                for (int k = 0; k < 12; k++) {
                    double a = k * Math.PI / 6 + age * 0.4;
                    glow(level, k % 3 == 0 ? MIND_CORE : wave == 1 ? MIND_DEEP : MIND, 1.7F, c.add(side.scale(Math.cos(a) * radius)).add(up.scale(Math.sin(a) * radius)));
                }
            }
            if (age == 5) { // it lands: a burst of rose and stars round the head
                for (int i = 0; i < 10; i++)
                    level.addParticle(SpellParticles.glow(i % 2 == 0 ? MIND : MIND_CORE, 1.6F), to.x, to.y, to.z, jitter(r, 0.12), jitter(r, 0.12), jitter(r, 0.12));
                for (int i = 0; i < 5; i++) level.addParticle(SpellParticles.spark(STAR), to.x, to.y + 0.3, to.z, jitter(r, 0.1), 0.05, jitter(r, 0.1));
            }
            if (age < 5) return true;
            if (id < 0 || age > ticks || !(level.getEntity(id) instanceof LivingEntity e) || !e.isAlive()) return age < 6;
            Vec3 head = e.getEyePosition().add(0, 0.35 + e.getBbHeight() * 0.08, 0);
            double radius = 0.3 + e.getBbWidth() * 0.25;
            for (int k = 0; k < 3; k++) {
                double a = age * 0.28 + k * Math.PI * 2 / 3;
                Vec3 star = head.add(Math.cos(a) * radius, Math.sin(a * 2 + k) * 0.05, Math.sin(a) * radius);
                add(level, SpellParticles.glow(STAR, 1.8F), star);
                add(level, SpellParticles.glow(0xFFFFFF, 0.8F), star);
                if ((age + k) % 3 == 0) level.addParticle(SpellParticles.spark(k == 1 ? MIND_CORE : STAR), star.x, star.y, star.z, 0, 0, 0);
            }
            if (r.nextInt(3) == 0) {
                double a = r.nextDouble() * Math.PI * 2;
                level.addParticle(SpellParticles.glow(MIND, 1.0F), head.x + Math.cos(a) * radius * 0.7, head.y, head.z + Math.sin(a) * radius * 0.7, 0, 0.01, 0);
            }
            return true;
        };
    }

    private static void add(ClientLevel level, net.minecraft.core.particles.ParticleOptions particle, Vec3 at) {
        level.addParticle(particle, at.x, at.y, at.z, 0, 0, 0);
    }

    private static double jitter(RandomSource r, double spread) {
        return (r.nextDouble() - 0.5) * 2 * spread;
    }

    private SpellVisuals() {}
}
