package com.mechanical.rift;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.people.StoneWatchers;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The Sunless One, lord of the Rift, on the Throne of the Eye (docs/corrupt-dimension-plan.md). Three phases by what is
 * left of him. The gaze: a beam from his eye sweeps the arena, and only a pillar between saves you. The pillars fall: he
 * calls his guard, and one by one the cover comes down. The open eye: nothing touches him but while he gathers his light;
 * hurt him enough then and the burst never comes. Stronger for every challenger who stands there when he rises.
 */
public class RiftBoss extends Monster {
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(RiftBoss.class, EntityDataSerializers.INT);
    /** Ticks left of the gaze, or of gathering light: synced, for the model. */
    private static final EntityDataAccessor<Integer> CASTING = SynchedEntityData.defineId(RiftBoss.class, EntityDataSerializers.INT);
    public static final float BASE_HEALTH = 500, HEALTH_PER_EXTRA = 0.6F;
    public static final int GAZE_TICKS = 100, CHARGE_TICKS = 90;
    /** How much of his health, dealt while he gathers light, breaks the burst. */
    private static final float BREAKS = 0.07F;
    /** The arena's floor above the Ichor, and how far from its middle it reaches; its middle lies this far north of the island's. */
    public static final int ARENA_UP = 181, ARENA_RADIUS = 34, ARENA_NORTH = 540, PILLAR_RING = 25;

