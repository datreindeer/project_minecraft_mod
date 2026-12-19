package com.mechanical.ritual.boss;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.ritual.Ritual;
import com.mechanical.ritual.RitualAltarBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Stonehewn, the Mountain ritual boss (docs/ritual-circles-plan.md, "Mountain: The Stonehewn"): a living statue that
 * grows with the ritual level (form B). Every attack has a tell and a way out:
 * <ul>
 * <li>I: buried to the waist, never moves. <b>Stomp</b>: raises a foot (fists, while buried) for 1 s, then a shockwave
 * hits whatever stands on the ground near it (step out of the ring or jump).</li>
 * <li>II: torn free, walks. <b>Boulder Throw</b>: lifts a boulder over its head 1.2 s, then throws it where the target
 * stood when the aim locked (keep moving). <b>Stone Imps</b> crawl out of the ground (arms raised 1 s).</li>
 * <li>III: at half health it sheds its armour (faster, takes more damage); <b>falling rocks</b> drop on marked circles
 * after 1.2 s.</li>
 * <li>IV: stone wings. <b>Dive Slam</b>: crouches 1 s, leaps and slams down on the spot marked when it crouched.
 * Gargoyle elites among the imps.</li>
 * <li>V: true form. Under 40 % health the <b>Heartstone</b> hardens (it takes a tenth of the damage) and pillars rise at
 * opposite sides of the arena; three blows topple a pillar towards it. Two pillars on it within {@link #WINDOW} ticks
 * (one, alone: {@link Stonehewn#participants} 1) stun it and expose the core for double damage.</li>
 * </ul>
 * Takes half again from pickaxes. Its own boss bar outside a ritual (the altar shows one in a ritual). No loot.
 */
public class Stonehewn extends Monster {
    public static final int IDLE = 0, STOMP = 1, THROW = 2, CALL = 3, ROCKS = 4, SHED = 5, LEAP = 6, AIR = 7, SLAM = 8, STUNNED = 9, RISE = 10;
    /** When each move strikes (its tell before), and when it is over. */
    public static final int STOMP_TELL = 20, STOMP_END = 34, THROW_TELL = 24, THROW_LOCK = 18, THROW_END = 36, CALL_TELL = 20,
            CALL_END = 32, ROCKS_TELL = 24, ROCKS_END = 40, SHED_AT = 15, SHED_END = 30, LEAP_TELL = 20, AIR_TICKS = 16, SLAM_END = 26,
            RISE_AT = 16, RISE_END = 30;
    /** Co-op Heartstone: both pillars must land on it within this many ticks; how long a stun lasts (solo: shorter). */
    public static final int WINDOW = 120, STUN_COOP = 160, STUN_SOLO = 80;
    static final float[] SIZE = {1.5F, 1.8F, 2.1F, 2.45F, 2.8F};
    static final double[] SPEED = {0, 0.17, 0.19, 0.22, 0.24};
    static final double PILLAR_OFFSET = 6;

    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(Stonehewn.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(Stonehewn.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ARMOUR = SynchedEntityData.defineId(Stonehewn.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> HEART = SynchedEntityData.defineId(Stonehewn.class, EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions MARK = new DustParticleOptions(0xFF7A12, 1.4F);

    private final ServerBossEvent bossEvent = new ServerBossEvent(getUUID(), Component.translatable("entity.mechanical.stonehewn"),
            BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
    int participants = 1;
    private int actionTicks, cooldown = 50, callCooldown, stunFor;
    private long firstPillarAt = -1;
    private @Nullable Vec3 home, spot, leapFrom;
    private final List<Vec3> rocks = new ArrayList<>();
    private @Nullable StonehewnBoulder held;

    // client: the pose it comes from
    private int clientActionStart = -100;

    public Stonehewn(EntityType<? extends Stonehewn> type, Level level) {
        super(type, level);
        xpReward = 0;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, Ritual.bossHealth(1, 1)).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.ARMOR, 6).add(Attributes.MOVEMENT_SPEED, 0.17).add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.STEP_HEIGHT, 1.0);
    }

    /** The boss of a Mountain ritual of this level, for this many players, standing at {@code pos} (added to the level). */
    public static LivingEntity spawnForRitual(ServerLevel level, Vec3 pos, int ritualLevel, int participants) {
        Stonehewn s = StonehewnSetup.STONEHEWN.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        s.snapTo(pos.x, pos.y, pos.z, level.getRandom().nextFloat() * 360, 0);
        s.setup(ritualLevel, participants);
        s.addTag(Ritual.BOSS_TAG); // before it is seen, so no player gets its own bar beside the altar's
        level.addFreshEntity(s);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE.defaultBlockState()), pos.x, pos.y + 1, pos.z, 80, 1.5, 1, 1.5, 0.1);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 3, 0.4F);
        return s;
    }

    /** Level (1-5) and party size: size, health, speed. Health starts full. */
    public void setup(int ritualLevel, int participants) {
        this.participants = Math.max(1, participants);
        entityData.set(LEVEL, Mth.clamp(ritualLevel, 1, Ritual.LEVELS));
        applyLevel();
        float hp = Ritual.bossHealth(ritualLevel(), this.participants);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        setHealth(hp);
    }

    private void applyLevel() {
        int l = ritualLevel();
        getAttribute(Attributes.SCALE).setBaseValue(SIZE[l - 1]);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(SPEED[l - 1] * (armour() ? 1 : 1.3));
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(6 + 2 * l);
        refreshDimensions();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACTION, IDLE);
        data.define(LEVEL, 1);
        data.define(ARMOUR, true);
        data.define(HEART, false);
    }

    @Override
    protected void registerGoals() {
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    public int ritualLevel() {
        return entityData.get(LEVEL);
    }

    public int action() {
        return entityData.get(ACTION);
    }

    public boolean armour() {
        return entityData.get(ARMOUR);
    }

    public boolean heart() {
        return entityData.get(HEART);
    }

    public boolean buried() {
        return ritualLevel() == 1;
    }

    /** Starts a move (its tell first). */
    public void begin(int action) {
        entityData.set(ACTION, action);
        actionTicks = 0;
    }

    /** Ticks into the current action (server). */
    int actionTicks() {
        return actionTicks;
    }

    /** Buried, it is only its upper half: a lower box. */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        EntityDimensions d = super.getDefaultDimensions(pose);
        return buried() ? EntityDimensions.scalable(d.width() * 1.3F, d.height() * 0.75F) : d;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (LEVEL.equals(key)) refreshDimensions();
        if (ACTION.equals(key) && level().isClientSide()) clientActionStart = tickCount;
    }

    // ------------------------------------------------------------------ who it hurts

    /** Whoever it may strike: not itself, its brood, other ritual monsters, creative or spectating players. */
    boolean foe(LivingEntity e) {
        return e != this && e.isAlive() && !(e instanceof Stonehewn) && !(e instanceof StonehewnImp)
                && !e.entityTags().contains(Ritual.MOB_TAG) && !(e instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    /** Strikes every foe within {@code radius} (horizontal) of {@code at}; {@code grounded}: only those standing on the ground. */
    int strike(ServerLevel level, Vec3 at, double radius, float damage, double push, boolean grounded) {
        int n = 0;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius, 2.5, radius), this::foe)) {
            double dx = e.getX() - at.x, dz = e.getZ() - at.z, d = Math.sqrt(dx * dx + dz * dz);
            if (d > radius || (grounded && !e.onGround()) || e.getY() > at.y + 2.5) continue;
            e.hurtServer(level, damageSources().mobAttack(this), damage * (float) (1 - 0.35 * d / radius));
            double k = d < 1.0E-3 ? 0 : push * (1 - 0.4 * d / radius) / d;
            e.push(dx * k, 0.45, dz * k);
            n++;
        }
        return n;
    }

    float stompRadius() {
        return 2.5F + getBbWidth() * 0.9F;
    }

    // ------------------------------------------------------------------ the fight

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        bossEvent.setProgress(getHealth() / getMaxHealth());
        if (entityTags().contains(Ritual.BOSS_TAG) && !bossEvent.getPlayers().isEmpty()) bossEvent.removeAllPlayers(); // the altar's bar
        if (home == null) home = position();
        LivingEntity target = getTarget();
        if (target != null && !foe(target)) {
            setTarget(null);
            target = null;
        }
        if (callCooldown > 0) callCooldown--;
        if (action() == IDLE) {
            if (ritualLevel() >= 3 && armour() && getHealth() < getMaxHealth() * 0.5F) begin(SHED);
            else if (ritualLevel() >= 5 && !armour() && !heart() && getHealth() < getMaxHealth() * 0.4F) {
                entityData.set(HEART, true);
                tell(level, participants > 1 ? "message.mechanical.stonehewn.heartstone" : "message.mechanical.stonehewn.heartstone_solo");
                begin(RISE);
            } else if (heart() && firstPillarAt >= 0 && level.getGameTime() - firstPillarAt > WINDOW) {
                firstPillarAt = -1; // the second one was too late: both rise again
                begin(RISE);
            }
        }
        actionTicks++;
        switch (action()) {
            case STOMP -> stomp(level);
            case THROW -> doThrow(level, target);
            case CALL -> call(level);
            case ROCKS -> rocks(level);
            case SHED -> shed(level);
            case LEAP -> leap(level, target);
            case AIR -> air(level);
            case SLAM -> { if (actionTicks >= SLAM_END) rest(40); }
            case STUNNED -> stunned(level);
            case RISE -> rise(level);
            default -> idle(level, target);
        }
        if (action() != AIR && action() != STUNNED && target != null) face(target.position());
    }

    private void idle(ServerLevel level, @Nullable LivingEntity target) {
        if (target == null) {
            getNavigation().stop();
            return;
        }
        double d = Math.sqrt(distanceToSqr(target));
        if (!buried()) {
            if (d > getBbWidth() / 2 + 2.5) getNavigation().moveTo(target, 1.0);
            else getNavigation().stop();
        }
        if (--cooldown > 0) return;
        List<Integer> moves = new ArrayList<>();
        if (d < stompRadius() + 1.5) moves.addAll(List.of(STOMP, STOMP, STOMP));
        if (ritualLevel() >= 2) {
            if (d > 4) moves.addAll(List.of(THROW, THROW));
            if (callCooldown <= 0 && kin().size() < maxKin()) moves.add(CALL);
        }
        if (ritualLevel() >= 3 && !armour()) moves.addAll(List.of(ROCKS, ROCKS));
        if (ritualLevel() >= 4 && d > 4) moves.addAll(List.of(LEAP, LEAP));
        if (moves.isEmpty()) {
            cooldown = 10;
            return;
        }
        getNavigation().stop();
        begin(moves.get(getRandom().nextInt(moves.size())));
    }

    private void rest(int ticks) {
        cooldown = ticks - 3 * ritualLevel() + getRandom().nextInt(20) + (heart() ? 30 : 0);
        begin(IDLE);
    }

    private void face(Vec3 at) {
        if (buried() && action() != IDLE && action() != STOMP) return;
        float want = (float) Math.toDegrees(Math.atan2(at.z - getZ(), at.x - getX())) - 90;
        setYRot(Mth.approachDegrees(getYRot(), want, action() == IDLE ? 6 : 3));
        yBodyRot = yHeadRot = getYRot();
    }

    // ---- Stomp

    private void stomp(ServerLevel level) {
        Vec3 c = position();
        if (actionTicks == 1) cry(SoundEvents.GRINDSTONE_USE, 2, 0.4F);
        if (actionTicks < STOMP_TELL && actionTicks % 4 == 0) ring(level, c, stompRadius(), MARK); // where the wave will run
        if (actionTicks == STOMP_TELL) {
            strike(level, c, stompRadius(), 5 + 2 * ritualLevel(), 1.3, true);
            cry(SoundEvents.ANVIL_LAND, 2.5F, 0.45F);
            cry(SoundEvents.DEEPSLATE_BREAK, 3, 0.5F);
            BlockState floor = level.getBlockState(blockPosition().below());
            for (double r = 1; r <= stompRadius(); r += 1)
                ring(level, c, r, new BlockParticleOption(ParticleTypes.BLOCK, floor.isAir() ? Blocks.STONE.defaultBlockState() : floor));
            level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y + 0.3, c.z, 1, 0, 0, 0, 0);
        }
        if (actionTicks >= STOMP_END) rest(45);
    }

    // ---- Boulder Throw

    private void doThrow(ServerLevel level, @Nullable LivingEntity target) {
        if (actionTicks == 1) {
            held = StonehewnSetup.BOULDER.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (held != null) {
                held.hold(this, 4 + 2 * ritualLevel(), 2.0F, 1.4F);
                level.addFreshEntity(held);
            }
            cry(SoundEvents.DEEPSLATE_BREAK, 2, 0.6F);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), getX(), getY() + 0.2, getZ(), 30, 1, 0.2, 1, 0.1);
        }
        if (target != null && actionTicks <= THROW_LOCK) spot = target.position();
        if (spot != null && actionTicks > THROW_LOCK && actionTicks % 3 == 0) ring(level, spot, 1.8, MARK);
        if (actionTicks == THROW_TELL) {
            if (held != null && held.isAlive() && spot != null) {
                held.release(spot);
                cry(SoundEvents.IRON_GOLEM_ATTACK, 2, 0.5F);
            } else if (held != null) held.discard();
            held = null;
        }
        if (actionTicks >= THROW_END) rest(50);
    }

    // ---- Stone Imps and Gargoyles

    List<StonehewnImp> kin() {
        return level().getEntitiesOfClass(StonehewnImp.class, getBoundingBox().inflate(32), i -> i.isAlive() && getUUID().equals(i.owner()));
    }

    int maxKin() {
        return 2 + ritualLevel() + participants - 1;
    }

    private void call(ServerLevel level) {
        if (actionTicks < CALL_TELL && actionTicks % 4 == 0)
            for (int i = 0; i < 4; i++) {
                double a = getRandom().nextDouble() * Math.PI * 2, r = getBbWidth() / 2 + 1.5 + getRandom().nextDouble() * 1.5;
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), getX() + Math.cos(a) * r, getY() + 0.1,
                        getZ() + Math.sin(a) * r, 6, 0.2, 0.05, 0.2, 0.05);
            }
        if (actionTicks == 1) cry(SoundEvents.RAVAGER_ROAR, 2, 0.6F);
        if (actionTicks == CALL_TELL) {
            int room = maxKin() - kin().size(), n = Math.min(room, 1 + ritualLevel() / 2 + (participants - 1));
            long elites = kin().stream().filter(StonehewnImp::elite).count();
            for (int i = 0; i < n; i++) {
                StonehewnImp imp = StonehewnSetup.IMP.get().create(level, EntitySpawnReason.MOB_SUMMONED);
                if (imp == null) continue;
                double a = Math.PI * 2 * i / Math.max(1, n) + getRandom().nextDouble(), r = getBbWidth() / 2 + 1.8;
                imp.snapTo(getX() + Math.cos(a) * r, getY() + 0.1, getZ() + Math.sin(a) * r, (float) Math.toDegrees(a), 0);
                imp.setOwner(getUUID());
                if (ritualLevel() >= 4 && elites < 2 && i == 0) {
                    imp.makeElite();
                    elites++;
                }
                imp.setTarget(getTarget());
                level.addFreshEntity(imp);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, imp.getX(), imp.getY() + 0.3, imp.getZ(), 8, 0.3, 0.2, 0.3, 0.02);
            }
            cry(SoundEvents.STONE_BREAK, 2, 0.6F);
            callCooldown = 300;
        }
        if (actionTicks >= CALL_END) rest(30);
    }

    // ---- falling rocks

    private void rocks(ServerLevel level) {
        if (actionTicks == 1) {
            rocks.clear();
            for (Player p : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(16), this::foe)) rocks.add(p.position());
            Vec3 c = centre();
            for (int i = 0; i < 2 + ritualLevel() / 2; i++) {
                double a = getRandom().nextDouble() * Math.PI * 2, r = 2 + getRandom().nextDouble() * 4.5;
                rocks.add(new Vec3(c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r));
            }
            cry(SoundEvents.DEEPSLATE_BREAK, 2.5F, 0.4F);
        }
        if (actionTicks % 3 == 0 && actionTicks < ROCKS_TELL + 8)
            for (Vec3 r : rocks) {
                ring(level, r, 1.6, MARK);
                level.sendParticles(ParticleTypes.ASH, r.x, r.y + 5, r.z, 3, 0.6, 0.3, 0.6, 0);
            }
        if (actionTicks == ROCKS_TELL)
            for (Vec3 r : rocks) {
                StonehewnBoulder b = StonehewnSetup.BOULDER.get().create(level, EntitySpawnReason.MOB_SUMMONED);
                if (b == null) continue;
                b.drop(this, r.add(0, 5.5, 0), 4 + 2 * ritualLevel(), 1.6F);
                level.addFreshEntity(b);
            }
        if (actionTicks >= ROCKS_END) rest(50);
    }

    // ---- phase 2: the armour falls

    private void shed(ServerLevel level) {
        if (actionTicks == 1) cry(SoundEvents.IRON_GOLEM_DAMAGE, 2.5F, 0.4F);
        if (actionTicks == SHED_AT) {
            entityData.set(ARMOUR, false);
            applyLevel();
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.POLISHED_ANDESITE.defaultBlockState()), getX(),
                    getY() + getBbHeight() * 0.7, getZ(), 120, getBbWidth() * 0.5, getBbHeight() * 0.3, getBbWidth() * 0.5, 0.2);
            cry(SoundEvents.STONE_BREAK, 3, 0.5F);
            cry(SoundEvents.ANVIL_LAND, 2, 0.6F);
            tell(level, "message.mechanical.stonehewn.shed");
        }
        if (actionTicks >= SHED_END) rest(30);
    }

    // ---- Dive Slam

    private void leap(ServerLevel level, @Nullable LivingEntity target) {
        if (actionTicks == 1) {
            spot = target != null ? target.position() : position();
            cry(SoundEvents.ENDER_DRAGON_FLAP, 2, 0.5F);
        }
        if (spot != null && actionTicks % 3 == 0) ring(level, spot, slamRadius(), MARK);
        if (actionTicks >= LEAP_TELL) {
            leapFrom = position();
            noPhysics = true;
            setNoGravity(true);
            getNavigation().stop();
            begin(AIR);
            cry(SoundEvents.ENDER_DRAGON_FLAP, 3, 0.4F);
        }
    }

    float slamRadius() {
        return 2.0F + getBbWidth() * 0.5F;
    }

    private void air(ServerLevel level) {
        if (spot == null || leapFrom == null) {
            land();
            rest(20);
            return;
        }
        if (actionTicks % 3 == 0) ring(level, spot, slamRadius(), MARK);
        float f = Math.min(1, actionTicks / (float) AIR_TICKS);
        Vec3 want = leapFrom.lerp(spot, f).add(0, Math.sin(Math.PI * f) * 3.5, 0);
        setDeltaMovement(want.subtract(position()));
        face(spot);
        if (actionTicks >= AIR_TICKS) {
            land();
            snapTo(spot.x, spot.y, spot.z, getYRot(), 0);
            strike(level, spot, slamRadius(), 7 + 2 * ritualLevel(), 1.5, false);
            for (double r = 1; r <= slamRadius() + 1; r += 0.8) ring(level, spot, r, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE.defaultBlockState()));
            level.sendParticles(ParticleTypes.EXPLOSION, spot.x, spot.y + 0.4, spot.z, 2, 0.6, 0, 0.6, 0);
            cry(SoundEvents.ANVIL_LAND, 3, 0.35F);
            cry(SoundEvents.DEEPSLATE_BREAK, 3, 0.4F);
            begin(SLAM);
        }
    }

    private void land() {
        noPhysics = false;
        setNoGravity(false);
        setDeltaMovement(Vec3.ZERO);
    }

    // ---- Heartstone (V)

    /** The middle of its arena (the altar of the ritual it stands in), else where it first stood. */
    Vec3 centre() {
        for (RitualAltarBlockEntity a : Ritual.RUNNING)
            if (a.getLevel() == level() && a.inArena(blockPosition())) return a.centre();
        return home != null ? home : position();
    }

    List<StonehewnPillar> pillars() {
        return level().getEntitiesOfClass(StonehewnPillar.class, getBoundingBox().inflate(24), p -> p.isAlive() && getUUID().equals(p.owner()));
    }

    /** Pillars at opposite sides of the arena (one alone); those still standing are kept. */
    void raisePillars(ServerLevel level) {
        Vec3 c = centre();
        List<StonehewnPillar> standing = pillars();
        int n = participants > 1 ? 2 : 1;
        for (int i = 0; i < n; i++) {
            Vec3 at = c.add(i == 0 ? PILLAR_OFFSET : -PILLAR_OFFSET, 0, 0);
            if (standing.stream().anyMatch(p -> !p.falling() && p.position().distanceToSqr(at) < 4)) continue;
            StonehewnPillar p = StonehewnSetup.PILLAR.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (p == null) continue;
            p.snapTo(at.x, at.y, at.z, 0, 0);
            p.setOwner(getUUID());
            level.addFreshEntity(p);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), at.x, at.y + 0.5, at.z, 60, 0.8, 0.6, 0.8, 0.15);
        }
    }

    private void rise(ServerLevel level) {
        if (actionTicks == 1) cry(SoundEvents.RAVAGER_ROAR, 3, 0.35F);
        if (actionTicks == RISE_AT) raisePillars(level);
        if (actionTicks >= RISE_END) rest(40);
    }

    /** A pillar came down: on it ({@code hit}) or beside it. */
    void pillarFell(boolean hit) {
        if (!(level() instanceof ServerLevel level) || !hit || !heart()) return;
        cry(SoundEvents.IRON_GOLEM_DAMAGE, 3, 0.3F);
        if (participants <= 1) {
            stun(level, STUN_SOLO);
            return;
        }
        long now = level.getGameTime();
        if (firstPillarAt >= 0 && now - firstPillarAt <= WINDOW) {
            firstPillarAt = -1;
            stun(level, STUN_COOP);
        } else {
            firstPillarAt = now;
            tell(level, "message.mechanical.stonehewn.one_pillar");
        }
    }

    private void stun(ServerLevel level, int ticks) {
        if (held != null) held.discard();
        held = null;
        land();
        stunFor = ticks;
        begin(STUNNED);
        getNavigation().stop();
        tell(level, "message.mechanical.stonehewn.exposed");
        level.sendParticles(ParticleTypes.LAVA, getX(), getY() + getBbHeight() * 0.6, getZ(), 30, 0.5, 0.5, 0.5, 0.1);
    }

    private void stunned(ServerLevel level) {
        setDeltaMovement(0, getDeltaMovement().y, 0);
        if (actionTicks % 5 == 0) level.sendParticles(ParticleTypes.FLAME, getX(), getY() + getBbHeight() * 0.6, getZ(), 4, 0.3, 0.3, 0.3, 0.02);
        if (actionTicks < stunFor) return;
        if (heart()) begin(RISE);
        else rest(30);
    }

    /** Damage it takes is multiplied by this (before the pickaxe's bonus): the Heartstone, the shed armour, the open core. */
    public float damageFactor() {
        if (heart()) return action() == STUNNED ? 2.0F : 0.1F;
        return armour() ? 1.0F : 1.25F;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            amount *= damageFactor();
            ItemStack weapon = source.getWeaponItem();
            if (weapon != null && weapon.is(ItemTags.PICKAXES)) amount *= 1.5F;
            if (heart() && action() != STUNNED) { // the hardened core rings the blow off
                level.sendParticles(ParticleTypes.CRIT, getX(), getY() + getBbHeight() * 0.6, getZ(), 6, 0.4, 0.4, 0.4, 0.2);
                cry(SoundEvents.ANVIL_LAND, 0.6F, 1.6F);
            }
        }
        return super.hurtServer(level, source, amount);
    }

    // ------------------------------------------------------------------ small things

    private void ring(ServerLevel level, Vec3 c, double r, net.minecraft.core.particles.ParticleOptions particle) {
        int n = Math.max(8, (int) (r * 7));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            level.sendParticles(particle, c.x + Math.cos(a) * r, c.y + 0.15, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    private void cry(SoundEvent sound, float volume, float pitch) {
        if (!isSilent()) level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    private void tell(ServerLevel level, String key) {
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(24))) p.sendOverlayMessage(Component.translatable(key));
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) crumbleAll(level);
    }

    /** Its brood and pillars go with it. */
    private void crumbleAll(ServerLevel level) {
        for (StonehewnImp i : kin()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), i.getX(), i.getY() + 0.3, i.getZ(), 20, 0.3, 0.3, 0.3, 0.1);
            i.discard();
        }
        for (StonehewnPillar p : pillars()) p.crumble(level);
        if (held != null) held.discard();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason == RemovalReason.DISCARDED && level() instanceof ServerLevel level) crumbleAll(level);
        super.remove(reason);
        bossEvent.removeAllPlayers();
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (!entityTags().contains(Ritual.BOSS_TAG)) bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void checkFallDamage(double dy, boolean onGround, BlockState state, BlockPos pos) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("ritual_level", ritualLevel());
        out.putInt("participants", participants);
        out.putBoolean("armour", armour());
        out.putBoolean("heartstone", heart());
    }

    /** Also how {@code /summon mechanical:stonehewn ~ ~ ~ {ritual_level:5}} picks a level (full health then). */
    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        participants = Math.max(1, in.getIntOr("participants", 1));
        entityData.set(ARMOUR, in.getBooleanOr("armour", true));
        entityData.set(HEART, in.getBooleanOr("heartstone", false));
        int l = Mth.clamp(in.getIntOr("ritual_level", 1), 1, Ritual.LEVELS);
        if (l != ritualLevel() && getHealth() >= getMaxHealth()) setup(l, participants);
        else {
            entityData.set(LEVEL, l);
            applyLevel();
        }
    }

    // ------------------------------------------------------------------ client

    /** Ticks since the current action began, on the client. */
    public float clientActionTime(float partial) {
        return tickCount - clientActionStart + partial;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128 * 128;
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.GRINDSTONE_USE;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.RAVAGER_STEP, 1.2F, 0.5F);
    }

    @Override
    public float getVoicePitch() {
        return 0.4F + random.nextFloat() * 0.1F;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }
}
