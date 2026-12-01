package com.mechanical.deepfolk;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A Muspel (docs/caves-upgrade-plan.md phase 4b): one of the fire giants' small kin out of Muspelheim, lean and hunched,
 * charcoal-black stone plates split by glowing cracks, flames for hair. Lives in the Underworld's halls (biome spawns below
 * {@link DeepFolk#MUSPEL_TOP}). Hostile and fire-proof: its claws set what they strike alight, and from
 * {@link #THROW_MIN}..{@link #THROW_MAX} blocks it winds up ({@link #WIND_TICKS} ticks, the arm raised and the hand
 * blazing: the tell) and throws a firebolt. Water hurts it, like a blaze. Leaves Muspel Embers (loot entities/muspel).
 */
public class Muspel extends Monster {
    public static final int IDLE = 0, THROW_WIND = 1;
    public static final int WIND_TICKS = 16, IGNITE_SECONDS = 4;
    static final double THROW_MIN = 4, THROW_MAX = 18;
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(Muspel.class, EntityDataSerializers.INT);
    private int throwCd = 60, windTicks;
    /** Client: tickCount when the action changed. */
    public int actionStart;

    public Muspel(EntityType<? extends Muspel> type, Level level) {
        super(type, level);
        xpReward = 10;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 28.0).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.ATTACK_DAMAGE, 5.0).add(Attributes.ARMOR, 4.0).add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION, IDLE);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACTION.equals(key)) actionStart = tickCount;
    }

    public int action() {
        return entityData.get(ACTION);
    }

    /** Dev (screenshots, no AI): holds it in {@code action}. */
    public void showAction(int action) {
        entityData.set(ACTION, action);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, false));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers(Muspel.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Dwarf.class, true)); // old enemies
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        LivingEntity t = getTarget();
        if (action() == THROW_WIND) {
            getNavigation().stop();
            if (t != null) getLookControl().setLookAt(t, 30, 30);
            if (++windTicks >= WIND_TICKS) {
                if (t != null && t.isAlive()) throwAt(level, t);
                entityData.set(ACTION, IDLE);
            }
            return;
        }
        if (--throwCd > 0 || t == null) return;
        double d = distanceTo(t);
        if (d >= THROW_MIN && d <= THROW_MAX && hasLineOfSight(t)) {
            entityData.set(ACTION, THROW_WIND);
            windTicks = 0;
            throwCd = 70 + random.nextInt(40);
            playSound(SoundEvents.BLAZE_AMBIENT, 1.0F, 0.7F);
        }
    }

    /** One firebolt from the raised hand at {@code t}'s chest. */
    void throwAt(ServerLevel level, LivingEntity t) {
        Vec3 from = new Vec3(getX(), getY() + getBbHeight() * 0.85, getZ());
        Vec3 d = t.position().add(0, t.getBbHeight() * 0.5, 0).subtract(from).normalize();
        SmallFireball bolt = new SmallFireball(level, this, d);
        bolt.setPos(from.add(d.scale(0.8)));
        level.addFreshEntity(bolt);
        playSound(SoundEvents.BLAZE_SHOOT, 1.0F, 0.8F);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit) target.igniteForSeconds(IGNITE_SECONDS);
        return hit;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide()) {
            if (random.nextInt(4) == 0) level().addParticle(ParticleTypes.SMALL_FLAME, getRandomX(0.4), getY() + getBbHeight() * (0.85 + random.nextDouble() * 0.2),
                    getRandomZ(0.4), 0, 0.03, 0);
            if (random.nextInt(10) == 0) level().addParticle(ParticleTypes.SMOKE, getRandomX(0.5), getRandomY(), getRandomZ(0.5), 0, 0.02, 0);
            if (action() == THROW_WIND) level().addParticle(ParticleTypes.FLAME, getX(), getY() + getBbHeight() + 0.1, getZ(), 0, 0.02, 0);
        }
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Pose", action());
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(ACTION, input.getIntOr("Pose", IDLE) == THROW_WIND ? THROW_WIND : IDLE); // "Pose" lets a /summon show the throw (screenshots)
    }

    @Override
    public boolean isSensitiveToWater() {
        return true;
    }

    @Override
    public float getLightLevelDependentMagicValue() {
        return 1.0F;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.BLAZE_BURN;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.BLAZE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BLAZE_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 0.75F;
    }
}
