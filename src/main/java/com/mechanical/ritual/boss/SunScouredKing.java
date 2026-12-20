package com.mechanical.ritual.boss;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.ritual.Ritual;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The Sun-Scoured King, boss of the Sand ritual circles (docs/ritual-circles-plan.md, "Sand: The Sun-Scoured King"): a
 * mummified desert king in sun-bleached linen with a gold-and-lapis death mask and a crown of sun rays. The same king on every
 * level, grown and with more moves (form B):
 * <ul>
 * <li>I: sealed in his sarcophagus, arms crossed, does not move or turn. <b>Sand Burst</b>: sand is sucked in towards him
 * ({@link #BURST_TELL_TICKS}, a ring of dust marks how far it reaches), then a blast throws everyone in the ring back.</li>
 * <li>II: stirs, turns to face you. + <b>Glass Shards</b> (his right hand glows, then two fans of glass shards) and a scarab swarm.</li>
 * <li>III: phase 2 at half health: sand whirls roam the arena (pull, slow) and the floor drifts into slowing dunes.</li>
 * <li>IV: awakened, he walks. + <b>Burial</b> (a circle marks a player's feet; still in it when it closes, they are buried
 * to the waist: rooted and choking until another player strikes the mound, or 4 s when alone) and Mummy elites.</li>
 * <li>V: true form, golden-white. Phase 3 at a third of his health: <b>Sunfall</b>, a beam locks on one player and burns
 * them; a marked spot in front of them halves it: a second player standing there takes half, or alone you may stand in
 * it yourself (the lock is shorter then).</li>
 * </ul>
 * Every attack has a tell and can be dodged by walking; none needs a bow. Health: Ritual.bossHealth (set by
 * {@link #spawnForRitual}). Drops nothing of his own (the Ritual Cache rewards). Drawn by client.ritual.boss.SunKingClient.
 */
public class SunScouredKing extends Monster {
    public static final int IDLE = 0, BURST_TELL = 1, BURST = 2, SHARDS_TELL = 3, SHARDS = 4, SUMMON = 5, CALL = 6, BURIAL_TELL = 7,
            SUNFALL_LOCK = 8, SUNFALL = 9, ROAR = 10;
    public static final int BURST_TELL_TICKS = 24, BURST_TICKS = 12, SHARDS_TELL_TICKS = 20, SHARDS_TICKS = 16, SUMMON_TICKS = 24,
            BURIAL_TELL_TICKS = 30, SUNFALL_LOCK_TICKS = 40, SUNFALL_LOCK_SOLO = 24, SUNFALL_TICKS = 60, ROAR_TICKS = 34;
    /** On everything he brings (adds, hazards): never hurts him or each other, and goes when he does. */
    public static final String ADD_TAG = "mechanical.sun_king_add";
    static final float[] SIZE = {1.3F, 1.6F, 1.9F, 2.2F, 2.5F};
    static final double BURIAL_RADIUS = 1.5, SPOT_RADIUS = 1.1, RANGE = 32;
    static final DustParticleOptions GOLD = new DustParticleOptions(0xFFC64A, 1.4F), EMBER = new DustParticleOptions(0xFF8A2A, 1.2F),
            WHITE_GOLD = new DustParticleOptions(0xFFF0B8, 1.8F);
    private static final ParticleOptions SAND_BITS = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState());
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(SunScouredKing.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(SunScouredKing.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> HOME_YAW = SynchedEntityData.defineId(SunScouredKing.class, EntityDataSerializers.FLOAT);

    private final ServerBossEvent bossEvent = new ServerBossEvent(getUUID(), Component.translatable("entity.mechanical.sun_scoured_king"),
            BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
    private int actionTicks, cooldown = 50, phase = 1, scarabIn = 100, mummyIn = 0, burialIn = 120, sunfallIn = 40, lockTicks;
    private boolean healthSet;
    private @Nullable Vec3 home, aim, spot;
    private @Nullable LivingEntity marked;
    private final List<Vec3> summonAt = new ArrayList<>();
    private int actionStart; // client: when the shown action began

    public SunScouredKing(EntityType<? extends SunScouredKing> type, Level level) {
        super(type, level);
        xpReward = 60;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 120.0).add(Attributes.ATTACK_DAMAGE, 6.0).add(Attributes.ARMOR, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0).add(Attributes.FOLLOW_RANGE, RANGE).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    /** The boss of a Sand ritual of {@code ritualLevel} (1-5) for {@code participants} players, standing at {@code pos}. */
    public static LivingEntity spawnForRitual(ServerLevel level, Vec3 pos, int ritualLevel, int participants) {
        SunScouredKing k = new SunScouredKing(SunKingEntities.KING.get(), level);
        k.setRitualLevel(ritualLevel);
        k.snapTo(pos.x, pos.y, pos.z, 0, 0);
        k.home = Ritual.middle(k);
        k.entityData.set(HOME_YAW, 0F);
        float hp = Ritual.bossHealth(ritualLevel, participants);
        k.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        k.setHealth(hp);
        k.healthSet = true;
        k.addTag(Ritual.BOSS_TAG); // before it is seen, so no player gets its own bar beside the altar's
        level.addFreshEntity(k);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SUSPICIOUS_SAND_BREAK, SoundSource.HOSTILE, 2.0F, 0.5F);
        level.sendParticles(SAND_BITS, pos.x, pos.y + 1, pos.z, 80, 1.0, 1.2, 1.0, 0.15);
        return k;
    }

    public static boolean isHis(Entity e) {
        return e.entityTags().contains(ADD_TAG);
    }

    // ---- level, size, action

    public int ritualLevel() {
        return entityData.get(LEVEL);
    }

    public void setRitualLevel(int level) {
        entityData.set(LEVEL, Mth.clamp(level, 1, 5));
        int l = ritualLevel();
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(l >= 4 ? 0.22 + 0.03 * (l - 4) : 0);
        refreshDimensions();
    }

    public static float sizeFor(int level) {
        return SIZE[Mth.clamp(level, 1, 5) - 1];
    }

    public int action() {
        return entityData.get(ACTION);
    }

    public void setAction(int action) {
        entityData.set(ACTION, action);
        actionTicks = 0;
    }

    public float homeYaw() {
        return entityData.get(HOME_YAW);
    }

    public int phase() {
        return phase;
    }

    Vec3 home() {
        return home != null ? home : position();
    }

    public static int duration(int action) {
        return switch (action) {
            case BURST_TELL -> BURST_TELL_TICKS;
            case BURST -> BURST_TICKS;
            case SHARDS_TELL -> SHARDS_TELL_TICKS;
            case SHARDS -> SHARDS_TICKS;
            case SUMMON, CALL -> SUMMON_TICKS;
            case BURIAL_TELL -> BURIAL_TELL_TICKS;
            case SUNFALL_LOCK -> SUNFALL_LOCK_TICKS;
            case SUNFALL -> SUNFALL_TICKS;
            case ROAR -> ROAR_TICKS;
            default -> 40;
        };
    }

    /** Client: how far into the shown action, 0..1. */
    public float actionProgress(float partial) {
        return Mth.clamp((tickCount + partial - actionStart) / duration(action()), 0, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LEVEL, 1);
        data.define(ACTION, IDLE);
        data.define(HOME_YAW, 0F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (LEVEL.equals(accessor)) refreshDimensions();
        if (ACTION.equals(accessor)) actionStart = tickCount;
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return super.getDefaultDimensions(pose).scale(sizeFor(ritualLevel()));
    }

    /** Sealed (Level I) he cannot turn: the body keeps the way the sarcophagus faces, only the head follows. */
    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                if (ritualLevel() > 1) super.clientTick();
            }
        };
    }

    // ---- who he fights

    private static boolean fair(LivingEntity e) {
        return e.isAlive() && !(e instanceof Player p && (p.isSpectator() || p.isCreative()));
    }

    /** Players (and his target) within {@code range} of {@code at}. */
    public List<LivingEntity> foes(Vec3 at, double range) {
        List<LivingEntity> out = new ArrayList<>();
        for (Player p : level().players()) if (fair(p) && p.distanceToSqr(at) <= range * range) out.add(p);
        LivingEntity t = getTarget();
        if (t != null && fair(t) && !out.contains(t) && t.distanceToSqr(at) <= range * range) out.add(t);
        return out;
    }

    @Nullable LivingEntity target() {
        LivingEntity t = getTarget();
        if (t != null && fair(t) && t.distanceToSqr(this) < RANGE * RANGE) return t;
        LivingEntity best = null;
        for (LivingEntity e : foes(position(), RANGE)) if (best == null || e.distanceToSqr(this) < best.distanceToSqr(this)) best = e;
        setTarget(best);
        return best;
    }

    // ---- the fight

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        int lvl = ritualLevel();
        if (home == null) {
            home = position();
            entityData.set(HOME_YAW, getYRot());
        }
        if (!healthSet) { // a spawn egg or /summon: health for one player
            healthSet = true;
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(Ritual.bossHealth(lvl, 1));
            setHealth(getMaxHealth());
        }
        if (entityTags().contains(Ritual.BOSS_TAG)) bossEvent.removeAllPlayers(); // the ritual shows its own bar
        else bossEvent.setProgress(getHealth() / getMaxHealth());
        if (lvl == 1) {
            setYRot(homeYaw());
            yBodyRot = homeYaw();
        }
        LivingEntity t = target();
        if (t != null) getLookControl().setLookAt(t, 30, 30);
        if (action() == IDLE) {
            if (phase == 1 && lvl >= 3 && getHealth() < getMaxHealth() / 2) begin(ROAR, t);
            else if (phase == 2 && lvl >= 5 && getHealth() < getMaxHealth() / 3) begin(ROAR, t);
            else if (t != null && --cooldown <= 0) choose(level, t);
        }
        if (action() != IDLE) act(level, t);
        if (lvl >= 4 && action() == IDLE && t != null && distanceTo(t) > 3.0) getNavigation().moveTo(t, 1.0);
        else getNavigation().stop();
        scarabIn--;
        mummyIn--;
        burialIn--;
        sunfallIn--;
        if (phase >= 2 && tickCount % 40 == 0 && count(SunKingHazard.class, h -> h.kind() == SunKingHazard.WHIRL) < (lvl >= 5 ? 3 : 2))
            SunKingHazard.place(level, this, SunKingHazard.WHIRL, arenaSpot(3, 6));
    }

    /** One of the moves his level knows, weighted by where his target stands. */
    private void choose(ServerLevel level, LivingEntity t) {
        int lvl = ritualLevel();
        double d = distanceTo(t);
        List<Integer> bag = new ArrayList<>();
        if (d <= burstRadius() + 1.5 || lvl == 1) for (int i = 0; i < (d <= burstRadius() ? 3 : 1); i++) bag.add(BURST_TELL);
        if (lvl >= 2) for (int i = 0; i < (d > 4 ? 3 : 1); i++) bag.add(SHARDS_TELL);
        if (lvl >= 2 && scarabIn <= 0 && count(SunKingScarab.class, s -> true) < 3 + 2 * lvl) bag.add(SUMMON);
        if (lvl >= 4 && mummyIn <= 0 && count(SunKingMummy.class, s -> true) < (lvl >= 5 ? 3 : 2)) bag.add(CALL);
        if (lvl >= 4 && burialIn <= 0) {
            bag.add(BURIAL_TELL);
            bag.add(BURIAL_TELL);
        }
        if (phase >= 3 && sunfallIn <= 0) for (int i = 0; i < 3; i++) bag.add(SUNFALL_LOCK);
        if (bag.isEmpty()) { // Level I and nobody in reach: he waits, sand trickling
            cooldown = 20;
            return;
        }
        begin(bag.get(random.nextInt(bag.size())), t);
    }

    /** Starts {@code action} at {@code t} (also from tests). */
    public void begin(int action, @Nullable LivingEntity t) {
        setAction(action);
        marked = t;
        cooldown = 54 - 6 * ritualLevel() + random.nextInt(20);
        if (!(level() instanceof ServerLevel level)) return;
        switch (action) {
            case BURST_TELL -> {
                playSound(SoundEvents.BREEZE_IDLE_GROUND, 2.0F, 0.5F);
                playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 1.5F, 0.6F);
            }
            case SHARDS_TELL -> {
                aim = null;
                playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2.0F, 0.6F);
                playSound(SoundEvents.BEACON_POWER_SELECT, 1.0F, 1.6F);
            }
            case SUMMON, CALL -> {
                summonAt.clear();
                int n = action == CALL ? (ritualLevel() >= 5 ? 3 : 2) - count(SunKingMummy.class, m -> true)
                        : Math.min(2 + ritualLevel() / 2, 3 + 2 * ritualLevel() - count(SunKingScarab.class, s -> true));
                for (int i = 0; i < Math.max(1, n); i++) summonAt.add(action == CALL ? arenaSpot(4, 6.5) : nearSpot(1.8, 3.5));
                playSound(action == CALL ? SoundEvents.EVOKER_PREPARE_SUMMON : SoundEvents.SAND_IDLE, 2.0F, 0.6F);
                if (action == CALL) mummyIn = 600;
                else scarabIn = 300;
            }
            case BURIAL_TELL -> {
                spot = t != null ? t.position() : position();
                burialIn = 220;
                playSound(SoundEvents.SAND_IDLE, 2.0F, 0.4F);
                playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 1.0F, 0.5F);
            }
            case SUNFALL_LOCK -> {
                Vec3 to = t != null ? position().subtract(t.position()).multiply(1, 0, 1) : Vec3.ZERO;
                Vec3 dir = to.lengthSqr() < 0.01 ? new Vec3(0, 0, -1) : to.normalize();
                spot = t != null ? t.position().add(dir.scale(2.2)) : position();
                lockTicks = foes(position(), RANGE).size() <= 1 ? SUNFALL_LOCK_SOLO : SUNFALL_LOCK_TICKS;
                sunfallIn = 220;
                playSound(SoundEvents.BEACON_ACTIVATE, 3.0F, 0.6F);
            }
            case ROAR -> {
                playSound(SoundEvents.RAVAGER_ROAR, 3.0F, 0.6F);
                playSound(SoundEvents.HUSK_AMBIENT, 3.0F, 0.4F);
            }
            default -> {}
        }
    }

    private void act(ServerLevel level, @Nullable LivingEntity t) {
        int a = action(), n = actionTicks++;
        int lvl = ritualLevel();
        float s = sizeFor(lvl);
        switch (a) {
            case BURST_TELL -> { // sand streams in from the edge of his reach, which a ring of dust marks
                double r = burstRadius();
                if (n % 2 == 0) for (int i = 0; i < 14; i++) {
                    double ang = random.nextDouble() * Mth.TWO_PI, rr = r * (0.7 + 0.3 * random.nextDouble());
                    Vec3 from = position().add(Math.cos(ang) * rr, 0.2 + random.nextDouble() * 0.6, Math.sin(ang) * rr);
                    Vec3 v = position().add(0, s, 0).subtract(from).scale(0.09);
                    level.sendParticles(SAND_BITS, from.x, from.y, from.z, 0, v.x, v.y + 0.25, v.z, 1);
                }
                if (n % 4 == 0) ring(level, position(), r, 40, SunKingHazard.SAND_DARK);
                if (n >= BURST_TELL_TICKS) {
                    burst(level);
                    setAction(BURST);
                }
            }
            case SHARDS_TELL -> {
                Vec3 hand = hand();
                level.sendParticles(GOLD, hand.x, hand.y, hand.z, 3, 0.12, 0.12, 0.12, 0);
                if (n % 3 == 0) level.sendParticles(ParticleTypes.END_ROD, hand.x, hand.y, hand.z, 1, 0.05, 0.05, 0.05, 0.01);
                if (n >= SHARDS_TELL_TICKS) {
                    aim = t != null ? t.getEyePosition().add(0, -0.4, 0) : hand.add(getLookAngle().scale(8));
                    setAction(SHARDS);
                }
            }
            case SHARDS -> {
                if (n == 0 || n == 7) volley(level, n == 7);
                if (n >= SHARDS_TICKS) setAction(IDLE);
            }
            case SUMMON, CALL -> {
                for (Vec3 at : summonAt) {
                    if (n % 2 == 0) level.sendParticles(SAND_BITS, at.x, at.y + 0.1, at.z, 4, 0.3, 0.05, 0.3, 0.12);
                    if (a == CALL && n % 3 == 0) level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState()),
                            at.x, at.y + 2.2, at.z, 3, 0.3, 0.1, 0.3, 0);
                }
                if (n >= SUMMON_TICKS) {
                    for (Vec3 at : summonAt) summon(level, at, a == CALL, t);
                    setAction(IDLE);
                }
            }
            case BURIAL_TELL -> {
                Vec3 at = spot != null ? spot : position();
                if (n % 2 == 0) ring(level, at, BURIAL_RADIUS, 22, EMBER);
                if (n % 3 == 0) level.sendParticles(SAND_BITS, at.x, at.y + 0.1, at.z, 5, 0.6, 0.02, 0.6, 0.05);
                if (n >= BURIAL_TELL_TICKS) {
                    LivingEntity who = marked;
                    if (who != null && fair(who) && Math.hypot(who.getX() - at.x, who.getZ() - at.z) <= BURIAL_RADIUS + 0.1 && Math.abs(who.getY() - at.y) < 2)
                        SunKingHazard.bury(level, this, who, foes(position(), RANGE).size() > 1);
                    else level.sendParticles(SAND_BITS, at.x, at.y + 0.3, at.z, 40, 0.6, 0.3, 0.6, 0.2);
                    setAction(IDLE);
                }
            }
            case SUNFALL_LOCK -> { // a thin thread of light finds them, and the spot in front of them glows
                LivingEntity who = marked;
                if (who == null || !fair(who)) {
                    setAction(IDLE);
                    return;
                }
                if (n % 3 == 0) beam(level, who, false);
                if (n % 2 == 0 && spot != null) ring(level, spot, SPOT_RADIUS, 16, GOLD);
                if (n >= lockTicks) {
                    setAction(SUNFALL);
                    playSound(SoundEvents.WARDEN_SONIC_CHARGE, 2.5F, 1.4F);
                }
            }
            case SUNFALL -> {
                LivingEntity who = marked;
                if (who == null || !fair(who) || n >= SUNFALL_TICKS) {
                    setAction(IDLE);
                    return;
                }
                if (n % 2 == 0) beam(level, who, true);
                if (n % 2 == 0 && spot != null) ring(level, spot, SPOT_RADIUS, 16, WHITE_GOLD);
                if (n % 10 == 5) sunfallPulse(level, who);
            }
            case ROAR -> {
                if (n % 4 == 0) ring(level, position(), 1.5 + n * 0.2, 36, SunKingHazard.SAND);
                if (n >= ROAR_TICKS) {
                    phase++;
                    if (phase == 2) {
                        for (int i = 0; i < 4; i++) SunKingHazard.place(level, this, SunKingHazard.DUNE, arenaSpot(2.5, 6));
                        for (int i = 0; i < 2; i++) SunKingHazard.place(level, this, SunKingHazard.WHIRL, arenaSpot(3, 6));
                    }
                    if (phase == 3) playSound(SoundEvents.BEACON_ACTIVATE, 3.0F, 1.2F);
                    setAction(IDLE);
                }
            }
            default -> {
                if (n >= duration(a)) setAction(IDLE);
            }
        }
    }

    double burstRadius() {
        return 5 + 0.5 * ritualLevel();
    }

    /** Sand Burst: everyone within the ring is struck and thrown outwards. */
    void burst(ServerLevel level) {
        double r = burstRadius();
        float damage = 3 + 1.5F * ritualLevel();
        for (LivingEntity e : foes(position(), r + 1)) {
            Vec3 away = e.position().subtract(position()).multiply(1, 0, 1);
            if (away.length() > r) continue;
            Vec3 dir = away.lengthSqr() < 1e-4 ? getLookAngle().multiply(1, 0, 1).normalize() : away.normalize();
            e.hurtServer(level, damageSources().mobAttack(this), damage);
            e.setDeltaMovement(dir.x * 1.5, 0.55, dir.z * 1.5);
            e.syncVelocity = true; // players move themselves: send them the push
        }
        level.sendParticles(SAND_BITS, getX(), getY() + 0.6, getZ(), 220, r / 3, 0.3, r / 3, 0.35);
        level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 1, getZ(), 4, 1.0, 0.4, 1.0, 0);
        for (int i = 1; i <= 3; i++) ring(level, position(), r * i / 3, 30, SunKingHazard.SAND);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 0.55F);
        playSound(SoundEvents.SAND_BREAK, 2.0F, 0.5F);
    }

    /** Glass Shards: a fan from his right hand at where the target stood when the glow went out. */
    private void volley(ServerLevel level, boolean second) {
        Vec3 from = hand();
        Vec3 to = (aim != null ? aim : from.add(getLookAngle().scale(8))).subtract(from);
        int n = ritualLevel() >= 4 ? 7 : 5;
        float spread = 56 * Mth.DEG_TO_RAD, shift = second ? spread / (n - 1) / 2 : 0;
        for (int i = 0; i < n; i++) {
            Vec3 dir = to.yRot(-spread / 2 + spread * i / (n - 1) + shift);
            SunKingShard shard = new SunKingShard(level, this, 2 + ritualLevel());
            shard.setPos(from.x, from.y, from.z);
            shard.addTag(ADD_TAG);
            shard.shoot(dir.x, dir.y, dir.z, 1.15F, 0);
            level.addFreshEntity(shard);
        }
        playSound(SoundEvents.GLASS_BREAK, 1.5F, 0.7F);
        playSound(SoundEvents.BLAZE_SHOOT, 0.8F, 1.5F);
    }

    private void summon(ServerLevel level, Vec3 at, boolean mummy, @Nullable LivingEntity t) {
        Mob m = (mummy ? SunKingEntities.MUMMY.get() : SunKingEntities.SCARAB.get()).create(level, EntitySpawnReason.MOB_SUMMONED);
        if (m == null) return;
        m.snapTo(at.x, at.y, at.z, random.nextFloat() * 360, 0);
        m.addTag(ADD_TAG);
        m.addTag(Ritual.MOB_TAG); // no drops, as the waves
        m.setPersistenceRequired();
        if (t != null) m.setTarget(t);
        level.addFreshEntity(m);
        level.sendParticles(SAND_BITS, at.x, at.y + 0.5, at.z, mummy ? 40 : 12, 0.3, 0.4, 0.3, 0.15);
        if (mummy) level.playSound(null, at.x, at.y, at.z, SoundEvents.HUSK_AMBIENT, SoundSource.HOSTILE, 1.5F, 0.6F);
    }

    /** Sunfall: anyone on the spot (a helper, or the target itself) halves the target's burn; each helper there takes the other half. */
    private void sunfallPulse(ServerLevel level, LivingEntity who) {
        float d = 5;
        List<LivingEntity> on = spot == null ? List.of() : foes(spot, SPOT_RADIUS + 1).stream()
                .filter(e -> Math.hypot(e.getX() - spot.x, e.getZ() - spot.z) <= SPOT_RADIUS && Math.abs(e.getY() - spot.y) < 2).toList();
        if (!on.isEmpty()) {
            who.hurtServer(level, damageSources().indirectMagic(this, this), d / 2);
            for (LivingEntity e : on) if (e != who) e.hurtServer(level, damageSources().indirectMagic(this, this), d / 2);
        } else {
            who.hurtServer(level, damageSources().indirectMagic(this, this), d);
            who.igniteForSeconds(2);
        }
        playSound(SoundEvents.FIRECHARGE_USE, 1.2F, 0.7F);
    }

    private void beam(ServerLevel level, LivingEntity who, boolean full) {
        for (double y = 0; y < 12; y += full ? 0.4 : 0.9)
            level.sendParticles(full ? WHITE_GOLD : GOLD, who.getX(), who.getY() + y, who.getZ(), 1, full ? 0.12 : 0.02, 0.1, full ? 0.12 : 0.02, 0);
        if (full) level.sendParticles(ParticleTypes.FLAME, who.getX(), who.getY() + 0.2, who.getZ(), 3, 0.3, 0.1, 0.3, 0.02);
    }

    private static void ring(ServerLevel level, Vec3 at, double r, int n, ParticleOptions p) {
        for (int i = 0; i < n; i++) {
            double a = Mth.TWO_PI * i / n;
            level.sendParticles(p, at.x + Math.cos(a) * r, at.y + 0.15, at.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    /** Where his right hand is (Glass Shards' glow and fan). */
    Vec3 hand() {
        float s = sizeFor(ritualLevel()), yaw = yBodyRot * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw)), fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        return position().add(right.scale(0.55 * s)).add(fwd.scale(0.2 * s)).add(0, 1.75 * s, 0);
    }

    private Vec3 arenaSpot(double min, double max) {
        double a = random.nextDouble() * Mth.TWO_PI, r = min + random.nextDouble() * (max - min);
        Vec3 h = home();
        return new Vec3(h.x + Math.cos(a) * r, h.y, h.z + Math.sin(a) * r);
    }

    private Vec3 nearSpot(double min, double max) {
        double a = random.nextDouble() * Mth.TWO_PI, r = min + random.nextDouble() * (max - min);
        return new Vec3(getX() + Math.cos(a) * r, getY(), getZ() + Math.sin(a) * r);
    }

    private <T extends Entity> int count(Class<T> type, java.util.function.Predicate<T> test) {
        return level().getEntitiesOfClass(type, getBoundingBox().inflate(48), e -> e.isAlive() && isHis(e) && test.test(e)).size();
    }

    /** All he brought goes with him. */
    private void clearAdds() {
        if (!(level() instanceof ServerLevel level)) return;
        for (Entity e : level.getEntities((Entity) null, getBoundingBox().inflate(48), SunScouredKing::isHis)) {
            if (e instanceof LivingEntity) level.sendParticles(SAND_BITS, e.getX(), e.getY() + 0.4, e.getZ(), 12, 0.3, 0.3, 0.3, 0.1);
            e.discard();
        }
    }

    // ---- the rest of being a boss

    @Override
    public void tick() {
        super.tick();
        int lvl = ritualLevel();
        if (!level().isClientSide()) {
            if (lvl == 1) { // sealed: undo any turn the move control or a shared goal made this tick
                setYRot(homeYaw());
                yBodyRot = homeYaw();
            }
            return;
        }
        float s = sizeFor(lvl);
        if (lvl >= 5 && tickCount % 2 == 0) { // the true form sheds light
            double a = random.nextDouble() * Mth.TWO_PI;
            level().addParticle(ParticleTypes.END_ROD, getX() + Math.cos(a) * 0.9 * s, getY() + random.nextDouble() * 2 * s, getZ() + Math.sin(a) * 0.9 * s, 0, 0.02, 0);
        }
        if (tickCount % 5 == 0) // sand trickles from the wrappings
            level().addParticle(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState()),
                    getX() + (random.nextDouble() - 0.5) * 0.8 * s, getY() + random.nextDouble() * 1.6 * s, getZ() + (random.nextDouble() - 0.5) * 0.8 * s, 0, 0, 0);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.DROWN) || source.is(DamageTypes.CRAMMING)) return false;
        Entity by = source.getEntity();
        if (by != null && (by == this || isHis(by)) || source.getDirectEntity() != null && isHis(source.getDirectEntity())) return false;
        return super.hurtServer(level, source, damage);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        clearAdds();
        if (level() instanceof ServerLevel level) {
            level.sendParticles(SAND_BITS, getX(), getY() + 1, getZ(), 300, 1.2, 1.5, 1.2, 0.25);
            level.sendParticles(GOLD, getX(), getY() + 1.5, getZ(), 80, 1.0, 1.5, 1.0, 0);
            playSound(SoundEvents.SAND_BREAK, 3.0F, 0.4F);
            playSound(SoundEvents.BEACON_DEACTIVATE, 2.0F, 0.6F);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason.shouldDestroy()) clearAdds();
        super.remove(reason);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (!entityTags().contains(Ritual.BOSS_TAG)) bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public int getMaxHeadYRot() {
        return 40;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.HUSK_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.HUSK_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.HUSK_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.5F + random.nextFloat() * 0.1F;
    }

    @Override
    protected float getSoundVolume() {
        return 2.0F;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("RitualLevel", ritualLevel());
        out.putInt("Phase", phase);
        out.putFloat("HomeYaw", homeYaw());
        out.putBoolean("HealthSet", healthSet);
        out.storeNullable("Home", Vec3.CODEC, home);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        setRitualLevel(in.getIntOr("RitualLevel", 1));
        phase = in.getIntOr("Phase", 1);
        entityData.set(HOME_YAW, in.getFloatOr("HomeYaw", getYRot()));
        healthSet = in.getBooleanOr("HealthSet", false);
        home = in.read("Home", Vec3.CODEC).orElse(null);
        if (hasCustomName()) bossEvent.setName(getDisplayName());
    }
}
