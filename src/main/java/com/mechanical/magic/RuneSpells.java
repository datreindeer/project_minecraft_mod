package com.mechanical.magic;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.MODID;
import static com.mechanical.magic.BaseSpells.LIGHT;
import static com.mechanical.magic.BaseSpells.LIGHT_CORE;
import static com.mechanical.magic.BaseSpells.LIGHT_DEEP;
import static com.mechanical.magic.BaseSpells.jitter;

import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The runes' special spells (docs/staff-crafting-plan.md, "Fas 4"; which rune holds which: {@link Runes}). Flame Burst: a cone
 * of fire. Frost Nova: a ring of cold that slows and freezes water for a while ({@link SpellFrostBlock}). Dawnflare: a small
 * sun that flies out, hangs and lights the place, searing what fears the light. Warding: a shield that takes damage for the
 * caster. Novas: Thunderclap (thrown back and stunned), Veil (blinded), Blood Rite (paid in health). Zones ({@link SpellZone}):
 * Updraft (lifts caster and foes), Quake, Bramble Field (roots, poison), Withering Ground (saps health), Mind Snare (confuses).
 * A summons: Brood Call ({@link BroodSpirit}).
 * They are drawn by client.SpellVisuals and client.RuneVisuals. They are not registered with Spells.register: that is for the staffs' base spells. No block is broken or lit.
 */
@EventBusSubscriber(modid = MODID)
public final class RuneSpells {
    public static final float FLAME_RANGE = 7, FLAME_CONE = 0.72F;
    public static final int FLAME_BURN = 5;
    public static final float NOVA_RADIUS = 5;
    public static final int NOVA_SLOW = 80, NOVA_FROST = 160;
    public static final float FLARE_RADIUS = 6;
    /** The orb hangs this long, searing once a second. */
    public static final int FLARE_LIFE = 600, FLARE_PERIOD = 20;
    public static final int WARD_TICKS = 120;
    // ward: pale green-white, the rune's green, deep green
    public static final int WARD_CORE = 0xEAFFE0, WARD = 0x7CE070, WARD_DEEP = 0x2E8C4A;

    public static final Spell FLAME_BURST = new Spell("flame_burst", Element.FIRE, Spell.Type.CAST, 14, 120, 7, RuneSpells::flameBurst);
    public static final Spell FROST_NOVA = new Spell("frost_nova", Element.ICE, Spell.Type.NOVA, 16, 200, 4, RuneSpells::frostNova);
    public static final Spell DAWNFLARE = new Spell("dawnflare", Element.LIGHT, Spell.Type.CAST, 16, 300, 1.5F, RuneSpells::dawnflare);
    /** Its "damage" is what the shield takes. */
    public static final Spell WARDING = new Spell("warding", Element.ARCANE, Spell.Type.SELF, 18, 400, 8, RuneSpells::warding);

    public static final DeferredBlock<SpellFrostBlock> SPELL_FROST = BLOCKS.registerBlock("spell_frost", SpellFrostBlock::new,
            p -> p.mapColor(MapColor.ICE).friction(0.98F).strength(0.5F).sound(SoundType.GLASS).noOcclusion().noLootTable()
                    .isValidSpawn((s, l, pos, type) -> false).isRedstoneConductor((s, l, pos) -> false));

    public static final float CLAP_RADIUS = 5.5F, CLAP_PUSH = 1.0F, VEIL_RADIUS = 6, RITE_RADIUS = 4.5F, ZONE_RANGE = 14;
    public static final int CLAP_STUN = 30, VEIL_BLIND = 100, RITE_WITHER = 60, BRAMBLE_POISON = 80, SNARE_DAZE = 40;
    public static final float UPDRAFT_RADIUS = 2.5F, UPDRAFT_HEIGHT = 7, QUAKE_RADIUS = 3.5F, BRAMBLE_RADIUS = 3, WITHER_RADIUS = 3, SNARE_RADIUS = 3;
    public static final int UPDRAFT_LIFE = 100, QUAKE_LIFE = 80, BRAMBLE_LIFE = 120, WITHER_LIFE = 160, SNARE_LIFE = 100;

