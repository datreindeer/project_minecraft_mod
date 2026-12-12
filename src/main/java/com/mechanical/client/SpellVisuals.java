package com.mechanical.client;

import static com.mechanical.magic.BaseSpells.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.magic.RuneSpells;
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
 * The high-end channels: Unmaking Beam, Moonbeam, Dawnlight's column round the caster and Ember Stream's cone; Starfall's
 * landing ring.
 * The runes' spells: Flame Burst's billows, Frost Nova's racing ring, Dawnflare's flash (its orb: RuneSpells.flareDraw) and
 * Warding's rune circle, then the shield itself from the synced {@link RuneSpells#WARDED}.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class SpellVisuals {
    /** One playing shape: drawn once a tick with its age, done when it returns false. */
    @FunctionalInterface
    interface Fx {
        boolean draw(ClientLevel level, RandomSource r, int age);
    }

    private static final List<Fx> FX = new ArrayList<>();
    private static final List<int[]> AGES = new ArrayList<>();

    @SubscribeEvent
    static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(SpellFx.TYPE, (payload, context) -> start(payload));
        com.mechanical.magic.SpellZone.clientDraw = RuneVisuals::zone;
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
            case "starfall" -> starfall(pts.get(0));
            case "daze" -> pts.size() < 2 ? null : daze(pts.get(0), pts.get(1), pts.size() > 2 ? (int) pts.get(2).x : -1, pts.size() > 2 ? (int) pts.get(2).y : 0);
            case "flame_burst" -> pts.size() < 2 ? null : flameBurst(pts.get(0), pts.get(1).normalize());
            case "frost_nova" -> pts.size() < 2 ? null : frostNova(mc.level, pts.get(0), pts.get(1).x);
            case "dawnflare" -> dawnflare(pts.get(0));
            case "warding" -> warding(pts.get(0));
            case "thunderclap" -> pts.size() < 2 ? null : RuneVisuals.thunderclap(pts.get(0), pts.get(1).x);
            case "veil" -> pts.size() < 2 ? null : RuneVisuals.veil(pts.get(0), pts.get(1).x);
            case "blood_rite" -> pts.size() < 2 ? null : RuneVisuals.bloodRite(mc.level, pts.get(0), pts.get(1).x);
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
            RuneSpells.Ward ward = p.getData(RuneSpells.WARDED);
            if (ward.left() > 0 && level.getGameTime() < ward.until() && p.distanceToSqr(mc.player) < 64 * 64) ward(level, p, ward, firstPerson(mc, p));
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
                case "unmaking_beam" -> unmaking(level, p, tip, firstPerson(mc, p));
                case "moonbeam" -> moonbeam(level, p, tip, firstPerson(mc, p));
                case "dawnlight" -> dawnlight(level, p, firstPerson(mc, p));
                case "ember_stream" -> ember(level, p, tip, firstPerson(mc, p));
                case "life_drain" -> tether(level, tip, mark >= 2 && level.getEntity(mark - 2) instanceof LivingEntity l ? l : null, firstPerson(mc, p));
                default -> {}
            }
        }
    }

    /** The staff's head: in first person low right of the view, else above the caster's right hand. */
    static Vec3 head(Minecraft mc, Player p) {
        float yaw = p.getViewYRot(1) * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        boolean raised = p.isUsingItem(); // channelling: the arm is up and the staff points where they look (HoldPoses.poseCast)
        if (firstPerson(mc, p)) {
            Vec3 look = p.getViewVector(1);
            Vec3 up = right.cross(look).normalize();
            return raised ? p.getEyePosition(1).add(look.scale(1.0)).add(right.scale(0.22)).add(up.scale(-0.05))
                    : p.getEyePosition(1).add(look.scale(1.0)).add(right.scale(0.72)).add(up.scale(0.1));
        }
        float body = p.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 side = new Vec3(-Mth.cos(body), 0, -Mth.sin(body)), ahead = new Vec3(-Mth.sin(body), 0, Mth.cos(body));
        if (raised) {
            float a = HoldPoses.castArm(p.getXRot() * Mth.DEG_TO_RAD), lean = a + 0.314F; // the hand 0.68 out along the arm, the head 1.0 along the staff
            double f = 0.68 * -Mth.sin(a) + 1.0 * Mth.sin(lean), u = 0.68 * -Mth.cos(a) + 1.0 * Mth.cos(lean);
            return p.position().add(side.scale(0.32)).add(ahead.scale(f)).add(0, (p.isCrouching() ? 1.2 : 1.4) + u, 0);
        }
        return p.position().add(side.scale(0.38)).add(ahead.scale(0.28)).add(0, 1.9, 0);
    }

    static boolean firstPerson(Minecraft mc, Player p) {
        return p == mc.player && mc.getCameraEntity() == p && mc.options.getCameraType().isFirstPerson();
    }

    /** Particles within a few blocks of the eye would swell to fill a first-person view: shrink them there. */
    private static float near(boolean fp, double fromTip) {
        return fp ? (float) Math.clamp(fromTip / 3.0, 0.3, 1.0) : 1;
    }


    /**
     * The body of a solid beam: a bright core, a wider sheath and a soft halo, a glow every 0.09 blocks so no gaps show, the
     * sheath and halo swelling and ebbing in a shimmer that runs down the beam. {@code path} gives the point {@code d} blocks
     * along it. Sizes are particle sizes (1 = a mote).
     */
    private static void shaft(ClientLevel level, java.util.function.DoubleFunction<Vec3> path, double length, boolean fp, float time,
            int core, int mid, int halo, float coreSize, float midSize, float haloSize) {
        int i = 0;
        for (double d = 0.09; d <= length; d += 0.09, i++) {
            Vec3 at = path.apply(d);
            float n = near(fp, d);
            float shimmer = 1 + 0.16F * Mth.sin((float) d * 3.3F - time * 0.9F) + 0.08F * Mth.sin((float) d * 8.1F + time * 1.7F);
            add(level, SpellParticles.glow(core, coreSize * n), at);
            if (i % 2 == 0) add(level, SpellParticles.glow(mid, midSize * shimmer * n), at);
            if (i % 3 == 0) add(level, SpellParticles.glow(halo, haloSize * shimmer * n), at);
        }
    }

    /** Where a beam strikes: a pulsing bloom and a ring of motes turning round it, foam of light thrown back and out. */
    private static void flare(ClientLevel level, RandomSource r, Vec3 end, Vec3 dir, float time, int core, int mid, float scale) {
        float pulse = 1 + 0.2F * Mth.sin(time * 1.1F);
        add(level, SpellParticles.glow(mid, 5.5F * scale * pulse), end);
        add(level, SpellParticles.glow(core, 3.0F * scale * pulse), end);
        Vec3[] f = frame(dir);
        for (int k = 0; k < 6; k++) {
            double a = time * 0.3 + k * Math.PI / 3;
            add(level, SpellParticles.glow(k % 2 == 0 ? core : mid, 1.3F * scale), end.add(f[0].scale(Math.cos(a) * 0.3 * scale)).add(f[1].scale(Math.sin(a) * 0.3 * scale)));
        }
        for (int i = 0; i < 3; i++)
            level.addParticle(SpellParticles.glow(i == 0 ? core : mid, (1.4F + r.nextFloat()) * scale), end.x, end.y, end.z, -dir.x * 0.06 + jitter(r, 0.07),
                    0.03 + r.nextDouble() * 0.05, -dir.z * 0.06 + jitter(r, 0.07));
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
        Vec3 start = tip;
        shaft(level, d -> start.add(dir.scale(d)), length, fp, time, ARCANE_CORE, ARCANE, ARCANE_DEEP, 1.9F, 3.6F, 5.0F);
        int steps = (int) (length / 0.12);
        for (int i = 1; i <= steps; i++) {
            double d = i * 0.12;
            Vec3 at = tip.add(dir.scale(d));
            float n = near(fp, d);
            double turn = time * 0.7 - d * 2.4;
            for (int strand = 0; strand < 2; strand++) {
                double a = turn + strand * Math.PI;
                add(level, SpellParticles.glow(strand == 0 ? ARCANE_CORE : ARCANE_DEEP, 1.0F * n), at.add(side.scale(Math.cos(a) * 0.2 * n)).add(up.scale(Math.sin(a) * 0.2 * n)));
            }
        }
        float bloom = fp ? 0.3F : 1;
        add(level, SpellParticles.glow(ARCANE, (4 + Mth.sin(time * 0.8F)) * bloom), tip);
        add(level, SpellParticles.glow(ARCANE_CORE, 2.2F * bloom), tip);
        flare(level, r, end, dir, time, ARCANE_CORE, ARCANE, 1);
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
        java.util.function.DoubleFunction<Vec3> arc = d -> {
            double t = d / length;
            return tip.lerp(end, t).add(0, -sag * 4 * t * (1 - t), 0);
        };
        shaft(level, arc, length, fp, time, WATER_CORE, WATER, WATER_DEEP, 1.7F, 3.4F, 4.6F);
        int steps = (int) (length / 0.1);
        for (int i = 1; i <= steps; i++) {
            double d = i * 0.1, swell = 0.6 + 0.4 * d / length; // the stream spreads as it goes
            Vec3 at = arc.apply(d);
            float n = near(fp, d);
            double a = d * 3.1 - time * 1.3; // eddies rolling down the stream
            add(level, SpellParticles.glow(WATER_DEEP, 1.1F * n), at.add(side.scale(Math.cos(a) * 0.15 * swell * n)).add(up.scale(Math.sin(a) * 0.15 * swell * n)));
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
        flare(level, r, end, dir, time, WATER_CORE, WATER, 0.9F);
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
        shaft(level, d -> tip.add(dir.scale(d)), length, fp, time, LIGHT_CORE, LIGHT, LIGHT_DEEP, 2.1F, 4.0F, 5.2F);
        if (!fp)
            for (int i = 0; i < length / 1.2; i++) {
                Vec3 at = tip.add(dir.scale(r.nextDouble() * length));
                level.addParticle(SpellParticles.spark(LIGHT_CORE), at.x + jitter(r, 0.2), at.y + jitter(r, 0.2), at.z + jitter(r, 0.2), 0, 0.015, 0);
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
        flare(level, r, end, dir, time, LIGHT_CORE, LIGHT, 1.2F);
        for (int i = 0; i < 2; i++)
            level.addParticle(SpellParticles.spark(i == 0 ? LIGHT_CORE : LIGHT), end.x, end.y, end.z, jitter(r, 0.1) - dir.x * 0.04, 0.04, jitter(r, 0.1) - dir.z * 0.04);
    }

    /** The beam's frame: along it, and two sideways axes. */
    private static Vec3[] frame(Vec3 dir) {
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        return new Vec3[] {side, side.cross(dir)};
    }

    /**
     * Unmaking Beam: a dissonant beam, a hot crimson thread in a crimson sheath wrapped in a near-black shroud, shaken by two
     * waves out of step, now and then a stretch of it jumping aside; dark flakes crumble off it. Where it strikes, flickering
     * cracks of crimson light open round a dark heart and bits of the struck thing seem to crumble away (nothing is broken).
     * Drops of the caster's own life are drawn into the staff.
     */
    private static void unmaking(ClientLevel level, Player p, Vec3 tip, boolean fp) {
        RandomSource r = level.getRandom();
        HitResult hit = Spells.ray(p, UNMAKE_RANGE);
        Vec3 end = rayEnd(p, UNMAKE_RANGE);
        Vec3 along = end.subtract(tip);
        double length = along.length();
        Vec3 dir = along.normalize();
        Vec3[] f = frame(dir);
        Vec3 side = f[0], up = f[1];
        float time = level.getGameTime() + r.nextFloat();
        double glitchAt = r.nextInt(3) == 0 ? r.nextDouble() * length : -9, glitch = jitter(r, 0.16); // a stretch jumps aside this tick
        double gAt = glitchAt, gOff = glitch;
        java.util.function.DoubleFunction<Vec3> wave = d -> {
            double shake = Math.sin(d * 5.3 - time * 1.9) * Math.sin(d * 1.3 + time * 0.7) * 0.07;
            if (Math.abs(d - gAt) < 0.6) shake += gOff;
            return tip.add(dir.scale(d)).add(side.scale(shake)).add(up.scale(Math.cos(d * 4.1 + time * 1.3) * 0.035));
        };
        shaft(level, wave, length, fp, time, RIFT_CORE, RIFT, RIFT_DARK, 1.4F, 3.0F, 5.2F);
        int steps = (int) (length / 0.14);
        for (int i = 1; i <= steps; i++) {
            Vec3 at = wave.apply(i * 0.14);
            if (!fp && r.nextInt(16) == 0) // a flake of unmade stuff crumbling off
                level.addParticle(SpellParticles.shard(RIFT_DARK, 0.5F), at.x + jitter(r, 0.1), at.y, at.z + jitter(r, 0.1), jitter(r, 0.02), -0.02, jitter(r, 0.02));
        }
        // the struck spot: a dark heart, cracks of light that flicker open and shut, crumbling bits
        add(level, SpellParticles.glow(RIFT_DARK, 6), end);
        add(level, SpellParticles.glow(RIFT, 3.4F + r.nextFloat()), end);
        add(level, SpellParticles.glow(RIFT_CORE, 1.4F), end);
        Vec3 back = end.subtract(dir.scale(0.12));
        for (int k = 0; k < 6; k++) {
            if (r.nextInt(3) == 0) continue; // a crack flickers out
            double a = k * Math.PI / 3 + jitter(r, 0.4), reach = 0.35 + r.nextDouble() * 0.5;
            Vec3 out = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
            Vec3 at = back;
            for (int seg = 0; seg < 3; seg++) {
                Vec3 next = back.add(out.scale(reach * (seg + 1) / 3)).add(side.scale(jitter(r, 0.07))).add(up.scale(jitter(r, 0.07)));
                for (int s = 0; s <= 4; s++) add(level, SpellParticles.glow(s % 2 == 0 ? RIFT_CORE : RIFT, 0.55F), at.lerp(next, s / 4.0));
                at = next;
            }
        }
        for (int i = 0; i < 2; i++)
            level.addParticle(SpellParticles.shard(i == 0 ? RIFT_DARK : RIFT, 0.8F), end.x + jitter(r, 0.25), end.y + jitter(r, 0.25), end.z + jitter(r, 0.25),
                    jitter(r, 0.04) - dir.x * 0.03, 0.02, jitter(r, 0.04) - dir.z * 0.03);
        if (hit instanceof net.minecraft.world.phys.BlockHitResult b && hit.getType() == HitResult.Type.BLOCK && r.nextInt(2) == 0) {
            BlockState state = level.getBlockState(b.getBlockPos());
            if (!state.isAir()) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), end.x, end.y, end.z, jitter(r, 0.05), 0.02, jitter(r, 0.05));
        }
        if (r.nextInt(4) == 0) level.addParticle(ParticleTypes.SMOKE, end.x, end.y, end.z, 0, 0.02, 0);
        float bloom = fp ? 0.3F : 1;
        add(level, SpellParticles.glow(RIFT_DARK, 4.2F * bloom), tip);
        add(level, SpellParticles.glow(RIFT, (2.2F + r.nextFloat() * 0.8F) * bloom), tip);
        add(level, SpellParticles.glow(RIFT_CORE, 1.1F * bloom), tip);
        if (!fp && r.nextInt(3) == 0) { // the price: drops of the caster's life drawn up into the staff
            Vec3 chest = p.position().add(0, p.getBbHeight() * 0.6, 0);
            Vec3 pull = tip.subtract(chest).scale(0.09);
            level.addParticle(SpellParticles.glow(BLOOD, 1.0F), chest.x + jitter(r, 0.15), chest.y + jitter(r, 0.2), chest.z + jitter(r, 0.15), pull.x, pull.y, pull.z);
        }
    }

    /**
     * Moonbeam: a cool, quiet beam, a silver-white thread in a pale blue sheath and a night-blue haze, a slow swell of light
     * running down it, motes of moondust sifting off; a small moon at the staff's head, a halo of motes circling where it
     * strikes. Brighter at night and under a full moon.
     */
    private static void moonbeam(ClientLevel level, Player p, Vec3 tip, boolean fp) {
        RandomSource r = level.getRandom();
        Vec3 end = rayEnd(p, MOON_RANGE);
        Vec3 along = end.subtract(tip);
        double length = along.length();
        Vec3 dir = along.normalize();
        Vec3[] f = frame(dir);
        Vec3 side = f[0], up = f[1];
        float time = level.getGameTime() + r.nextFloat();
        float light = 0.75F + 0.25F * moonLight(level, p.blockPosition());
        shaft(level, d -> tip.add(dir.scale(d)), length, fp, time, MOON_CORE, MOON, MOON_DEEP, 1.6F * light, 3.2F * light, 5.0F);
        int steps = (int) (length / 0.15);
        for (int i = 1; i <= steps; i++) {
            Vec3 at = tip.add(dir.scale(i * 0.15));
            if (!fp && r.nextInt(12) == 0) // moondust sifting down
                level.addParticle(SpellParticles.glow(r.nextBoolean() ? MOON_CORE : MOON, 0.8F), at.x + jitter(r, 0.12), at.y + jitter(r, 0.12),
                        at.z + jitter(r, 0.12), jitter(r, 0.004), -0.012, jitter(r, 0.004));
        }
        for (int k = 0; k < 6; k++) { // a slow halo where it strikes
            double a = time * 0.12 + k * Math.PI / 3;
            add(level, SpellParticles.glow(k % 2 == 0 ? MOON_CORE : MOON, 0.9F), end.add(side.scale(Math.cos(a) * 0.32)).add(up.scale(Math.sin(a) * 0.32)));
        }
        flare(level, r, end, dir, time, MOON_CORE, MOON, light);
        if (r.nextInt(3) == 0) level.addParticle(SpellParticles.spark(MOON_CORE), end.x, end.y, end.z, jitter(r, 0.06), 0.02, jitter(r, 0.06));
        float bloom = fp ? 0.3F : 1;
        add(level, SpellParticles.glow(MOON_DEEP, 4.4F * bloom), tip);
        add(level, SpellParticles.glow(MOON, 3.0F * bloom), tip);
        add(level, SpellParticles.glow(MOON_CORE, 1.8F * bloom), tip);
    }

    /**
     * Dawnlight: a column of warm light round the caster. Six strands of beads rise and turn round them, rose at the foot,
     * apricot, warm white at the top, narrowing as they climb; a soft shaft above the head; a turning ring of light on the
     * ground marks the reach, and sparks lift off the ground inside it. Larger at dawn and dusk.
     */
    private static void dawnlight(ClientLevel level, Player p, boolean fp) {
        RandomSource r = level.getRandom();
        float time = level.getGameTime() + r.nextFloat();
        float glow = dawnGlow(level);
        Vec3 base = p.position();
        if (!fp) {
            for (int strand = 0; strand < 8; strand++)
                for (int m = 0; m < 9; m++) {
                    double u = (time * 0.022 + m / 9.0 + strand * 0.06) % 1.0;
                    double a = strand * Math.PI / 4 + u * 3.2 + time * 0.04, rad = 1.05 - 0.4 * u;
                    Vec3 at = base.add(Math.cos(a) * rad, u * 2.9, Math.sin(a) * rad);
                    int colour = u < 0.3 ? DAWN_ROSE : u < 0.7 ? DAWN : DAWN_CORE;
                    add(level, SpellParticles.glow(colour, (float) (1.5 - 0.6 * u) * glow), at);
                }
            for (double h = 2.1; h < 3.6; h += 0.3) // the shaft above the head
                add(level, SpellParticles.glow(h < 2.8 ? DAWN : DAWN_CORE, (float) (2.6 - (h - 2.1) * 0.9) * glow), base.add(0, h, 0));
        }
        // the ring on the ground: the reach of the light
        for (int k = 0; k < 80; k++) {
            if ((k + (int) (time * 0.5)) % 6 == 0) continue; // a turning dash
            double a = k * Math.PI * 2 / 80;
            double x = base.x + Math.cos(a) * DAWN_RADIUS, z = base.z + Math.sin(a) * DAWN_RADIUS;
            int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
            double y = Math.clamp(ground, base.y - 2, base.y + 2) + 0.12;
            add(level, SpellParticles.glow(k % 4 == 0 ? DAWN_CORE : k % 2 == 0 ? DAWN : DAWN_ROSE, 1.5F * glow), new Vec3(x, y, z));
        }
        for (int k = 0; k < 6; k++) { // a soft pool of light inside the ring
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * DAWN_RADIUS;
            add(level, SpellParticles.glow(DAWN, 2.4F * glow), new Vec3(base.x + Math.cos(a) * d, base.y + 0.1, base.z + Math.sin(a) * d));
        }
        for (int i = 0; i < 4; i++) { // motes rising out of the whole circle
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * DAWN_RADIUS;
            level.addParticle(SpellParticles.glow(r.nextBoolean() ? DAWN_CORE : DAWN_ROSE, 0.9F + r.nextFloat() * 0.6F), base.x + Math.cos(a) * d, base.y + 0.15,
                    base.z + Math.sin(a) * d, jitter(r, 0.004), 0.035 + r.nextDouble() * 0.03, jitter(r, 0.004));
        }
        for (int i = 0; i < 4; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 0.8 + r.nextDouble() * (DAWN_RADIUS - 0.8);
            level.addParticle(SpellParticles.spark(r.nextBoolean() ? DAWN_CORE : DAWN), base.x + Math.cos(a) * d, base.y + 0.2, base.z + Math.sin(a) * d, 0, 0.05, 0);
        }
        if (r.nextInt(2) == 0) { // motes lifting off the caster
            double a = r.nextDouble() * Math.PI * 2;
            level.addParticle(SpellParticles.glow(DAWN_CORE, 1.1F), base.x + Math.cos(a) * 0.5, base.y + 0.3 + r.nextDouble() * 1.2, base.z + Math.sin(a) * 0.5,
                    0, 0.05, 0);
        }
    }

    /**
     * Ember Stream: a roaring cone of fire from the staff, ~6 blocks: billows of white-yellow, orange and deep red glow
     * thrown out along the cone, slowing and cooling as they go, flames among them, smoke curling off the far end and sparks
     * where it strikes. In water it keeps burning, in a rush of bubbles.
     */
    private static void ember(ClientLevel level, Player p, Vec3 tip, boolean fp) {
        RandomSource r = level.getRandom();
        Vec3 end = rayEnd(p, EMBER_RANGE);
        double reach = Math.max(1, Math.min(EMBER_RANGE, end.distanceTo(tip)));
        Vec3 dir = p.getViewVector(1);
        Vec3[] f = frame(dir);
        Vec3 side = f[0], up = f[1];
        Vec3 start = tip.add(dir.scale(fp ? 0.5 : 0.15));
        double speed = reach * (1 - 0.86) * 1.05; // a glow's drift slows by 0.86 a tick: this carries it about the reach
        for (int i = 0; i < 18; i++) {
            Vec3 v = dir.add(side.scale(jitter(r, 0.22))).add(up.scale(jitter(r, 0.22))).normalize().scale(speed * (0.85 + r.nextDouble() * 0.3));
            int pick = r.nextInt(10);
            int colour = pick < 3 ? EMBER_CORE : pick < 8 ? EMBER : EMBER_DEEP;
            float size = (pick < 3 ? 1.4F : 2.2F) + r.nextFloat() * 1.2F;
            level.addParticle(SpellParticles.glow(colour, size * (fp ? 0.6F : 1)), start.x, start.y, start.z, v.x, v.y + 0.01, v.z);
        }
        double flame = reach * (1 - 0.96) * 1.3; // vanilla flames slow by 0.96 a tick and die sooner
        for (int i = 0; i < 4; i++) {
            Vec3 v = dir.add(side.scale(jitter(r, 0.18))).add(up.scale(jitter(r, 0.18))).normalize().scale(flame * (0.8 + r.nextDouble() * 0.4));
            level.addParticle(ParticleTypes.FLAME, start.x, start.y, start.z, v.x, v.y, v.z);
        }
        Vec3 far = tip.add(dir.scale(reach * 0.8));
        if (r.nextInt(2) == 0) level.addParticle(ParticleTypes.SMOKE, far.x + jitter(r, 0.3), far.y + jitter(r, 0.2), far.z + jitter(r, 0.3),
                dir.x * 0.04, 0.04, dir.z * 0.04);
        if (r.nextInt(6) == 0) level.addParticle(ParticleTypes.LAVA, end.x, end.y, end.z, 0, 0, 0);
        if (Spells.ray(p, EMBER_RANGE).getType() != HitResult.Type.MISS) {
            flare(level, r, end, dir, level.getGameTime() + r.nextFloat(), EMBER_CORE, EMBER, 0.8F);
            level.addParticle(SpellParticles.spark(EMBER_CORE), end.x, end.y, end.z, jitter(r, 0.12) - dir.x * 0.05, 0.05, jitter(r, 0.12) - dir.z * 0.05);
        }
        for (int i = 0; i < 3; i++) { // underwater it does not go out: it boils
            Vec3 at = tip.add(dir.scale(r.nextDouble() * reach)).add(side.scale(jitter(r, 0.3))).add(up.scale(jitter(r, 0.3)));
            if (level.getFluidState(BlockPos.containing(at)).is(net.minecraft.tags.FluidTags.WATER))
                level.addParticle(ParticleTypes.BUBBLE, at.x, at.y, at.z, dir.x * 0.1, 0.05, dir.z * 0.1);
        }
        float bloom = fp ? 0.3F : 1;
        add(level, SpellParticles.glow(EMBER, 3.0F * bloom), tip);
        add(level, SpellParticles.glow(EMBER_CORE, 1.6F * bloom), tip);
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
        int steps = (int) (length / 0.08);
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            Vec3 at = cord(from, tip, side, up, length, t, time);
            float n = near(fp, (1 - t) * length);
            float shimmer = 1 + 0.15F * Mth.sin((float) (t * length * 3.3) - time * 0.9F);
            add(level, SpellParticles.glow(DEATH_CORE, 1.1F * n), at);
            add(level, SpellParticles.glow(DEATH, 2.0F * shimmer * n), at);
            if (i % 2 == 0) add(level, SpellParticles.glow(DEATH_DARK, 3.4F * shimmer * n), at);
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
    static float near(Vec3 at) {
        Minecraft mc = Minecraft.getInstance();
        return (float) Math.clamp(mc.gameRenderer.mainCamera().position().distanceTo(at) / 2.5, 0.25, 1.0);
    }

    static void glow(ClientLevel level, int rgb, float size, Vec3 at) {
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
    static List<Vec3> jag(RandomSource r, Vec3 a, Vec3 b, double spread) {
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

    /**
     * Starfall's landing: a white flash and a pillar of light where it struck that fade in a few ticks, a ring of gold light
     * racing out over the ground to the edge of its reach, and stardust thrown up and out.
     */
    private static Fx starfall(Vec3 at) {
        return (level, r, age) -> {
            if (age > 12) return false;
            if (age == 0) {
                for (int i = 0; i < 4; i++) glow(level, i == 0 ? 0xFFFFFF : STARLIGHT, 8, at.add(jitter(r, 0.3), 0.3 + r.nextDouble() * 0.6, jitter(r, 0.3)));
                for (int i = 0; i < 28; i++) {
                    double a = r.nextDouble() * Math.PI * 2, s = 0.15 + r.nextDouble() * 0.25;
                    level.addParticle(SpellParticles.glow(i % 3 == 0 ? STARLIGHT_CORE : STARLIGHT, 2.2F + r.nextFloat() * 1.5F), at.x, at.y + 0.3, at.z,
                            Math.cos(a) * s, 0.05 + r.nextDouble() * 0.15, Math.sin(a) * s);
                }
                for (int i = 0; i < 18; i++)
                    level.addParticle(SpellParticles.spark(i % 2 == 0 ? STARLIGHT_CORE : STARLIGHT_BLUE), at.x, at.y + 0.4, at.z, jitter(r, 0.35), 0.2 + r.nextDouble() * 0.3, jitter(r, 0.35));
                for (int i = 0; i < 12; i++) level.addParticle(ParticleTypes.END_ROD, at.x, at.y + 0.3, at.z, jitter(r, 0.25), 0.1 + r.nextDouble() * 0.2, jitter(r, 0.25));
                level.addParticle(ParticleTypes.FIREWORK, at.x, at.y + 0.5, at.z, 0, 0.05, 0);
            }
            float fade = 1 - age / 13F;
            if (age < 6) // the pillar of light it leaves, fading
                for (double h = 0; h < 5; h += 0.25)
                    glow(level, h < 1.5 ? STARLIGHT_CORE : STARLIGHT, Math.min(7.5F, (float) (5.2 - h * 0.6) * (1 - age / 6F) + 0.6F), at.add(0, h, 0));
            double rad = (STARFALL_RADIUS + 0.4) * (1 - Math.pow(1 - Math.min(1, age / 8.0), 2)); // the ring races out and slows
            int n = 40;
            for (int k = 0; k < n; k++) {
                double a = k * Math.PI * 2 / n + age * 0.05;
                double x = at.x + Math.cos(a) * rad, z = at.z + Math.sin(a) * rad;
                int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
                Vec3 p = new Vec3(x, Math.clamp(ground, at.y - 1.5, at.y + 1.5) + 0.12, z);
                glow(level, k % 3 == 0 ? STARLIGHT_CORE : k % 3 == 1 ? STARLIGHT : STARLIGHT_BLUE, 2.8F * fade + 0.4F, p);
            }
            return true;
        };
    }

    // ---- the runes' spells ----

    /**
     * Flame Burst: for a few ticks the staff roars out a wide cone of fire, white-yellow at its heart and deep red at its edge,
     * its front thrown out first; then single flames and smoke hang where it was. To the caster's own eyes it starts well ahead
     * of the staff: fire at arm's length would fill the view.
     */
    private static Fx flameBurst(Vec3 tip, Vec3 dir) {
        Vec3[] f = frame(dir);
        Vec3 side = f[0], up = f[1];
        double reach = RuneSpells.FLAME_RANGE;
        double ahead = Minecraft.getInstance().gameRenderer.mainCamera().position().distanceTo(tip) < 1.5 ? 2.4 : 0;
        return (level, r, age) -> {
            if (age > 10) return false;
            if (age < 6) {
                for (int i = 0; i < (age < 2 ? 46 : 30); i++) {
                    double a = r.nextDouble() * Math.PI * 2, out = Math.sqrt(r.nextDouble()); // even over the cone's mouth
                    Vec3 v = dir.add(side.scale(Math.cos(a) * out * 0.72)).add(up.scale(Math.sin(a) * out * 0.5)).normalize()
                            .scale(reach * (1 - 0.86) * (0.75 + r.nextDouble() * 0.4)); // a glow's drift slows by 0.86 a tick
                    int colour = out < 0.35 ? EMBER_CORE : out < 0.8 ? EMBER : EMBER_DEEP;
                    if (ahead > 0) v = v.scale(0.7); // the same reach, from further out
                    Vec3 at = tip.add(v.normalize().scale(ahead)).add(v.scale(r.nextDouble() * 1.5));
                    level.addParticle(SpellParticles.glow(colour, (float) (2.0 + out * 1.6 + r.nextFloat()) * near(at)), at.x, at.y, at.z, v.x, v.y + 0.012, v.z);
                }
                for (int i = 0; i < 9; i++) {
                    Vec3 v = dir.add(side.scale(jitter(r, 0.6))).add(up.scale(jitter(r, 0.4))).normalize().scale(reach * (1 - 0.96) * (0.9 + r.nextDouble() * 0.5));
                    Vec3 at = tip.add(v.normalize().scale(ahead));
                    level.addParticle(ParticleTypes.FLAME, at.x, at.y, at.z, v.x, v.y, v.z);
                }
                glow(level, EMBER, 4.5F, tip);
                glow(level, EMBER_CORE, 2.6F, tip);
            }
            if (age == 2) for (int i = 0; i < 6; i++) { // gobs of fire spat out of it
                Vec3 at = tip.add(dir.scale(2 + r.nextDouble() * 3)).add(side.scale(jitter(r, 1.2)));
                level.addParticle(ParticleTypes.LAVA, at.x, at.y, at.z, 0, 0, 0);
            }
            for (int i = 0; i < 3 && age > 2; i++) {
                double d = reach * (0.45 + r.nextDouble() * 0.5);
                Vec3 at = tip.add(dir.scale(d)).add(side.scale(jitter(r, d * 0.5))).add(up.scale(jitter(r, d * 0.3)));
                level.addParticle(i == 0 ? ParticleTypes.LARGE_SMOKE : i == 1 ? ParticleTypes.SMOKE : SpellParticles.spark(EMBER_CORE), at.x, at.y, at.z, dir.x * 0.03, 0.05, dir.z * 0.03);
            }
            return true;
        };
    }

    /** The top of the ground within 2 blocks of {@code y} (also under a roof), or {@code y}. */
    static double ground(ClientLevel level, double x, double y, double z) {
        for (int i = 1; i >= -2; i--) {
            BlockPos pos = BlockPos.containing(x, y + i - 0.01, z);
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) return pos.getY() + 0.9;
            var shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty()) return pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
        }
        return y;
    }

    /**
     * Frost Nova: a wall of cold races out over the ground from the caster to its edge, snow mist behind it, and two rings of
     * ice spikes burst up in its wake, leaning out; they stand a moment and sink.
     */
    private static Fx frostNova(ClientLevel level0, Vec3 feet, double radius) {
        RandomSource rnd = level0.getRandom();
        Minecraft mc = Minecraft.getInstance();
        for (int ring = 0; ring < 2; ring++) {
            int n = ring == 0 ? 9 : 16;
            double out = radius * (ring == 0 ? 0.48 : 0.86);
            for (int k = 0; k < n; k++) {
                double a = (k + jitter(rnd, 0.3)) * Math.PI * 2 / n, d = out + jitter(rnd, 0.35);
                double x = feet.x + Math.cos(a) * d, z = feet.z + Math.sin(a) * d, lean = 0.3 + rnd.nextDouble() * 0.2;
                BlockState ice = (k % 3 == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState();
                SpikeChip.spike(mc, level0, ice, new Vec3(x, ground(level0, x, feet.y, z), z), Math.cos(a) * lean, Math.sin(a) * lean,
                        0.7 + rnd.nextDouble() * (ring == 0 ? 0.5 : 0.9), 0.3 + rnd.nextDouble() * 0.14, ring == 0 ? 1 : 4);
            }
        }
        return (level, r, age) -> {
            if (age > 12) return false;
            double front = radius * (1 - Math.pow(1 - Math.min(1, (age + 1) / 7.0), 2));
            float fade = 1 - age / 13F;
            if (age < 8) {
                int n = (int) (16 + front * 13);
                for (int k = 0; k < n; k++) {
                    double a = k * Math.PI * 2 / n + age * 0.08, x = feet.x + Math.cos(a) * front, z = feet.z + Math.sin(a) * front;
                    double y = ground(level, x, feet.y, z);
                    glow(level, k % 2 == 0 ? ICE_CORE : ICE, 2.6F * fade + 0.6F, new Vec3(x, y + 0.12, z));
                    glow(level, ICE_DEEP, 3.2F * fade, new Vec3(x - Math.cos(a) * 0.25, y + 0.3 + r.nextDouble() * 0.25, z - Math.sin(a) * 0.25));
                    if (k % 4 == 0) level.addParticle(SpellParticles.shard(ICE_CORE, 0.9F), x, y + 0.2, z, Math.cos(a) * 0.1, 0.1 + r.nextDouble() * 0.12, Math.sin(a) * 0.1);
                    if (k % 5 == 0) level.addParticle(ParticleTypes.SNOWFLAKE, x, y + 0.3, z, Math.cos(a) * 0.08, 0.05, Math.sin(a) * 0.08);
                }
            }
            for (int i = 0; i < 8; i++) { // the mist it leaves
                double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * front;
                double x = feet.x + Math.cos(a) * d, z = feet.z + Math.sin(a) * d;
                level.addParticle(SpellParticles.glow(i % 2 == 0 ? ICE : ICE_CORE, 2.4F * fade + 0.4F), x, ground(level, x, feet.y, z) + 0.2, z, Math.cos(a) * 0.02, 0.012, Math.sin(a) * 0.02);
            }
            return true;
        };
    }

    /** Dawnflare opens: a white flash, long rays turning as they fade, sparks and motes thrown out all round. */
    private static Fx dawnflare(Vec3 at) {
        return (level, r, age) -> {
            if (age > 8) return false;
            float fade = 1 - age / 9F;
            glow(level, 0xFFFFFF, 7 * fade, at);
            glow(level, LIGHT, 8 * fade, at);
            for (int k = 0; k < 12; k++) { // rays in a tilted wheel, every other one short
                double a = k * Math.PI / 6 + age * 0.06, len = (k % 2 == 0 ? 2.6 : 1.5) * Math.min(1, (age + 1) / 3.0);
                Vec3 out = new Vec3(Math.cos(a), Math.sin(a) * 0.9, Math.sin(a + k % 2) * 0.5).normalize();
                for (double d = 0.4; d < len; d += 0.12) glow(level, d < len * 0.5 ? LIGHT_CORE : LIGHT, (float) (1.7 * (1 - d / len) + 0.4) * fade, at.add(out.scale(d)));
            }
            if (age == 0) for (int i = 0; i < 36; i++) {
                Vec3 v = new Vec3(jitter(r, 1), jitter(r, 1), jitter(r, 1)).normalize().scale(0.12 + r.nextDouble() * 0.2);
                level.addParticle(i % 3 == 0 ? SpellParticles.glow(LIGHT_CORE, 2) : SpellParticles.spark(i % 3 == 1 ? LIGHT : LIGHT_CORE), at.x, at.y, at.z, v.x, v.y, v.z);
            }
            return true;
        };
    }

    private static final int WARD_SIGNS = 6;

    /** Warding is cast: a circle of rune strokes on the ground that lifts round the caster from feet to head and opens into the shield. */
    private static Fx warding(Vec3 feet) {
        return (level, r, age) -> {
            if (age > 9) return false;
            double y = Math.min(2.1, age * 0.25) + 0.1, radius = 1.0 + 0.1 * Math.sin(age * 0.4);
            for (int k = 0; k < 44; k++) {
                double a = k * Math.PI * 2 / 44 + age * 0.12;
                glow(level, k % 4 == 0 ? RuneSpells.WARD_CORE : RuneSpells.WARD, 1.5F, feet.add(Math.cos(a) * radius, y, Math.sin(a) * radius));
                if (k % 2 == 0 && age < 6) glow(level, RuneSpells.WARD_DEEP, 1.8F, feet.add(Math.cos(a) * 1.25, 0.08, Math.sin(a) * 1.25));
            }
            for (int s = 0; s < WARD_SIGNS && age < 8; s++) sign(level, feet.add(0, y - 0.1, 0), s * Math.PI * 2 / WARD_SIGNS - age * 0.06, 1.15, 0.36, 1.2F);
            for (int i = 0; i < 4; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                level.addParticle(SpellParticles.spark(RuneSpells.WARD_CORE), feet.x + Math.cos(a) * 1.1, feet.y + 0.1, feet.z + Math.sin(a) * 1.1, 0, 0.12, 0);
            }
            return true;
        };
    }

    /** One rune stroke standing on a circle round {@code c}: a stave with two raised arms, the old sign of warding. */
    private static void sign(ClientLevel level, Vec3 c, double angle, double radius, double height, float size) {
        Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), along = new Vec3(-out.z, 0, out.x), base = c.add(out.scale(radius));
        for (double t = 0; t <= 1; t += 0.2) glow(level, RuneSpells.WARD_CORE, size, base.add(0, t * height, 0));
        for (int s = -1; s <= 1; s += 2)
            for (double t = 0.25; t <= 1; t += 0.25) glow(level, RuneSpells.WARD_CORE, size, base.add(along.scale(s * t * height * 0.45)).add(0, height * (0.45 + 0.55 * t), 0));
    }

    /**
     * The shield while it lasts: a shell of pale green motes lying in slow meridians round the caster, two belts turning against
     * each other, the ward signs going round at chest height; thinner as it is worn down and flickering in its last second.
     * In first person only one belt with its signs, wider and at the lower edge of the view, so it is seen but never blinds.
     */
    private static void ward(ClientLevel level, Player p, RuneSpells.Ward ward, boolean fp) {
        long left = ward.until() - level.getGameTime();
        if (left < 20 && left % 4 < 2) return;
        double t = level.getGameTime();
        Vec3 c = p.position().add(0, p.getBbHeight() * 0.52 + (fp ? 0.55 : 0), 0);
        double wide = fp ? 1.7 : 0.95, tall = p.getBbHeight() * 0.64;
        float strength = (float) Math.clamp(0.55 + ward.left() / 16.0, 0.6, 1.0);
        if (!fp) {
            int meridians = 8;
            for (int m = 0; m < meridians; m++)
                for (int k = 1; k < 10; k++) {
                    double lat = -Math.PI / 2 + k * Math.PI / 10, a = m * Math.PI * 2 / meridians + t * 0.03 + Math.sin(lat) * 0.5;
                    Vec3 at = c.add(Math.cos(a) * Math.cos(lat) * wide, Math.sin(lat) * tall, Math.sin(a) * Math.cos(lat) * wide);
                    glow(level, (k + (int) (t * 0.5)) % 5 == 0 ? RuneSpells.WARD_CORE : m % 2 == 0 ? RuneSpells.WARD : RuneSpells.WARD_DEEP, 1.15F * strength, at);
                }
        }
        for (int belt = fp ? 1 : 0; belt < 2; belt++)
            for (int k = 0; k < 26; k++) {
                double h = belt == 0 ? 0.45 : -0.45, r = wide * Math.sqrt(1 - h * h) + 0.04, a = k * Math.PI * 2 / 26 + (belt == 0 ? t : -t) * 0.07;
                glow(level, k % 3 == 0 ? RuneSpells.WARD_CORE : RuneSpells.WARD, 1.2F * strength, c.add(Math.cos(a) * r, h * tall + Math.sin(a * 3) * 0.03, Math.sin(a) * r));
            }
        for (int s = 0; s < WARD_SIGNS; s++) sign(level, c.add(0, fp ? -0.6 : -0.15, 0), s * Math.PI * 2 / WARD_SIGNS + t * 0.05, wide + 0.12, fp ? 0.2 : 0.3, 0.9F * strength);
    }

    private static void add(ClientLevel level, net.minecraft.core.particles.ParticleOptions particle, Vec3 at) {
        level.addParticle(particle, at.x, at.y, at.z, 0, 0, 0);
    }

    static double jitter(RandomSource r, double spread) {
        return (r.nextDouble() - 0.5) * 2 * spread;
    }

    private SpellVisuals() {}
}
