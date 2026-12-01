package com.mechanical.deepfolk;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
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
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Surt (docs/caves-upgrade-plan.md phase 4b): the fire giant, lord of the Muspels, on his throne in a burnt hall by the
 * Underworld's lava sea (worldgen SurtLair, one per region). He sits until a player comes within {@link #WAKE_RANGE} blocks
 * in sight (or hurts him), then rises and is fought with a boss bar. Every attack has a clear tell, a pose and a sound,
 * long enough to step aside:
 * <ul>
 * <li><b>Sweep</b> ({@link #SWEEP_WIND} ticks with the sword drawn back): a cut through everything in front of him within
 * {@link #SWEEP_REACH} blocks.</li>
 * <li><b>Fire Wave</b> ({@link #SLAM_WIND} ticks with the sword raised overhead, the line it will run along already
 * smouldering): the sword strikes the ground and a wave of fire runs {@link #WAVE_LENGTH} blocks along that line (fixed when
 * the wind-up starts: step off it).</li>
 * <li>At half health he roars, his sword bursts into flame ({@link #isFlaming}) and two Muspels climb out of the fire
 * (he can't be hurt during that roar). From then his sweeps set alight, he attacks more often, and adds the
 * <b>Flame Ring</b> ({@link #RING_WIND} ticks, the sword planted, a ring of smoke at {@link #RING_RADIUS} blocks): everyone
 * inside it is burnt and thrown out.</li>
 * </ul>
 * The fire attacks are fire damage (Fire Resistance helps; the sword's edge doesn't care). With nobody left he walks back to
 * his throne and sits again; his wounds stay. Persistent. Dying he leaves the Shard of Surt's Sword (loot entities/surt).
 */
public class Surt extends Monster {
    public static final double WAKE_RANGE = 16, SLEEP_RANGE = 48;
    static final double SWEEP_REACH = 5.5, RING_RADIUS = 7.0;
    static final int WAVE_LENGTH = 18;
    public static final int IDLE = 0, SWEEP_WIND = 1, SWEEP = 2, SLAM_WIND = 3, SLAM = 4, RING_WIND = 5, RING = 6, ROAR = 7, RISE = 8;
    /** Ticks each action lasts. */
    public static final int[] DURATION = {0, 18, 6, 26, 10, 30, 10, 44, 30};
    static final float WAVE_DAMAGE = 10, RING_DAMAGE = 12;

    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(Surt.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> AWAKE = SynchedEntityData.defineId(Surt.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FLAMING = SynchedEntityData.defineId(Surt.class, EntityDataSerializers.BOOLEAN);

    private final ServerBossEvent bossEvent = new ServerBossEvent(getUUID(), Component.translatable("entity.mechanical.surt"),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
    private int actionTicks, lonelyTicks;
    private float sweepCd = 20, slamCd = 60, ringCd = 80;
    private BlockPos throne, lair;
    private boolean settled;
    private Vec3 waveDir = Vec3.ZERO;
    private final List<int[]> waves = new ArrayList<>(); // [step] per running wave (one at a time in practice)
    private Vec3 waveFrom = Vec3.ZERO;
    private final Set<Integer> hit = new HashSet<>();
    /** Client: tickCount when the synced action last changed. */
    public int actionStart;

    public Surt(EntityType<? extends Surt> type, Level level) {
        super(type, level);
        xpReward = 300;
        setPersistenceRequired();
        setPathfindingMalus(PathType.LAVA, 0.0F);
        setPathfindingMalus(PathType.FIRE, 0.0F);
        setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 0.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 600.0).add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.ATTACK_DAMAGE, 20.0).add(Attributes.ATTACK_KNOCKBACK, 1.5).add(Attributes.ARMOR, 14.0)
                .add(Attributes.ARMOR_TOUGHNESS, 4.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, SLEEP_RANGE)
                .add(Attributes.STEP_HEIGHT, 1.6);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION, IDLE);
        builder.define(AWAKE, false);
        builder.define(FLAMING, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this)); // the rest is his own (customServerAiStep)
    }

    public int action() {
        return entityData.get(ACTION);
    }

    public boolean isAwake() {
        return entityData.get(AWAKE);
    }

    /** His second phase: the sword alight. */
    public boolean isFlaming() {
        return entityData.get(FLAMING);
    }

    /** Client: 0..1 through the current action, for the model. */
    public float actionProgress(float partialTicks) {
        int a = action();
        return a <= 0 ? 0 : Mth.clamp((tickCount - actionStart + partialTicks) / DURATION[a], 0.0F, 1.0F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACTION.equals(key)) actionStart = tickCount;
    }

    /** Dev (screenshots, no AI): holds him in {@code action}, awake or not, sword alight or not. */
    public void show(int action, boolean awake, boolean flaming) {
        entityData.set(ACTION, action);
        entityData.set(AWAKE, awake);
        entityData.set(FLAMING, flaming);
    }

    /** His throne: he sits here asleep and comes back to it. */
    public void setLair(BlockPos centre) {
        lair = centre;
    }

    public void setThrone(BlockPos pos) {
        throne = pos;
    }

    private void act(int action) {
        entityData.set(ACTION, action);
        actionTicks = 0;
        hit.clear();
        getNavigation().stop();
    }

    /** Wakes him for a fight: he rises from his throne. */
    public void wake() {
        if (level().isClientSide() || isAwake()) return;
        entityData.set(AWAKE, true);
        lonelyTicks = 0;
        act(RISE);
        playSound(SoundEvents.RAVAGER_ROAR, 3.0F, 0.45F);
        playSound(SoundEvents.BLAZE_AMBIENT, 3.0F, 0.5F);
    }

    private static boolean fair(Player p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator();
    }

    private LivingEntity target() {
        LivingEntity t = getTarget();
        if (t != null && t.isAlive() && !(t instanceof Player p && !fair(p)) && distanceTo(t) < SLEEP_RANGE) return t;
        Player p = level().getNearestPlayer(getX(), getY(), getZ(), SLEEP_RANGE, e -> e instanceof Player pl && fair(pl));
        setTarget(p);
        return p;
    }

    // ---------------------------------------------------------------- the fight

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (throne == null) throne = blockPosition();
        if (!settled && lair != null && tickCount > 20) { // what grew into his hall from the chunks round it
            settled = true;
            com.mechanical.worldgen.SurtLair.clearGrowth(level, lair);
        }
        bossEvent.setProgress(getHealth() / getMaxHealth());
        bossEvent.setVisible(isAwake());
        tickWave(level);
        if (!isAwake()) {
            if (tickCount % 10 == 0) {
                Player near = level.getNearestPlayer(this, WAKE_RANGE);
                if (near != null && fair(near) && hasLineOfSight(near)) wake();
                else if (distanceToSqr(Vec3.atBottomCenterOf(throne)) > 2.5) getNavigation().moveTo(throne.getX() + 0.5, throne.getY(), throne.getZ() + 0.5, 0.8);
                else if (lair != null) { // seated: facing down the aisle to the gate
                    float yaw = (float) (Mth.atan2(lair.getZ() - throne.getZ(), lair.getX() - throne.getX()) * Mth.RAD_TO_DEG) - 90.0F;
                    setYRot(yaw);
                    setYBodyRot(yaw);
                    setYHeadRot(yaw);
                }
            }
            return;
        }
        if (!isFlaming() && getHealth() < getMaxHealth() * 0.5F && action() == IDLE) {
            act(ROAR);
            playSound(SoundEvents.RAVAGER_ROAR, 4.0F, 0.4F);
            playSound(SoundEvents.FIRECHARGE_USE, 3.0F, 0.5F);
            return;
        }
        float rate = isFlaming() ? 1.4F : 1.0F;
        sweepCd -= rate;
        slamCd -= rate;
        ringCd -= rate;
        if (action() != IDLE) {
            tickAction(level);
            return;
        }
        LivingEntity t = target();
        if (t == null) {
            if (++lonelyTicks > 600) { // everyone gone: back to the throne, asleep; the wounds stay
                entityData.set(AWAKE, false);
                setTarget(null);
            }
            return;
        }
        lonelyTicks = 0;
        getLookControl().setLookAt(t, 30, 30);
        double d = distanceTo(t), dy = t.getY() - getY();
        boolean sees = hasLineOfSight(t);
        if (isFlaming() && ringCd <= 0 && d < RING_RADIUS - 1 && (crowd(RING_RADIUS) > 1 || random.nextInt(3) == 0)) {
            act(RING_WIND);
            ringCd = 160;
            playSound(SoundEvents.BLAZE_AMBIENT, 3.0F, 0.4F);
            playSound(SoundEvents.FIRE_AMBIENT, 3.0F, 0.6F);
            return;
        }
        if (d < SWEEP_REACH - 0.5 && Math.abs(dy) < 3 && sweepCd <= 0) {
            act(SWEEP_WIND);
            sweepCd = 40;
            playSound(SoundEvents.RAVAGER_ATTACK, 2.0F, 0.5F);
            return;
        }
        if (slamCd <= 0 && d > 5 && d < WAVE_LENGTH && sees && Math.abs(dy) < 4) {
            act(SLAM_WIND);
            slamCd = 120;
            Vec3 to = t.position().subtract(position());
            waveDir = new Vec3(to.x, 0, to.z).normalize();
            playSound(SoundEvents.WARDEN_SONIC_CHARGE, 2.5F, 0.6F);
            return;
        }
        if (d > SWEEP_REACH - 1.5) getNavigation().moveTo(t, 1.0);
        else getNavigation().stop();
    }

    private int crowd(double r) {
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(r), Surt::fair).size();
    }

    private void tickAction(ServerLevel level) {
        int a = action();
        actionTicks++;
        LivingEntity t = getTarget();
        if (t != null && (a == SWEEP_WIND || a == RISE)) getLookControl().setLookAt(t, 30, 30);
        switch (a) {
            case SLAM_WIND -> { // the line the wave will run smoulders: the tell
                setYRot((float) (Mth.atan2(waveDir.z, waveDir.x) * Mth.RAD_TO_DEG) - 90.0F);
                setYBodyRot(getYRot());
                if (actionTicks % 3 == 0) for (int i = 2; i < WAVE_LENGTH; i += 2) {
                    Vec3 p = position().add(waveDir.scale(i));
                    level.sendParticles(ParticleTypes.SMOKE, p.x, groundY(level, p) + 0.1, p.z, 2, 0.4, 0.05, 0.4, 0.01);
                }
            }
            case RING_WIND -> {
                if (actionTicks % 4 == 0) for (int i = 0; i < 32; i++) {
                    double ang = i * Math.PI * 2 / 32;
                    Vec3 p = position().add(Math.cos(ang) * RING_RADIUS, 0, Math.sin(ang) * RING_RADIUS);
                    level.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, groundY(level, p) + 0.2, p.z, 1, 0.1, 0.1, 0.1, 0.0);
                }
                level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.2, getZ(), 6, 1.2, 0.1, 1.2, 0.03);
            }
            case ROAR -> {
                if (actionTicks == 20) {
                    entityData.set(FLAMING, true);
                    level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 3, getZ(), 120, 1.5, 2, 1.5, 0.08);
                    for (int i = 0; i < 2; i++) summonMuspel(level);
                }
            }
            default -> {}
        }
        if (actionTicks < DURATION[a]) return;
        switch (a) {
            case SWEEP_WIND -> {
                act(SWEEP);
                sweep(level);
                playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 3.0F, 0.5F);
            }
            case SLAM_WIND -> {
                act(SLAM);
                waveFrom = position().add(waveDir.scale(2.5));
                waves.add(new int[] {0});
                playSound(SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.6F);
                playSound(SoundEvents.FIRECHARGE_USE, 3.0F, 0.6F);
            }
            case RING_WIND -> {
                act(RING);
                ring(level);
            }
            default -> act(IDLE);
        }
    }

    /** The cut: everyone (but Muspels) in front of him within {@link #SWEEP_REACH} blocks. */
    private void sweep(ServerLevel level) {
        Vec3 look = Vec3.directionFromRotation(0, getYRot());
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SWEEP_REACH, 2, SWEEP_REACH), this::victim)) {
            Vec3 to = e.position().subtract(position());
            Vec3 flat = new Vec3(to.x, 0, to.z);
            if (flat.length() > SWEEP_REACH + e.getBbWidth() / 2 || flat.length() > 1 && flat.normalize().dot(look) < 0.2) continue;
            if (doHurtTarget(level, e) && isFlaming()) e.igniteForSeconds(4);
            e.knockback(1.2, -to.x, -to.z, damageSources().mobAttack(this), 0.0F);
        }
    }

    /** Fire damage from him (fire resistance helps). */
    private DamageSource fire(ServerLevel level) {
        return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.FIREBALL), this, this);
    }

    /** The running wave: one block a tick along {@link #waveDir}, fire on the floor, burning whoever stands in it. */
    private void tickWave(ServerLevel level) {
        waves.removeIf(w -> {
            int step = w[0]++;
            if (step >= WAVE_LENGTH) return true;
            Vec3 p = waveFrom.add(waveDir.scale(step));
            double y = groundY(level, p);
            level.sendParticles(ParticleTypes.FLAME, p.x, y + 0.3, p.z, 14, 0.8, 0.4, 0.8, 0.04);
            level.sendParticles(ParticleTypes.LAVA, p.x, y + 0.2, p.z, 2, 0.5, 0.1, 0.5, 0.0);
            BlockPos at = BlockPos.containing(p.x, y, p.z);
            if (level.getBlockState(at).isAir() && BaseFireBlock.canBePlacedAt(level, at, net.minecraft.core.Direction.UP) && random.nextInt(2) == 0)
                level.setBlockAndUpdate(at, BaseFireBlock.getState(level, at));
            AABB box = new AABB(p.x - 1.5, y - 0.5, p.z - 1.5, p.x + 1.5, y + 2.5, p.z + 1.5);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, this::victim)) {
                if (!hit.add(e.getId())) continue;
                e.hurtServer(level, fire(level), WAVE_DAMAGE);
                e.igniteForSeconds(5);
                e.push(0, 0.5, 0);
            }
            return false;
        });
    }

    /** The ring: everyone within {@link #RING_RADIUS} burnt and thrown out; fire along its edge. */
    private void ring(ServerLevel level) {
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 3.0F, 0.5F);
        level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.5, getZ(), 300, RING_RADIUS * 0.5, 0.3, RING_RADIUS * 0.5, 0.15);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(RING_RADIUS, 3, RING_RADIUS), this::victim)) {
            Vec3 to = e.position().subtract(position());
            if (new Vec3(to.x, 0, to.z).length() > RING_RADIUS) continue;
            e.hurtServer(level, fire(level), RING_DAMAGE);
            e.igniteForSeconds(5);
            e.knockback(2.0, -to.x, -to.z, fire(level), 0.0F);
        }
        for (int i = 0; i < 24; i++) {
            double ang = i * Math.PI * 2 / 24;
            Vec3 p = position().add(Math.cos(ang) * RING_RADIUS, 0, Math.sin(ang) * RING_RADIUS);
            BlockPos at = BlockPos.containing(p.x, groundY(level, p), p.z);
            if (level.getBlockState(at).isAir() && BaseFireBlock.canBePlacedAt(level, at, net.minecraft.core.Direction.UP))
                level.setBlockAndUpdate(at, BaseFireBlock.getState(level, at));
        }
    }

    private boolean victim(LivingEntity e) {
        return e != this && e.isAlive() && !(e instanceof Muspel) && !(e instanceof Player p && !fair(p));
    }

    /** The floor under (or just over) p: the first non-air block's top within 4 up and 6 down. */
    private double groundY(ServerLevel level, Vec3 p) {
        BlockPos start = BlockPos.containing(p.x, getY() + 3, p.z);
        for (int dy = 0; dy < 10; dy++) {
            BlockPos q = start.below(dy);
            if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) return q.getY() + 1;
        }
        return getY();
    }

    /** A Muspel climbing out of the fire 4-6 blocks from him. */
    private void summonMuspel(ServerLevel level) {
        for (int tries = 0; tries < 10; tries++) {
            double ang = random.nextDouble() * Math.PI * 2, r = 4 + random.nextDouble() * 2;
            Vec3 p = position().add(Math.cos(ang) * r, 0, Math.sin(ang) * r);
            BlockPos at = BlockPos.containing(p.x, groundY(level, p), p.z);
            if (!DeepFolk.muspelCanSpawn(level, at) && !(level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir())) continue;
            Muspel m = DeepFolk.MUSPEL.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (m == null) return;
            m.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360, 0);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.MOB_SUMMONED, null);
            if (getTarget() != null) m.setTarget(getTarget());
            level.addFreshEntity(m);
            level.sendParticles(ParticleTypes.LAVA, m.getX(), m.getY() + 0.5, m.getZ(), 20, 0.5, 0.5, 0.5, 0.1);
            return;
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (action() == ROAR) return false; // the roar: a breath to step back
        if (!isAwake() && source.getEntity() instanceof Player p && fair(p)) wake();
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide() && isFlaming() && random.nextInt(2) == 0) {
            // embers off the burning blade, roughly where his right hand holds it
            Vec3 side = Vec3.directionFromRotation(0, yBodyRot + 90).scale(-1.6), fwd = Vec3.directionFromRotation(0, yBodyRot).scale(1.5 + random.nextDouble() * 2);
            Vec3 p = position().add(side).add(fwd).add(0, 1.2 + random.nextDouble(), 0);
            level().addParticle(ParticleTypes.FLAME, p.x, p.y, p.z, 0, 0.04, 0);
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) {
            bossEvent.removeAllPlayers();
            level.playSound(null, blockPosition(), SoundEvents.ANVIL_DESTROY, SoundSource.HOSTILE, 3.0F, 0.5F);
            level.sendParticles(ParticleTypes.LAVA, getX(), getY() + 2.5, getZ(), 80, 1.0, 2.0, 1.0, 0.2);
            if (source.getEntity() instanceof ServerPlayer)
                for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(32), Surt::fair)) DeepFolk.award(p, "surt");
        }
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource source) {
        return false;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public float getLightLevelDependentMagicValue() {
        return 1.0F;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isAwake() ? SoundEvents.RAVAGER_AMBIENT : null;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 0.5F;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.RAVAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.RAVAGER_DEATH;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Awake", isAwake());
        output.putBoolean("Flaming", isFlaming());
        output.putInt("Pose", action());
        if (throne != null) output.store("Throne", BlockPos.CODEC, throne);
        if (lair != null) output.store("Lair", BlockPos.CODEC, lair);
        output.putBoolean("Settled", settled);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(AWAKE, input.getBooleanOr("Awake", false));
        entityData.set(FLAMING, input.getBooleanOr("Flaming", false));
        entityData.set(ACTION, Mth.clamp(input.getIntOr("Pose", IDLE), 0, DURATION.length - 1)); // "Pose" lets a /summon show one (screenshots)
        throne = input.read("Throne", BlockPos.CODEC).orElse(null);
        lair = input.read("Lair", BlockPos.CODEC).orElse(null);
        settled = input.getBooleanOr("Settled", false);
    }
}
