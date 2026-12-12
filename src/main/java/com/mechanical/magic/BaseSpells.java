package com.mechanical.magic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import static com.mechanical.Mechanical.MODID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The staffs' base spells (docs/staff-crafting-plan.md, "Spell-typer"; numbers there). Fire: Fireball, Ice: Ice Shard,
 * Arcane: Arcane Beam, Death: Life Drain, Earth: Stone Spike, Wind: Gust, Lightning: Chain Spark, Nature: Thorn Lash,
 * Shadow: Shade Bolt, Water: Water Jet, Light: Sunbeam, Blood: Blood Lance, Soul: Soul Wisp, Mind: Daze; the high-end ones Rift:
 * Unmaking Beam, Celestial: Starfall, Moon: Moonbeam, Dawn: Dawnlight, Ember: Ember Stream. The channels' beams, tethers and
 * columns and the instant spells' shapes ({@link SpellFx}) are drawn by client.SpellVisuals. None of them breaks a block or
 * lights a fire; Water Jet only puts fires out.
 */
public final class BaseSpells {
    // fire: white-hot core, orange, red rim; ice: white, pale blue, deep blue; arcane: lilac, violet, indigo; death: sick green, ash, crimson life
    public static final int FIRE_CORE = 0xFFE89A, FIRE = 0xFF8A26, FIRE_RIM = 0xE0401C;
    public static final int ICE_CORE = 0xF2FCFF, ICE = 0xA8E2FA, ICE_DEEP = 0x4F9AD8;
    public static final int ARCANE_CORE = 0xF4E6FF, ARCANE = 0xB070FF, ARCANE_DEEP = 0x6A2ED0;
    public static final int DEATH_CORE = 0xC8F08A, DEATH = 0x7E9C5E, DEATH_DARK = 0x26301E, LIFE = 0xE0283C;
    // wind: white, pale sea-green, grey-green; lightning: white-hot, yellow, blue haze; nature: young leaf, leaf, dark vine, thorn;
    // shadow: violet glint, violet, near-black
    public static final int WIND_CORE = 0xF6FFFB, WIND = 0xCFEDE0, WIND_DEEP = 0x93C4B2;
    public static final int SPARK_CORE = 0xFFFDEA, SPARK = 0xF4EC8A, SPARK_HAZE = 0x8EB6FF;
    public static final int NATURE_CORE = 0xD4F08C, NATURE = 0x5CB848, NATURE_DARK = 0x2C5A22, THORN = 0xD8D49A;
    public static final int SHADOW_CORE = 0xC9A2F2, SHADOW = 0x5A2E78, SHADOW_DARK = 0x160C20;
    // water: foam, clear blue, deep blue; light: white-gold, gold, amber; blood: pale wound-pink, blood, clot;
    // soul: white-cyan, soul cyan, deep teal; mind: pale pink, orchid, plum, and the dazed stars
    public static final int WATER_CORE = 0xEAF8FF, WATER = 0x58AEF2, WATER_DEEP = 0x2460C8;
    public static final int LIGHT_CORE = 0xFFFCE8, LIGHT = 0xFFD860, LIGHT_DEEP = 0xF29C2A;
    public static final int BLOOD_CORE = 0xFF9A8E, BLOOD = 0xC41C30, BLOOD_DARK = 0x4A0610;
    public static final int SOUL_CORE = 0xEFFFFD, SOUL = 0x7AE0D8, SOUL_DEEP = 0x248C9C;
    public static final int MIND_CORE = 0xFFE8FF, MIND = 0xE08AE8, MIND_DEEP = 0x8A3EB8, STAR = 0xFFF0A0;
    // rift: hot crimson, crimson, near-black; celestial: white, white-gold, star blue; moon: silver-white, silver-blue, night blue;
    // dawn: warm white, apricot, rose; ember: white-yellow, ember orange, deep red
    public static final int RIFT_CORE = 0xFF5C8A, RIFT = 0xB0183C, RIFT_DARK = 0x16030C;
    public static final int STARLIGHT_CORE = 0xFFFDF4, STARLIGHT = 0xFFE49A, STARLIGHT_BLUE = 0xB8CCFF;
    public static final int MOON_CORE = 0xF4F8FF, MOON = 0xBCD0F4, MOON_DEEP = 0x6A80C0;
    public static final int DAWN_CORE = 0xFFF4DC, DAWN = 0xFFB070, DAWN_ROSE = 0xFF8EA0;
    public static final int EMBER_CORE = 0xFFF0B0, EMBER = 0xFF7A1E, EMBER_DEEP = 0xC8280A;

