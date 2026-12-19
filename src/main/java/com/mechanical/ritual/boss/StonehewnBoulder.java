package com.mechanical.ritual.boss;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A boulder of the {@link Stonehewn}: held over its head during the throw's tell, then thrown in an arc at the locked
 * spot, or dropped from above on a marked circle (falling rocks). On landing it bursts and strikes what is near.
 * Not saved: a boulder in the air when the world closes is gone.
 */
public class StonehewnBoulder extends Entity {
    private static final EntityDataAccessor<Boolean> HELD = SynchedEntityData.defineId(StonehewnBoulder.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(StonehewnBoulder.class, EntityDataSerializers.FLOAT);
    static final double GRAVITY = 0.05;
    private @Nullable Stonehewn owner;
    private float damage = 6, radius = 1.6F;
    private int flying;

    public StonehewnBoulder(EntityType<? extends StonehewnBoulder> type, Level level) {
        super(type, level);
    }

    /** Held by the Stonehewn over its head until {@link #release}. */
    void hold(Stonehewn owner, float damage, float radius, float size) {
        this.owner = owner;
        this.damage = damage;
        this.radius = radius;
        entityData.set(HELD, true);
        entityData.set(SIZE, size);
        follow();
    }

    /** Thrown so that it comes down on {@code at}, quicker the nearer. */
    void release(Vec3 at) {
        entityData.set(HELD, false);
        Vec3 d = at.subtract(position());
        int t = (int) Math.clamp(d.horizontalDistance() * 1.1, 12, 26);
        setDeltaMovement(d.x / t, (d.y + GRAVITY * t * (t + 1) / 2) / t, d.z / t);
    }

    /** Falls straight down from {@code from}. */
    void drop(Stonehewn owner, Vec3 from, float damage, float radius) {
        this.owner = owner;
        this.damage = damage;
        this.radius = radius;
        entityData.set(SIZE, 1.0F);
        snapTo(from.x, from.y, from.z, owner.getRandom().nextFloat() * 360, 0);
        setDeltaMovement(0, -0.5, 0);
    }

    public boolean held() {
        return entityData.get(HELD);
    }

    public float size() {
        return entityData.get(SIZE);
    }

    private void follow() {
        if (owner == null) return;
        Vec3 ahead = Vec3.directionFromRotation(0, owner.getYRot()).scale(owner.getBbWidth() * 0.15);
        setPos(owner.getX() + ahead.x, owner.getY() + owner.getBbHeight() + 0.1, owner.getZ() + ahead.z);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(HELD, false);
        data.define(SIZE, 1.0F);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        if (held()) {
            if (owner == null || !owner.isAlive() || owner.action() != Stonehewn.THROW) {
                discard();
                return;
            }
            follow();
            return;
        }
        Vec3 v = getDeltaMovement().add(0, -GRAVITY, 0);
        setDeltaMovement(v);
        boolean hits = !level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().expandTowards(v).inflate(0.2),
                e -> owner == null || owner.foe(e)).isEmpty();
        move(MoverType.SELF, v);
        if (hits || onGround() || horizontalCollision || verticalCollision || ++flying > 200) burst(level);
    }

    private void burst(ServerLevel level) {
        Vec3 at = position();
        if (owner != null && owner.isAlive()) owner.strike(level, at, radius, damage, 0.7, false);
        else for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius)))
            e.hurtServer(level, damageSources().fallingBlock(this), damage);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), at.x, at.y + 0.3, at.z, 40, 0.6, 0.3, 0.6, 0.15);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.3, at.z, 6, 0.5, 0.2, 0.5, 0.02);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 2, 0.6F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.8F, 0.5F);
        discard();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {}
}
