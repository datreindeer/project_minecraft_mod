package com.mechanical.hostile;

import com.mechanical.BloodMoon;
import com.mechanical.NightDangers;
import com.mechanical.Sanity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The nightmare: black smoke with a white face, drawn to those who sleep. Near her the mind wears thin ({@link #AURA}); struck,
 * she goes up in smoke and stands behind you. No wall keeps her from a sleeper ({@link #drift}), only a fire does.
 */
public class Mara extends NightMagicMob {
    public static final int GLOW = 0xFF3048;
    static final double AURA = 7, SMELLS_SLEEP = 40;
    /** Sanity lost: every half second near her, by her claws, and by a sleeper she sat on. */
    static final float DRAIN = 0.75F, CLAWS = 6, NIGHTMARE = 25;
    private int ready;

    public Mara(EntityType<? extends Mara> type, Level level) {
        super(type, level, GLOW, 12);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, 26).add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.FOLLOW_RANGE, 24).add(Attributes.ATTACK_DAMAGE, 4);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1, false));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 12));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide()) {
            level().addParticle(random.nextInt(3) == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, getRandomX(0.6), getY() + random.nextFloat() * 1.2, getRandomZ(0.6), 0, 0.02, 0);
            return;
        }
        if (!(level() instanceof ServerLevel level) || tickCount % 10 != 0 || isNoAi() || !isAlive()) return;
        for (Player p : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(AURA), p -> !p.isCreative() && !p.isSpectator() && hasLineOfSight(p)))
            Sanity.set(p, Sanity.of(p) - DRAIN);
        if (tickCount >= ready) visit(level);
    }

    /** Goes to a sleeper, through whatever is between, and sits down on them. */
    private void visit(ServerLevel level) {
        Player sleeper = level.getNearestPlayer(getX(), getY(), getZ(), SMELLS_SLEEP, e -> e instanceof Player p && p.isSleeping() && !p.isSpectator()
                && (BloodMoon.isActive(level) || !NightDangers.nearFire(level, p.position(), 10)));
        if (sleeper == null || !drift(level, sleeper.position(), 0, 2)) return;
        nightmare(sleeper);
        if (!sleeper.isCreative()) setTarget(sleeper);
    }

    /** What a sleeper wakes to. */
    static void nightmare(Player sleeper) {
        sleeper.stopSleeping();
        Sanity.set(sleeper, Sanity.of(sleeper) - NIGHTMARE);
        sleeper.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120));
        if (sleeper instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.mechanical.mara.sleep").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
    }

    /** Up in smoke here, down again {@code min} to {@code max} blocks from {@code at}. False if there was no room. */
    boolean drift(ServerLevel level, Vec3 at, double min, double max) {
        for (int i = 0; i < 24; i++) {
            float a = random.nextFloat() * Mth.TWO_PI;
            double r = Mth.lerp(random.nextDouble(), min, max);
            BlockPos to = NightMagic.standing(level, BlockPos.containing(at.x + Mth.cos(a) * r, at.y, at.z + Mth.sin(a) * r));
            if (to == null || !level.noCollision(this, getBoundingBox().move(to.getX() + 0.5 - getX(), to.getY() - getY(), to.getZ() + 0.5 - getZ()))) continue;
            puff(level, 24);
            playSound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 0.6F);
            teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
            getNavigation().stop();
            puff(level, 24);
            ready = tickCount + 120;
            return true;
        }
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && isAlive() && !isNoAi() && tickCount >= ready && source.getEntity() instanceof LivingEntity by)
            drift(level, by.position().subtract(Vec3.directionFromRotation(0, by.getYRot()).scale(4)), 0, 2); // behind their back
        return hurt;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (!super.doHurtTarget(level, target)) return false;
        if (target instanceof Player p) {
            Sanity.set(p, Sanity.of(p) - CLAWS);
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60));
        }
        return true;
    }

    @Override
    public boolean causeFallDamage(double distance, float modifier, DamageSource source) {
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {}

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SOUL_ESCAPE.value();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PHANTOM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PHANTOM_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.55F + random.nextFloat() * 0.1F;
    }
}
