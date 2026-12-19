package com.mechanical.ritual.boss;

import org.jspecify.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A leech of the Drowned Mother (Level II+): a Silverfish's body and scuttle, none of its stone-hiding. Its bite clings: it
 * hangs at the victim's chest (where he can see and strike it), drinking 1 health a second and giving it to her, until it
 * is hit off or has drunk 8 s.
 */
public class DrownedMotherLeech extends Silverfish {
    static final int CLING = 160;
    private @Nullable LivingEntity latched;
    private int latchTicks;

    public DrownedMotherLeech(EntityType<? extends Silverfish> type, Level level) {
        super(type, level);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.1, false));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public boolean latched() {
        return latched != null;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && latched == null && target instanceof LivingEntity l) {
            latched = l;
            latchTicks = 0;
            setNoGravity(true);
            noPhysics = true;
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.SLIME_ATTACK, SoundSource.HOSTILE, 1, 1.6F);
        }
        return hit;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel level) || latched == null) return;
        LivingEntity l = latched;
        if (!l.isAlive() || ++latchTicks > CLING || l.distanceToSqr(this) > 16) {
            drop();
            return;
        }
        Vec3 look = Vec3.directionFromRotation(0, l.getYRot());
        Vec3 side = new Vec3(-look.z, 0, look.x).scale(0.2);
        Vec3 at = l.position().add(look.scale(l.getBbWidth() * 0.5 + 0.15)).add(side).add(0, l.getBbHeight() * 0.45, 0);
        setPos(at);
        setDeltaMovement(Vec3.ZERO);
        setYRot(l.getYRot() + 180);
        if (latchTicks % 20 == 0) {
            l.hurtServer(level, damageSources().mobAttack(this), 1);
            DrownedMother mother = level.getNearestEntity(DrownedMother.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat(),
                    this, getX(), getY(), getZ(), getBoundingBox().inflate(32));
            if (mother != null) mother.heal(1);
            level.sendParticles(DrownedMother.BILE, getX(), getY(), getZ(), 3, 0.1, 0.1, 0.1, 0);
        }
    }

    private void drop() {
        latched = null;
        setNoGravity(false);
        noPhysics = false;
    }

    /** Any hit knocks it off. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && latched != null) drop();
        return hurt;
    }
}
