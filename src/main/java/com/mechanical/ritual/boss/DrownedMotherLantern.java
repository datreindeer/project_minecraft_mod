package com.mechanical.ritual.boss;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A lantern of the Tide of Mire (Drowned Mother, Level V phase 3): a drowned post with an iron cage at the top. While the
 * tide surges it gutters (open) and a player lights it by striking or using it; it then burns {@code burn} ticks. Both lit
 * together push the tide back (DrownedMother#tide).
 */
public class DrownedMotherLantern extends Entity {
    private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(DrownedMotherLantern.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> LIT = SynchedEntityData.defineId(DrownedMotherLantern.class, EntityDataSerializers.INT);
    private int burn = DrownedMother.PAIR;

    public DrownedMotherLantern(EntityType<? extends DrownedMotherLantern> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(OPEN, false);
        data.define(LIT, 0);
    }

    public boolean open() {
        return entityData.get(OPEN);
    }

    public boolean lit() {
        return entityData.get(LIT) > 0;
    }

    void open(int burn) {
        this.burn = burn;
        entityData.set(OPEN, true);
        entityData.set(LIT, 0);
    }

    /** The surge is over; a won one leaves the flame a moment longer. */
    void close(boolean won) {
        entityData.set(OPEN, false);
        entityData.set(LIT, won ? 40 : 0);
    }

    /** Lights it if the tide surges and it is dark. */
    public boolean light() {
        if (!open() || lit()) return false;
        entityData.set(LIT, burn);
        level().playSound(null, getX(), getY() + 1.8, getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.2F, 0.8F);
        level().playSound(null, getX(), getY() + 1.8, getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 2, 0.6F);
        if (level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.FLAME, getX(), getY() + 1.85, getZ(), 12, 0.15, 0.15, 0.15, 0.02);
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        int lit = entityData.get(LIT);
        if (!level().isClientSide()) {
            if (lit > 0) {
                entityData.set(LIT, lit - 1);
                if (lit == 1 && level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 1.85, getZ(), 10, 0.1, 0.1, 0.1, 0.01);
                    sl.playSound(null, getX(), getY() + 1.8, getZ(), SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1.5F, 0.7F);
                }
            }
            return;
        }
        Vec3 top = position().add(0, 1.85, 0);
        if (lit > 0 && tickCount % 3 == 0) level().addParticle(ParticleTypes.SMALL_FLAME, top.x, top.y, top.z, 0, 0.01, 0);
        else if (open() && tickCount % 6 == 0) // guttering: sparks at the wick that call for a flame
            level().addParticle(ParticleTypes.ELECTRIC_SPARK, top.x + (random.nextDouble() - 0.5) * 0.2, top.y, top.z + (random.nextDouble() - 0.5) * 0.2, 0, 0.02, 0);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof Player) light();
        return false;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        if (!level().isClientSide()) light();
        return InteractionResult.SUCCESS;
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
    protected void readAdditionalSaveData(ValueInput in) {
        burn = in.getIntOr("burn", DrownedMother.PAIR);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putInt("burn", burn);
    }
}
