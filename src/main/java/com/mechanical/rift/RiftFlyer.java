package com.mechanical.rift;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A Rift Wretch loose: the winged things the Warden catches at a standing stone, free where no Warden is, over the
 * Rift's islands and out of a fallen stone's crater. They wheel above whoever they have marked and fall on them one
 * at a time, claws first, then climb away to wheel again. Model and skin are the Wretch's (client/people/RiftWretchModel).
 */
public class RiftFlyer extends Monster {
    /** How far out and how high they wheel over their prey, and how long a stoop may last before they give it up. */
    private static final double RING = 7.5, ABOVE = 6.0;
    private static final int DIVE_TICKS = 40;

    private Vec3 home;
    private double angle;
    private int dive, cooldown = 60;

    public RiftFlyer(EntityType<? extends RiftFlyer> type, Level level) {
        super(type, level);
        setNoGravity(true);
        xpReward = 6;
        angle = getRandom().nextDouble() * Math.PI * 2;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 16.0).add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.FOLLOW_RANGE, 36.0).add(Attributes.MOVEMENT_SPEED, 0.3);
    }

    @Override
    protected void registerGoals() {
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    public boolean diving() {
        return dive > 0;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (home == null) home = position();
        LivingEntity prey = getTarget();
        if (prey != null && (!prey.isAlive() || prey.distanceToSqr(this) > 48 * 48)) {
            setTarget(null);
            prey = null;
        }
        angle += 0.05;
        Vec3 want;
        double speed = 0.07;
        if (prey == null) {
            dive = 0;
            want = home.add(Math.cos(angle) * 9, Math.sin(angle * 0.7) * 1.5, Math.sin(angle) * 9);
        } else if (dive > 0) {
            dive--;
            want = prey.position().add(0, prey.getBbHeight() * 0.6, 0);
            speed = 0.13;
            if (getBoundingBox().inflate(0.4).intersects(prey.getBoundingBox())) {
                doHurtTarget(level, prey);
                level.playSound(null, blockPosition(), SoundEvents.PHANTOM_BITE, SoundSource.HOSTILE, 1.0F, 0.7F);
                dive = 0;
            }
            if (dive == 0) { // up and away, to wheel again
                cooldown = 50 + getRandom().nextInt(60);
                setDeltaMovement(getDeltaMovement().add(0, 0.5, 0));
            }
        } else {
            want = prey.position().add(Math.cos(angle) * RING, ABOVE + Math.sin(angle * 1.3), Math.sin(angle) * RING);
            if (--cooldown <= 0 && hasLineOfSight(prey)) {
                dive = DIVE_TICKS;
                level.playSound(null, blockPosition(), SoundEvents.PHANTOM_SWOOP, SoundSource.HOSTILE, 1.4F, 0.6F);
            }
        }
        Vec3 to = want.subtract(position());
        if (to.lengthSqr() > 0.01) setDeltaMovement(getDeltaMovement().scale(0.9).add(to.normalize().scale(speed)));
        if (horizontalCollision) setDeltaMovement(getDeltaMovement().add(0, 0.12, 0)); // over the wall, not into it
        Vec3 go = getDeltaMovement();
        if (go.horizontalDistanceSqr() > 1.0E-4) {
            setYRot((float) (Math.atan2(go.z, go.x) * 180 / Math.PI) - 90);
            yBodyRot = yHeadRot = getYRot();
        }
        if (tickCount % 4 == 0) level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.4, getZ(), 1, 0.2, 0.1, 0.2, 0);
    }

    /** It only flies: no gravity, no friction from the ground, a little drag in the air. */
    @Override
    public void travel(Vec3 input) {
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(0.91));
        resetFallDistance();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!(level() instanceof ServerLevel level)) return;
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.4, getZ(), 14, 0.3, 0.3, 0.3, 0.03);
        if (source.getEntity() instanceof ServerPlayer p) com.mechanical.FirePit.award(p, "wilderness/rift_wretch");
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.VEX_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VEX_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VEX_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.55F;
    }
}
