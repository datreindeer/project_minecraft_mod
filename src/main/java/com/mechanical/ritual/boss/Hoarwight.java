package com.mechanical.ritual.boss;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.mechanical.ritual.Ritual;
import com.mechanical.ritual.RitualBlocks;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.skeleton.Stray;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The Hoarwight, the Cold ritual boss (docs/ritual-circles-plan.md, Boss details > Cold): a frozen dead king. The same
 * figure on every level, grown (form B): its ritual level (1-5) sets its size, its moves and its look. Every move has a
 * tell and can be dodged by moving:
 * <ul>
 * <li>I: <b>Ice Spikes</b>: the floor turns white under its prey for {@link #SPIKE_TELL} ticks, then spikes burst up there
 * (damage, slow). Chained to the floor: it never moves (I-III).</li>
 * <li>II: + <b>Frost Breath</b> (the ice heart in its chest glows while it winds up, then a cone along the locked line) and
 * two <b>Frost Draugr</b> (named Strays) called up out of the snow.</li>
 * <li>III: phase 2 at half health: the floor round it turns to slippery ice for the rest of the fight, and <b>Ice Walls</b>
 * close part of the arena (packed ice that melts after 10 s). Spikes come up under every player near it.</li>
 * <li>IV: awakened, the chains broken: it walks, and <b>Shatter Leap</b>s (crouches, the landing ring shows on the floor,
 * leaps, a shockwave where it lands).</li>
 * <li>V: true form, larger and lit from within; a 3rd phase under {@link #PHASE3} of its health: <b>Whiteout</b>, a
 * blizzard that slows, blinds and freezes everyone who does not stand within 3 blocks of another player or of a glowing
 * rune it marks on the floor (two runes; alone one rune is enough, but the window is shorter).</li>
 * </ul>
 * Blocks it changes (ice floor, walls, runes) are kept with what they replaced and put back when they melt, when it dies
 * or is removed. Immune to cold. Drops nothing: the rewards come from the Ritual Cache. A boss bar of its own only when
 * not a ritual's boss (the altar shows that one). Drawn by client.ritual.boss.HoarwightClient.
 */
public class Hoarwight extends Monster {
    public static final int IDLE = 0, SPIKES = 1, BREATH_WIND = 2, BREATH = 3, SUMMON = 4, WALL = 5, CROUCH = 6, LEAP = 7, ROAR = 8, WHITEOUT = 9;
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(Hoarwight.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(Hoarwight.class, EntityDataSerializers.INT);
    static final float[] SCALE = {1.3F, 1.55F, 1.8F, 2.05F, 2.3F};
    public static final int SPIKE_TELL = 24, BREATH_TELL = 30, BREATH_TIME = 30, SUMMON_TIME = 30, WALL_TELL = 20, CROUCH_TIME = 25,
            ROAR_TIME = 40, WHITEOUT_TELL = 50, LEAP_MAX = 50, WALL_MELT = 200;
    static final double SPIKE_RADIUS = 1.4, WALL_RADIUS = 5.5, RUNE_SAFE = 3, HUNT = 32;
    static final float PHASE2 = 0.5F, PHASE3 = 0.3F;
    public static final String ADD_TAG = "mechanical_hoarwight_add";
    private static final DustParticleOptions WHITE = new DustParticleOptions(0xF4FAFF, 1.8F), RUNE = new DustParticleOptions(0x6CC8FF, 1.2F);
    private static final BlockParticleOption ICE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState());
    public static final int BLEND = 6;

    /** A block it changed: what stood there, and in how many ticks it melts back (-1: when the fight ends). */
    record Temp(BlockPos pos, BlockState was, int left) {
        static final Codec<Temp> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("pos").forGetter(Temp::pos),
                BlockState.CODEC.fieldOf("was").forGetter(Temp::was), Codec.INT.fieldOf("left").forGetter(Temp::left)).apply(i, Temp::new));
    }

    private final ServerBossEvent bossEvent = new ServerBossEvent(getUUID(), Component.translatable("entity.mechanical.hoarwight"),
            BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);
    private final Map<BlockPos, Temp> temps = new LinkedHashMap<>();
    private int phase = 1, actionTicks, cooldown = 60, summonIn = 100, wallIn, whiteoutIn, whiteoutLeft;
    private @Nullable Vec3 home, aim;
    private final List<Vec3> spots = new ArrayList<>();
    private final List<BlockPos> runes = new ArrayList<>();

    // client: the blend between poses
    private int lastAction, actionStart = -100;

    public Hoarwight(EntityType<? extends Hoarwight> type, Level level) {
        super(type, level);
        xpReward = 0;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, Ritual.bossHealth(1, 1)).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.ARMOR, 6).add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.FOLLOW_RANGE, HUNT)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.STEP_HEIGHT, 1.0);
    }

    /**
     * The boss of a Cold ritual: level {@code level} (1-5), its health by {@link Ritual#bossHealth}. Already in the level
     * (with {@link Ritual#BOSS_TAG}, so it shows no boss bar of its own); null if the level refused it.
     */
    public static @Nullable LivingEntity spawnForRitual(ServerLevel level, Vec3 pos, int ritualLevel, int participants) {
        return spawn(level, pos, ritualLevel, participants, true);
    }

    static @Nullable Hoarwight spawn(ServerLevel level, Vec3 pos, int ritualLevel, int participants, boolean ritual) {
        Hoarwight h = HoarwightBoss.HOARWIGHT.get().create(level, EntitySpawnReason.EVENT);
        if (h == null) return null;
        h.setup(ritualLevel, participants);
        if (ritual) h.addTag(Ritual.BOSS_TAG);
        h.snapTo(pos.x, pos.y, pos.z, level.getRandom().nextFloat() * 360, 0);
        if (!level.addFreshEntity(h)) return null;
        h.cry(SoundEvents.WITHER_SPAWN, 2, 0.5F);
        return h;
    }

    /** Level, size, health and speed for a fight of {@code participants}. */
    public void setup(int ritualLevel, int participants) {
        entityData.set(LEVEL, Mth.clamp(ritualLevel, 1, Ritual.LEVELS));
        float hp = Ritual.bossHealth(ritualLevel(), participants);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        setHealth(hp);
        getAttribute(Attributes.ARMOR).setBaseValue(4 + 2 * ritualLevel());
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(chained() ? 0 : 0.2 + 0.03 * ritualLevel());
        refreshDimensions();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LEVEL, 1);
        data.define(ACTION, IDLE);
    }

    public int ritualLevel() {
        return entityData.get(LEVEL);
    }

    /** Levels I-III: bound by chains to the floor. */
    public boolean chained() {
        return ritualLevel() < 4;
    }

    public int action() {
        return entityData.get(ACTION);
    }

    public int phase() {
        return phase;
    }

    void setAction(int action) {
        entityData.set(ACTION, action);
        actionTicks = 0;
    }

    /** Its size comes from its level, never from the scale attribute (the altar's generic one included). */
    @Override
    protected float sanitizeScale(float scale) {
        return SCALE[Mth.clamp(ritualLevel(), 1, Ritual.LEVELS) - 1];
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (LEVEL.equals(key)) refreshDimensions();
        if (ACTION.equals(key) && level().isClientSide()) actionStart = tickCount;
    }

    // ------------------------------------------------------------------ the fight

    private static boolean prey(LivingEntity e) {
        return e.isAlive() && !(e instanceof Enemy) && !(e instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    private List<LivingEntity> preyNear(Vec3 at, double r) {
        return level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(r, 3, r),
                e -> e != this && prey(e) && e.position().distanceToSqr(at.x, e.getY(), at.z) <= r * r);
    }

    private List<Player> playersNear(double r) {
        Vec3 c = home != null ? home : position();
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(r), p -> prey(p) && p.position().distanceToSqr(c) <= r * r);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (home == null) home = Ritual.middle(this);
        bossEvent.setProgress(getHealth() / getMaxHealth());
        melt(level);
        LivingEntity target = getTarget();
        if (target != null && (!prey(target) || distanceToSqr(target) > HUNT * HUNT * 2)) setTarget(target = null);
        if (target == null && tickCount % 10 == 0 && level.getNearestPlayer(this, HUNT) instanceof Player p && prey(p)) setTarget(target = p);
        if (chained()) {
            getNavigation().stop();
            setDeltaMovement(0, getDeltaMovement().y, 0);
        }
        summonIn--;
        wallIn--;
        whiteoutIn--;
        if (action() != ROAR && action() != LEAP && nextPhase()) {
            setAction(ROAR);
            cry(SoundEvents.RAVAGER_ROAR, 3, 0.5F);
            for (Player p : playersNear(24)) if (p instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.mechanical.hoarwight.wakes"));
        }
        actionTicks++;
        switch (action()) {
            case SPIKES -> spikes(level);
            case BREATH_WIND, BREATH -> breath(level);
            case SUMMON -> summon(level, target);
            case WALL -> wall(level);
            case CROUCH -> crouch(level, target);
            case LEAP -> leap(level);
            case ROAR -> roar(level);
            case WHITEOUT -> whiteout(level);
            default -> idle(level, target);
        }
    }

    private boolean nextPhase() {
        float hp = getHealth() / getMaxHealth();
        if (phase == 1 && ritualLevel() >= 3 && hp <= PHASE2) {
            phase = 2;
            return true;
        }
        if (phase == 2 && ritualLevel() >= 5 && hp <= PHASE3) {
            phase = 3;
            return true;
        }
        return false;
    }

    private void idle(ServerLevel level, @Nullable LivingEntity target) {
        if (target == null) return;
        getLookControl().setLookAt(target, 30, 30);
        double d = distanceTo(target);
        if (!chained()) {
            if (d > 4 && tickCount % 10 == 0) getNavigation().moveTo(target, 1.0);
            else if (d <= 3) getNavigation().stop();
        }
        if (--cooldown > 0) return;
        getNavigation().stop();
        int lv = ritualLevel();
        if (phase >= 3 && whiteoutIn <= 0) startWhiteout(level);
        else if (lv >= 2 && summonIn <= 0 && adds().size() < 2) startSummon();
        else if (phase >= 2 && wallIn <= 0) startWall(target);
        else {
            List<Integer> moves = new ArrayList<>(List.of(SPIKES));
            if (lv >= 2 && d < breathRange()) moves.add(BREATH_WIND);
            if (lv >= 4 && d > 4) moves.add(CROUCH);
            int m = moves.get(getRandom().nextInt(moves.size()));
            if (m == SPIKES) startSpikes(target);
            else if (m == BREATH_WIND) startBreath(target);
            else startLeap(target);
        }
    }

    private void rest() {
        cooldown = Math.max(20, 70 - 8 * ritualLevel() - (phase - 1) * 10);
        setAction(IDLE);
    }

    private void face(Vec3 at) {
        double dx = at.x - getX(), dz = at.z - getZ();
        if (dx * dx + dz * dz < 1.0E-4) return;
        setYRot((float) Math.toDegrees(Math.atan2(dz, dx)) - 90);
        yBodyRot = yHeadRot = getYRot();
    }

    // ---- Ice Spikes

    /** The floor turns white under its prey (from level III under every player near it as well). */
    public void startSpikes(LivingEntity target) {
        spots.clear();
        spots.add(target.position());
        if (ritualLevel() >= 3) for (Player p : playersNear(24)) if (p != target && spots.size() < 5) spots.add(p.position());
        setAction(SPIKES);
        cry(SoundEvents.POWDER_SNOW_BREAK, 2, 0.5F);
    }

    private void spikes(ServerLevel level) {
        if (!spots.isEmpty()) face(spots.get(0));
        if (actionTicks < SPIKE_TELL) {
            if (actionTicks % 2 == 0) for (Vec3 s : spots) {
                level.sendParticles(WHITE, s.x, s.y + 0.08, s.z, 14, SPIKE_RADIUS * 0.5, 0.02, SPIKE_RADIUS * 0.5, 0);
                level.sendParticles(ParticleTypes.SNOWFLAKE, s.x, s.y + 0.2, s.z, 3, SPIKE_RADIUS * 0.5, 0.05, SPIKE_RADIUS * 0.5, 0.01);
            }
            return;
        }
        float damage = 5 + 1.5F * ritualLevel();
        for (Vec3 s : spots) {
            for (LivingEntity e : preyNear(s, SPIKE_RADIUS)) {
                if (Math.abs(e.getY() - s.y) > 1.5) continue;
                if (e.hurtServer(level, damageSources().mobAttack(this), damage)) {
                    e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
                    e.setTicksFrozen(Math.max(e.getTicksFrozen(), 160));
                    e.push(0, 0.45, 0);
                    e.syncVelocity = true;
                }
            }
            level.sendParticles(ICE, s.x, s.y + 0.5, s.z, 50, SPIKE_RADIUS * 0.4, 0.6, SPIKE_RADIUS * 0.4, 0.2);
            for (int i = 0; i < 5; i++) // the spikes: shards flung straight up in five columns
                level.sendParticles(ParticleTypes.SNOWFLAKE, true, false, s.x + Mth.cos(i * 1.256F) * 0.7, s.y + 0.1, s.z + Mth.sin(i * 1.256F) * 0.7,
                        8, 0.05, 0.9, 0.05, 0.02);
            level.playSound(null, s.x, s.y, s.z, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.6F, 0.6F);
            level.playSound(null, s.x, s.y, s.z, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1.6F, 0.5F);
        }
        rest();
    }

    // ---- Frost Breath

    double breathRange() {
        return 5 + ritualLevel();
    }

    public void startBreath(LivingEntity target) {
        aim = target.position();
        setAction(BREATH_WIND);
        cry(SoundEvents.WARDEN_SONIC_CHARGE, 1.5F, 1.4F);
    }

    private Vec3 mouth() {
        return position().add(0, getBbHeight() * 0.78, 0).add(Vec3.directionFromRotation(0, getYRot()).scale(getBbWidth() * 0.5));
    }

    private void breath(ServerLevel level) {
        if (action() == BREATH_WIND) { // turning to its prey until the last few ticks, the chest glowing (client)
            if (getTarget() != null && actionTicks < BREATH_TELL - 8) aim = getTarget().position();
            if (aim != null) face(aim);
            if (actionTicks % 3 == 0) {
                Vec3 m = mouth();
                level.sendParticles(ParticleTypes.SNOWFLAKE, m.x, m.y, m.z, 4, 0.3, 0.3, 0.3, 0.01);
            }
            if (actionTicks >= BREATH_TELL) {
                setAction(BREATH);
                cry(SoundEvents.SNOW_GOLEM_SHOOT, 3, 0.4F);
            }
            return;
        }
        if (aim == null) {
            rest();
            return;
        }
        Vec3 m = mouth(), dir = new Vec3(aim.x - m.x, 0, aim.z - m.z).normalize();
        double range = breathRange();
        for (int i = 0; i < 6; i++) {
            Vec3 v = dir.yRot((getRandom().nextFloat() - 0.5F) * 1.0F).scale(0.6 + getRandom().nextFloat() * 0.4);
            level.sendParticles(ParticleTypes.SNOWFLAKE, m.x, m.y - 0.3, m.z, 0, v.x, -0.08, v.z, 1.0);
        }
        if (actionTicks % 4 == 0) {
            for (LivingEntity e : preyNear(position(), range)) if (inCone(e.position(), dir)) {
                if (e.hurtServer(level, damageSources().mobAttack(this), 1.5F + 0.5F * ritualLevel())) {
                    e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1));
                    e.setTicksFrozen(Math.min(e.getTicksRequiredToFreeze() + 100, e.getTicksFrozen() + 40));
                }
            }
            if (actionTicks % 8 == 0) cry(SoundEvents.POWDER_SNOW_BREAK, 2, 0.4F);
        }
        if (actionTicks >= BREATH_TIME) rest();
    }

    /** Within the breath: a cone of 30 degrees each way from where it was locked, as far as its range. */
    boolean inCone(Vec3 at, Vec3 dir) {
        Vec3 to = new Vec3(at.x - getX(), 0, at.z - getZ());
        double d = to.length();
        return d <= breathRange() && (d < 1.5 || to.normalize().dot(dir) >= Math.cos(Math.toRadians(30)));
    }

    // ---- Frost Draugr

    List<Stray> adds() {
        return level().getEntitiesOfClass(Stray.class, getBoundingBox().inflate(32), s -> s.isAlive() && s.entityTags().contains(ADD_TAG));
    }

    private void startSummon() {
        spots.clear();
        for (int s = -1; s <= 1; s += 2) {
            Vec3 side = Vec3.directionFromRotation(0, getYRot() + 90 * s).scale(3 + getBbWidth() * 0.5);
            spots.add(position().add(side));
        }
        setAction(SUMMON);
        cry(SoundEvents.WITHER_SKELETON_AMBIENT, 2, 0.5F);
    }

    private void summon(ServerLevel level, @Nullable LivingEntity target) {
        for (Vec3 s : spots) level.sendParticles(ParticleTypes.SNOWFLAKE, s.x, s.y + 0.6, s.z, 6, 0.3, 0.6, 0.3, 0.02);
        if (actionTicks < SUMMON_TIME) return;
        for (Vec3 s : spots) {
            Stray d = EntityTypes.STRAY.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (d == null) continue;
            d.snapTo(s.x, s.y, s.z, getYRot(), 0);
            d.finalizeSpawn(level, level.getCurrentDifficultyAt(d.blockPosition()), EntitySpawnReason.MOB_SUMMONED, null);
            d.setCustomName(Component.translatable("entity.mechanical.frost_draugr"));
            d.addTag(ADD_TAG);
            d.addTag(Ritual.MOB_TAG); // drops nothing
            d.setPersistenceRequired();
            if (target != null) d.setTarget(target);
            level.addFreshEntity(d);
            level.sendParticles(ParticleTypes.POOF, s.x, s.y + 1, s.z, 20, 0.4, 0.8, 0.4, 0.03);
        }
        summonIn = 400;
        rest();
    }

    // ---- phases: the roar, the ice floor, Ice Walls

    private void roar(ServerLevel level) {
        if (actionTicks % 5 == 0) level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + getBbHeight() * 0.6, getZ(), 30, 2, 1, 2, 0.15);
        if (actionTicks < ROAR_TIME) return;
        if (phase == 2) {
            iceFloor(level);
            wallIn = 0;
        } else whiteoutIn = 0;
        cooldown = 10;
        setAction(IDLE);
    }

    /** The floor's top block at x, z near the arena's height, or null. */
    private @Nullable BlockPos floor(ServerLevel level, double x, double z) {
        int y0 = Mth.floor((home != null ? home : position()).y);
        for (int y = y0 + 1; y >= y0 - 3; y--) {
            BlockPos p = BlockPos.containing(x, y, z);
            BlockState s = level.getBlockState(p);
            if (!s.hasBlockEntity() && s.isCollisionShapeFullBlock(level, p) && level.getBlockState(p.above()).isAir()) return p;
        }
        return null;
    }

    /** Patches of slippery ice round it, for the rest of the fight. */
    void iceFloor(ServerLevel level) {
        Vec3 c = home != null ? home : position();
        for (int n = 0; n < 6; n++) {
            float a = n * Mth.TWO_PI / 6 + getRandom().nextFloat() * 0.6F;
            double r = 2.5 + getRandom().nextFloat() * 3;
            double px = c.x + Mth.cos(a) * r, pz = c.z + Mth.sin(a) * r;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) + Math.abs(dz) == 2 && getRandom().nextBoolean()) continue;
                BlockPos f = floor(level, px + dx, pz + dz);
                if (f != null) place(level, f, Blocks.BLUE_ICE.defaultBlockState(), -1);
            }
        }
        cry(SoundEvents.GLASS_BREAK, 2, 0.4F);
    }

    private void startWall(LivingEntity target) {
        spots.clear();
        Vec3 c = home != null ? home : position();
        double toward = Math.atan2(target.getZ() - c.z, target.getX() - c.x);
        double arc = Math.toRadians(100), step = 0.8 / WALL_RADIUS;
        for (double a = toward - arc / 2; a <= toward + arc / 2; a += step)
            spots.add(new Vec3(c.x + Math.cos(a) * WALL_RADIUS, c.y, c.z + Math.sin(a) * WALL_RADIUS));
        setAction(WALL);
        cry(SoundEvents.POWDER_SNOW_BREAK, 3, 0.3F);
    }

    private void wall(ServerLevel level) {
        if (actionTicks < WALL_TELL) {
            if (actionTicks % 3 == 0) for (Vec3 s : spots) level.sendParticles(ParticleTypes.SNOWFLAKE, s.x, s.y + 0.5, s.z, 2, 0.2, 0.5, 0.2, 0.01);
            return;
        }
        for (Vec3 s : spots) {
            BlockPos f = floor(level, s.x, s.z);
            if (f == null || !level.getEntities(this, new net.minecraft.world.phys.AABB(f.above()).expandTowards(0, 2, 0), e -> e instanceof LivingEntity).isEmpty())
                continue; // never shuts anyone inside the ice
            for (int y = 1; y <= 3; y++) {
                BlockPos p = f.above(y);
                if (level.getBlockState(p).isAir()) place(level, p, Blocks.PACKED_ICE.defaultBlockState(), WALL_MELT + getRandom().nextInt(20));
            }
            level.sendParticles(ICE, s.x, f.getY() + 2, s.z, 8, 0.3, 1, 0.3, 0.1);
        }
        cry(SoundEvents.GLASS_BREAK, 3, 0.5F);
        wallIn = 300;
        rest();
    }

    // ---- Shatter Leap

    public void startLeap(LivingEntity target) {
        aim = target.position();
        setAction(CROUCH);
        cry(SoundEvents.IRON_GOLEM_STEP, 3, 0.5F);
    }

    private void crouch(ServerLevel level, @Nullable LivingEntity target) {
        if (target != null && actionTicks < CROUCH_TIME - 6) aim = target.position();
        if (aim == null) {
            rest();
            return;
        }
        face(aim);
        if (actionTicks % 3 == 0) for (int i = 0; i < 16; i++) { // where it will land: a ring of frost on the floor
            float a = i * Mth.TWO_PI / 16;
            level.sendParticles(WHITE, aim.x + Mth.cos(a) * shockRadius(), aim.y + 0.1, aim.z + Mth.sin(a) * shockRadius(), 1, 0, 0, 0, 0);
        }
        if (actionTicks < CROUCH_TIME) return;
        Vec3 to = aim.subtract(position());
        double flat = Math.min(16, to.horizontalDistance());
        Vec3 h = flat < 1.0E-3 ? Vec3.ZERO : new Vec3(to.x, 0, to.z).normalize().scale(flat / 9.0);
        setDeltaMovement(h.x, 0.85, h.z);
        getNavigation().stop();
        setAction(LEAP);
        cry(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 2, 0.5F);
    }

    double shockRadius() {
        return 3.5;
    }

    private void leap(ServerLevel level) {
        if (aim != null && actionTicks < 20) { // keeps its push on the way (no friction in the air)
            Vec3 v = getDeltaMovement();
            Vec3 to = aim.subtract(position());
            if (to.horizontalDistance() > 0.8) setDeltaMovement(to.x / Math.max(1, 20 - actionTicks) * 0.9 + v.x * 0.1, v.y, to.z / Math.max(1, 20 - actionTicks) * 0.9 + v.z * 0.1);
            else setDeltaMovement(0, v.y, 0);
        }
        if (!(onGround() && actionTicks > 4) && actionTicks < LEAP_MAX) return;
        setDeltaMovement(0, getDeltaMovement().y, 0);
        double r = shockRadius();
        for (LivingEntity e : preyNear(position(), r)) {
            if (Math.abs(e.getY() - getY()) > 2) continue;
            if (e.hurtServer(level, damageSources().mobAttack(this), 6 + 2 * ritualLevel())) {
                Vec3 out = e.position().subtract(position()).multiply(1, 0, 1);
                out = out.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : out.normalize();
                e.push(out.x * 1.1, 0.45, out.z * 1.1);
                e.syncVelocity = true;
            }
        }
        BlockState under = level.getBlockState(blockPosition().below());
        if (!under.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, under), getX(), getY() + 0.2, getZ(), 80, r * 0.5, 0.2, r * 0.5, 0.15);
        level.sendParticles(ICE, getX(), getY() + 0.3, getZ(), 60, r * 0.5, 0.3, r * 0.5, 0.2);
        cry(SoundEvents.ANVIL_LAND, 2, 0.5F);
        cry(SoundEvents.GLASS_BREAK, 3, 0.5F);
        rest();
    }

    // ---- Whiteout

    void startWhiteout(ServerLevel level) {
        int players = playersNear(24).size();
        boolean solo = players <= 1;
        Vec3 c = home != null ? home : position();
        float a0 = getRandom().nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < (solo ? 1 : 2); i++) {
            float a = a0 + i * Mth.PI;
            BlockPos f = floor(level, c.x + Mth.cos(a) * 4.5, c.z + Mth.sin(a) * 4.5);
            if (f == null) f = floor(level, c.x + Mth.cos(a) * 2.5, c.z + Mth.sin(a) * 2.5);
            if (f != null) {
                place(level, f, RitualBlocks.RUNE_STONE.get().defaultBlockState().setValue(com.mechanical.ritual.RitualProps.GLOW, 1), -1); // in his ice-blue
                runes.add(f);
            }
        }
        whiteoutLeft = solo ? 120 : 200;
        setAction(WHITEOUT);
        cry(SoundEvents.ELDER_GUARDIAN_CURSE, 3, 0.6F);
        for (Player p : playersNear(24)) if (p instanceof ServerPlayer sp)
            sp.sendOverlayMessage(Component.translatable(solo ? "message.mechanical.hoarwight.whiteout_solo" : "message.mechanical.hoarwight.whiteout"));
    }

    /** Safe in the whiteout: within 3 blocks of a rune, or (with others in the fight) of another player. */
    boolean sheltered(Player p, List<Player> all) {
        for (BlockPos r : runes) if (p.position().distanceToSqr(Vec3.atBottomCenterOf(r.above())) <= RUNE_SAFE * RUNE_SAFE) return true;
        for (Player o : all) if (o != p && o.distanceToSqr(p) <= RUNE_SAFE * RUNE_SAFE) return true;
        return false;
    }

    private void whiteout(ServerLevel level) {
        if (actionTicks % 4 == 0) for (BlockPos r : runes) for (int i = 0; i < 20; i++) { // the shelter's edge
            float a = i * Mth.TWO_PI / 20;
            level.sendParticles(RUNE, r.getX() + 0.5 + Mth.cos(a) * RUNE_SAFE, r.getY() + 1.1, r.getZ() + 0.5 + Mth.sin(a) * RUNE_SAFE, 1, 0, 0, 0, 0);
        }
        Vec3 c = home != null ? home : position();
        int storm = actionTicks - WHITEOUT_TELL;
        level.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + 2, c.z, storm < 0 ? 8 : 40, 8, 2, 8, 0.25);
        if (storm < 0) return;
        if (storm % 20 == 0) {
            List<Player> all = playersNear(24);
            for (Player p : all) {
                if (sheltered(p, all)) continue;
                p.hurtServer(level, damageSources().freeze(), 2 + 0.6F * ritualLevel());
                p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 2));
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
                p.setTicksFrozen(Math.max(p.getTicksFrozen(), p.getTicksRequiredToFreeze()));
                level.sendParticles(ParticleTypes.SNOWFLAKE, p.getX(), p.getY() + 1, p.getZ(), 30, 0.6, 1, 0.6, 0.05);
            }
            cry(SoundEvents.POWDER_SNOW_BREAK, 3, 0.3F);
        }
        if (storm >= whiteoutLeft) endWhiteout(level);
    }

    private void endWhiteout(ServerLevel level) {
        for (BlockPos r : runes) restore(level, r);
        runes.clear();
        whiteoutIn = 500;
        rest();
    }

    // ------------------------------------------------------------------ blocks it changed

    private void place(ServerLevel level, BlockPos pos, BlockState state, int ticks) {
        Temp old = temps.get(pos);
        temps.put(pos.immutable(), new Temp(pos.immutable(), old != null ? old.was() : level.getBlockState(pos), ticks));
        level.setBlock(pos, state, 3);
    }

    private void restore(ServerLevel level, BlockPos pos) {
        Temp t = temps.remove(pos);
        if (t == null) return;
        if (level.isLoaded(pos)) level.setBlock(pos, t.was(), 3);
        level.sendParticles(ParticleTypes.SNOWFLAKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.02);
    }

    private void melt(ServerLevel level) {
        List<BlockPos> due = new ArrayList<>();
        temps.replaceAll((p, t) -> t.left() > 0 ? new Temp(p, t.was(), t.left() - 1) : t);
        for (Temp t : temps.values()) if (t.left() == 0) due.add(t.pos());
        if (!due.isEmpty()) level.playSound(null, due.get(0), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.6F, 1.4F);
        for (BlockPos p : due) restore(level, p);
    }

    /** Everything back as it was (death, removal). */
    void restoreAll() {
        if (!(level() instanceof ServerLevel level)) return;
        for (BlockPos p : new ArrayList<>(temps.keySet())) restore(level, p);
        runes.clear();
    }

    public int changedBlocks() {
        return temps.size();
    }

    // ------------------------------------------------------------------ the body

    @Override
    public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
        return source.is(DamageTypeTags.IS_FREEZING) || super.isInvulnerableTo(level, source);
    }

    @Override
    public boolean canFreeze() {
        return false;
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return !chained() && super.isPushable();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        restoreAll();
        for (Stray s : adds()) s.kill((ServerLevel) level());
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && reason.shouldDestroy()) restoreAll();
        super.remove(reason);
        bossEvent.removeAllPlayers();
    }

    /** A ritual's boss has the altar's bar; on its own (egg, command) it brings one. */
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
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("ritual_level", ritualLevel());
        out.putInt("phase", phase);
        if (home != null) out.store("home", Vec3.CODEC, home);
        out.store("changed", Temp.CODEC.listOf(), List.copyOf(temps.values()));
        out.store("runes", BlockPos.CODEC.listOf(), List.copyOf(runes));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(LEVEL, Mth.clamp(in.getIntOr("ritual_level", 1), 1, Ritual.LEVELS));
        phase = in.getIntOr("phase", 1);
        home = in.read("home", Vec3.CODEC).orElse(null);
        temps.clear();
        in.read("changed", Temp.CODEC.listOf()).ifPresent(l -> l.forEach(t -> temps.put(t.pos(), t)));
        runes.clear(); // a whiteout cut off by unloading is over: its runes melt at once
        in.read("runes", BlockPos.CODEC.listOf()).ifPresent(l -> l.forEach(r -> temps.computeIfPresent(r, (k, t) -> new Temp(k, t.was(), 1))));
        refreshDimensions();
    }

    private void cry(SoundEvent sound, float volume, float pitch) {
        if (!isSilent()) level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    // ------------------------------------------------------------------ client

    @Override
    public void tick() {
        super.tick();
        resetFallDistance();
        if (!level().isClientSide()) return;
        if (tickCount - actionStart >= BLEND) lastAction = action();
        if (ritualLevel() >= 5 && random.nextInt(3) == 0) // true form: frost smoking off it
            level().addParticle(ParticleTypes.SNOWFLAKE, getRandomX(0.8), getRandomY(), getRandomZ(0.8), 0, -0.02, 0);
        if (action() == BREATH_WIND && random.nextBoolean()) {
            Vec3 m = position().add(0, getBbHeight() * 0.6, 0).add(Vec3.directionFromRotation(0, yBodyRot).scale(getBbWidth() * 0.45));
            level().addParticle(ParticleTypes.SNOWFLAKE, m.x + random.nextGaussian() * 0.6, m.y + random.nextGaussian() * 0.6,
                    m.z + random.nextGaussian() * 0.6, (m.x - getX()) * -0.02, 0, (m.z - getZ()) * -0.02);
        }
    }

    /** The pose it comes from, until {@link #blend} reaches 1. */
    public int lastAction() {
        return lastAction;
    }

    public float blend(float partial) {
        return Mth.clamp((tickCount - actionStart + partial) / BLEND, 0, 1);
    }

    /** Ticks into the current action, on the client. */
    public float actionTime(float partial) {
        return tickCount - actionStart + partial;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160 * 160;
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.STRAY_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.STRAY_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.STRAY_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 2.0F;
    }

    @Override
    public float getVoicePitch() {
        return 0.4F + random.nextFloat() * 0.08F;
    }
}
