package com.mechanical.magic;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The staffs' base spells (docs/staff-crafting-plan.md, "Spell-typer"; numbers there). Fire: Fireball, Ice: Ice Shard,
 * Arcane: Arcane Beam, Death: Life Drain. The channels' beams and tethers are drawn by client.SpellVisuals.
 */
public final class BaseSpells {
    // fire: white-hot core, orange, red rim; ice: white, pale blue, deep blue; arcane: lilac, violet, indigo; death: sick green, ash, crimson life
    public static final int FIRE_CORE = 0xFFE89A, FIRE = 0xFF8A26, FIRE_RIM = 0xE0401C;
    public static final int ICE_CORE = 0xF2FCFF, ICE = 0xA8E2FA, ICE_DEEP = 0x4F9AD8;
    public static final int ARCANE_CORE = 0xF4E6FF, ARCANE = 0xB070FF, ARCANE_DEEP = 0x6A2ED0;
    public static final int DEATH_CORE = 0xC8F08A, DEATH = 0x7E9C5E, DEATH_DARK = 0x26301E, LIFE = 0xE0283C;

    public static final float BEAM_RANGE = 16, DRAIN_RANGE = 12, DRAIN_HOLD = 14, DRAIN_HEAL = 0.5F;
    public static final int PULSE = 10;
    public static final float FIREBALL_SPLASH = 2.5F;

    public static final Spell FIREBALL = Spells.register(new Spell("fireball", Element.FIRE, Spell.Type.CAST, 10, 30, 5, BaseSpells::fireball));
    public static final Spell ICE_SHARD = Spells.register(new Spell("ice_shard", Element.ICE, Spell.Type.CAST, 6, 16, 3.5F, BaseSpells::iceShard));
    public static final Spell ARCANE_BEAM = Spells.register(new Spell("arcane_beam", Element.ARCANE, Spell.Type.CHANNEL, 12, 0, 1.5F, BaseSpells::arcaneBeam));
    public static final Spell LIFE_DRAIN = Spells.register(new Spell("life_drain", Element.DEATH, Spell.Type.CHANNEL, 10, 0, 1.25F, BaseSpells::lifeDrain));

    static {
        SpellBolt.KINDS.put("fireball", new SpellBolt.Kind(1.25F, 0.008F, 60, BaseSpells::fireTrail, BaseSpells::fireImpact));
        SpellBolt.KINDS.put("ice_shard", new SpellBolt.Kind(2.4F, 0, 30, BaseSpells::iceTrail, BaseSpells::iceImpact));
    }

    static void init() {}

    // ---- Fireball ----

    private static boolean fireball(Spell.Cast c) {
        SpellBolt.shoot(c);
        Spells.play(c.caster(), Spells.sound("fireball.cast"), 1, 0.95F + c.level().getRandom().nextFloat() * 0.1F);
        return false;
    }

    /** A rolling ball of fire: a white-hot heart, an orange body that frays into flames, sparks and a thread of smoke behind. */
    private static void fireTrail(SpellBolt bolt, Vec3 from, Vec3 to) {
        Level level = bolt.level();
        RandomSource r = level.getRandom();
        int steps = Math.max(1, (int) (from.distanceTo(to) / 0.18));
        for (int i = 0; i < steps; i++) {
            Vec3 p = from.lerp(to, (i + 1.0) / steps);
            if (!clear(bolt, p)) continue;
            level.addParticle(SpellParticles.glow(FIRE_CORE, 3.2F), p.x, p.y, p.z, 0, 0, 0);
            level.addParticle(SpellParticles.glow(FIRE, 4.6F), p.x, p.y, p.z, 0, 0, 0);
            if (i % 2 == 0) level.addParticle(SpellParticles.glow(FIRE_RIM, 3.4F), p.x + jitter(r, 0.08), p.y + jitter(r, 0.08), p.z + jitter(r, 0.08),
                    jitter(r, 0.01), 0.01, jitter(r, 0.01));
            if (r.nextInt(2) == 0) level.addParticle(ParticleTypes.FLAME, p.x + jitter(r, 0.12), p.y + jitter(r, 0.12), p.z + jitter(r, 0.12),
                    jitter(r, 0.015), 0.01, jitter(r, 0.015));
        }
        if (!clear(bolt, to)) return;
        if (r.nextInt(2) == 0) level.addParticle(SpellParticles.spark(FIRE_CORE), to.x, to.y, to.z, jitter(r, 0.08), 0.04, jitter(r, 0.08));
        if (bolt.tickCount % 2 == 0 && clear(bolt, from)) level.addParticle(ParticleTypes.SMOKE, from.x, from.y + 0.05, from.z, 0, 0.02, 0);
    }

