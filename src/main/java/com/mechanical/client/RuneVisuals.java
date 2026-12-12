package com.mechanical.client;

import static com.mechanical.client.SpellVisuals.glow;
import static com.mechanical.client.SpellVisuals.ground;
import static com.mechanical.client.SpellVisuals.jag;
import static com.mechanical.client.SpellVisuals.jitter;
import static com.mechanical.magic.BaseSpells.*;

import java.util.List;

import com.mechanical.magic.SpellParticles;
import com.mechanical.magic.SpellZone;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The looks of the later runes' spells (RuneSpells). Novas, each played once: Thunderclap (a bolt and a ring of arcs racing
 * out), Veil (a rolling wall of dark with eyes in it), Blood Rite (a star of blood that bursts). Zones, drawn every tick by the
 * {@link SpellZone} on this client: Updraft (a whirling column), Quake (glowing fissures, rock heaving up), Bramble Field
 * (thorny vines growing in arches), Withering Ground (a sick pool with bone claws), Mind Snare (a turning spiral in a cage of
 * threads). What a zone has of fixed shape is drawn from its entity id, so it stays put.
 */
final class RuneVisuals {
    private static final int EARTH_GLOW = 0xFFB050, EARTH_HOT = 0xFFE2A0, EARTH_DARK = 0x7A4A20;

    static void zone(SpellZone zone) {
        if (!(zone.level() instanceof ClientLevel level) || zone.kind() == null) return;
        Vec3 at = zone.position();
        double radius = zone.kind().radius();
        RandomSource r = level.getRandom();
        int t = zone.tickCount, left = zone.kind().life() - t;
        float life = (float) Math.clamp(Math.min(t / 8.0, left / 10.0), 0.0, 1.0); // opens, and closes at the end
        RandomSource fixed = RandomSource.create(zone.getId() * 7919L);
        switch (zone.kindId()) {
            case "updraft" -> updraft(level, r, at, radius, zone.kind().height(), t, life);
            case "quake" -> quake(level, r, fixed, at, radius, t, left, life);
            case "bramble_field" -> brambles(level, r, fixed, at, radius, t, life);
            case "withering_ground" -> withering(level, r, at, radius, t, left, life);
            case "mind_snare" -> snare(level, r, at, radius, t, life);
            default -> {}
        }
    }

    /** {@code up} over the ground, {@code d} blocks from {@code c} in direction {@code a}. */
    private static Vec3 on(ClientLevel level, Vec3 c, double a, double d, double up) {
        double x = c.x + Math.cos(a) * d, z = c.z + Math.sin(a) * d;
        return new Vec3(x, ground(level, x, c.y, z) + up, z);
    }

    /** A piece of lightning, sparser than Chain Spark's (a whole ring of them is drawn at once). */
    private static void arc(ClientLevel level, Vec3 a, Vec3 b, float size) {
        int steps = Math.max(1, (int) (a.distanceTo(b) / 0.1));
        for (int i = 0; i < steps; i++) {
            Vec3 p = a.lerp(b, (double) i / steps);
            glow(level, SPARK_CORE, 0.9F * size, p);
            glow(level, SPARK, 1.7F * size, p);
            if (i % 2 == 0) glow(level, SPARK_HAZE, 2.8F * size, p);
        }
    }

    // ---- Thunderclap ----

