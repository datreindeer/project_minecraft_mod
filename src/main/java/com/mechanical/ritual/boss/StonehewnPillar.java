package com.mechanical.ritual.boss;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A Heartstone pillar ({@link Stonehewn}, Level V): a tall rune-carved column that rises at the side of the arena.
 * {@link #HITS} blows from players at its base and it topples towards the Stonehewn ({@link #FALL_TICKS}, the runes
 * flaring as it goes); if it lands on it, the Stonehewn is told ({@link Stonehewn#pillarFell}). Then it lies a moment
 * and crumbles. An entity, not blocks: the arena's blocks cannot be broken during a ritual.
 */
public class StonehewnPillar extends Entity {
    public static final int HITS = 3, FALL_TICKS = 20, LIE_TICKS = 40;
    public static final double LENGTH = 5.4;
    private static final EntityDataAccessor<Integer> HIT = SynchedEntityData.defineId(StonehewnPillar.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> FALLING = SynchedEntityData.defineId(StonehewnPillar.class, EntityDataSerializers.BOOLEAN);
    private @Nullable UUID owner;
    private int fallTicks, orphan;
    // client: when the fall began
    private int clientFallStart = -1;

    public StonehewnPillar(EntityType<? extends StonehewnPillar> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(HIT, 0);
        data.define(FALLING, false);
    }

    public @Nullable UUID owner() {
        return owner;
    }

    void setOwner(UUID owner) {
        this.owner = owner;
    }

    public boolean falling() {
        return entityData.get(FALLING);
    }

    public int hits() {
        return entityData.get(HIT);
    }

    private @Nullable Stonehewn boss() {
        if (owner == null || !(level() instanceof ServerLevel level)) return null;
        return level.getEntity(owner) instanceof Stonehewn s && s.isAlive() ? s : null;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved() && !falling();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (falling() || !(source.getEntity() instanceof Player p) || p.isSpectator()) return false;
        entityData.set(HIT, hits() + 1);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.POLISHED_ANDESITE.defaultBlockState()), getX(), getY() + 0.8, getZ(), 20, 0.4, 0.4, 0.4, 0.1);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.STONE_HIT, SoundSource.BLOCKS, 1.5F, 0.6F);
        if (hits() >= HITS) topple();
        return true;
    }

    /** Starts its fall, towards the Stonehewn if it is there. */
    void topple() {
        if (falling()) return;
        Stonehewn s = boss();
        float yaw = s != null ? (float) Math.toDegrees(Math.atan2(s.getZ() - getZ(), s.getX() - getX())) - 90 : getYRot();
        setYRot(yaw);
        entityData.set(FALLING, true);
        fallTicks = 0;
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 2, 0.3F);
    }

    /** Where its top lies once it is down. */
    Vec3 tip() {
        return position().add(Vec3.directionFromRotation(0, getYRot()).scale(LENGTH));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        if (!falling()) {
            orphan = boss() == null ? orphan + 1 : 0;
            if (orphan > 40) crumble(level);
            return;
        }
        fallTicks++;
        if (fallTicks == FALL_TICKS) land(level);
        if (fallTicks >= FALL_TICKS + LIE_TICKS) crumble(level);
    }

    private void land(ServerLevel level) {
        Vec3 a = position(), b = tip();
        Stonehewn s = boss();
        boolean hit = false;
        if (s != null) {
            Vec3 p = s.position();
            Vec3 ab = b.subtract(a);
            double t = Mth.clamp((p.x - a.x) * ab.x + (p.z - a.z) * ab.z, 0, ab.horizontalDistanceSqr()) / ab.horizontalDistanceSqr();
            double dx = a.x + ab.x * t - p.x, dz = a.z + ab.z * t - p.z;
            hit = Math.sqrt(dx * dx + dz * dz) <= s.getBbWidth() / 2 + 1.2;
        }
        for (int i = 0; i <= 10; i++) {
            Vec3 at = a.lerp(b, i / 10.0);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), at.x, at.y + 0.3, at.z, 8, 0.4, 0.2, 0.4, 0.1);
        }
        level.playSound(null, b.x, b.y, b.z, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 2.5F, 0.4F);
        level.playSound(null, b.x, b.y, b.z, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 2.5F, 0.5F);
        if (s != null) s.pillarFell(hit);
    }

    void crumble(ServerLevel level) {
        Vec3 c = falling() ? position().lerp(tip(), 0.5) : position().add(0, LENGTH / 2, 0);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), c.x, c.y, c.z, 60, 1.2, 1.2, 1.2, 0.1);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.5F, 0.5F);
        discard();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (FALLING.equals(key) && level().isClientSide()) clientFallStart = falling() ? tickCount : -1;
    }

    /** 0 standing, 1 flat on the ground (client). */
    public float fall(float partial) {
        if (!falling() || clientFallStart < 0) return 0;
        float t = Math.min(1, (tickCount - clientFallStart + partial) / FALL_TICKS);
        return t * t; // slow at first, then crashing down
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96 * 96;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        if (owner != null) out.putString("owner", owner.toString());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        owner = in.getString("owner").map(UUID::fromString).orElse(null);
    }
}
