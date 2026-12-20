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
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Drowned Mother, the Swamp boss of the Ritual Circles (docs/ritual-circles-plan.md, "Swamp: The Drowned Mother"). One
 * boss that grows with the ritual level (I-V): bigger, more moves, a brighter glow. Every attack has a tell and can be walked
 * out of; none needs a bow.
 * <ul>
 * <li>I: bound to a sunken throne (she never moves). <b>Poison Pools</b>: bubbles rise at a spot for 1.2 s, then a pool of
 * poison lies there for 8 s. <b>Claw Swipe</b> at whoever comes close (arm drawn back first).</li>
 * <li>II: + <b>Mire Pull</b>: her tendril arm rises, mud boils at the target's feet for 1 s; whoever still stands there is
 * dragged to her. Leeches ({@link DrownedMotherLeech}) crawl out of the mire, cling and drain.</li>
 * <li>III: phase 2 at half health: the arena floods ankle-deep (a mire that slows: no water blocks, nothing to clean up)
 * and will-o'-wisps ({@link DrownedMotherWisp}) drift in, lure and burst.</li>
 * <li>IV: awakened: she rises off the throne and walks. <b>Drowning Grasp</b>: a water column at a player's feet for 1.2 s,
 * then she holds who stands in it in a water orb, drowning, until another player hits her (alone: 4 s). Drowned Thralls
 * (armoured vanilla Drowned) when she rises and when the mire comes.</li>
 * <li>V: true form, swollen and glowing. Phase 2 at 2/3, phase 3 at 1/3: <b>Tide of Mire</b>: every 12 s the tide surges;
 * if both lanterns ({@link DrownedMotherLantern}, opposite sides) are lit within 2.5 s of each other while it surges it
 * falls back and she reels, otherwise it climbs a step, and the deep mire hurts. Alone: one lantern and half the window.</li>
 * </ul>
 * Drawn by client.ritual.boss.DrownedMotherClient.
 */
