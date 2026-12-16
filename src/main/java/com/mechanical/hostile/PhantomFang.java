package com.mechanical.hostile;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** A fang the {@link MotherPhantom} spits: flies like an arrow, straighter and slower; one that misses stands in the ground a while, then crumbles. */
public class PhantomFang extends AbstractArrow {
    static final float SPEED = 1.2F;
    static final int STUCK_TICKS = 80;
    /** The green of her throat: the trail a fang draws. */
    static final DustParticleOptions GLOW = new DustParticleOptions(0x8CF55A, 0.9F);

    public PhantomFang(EntityType<? extends PhantomFang> type, Level level) {
        super(type, level);
        setBaseDamage(5.5); // times its speed: 6-7
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide() && !isInGround()) for (int i = 0; i < 3; i++)
            level().addParticle(GLOW, Mth.lerp(i / 3.0, xo, getX()), Mth.lerp(i / 3.0, yo, getY()), Mth.lerp(i / 3.0, zo, getZ()), 0, 0, 0);
        if (!level().isClientSide() && inGroundTime > STUCK_TICKS) discard();
    }

    /** Her own kind is never hit. */
    @Override
    protected boolean canHitEntity(Entity target) {
        return !(target instanceof Phantom) && !(target instanceof MotherPhantom) && super.canHitEntity(target);
    }

    /** No arrow stays in the body: it was a fang. */
    @Override
    protected void doPostHurtEffects(LivingEntity target) {
        super.doPostHurtEffects(target);
        target.setArrowCount(Math.max(0, target.getArrowCount() - 1));
    }

    @Override
    protected double getDefaultGravity() {
        return 0.015;
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return SoundEvents.TRIDENT_HIT_GROUND;
    }

    /** Never picked up (Pickup.DISALLOWED), but a projectile must name an item; not an arrow, so the arrow rules leave it alone. */
    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(Items.BONE);
    }
}
