package com.mechanical.ritual.boss;

import com.mechanical.folklore.Beings;

import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** A shard of sun-fused glass the Sun-Scoured King flings in a fan (Glass Shards, Level II+): flies almost straight, shatters on what it hits. */
public class SunKingShard extends ThrowableItemProjectile {
    float damage = 4;

    public SunKingShard(EntityType<? extends SunKingShard> type, Level level) {
        super(type, level);
    }

    SunKingShard(Level level, LivingEntity owner, float damage) {
        super(SunKingEntities.SHARD.get(), owner, level, new ItemStack(Beings.DUNE_GLASS.get()));
        this.damage = damage;
    }

    @Override
    protected Item getDefaultItem() {
        return Beings.DUNE_GLASS.get();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.008;
    }

    /** Never the King or his own. */
    @Override
    protected boolean canHitEntity(Entity entity) {
        return super.canHitEntity(entity) && !SunScouredKing.isHis(entity) && !(entity instanceof SunScouredKing);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && tickCount > 80) discard();
        else if (level().isClientSide() && tickCount % 2 == 0) level().addParticle(ParticleTypes.WAX_ON, getX(), getY(), getZ(), 0, 0, 0);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (level() instanceof ServerLevel sl) hit.getEntity().hurtServer(sl, damageSources().thrown(this, getOwner()), damage);
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(getItem())), getX(), getY(), getZ(), 6, 0.1, 0.1, 0.1, 0.08);
            playSound(SoundEvents.GLASS_BREAK, 0.5F, 1.4F + random.nextFloat() * 0.3F);
            discard();
        }
    }
}