public class DrownedMother extends Monster {
    public static final int IDLE = 0, POOLS = 1, PULL = 2, DRAG = 3, SWIPE = 4, GRASP_TELL = 5, GRASP = 6, SCREAM = 7, RISE = 8, REEL = 9;
    public static final int POOL_TELL = 24, PULL_TELL = 20, SWIPE_TELL = 14, GRASP_TELL_TICKS = 24, SCREAM_TICKS = 34, RISE_TICKS = 50, REEL_TICKS = 70;
    /** The aim of a pull or grasp is locked this many ticks before it lands: the time to step out. */
    static final int LOCK = 7, DRAG_MAX = 30, GRASP_SOLO = 80, GRASP_MAX = 160, POOL_LIFE = 160;
    static final double POOL_RADIUS = 1.8, CATCH = 1.4;
    public static final double ARENA = Ritual.BARRIER;
    public static final float FLOOD = 0.35F, TIDE_STEP = 0.7F, TIDE_MAX = 2.8F;
    static final int SURGE_EVERY = 240, WINDOW = 200, PAIR = 50;
    public static final String ADD_TAG = "mechanical.drowned_mother_add";
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(DrownedMother.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(DrownedMother.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(DrownedMother.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HELD = SynchedEntityData.defineId(DrownedMother.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> MIRE = SynchedEntityData.defineId(DrownedMother.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> RISEN = SynchedEntityData.defineId(DrownedMother.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<BlockPos> CENTRE = SynchedEntityData.defineId(DrownedMother.class, EntityDataSerializers.BLOCK_POS);
    public static final DustParticleOptions BILE = new DustParticleOptions(0x7CFF5A, 1.1F), MUD = new DustParticleOptions(0x2E3A22, 1.4F);

    private final ServerBossEvent bossEvent = new ServerBossEvent(getUUID(), Component.translatable("entity.mechanical.drowned_mother"),
            BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_10);
    private int participants = 1, actionTicks, cooldown = 60, pullIn = 100, graspIn = 160, leechIn = 120, wispIn, surgeIn, window;
    private boolean placed;
    private float seat;
    private final List<Vec3> spots = new ArrayList<>();
    private final List<Pool> pools = new ArrayList<>();
    private @Nullable LivingEntity held;

    // client: for the blend between poses
    private int lastAction, actionStart = -100;
    private float mireShown, mireShownO;

    record Pool(Vec3 at, long until) {}

    public DrownedMother(EntityType<? extends DrownedMother> type, Level level) {
        super(type, level);
        xpReward = 60;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 120).add(Attributes.ATTACK_DAMAGE, 7).add(Attributes.ARMOR, 4)
                .add(Attributes.MOVEMENT_SPEED, 0.22).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    /** The Ritual's boss hook (RitualBosses): she at {@code pos}, grown to the level, with the ritual's health. */
    public static LivingEntity spawnForRitual(ServerLevel level, Vec3 pos, int ritualLevel, int participants) {
        DrownedMother m = DrownedMotherMobs.MOTHER.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        Vec3 c = arenaCentre(pos);
        float yaw = c.distanceToSqr(pos) < 0.5 ? 0 : (float) Math.toDegrees(Math.atan2(c.z - pos.z, c.x - pos.x)) - 90; // facing the middle
        m.snapTo(pos.x, pos.y, pos.z, yaw, 0);
        m.setup(ritualLevel, participants, BlockPos.containing(c));
        float hp = Ritual.bossHealth(ritualLevel, participants);
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        m.setHealth(hp);
        m.addTag(Ritual.BOSS_TAG); // before it is seen, so no player gets its own bar beside the altar's
        level.addFreshEntity(m);
        return m;
    }

    /** The middle of the running circle she is raised in (else where she stands). */
    static Vec3 arenaCentre(Vec3 pos) {
        for (RitualAltarBlockEntity altar : Ritual.RUNNING) if (altar.centre().distanceTo(pos) < ARENA) return altar.centre();
        return pos;
    }

    /** Level (1-5), how many began the ritual, the arena's middle (its floor). */
    public void setup(int ritualLevel, int participants, BlockPos centre) {
        entityData.set(LEVEL, Mth.clamp(ritualLevel, 1, Ritual.LEVELS));
        this.participants = Math.max(1, participants);
        entityData.set(CENTRE, centre);
        placed = true;
        seat = getYRot();
        getAttribute(Attributes.SCALE).setBaseValue(scaleFor(ritualLevel()));
        refreshDimensions(); // at once, not on her next tick
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(5 + 2 * ritualLevel());
        getAttribute(Attributes.ARMOR).setBaseValue(2 + 2 * ritualLevel());
    }

    public static double scaleFor(int level) {
        return 1.3 + 0.3 * (Mth.clamp(level, 1, Ritual.LEVELS) - 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LEVEL, 1);
        data.define(ACTION, IDLE);
        data.define(PHASE, 1);
        data.define(HELD, -1);
        data.define(MIRE, 0F);
        data.define(CENTRE, BlockPos.ZERO);
        data.define(RISEN, false);
    }

    public int ritualLevel() {
        return entityData.get(LEVEL);
    }

    public int action() {
        return entityData.get(ACTION);
    }

    void setAction(int action) {
        entityData.set(ACTION, action);
        actionTicks = 0;
    }

    public int phase() {
        return entityData.get(PHASE);
    }

    public float mire() {
        return entityData.get(MIRE);
    }

    public BlockPos centre() {
        return entityData.get(CENTRE);
    }

    /** Whom she holds (dragging or drowning), on both sides. */
    public @Nullable Entity holding() {
        int id = entityData.get(HELD);
        return id < 0 ? null : level().getEntity(id);
    }

    public boolean solo() {
        return participants <= 1;
    }

    /** On the throne (I-III, and IV-V until she has risen): she does not move. */
    public boolean seated() {
        return ritualLevel() <= 3 || !entityData.get(RISEN);
    }

    public int actionTicks() {
        return actionTicks;
    }

    double reach() {
        return 1.6 + 1.1 * getScale();
    }

    /** Where her hand holds what she has caught: before her chest. */
    Vec3 hand() {
        Vec3 ahead = Vec3.directionFromRotation(0, yBodyRot);
        return position().add(ahead.scale(0.75 * getScale() + 0.6)).add(0, 0.95 * getScale(), 0);
    }

    private void cry(SoundEvent sound, float volume, float pitch) {
        if (!isSilent()) level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    private static boolean prey(@Nullable LivingEntity e) {
        return e != null && e.isAlive() && !(e instanceof Player p && (p.isCreative() || p.isSpectator())) && !e.entityTags().contains(ADD_TAG)
                && !(e instanceof DrownedMother);
    }

    // ------------------------------------------------------------------ the fight

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (!placed) setup(ritualLevel(), participants, blockPosition());
        if (Math.abs(getAttribute(Attributes.SCALE).getBaseValue() - scaleFor(ritualLevel())) > 1.0E-3)
            getAttribute(Attributes.SCALE).setBaseValue(scaleFor(ritualLevel())); // her size is her level's, whoever set it
        bossEvent.setProgress(getHealth() / getMaxHealth());
        if (tickCount % 20 == 0 && entityTags().contains(Ritual.BOSS_TAG)) bossEvent.removeAllPlayers(); // the circle shows its own bar
        if (ritualLevel() >= 4 && !entityData.get(RISEN) && action() != RISE) {
            setAction(RISE);
            cry(SoundEvents.ELDER_GUARDIAN_AMBIENT_LAND, 3, 0.5F);
        }
        LivingEntity target = target(level);
        phases(level);
        actionTicks++;
        switch (action()) {
            case POOLS -> pools(level, target);
            case PULL -> pull(level, target);
            case DRAG -> drag(level);
            case SWIPE -> swipe(level);
            case GRASP_TELL -> graspTell(level, target);
            case GRASP -> grasp(level);
            case RISE -> rise(level);
            case SCREAM, REEL -> {
                if (actionTicks >= (action() == SCREAM ? SCREAM_TICKS : REEL_TICKS)) rest(30);
            }
            default -> idle(level, target);
        }
        tickPools(level);
        tickMire(level);
        tide(level);
        adds(level, target);
        pullIn--;
        graspIn--;
        if (seated()) {
            getNavigation().stop();
            setYRot(seat);
            yBodyRot = seat;
        } else if (target != null && action() != IDLE) getNavigation().stop();
        if (target != null) getLookControl().setLookAt(target, 30, 30);
    }

    private @Nullable LivingEntity target(ServerLevel level) {
        LivingEntity t = getTarget();
        if (t != null && (!prey(t) || distanceToSqr(t) > 48 * 48)) {
            setTarget(null);
            t = null;
        }
        if (t == null && tickCount % 20 == 0 && level.getNearestPlayer(this, 32) instanceof Player p && prey(p)) {
            setTarget(p);
            t = p;
        }
        return t;
    }

    private void phases(ServerLevel level) {
        float f = getHealth() / getMaxHealth();
        int lv = ritualLevel();
        if (phase() == 1 && lv >= 3 && f <= (lv == 5 ? 2 / 3F : 0.5F)) {
            entityData.set(PHASE, 2);
            scream(level);
            entityData.set(MIRE, FLOOD);
            wispIn = 40;
            if (lv >= 4) thralls(level, 2);
        } else if (phase() == 2 && lv == 5 && f <= 1 / 3F) {
            entityData.set(PHASE, 3);
            scream(level);
            lanterns(level);
            surgeIn = 100;
        }
    }

    private void scream(ServerLevel level) {
        release();
        setAction(SCREAM);
        cry(SoundEvents.WARDEN_ROAR, 3, 1.3F);
        cry(SoundEvents.DROWNED_DEATH_WATER, 3, 0.5F);
        Vec3 c = Vec3.atBottomCenterOf(centre());
        level.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.3, c.z, 200, ARENA * 0.5, 0.1, ARENA * 0.5, 0.2);
        level.sendParticles(BILE, getX(), getY() + 1.8 * getScale(), getZ(), 30, 0.5, 0.5, 0.5, 0.05);
    }

    private void idle(ServerLevel level, @Nullable LivingEntity target) {
        if (target == null) return;
        double d = distanceTo(target);
        if (!seated()) {
            if (d > reach() * 0.8) {
                if (tickCount % 10 == 0) getNavigation().moveTo(target, 1.0);
            } else getNavigation().stop();
        }
        if (--cooldown > 0) return;
        int lv = ritualLevel();
        if (d <= reach() + 0.3) {
            setAction(SWIPE);
            cry(SoundEvents.DROWNED_AMBIENT, 2.5F, 0.55F);
        } else if (lv >= 4 && graspIn <= 0 && d < 14 && getRandom().nextBoolean()) {
            startGrasp(target);
        } else if (lv >= 2 && pullIn <= 0 && d > 4 && getRandom().nextInt(3) > 0) {
            startPull(target);
        } else startPools(level, target);
    }

    /** Waits a little before the next attack: less the higher the level and the deeper into the fight. */
    private void rest(int ticks) {
        cooldown = Math.max(12, (int) ((ticks - 4 * ritualLevel()) * (phase() > 1 ? 0.8F : 1)));
        setAction(IDLE);
    }

    // ---- Poison Pools

    void startPools(ServerLevel level, LivingEntity target) {
        spots.clear();
        spots.add(target.position());
        int more = new int[] {0, 1, 1, 2, 2}[ritualLevel() - 1];
        List<Player> others = level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(16), p -> p != target && prey(p));
        for (int i = 0; i < more; i++) {
            if (i < others.size()) spots.add(others.get(i).position());
            else spots.add(target.position().add(getRandom().nextGaussian() * 3, 0, getRandom().nextGaussian() * 3));
        }
        setAction(POOLS);
        cry(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, 2, 0.6F);
    }

    private void pools(ServerLevel level, @Nullable LivingEntity target) {
        if (actionTicks % 2 == 0) for (Vec3 s : spots) { // the tell: bubbles boiling up at each spot
            level.sendParticles(ParticleTypes.BUBBLE_POP, s.x, s.y + 0.1, s.z, 4, 0.6, 0.05, 0.6, 0.02);
            level.sendParticles(BILE, s.x, s.y + 0.1 + actionTicks * 0.02, s.z, 3, 0.5, 0.1, 0.5, 0);
        }
        if (actionTicks == 1 || actionTicks == POOL_TELL / 2) for (Vec3 s : spots)
            level.playSound(null, s.x, s.y, s.z, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.HOSTILE, 1.5F, 0.6F);
        if (actionTicks < POOL_TELL) return;
        for (Vec3 s : spots) {
            pools.add(new Pool(s, level.getGameTime() + POOL_LIFE));
            level.playSound(null, s.x, s.y, s.z, SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.5F, 0.5F);
            level.sendParticles(ParticleTypes.SPLASH, s.x, s.y + 0.2, s.z, 30, 0.8, 0.1, 0.8, 0.1);
        }
        spots.clear();
        rest(60);
    }

    public List<Vec3> poolSpots() {
        return pools.stream().map(Pool::at).toList();
    }

    private void tickPools(ServerLevel level) {
        pools.removeIf(p -> level.getGameTime() >= p.until());
        if (pools.isEmpty() || tickCount % 5 != 0) return;
        boolean hurt = tickCount % 10 == 0;
        for (Pool p : pools) {
            level.sendParticles(BILE, p.at().x, p.at().y + 0.08, p.at().z, 6, POOL_RADIUS * 0.45, 0.01, POOL_RADIUS * 0.45, 0);
            level.sendParticles(ParticleTypes.BUBBLE_POP, p.at().x, p.at().y + 0.1, p.at().z, 2, POOL_RADIUS * 0.4, 0.01, POOL_RADIUS * 0.4, 0);
            if (!hurt) continue;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(p.at(), p.at()).inflate(POOL_RADIUS, 1.5, POOL_RADIUS),
                    e -> prey(e) && e.position().subtract(p.at()).horizontalDistance() <= POOL_RADIUS)) {
                e.hurtServer(level, damageSources().indirectMagic(this, this), 1 + 0.5F * ritualLevel());
                e.addEffect(new MobEffectInstance(MobEffects.POISON, 60, ritualLevel() >= 4 ? 1 : 0), this);
            }
        }
    }

    // ---- Mire Pull

    /** The tendril rises: whoever stands on the spot when it lands is dragged to her. */
    public void startPull(LivingEntity target) {
        spots.clear();
        spots.add(target.position());
        setTarget(target);
        setAction(PULL);
        pullIn = 160;
        cry(SoundEvents.MUD_BREAK, 2.5F, 0.5F);
        cry(SoundEvents.DROWNED_AMBIENT_WATER, 2.5F, 0.6F);
    }

    private void pull(ServerLevel level, @Nullable LivingEntity target) {
        if (target != null && actionTicks <= PULL_TELL - LOCK) spots.set(0, target.position());
        Vec3 s = spots.get(0);
        if (actionTicks % 2 == 0) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()), s.x, s.y + 0.1, s.z, 6, 0.4, 0.05, 0.4, 0.1);
            level.sendParticles(MUD, s.x, s.y + actionTicks * 0.06, s.z, 3, 0.15, 0.1, 0.15, 0);
        }
        if (actionTicks < PULL_TELL) return;
        LivingEntity caught = null;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(s, s).inflate(CATCH, 2, CATCH),
                e -> prey(e) && e.position().subtract(s).horizontalDistance() <= CATCH)) {
            if (caught == null || e == target) caught = e;
        }
        if (target != null && caught == null && target.position().subtract(s).horizontalDistance() <= CATCH) caught = target; // one not in the world's lists (tests)
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()), s.x, s.y + 0.5, s.z, 40, 0.3, 0.8, 0.3, 0.2);
        if (caught == null) {
            cry(SoundEvents.MUD_FALL, 2, 0.6F);
            rest(50);
            return;
        }
        hold(caught);
        setAction(DRAG);
        cry(SoundEvents.SLIME_ATTACK, 2.5F, 0.4F);
    }

    private void drag(ServerLevel level) {
        Entity e = held;
        if (!(e instanceof LivingEntity victim) || !victim.isAlive() || actionTicks > DRAG_MAX) {
            release();
            rest(25);
            return;
        }
        Vec3 to = hand().subtract(victim.position());
        if (to.horizontalDistance() <= reach() * 0.7) { // at her feet: the swipe comes next
            release();
            cooldown = 0;
            setAction(IDLE);
            return;
        }
        Vec3 go = to.normalize().scale(0.55);
        victim.setDeltaMovement(go.x, Math.max(victim.getDeltaMovement().y, 0.05), go.z);
        victim.syncVelocity = true;
        victim.resetFallDistance();
        if (actionTicks % 3 == 0) level.sendParticles(MUD, victim.getX(), victim.getY() + 0.3, victim.getZ(), 4, 0.2, 0.2, 0.2, 0);
    }

    // ---- Claw Swipe

    private void swipe(ServerLevel level) {
        if (actionTicks < SWIPE_TELL) return;
        Vec3 ahead = Vec3.directionFromRotation(0, yBodyRot);
        boolean hit = false;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach(), 1, reach()), DrownedMother::prey)) {
            Vec3 to = e.position().subtract(position());
            if (to.horizontalDistance() > reach() + e.getBbWidth() * 0.5 || to.horizontalDistance() > 0.5 && to.normalize().dot(ahead) < 0.2) continue;
            if (doHurtTarget(level, e)) {
                e.push(ahead.x * 0.9, 0.35, ahead.z * 0.9);
                e.syncVelocity = true;
                hit = true;
            }
        }
        cry(hit ? SoundEvents.DROWNED_HURT : SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.5F);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, getX() + ahead.x * reach() * 0.6, getY() + getBbHeight() * 0.4, getZ() + ahead.z * reach() * 0.6, 1, 0, 0, 0, 0);
        rest(40);
    }

    // ---- Drowning Grasp

    /** Water wells up round the target: whoever still stands in it when it closes is held. */
    public void startGrasp(LivingEntity target) {
        spots.clear();
        spots.add(target.position());
        setTarget(target);
        setAction(GRASP_TELL);
        graspIn = 300;
        cry(SoundEvents.ELDER_GUARDIAN_CURSE, 1.5F, 1.4F);
    }

    private void graspTell(ServerLevel level, @Nullable LivingEntity target) {
        if (target != null && actionTicks <= GRASP_TELL_TICKS - LOCK) spots.set(0, target.position());
        Vec3 s = spots.get(0);
        if (actionTicks % 2 == 0) {
            for (int i = 0; i < 6; i++) {
                float a = (actionTicks * 0.3F + i * Mth.TWO_PI / 6);
                level.sendParticles(ParticleTypes.SPLASH, s.x + Mth.cos(a) * 1.1, s.y + 0.1, s.z + Mth.sin(a) * 1.1, 2, 0.05, 0.05, 0.05, 0.1);
            }
            level.sendParticles(ParticleTypes.BUBBLE_POP, s.x, s.y + actionTicks * 0.08, s.z, 4, 0.5, 0.2, 0.5, 0);
        }
        if (actionTicks < GRASP_TELL_TICKS) return;
        if (target == null || !target.isAlive() || target.position().subtract(s).horizontalDistance() > CATCH + 0.2) {
            level.sendParticles(ParticleTypes.SPLASH, s.x, s.y + 0.3, s.z, 40, 0.6, 0.2, 0.6, 0.2);
            cry(SoundEvents.DROWNED_AMBIENT_WATER, 2, 0.5F);
            rest(50);
            return;
        }
        hold(target);
        setAction(GRASP);
        cry(SoundEvents.DROWNED_SHOOT, 2.5F, 0.5F);
    }

    private void grasp(ServerLevel level) {
        if (!(held instanceof LivingEntity victim) || !victim.isAlive() || actionTicks >= (solo() ? GRASP_SOLO : GRASP_MAX)) {
            release();
            rest(50);
            return;
        }
        Vec3 to = hand().subtract(victim.position().add(0, victim.getBbHeight() * 0.5, 0));
        victim.setDeltaMovement(to.scale(0.5));
        victim.syncVelocity = true;
        victim.resetFallDistance();
        victim.setAirSupply(Math.max(-19, victim.getAirSupply() - 6));
        if (actionTicks % 20 == 10) victim.hurtServer(level, damageSources().drown(), 1.5F + 0.5F * ritualLevel());
        if (actionTicks % 3 == 0) level.sendParticles(ParticleTypes.BUBBLE_POP, victim.getX(), victim.getY() + 1, victim.getZ(), 3, 0.5, 0.6, 0.5, 0.02);
    }

    @Nullable LivingEntity held() {
        return held;
    }

    /** Test hook: risen at once, without the rise. */
    void wake() {
        entityData.set(RISEN, true);
    }

    private void hold(LivingEntity e) {
        held = e;
        entityData.set(HELD, e.getId());
    }

    /** Lets go of whom she holds. */
    public void release() {
        held = null;
        entityData.set(HELD, -1);
    }

    /** A hit from someone she does not hold breaks the Drowning Grasp. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && action() == GRASP && source.getEntity() instanceof LivingEntity by && by != held && prey(by)) {
            release();
            setAction(REEL);
            actionTicks = REEL_TICKS - 25;
            cry(SoundEvents.DROWNED_HURT_WATER, 3, 0.4F);
        }
        if (hurt && getTarget() == null && source.getEntity() instanceof LivingEntity by && prey(by)) setTarget(by);
        return hurt;
    }

    // ---- risen (IV-V)

    private void rise(ServerLevel level) {
        if (actionTicks % 4 == 0) level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.3, getZ(), 20, getBbWidth(), 0.1, getBbWidth(), 0.2);
        if (actionTicks == 20) cry(SoundEvents.DROWNED_AMBIENT_WATER, 3, 0.4F);
        if (actionTicks < RISE_TICKS) return;
        entityData.set(RISEN, true);
        thralls(level, ritualLevel() >= 5 ? 3 : 2);
        cry(SoundEvents.WARDEN_ROAR, 2.5F, 1.4F);
        rest(40);
    }

    /** Drowned Thralls: vanilla Drowned in iron, out of the mire at her side, fighting on land by day too. */
    void thralls(ServerLevel level, int n) {
        for (int i = 0; i < n; i++) {
            Drowned d = EntityTypes.DROWNED.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (d == null) continue;
            float a = seat * Mth.DEG_TO_RAD + (i - (n - 1) * 0.5F) * 1.1F;
            Vec3 at = position().add(-Mth.sin(a) * 2.5, 0, Mth.cos(a) * 2.5);
            d.snapTo(at.x, at.y, at.z, seat, 0);
            d.finalizeSpawn(level, level.getCurrentDifficultyAt(blockPosition()), EntitySpawnReason.MOB_SUMMONED, null);
            d.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            d.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            d.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(i % 2 == 0 ? Items.TRIDENT : Items.IRON_SWORD));
            for (EquipmentSlot slot : EquipmentSlot.values()) d.setDropChance(slot, 0);
            d.setCustomName(Component.translatable("entity.mechanical.drowned_mother_thrall"));
            d.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30 + 6 * ritualLevel());
            d.setHealth(d.getMaxHealth());
            d.goalSelector.removeAllGoals(g -> true); // a Drowned only fights in water or at night
            d.goalSelector.addGoal(2, new MeleeAttackGoal(d, 1.0, true));
            d.setPersistenceRequired();
            d.addTag(ADD_TAG);
            d.addTag(Ritual.MOB_TAG);
            d.setTarget(getTarget());
            level.addFreshEntity(d);
            level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + 0.5, at.z, 40, 0.4, 0.6, 0.4, 0.2);
        }
    }

    // ---- leeches and wisps

    private void adds(ServerLevel level, @Nullable LivingEntity target) {
        int lv = ritualLevel();
        if (lv >= 2 && --leechIn <= 0) {
            leechIn = 320 - 30 * lv;
            if (count(level, DrownedMotherLeech.class) < 1 + lv) for (int i = 0; i < 2; i++) {
                DrownedMotherLeech leech = DrownedMotherMobs.LEECH.get().create(level, EntitySpawnReason.MOB_SUMMONED);
                if (leech == null) continue;
                float a = seat * Mth.DEG_TO_RAD + (i == 0 ? -0.7F : 0.7F);
                Vec3 at = position().add(-Mth.sin(a) * (reach() * 0.8), 0, Mth.cos(a) * (reach() * 0.8));
                leech.snapTo(at.x, at.y, at.z, getRandom().nextFloat() * 360, 0);
                leech.addTag(ADD_TAG);
                leech.addTag(Ritual.MOB_TAG);
                leech.setPersistenceRequired();
                leech.setTarget(target);
                level.addFreshEntity(leech);
                level.sendParticles(MUD, at.x, at.y + 0.2, at.z, 10, 0.3, 0.1, 0.3, 0);
            }
            if (lv >= 2) cry(SoundEvents.SLIME_SQUISH_SMALL, 2, 0.5F);
        }
        if (phase() >= 2 && --wispIn <= 0) {
            wispIn = 160;
            if (count(level, DrownedMotherWisp.class) < (lv >= 5 ? 3 : 2)) {
                DrownedMotherWisp w = DrownedMotherMobs.WISP.get().create(level, EntitySpawnReason.MOB_SUMMONED);
                if (w != null) {
                    float a = getRandom().nextFloat() * Mth.TWO_PI;
                    Vec3 c = Vec3.atBottomCenterOf(centre());
                    w.snapTo(c.x + Mth.cos(a) * (ARENA - 2), c.y + 1.6, c.z + Mth.sin(a) * (ARENA - 2), 0, 0);
                    w.addTag(ADD_TAG);
                    w.addTag(Ritual.MOB_TAG);
                    w.setTarget(target);
                    level.addFreshEntity(w);
                }
            }
        }
    }

    private int count(ServerLevel level, Class<? extends Entity> type) {
        return level.getEntitiesOfClass(type, getBoundingBox().inflate(32), e -> e.isAlive() && e.entityTags().contains(ADD_TAG)).size();
    }

    // ---- the mire (III+) and the Tide of Mire (V)

    private void tickMire(ServerLevel level) {
        float mire = mire();
        if (mire <= 0 || tickCount % 5 != 0) return;
        Vec3 c = Vec3.atBottomCenterOf(centre());
        double surface = c.y + mire;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(ARENA, 4, ARENA),
                e -> prey(e) && e.getY() < surface && Math.hypot(e.getX() - c.x, e.getZ() - c.z) <= ARENA)) {
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 15, mire > 1.2F ? 1 : 0, false, false, true));
            double depth = surface - e.getY();
            if (tickCount % 20 == 0 && depth > 0.6) e.hurtServer(level, damageSources().drown(), (float) (1 + depth * 1.5));
        }
    }

    private void lanterns(ServerLevel level) {
        Vec3 c = Vec3.atBottomCenterOf(centre());
        for (int side : solo() ? new int[] {1} : new int[] {1, -1}) {
            DrownedMotherLantern l = DrownedMotherMobs.LANTERN.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (l == null) continue;
            Vec3 across = Vec3.directionFromRotation(0, seat + 90).scale(6.5 * side); // to her left and right, across the arena
            l.snapTo(c.x + across.x, c.y, c.z + across.z, 0, 0);
            l.addTag(ADD_TAG);
            level.addFreshEntity(l);
            level.sendParticles(ParticleTypes.SPLASH, l.getX(), l.getY() + 0.5, l.getZ(), 30, 0.3, 0.6, 0.3, 0.2);
        }
    }

    List<DrownedMotherLantern> lanternsAround() {
        return level().getEntitiesOfClass(DrownedMotherLantern.class, new AABB(centre()).inflate(ARENA + 2), e -> e.isAlive() && e.entityTags().contains(ADD_TAG));
    }

    /** The lanterns can be lit only while the tide surges; a lit one burns this long (alone: until the surge ends). */
    int pairTicks() {
        return solo() ? WINDOW : PAIR;
    }

    private void tide(ServerLevel level) {
        if (phase() < 3) return;
        List<DrownedMotherLantern> lanterns = lanternsAround();
        if (window > 0) {
            window--;
            if (!lanterns.isEmpty() && lanterns.stream().allMatch(DrownedMotherLantern::lit)) {
                window = 0;
                surgeIn = SURGE_EVERY;
                entityData.set(MIRE, FLOOD);
                for (DrownedMotherLantern l : lanterns) l.close(true);
                release();
                setAction(REEL);
                cry(SoundEvents.ELDER_GUARDIAN_DEATH_LAND, 3, 0.7F);
                Vec3 c = Vec3.atBottomCenterOf(centre());
                level.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.5, c.z, 300, ARENA * 0.5, 0.4, ARENA * 0.5, 0.3);
            } else if (window == 0) {
                entityData.set(MIRE, Math.min(TIDE_MAX, mire() + TIDE_STEP));
                for (DrownedMotherLantern l : lanterns) l.close(false);
                surgeIn = SURGE_EVERY - WINDOW;
                cry(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 3, 0.5F);
            }
            return;
        }
        if (--surgeIn > 0) return;
        window = solo() ? WINDOW / 2 : WINDOW;
        for (DrownedMotherLantern l : lanterns) l.open(pairTicks());
        cry(SoundEvents.ELDER_GUARDIAN_AMBIENT_LAND, 3, 0.45F);
        cry(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, 3, 0.5F);
    }

    /** Test hook: the tide surges now. */
    void surgeNow() {
        surgeIn = 1;
        window = 0;
    }

    // ------------------------------------------------------------------ body

    /** Seated, nothing moves her; risen, she walks. */
    @Override
    public void travel(Vec3 input) {
        if (seated()) {
            setDeltaMovement(0, getDeltaMovement().y, 0);
            super.travel(Vec3.ZERO);
        } else super.travel(input);
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                if (!seated()) super.clientTick();
            }
        };
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return !effect.is(MobEffects.POISON) && super.canBeAffected(effect);
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) clearAdds(level);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel level && reason == RemovalReason.DISCARDED) clearAdds(level);
        super.remove(reason);
        bossEvent.removeAllPlayers();
    }

    /** Her brood goes with her: leeches, wisps, lanterns and thralls sink back into the mire. */
    private void clearAdds(ServerLevel level) {
        release();
        for (Entity e : level.getEntitiesOfClass(Entity.class, getBoundingBox().inflate(48), e -> e.entityTags().contains(ADD_TAG))) {
            level.sendParticles(ParticleTypes.SPLASH, e.getX(), e.getY() + 0.5, e.getZ(), 20, 0.3, 0.4, 0.3, 0.1);
            e.discard();
        }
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
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("ritual_level", ritualLevel());
        out.putInt("participants", participants);
        out.putInt("phase", phase());
        out.putFloat("mire", mire());
        out.putBoolean("placed", placed);
        out.putBoolean("risen", entityData.get(RISEN));
        out.putFloat("seat", seat);
        BlockPos c = centre();
        out.putIntArray("centre", new int[] {c.getX(), c.getY(), c.getZ()});
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(LEVEL, Mth.clamp(in.getIntOr("ritual_level", 1), 1, Ritual.LEVELS));
        participants = in.getIntOr("participants", 1);
        entityData.set(PHASE, in.getIntOr("phase", 1));
        entityData.set(MIRE, in.getFloatOr("mire", 0));
        placed = in.getBooleanOr("placed", false);
        entityData.set(RISEN, in.getBooleanOr("risen", false));
        seat = in.getFloatOr("seat", getYRot());
        in.getIntArray("centre").filter(a -> a.length == 3).ifPresent(a -> entityData.set(CENTRE, new BlockPos(a[0], a[1], a[2])));
        if (placed) setup(ritualLevel(), participants, centre());
        if (phase() == 3) surgeIn = 100;
    }

    // ------------------------------------------------------------------ client

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACTION.equals(key) && level().isClientSide()) actionStart = tickCount;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) return;
        if (tickCount - actionStart >= 8) lastAction = action();
        mireShownO = mireShown;
        mireShown += (mire() - mireShown) * 0.04F;
        DrownedMotherFx.clientTick(this);
    }

    public int lastAction() {
        return lastAction;
    }

    /** Ticks into the current action, on the client. */
    public float actionTime(float partial) {
        return tickCount - actionStart + partial;
    }

    public float blend(float partial) {
        return Mth.clamp((tickCount - actionStart + partial) / 8, 0, 1);
    }

    /** The mire's height above the arena floor as drawn: it rises and falls smoothly. */
    public float mireShown(float partial) {
        return Mth.lerp(partial, mireShownO, mireShown);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.DROWNED_AMBIENT_WATER;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.DROWNED_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ELDER_GUARDIAN_DEATH_LAND;
    }

    @Override
    protected float getSoundVolume() {
        return 2.5F;
    }

    @Override
    public float getVoicePitch() {
        return 0.5F + random.nextFloat() * 0.08F;
    }
}