    static SpellVisuals.Fx thunderclap(Vec3 feet, double radius) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
        boolean inside = eye.distanceTo(feet.add(0, 1.6, 0)) < 1.5; // the caster's own eyes: no bolt through the view
        return (level, r, age) -> {
            if (age > 9) return false;
            double front = radius * (1 - Math.pow(1 - Math.min(1, (age + 1) / 5.0), 2));
            float fade = 1 - age / 10F;
            if (age < 4 && !inside) { // the stroke from above, a new jag each tick
                List<Vec3> nodes = jag(r, feet.add(jitter(r, 0.8), 8, jitter(r, 0.8)), feet.add(0, 2.2, 0), 0.4);
                for (int k = 0; k + 1 < nodes.size(); k++) {
                    arc(level, nodes.get(k), nodes.get(k + 1), 1.5F * fade);
                    if (r.nextInt(4) == 0) arc(level, nodes.get(k), nodes.get(k).add(jitter(r, 1.2), -r.nextDouble() * 0.8, jitter(r, 1.2)), 0.8F * fade);
                }
            }
            int n = 26;
            Vec3 first = null, last = null;
            for (int k = 0; k <= n; k++) { // the ring of arcs
                Vec3 p = k == n ? first : on(level, feet, k * Math.PI * 2 / n, front + jitter(r, 0.3), 0.15 + r.nextDouble() * 0.45);
                if (last != null && age < 7) arc(level, last, p, fade);
                if (first == null) first = p;
                last = p;
            }
            if (age < 6) for (int k = 0; k < 6; k++) { // strokes along the ground from the caster out to it
                double a = r.nextDouble() * Math.PI * 2;
                List<Vec3> nodes = jag(r, on(level, feet, a, 0.7, 0.15), on(level, feet, a + jitter(r, 0.2), front, 0.2), 0.22);
                for (int i = 0; i + 1 < nodes.size(); i++) arc(level, nodes.get(i), nodes.get(i + 1), 0.75F * fade);
            }
            for (int i = 0; i < 5; i++) { // the air it throws before it
                double a = r.nextDouble() * Math.PI * 2;
                Vec3 p = on(level, feet, a, front, 0.3);
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, Math.cos(a) * 0.4, 0.25, Math.sin(a) * 0.4);
                level.addParticle(SpellParticles.glow(SPARK_HAZE, 3.5F * fade), p.x, p.y - 0.15, p.z, Math.cos(a) * 0.16, 0.02, Math.sin(a) * 0.16);
            }
            return true;
        };
    }

    // ---- Veil ----

    /** A still glow that blends with those behind it (SpellParticle.blends). */
    private static void soft(int rgb, float size, Vec3 at) {
        if (Minecraft.getInstance().particleEngine.createParticle(SpellParticles.glow(rgb, size * SpellVisuals.near(at)), at.x, at.y, at.z, 0, 0, 0) instanceof SpellParticle p) p.blends = true;
    }

    static SpellVisuals.Fx veil(Vec3 feet, double radius) {
        return (level, r, age) -> {
            if (age > 22) return false;
            double front = radius * (1 - Math.pow(1 - Math.min(1, (age + 1) / 11.0), 2));
            float fade = age < 12 ? 1 : 1 - (age - 12) / 11F;
            int n = (int) (30 + front * 45);
            for (int k = 0; k < n; k++) { // the rolling wall: a curtain whose crest leans out and curls; scattered (golden steps), so no rows show
                double a = k * 2.39996 + age * 0.03, tall = (1.5 + 0.35 * Math.sin(a * 5 + age * 0.5)) * Math.min(1, (age + 2) / 6.0) * (0.4 + 0.6 * fade);
                double h = 0.1 + tall * (k * 0.7548777 % 1);
                soft(k % 7 == 0 ? SHADOW : SHADOW_DARK, 6.6F * fade + 0.6F, on(level, feet, a, front + 0.14 * h * h, h));
                if (k % 5 != 0) continue;
                Vec3 crest = on(level, feet, a, front + 0.5, tall);
                soft(SHADOW, 2.6F * fade, crest);
                if (k % 20 == 0) level.addParticle(SpellParticles.glow(SHADOW_CORE, 1.1F * fade), crest.x, crest.y, crest.z, Math.cos(a) * 0.04, 0.03, Math.sin(a) * 0.04);
            }
            for (int i = 0; i < 12; i++) { // the dark it leaves lying
                double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * front;
                Vec3 p = on(level, feet, a, d, 0.1 + r.nextDouble() * 0.3);
                level.addParticle(SpellParticles.glow(i % 3 == 0 ? SHADOW : SHADOW_DARK, 4.2F * fade), p.x, p.y, p.z, Math.cos(a) * 0.015, 0.01, Math.sin(a) * 0.015);
            }
            if (age >= 4 && age < 19) for (int k = 0; k < 7; k++) { // eyes open in it, looking out
                int shown = age - 4 - k % 3 * 2;
                if (shown < 0 || shown == 7 || shown == 8) continue; // late ones, and a blink
                double a = k * Math.PI * 2 / 7 + 0.4, gap = 0.16 / Math.max(1, front);
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 p = on(level, feet, a + s * gap, front + 0.75, 0.85 + 0.2 * (k % 2));
                    glow(level, SHADOW_CORE, 1.7F, p);
                    glow(level, 0xFFFFFF, 0.7F, p);
                }
            }
            return true;
        };
    }

    // ---- Blood Rite ----

    static SpellVisuals.Fx bloodRite(ClientLevel level0, Vec3 feet, double radius) {
        double star = radius * 0.62;
        for (int k = 0; k < 5; k++) { // a thorn of clotted blood bursts from each point
            double a = k * Math.PI * 2 / 5 - Math.PI / 2;
            SpikeChip.spike(Minecraft.getInstance(), level0, Blocks.NETHER_WART_BLOCK.defaultBlockState(), on(level0, feet, a, star, 0),
                    Math.cos(a) * 0.35, Math.sin(a) * 0.35, 1.3, 0.34, 5);
        }
        return (level, r, age) -> {
            if (age > 17) return false;
            float fade = age < 10 ? 1 : 1 - (age - 10) / 8F;
            double drawn = Math.min(1, (age + 1) / 5.0);
            for (int k = 0; k < 5; k++) { // the five strokes of the star, drawn from every point at once
                double a = k * Math.PI * 2 / 5 - Math.PI / 2, b = a + Math.PI * 4 / 5;
                Vec3 from = on(level, feet, a, star, 0.07), to = on(level, feet, b, star, 0.07);
                double length = from.distanceTo(to);
                for (double d = 0; d < length * drawn; d += 0.1) {
                    Vec3 p = from.lerp(to, d / length);
                    glow(level, BLOOD_DARK, 3.4F * fade, p);
                    glow(level, BLOOD, 2 * fade, p.add(0, 0.02, 0));
                }
                glow(level, BLOOD_CORE, 2 * fade, from);
            }
            for (int k = 0; k < 110 * drawn; k++) glow(level, k % 2 == 0 ? BLOOD : BLOOD_DARK, (k % 2 == 0 ? 1.8F : 2.8F) * fade, on(level, feet, k * Math.PI * 2 / 110 - Math.PI / 2, star, 0.07));
            if (age >= 4 && age < 11) { // then it bursts: a wave of drops thrown out to the edge
                double front = star + (radius - star) * Math.min(1, (age - 3) / 5.0);
                int n = 52;
                for (int k = 0; k < n; k++) {
                    double a = k * Math.PI * 2 / n + age * 0.1;
                    Vec3 p = on(level, feet, a, front, 0.15 + 0.55 * Math.sin(Math.min(1, (age - 3) / 7.0) * Math.PI) + r.nextDouble() * 0.15);
                    glow(level, k % 3 == 0 ? BLOOD_CORE : BLOOD, 2.2F * fade, p);
                    glow(level, BLOOD_DARK, 3 * fade, p.add(-Math.cos(a) * 0.25, -0.1, -Math.sin(a) * 0.25));
                    if (k % 3 == age % 3) level.addParticle(SpellParticles.shard(BLOOD, 1), p.x, p.y, p.z, Math.cos(a) * 0.14, 0.16, Math.sin(a) * 0.14);
                }
            }
            if (age < 9) for (int k = 0; k < 5; k++) { // the price: threads of it running down from the caster to the points
                double a = k * Math.PI * 2 / 5 - Math.PI / 2, u = (age + r.nextDouble()) / 9;
                glow(level, BLOOD, 1.6F, on(level, feet, a, star * u, 0.1 + (1 - u) * (1 - u)));
            }
            return true;
        };
    }

    // ---- Updraft ----

    private static void updraft(ClientLevel level, RandomSource r, Vec3 c, double radius, double height, int t, float life) {
        for (int arm = 0; arm < 4; arm++)
            for (int i = 0; i < 28; i++) { // ribbons of air climbing in a whirl, widening as they go
                double u = (i + r.nextDouble()) / 28, a = arm * Math.PI / 2 + u * 7 - t * 0.28, d = radius * (0.5 + 0.45 * u) * (0.3 + 0.7 * life);
                Vec3 p = c.add(Math.cos(a) * d, 0.1 + u * height * life, Math.sin(a) * d);
                level.addParticle(SpellParticles.glow(i % 3 == 0 ? WIND_CORE : i % 3 == 1 ? WIND : WIND_DEEP, (1.5F + (float) u) * SpellVisuals.near(p)), p.x, p.y, p.z,
                        Math.sin(a) * 0.07, 0.16, -Math.cos(a) * 0.07);
            }
        for (int k = 0; k < 48; k++) { // the ring where it takes hold of the ground
            double a = k * Math.PI * 2 / 48 - t * 0.2;
            glow(level, k % 3 == 0 ? WIND_CORE : WIND_DEEP, 2.4F * life, on(level, c, a, radius * (0.96 + 0.05 * Math.sin(a * 3 + t * 0.3)), 0.1));
        }
        double a = r.nextDouble() * Math.PI * 2;
        Vec3 p = on(level, c, a, radius * (0.4 + r.nextDouble() * 0.6), 0.2);
        if (t % 4 == 0) level.addParticle(ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFF8FB070), p.x, p.y + r.nextDouble() * 3, p.z, Math.sin(a) * 0.1, 0.3, -Math.cos(a) * 0.1);
        if (t % 12 == 3) level.addParticle(ParticleTypes.SMALL_GUST, c.x + jitter(r, 1), c.y + height * (0.4 + r.nextDouble() * 0.5), c.z + jitter(r, 1), 0, 0, 0);
    }

    // ---- Quake ----

    private static void quake(ClientLevel level, RandomSource r, RandomSource fixed, Vec3 c, double radius, int t, int left, float life) {
        BlockState under = level.getBlockState(BlockPos.containing(c.x, c.y - 0.5, c.z));
        BlockState soil = under.isAir() || !under.getFluidState().isEmpty() ? Blocks.STONE.defaultBlockState() : under;
        for (int k = 0; k < 6; k++) { // fissures from the middle, crooked, lit from below
            double a = k * Math.PI / 3 + (fixed.nextDouble() - 0.5) * 0.5, bend = (fixed.nextDouble() - 0.5) * 0.9, zig = fixed.nextDouble() * 6;
            int n = (int) (radius * life / 0.055); // so close, and blended, that no dots show: first the dark, then the light in it
            for (int core = 0; core < 2; core++)
                for (int i = 1; i <= n; i += 2 - core) {
                    double u = i * 0.055 / radius;
                    Vec3 p = on(level, c, a + bend * u + 0.16 * Math.sin(u * 17 + zig) / (0.5 + u), u * radius, 0.05 + 0.02 * core);
                    if (core == 0) soft(EARTH_DARK, (3.2F - (float) u) * life, p);
                    else soft(u < 0.5 ? EARTH_HOT : EARTH_GLOW, (1.9F - 0.5F * (float) u) * (0.85F + 0.15F * (float) Math.sin(t * 0.8 + u * 5)) * life, p);
                }
        }
        if (t % 3 == 1 && left > 12) { // slabs of rock heave up, stand and sink
            SpikeChip.spike(Minecraft.getInstance(), level, r.nextInt(3) == 0 ? soil : Blocks.COBBLED_DEEPSLATE.defaultBlockState(),
                    on(level, c, r.nextDouble() * Math.PI * 2, radius * (0.3 + 0.65 * r.nextDouble()), 0), jitter(r, 0.35), jitter(r, 0.35),
                    0.5 + r.nextDouble() * 0.6, 0.4 + r.nextDouble() * 0.25, 0);
        }
        BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, soil);
        for (int i = 0; i < 9 && left > 6; i++) {
            Vec3 p = on(level, c, r.nextDouble() * Math.PI * 2, radius * Math.sqrt(r.nextDouble()), 0.1);
            level.addParticle(dust, p.x, p.y, p.z, jitter(r, 0.1), 0.18 + r.nextDouble() * 0.22, jitter(r, 0.1));
        }
        if (t % 10 == 1 && left > 6) for (int k = 0; k < 22; k++) { // a tremor runs out with every shock
            double a = k * Math.PI * 2 / 22;
            Vec3 p = on(level, c, a, radius * 0.45, 0.12);
            level.addParticle(SpellParticles.glow(k % 2 == 0 ? EARTH_GLOW : EARTH_DARK, 2.6F), p.x, p.y, p.z, Math.cos(a) * radius * 0.085, 0, Math.sin(a) * radius * 0.085);
        }
    }

    // ---- Bramble Field ----

    private static void brambles(ClientLevel level, RandomSource r, RandomSource fixed, Vec3 c, double radius, int t, float life) {
        for (int v = 0; v < 13; v++) { // vines arching out of the ground and back into it, thorns on both sides
            double a0 = v * 2.4 + fixed.nextDouble(), d0 = radius * Math.sqrt((v + 0.5) / 13), a1 = a0 + 0.7 + fixed.nextDouble() * 1.1, d1 = radius * (0.35 + 0.6 * fixed.nextDouble());
            double tall = 0.45 + fixed.nextDouble() * 0.8, sway = fixed.nextDouble() * 6;
            Vec3 from = on(level, c, a0, d0, 0), to = on(level, c, a1, d1, 0), flat = to.subtract(from), side = new Vec3(-flat.z, 0, flat.x).normalize();
            int n = Math.max(6, (int) ((flat.length() + tall * 1.6) / 0.1));
            for (int i = 0; i <= n * life; i++) {
                double u = (double) i / n, curl = Math.sin(u * 9 + sway) * 0.1 + Math.sin(t * 0.08 + sway) * 0.04 * Math.sin(u * Math.PI);
                Vec3 p = from.lerp(to, u).add(side.scale(curl)).add(0, Math.sin(u * Math.PI) * tall, 0);
                float thick = 1.25F - 0.45F * (float) u;
                if ((i + t) % 2 == 0) glow(level, NATURE_DARK, 2.3F * thick, p); // a still glow lasts three ticks: every other one will do
                else glow(level, NATURE, 1.1F * thick, p.add(0, 0.035, 0));
                if (i % 4 == 2) {
                    double s = i % 8 == 2 ? 1 : -1;
                    glow(level, THORN, 0.8F, p.add(side.scale(s * 0.1)).add(0, 0.05, 0));
                    glow(level, THORN, 0.5F, p.add(side.scale(s * 0.16)).add(0, 0.09, 0));
                }
            }
        }
        if (t % 2 == 0) {
            Vec3 p = on(level, c, r.nextDouble() * Math.PI * 2, radius * Math.sqrt(r.nextDouble()), 0.2 + r.nextDouble() * 0.7);
            level.addParticle(t % 4 == 0 ? ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFF000000 | NATURE) : SpellParticles.glow(NATURE_CORE, 1), p.x, p.y, p.z,
                    jitter(r, 0.03), 0.02, jitter(r, 0.03));
        }
        if (t < 8) for (int i = 0; i < 6; i++) { // the ground breaks as they come
            Vec3 p = on(level, c, r.nextDouble() * Math.PI * 2, radius * r.nextDouble(), 0.1);
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState()), p.x, p.y, p.z, 0, 0.2, 0);
        }
    }

    // ---- Withering Ground ----

    private static void withering(ClientLevel level, RandomSource r, Vec3 c, double radius, int t, int left, float life) {
        for (int i = 0; i < 26 * life; i++) { // the pool: dark, with a sick shine drifting toward the middle
            double a = r.nextDouble() * Math.PI * 2, d = radius * Math.sqrt(r.nextDouble());
            Vec3 p = on(level, c, a, d, 0.06);
            boolean shine = i % 4 == 0;
            level.addParticle(SpellParticles.glow(shine ? DEATH : DEATH_DARK, (shine ? 2.4F : 4.2F) * life), p.x, p.y, p.z, -Math.cos(a) * 0.02, 0.004, -Math.sin(a) * 0.02);
        }
        for (int k = 0; k < 40; k++) { // its rim, licking inward like tongues
            double a = k * Math.PI * 2 / 40, lick = 0.35 * Math.max(0, Math.sin(a * 7 + t * 0.12));
            glow(level, k % 3 == 0 ? DEATH_CORE : DEATH, (1.9F - (float) lick) * life, on(level, c, a, radius - lick, 0.08));
        }
        if (t % 5 == 1 && left > 18) { // claws of bone reach up round the edge, crooked toward the middle: three fingers each
            double a = t / 5 * 2.4;
            for (int f = -1; f <= 1; f++)
                SpikeChip.spike(Minecraft.getInstance(), level, Blocks.BONE_BLOCK.defaultBlockState(), on(level, c, a + f * 0.16, radius * (0.82 - 0.06 * Math.abs(f)), 0),
                        -Math.cos(a) * 0.45 + jitter(r, 0.05), -Math.sin(a) * 0.45 + jitter(r, 0.05), f == 0 ? 1.15 : 0.85, 0.16, f + 1);
        }
        Vec3 p = on(level, c, r.nextDouble() * Math.PI * 2, radius * Math.sqrt(r.nextDouble()), 0.2);
        if (t % 6 == 0) level.addParticle(ParticleTypes.SOUL, p.x, p.y, p.z, 0, 0.05, 0);
        if (t % 2 == 0) level.addParticle(ParticleTypes.ASH, p.x, p.y + 0.8, p.z, 0, 0, 0);
        level.addParticle(SpellParticles.glow(DEATH_CORE, 1.1F), p.x, p.y, p.z, 0, 0.06, 0); // the life that leaves it
    }

    // ---- Mind Snare ----

    private static void snare(ClientLevel level, RandomSource r, Vec3 c, double radius, int t, float life) {
        for (int arm = 0; arm < 2; arm++)
            for (double u = 0.04; u <= 1; u += 0.028 / (1 + 3 * u)) { // a two-armed spiral that never stops turning
                Vec3 p = on(level, c, arm * Math.PI + u * 8.5 - t * 0.16, radius * u * life, 0.07);
                if (arm == 1) soft(MIND_DEEP, 2.2F, p);
                soft(arm == 0 ? MIND_CORE : MIND, 1.3F + (float) u, p);
            }
        double top = 2.5 * life;
        for (int k = 0; k < 7; k++) for (int core = 0; core < 2; core++) // the snare: swaying threads from the rim up to a knot above, each a light in a dim sheath
            for (int i = 0; i <= 60; i += 2 - core) {
                double u = i / 60.0, a = k * Math.PI * 2 / 7 + t * 0.02 + 0.35 * Math.sin(u * 4 + t * 0.12 + k), d = radius * life * Math.pow(1 - u, 0.7) + Math.sin(u * Math.PI) * 0.28 * (1 - u);
                Vec3 p = on(level, c, a, d, 0.1 + u * top);
                if (core == 0) soft(MIND_DEEP, 2.6F, p);
                else soft((int) (u * 22 + t) % 7 == 0 ? MIND_CORE : MIND, 1.5F, p);
            }
        Vec3 knot = c.add(0, top + 0.1 + 0.08 * Math.sin(t * 0.2), 0);
        glow(level, MIND_DEEP, 4.2F * life, knot);
        glow(level, MIND, 2.8F * life, knot);
        glow(level, MIND_CORE, 1.4F * life, knot);
        for (int k = 0; k < 3; k++) { // dazed stars circling it
            double a = t * 0.17 + k * Math.PI * 2 / 3;
            Vec3 p = knot.add(Math.cos(a) * 0.6, 0.12 * Math.sin(a * 2), Math.sin(a) * 0.6);
            glow(level, STAR, 1.2F * life, p);
            if ((t + k) % 5 == 0) level.addParticle(SpellParticles.spark(STAR), p.x, p.y, p.z, 0, 0, 0);
        }
        if (t % 3 == 0) {
            Vec3 p = on(level, c, r.nextDouble() * Math.PI * 2, radius * Math.sqrt(r.nextDouble()), 0.2);
            level.addParticle(SpellParticles.spark(MIND_CORE), p.x, p.y, p.z, 0, 0.06, 0);
        }
    }

    private RuneVisuals() {}
}
