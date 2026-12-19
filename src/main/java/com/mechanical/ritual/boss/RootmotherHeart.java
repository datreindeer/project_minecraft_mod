package com.mechanical.ritual.boss;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A Root-Heart of the Rootmother's Bloom (Level V): a knot of roots split over a glowing heart, at the arena's edge.
 * It opens and closes: struck while open it marks the time ({@link Rootmother#heartStruck}). With two fighters there
 * are two hearts, open {@link #COOP_OPEN} of every {@link #COOP_PERIOD} ticks, struck within a second of each other; alone,
 * one heart open only {@link #SOLO_OPEN} ticks of every {@link #SOLO_PERIOD} (the shorter window). An entity, not a block:
 * nobody breaks blocks in a ritual's arena. Never saved (she grows them again). Drawn by client.ritual.boss.RootmotherClient.
 */
public class RootmotherHeart extends Entity {
    public static final int COOP_PERIOD = 100, COOP_OPEN = 60, SOLO_PERIOD = 80, SOLO_OPEN = 20;
    private static final EntityDataAccessor<Boolean> COOP = SynchedEntityData.defineId(RootmotherHeart.class, EntityDataSerializers.BOOLEAN);

    @Nullable Rootmother owner;
    long lastHit = -1000;

    public RootmotherHeart(EntityType<? extends RootmotherHeart> type, Level level) {
        super(type, level);
    }

    static RootmotherHeart spawn(ServerLevel level, Rootmother owner, BlockPos at, boolean coop) {
        RootmotherHeart h = new RootmotherHeart(RootmotherSetup.HEART.get(), level);
        h.owner = owner;
        h.entityData.set(COOP, coop);
        h.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
        level.addFreshEntity(h);
        level.sendParticles(Rootmother.BLIGHT, h.getX(), h.getY() + 0.6, h.getZ(), 30, 0.4, 0.5, 0.4, 0.03);
        level.playSound(null, at, SoundEvents.CREAKING_HEART_PLACE, SoundSource.HOSTILE, 2, 0.6F);
        return h;
    }

    /** Open now: glowing, and a blow counts. */
    public boolean open() {
        boolean coop = entityData.get(COOP);
        return tickCount % (coop ? COOP_PERIOD : SOLO_PERIOD) < (coop ? COOP_OPEN : SOLO_OPEN);
    }

    /** 0 closed .. 1 open, eased (client). */
    public float openness(float partial) {
        boolean coop = entityData.get(COOP);
        int period = coop ? COOP_PERIOD : SOLO_PERIOD, window = coop ? COOP_OPEN : SOLO_OPEN;
        float t = (tickCount + partial) % period;
        float in = Math.min(1, t / 4), out = Math.min(1, Math.max(0, (window - t) / 4));
        return t < window ? Math.min(in, out) : 0;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            if (open() && random.nextInt(3) == 0)
                level().addParticle(Rootmother.BLIGHT, getX() + (random.nextDouble() - 0.5) * 0.6, getY() + 0.9, getZ() + (random.nextDouble() - 0.5) * 0.6, 0, 0.05, 0);
            return;
        }
        if (owner == null || !owner.isAlive() || !owner.blooming()) discard();
        else if (tickCount % 20 == 0) { // her spores rise from it to her
            var to = owner.position().add(0, owner.getBbHeight() * 0.5, 0).subtract(position()).scale(0.04);
            level.sendParticles(Rootmother.BLIGHT, getX(), getY() + 1, getZ(), 0, to.x, to.y, to.z, 1);
        }
        if (open() && tickCount % (entityData.get(COOP) ? COOP_PERIOD : SOLO_PERIOD) == 0)
            level.playSound(null, blockPosition(), SoundEvents.CREAKING_HEART_IDLE, SoundSource.HOSTILE, 1.5F, 1.2F); // it opens
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isAttackable() {
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (!(source.getEntity() instanceof LivingEntity by) || !Rootmother.prey(by)) return false;
        if (!open()) {
            level.playSound(null, blockPosition(), SoundEvents.WOOD_HIT, SoundSource.HOSTILE, 1, 0.5F); // closed: only bark
            return false;
        }
        lastHit = level.getGameTime();
        level.sendParticles(Rootmother.BLIGHT, getX(), getY() + 0.7, getZ(), 14, 0.3, 0.3, 0.3, 0.06);
        level.playSound(null, blockPosition(), SoundEvents.CREAKING_HEART_HURT, SoundSource.HOSTILE, 1.5F, 1);
        if (owner != null) owner.heartStruck(level);
        return true;
    }

    void burst(ServerLevel level) {
        level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.7, getZ(), 1, 0, 0, 0, 0);
        level.sendParticles(Rootmother.BLIGHT, getX(), getY() + 0.7, getZ(), 40, 0.5, 0.5, 0.5, 0.1);
        level.playSound(null, blockPosition(), SoundEvents.CREAKING_HEART_BREAK, SoundSource.HOSTILE, 2, 0.8F);
        discard();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(COOP, false);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}
}