    public static final float BEAM_RANGE = 16, DRAIN_RANGE = 12, DRAIN_HOLD = 14, DRAIN_HEAL = 0.5F;
    public static final int PULSE = 10;
    public static final float FIREBALL_SPLASH = 2.5F;
    public static final float SPIKE_RANGE = 14, SPIKE_RADIUS = 1.3F, SPIKE_LIFT = 0.62F;
    public static final float GUST_RANGE = 6, GUST_CONE = 0.64F, GUST_PUSH = 1.1F;
    public static final int GUST_SLOW_FALL = 40;
    public static final float CHAIN_RANGE = 16, CHAIN_JUMP = 6, CHAIN_FALLOFF = 0.7F;
    public static final int CHAIN_JUMPS = 3;
    public static final float LASH_RANGE = 10;
    public static final int LASH_POISON = 80, SHADE_BLIND = 40;
    public static final float JET_RANGE = 8, JET_PUSH = 0.07F, SUN_RANGE = 14, SUN_BANE = 2, DAZE_RANGE = 16;
    public static final int SUN_GLOW = 30, LANCE_WITHER = 40, DAZE_TICKS = 60;
    /** Unmaking Beam gnaws this much of the caster's health each pulse (0.5 a second), never below {@link Spells#BLOOD_HEALTH_LEFT}. */
    public static final float UNMAKE_RANGE = 16, UNMAKE_GNAW = 0.25F;
    public static final float STARFALL_RANGE = 24, STARFALL_RADIUS = 3, STARFALL_HEIGHT = 24, STARFALL_SLANT = 5, STARFALL_PUSH = 0.9F;
    /** Moonbeam's damage by day, at night, on a full-moon night. */
    public static final float MOON_RANGE = 14, MOON_DAY = 0.6F, MOON_NIGHT = 1.5F, MOON_FULL = 2;
    /** Dawnlight's reach, the health it gives each pulse, and how much stronger it is at dawn and dusk. */
    public static final float DAWN_RADIUS = 4, DAWN_HEAL = 0.5F, DAWN_TWILIGHT = 1.5F;
    public static final float EMBER_RANGE = 6, EMBER_CONE = 0.8F;
    public static final int EMBER_BURN = 4;
    /** Sunbeam does {@link #SUN_BANE} x damage to these: the undead and the creatures of the dark. */
    public static final TagKey<EntityType<?>> FEARS_LIGHT = TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(MODID, "fears_light"));

    public static final Spell FIREBALL = Spells.register(new Spell("fireball", Element.FIRE, Spell.Type.CAST, 10, 30, 5, BaseSpells::fireball));
    public static final Spell ICE_SHARD = Spells.register(new Spell("ice_shard", Element.ICE, Spell.Type.CAST, 6, 16, 3.5F, BaseSpells::iceShard));
    public static final Spell ARCANE_BEAM = Spells.register(new Spell("arcane_beam", Element.ARCANE, Spell.Type.CHANNEL, 12, 0, 1.5F, BaseSpells::arcaneBeam));
    public static final Spell LIFE_DRAIN = Spells.register(new Spell("life_drain", Element.DEATH, Spell.Type.CHANNEL, 10, 0, 1.25F, BaseSpells::lifeDrain));
    public static final Spell STONE_SPIKE = Spells.register(new Spell("stone_spike", Element.EARTH, Spell.Type.CAST, 9, 28, 4.5F, BaseSpells::stoneSpike));
    public static final Spell GUST = Spells.register(new Spell("gust", Element.WIND, Spell.Type.CAST, 7, 30, 1.5F, BaseSpells::gust));
    public static final Spell CHAIN_SPARK = Spells.register(new Spell("chain_spark", Element.LIGHTNING, Spell.Type.CAST, 10, 32, 4, BaseSpells::chainSpark));
    public static final Spell THORN_LASH = Spells.register(new Spell("thorn_lash", Element.NATURE, Spell.Type.CAST, 7, 20, 3.5F, BaseSpells::thornLash));
    public static final Spell SHADE_BOLT = Spells.register(new Spell("shade_bolt", Element.SHADOW, Spell.Type.CAST, 8, 24, 4, BaseSpells::shadeBolt));
    public static final Spell WATER_JET = Spells.register(new Spell("water_jet", Element.WATER, Spell.Type.CHANNEL, 8, 0, 0.75F, BaseSpells::waterJet));
    public static final Spell SUNBEAM = Spells.register(new Spell("sunbeam", Element.LIGHT, Spell.Type.CHANNEL, 10, 0, 1.25F, BaseSpells::sunbeam));
    /** Costs 3 health, not mana (Spells.costsHealth). */
    public static final Spell BLOOD_LANCE = Spells.register(new Spell("blood_lance", Element.BLOOD, Spell.Type.CAST, 3, 30, 7, BaseSpells::bloodLance));
    public static final Spell SOUL_WISP = Spells.register(new Spell("soul_wisp", Element.SOUL, Spell.Type.CAST, 9, 36, 5, BaseSpells::soulWisp));
    public static final Spell DAZE = Spells.register(new Spell("daze", Element.MIND, Spell.Type.CAST, 8, 40, 1, BaseSpells::daze));
    // the high-end elements (MAGIC 50, magic gems): stronger and dearer
    public static final Spell UNMAKING_BEAM = Spells.register(new Spell("unmaking_beam", Element.RIFT, Spell.Type.CHANNEL, 18, 0, 3, BaseSpells::unmakingBeam));
    public static final Spell STARFALL = Spells.register(new Spell("starfall", Element.CELESTIAL, Spell.Type.CAST, 20, 100, 9, BaseSpells::starfall));
    public static final Spell MOONBEAM = Spells.register(new Spell("moonbeam", Element.MOON, Spell.Type.CHANNEL, 10, 0, 1.5F, BaseSpells::moonbeam));
    public static final Spell DAWNLIGHT = Spells.register(new Spell("dawnlight", Element.DAWN, Spell.Type.CHANNEL, 12, 0, 2, BaseSpells::dawnlight));
    public static final Spell EMBER_STREAM = Spells.register(new Spell("ember_stream", Element.EMBER, Spell.Type.CHANNEL, 12, 0, 2, BaseSpells::emberStream));

    static {
        SpellBolt.KINDS.put("fireball", new SpellBolt.Kind(1.25F, 0.008F, 60, BaseSpells::fireTrail, BaseSpells::fireImpact));
        SpellBolt.KINDS.put("ice_shard", new SpellBolt.Kind(2.4F, 0, 30, BaseSpells::iceTrail, BaseSpells::iceImpact));
        SpellBolt.KINDS.put("shade_bolt", new SpellBolt.Kind(1.6F, 0, 40, BaseSpells::shadeTrail, BaseSpells::shadeImpact));
        SpellBolt.KINDS.put("blood_lance", new SpellBolt.Kind(2.2F, 0, 16, BaseSpells::lanceTrail, BaseSpells::lanceImpact));
        SpellBolt.KINDS.put("soul_wisp", new SpellBolt.Kind(0.55F, 0, 80, BaseSpells::wispTrail, BaseSpells::wispImpact, 0.16F));
        SpellBolt.KINDS.put("starfall", new SpellBolt.Kind(2.0F, 0, 40, BaseSpells::starTrail, BaseSpells::starImpact));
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

    // ---- Stone Spike ----

    /** Stone spikes burst from the ground under what the caster looks at (or the ground there): damage and a toss upward. */
    private static boolean stoneSpike(Spell.Cast c) {
        ServerLevel level = c.level();
        HitResult hit = Spells.ray(c.caster(), SPIKE_RANGE);
        LivingEntity target = Spells.struck(hit);
        BlockPos start = hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK
                ? (b.getDirection() == Direction.UP ? b.getBlockPos().above() : b.getBlockPos().relative(b.getDirection()))
                : BlockPos.containing(hit.getLocation().add(0, 0.5, 0));
        Vec3 at = target != null ? target.position() : hit.getLocation();
        BlockPos ground = null;
        for (int i = 0; i < 6 && ground == null; i++) {
            BlockPos below = start.below(i + 1);
            if (solid(level, below) && !solid(level, below.above())) ground = below;
        }
        Spells.play(c.caster(), Spells.sound("stone_spike.cast"), 0.9F, 0.9F + level.getRandom().nextFloat() * 0.15F);
        if (ground == null) { // nothing to rise from: a puff of dust where it would have been
            level.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 6, 0.2, 0.1, 0.2, 0.02);
            return false;
        }
        Vec3 spot = new Vec3(at.x, ground.getY() + 1, at.z);
        boolean struck = false;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(spot, spot).inflate(SPIKE_RADIUS, 0, SPIKE_RADIUS).expandTowards(0, 2.5, 0)
                .expandTowards(0, -0.5, 0), e -> e != c.caster() && e.isAlive() && canStrike(c.caster(), e)
                && (e == target || Math.hypot(e.getX() - spot.x, e.getZ() - spot.z) < SPIKE_RADIUS))) {
            if (!c.hurt(e, c.damage())) continue;
            struck = true;
            double lift = SPIKE_LIFT * (1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            Vec3 m = e.getDeltaMovement();
            e.setDeltaMovement(m.x * 0.3, Math.max(m.y, lift), m.z * 0.3);
            e.needsSync = true;
        }
        SpellFx.send(level, "stone_spike", spot);
        level.playSound(null, spot.x, spot.y, spot.z, Spells.sound("stone_spike.impact"), SoundSource.PLAYERS, 1, 0.85F + level.getRandom().nextFloat() * 0.2F);
        return struck;
    }

    private static boolean solid(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP);
    }

    // ---- Gust ----

    /** A cone of wind before the caster: a little damage and a hard shove away; the caster drifts down slowly for a moment. */
    private static boolean gust(Spell.Cast c) {
        ServerPlayer caster = c.caster();
        Vec3 eye = caster.getEyePosition(), look = caster.getViewVector(1);
        Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
        boolean struck = false;
        for (LivingEntity e : c.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye).inflate(GUST_RANGE + 1), e -> e != caster && e.isAlive()
                && canStrike(caster, e) && !e.isPassengerOfSameVehicle(caster))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            if (d > GUST_RANGE + e.getBbWidth() / 2 || (d > 0.5 && to.normalize().dot(look) < GUST_CONE) || !caster.hasLineOfSight(e)) continue;
            c.hurt(e, c.damage()); // the shove comes even when a fresh hit is refused
            double push = GUST_PUSH * (1 - 0.5 * Math.min(1, d / GUST_RANGE)) * (1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            Vec3 away = new Vec3(to.x, 0, to.z).lengthSqr() < 1.0E-4 ? flat : new Vec3(to.x, 0, to.z).normalize().add(flat).normalize();
            e.setDeltaMovement(away.x * push, 0.2 + 0.25 * push, away.z * push);
            e.needsSync = true;
            struck = true;
        }
        caster.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, GUST_SLOW_FALL, 0, false, false, true));
        caster.resetFallDistance();
        SpellFx.send(c.level(), "gust", c.tip(), look);
        Spells.play(caster, Spells.sound("gust.cast"), 1, 0.95F + c.level().getRandom().nextFloat() * 0.15F);
        return struck;
    }

    // ---- Chain Spark ----

    /** A spark to what the caster looks at, jumping on to up to three more close by, weaker with each jump. */
    private static boolean chainSpark(Spell.Cast c) {
        ServerLevel level = c.level();
        HitResult hit = Spells.ray(c.caster(), CHAIN_RANGE);
        LivingEntity target = Spells.struck(hit);
        List<Vec3> path = new ArrayList<>(List.of(c.tip()));
        Spells.play(c.caster(), Spells.sound("chain_spark.cast"), 0.9F, 0.9F + level.getRandom().nextFloat() * 0.2F);
        if (target == null) { // into a wall or the air: it grounds out where it ends
            Vec3 end = hit.getLocation();
            path.add(end);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z, 8, 0.1, 0.1, 0.1, 0.2);
            SpellFx.send(level, "chain_spark", path.toArray(Vec3[]::new));
            return false;
        }
        Set<LivingEntity> struck = new HashSet<>();
        float damage = c.damage();
        for (int jump = 0; target != null && jump <= CHAIN_JUMPS; jump++) {
            c.hurt(target, damage);
            struck.add(target);
            Vec3 at = target.getBoundingBox().getCenter();
            path.add(at);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 10, target.getBbWidth() * 0.4, target.getBbHeight() * 0.3, target.getBbWidth() * 0.4, 0.15);
            level.sendParticles(SpellParticles.spark(SPARK_CORE), at.x, at.y, at.z, 6, 0.2, 0.25, 0.2, 0.12);
            level.playSound(null, at.x, at.y, at.z, Spells.sound("chain_spark.impact"), SoundSource.PLAYERS, 0.8F, 1.1F + jump * 0.12F);
            damage *= CHAIN_FALLOFF;
            target = nextLink(c, target, struck);
        }
        SpellFx.send(level, "chain_spark", path.toArray(Vec3[]::new));
        return true;
    }

    /** The nearest living thing within a jump of {@code from} it can see, not yet struck, not the caster or the caster's pet. */
    private static @Nullable LivingEntity nextLink(Spell.Cast c, LivingEntity from, Set<LivingEntity> struck) {
        LivingEntity best = null;
        double bestD = CHAIN_JUMP * CHAIN_JUMP;
        for (LivingEntity e : c.level().getEntitiesOfClass(LivingEntity.class, from.getBoundingBox().inflate(CHAIN_JUMP))) {
            double d = e.distanceToSqr(from);
            if (d >= bestD || struck.contains(e) || e == c.caster() || !e.isAlive() || e.isSpectator() || !canStrike(c.caster(), e)
                    || e instanceof OwnableEntity pet && pet.getOwner() == c.caster() || !from.hasLineOfSight(e)) continue;
            best = e;
            bestD = d;
        }
        return best;
    }

    // ---- Thorn Lash ----

    /** A whip of thorns to what the caster looks at: damage and Poison I. */
    private static boolean thornLash(Spell.Cast c) {
        ServerLevel level = c.level();
        HitResult hit = Spells.ray(c.caster(), LASH_RANGE);
        LivingEntity target = Spells.struck(hit);
        Vec3 end = target != null ? target.getBoundingBox().getCenter() : hit.getLocation();
        SpellFx.send(level, "thorn_lash", c.tip(), end);
        Spells.play(c.caster(), Spells.sound("thorn_lash.cast"), 0.9F, 0.95F + level.getRandom().nextFloat() * 0.15F);
        if (target == null || !c.hurt(target, c.damage())) return false;
        target.addEffect(new MobEffectInstance(MobEffects.POISON, LASH_POISON, 0), c.caster());
        level.sendParticles(ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFF000000 | NATURE), end.x, end.y, end.z, 8,
                target.getBbWidth() * 0.4, target.getBbHeight() * 0.3, target.getBbWidth() * 0.4, 0.05);
        level.sendParticles(SpellParticles.shard(THORN, 0.8F), end.x, end.y, end.z, 6, 0.1, 0.15, 0.1, 0.12);
        level.playSound(null, end.x, end.y, end.z, Spells.sound("thorn_lash.impact"), SoundSource.PLAYERS, 0.9F, 0.9F + level.getRandom().nextFloat() * 0.2F);
        return true;
    }

    // ---- Shade Bolt ----

    private static boolean shadeBolt(Spell.Cast c) {
        SpellBolt.shoot(c);
        Spells.play(c.caster(), Spells.sound("shade_bolt.cast"), 0.9F, 0.9F + c.level().getRandom().nextFloat() * 0.15F);
        return false;
    }

    /** A clot of darkness: a near-black body, a violet rim and a faint violet glint at its heart, shedding smoke and dark wisps. */
    private static void shadeTrail(SpellBolt bolt, Vec3 from, Vec3 to) {
        Level level = bolt.level();
        RandomSource r = level.getRandom();
        int steps = Math.max(1, (int) (from.distanceTo(to) / 0.16));
        for (int i = 0; i < steps; i++) {
            Vec3 p = from.lerp(to, (i + 1.0) / steps);
            if (!clear(bolt, p)) continue;
            level.addParticle(SpellParticles.glow(SHADOW_DARK, 3.6F), p.x, p.y, p.z, 0, 0, 0);
            if (i % 2 == 0) level.addParticle(SpellParticles.glow(SHADOW, 2.2F), p.x + jitter(r, 0.06), p.y + jitter(r, 0.06), p.z + jitter(r, 0.06), 0, 0, 0);
            if (r.nextInt(3) == 0) level.addParticle(SpellParticles.glow(SHADOW_DARK, 2.6F), p.x + jitter(r, 0.12), p.y + jitter(r, 0.12), p.z + jitter(r, 0.12),
                    jitter(r, 0.012), 0.012, jitter(r, 0.012));
        }
        if (!clear(bolt, to)) return;
        level.addParticle(SpellParticles.glow(SHADOW_CORE, 1.3F), to.x, to.y, to.z, 0, 0, 0);
        if (r.nextInt(2) == 0) level.addParticle(ParticleTypes.SMOKE, from.x + jitter(r, 0.1), from.y + jitter(r, 0.1), from.z + jitter(r, 0.1), 0, 0.01, 0);
        if (r.nextInt(3) == 0) level.addParticle(ParticleTypes.REVERSE_PORTAL, from.x, from.y, from.z, jitter(r, 0.03), jitter(r, 0.03), jitter(r, 0.03));
    }

    private static void shadeImpact(SpellBolt bolt, ServerLevel level, @Nullable LivingEntity target, Vec3 at) {
        if (target != null && bolt.hurt(level, target, bolt.damage)) {
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, SHADE_BLIND, 0), bolt.getOwner());
            Vec3 c = target.getEyePosition();
            level.sendParticles(SpellParticles.glow(SHADOW_DARK, 3), c.x, c.y, c.z, 8, 0.2, 0.1, 0.2, 0.01);
        }
        level.sendParticles(SpellParticles.glow(SHADOW_DARK, 4), at.x, at.y, at.z, 18, 0.2, 0.2, 0.2, 0.07);
        level.sendParticles(SpellParticles.glow(SHADOW, 3), at.x, at.y, at.z, 14, 0.25, 0.25, 0.25, 0.1);
        level.sendParticles(SpellParticles.spark(SHADOW_CORE), at.x, at.y, at.z, 8, 0.15, 0.15, 0.15, 0.15);
        level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y, at.z, 5, 0.15, 0.15, 0.15, 0.04);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, 12, 0.2, 0.2, 0.2, 0.08);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.2, at.z, 5, 0.25, 0.15, 0.25, 0.01);
        level.playSound(null, at.x, at.y, at.z, Spells.sound("shade_bolt.impact"), SoundSource.PLAYERS, 0.9F, 0.85F + level.getRandom().nextFloat() * 0.2F);
    }

    // ---- Water Jet ----

    /** A stream of water: shoves what it strikes steadily away, a little damage, douses the burning and puts out fire it hits. */
    private static boolean waterJet(Spell.Cast c) {
        ServerLevel level = c.level();
        HitResult hit = Spells.ray(c.caster(), JET_RANGE);
        if (c.tick() % 20 == 10) Spells.play(c.caster(), Spells.sound("water_jet.loop"), 0.7F, 0.95F + level.getRandom().nextFloat() * 0.1F);
        if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK)
            for (BlockPos pos : List.of(b.getBlockPos(), b.getBlockPos().relative(b.getDirection())))
                if (level.getBlockState(pos).is(BlockTags.FIRE)) {
                    level.removeBlock(pos, false);
                    level.levelEvent(null, 1009, pos, 0); // the hiss and smoke of a fire put out
                }
        if (c.caster().isOnFire() && c.tick() % PULSE == 0) { // the stream splashes back over its caster too
            c.caster().clearFire();
            level.sendParticles(ParticleTypes.CLOUD, c.caster().getX(), c.caster().getY() + 1, c.caster().getZ(), 6, 0.3, 0.5, 0.3, 0.02);
            level.playSound(null, c.caster().blockPosition(), net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6F, 1.4F);
        }
        LivingEntity target = Spells.struck(hit);
        if (target == null) return false;
        Vec3 look = c.caster().getViewVector(1);
        Vec3 flat = new Vec3(look.x, 0, look.z);
        Vec3 away = flat.lengthSqr() < 1.0E-4 ? look : flat.normalize();
        double push = JET_PUSH * (1 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        target.push(away.x * push, Math.max(0, look.y) * push * 0.5, away.z * push);
        target.needsSync = true;
        if (target.isOnFire()) {
            target.clearFire();
            Vec3 at = target.getBoundingBox().getCenter();
            level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 8, target.getBbWidth() * 0.4, target.getBbHeight() * 0.3, target.getBbWidth() * 0.4, 0.02);
            level.playSound(null, at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.7F, 1.4F);
        }
        if (c.tick() % PULSE == 0) c.hurt(target, c.damage());
        return true;
    }

    // ---- Sunbeam ----

    /** A beam of sunlight: burns what it strikes, twice as hard if it is undead or of the dark, and lights it up a moment. */
    private static boolean sunbeam(Spell.Cast c) {
        LivingEntity target = Spells.struck(Spells.ray(c.caster(), SUN_RANGE));
        if (c.tick() % 20 == 10) Spells.play(c.caster(), Spells.sound("sunbeam.loop"), 0.7F, 1);
        if (target == null) return false;
        if (c.tick() % PULSE == 0) {
            boolean bane = target.getType().builtInRegistryHolder().is(FEARS_LIGHT);
            if (c.hurt(target, c.damage() * (bane ? SUN_BANE : 1))) {
                Vec3 at = target.getBoundingBox().getCenter();
                c.level().sendParticles(SpellParticles.spark(LIGHT_CORE), at.x, at.y, at.z, 5, 0.2, 0.25, 0.2, 0.1);
                if (bane) c.level().sendParticles(ParticleTypes.SMOKE, at.x, at.y + 0.3, at.z, 6, 0.2, 0.3, 0.2, 0.02); // it smoulders
            }
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, SUN_GLOW, 0, false, false), c.caster());
        }
        return true;
    }

    // ---- Blood Lance ----

    private static boolean bloodLance(Spell.Cast c) {
        SpellBolt.shoot(c);
        Vec3 at = c.tip();
        com.mechanical.Blood.spray(c.level(), at.x, at.y - 0.2, at.z, 4); // the price, paid in drops
        Spells.play(c.caster(), Spells.sound("blood_lance.cast"), 0.9F, 0.9F + c.level().getRandom().nextFloat() * 0.15F);
        return false;
    }

    /** A lance of blood: a hard bright point, a dark red shaft behind it, drops shed and falling. */
    private static void lanceTrail(SpellBolt bolt, Vec3 from, Vec3 to) {
        Level level = bolt.level();
        RandomSource r = level.getRandom();
        int steps = Math.max(1, (int) (from.distanceTo(to) / 0.12));
        for (int i = 0; i < steps; i++) {
            double t = (i + 1.0) / steps;
            Vec3 p = from.lerp(to, t);
            if (!clear(bolt, p)) continue;
            level.addParticle(SpellParticles.glow(BLOOD_DARK, (float) (1.4 + 1.4 * t)), p.x, p.y, p.z, 0, 0, 0);
            level.addParticle(SpellParticles.glow(BLOOD, (float) (0.8 + 1.2 * t)), p.x, p.y, p.z, 0, 0, 0);
            if (r.nextInt(5) == 0) level.addParticle(SpellParticles.shard(BLOOD, 0.6F), p.x + jitter(r, 0.05), p.y + jitter(r, 0.05), p.z + jitter(r, 0.05),
                    jitter(r, 0.02), -0.02, jitter(r, 0.02));
        }
        if (!clear(bolt, to)) return;
        level.addParticle(SpellParticles.glow(BLOOD_CORE, 1.5F), to.x, to.y, to.z, 0, 0, 0);
        level.addParticle(SpellParticles.shard(BLOOD_CORE, 1.4F), to.x, to.y, to.z, 0, 0, 0);
    }

    private static void lanceImpact(SpellBolt bolt, ServerLevel level, @Nullable LivingEntity target, Vec3 at) {
        if (target != null && bolt.hurt(level, target, bolt.damage)) {
            target.addEffect(new MobEffectInstance(MobEffects.WITHER, LANCE_WITHER, 0), bolt.getOwner());
            Vec3 c = target.getBoundingBox().getCenter();
            if (com.mechanical.Blood.bleeds(target)) com.mechanical.Blood.spray(level, c.x, c.y, c.z, 10);
        }
        level.sendParticles(SpellParticles.glow(BLOOD_DARK, 3.5F), at.x, at.y, at.z, 12, 0.15, 0.15, 0.15, 0.06);
        level.sendParticles(SpellParticles.glow(BLOOD, 2.5F), at.x, at.y, at.z, 10, 0.15, 0.15, 0.15, 0.1);
        level.sendParticles(SpellParticles.shard(BLOOD, 1.1F), at.x, at.y, at.z, 14, 0.1, 0.1, 0.1, 0.2);
        level.sendParticles(SpellParticles.spark(BLOOD_CORE), at.x, at.y, at.z, 6, 0.1, 0.1, 0.1, 0.15);
        level.playSound(null, at.x, at.y, at.z, Spells.sound("blood_lance.impact"), SoundSource.PLAYERS, 0.9F, 0.9F + level.getRandom().nextFloat() * 0.2F);
    }

    // ---- Soul Wisp ----

    /** A slow soul flame that seeks out what the caster looks at, or the nearest enemy; its harm goes through armour. */
    private static boolean soulWisp(Spell.Cast c) {
        SpellBolt.shoot(c).seek = Spells.struck(Spells.ray(c.caster(), SpellBolt.SEEK_RANGE));
        Spells.play(c.caster(), Spells.sound("soul_wisp.cast"), 0.9F, 0.9F + c.level().getRandom().nextFloat() * 0.2F);
        return false;
    }

    /** A wisp of soul fire: a white-cyan heart in a flickering cyan flame, a tail of pale flames curling up and fading. */
    private static void wispTrail(SpellBolt bolt, Vec3 from, Vec3 to) {
        Level level = bolt.level();
        RandomSource r = level.getRandom();
        if (!clear(bolt, to)) return;
        float flicker = 0.85F + r.nextFloat() * 0.3F;
        level.addParticle(SpellParticles.glow(SOUL_DEEP, 5.2F * flicker), to.x, to.y, to.z, 0, 0, 0);
        level.addParticle(SpellParticles.glow(SOUL, 3.6F * flicker), to.x, to.y + 0.03, to.z, 0, 0, 0);
        level.addParticle(SpellParticles.glow(SOUL_CORE, 1.9F), to.x, to.y + 0.02, to.z, 0, 0, 0);
        Vec3 mid = from.lerp(to, 0.5);
        level.addParticle(SpellParticles.glow(SOUL, 2.6F), mid.x, mid.y, mid.z, 0, 0, 0);
        // flames licking up off it, left behind as it goes
        for (int i = 0; i < 2; i++)
            level.addParticle(SpellParticles.glow(i == 0 ? SOUL : SOUL_DEEP, 1.6F + r.nextFloat()), to.x + jitter(r, 0.1), to.y + jitter(r, 0.08), to.z + jitter(r, 0.1),
                    jitter(r, 0.008), 0.025 + r.nextFloat() * 0.02, jitter(r, 0.008));
        if (r.nextInt(2) == 0) level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, from.x + jitter(r, 0.08), from.y + jitter(r, 0.08), from.z + jitter(r, 0.08), 0, 0.012, 0);
    }

    private static void wispImpact(SpellBolt bolt, ServerLevel level, @Nullable LivingEntity target, Vec3 at) {
        if (target != null && bolt.hurt(level, target, bolt.damage, Spells.SOUL_DAMAGE)) {
            Vec3 c = target.getBoundingBox().getCenter();
            level.sendParticles(ParticleTypes.SOUL, c.x, c.y, c.z, 6, target.getBbWidth() * 0.3, target.getBbHeight() * 0.3, target.getBbWidth() * 0.3, 0.03);
        }
        level.sendParticles(SpellParticles.glow(SOUL, 3.5F), at.x, at.y, at.z, 14, 0.2, 0.2, 0.2, 0.08);
        level.sendParticles(SpellParticles.glow(SOUL_CORE, 2), at.x, at.y, at.z, 6, 0.1, 0.1, 0.1, 0.05);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y, at.z, 16, 0.15, 0.15, 0.15, 0.06);
        level.sendParticles(SpellParticles.spark(SOUL_CORE), at.x, at.y, at.z, 8, 0.15, 0.15, 0.15, 0.12);
        level.playSound(null, at.x, at.y, at.z, Spells.sound("soul_wisp.impact"), SoundSource.PLAYERS, 0.9F, 0.9F + level.getRandom().nextFloat() * 0.2F);
    }

    // ---- Daze ----

    /** A wave of confusion at what the caster looks at: Nausea and Slowness III, a tiny hurt, and a mob forgets its target and wanders. */
    private static boolean daze(Spell.Cast c) {
        ServerLevel level = c.level();
        HitResult hit = Spells.ray(c.caster(), DAZE_RANGE);
        LivingEntity target = Spells.struck(hit);
        Spells.play(c.caster(), Spells.sound("daze.cast"), 0.9F, 0.95F + level.getRandom().nextFloat() * 0.15F);
        if (target == null) {
            SpellFx.send(level, "daze", c.tip(), hit.getLocation());
            return false;
        }
        SpellFx.send(level, "daze", c.tip(), target.getEyePosition(), new Vec3(target.getId(), DAZE_TICKS, 0));
        c.hurt(target, c.damage()); // the daze takes hold even when a fresh hit is refused
        confuse(target, c.caster(), DAZE_TICKS);
        Vec3 at = target.getEyePosition();
        level.playSound(null, at.x, at.y, at.z, Spells.sound("daze.impact"), SoundSource.PLAYERS, 0.8F, 1.1F + level.getRandom().nextFloat() * 0.2F);
        return true;
    }

    /** Nausea and Slowness III; a mob forgets its target and wanders off (Nausea keeps it from taking a new one: Spells.onTarget). */
    static void confuse(LivingEntity target, @Nullable Entity by, int ticks) {
        target.addEffect(new MobEffectInstance(MobEffects.NAUSEA, ticks, 0), by);
        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 2), by);
        if (!(target instanceof Mob mob)) return;
        forget(mob);
        RandomSource r = mob.getRandom();
        mob.getNavigation().moveTo(mob.getX() + jitter(r, 4), mob.getY(), mob.getZ() + jitter(r, 4), 0.8);
    }

    /** The mob loses the one it was after. */
    static void forget(Mob mob) {
        mob.setTarget(null);
        mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
    }

    // ---- Unmaking Beam ----

    /**
     * The World Eater's own magic: a beam that unmakes what it strikes (heavy harm, no block touched) and gnaws at the caster,
     * {@link #UNMAKE_GNAW} health a pulse; when that would leave less than {@link Spells#BLOOD_HEALTH_LEFT} the beam breaks off.
     */
    private static boolean unmakingBeam(Spell.Cast c) {
        ServerPlayer caster = c.caster();
        if (c.tick() % PULSE == PULSE / 2) {
            if (caster.getHealth() < UNMAKE_GNAW + Spells.BLOOD_HEALTH_LEFT) {
                Spells.stop(caster, Spells.INTERRUPT_COOLDOWN);
                Spells.fizzle(caster, ItemStack.EMPTY);
                return false;
            }
            caster.setHealth(caster.getHealth() - UNMAKE_GNAW); // paid like Blood Lance: no hurt, nothing to block it
        }
        if (c.tick() % 20 == 10) Spells.play(caster, Spells.sound("unmaking_beam.loop"), 0.7F, 0.9F + c.level().getRandom().nextFloat() * 0.1F);
        LivingEntity target = Spells.struck(Spells.ray(caster, UNMAKE_RANGE));
        if (target == null) return false;
        if (c.tick() % PULSE == 0 && c.hurt(target, c.damage())) {
            Vec3 at = target.getBoundingBox().getCenter();
            c.level().sendParticles(SpellParticles.shard(RIFT_DARK, 0.9F), at.x, at.y, at.z, 8, target.getBbWidth() * 0.35, target.getBbHeight() * 0.3,
                    target.getBbWidth() * 0.35, 0.06);
            c.level().sendParticles(SpellParticles.spark(RIFT_CORE), at.x, at.y, at.z, 5, 0.2, 0.25, 0.2, 0.1);
        }
        return true;
    }

    // ---- Starfall ----

    /** Where the star would fall: on the one the caster looks at, the block face, or the end of reach in the air. */
    static Vec3 starfallSpot(net.minecraft.world.entity.player.Player caster) {
        HitResult hit = Spells.ray(caster, STARFALL_RANGE);
        LivingEntity target = Spells.struck(hit);
        if (target != null) return target.position();
        if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
            Direction d = b.getDirection();
            return hit.getLocation().add(d.getStepX() * 0.05, d.getStepY() * 0.05, d.getStepZ() * 0.05);
        }
        return hit.getLocation();
    }

    /**
     * Starfall needs open sky over the spot (nothing above it that would stop the star; the heightmap, not sky light, which
     * lags behind a block placed this tick); under a roof it fizzles before any mana is spent (Spells.use).
     */
    public static boolean starfallSky(net.minecraft.world.entity.player.Player caster) {
        BlockPos at = BlockPos.containing(starfallSpot(caster));
        return caster.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) <= at.getY();
    }

    /** A star falls from high above onto the spot, slanting in from beyond it. */
    private static boolean starfall(Spell.Cast c) {
        Vec3 spot = starfallSpot(c.caster());
        Vec3 look = c.caster().getViewVector(1);
        Vec3 flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
        Vec3 from = spot.add(flat.scale(STARFALL_SLANT)).add(0, STARFALL_HEIGHT, 0);
        SpellBolt.shoot(c, from, spot.subtract(from));
        Spells.play(c.caster(), Spells.sound("starfall.cast"), 1, 0.95F + c.level().getRandom().nextFloat() * 0.1F);
        return false;
    }

    /** A falling star: a white-hot head in a gold halo, a long white-gold tail with blue haze, stardust shed and lingering. */
    private static void starTrail(SpellBolt bolt, Vec3 from, Vec3 to) {
        Level level = bolt.level();
        RandomSource r = level.getRandom();
        int steps = Math.max(1, (int) (from.distanceTo(to) / 0.12));
        for (int i = 0; i < steps; i++) {
            double t = (i + 1.0) / steps;
            Vec3 p = from.lerp(to, t);
            level.addParticle(SpellParticles.glow(STARLIGHT_CORE, (float) (1.4 + 1.4 * t)), p.x, p.y, p.z, 0, 0, 0);
            if (i % 2 == 0) level.addParticle(SpellParticles.glow(STARLIGHT, (float) (2.4 + 1.6 * t)), p.x, p.y, p.z, 0, 0, 0);
            if (i % 4 == 0) level.addParticle(SpellParticles.glow(STARLIGHT_BLUE, 4.2F), p.x + jitter(r, 0.05), p.y, p.z + jitter(r, 0.05), 0, 0, 0);
            if (r.nextInt(5) == 0) level.addParticle(SpellParticles.spark(r.nextBoolean() ? STARLIGHT_CORE : STARLIGHT), p.x + jitter(r, 0.15), p.y,
                    p.z + jitter(r, 0.15), jitter(r, 0.03), 0.01, jitter(r, 0.03));
        }
        level.addParticle(SpellParticles.glow(0xFFFFFF, 4), to.x, to.y, to.z, 0, 0, 0);
        level.addParticle(SpellParticles.glow(STARLIGHT, 7.5F), to.x, to.y, to.z, 0, 0, 0);
        for (int i = 0; i < 2; i++) level.addParticle(ParticleTypes.END_ROD, to.x + jitter(r, 0.2), to.y, to.z + jitter(r, 0.2), jitter(r, 0.02), 0, jitter(r, 0.02));
    }

    /** It lands: harm to all within {@link #STARFALL_RADIUS} (less further out), a shove away and up. No block or fire. */
    private static void starImpact(SpellBolt bolt, ServerLevel level, @Nullable LivingEntity target, Vec3 at) {
        Entity owner = bolt.getOwner();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(STARFALL_RADIUS + 1), e -> e.isAlive() && e != owner
                && !e.isSpectator() && canStrike(owner, e))) {
            double d = Math.sqrt(e.getBoundingBox().distanceToSqr(at));
            if (e != target && d > STARFALL_RADIUS) continue;
            float near = e == target ? 1 : Math.max(0.4F, 1 - (float) d / STARFALL_RADIUS);
            if (!bolt.hurt(level, e, bolt.damage * near)) continue;
            Vec3 away = new Vec3(e.getX() - at.x, 0, e.getZ() - at.z);
            away = away.lengthSqr() < 1.0E-4 ? Vec3.ZERO : away.normalize();
            double push = STARFALL_PUSH * near * (1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            e.push(away.x * push, 0.25 + 0.25 * push, away.z * push);
            e.needsSync = true;
        }
        SpellFx.send(level, "starfall", target != null ? target.position() : at); // the ring runs over the ground, not round a hit mid-body
        level.playSound(null, at.x, at.y, at.z, Spells.sound("starfall.impact"), SoundSource.PLAYERS, 1.4F, 0.9F + level.getRandom().nextFloat() * 0.15F);
    }

    // ---- Moonbeam ----

    /** How strong moonlight is now: {@link #MOON_DAY} by day, {@link #MOON_NIGHT} at night, {@link #MOON_FULL} under a full moon. */
    public static float moonLight(Level level, BlockPos pos) {
        long t = Math.floorMod(level.getOverworldClockTime(), (long) com.mechanical.Calendar.CLOCK_DAY);
        if (t < 13000 || t >= 23000) return MOON_DAY;
        // the moon phase is a positional attribute in 26.3
        return level.environmentAttributes().getValue(net.minecraft.world.attribute.EnvironmentAttributes.MOON_PHASE, pos)
                == net.minecraft.world.level.MoonPhase.FULL_MOON ? MOON_FULL : MOON_NIGHT;
    }

    /** A pale beam of moonlight: weak by day, strong at night, strongest under a full moon. */
    private static boolean moonbeam(Spell.Cast c) {
        LivingEntity target = Spells.struck(Spells.ray(c.caster(), MOON_RANGE));
        if (c.tick() % 20 == 10) Spells.play(c.caster(), Spells.sound("moonbeam.loop"), 0.6F, 1);
        if (target == null) return false;
        if (c.tick() % PULSE == 0 && c.hurt(target, c.damage() * moonLight(c.level(), c.caster().blockPosition()))) {
            Vec3 at = target.getBoundingBox().getCenter();
            c.level().sendParticles(SpellParticles.spark(MOON_CORE), at.x, at.y, at.z, 4, 0.2, 0.25, 0.2, 0.06);
        }
        return true;
    }

    // ---- Dawnlight ----

    /** {@link #DAWN_TWILIGHT} at dawn (22500-1000) and dusk (12000-13300), else 1. */
    public static float dawnGlow(Level level) {
        long t = Math.floorMod(level.getOverworldClockTime(), (long) com.mechanical.Calendar.CLOCK_DAY);
        return t >= 22500 || t < 1000 || (t >= 12000 && t < 13300) ? DAWN_TWILIGHT : 1;
    }

    /**
     * A column of warm light round the caster: each pulse heals the caster, other players and the caster's pets within
     * {@link #DAWN_RADIUS}, and burns what fears the light there. Stronger at dawn and dusk.
     */
    private static boolean dawnlight(Spell.Cast c) {
        ServerPlayer caster = c.caster();
        ServerLevel level = c.level();
        if (c.tick() % 20 == 10) Spells.play(caster, Spells.sound("dawnlight.loop"), 0.6F, 1);
        boolean pulse = c.tick() % PULSE == 0, reached = caster.getHealth() < caster.getMaxHealth();
        float glow = dawnGlow(level);
        if (pulse) caster.heal(DAWN_HEAL * glow);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(DAWN_RADIUS), e -> e != caster && e.isAlive()
                && !e.isSpectator() && e.distanceToSqr(caster) < DAWN_RADIUS * DAWN_RADIUS)) {
            if (e instanceof net.minecraft.world.entity.player.Player || e instanceof OwnableEntity pet && pet.getOwner() == caster) {
                if (e.getHealth() >= e.getMaxHealth()) continue;
                reached = true;
                if (pulse) e.heal(DAWN_HEAL * glow);
            } else if (e.getType().builtInRegistryHolder().is(FEARS_LIGHT) && canStrike(caster, e)) {
                reached = true;
                if (pulse && c.hurt(e, c.damage() * glow)) {
                    Vec3 at = e.getBoundingBox().getCenter();
                    level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 0.3, at.z, 6, 0.2, 0.3, 0.2, 0.02); // it smoulders
                    level.sendParticles(SpellParticles.spark(DAWN_CORE), at.x, at.y, at.z, 4, 0.2, 0.3, 0.2, 0.06);
                }
            }
        }
        return reached;
    }

    // ---- Ember Stream ----

    /**
     * A short roaring cone of ember-fire: harms all in it each pulse and sets them alight. The harm is no fire damage, so it
     * goes on in water and rain (the burning itself still goes out there). No block is lit.
     */
    private static boolean emberStream(Spell.Cast c) {
        ServerPlayer caster = c.caster();
        Vec3 eye = caster.getEyePosition(), look = caster.getViewVector(1);
        if (c.tick() % 20 == 10) Spells.play(caster, Spells.sound("ember_stream.loop"), 0.8F, 0.95F + c.level().getRandom().nextFloat() * 0.1F);
        boolean reached = false;
        for (LivingEntity e : c.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye).inflate(EMBER_RANGE + 1), e -> e != caster && e.isAlive()
                && !e.isSpectator() && canStrike(caster, e) && !e.isPassengerOfSameVehicle(caster))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            if (d > EMBER_RANGE + e.getBbWidth() / 2 || (d > 0.5 && to.normalize().dot(look) < EMBER_CONE) || !caster.hasLineOfSight(e)) continue;
            reached = true;
            if (c.tick() % PULSE == 0 && c.hurt(e, c.damage())) e.igniteForSeconds(EMBER_BURN);
        }
        return reached;
    }

    // ---- helpers ----

    /** Client: true when this entity is the local player seen in first person (set by MechanicalClient). */
    public static java.util.function.Predicate<Entity> firstPerson = e -> false;

    /** False for the first stretch of flight right before the caster's own eyes in first person, where particles would fill the view. */
    static boolean clear(SpellBolt bolt, Vec3 at) {
        return !(bolt.getOwner() instanceof net.minecraft.world.entity.player.Player caster) || !firstPerson.test(caster)
                || caster.getEyePosition().distanceToSqr(at) > 1.8 * 1.8;
    }

    static boolean canStrike(@Nullable Entity caster, LivingEntity e) {
        return !(e instanceof net.minecraft.world.entity.player.Player other && caster instanceof net.minecraft.world.entity.player.Player p && !p.canHarmPlayer(other));
    }

    static double jitter(RandomSource r, double spread) {
        return (r.nextDouble() - 0.5) * 2 * spread;
    }

    private BaseSpells() {}
}