    public static final Spell THUNDERCLAP = new Spell("thunderclap", Element.LIGHTNING, Spell.Type.NOVA, 18, 240, 4, RuneSpells::thunderclap);
    public static final Spell VEIL = new Spell("veil", Element.SHADOW, Spell.Type.NOVA, 14, 300, 2, RuneSpells::veil);
    /** Costs 4 health, not mana (Spells.costsHealth). */
    public static final Spell BLOOD_RITE = new Spell("blood_rite", Element.BLOOD, Spell.Type.NOVA, 4, 240, 8, RuneSpells::bloodRite);
    // the zones: damage is per pulse
    public static final Spell UPDRAFT = new Spell("updraft", Element.WIND, Spell.Type.ZONE, 14, 240, 0.75F, RuneSpells::zone);
    public static final Spell QUAKE = new Spell("quake", Element.EARTH, Spell.Type.ZONE, 16, 240, 1.25F, RuneSpells::zone);
    public static final Spell BRAMBLE_FIELD = new Spell("bramble_field", Element.NATURE, Spell.Type.ZONE, 16, 300, 0.75F, RuneSpells::zone);
    public static final Spell WITHERING_GROUND = new Spell("withering_ground", Element.DEATH, Spell.Type.ZONE, 16, 300, 0.75F, RuneSpells::zone);
    public static final Spell MIND_SNARE = new Spell("mind_snare", Element.MIND, Spell.Type.ZONE, 16, 300, 0.5F, RuneSpells::zone);
    /** Damage is per bite; the first bite pays the XP. */
    public static final Spell BROOD_CALL = new Spell("brood_call", Element.WIND, Spell.Type.SUMMON, 20, 600, 1.5F, RuneSpells::broodCall);
    public static final int BROOD = 2, BROOD_MATCH = 3;

    static {
        SpellZone.Draw client = z -> SpellZone.clientDraw.draw(z);
        SpellZone.KINDS.put("updraft", new SpellZone.Kind(UPDRAFT_RADIUS, UPDRAFT_HEIGHT, UPDRAFT_LIFE, 5, 0, RuneSpells::lift, RuneSpells::liftCaster, client));
        SpellZone.KINDS.put("quake", new SpellZone.Kind(QUAKE_RADIUS, 2, QUAKE_LIFE, 10, 0, RuneSpells::shake, client));
        SpellZone.KINDS.put("bramble_field", new SpellZone.Kind(BRAMBLE_RADIUS, 2, BRAMBLE_LIFE, 10, 0, RuneSpells::entangle, client));
        SpellZone.KINDS.put("withering_ground", new SpellZone.Kind(WITHER_RADIUS, 2, WITHER_LIFE, 10, 0, RuneSpells::sap, client));
        SpellZone.KINDS.put("mind_snare", new SpellZone.Kind(SNARE_RADIUS, 2, SNARE_LIFE, 20, 0, RuneSpells::snare, client));
        SpellBolt.KINDS.put("dawnflare", new SpellBolt.Kind(0.9F, 0, 14, RuneSpells::flareTrail, RuneSpells::flareImpact));
        SpellZone.KINDS.put("dawnflare", new SpellZone.Kind(FLARE_RADIUS, FLARE_RADIUS, FLARE_LIFE, FLARE_PERIOD, 15, RuneSpells::flareSear, RuneSpells::flareDraw));
    }

    static void init() {
        BroodSpirit.init();
    }

    // ---- Flame Burst ----