    private final ServerBossEvent bar = new ServerBossEvent(getUUID(), Component.translatable("entity.mechanical.sunless_one"),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_6);
    private int wait = 80, summonIn = 100, toppleIn = 160, pulseIn = 40;
    private double beamFrom, beamTurn;
    private float chargedFrom;
    private final List<Integer> standing = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5, 6, 7));
    private int said = 1;

    public RiftBoss(EntityType<? extends RiftBoss> type, Level level) {
        super(type, level);
        this.xpReward = 500;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, BASE_HEALTH).add(Attributes.ATTACK_DAMAGE, 14)
                .add(Attributes.MOVEMENT_SPEED, 0.22).add(Attributes.ARMOR, 12).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 48.0).add(Attributes.STEP_HEIGHT, 1.1);
    }

    /** His health for {@code challengers} of them. */
    public static float health(int challengers) {
        return BASE_HEALTH * (1 + HEALTH_PER_EXTRA * (Math.max(1, challengers) - 1));
    }

    /** 1 while above two thirds, 2 above one third, then 3. */
    public static int phaseAt(float share) {
        return share > 2F / 3 ? 1 : share > 1F / 3 ? 2 : 3;
    }

    public int phase() {
        return entityData.get(PHASE);
    }

    public int casting() {
        return entityData.get(CASTING);
    }

    void rise(int challengers) {
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health(challengers));
        setHealth(getMaxHealth());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PHASE, 1);
        builder.define(CASTING, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true) {
            @Override
            public boolean canUse() {
                return casting() == 0 && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return casting() == 0 && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 48.0F));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    /** The middle of his arena, at its floor. */
    private BlockPos arena() {
        BlockPos middle = Rift.centre(RiftCreatures.islandAt(blockPosition()));
        return new BlockPos(middle.getX(), Rift.SEA + ARENA_UP, middle.getZ() - ARENA_NORTH);
    }

    private List<ServerPlayer> challengers(ServerLevel level) {
        BlockPos c = arena();
        return level.getPlayers(p -> p.isAlive() && !p.isSpectator() && !p.isCreative() && p.getY() > c.getY() - 8
                && Math.hypot(p.getX() - c.getX(), p.getZ() - c.getZ()) < ARENA_RADIUS + 6);
    }

    private Vec3 eye() {
        return position().add(0, getBbHeight() * 0.86, 0);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        bar.setProgress(getHealth() / getMaxHealth());
        int phase = Math.max(phase(), phaseAt(getHealth() / getMaxHealth())); // never back
        if (phase != phase()) entityData.set(PHASE, phase);
        List<ServerPlayer> players = challengers(level);
        if (phase > said) {
            said = phase;
            String key = phase == 2 ? "message.mechanical.rift.boss_pillars" : "message.mechanical.rift.boss_open";
            players.forEach(p -> p.sendSystemMessage(Component.translatable(key)));
            level.playSound(null, blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 4.0F, 0.5F);
            entityData.set(CASTING, 0);
            wait = 60;
        }
        // he does not leave his arena
        BlockPos c = arena();
        if (Math.hypot(getX() - c.getX(), getZ() - c.getZ()) > ARENA_RADIUS - 6 || getY() < c.getY() - 3)
            teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
        if (players.isEmpty()) return;
        if (phase == 3) openEye(level, players);
        else gazing(level, players, phase == 1 ? 90 : 160);
        if (phase == 2) {
            if (--summonIn <= 0) summon(level);
            if (--toppleIn <= 0) topple(level);
        }
    }

    private void gazing(ServerLevel level, List<ServerPlayer> players, int rest) {
        int left = casting();
        if (left == 0) {
            if (--wait > 0) return;
            ServerPlayer mark = players.get(getRandom().nextInt(players.size()));
            double toward = Math.atan2(mark.getZ() - getZ(), mark.getX() - getX());
            int way = getRandom().nextBoolean() ? 1 : -1;
            beamFrom = toward - way * 1.1; // it starts beside its mark and comes sweeping
            beamTurn = way * 4.4 / GAZE_TICKS;
            entityData.set(CASTING, GAZE_TICKS);
            getNavigation().stop();
            level.playSound(null, blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 4.0F, 0.6F);
            return;
        }
        entityData.set(CASTING, left - 1);
        if (left == 1) wait = rest;
        if (left > GAZE_TICKS - 20) return; // a breath to run for cover
        double angle = beamFrom + beamTurn * (GAZE_TICKS - left);
        setYRot((float) Math.toDegrees(angle) - 90);
        yBodyRot = yHeadRot = getYRot();
        Vec3 from = eye(), reach = new Vec3(Math.cos(angle) * 40, getBbHeight() * -0.72, Math.sin(angle) * 40);
        HitResult stop = level.clip(new ClipContext(from, from.add(reach), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 end = stop.getLocation();
        for (double t = 0.08; t < 1; t += 0.05) {
            Vec3 at = from.lerp(end, t);
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 2, 0.08, 0.08, 0.08, 0.005);
        }
        level.sendParticles(ParticleTypes.LAVA, end.x, end.y, end.z, 2, 0.2, 0.1, 0.2, 0);
        if (left % 4 != 0) return;
        for (ServerPlayer p : players) {
            double off = Math.atan2(p.getZ() - getZ(), p.getX() - getX()) - angle;
            off = Math.atan2(Math.sin(off), Math.cos(off));
            if (Math.abs(off) > 0.13 || !hasLineOfSight(p)) continue; // a pillar is all the shelter there is
            if (p.hurtServer(level, damageSources().indirectMagic(this, this), 6.0F)) p.igniteForSeconds(3);
        }
    }

    /** Phase 3: shut and pulsing, then open and gathering light, and a burst unless he is hurt enough meanwhile. */
    private void openEye(ServerLevel level, List<ServerPlayer> players) {
        int left = casting();
        if (left == 0) {
            if (--pulseIn <= 0) {
                pulseIn = 45;
                ring(level, 3.0F);
                players.stream().filter(ServerPlayer::onGround).forEach(p -> p.hurtServer(level, damageSources().magic(), 2.0F));
            }
            if (--wait <= 0) {
                entityData.set(CASTING, CHARGE_TICKS);
                chargedFrom = getHealth();
                getNavigation().stop();
                level.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 4.0F, 0.5F);
            }
            return;
        }
        entityData.set(CASTING, left - 1);
        Vec3 eye = eye();
        for (int i = 0; i < 6; i++) {
            Vec3 from = eye.add(getRandom().nextGaussian() * 3, getRandom().nextGaussian() * 2, getRandom().nextGaussian() * 3);
            Vec3 in = eye.subtract(from).scale(0.09);
            level.sendParticles(ParticleTypes.FLAME, from.x, from.y, from.z, 0, in.x, in.y, in.z, 1);
        }
        boolean broken = chargedFrom - getHealth() >= getMaxHealth() * BREAKS;
        if (broken) {
            entityData.set(CASTING, 0);
            wait = 130;
            level.playSound(null, blockPosition(), SoundEvents.WARDEN_HURT, SoundSource.HOSTILE, 4.0F, 0.5F);
            level.sendParticles(ParticleTypes.EXPLOSION, eye.x, eye.y, eye.z, 6, 0.8, 0.8, 0.8, 0);
        } else if (left == 1) {
            wait = 110;
            ring(level, 9.0F);
            for (ServerPlayer p : players)
                if (hasLineOfSight(p)) p.hurtServer(level, damageSources().indirectMagic(this, this), 16.0F);
            level.playSound(null, blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 4.0F, 0.5F);
        }
    }

    private void ring(ServerLevel level, double fast) {
        for (int i = 0; i < 90; i++) {
            double a = i * Math.PI / 45;
            level.sendParticles(StoneWatchers.mote(i % 3 == 0 ? 0x140406 : 0xE8140C), getX() + Math.cos(a) * 2, getY() + 0.4,
                    getZ() + Math.sin(a) * 2, 0, Math.cos(a), 0.02, Math.sin(a), fast * 0.09);
        }
    }

    private void summon(ServerLevel level) {
        summonIn = 320;
        BlockPos c = arena();
        if (level.getEntitiesOfClass(RiftMonster.class, new AABB(c).inflate(ARENA_RADIUS, 12, ARENA_RADIUS)).size() >= 4) return;
        for (RiftMonster.Kind kind : new RiftMonster.Kind[] {RiftMonster.Kind.ASH_HUSK, RiftMonster.Kind.ASH_HUSK, RiftMonster.Kind.BLOODBOUND_KNIGHT}) {
            RiftMonster guard = RiftCreatures.MONSTERS.get(kind).get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (guard == null) continue;
            double a = getRandom().nextDouble() * Math.PI * 2;
            guard.snapTo(c.getX() + 0.5 + Math.cos(a) * 15, c.getY(), c.getZ() + 0.5 + Math.sin(a) * 15, 0, 0);
            level.addFreshEntity(guard);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, guard.getX(), guard.getY() + 1, guard.getZ(), 30, 0.4, 0.8, 0.4, 0.02);
        }
        level.playSound(null, blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 3.0F, 0.5F);
    }

    /** The blocks of pillar {@code i} as it stands: a cross of five columns on the ring (scripts/rift_keep_inside.py). */
    static List<BlockPos> pillar(BlockPos arena, int i) {
        double a = Math.toRadians(i * 45 + 22.5);
        BlockPos foot = arena.offset((int) Math.round(Math.cos(a) * PILLAR_RING), 0, (int) -Math.round(Math.sin(a) * PILLAR_RING));
        List<BlockPos> out = new ArrayList<>();
        for (int y = 0; y < 16; y++) {
            out.add(foot.above(y));
            for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) out.add(foot.above(y).relative(side));
        }
        return out;
    }

    /** Brings one pillar down to a stump too low to hide behind. */
    private void topple(ServerLevel level) {
        toppleIn = 240;
        if (standing.size() <= 3) return;
        int i = standing.remove(getRandom().nextInt(standing.size()));
        List<BlockPos> blocks = pillar(arena(), i);
        BlockPos foot = blocks.getFirst();
        for (BlockPos pos : blocks) {
            if (pos.getY() <= foot.getY()) continue;
            BlockState was = level.getBlockState(pos);
            if (was.isAir()) continue;
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            if (getRandom().nextInt(3) == 0)
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, was), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.4, 0.4, 0.4, 0.1);
        }
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(foot).inflate(4, 6, 4)))
            p.hurtServer(level, damageSources().generic(), 8.0F);
        level.playSound(null, foot, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3.0F, 0.6F);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (!source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (source.getEntity() == null) return false; // fire, falling rock: nothing of the room harms him
            if (phase() == 3 && casting() == 0) {
                level.playSound(null, blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 2.0F, 0.5F);
                return false;
            }
        }
        return super.hurtServer(level, source, damage);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        bar.removeAllPlayers();
        if (level() instanceof ServerLevel level) RiftVictory.slain(level, RiftCreatures.islandAt(blockPosition()), arena(), challengers(level));
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }

    @Override
    public boolean fireImmune() {
        return true;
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
        return SoundEvents.WARDEN_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WARDEN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WARDEN_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.55F;
    }
}
