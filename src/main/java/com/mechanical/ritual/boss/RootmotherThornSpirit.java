package com.mechanical.ritual.boss;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.level.Level;

/**
 * A Thorn Spirit of the Rootmother (Level II on): a vex in all but look, a burning seed in a husk of bark with thorns and
 * two dead leaves for wings. It hangs about her, then charges (its thorns flare first: the vex's charge pose). Weak, and
 * it withers after half a minute. Drawn by client.ritual.boss.RootmotherClient.
 */
public class RootmotherThornSpirit extends Vex {
    public RootmotherThornSpirit(EntityType<? extends RootmotherThornSpirit> type, Level level) {
        super(type, level);
        xpReward = 1;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Vex.createAttributes().add(Attributes.MAX_HEALTH, 8).add(Attributes.ATTACK_DAMAGE, 3);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return Rootmother.prey(target) && super.canAttack(target);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.CREAKING_TWITCH;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.AZALEA_LEAVES_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.AZALEA_LEAVES_BREAK;
    }

    @Override
    public float getVoicePitch() {
        return 1.4F + random.nextFloat() * 0.2F;
    }
}