    private static void fireImpact(SpellBolt bolt, ServerLevel level, @Nullable LivingEntity target, Vec3 at) {
        if (bolt.isInWater()) { // doused: a hiss of steam, nothing more
            level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 10, 0.2, 0.1, 0.2, 0.02);
            level.playSound(null, at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.4F);
            return;
        }
        if (target != null && bolt.hurt(level, target, bolt.damage)) target.igniteForSeconds(5);
        // the burst: no blocks broken or set alight, the caster spared
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(FIREBALL_SPLASH), e -> e != target && e.isAlive()
                && e != bolt.getOwner() && e.distanceToSqr(at) < FIREBALL_SPLASH * FIREBALL_SPLASH && canStrike(bolt.getOwner(), e))) {
            float falloff = 1 - (float) Math.sqrt(near.distanceToSqr(at)) / FIREBALL_SPLASH;
            if (bolt.hurt(level, near, bolt.damage * 0.5F * Math.max(0.3F, falloff))) {
                near.igniteForSeconds(3);
                Vec3 push = near.position().subtract(at).normalize().scale(0.35 * falloff);
                near.push(push.x, 0.15 * falloff, push.z);
            }
        }
        level.sendParticles(SpellParticles.glow(FIRE_CORE, 5), at.x, at.y, at.z, 3, 0.1, 0.1, 0.1, 0.0);
        level.sendParticles(SpellParticles.glow(FIRE, 4), at.x, at.y, at.z, 22, 0.25, 0.25, 0.25, 0.12);
        level.sendParticles(SpellParticles.glow(FIRE_RIM, 3), at.x, at.y, at.z, 16, 0.4, 0.3, 0.4, 0.08);
        level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 34, 0.2, 0.2, 0.2, 0.14);
        level.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 6, 0.2, 0.1, 0.2, 0);
        level.sendParticles(SpellParticles.spark(FIRE_CORE), at.x, at.y, at.z, 18, 0.15, 0.15, 0.15, 0.25);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.3, at.z, 8, 0.3, 0.2, 0.3, 0.02);
        level.playSound(null, at.x, at.y, at.z, Spells.sound("fireball.impact"), net.minecraft.sounds.SoundSource.PLAYERS, 1, 0.9F + level.getRandom().nextFloat() * 0.2F);
    }

    // ---- Ice Shard ----

    private static boolean iceShard(Spell.Cast c) {
        SpellBolt.shoot(c);
        Spells.play(c.caster(), Spells.sound("ice_shard.cast"), 0.9F, 0.95F + c.level().getRandom().nextFloat() * 0.15F);
        return false;
    }

    /** A thin streak of cold: a bright needle of ice with a pale glow, rime shards and snowflakes shed behind it. */
    private static void iceTrail(SpellBolt bolt, Vec3 from, Vec3 to) {
        Level level = bolt.level();
        RandomSource r = level.getRandom();
        int steps = Math.max(1, (int) (from.distanceTo(to) / 0.15));
        for (int i = 0; i < steps; i++) {
            double t = (i + 1.0) / steps;
            Vec3 p = from.lerp(to, t);
            if (!clear(bolt, p)) continue;
            level.addParticle(SpellParticles.glow(ICE_CORE, (float) (1.2 + 1.2 * t)), p.x, p.y, p.z, 0, 0, 0);
            if (i % 2 == 0) level.addParticle(SpellParticles.glow(ICE, 2.6F), p.x, p.y, p.z, 0, 0, 0);
            if (r.nextInt(4) == 0) level.addParticle(SpellParticles.shard(ICE, 0.8F), p.x + jitter(r, 0.06), p.y + jitter(r, 0.06), p.z + jitter(r, 0.06),
                    jitter(r, 0.02), 0, jitter(r, 0.02));
        }
        if (!clear(bolt, to)) return;
        level.addParticle(SpellParticles.shard(ICE_CORE, 1.6F), to.x, to.y, to.z, 0, 0, 0);
        if (r.nextInt(2) == 0 && clear(bolt, from)) level.addParticle(ParticleTypes.SNOWFLAKE, from.x, from.y, from.z, jitter(r, 0.02), -0.01, jitter(r, 0.02));
    }

    private static void iceImpact(SpellBolt bolt, ServerLevel level, @Nullable LivingEntity target, Vec3 at) {
        if (target != null && bolt.hurt(level, target, bolt.damage)) {
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), bolt.getOwner());
            target.setTicksFrozen(Math.max(target.getTicksFrozen(), 80)); // a breath of frost on them
            Vec3 c = target.getBoundingBox().getCenter();
            level.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y, c.z, 16, target.getBbWidth() * 0.4, target.getBbHeight() * 0.35, target.getBbWidth() * 0.4, 0.01);
        }
        level.sendParticles(SpellParticles.shard(ICE, 1.4F), at.x, at.y, at.z, 14, 0.1, 0.1, 0.1, 0.18);
        level.sendParticles(SpellParticles.shard(ICE_CORE, 0.9F), at.x, at.y, at.z, 10, 0.1, 0.1, 0.1, 0.12);
        level.sendParticles(SpellParticles.glow(ICE, 1.6F), at.x, at.y, at.z, 5, 0.1, 0.1, 0.1, 0.03);
        level.sendParticles(ParticleTypes.ITEM_SNOWBALL, at.x, at.y, at.z, 8, 0.1, 0.1, 0.1, 0.05);
        level.playSound(null, at.x, at.y, at.z, Spells.sound("ice_shard.impact"), net.minecraft.sounds.SoundSource.PLAYERS, 0.9F, 1.1F + level.getRandom().nextFloat() * 0.2F);
    }

    // ---- Arcane Beam ----

    private static boolean arcaneBeam(Spell.Cast c) {
        LivingEntity target = Spells.struck(Spells.ray(c.caster(), BEAM_RANGE));
        if (c.tick() % 20 == 10) Spells.play(c.caster(), Spells.sound("arcane_beam.loop"), 0.7F, 1);
        if (target == null) return false;
        if (c.tick() % PULSE == 0 && c.hurt(target, c.damage())) {
            Vec3 at = target.getBoundingBox().getCenter();
            c.level().sendParticles(SpellParticles.spark(ARCANE_CORE), at.x, at.y, at.z, 6, 0.2, 0.25, 0.2, 0.12);
        }
        return true;
    }

    // ---- Life Drain ----

    private static boolean lifeDrain(Spell.Cast c) {
        LivingEntity target = drainTarget(c);
        c.caster().setData(Spells.CHANNEL, target == null ? 1 : target.getId() + 2);
        if (c.tick() % 20 == 10) Spells.play(c.caster(), Spells.sound("life_drain.loop"), 0.7F, 1);
        if (target == null) return false;
        if (c.tick() % PULSE == 0) {
            float before = target.getHealth();
            if (c.hurt(target, c.damage())) {
                float taken = Math.max(0, before - Math.max(0, target.getHealth()));
                c.caster().heal(taken * DRAIN_HEAL);
                Vec3 at = target.getBoundingBox().getCenter();
                c.level().sendParticles(SpellParticles.glow(LIFE, 2), at.x, at.y, at.z, 5, 0.2, 0.25, 0.2, 0.02);
            }
        }
        return true;
    }

    /** The drained one: kept while alive, in sight and within reach, else whatever the caster now looks at. */
    private static @Nullable LivingEntity drainTarget(Spell.Cast c) {
        int id = c.caster().getData(Spells.CHANNEL) - 2;
        if (id >= 0 && c.level().getEntity(id) instanceof LivingEntity held && held.isAlive()
                && held.distanceToSqr(c.caster()) < DRAIN_HOLD * DRAIN_HOLD && c.caster().hasLineOfSight(held)) return held;
        return Spells.struck(Spells.ray(c.caster(), DRAIN_RANGE));
    }

    // ---- helpers ----

    /** Client: true when this entity is the local player seen in first person (set by MechanicalClient). */
    public static java.util.function.Predicate<Entity> firstPerson = e -> false;

    /** False for the first stretch of flight right before the caster's own eyes in first person, where particles would fill the view. */
    private static boolean clear(SpellBolt bolt, Vec3 at) {
        return !(bolt.getOwner() instanceof net.minecraft.world.entity.player.Player caster) || !firstPerson.test(caster)
                || caster.getEyePosition().distanceToSqr(at) > 1.8 * 1.8;
    }

    private static boolean canStrike(@Nullable Entity caster, LivingEntity e) {
        return !(e instanceof net.minecraft.world.entity.player.Player other && caster instanceof net.minecraft.world.entity.player.Player p && !p.canHarmPlayer(other));
    }

    static double jitter(RandomSource r, double spread) {
        return (r.nextDouble() - 0.5) * 2 * spread;
    }

    private BaseSpells() {}
}
