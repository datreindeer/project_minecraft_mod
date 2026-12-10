package com.mechanical.capital;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The invisible seat a player rides while sitting on a stool (FurnitureUse#sit). It stands on the stool's top; it goes
 * the moment nobody sits on it or the stool is gone. Saved, so a player who logs out sitting comes back sitting.
 */
public class FurnitureSeat extends Entity {
    public FurnitureSeat(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel && tickCount > 1 && (!isVehicle()
                || !(level().getBlockState(blockPosition()).getBlock() instanceof CapitalFurniture.Piece p && FurnitureUse.SEATS.contains(p.name()))))
            discard();
    }

    /** Get up onto the stool's top, where the seat is. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        BlockPos pos = blockPosition();
        return new Vec3(pos.getX() + 0.5, getY(), pos.getZ() + 0.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {}

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }
}