    /** A roaring cone of fire: harms all in it and sets them alight. */
    private static boolean flameBurst(Spell.Cast c) {
        ServerPlayer caster = c.caster();
        Vec3 eye = caster.getEyePosition(), look = caster.getViewVector(1);
        boolean struck = false;
        for (LivingEntity e : c.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye).inflate(FLAME_RANGE + 1), e -> Spells.mayHarm(caster, e))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            if (d > FLAME_RANGE + e.getBbWidth() / 2 || (d > 0.5 && to.normalize().dot(look) < FLAME_CONE) || !caster.hasLineOfSight(e)) continue;
            if (!c.hurt(e, c.damage())) continue;
            struck = true;
            e.igniteForSeconds(FLAME_BURN);
            Vec3 at = e.getBoundingBox().getCenter();
            c.level().sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 10, e.getBbWidth() * 0.4, e.getBbHeight() * 0.3, e.getBbWidth() * 0.4, 0.04);
        }
        SpellFx.send(c.level(), "flame_burst", c.tip(), look);
        Spells.play(caster, Spells.sound("flame_burst.cast"), 1.1F, 0.9F + c.level().getRandom().nextFloat() * 0.15F);
        return struck;
    }

    // ---- Frost Nova ----

    /** A ring of cold bursts out from the caster: harm, Slowness III and frost on all it passes; still water in it freezes over. */
    private static boolean frostNova(Spell.Cast c) {
        ServerLevel level = c.level();
        boolean struck = Spells.nova(c, NOVA_RADIUS, e -> {
            c.hurt(e, c.damage()); // the cold takes hold even when a fresh hit is refused
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, NOVA_SLOW, 2), c.caster());
            e.setTicksFrozen(Math.max(e.getTicksFrozen(), NOVA_FROST));
            Vec3 at = e.getBoundingBox().getCenter();
            level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 14, e.getBbWidth() * 0.4, e.getBbHeight() * 0.35, e.getBbWidth() * 0.4, 0.01);
            return true;
        });
        BlockPos feet = c.caster().blockPosition();
        int r = (int) NOVA_RADIUS;
        BlockState frost = SPELL_FROST.get().defaultBlockState();
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-r, -2, -r), feet.offset(r, 1, r))) {
            int dx = pos.getX() - feet.getX(), dz = pos.getZ() - feet.getZ();
            if (dx * dx + dz * dz > r * r + 1 || !level.getBlockState(pos).is(Blocks.WATER) || !level.getFluidState(pos).isSource()
                    || !level.getBlockState(pos.above()).isAir() || !level.isUnobstructed(frost, pos, CollisionContext.empty())
                    || !level.mayInteract(c.caster(), pos)) continue;
            level.setBlockAndUpdate(pos, frost);
        }
        Spells.play(c.caster(), Spells.sound("frost_nova.cast"), 1.1F, 0.95F + level.getRandom().nextFloat() * 0.1F);
        return struck;
    }

    // ---- Dawnflare ----

    private static boolean dawnflare(Spell.Cast c) {
        SpellBolt.shoot(c).mana = 0; // the zone pays the XP
        Spells.play(c.caster(), Spells.sound("dawnflare.cast"), 1, 0.95F + c.level().getRandom().nextFloat() * 0.1F);
        return false;
    }

    private static void flareTrail(SpellBolt bolt, Vec3 from, Vec3 to) {
        Level level = bolt.level();
        RandomSource r = level.getRandom();
        for (int i = 1; i <= 5; i++) {
            Vec3 p = from.lerp(to, i / 5.0);
            if (!BaseSpells.clear(bolt, p)) continue;
            level.addParticle(SpellParticles.glow(LIGHT_DEEP, 4.4F), p.x, p.y, p.z, 0, 0, 0);
            level.addParticle(SpellParticles.glow(LIGHT, 3.4F), p.x, p.y, p.z, 0, 0, 0);
            level.addParticle(SpellParticles.glow(LIGHT_CORE, 2), p.x, p.y, p.z, 0, 0, 0);
            level.addParticle(SpellParticles.spark(LIGHT), p.x, p.y, p.z, jitter(r, 0.03), jitter(r, 0.03), jitter(r, 0.03));
        }
    }

    /** It stops a little short of what it met, flares up and hangs there. */
    private static void flareImpact(SpellBolt bolt, ServerLevel level, @Nullable LivingEntity target, Vec3 at) {
        if (!(bolt.getOwner() instanceof ServerPlayer caster)) return;
        Vec3 flight = bolt.getDeltaMovement();
        Vec3 hang = flight.lengthSqr() < 1.0E-6 ? at : at.subtract(flight.normalize().scale(0.7));
        SpellZone.place(level, caster, "dawnflare", bolt.damage, hang);
        SpellFx.send(level, "dawnflare", hang);
        level.playSound(null, hang.x, hang.y, hang.z, Spells.sound("dawnflare.impact"), SoundSource.PLAYERS, 1, 1);
    }

    /** Once a second: what fears the light and stands in it is seared. */
    private static boolean flareSear(SpellZone zone, ServerLevel level, LivingEntity e) {
        if (!e.getType().builtInRegistryHolder().is(BaseSpells.FEARS_LIGHT) || !zone.hurt(level, e, zone.damage * BaseSpells.SUN_BANE)) return false;
        Vec3 at = e.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 0.3, at.z, 6, 0.2, 0.3, 0.2, 0.02); // it smoulders
        level.sendParticles(SpellParticles.spark(LIGHT_CORE), at.x, at.y, at.z, 5, 0.2, 0.3, 0.2, 0.08);
        return true;
    }

    /** A little sun: a white heart in gold, a slow breathing corona, two rings of motes turning round it, dust of light sinking from it. */
    private static void flareDraw(SpellZone zone) {
        Level level = zone.level();
        RandomSource r = level.getRandom();
        double x = zone.getX(), y = zone.getY(), z = zone.getZ();
        int t = zone.tickCount;
        float breathe = 1 + 0.12F * (float) Math.sin(t * 0.13);
        level.addParticle(SpellParticles.glow(LIGHT_DEEP, 7.5F * breathe), x, y, z, 0, 0, 0);
        level.addParticle(SpellParticles.glow(LIGHT, 5.5F * breathe), x, y, z, 0, 0, 0);
        level.addParticle(SpellParticles.glow(LIGHT_CORE, 3.4F), x, y, z, 0, 0, 0);
        for (int k = 0; k < 10; k++) {
            double a = t * 0.09 + k * Math.PI / 5, tilt = k % 2 == 0 ? 0.5 : -0.5;
            level.addParticle(SpellParticles.glow(k % 2 == 0 ? LIGHT_CORE : LIGHT, 1), x + Math.cos(a) * 0.6, y + Math.sin(a) * 0.6 * tilt, z + Math.sin(a) * 0.6, 0, 0, 0);
        }
        if (t % 3 == 0) level.addParticle(SpellParticles.spark(LIGHT_CORE), x, y, z, jitter(r, 0.09), jitter(r, 0.09), jitter(r, 0.09));
        if (t % 4 == 0) level.addParticle(SpellParticles.glow(LIGHT, 1.1F), x + jitter(r, 0.3), y - 0.2, z + jitter(r, 0.3), 0, -0.04, 0);
    }

    // ---- Warding ----

    /** The shield a player has: how much more damage it takes and the game time it ends. Synced, so everyone sees it (client.SpellVisuals); not saved. */
    public record Ward(float left, long until) {
        static final StreamCodec<RegistryFriendlyByteBuf, Ward> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Ward::left, ByteBufCodecs.VAR_LONG, Ward::until, Ward::new);
    }

    private static final Ward NO_WARD = new Ward(0, 0);
    public static final Supplier<AttachmentType<Ward>> WARDED = Mechanical.ATTACHMENTS.register("warded", () -> AttachmentType
            .builder(() -> NO_WARD)
            .sync((holder, to) -> true, Ward.CODEC)
            .build());

    private static boolean warding(Spell.Cast c) {
        c.caster().setData(WARDED, new Ward(c.damage(), c.level().getGameTime() + WARD_TICKS));
        SpellFx.send(c.level(), "warding", c.caster().position());
        Spells.play(c.caster(), Spells.sound("warding.cast"), 1, 1);
        return true;
    }

    /** What of {@code damage} gets past the player's shield. */
    static float absorb(ServerPlayer player, float damage) {
        Ward ward = player.getData(WARDED);
        if (ward.left() <= 0 || damage <= 0 || player.level().getGameTime() >= ward.until()) return damage;
        float taken = Math.min(ward.left(), damage), left = ward.left() - taken;
        player.setData(WARDED, left > 0 ? new Ward(left, ward.until()) : NO_WARD);
        Vec3 at = player.getBoundingBox().getCenter();
        player.level().sendParticles(SpellParticles.shard(left > 0 ? WARD : WARD_CORE, 1), at.x, at.y, at.z, left > 0 ? 8 : 30, 0.5, 0.6, 0.5, 0.1);
        Spells.play(player, Spells.sound(left > 0 ? "warding.absorb" : "warding.end"), 0.9F, 0.95F + player.getRandom().nextFloat() * 0.1F);
        return damage - taken;
    }

    @SubscribeEvent
    static void onDamage(LivingDamageEvent.Pre event) {
        // starving, /kill and the void are no blows a shield can take
        if (event.getEntity() instanceof ServerPlayer p && !event.getSource().is(DamageTypeTags.BYPASSES_EFFECTS) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY))
            event.setNewDamage(absorb(p, event.getNewDamage()));
    }

    /** The shield's time is up. */
    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Ward ward = p.getData(WARDED);
        if (ward.left() <= 0 || p.level().getGameTime() < ward.until()) return;
        p.setData(WARDED, NO_WARD);
        Spells.play(p, Spells.sound("warding.end"), 0.6F, 1.2F);
    }

    // ---- Thunderclap ----

    /** Throws {@code e} {@code push} outward from the caster and {@code up}, less if it resists knockback. */
    private static void shove(ServerPlayer caster, LivingEntity e, double push, double up) {
        double give = 1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        Vec3 out = new Vec3(e.getX() - caster.getX(), 0, e.getZ() - caster.getZ());
        out = out.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : out.normalize();
        e.setDeltaMovement(out.x * push * give, up * give, out.z * push * give);
        e.needsSync = true;
    }

    /** Thunder breaks out round the caster: harm, a hard throw back, and a moment when nobody struck can walk or hit hard. */
    private static boolean thunderclap(Spell.Cast c) {
        boolean struck = Spells.nova(c, CLAP_RADIUS, e -> {
            c.hurt(e, c.damage()); // the stun comes even when a fresh hit is refused
            shove(c.caster(), e, CLAP_PUSH, 0.35);
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, CLAP_STUN, 9), c.caster());
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, CLAP_STUN, 4), c.caster());
            if (e instanceof Mob mob) mob.getNavigation().stop();
            Vec3 at = e.getBoundingBox().getCenter();
            c.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 14, e.getBbWidth() * 0.4, e.getBbHeight() * 0.35, e.getBbWidth() * 0.4, 0.2);
            return true;
        });
        Spells.play(c.caster(), Spells.sound("thunderclap.cast"), 1.2F, 0.92F + c.level().getRandom().nextFloat() * 0.12F);
        return struck;
    }

    // ---- Veil ----

    /** Darkness rolls out: a little harm, blindness, and mobs lose the one they were after (Spells.onTarget keeps it so). */
    private static boolean veil(Spell.Cast c) {
        boolean struck = Spells.nova(c, VEIL_RADIUS, e -> {
            c.hurt(e, c.damage());
            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, VEIL_BLIND, 0), c.caster());
            if (e instanceof Mob mob) BaseSpells.forget(mob);
            Vec3 eyes = e.getEyePosition();
            c.level().sendParticles(SpellParticles.glow(BaseSpells.SHADOW_DARK, 3.5F), eyes.x, eyes.y, eyes.z, 10, 0.2, 0.12, 0.2, 0.01);
            return true;
        });
        Spells.play(c.caster(), Spells.sound("veil.cast"), 1, 0.92F + c.level().getRandom().nextFloat() * 0.12F);
        return struck;
    }

    // ---- Blood Rite ----

    /** The caster's own blood (Runes.use takes it, and refuses when too little is left) cuts everyone round: harm and Wither I. */
    private static boolean bloodRite(Spell.Cast c) {
        boolean struck = Spells.nova(c, RITE_RADIUS, e -> {
            if (!c.hurt(e, c.damage())) return false;
            e.addEffect(new MobEffectInstance(MobEffects.WITHER, RITE_WITHER, 0), c.caster());
            Vec3 at = e.getBoundingBox().getCenter();
            c.level().sendParticles(SpellParticles.shard(BaseSpells.BLOOD, 1.1F), at.x, at.y, at.z, 12, 0.15, 0.2, 0.15, 0.16);
            return true;
        });
        Spells.play(c.caster(), Spells.sound("blood_rite.cast"), 1, 0.92F + c.level().getRandom().nextFloat() * 0.12F);
        return struck;
    }

    // ---- the zones ----

    /** Opens the spell's zone (SpellZone.KINDS) on the ground the caster looks at; the zone pays the XP. */
    private static boolean zone(Spell.Cast c) {
        SpellZone zone = SpellZone.place(c.level(), c.caster(), c.spell().id(), c.damage(), SpellZone.spot(c.caster(), ZONE_RANGE));
        Spells.play(zone, Spells.sound(c.spell().id() + ".cast"), 1, 0.95F + c.level().getRandom().nextFloat() * 0.1F);
        return false;
    }

    /** Updraft: carried up the column and bruised by it; when it dies they drop. */
    private static boolean lift(SpellZone zone, ServerLevel level, LivingEntity e) {
        if (e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) < 1) e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 10, 5, false, false));
        zone.hurt(level, e, zone.damage);
        return true;
    }

    /** The caster rides it (sneaking keeps the feet on the ground) and sinks down softly afterwards. */
    private static boolean liftCaster(SpellZone zone, ServerLevel level, LivingEntity caster) {
        caster.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, false, false, true));
        if (!caster.isShiftKeyDown()) caster.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 10, 5, false, false));
        caster.resetFallDistance();
        return true;
    }

    /** Quake: only who stands on the ground is shaken: harm, Slowness II, tossed a little. */
    private static boolean shake(SpellZone zone, ServerLevel level, LivingEntity e) {
        if (!e.onGround()) return false;
        boolean hurt = zone.hurt(level, e, zone.damage);
        e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 1, false, true));
        RandomSource r = level.getRandom();
        double toss = 0.22 * (1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        e.setDeltaMovement(jitter(r, 0.12), toss, jitter(r, 0.12));
        e.needsSync = true;
        return hurt;
    }

    /** Bramble Field: the thorns hold them fast and poison them. */
    private static boolean entangle(SpellZone zone, ServerLevel level, LivingEntity e) {
        boolean hurt = zone.hurt(level, e, zone.damage);
        e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
        e.needsSync = true;
        e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 15, 6, false, true));
        // not renewed while it lasts: poison hurts at every 25th tick of its time left, which renewing would never let it reach
        if (!e.hasEffect(MobEffects.POISON)) e.addEffect(new MobEffectInstance(MobEffects.POISON, BRAMBLE_POISON, 0));
        return hurt;
    }

    /** Withering Ground: it saps the life of whoever stands on it. */
    private static boolean sap(SpellZone zone, ServerLevel level, LivingEntity e) {
        if (!zone.hurt(level, e, zone.damage)) return false;
        Vec3 at = e.getBoundingBox().getCenter();
        level.sendParticles(SpellParticles.glow(BaseSpells.DEATH_CORE, 1.4F), at.x, at.y, at.z, 6, 0.2, 0.3, 0.2, 0.04);
        return true;
    }

    /** Mind Snare: dazed as long as they are in it, and a little after. */
    private static boolean snare(SpellZone zone, ServerLevel level, LivingEntity e) {
        zone.hurt(level, e, zone.damage);
        BaseSpells.confuse(e, null, SNARE_DAZE);
        return true;
    }

    // ---- Brood Call ----

    /** Two spirits of the Mother Phantom's brood hunt for the caster, three from a staff the rune fits. */
    private static boolean broodCall(Spell.Cast c) {
        BroodSpirit.call(c, Runes.fits(c.staff(), Runes.of(com.mechanical.people.MagicGoods.RUNE_OF_BROOD.get())) ? BROOD_MATCH : BROOD);
        Spells.play(c.caster(), Spells.sound("brood_call.cast"), 1, 0.95F + c.level().getRandom().nextFloat() * 0.1F);
        Spells.award(c.caster(), "wilderness/brood_call");
        return false;
    }

    private RuneSpells() {}
}
