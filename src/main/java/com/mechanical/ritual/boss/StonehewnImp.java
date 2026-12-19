package com.mechanical.ritual.boss;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The {@link Stonehewn}'s brood: a Stone Imp, a squat stone thing that crawls out of the ground and bites (its own small
 * entity, not a reskinned silverfish: it should not burrow into the arena's blocks). From Level IV some are Gargoyles,
 * the elites: half again as big, winged, much tougher, and they leap at you. Not the hostile-mobs plan's Gargoyle.
 */
public class StonehewnImp extends Monster {
    private static final EntityDataAccessor<Boolean> ELITE = SynchedEntityData.defineId(StonehewnImp.class, EntityDataSerializers.BOOLEAN);
    private @Nullable UUID owner;

    public StonehewnImp(EntityType<? extends StonehewnImp> type, Level level) {
        super(type, level);
        xpReward = 1;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.ARMOR, 4)
                .add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.FOLLOW_RANGE, 24).add(Attributes.KNOCKBACK_RESISTANCE, 0.3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ELITE, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new LeapAtTargetGoal(this, 0.45F) {
            @Override
            public boolean canUse() {
                return elite() && super.canUse();
            }
        });
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Stonehewn.class, StonehewnImp.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public boolean elite() {
        return entityData.get(ELITE);
    }

    /** A Gargoyle: bigger, winged, tougher, leaps. */
    public void makeElite() {
        entityData.set(ELITE, true);
        getAttribute(Attributes.SCALE).setBaseValue(1.6);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(32);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(6);
        getAttribute(Attributes.ARMOR).setBaseValue(8);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.32);
        setHealth(getMaxHealth());
    }

    public @Nullable UUID owner() {
        return owner;
    }

    void setOwner(UUID owner) {
        this.owner = owner;
    }

    @Override
    protected Component getTypeName() {
        return elite() ? Component.translatable("entity.mechanical.stonehewn_gargoyle") : super.getTypeName();
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putBoolean("elite", elite());
        if (owner != null) out.putString("owner", owner.toString());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        if (in.getBooleanOr("elite", false)) entityData.set(ELITE, true);
        owner = in.getString("owner").map(UUID::fromString).orElse(null);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SILVERFISH_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.STONE_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.STONE_BREAK;
    }

    @Override
    public float getVoicePitch() {
        return (elite() ? 0.5F : 0.7F) + random.nextFloat() * 0.1F;
    }
}
