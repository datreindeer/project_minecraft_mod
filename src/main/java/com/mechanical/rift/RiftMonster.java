package com.mechanical.rift;

import com.mechanical.people.StoneWatchers;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The creatures of the Rift's island. They stand at their posts (RiftIsland), are never saved, and are all there again
 * the next time somebody comes, all but the Gatewarden once it has fallen. Each has one trick of its own: the husk bursts
 * in embers, the wretch (the source of Ashen Hide) springs at you, the wraith drags you toward it (and so toward the edge), the acolyte burns from afar and keeps its distance,
 * the knight is hard to hurt and hits hard, the Gatewarden slams the ground. Models and skins: scripts/gen_rift_monsters.py.
 */
public class RiftMonster extends Monster {
    public enum Kind {
        ASH_HUSK(26, 4, 0.27, 0, 0.0, 5),
        ASHEN_WRETCH(18, 3, 0.31, 0, 0.0, 4),
        CHAIN_WRAITH(24, 3, 0.24, 2, 0.1, 8),
        BLOODBOUND_KNIGHT(50, 8, 0.23, 12, 0.6, 12),
        EYE_ACOLYTE(28, 3, 0.25, 2, 0.1, 10),
        GATEWARDEN(260, 12, 0.23, 14, 1.0, 60);

        public final int health, damage, armour, xp;
        public final double speed, steady;

        Kind(int health, int damage, double speed, int armour, double steady, int xp) {
            this.health = health;
            this.damage = damage;
            this.speed = speed;
            this.armour = armour;
            this.steady = steady;
            this.xp = xp;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public AttributeSupplier.Builder attributes() {
            return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.ATTACK_DAMAGE, damage)
                    .add(Attributes.MOVEMENT_SPEED, speed).add(Attributes.ARMOR, armour)
                    .add(Attributes.KNOCKBACK_RESISTANCE, steady).add(Attributes.FOLLOW_RANGE, 28.0);
        }
    }

    /** Ticks left of working its trick, for the model. */
    private static final EntityDataAccessor<Integer> CASTING = SynchedEntityData.defineId(RiftMonster.class, EntityDataSerializers.INT);
    public static final int CAST_TICKS = 20;

    private final Kind kind;
    private int cooldown = 60;
    private ServerBossEvent boss;

    public RiftMonster(Kind kind, EntityType<? extends RiftMonster> type, Level level) {
        super(type, level);
        this.kind = kind;
        this.xpReward = kind.xp;
    }

    public Kind kind() {
        return kind;
    }

