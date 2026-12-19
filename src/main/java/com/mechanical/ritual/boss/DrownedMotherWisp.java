package com.mechanical.ritual.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A will-o'-wisp of the Drowned Mother's mire (phase 2 from Level III): a pale-green light that hangs a little ahead of a
 * player, bobbing, drawing him on. When he comes close (or it has waited long) it flares and swells for a second, then
 * bursts: a weak blast. One hit puts it out.
 */
public class DrownedMotherWisp extends Mob implements Enemy {
    public static final int FUSE = 22;
    static final int LIFE = 600, PATIENCE = 220;
    static final double LURE = 2.6, NEAR = 1.7, BLAST = 2.6;
    private static final EntityDataAccessor<Integer> LIT = SynchedEntityData.defineId(DrownedMotherWisp.class, EntityDataSerializers.INT);

    public DrownedMotherWisp(EntityType<? extends DrownedMotherWisp> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 2).add(Attributes.FOLLOW_RANGE, 24);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LIT, 0);
    }

    /** Ticks since it began to flare (0: still luring). */
    public int fuse() {
        return entityData.get(LIT);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tickCount > LIFE) {
            level.sendParticles(ParticleTypes.SMOKE, getX(), getY(), getZ(), 8, 0.1, 0.1, 0.1, 0.01);
            discard();
            return;
        }
        LivingEntity t = getTarget();
        if ((t == null || !t.isAlive()) && level.getNearestPlayer(this, 20) instanceof Player p && !p.isCreative() && !p.isSpectator()) setTarget(t = p);
        if (fuse() > 0) {
            entityData.set(LIT, fuse() + 1);
            setDeltaMovement(getDeltaMovement().scale(0.6));
            if (fuse() >= FUSE) burst(level);
            return;
        }
        float bob = Mth.sin(tickCount * 0.12F) * 0.25F;
        if (t == null) {
            setDeltaMovement(getDeltaMovement().scale(0.8).add(0, bob * 0.02, 0));
            return;
        }
        Vec3 ahead = Vec3.directionFromRotation(0, t.getYRot());
        Vec3 want = t.position().add(ahead.scale(LURE)).add(Mth.cos(tickCount * 0.05F) * 0.8, 1.3 + bob, Mth.sin(tickCount * 0.05F) * 0.8);
        Vec3 way = want.subtract(position());
        setDeltaMovement(getDeltaMovement().lerp(way.length() > 0.12 ? way.normalize().scale(0.12) : way, 0.15));
        if (distanceTo(t) < NEAR || tickCount > PATIENCE) {
            entityData.set(LIT, 1);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.5F, 0.6F);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 0.8F, 1.6F);
        }
    }

    private void burst(ServerLevel level) {
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(BLAST),
                e -> e instanceof Player p && !p.isCreative() && !p.isSpectator() && e.distanceTo(this) <= BLAST)) {
            e.hurtServer(level, damageSources().indirectMagic(this, this), 4);
            Vec3 away = e.position().subtract(position()).normalize();
            e.push(away.x * 0.5, 0.25, away.z * 0.5);
            e.syncVelocity = true;
        }
        level.sendParticles(DrownedMother.BILE, getX(), getY(), getZ(), 40, 0.6, 0.6, 0.6, 0.1);
        level.sendParticles(ParticleTypes.GLOW, getX(), getY(), getZ(), 20, 0.4, 0.4, 0.4, 0.2);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 1.5F, 1.4F);
        discard();
    }

    @Override
    public void travel(Vec3 input) {
        move(MoverType.SELF, getDeltaMovement());
    }

    @Override
    protected void checkFallDamage(double dy, boolean onGround, BlockState state, BlockPos pos) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide() && tickCount % 2 == 0)
            level().addParticle(fuse() > 0 ? ParticleTypes.GLOW : ParticleTypes.END_ROD, getX() + (random.nextDouble() - 0.5) * 0.3,
                    getY() + 0.25 + (random.nextDouble() - 0.5) * 0.3, getZ() + (random.nextDouble() - 0.5) * 0.3, 0, -0.01, 0);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