    public int casting() {
        return entityData.get(CASTING);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CASTING, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new LeapAtTargetGoal(this, 0.38F) {
            @Override
            public boolean canUse() {
                return kind() == Kind.ASHEN_WRETCH && super.canUse();
            }
        });
        // the acolyte does not close in (see its trick); everyone else does. No wandering: the ledges are narrow
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false) {
            @Override
            public boolean canUse() {
                return (kind() != Kind.EYE_ACOLYTE || tooClose()) && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return (kind() != Kind.EYE_ACOLYTE || tooClose()) && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    private boolean tooClose() {
        LivingEntity target = getTarget();
        return target != null && distanceToSqr(target) < 16;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (casting() > 0) entityData.set(CASTING, casting() - 1);
        if (boss != null) boss.setProgress(getHealth() / getMaxHealth());
        LivingEntity target = getTarget();
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (target == null || !target.isAlive() || !hasLineOfSight(target)) return;
        double far = distanceTo(target);
        switch (kind) {
            case CHAIN_WRAITH -> {
                if (far > 4 && far < 15) drag(level, target);
            }
            case EYE_ACOLYTE -> {
                if (far < 22) gaze(level, target);
            }
            case GATEWARDEN -> {
                if (far < 9) slam(level);
            }
            default -> {
            }
        }
    }

    private void cast(int wait) {
        cooldown = wait;
        entityData.set(CASTING, CAST_TICKS);
        getNavigation().stop();
    }

    /** A chain flies out and hauls its catch in. */
    private void drag(ServerLevel level, LivingEntity target) {
        cast(110);
        Vec3 pull = position().subtract(target.position()).multiply(1, 0, 1).normalize().scale(1.15);
        beam(level, target, ParticleTypes.CRIT);
        target.hurtServer(level, damageSources().mobAttack(this), 2.0F);
        target.setDeltaMovement(pull.x, 0.42, pull.z);
        target.syncVelocity = true;
        level.playSound(null, blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.HOSTILE, 1.4F, 0.5F);
    }

    /** The eye that is its face burns what it looks at. */
    private void gaze(ServerLevel level, LivingEntity target) {
        cast(70);
        beam(level, target, ParticleTypes.FLAME);
        target.hurtServer(level, damageSources().indirectMagic(this, this), 5.0F);
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100), this);
        level.playSound(null, blockPosition(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 1.0F, 0.6F);
    }

    /** The ground leaps: everyone near and on their feet is thrown. */
    private void slam(ServerLevel level) {
        cast(130);
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(7, 2, 7), p -> !p.isSpectator())) {
            if (!p.onGround() || !p.hurtServer(level, damageSources().mobAttack(this), 7.0F)) continue;
            Vec3 away = p.position().subtract(position()).multiply(1, 0, 1).normalize();
            p.setDeltaMovement(away.x * 0.9, 0.65, away.z * 0.9);
            p.syncVelocity = true;
        }
        for (int i = 0; i < 80; i++) {
            double a = i * Math.PI / 40, r = 1.5 + (i % 4) * 1.4;
            level.sendParticles(ParticleTypes.LARGE_SMOKE, getX() + Math.cos(a) * r, getY() + 0.15, getZ() + Math.sin(a) * r, 1, 0.1, 0.05, 0.1, 0.01);
            if (i % 2 == 0) level.sendParticles(ParticleTypes.FLAME, getX() + Math.cos(a) * r, getY() + 0.1, getZ() + Math.sin(a) * r, 1, 0, 0.1, 0, 0.02);
        }
        level.playSound(null, blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.0F, 0.5F);
    }

    private void beam(ServerLevel level, LivingEntity target, ParticleOptions particle) {
        Vec3 from = getEyePosition(), to = target.position().add(0, target.getBbHeight() * 0.6, 0);
        int steps = (int) (from.distanceTo(to) * 3) + 2;
        for (int i = 0; i <= steps; i++) {
            Vec3 p = from.lerp(to, (double) i / steps);
            level.sendParticles(particle, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0);
            if (i % 3 == 0) level.sendParticles(StoneWatchers.mote(0xE8140C), p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0);
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!(level() instanceof ServerLevel level)) return;
        if (kind == Kind.ASH_HUSK) {
            level.sendParticles(ParticleTypes.LAVA, getX(), getY() + 1, getZ(), 12, 0.3, 0.4, 0.3, 0);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 16, 0.3, 0.5, 0.3, 0.03);
        }
        if (kind == Kind.GATEWARDEN) {
            RiftData.get(level.getServer()).fell(RiftCreatures.islandAt(blockPosition()));
            if (boss != null) boss.removeAllPlayers();
            for (ServerPlayer p : level.getPlayers(p -> p.distanceToSqr(this) < 48 * 48))
                com.mechanical.FirePit.award(p, "wilderness/rift_gatewarden");
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (kind != Kind.GATEWARDEN) return;
        if (boss == null) boss = new ServerBossEvent(getUUID(), Component.translatable("entity.mechanical.gatewarden"),
                BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        boss.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (boss != null) boss.removePlayer(player);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return switch (kind) {
            case ASH_HUSK -> SoundEvents.HUSK_AMBIENT;
            case ASHEN_WRETCH -> SoundEvents.ZOMBIE_VILLAGER_AMBIENT;
            case CHAIN_WRAITH -> SoundEvents.VEX_AMBIENT;
            case BLOODBOUND_KNIGHT -> SoundEvents.WITHER_SKELETON_AMBIENT;
            case EYE_ACOLYTE -> SoundEvents.ILLUSIONER_AMBIENT;
            case GATEWARDEN -> SoundEvents.IRON_GOLEM_REPAIR;
        };
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return switch (kind) {
            case ASH_HUSK -> SoundEvents.HUSK_HURT;
            case ASHEN_WRETCH -> SoundEvents.ZOMBIE_VILLAGER_HURT;
            case CHAIN_WRAITH -> SoundEvents.VEX_HURT;
            case BLOODBOUND_KNIGHT -> SoundEvents.WITHER_SKELETON_HURT;
            case EYE_ACOLYTE -> SoundEvents.ILLUSIONER_HURT;
            case GATEWARDEN -> SoundEvents.IRON_GOLEM_HURT;
        };
    }

    @Override
    protected SoundEvent getDeathSound() {
        return switch (kind) {
            case ASH_HUSK -> SoundEvents.HUSK_DEATH;
            case ASHEN_WRETCH -> SoundEvents.ZOMBIE_VILLAGER_DEATH;
            case CHAIN_WRAITH -> SoundEvents.VEX_DEATH;
            case BLOODBOUND_KNIGHT -> SoundEvents.WITHER_SKELETON_DEATH;
            case EYE_ACOLYTE -> SoundEvents.ILLUSIONER_DEATH;
            case GATEWARDEN -> SoundEvents.IRON_GOLEM_DEATH;
        };
    }

    @Override
    public float getVoicePitch() {
        return kind == Kind.GATEWARDEN ? 0.5F : kind == Kind.ASHEN_WRETCH ? 1.35F : 0.75F;
    }
}
