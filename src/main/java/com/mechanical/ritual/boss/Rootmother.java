package com.mechanical.ritual.boss;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.ritual.Ritual;
import com.mechanical.ritual.RitualAltarBlockEntity;

import net.minecraft.core.BlockPos;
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
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Rootmother, the Forest's ritual boss (docs/ritual-circles-plan.md, "Forest: The Rootmother"): a blighted tree-mother,
 * the same figure on every ritual level but grown (scale 1.4 at I to 2.6 at V). Every attack has its tell and can be
 * stepped out of:
 * <ul>
 * <li>I: rooted and bound, never moves. <b>Root Lash</b>: roots twitch at the target's feet for a second, then a root
 * spears up there ({@link RootmotherRoot}).
 * <li>II: + <b>Root Traps</b> (a snare glows on the floor 1.5 s, then snaps shut on whoever stands in it: held 2 s) and
 * <b>Thorn Spirits</b> ({@link RootmotherThornSpirit}, a reskinned vex) out of her core.
 * <li>III: phase 2 at half health: <b>root walls</b> rise in arcs ({@link RootmotherWallBlock}, gone after 12 s; dust tells
 * where first) and <b>Blight Spores</b> (she draws breath 1.5 s, then breathes a poison cloud where the target stood).
 * <li>IV: uprooted, walks on root legs. <b>Bramble Slam</b> (arms up 1 s, then a ring of thorns runs out along the ground:
 * jump it or be out of reach) and <b>Thornwardens</b> ({@link RootmotherThornwarden}, bark knights) as elites.
 * <li>V: huge, amber heartwood. Phase 3 at a third of her health: <b>Bloom</b>, her spores heal her each second until
 * the Root-Hearts ({@link RootmotherHeart}) are cut: two at opposite sides, struck within a second of each other by two
 * players; alone, one heart that glows open only a second at a time. Then she stands stunned, until she blooms again.
 * </ul>
 * Health from Ritual.bossHealth. Fire burns her twice as hard. She leaves no loot (the ritual's cache rewards); her
 * brood goes with her. Drawn by client.ritual.boss.RootmotherClient; skins from scripts/gen_rootmother.py.
 */
public class Rootmother extends Monster {
    public static final int IDLE = 0, LASH_TELL = 1, LASH = 2, TRAP = 3, CALL = 4, SPORE_TELL = 5, SPORES = 6, WALLS = 7,
            SLAM_TELL = 8, SLAM = 9, BLOOM = 10, STUNNED = 11;
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(Rootmother.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(Rootmother.class, EntityDataSerializers.INT);
    static final String BROOD_TAG = "mechanical.rootmother_brood";
    public static final int SPORE_WIND = 30;
    static final int TELL = 20, WALL_TELL = 20, WALL_LIFE = 240, STUN = 100, BLOOM_AGAIN = 500;
    /** Co-op: both hearts struck within this many ticks of each other. */
    static final int HEART_SYNC = 20;
    static final double HUNT_RANGE = 32;
    public static final DustParticleOptions BLIGHT = new DustParticleOptions(0xB4E62A, 1.2F), EMBER = new DustParticleOptions(0xFFB43A, 1.0F);

    private final ServerBossEvent bossEvent = new ServerBossEvent(getUUID(), Component.translatable("entity.mechanical.rootmother"),
            BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_10);
    private int participants = 1, actionTicks, cooldown = 50, callCd = 160, wardenCd = 240, wallCd, bloomCd, attacks;
    private boolean phase2, phase3, sized, callWardens;
    private @Nullable Vec3 home, aim;
    private final List<BlockPos> wallPlan = new ArrayList<>();
    final List<RootmotherHeart> hearts = new ArrayList<>();
    private final List<Entity> slamHit = new ArrayList<>();

    // client: the blend between poses
    private int lastAction, actionStart = -100;
    public static final int BLEND = 6;

    public Rootmother(EntityType<? extends Rootmother> type, Level level) {
        super(type, level);
        xpReward = 50;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 120).add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.ATTACK_DAMAGE, 6)
                .add(Attributes.ARMOR, 5).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, HUNT_RANGE).add(Attributes.STEP_HEIGHT, 1.1);
    }

    /** For Ritual.java (RitualBosses.register("forest", Rootmother::spawnForRitual)): she rises at pos, grown for the level. */
    public static LivingEntity spawnForRitual(ServerLevel level, Vec3 pos, int ritualLevel, int participants) {
        Rootmother m = RootmotherSetup.ROOTMOTHER.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        m.snapTo(pos.x, pos.y, pos.z, level.getRandom().nextFloat() * 360, 0);
        m.setup(ritualLevel, participants);
        m.setPersistenceRequired();
        m.addTag(Ritual.BOSS_TAG); // before it is seen, so no player gets its own bar beside the altar's
        level.addFreshEntity(m);
        level.sendParticles(BLIGHT, pos.x, pos.y + 1, pos.z, 60, 1.2, 1.2, 1.2, 0.02);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.CREAKING_SPAWN, SoundSource.HOSTILE, 3, 0.5F);
        return m;
    }

    /** Her level (1-5) and the health for that many fighters. */
    public void setup(int ritualLevel, int fighters) {
        int lvl = Mth.clamp(ritualLevel, 1, Ritual.LEVELS);
        entityData.set(LEVEL, lvl);
        participants = Math.max(1, fighters);
        sized = true;
        grow();
        float hp = Ritual.bossHealth(lvl, participants);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        setHealth(hp);
    }

    private void grow() {
        int lvl = ritualLevel();
        getAttribute(Attributes.SCALE).setBaseValue(1.4 + 0.3 * (lvl - 1));
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(walks() ? 0.19 + 0.03 * (lvl - 4) : 0);
        getAttribute(Attributes.ARMOR).setBaseValue(4 + lvl);
        refreshDimensions(); // her box grows with her scale at once, not on her next tick
    }

    public int ritualLevel() {
        return entityData.get(LEVEL);
    }

    /** Levels IV and V: uprooted, on root legs. */
    public boolean walks() {
        return ritualLevel() >= 4;
    }

    public int action() {
        return entityData.get(ACTION);
    }

    void setAction(int action) {
        entityData.set(ACTION, action);
        actionTicks = 0;
    }

    public boolean phase2() {
        return phase2;
    }

    public boolean blooming() {
        return action() == BLOOM;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LEVEL, 1);
        data.define(ACTION, IDLE);
    }

    @Override
    protected void registerGoals() {
        targetSelector.addGoal(1, new HurtByTargetGoal(this, RootmotherThornSpirit.class, RootmotherThornwarden.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    // ------------------------------------------------------------------ the arena

    /** The middle of the ritual she stands in, or where she rose. */
    Vec3 centre() {
        for (RitualAltarBlockEntity a : Ritual.RUNNING) if (a.getLevel() == level() && a.inArena(blockPosition())) return a.centre();
        return home != null ? home : position();
    }

    static boolean prey(@Nullable LivingEntity e) {
        return e != null && e.isAlive() && !(e instanceof Player p && (p.isCreative() || p.isSpectator()))
                && !(e instanceof Rootmother) && !e.entityTags().contains(BROOD_TAG);
    }

    private List<LivingEntity> foes() {
        return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(HUNT_RANGE), e -> e instanceof Player && prey(e));
    }

    /** Ground under x, z near this height: the first block down with something solid below. */
    BlockPos ground(double x, double y, double z) {
        BlockPos.MutableBlockPos p = BlockPos.containing(x, y + 2, z).mutable();
        for (int i = 0; i < 8 && level().getBlockState(p.below()).getCollisionShape(level(), p.below()).isEmpty(); i++) p.move(0, -1, 0);
        return p.immutable();
    }

    // ------------------------------------------------------------------ the fight

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (!sized) setup(ritualLevel(), participants);
        if (home == null) home = position();
        if (entityTags().contains(Ritual.BOSS_TAG)) bossEvent.setVisible(false); // the altar draws the ritual's bar
        bossEvent.setProgress(getHealth() / getMaxHealth());
        LivingEntity target = getTarget();
        if (target != null && (!prey(target) || distanceToSqr(target) > HUNT_RANGE * HUNT_RANGE)) {
            setTarget(null);
            target = null;
        }
        int lvl = ritualLevel();
        if (!phase2 && lvl >= 3 && getHealth() < getMaxHealth() / 2) {
            phase2 = true;
            wallCd = 0;
            cry(SoundEvents.CREAKING_ACTIVATE, 3, 0.5F);
        }
        if (!phase3 && lvl >= 5 && getHealth() < getMaxHealth() / 3) {
            phase3 = true;
            bloomCd = 0;
        }
        callCd--;
        wardenCd--;
        wallCd--;
        bloomCd--;
        actionTicks++;
        if (action() != IDLE || !walks()) getNavigation().stop();
        switch (action()) {
            case LASH_TELL -> next(TELL, LASH);
            case LASH, TRAP -> next(14, IDLE);
            case CALL -> call(level);
            case SPORE_TELL -> sporeTell(target);
            case SPORES -> spores(level);
            case WALLS -> walls(level);
            case SLAM_TELL -> next(TELL, SLAM);
            case SLAM -> slam(level);
            case BLOOM -> bloom(level, target);
            case STUNNED -> next(STUN, IDLE);
            default -> idle(level, target);
        }
        if (target != null && action() != STUNNED) getLookControl().setLookAt(target, 20, 20);
    }

    private void next(int after, int then) {
        if (actionTicks < after) return;
        if (then == IDLE) rest();
        else setAction(then);
    }

    private void rest() {
        cooldown = Math.max(14, 48 - 6 * ritualLevel() - (phase2 ? 8 : 0)) + random.nextInt(14);
        setAction(IDLE);
    }

    private void idle(ServerLevel level, @Nullable LivingEntity target) {
        if (phase3 && bloomCd <= 0) {
            startBloom(level);
            return;
        }
        if (target == null) return;
        if (walks() && tickCount % 10 == 0) {
            double reach = 2.5 + getBbWidth();
            if (distanceToSqr(target) > reach * reach) getNavigation().moveTo(target, 1.0);
            else getNavigation().stop();
        }
        if (--cooldown > 0) return;
        int lvl = ritualLevel();
        if (phase2 && wallCd <= 0) startWalls(level);
        else if (lvl >= 2 && callCd <= 0 && brood(RootmotherThornSpirit.class).size() < 2 + lvl) startCall(false);
        else if (lvl >= 4 && wardenCd <= 0 && brood(RootmotherThornwarden.class).size() < lvl - 2) startCall(true);
        else {
            double slamReach = slamRadius() + 1;
            List<Integer> moves = new ArrayList<>(List.of(LASH_TELL, LASH_TELL));
            if (lvl >= 2) moves.add(TRAP);
            if (phase2) moves.add(SPORE_TELL);
            if (lvl >= 4 && distanceToSqr(target) < slamReach * slamReach) moves.addAll(List.of(SLAM_TELL, SLAM_TELL));
            int move = moves.get(random.nextInt(moves.size()));
            if (++attacks % 4 == 0 && lvl >= 2) move = TRAP; // a snare now and then for sure
            switch (move) {
                case TRAP -> startTrap(level, target);
                case SPORE_TELL -> startSpores(target);
                case SLAM_TELL -> startSlam();
                default -> startLash(level, target);
            }
        }
    }

    // ---- Root Lash: roots twitch at the feet of the target (and of others on high levels), then spear up

    void startLash(ServerLevel level, LivingEntity target) {
        setAction(LASH_TELL);
        lashAt(level, target.position());
        int more = (ritualLevel() >= 3 ? 1 : 0) + (ritualLevel() >= 5 ? 1 : 0);
        List<LivingEntity> others = new ArrayList<>(foes());
        others.remove(target);
        for (int i = 0; i < more; i++) {
            Vec3 at = !others.isEmpty() ? others.remove(random.nextInt(others.size())).position()
                    : target.position().add((random.nextDouble() - 0.5) * 5, 0, (random.nextDouble() - 0.5) * 5);
            lashAt(level, at);
        }
        cry(SoundEvents.CREAKING_TWITCH, 2, 0.6F);
    }

    private void lashAt(ServerLevel level, Vec3 at) {
        RootmotherRoot.spawn(level, this, ground(at.x, at.y, at.z), RootmotherRoot.LASH, 5 + ritualLevel());
    }

    // ---- Root Traps: snares on the floor, one under the target

    void startTrap(ServerLevel level, LivingEntity target) {
        setAction(TRAP);
        int n = 1 + ritualLevel() / 2;
        for (int i = 0; i < n; i++) {
            Vec3 at = i == 0 ? target.position() : target.position().add((random.nextDouble() - 0.5) * 8, 0, (random.nextDouble() - 0.5) * 8);
            RootmotherRoot.spawn(level, this, ground(at.x, at.y, at.z), RootmotherRoot.SNARE, 2);
        }
        cry(SoundEvents.MANGROVE_ROOTS_BREAK, 2, 0.5F);
    }

    // ---- her brood: Thorn Spirits out of the core, Thornwardens out of the ground

    void startCall(boolean wardens) {
        callWardens = wardens;
        setAction(CALL);
        if (wardens) wardenCd = 600;
        else callCd = 340;
        cry(SoundEvents.CREAKING_HEART_IDLE, 3, 0.6F);
    }

    private void call(ServerLevel level) {
        if (actionTicks == 20) {
            if (callWardens) for (int i = 0; i < (ritualLevel() >= 5 ? 2 : 1); i++) summonWarden(level);
            else for (int i = 0; i < 2; i++) summonSpirit(level);
        }
        next(30, IDLE);
    }

    Vec3 core() {
        return position().add(Vec3.directionFromRotation(0, yBodyRot).scale(getBbWidth() * 0.3)).add(0, getBbHeight() * 0.55, 0);
    }

    RootmotherThornSpirit summonSpirit(ServerLevel level) {
        RootmotherThornSpirit s = RootmotherSetup.THORN_SPIRIT.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        Vec3 at = core();
        s.snapTo(at.x, at.y, at.z, yBodyRot, 0);
        s.setOwner(this);
        s.setBoundOrigin(BlockPos.containing(centre()).above(2));
        s.setLimitedLife(20 * (25 + random.nextInt(10)));
        brood(s);
        if (getTarget() != null) s.setTarget(getTarget());
        level.addFreshEntity(s);
        level.sendParticles(BLIGHT, at.x, at.y, at.z, 16, 0.2, 0.2, 0.2, 0.05);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AZALEA_LEAVES_BREAK, SoundSource.HOSTILE, 1.5F, 0.6F);
        return s;
    }

    RootmotherThornwarden summonWarden(ServerLevel level) {
        RootmotherThornwarden w = RootmotherSetup.THORNWARDEN.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        double a = random.nextDouble() * Mth.TWO_PI;
        BlockPos at = ground(getX() + Math.cos(a) * 3, getY(), getZ() + Math.sin(a) * 3);
        w.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360, 0);
        brood(w);
        w.setPersistenceRequired();
        if (getTarget() != null) w.setTarget(getTarget());
        level.addFreshEntity(w);
        BlockState floor = level.getBlockState(at.below());
        if (!floor.isAir()) level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, floor),
                at.getX() + 0.5, at.getY() + 0.2, at.getZ() + 0.5, 40, 0.5, 0.3, 0.5, 0.1);
        level.playSound(null, at, SoundEvents.ROOTS_BREAK, SoundSource.HOSTILE, 2, 0.5F);
        return w;
    }

    private void brood(Entity e) {
        e.addTag(BROOD_TAG);
        e.addTag(Ritual.MOB_TAG); // drops nothing
    }

    <T extends Entity> List<T> brood(Class<T> type) {
        return level().getEntitiesOfClass(type, getBoundingBox().inflate(48), e -> e.isAlive() && e.entityTags().contains(BROOD_TAG));
    }

    // ---- Blight Spores: she draws breath, then breathes a poison cloud where the target stood

    void startSpores(LivingEntity target) {
        setAction(SPORE_TELL);
        aim = target.position();
        cry(SoundEvents.CREAKING_AMBIENT, 3, 0.4F);
    }

    private void sporeTell(@Nullable LivingEntity target) {
        if (target != null && actionTicks <= SPORE_WIND - 8) aim = target.position(); // the last 8 ticks: locked
        next(SPORE_WIND, SPORES);
    }

    private void spores(ServerLevel level) {
        if (actionTicks == 1 && aim != null) {
            Vec3 mouth = position().add(0, getBbHeight() * 0.82, 0);
            for (int i = 0; i <= 12; i++) {
                Vec3 p = mouth.lerp(aim, i / 12.0);
                level.sendParticles(BLIGHT, p.x, p.y, p.z, 3, 0.2, 0.2, 0.2, 0.01);
            }
            AreaEffectCloud cloud = new AreaEffectCloud(level, aim.x, aim.y, aim.z);
            cloud.setOwner(this);
            cloud.setRadius(2.2F + 0.2F * ritualLevel());
            cloud.setDuration(160);
            cloud.setRadiusPerTick(0);
            cloud.setWaitTime(4);
            cloud.setCustomParticle(BLIGHT);
            cloud.addEffect(new MobEffectInstance(MobEffects.POISON, 100, ritualLevel() >= 5 ? 1 : 0));
            level.addFreshEntity(cloud);
            cry(SoundEvents.CREAKING_ATTACK, 2, 0.5F);
        }
        next(16, IDLE);
    }

    // ---- root walls: arcs of roots rise round the arena (dust shows where), and wither after 12 s

    void startWalls(ServerLevel level) {
        setAction(WALLS);
        wallCd = 500;
        wallPlan.clear();
        Vec3 c = centre();
        int arcs = 1 + ritualLevel();
        for (int n = 0; n < arcs; n++) {
            double r = 3 + random.nextDouble() * 4.2, from = random.nextDouble() * Mth.TWO_PI, span = 0.9 + random.nextDouble() * 0.5;
            for (double a = from; a < from + span; a += 0.7 / r) {
                BlockPos p = ground(c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r);
                if (!wallPlan.contains(p)) wallPlan.add(p);
            }
        }
        cry(SoundEvents.CREAKING_ACTIVATE, 3, 0.6F);
    }

    private void walls(ServerLevel level) {
        if (actionTicks < WALL_TELL && actionTicks % 4 == 1)
            for (BlockPos p : wallPlan) level.sendParticles(ParticleTypes.DUST_PLUME, p.getX() + 0.5, p.getY() + 0.1, p.getZ() + 0.5, 2, 0.3, 0.05, 0.3, 0.01);
        if (actionTicks == WALL_TELL) {
            int height = ritualLevel() >= 5 ? 3 : 2;
            for (BlockPos p : wallPlan) {
                for (int y = 0; y < height; y++) {
                    BlockPos q = p.above(y);
                    if (!level.getBlockState(q).canBeReplaced() || !level.getEntitiesOfClass(LivingEntity.class, new AABB(q)).isEmpty()) break;
                    level.setBlockAndUpdate(q, RootmotherSetup.ROOT_WALL.get().defaultBlockState());
                }
            }
            if (!wallPlan.isEmpty()) level.playSound(null, BlockPos.containing(centre()), SoundEvents.ROOTS_BREAK, SoundSource.HOSTILE, 3, 0.4F);
        }
        next(34, IDLE);
    }

    // ---- Bramble Slam: arms up, then a ring of thorns runs out along the ground

    double slamRadius() {
        return 4 + getBbWidth();
    }

    void startSlam() {
        setAction(SLAM_TELL);
        slamHit.clear();
        cry(SoundEvents.CREAKING_FREEZE, 3, 0.5F);
    }

    private void slam(ServerLevel level) {
        if (actionTicks == 1) {
            cry(SoundEvents.CREAKING_ATTACK, 4, 0.4F);
            level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.3, getZ(), 2, 0.4, 0.1, 0.4, 0);
        }
        double r = 0.8 + actionTicks * (slamRadius() / 10);
        if (r <= slamRadius() + 0.5) {
            for (int i = 0; i < 24; i++) {
                double a = i / 24.0 * Mth.TWO_PI;
                level.sendParticles(ParticleTypes.CRIT, getX() + Math.cos(a) * r, getY() + 0.2, getZ() + Math.sin(a) * r, 1, 0, 0.15, 0, 0.02);
                if (i % 3 == 0) level.sendParticles(BLIGHT, getX() + Math.cos(a) * r, getY() + 0.3, getZ() + Math.sin(a) * r, 1, 0, 0.1, 0, 0);
            }
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r + 1, 1, r + 1), Rootmother::prey)) {
                double d = Math.hypot(e.getX() - getX(), e.getZ() - getZ());
                if (slamHit.contains(e) || Math.abs(d - r) > 0.9 || e.getY() > getY() + 0.6 || !e.onGround() && e.getDeltaMovement().y > -0.1) continue;
                slamHit.add(e); // jumped over: missed; on the ground: struck
                if (e.hurtServer(level, damageSources().mobAttack(this), 7 + 2 * ritualLevel())) {
                    Vec3 away = new Vec3(e.getX() - getX(), 0, e.getZ() - getZ()).normalize();
                    e.push(away.x * 0.9, 0.45, away.z * 0.9);
                    e.syncVelocity = true;
                }
            }
        }
        next(14, IDLE);
    }

    // ---- Bloom (Level V, phase 3)

    void startBloom(ServerLevel level) {
        phase3 = true;
        setAction(BLOOM);
        for (RootmotherHeart h : hearts) h.discard();
        hearts.clear();
        Vec3 c = centre();
        boolean coop = participants >= 2;
        double a = random.nextDouble() * Mth.TWO_PI, r = 5.8;
        for (int i = 0; i < (coop ? 2 : 1); i++, a += Math.PI) {
            BlockPos p = ground(c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r);
            hearts.add(RootmotherHeart.spawn(level, this, p, coop));
        }
        cry(SoundEvents.CREAKING_HEART_SPAWN, 4, 0.5F);
        for (Player p : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(HUNT_RANGE)))
            if (p instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable(coop ? "message.mechanical.rootmother.bloom" : "message.mechanical.rootmother.bloom_solo"));
    }

    private void bloom(ServerLevel level, @Nullable LivingEntity target) {
        hearts.removeIf(h -> h.isRemoved());
        if (hearts.isEmpty()) { // lost on a reload: grow them again
            startBloom(level);
            return;
        }
        if (actionTicks % 20 == 0) {
            heal(getMaxHealth() * 0.02F);
            level.sendParticles(BLIGHT, getX(), getY() + getBbHeight() * 0.5, getZ(), 20, getBbWidth(), getBbHeight() * 0.4, getBbWidth(), 0.02);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + getBbHeight() * 0.6, getZ(), 4, getBbWidth() * 0.5, 0.5, getBbWidth() * 0.5, 0);
            cry(SoundEvents.SPORE_BLOSSOM_BREAK, 2, 0.6F);
        }
        if (target != null && actionTicks % 70 == 35) lashAt(level, target.position()); // she still lashes out while she blooms
    }

    /** A heart was struck while open: with one heart that is enough; with two the other must have been struck just now too. */
    void heartStruck(ServerLevel level) {
        if (action() != BLOOM) return;
        long now = level.getGameTime();
        for (RootmotherHeart h : hearts) if (now - h.lastHit > HEART_SYNC) return;
        for (RootmotherHeart h : hearts) h.burst(level);
        hearts.clear();
        bloomCd = BLOOM_AGAIN;
        setAction(STUNNED);
        cry(SoundEvents.CREAKING_HEART_BREAK, 4, 0.6F);
        for (Player p : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(HUNT_RANGE)))
            if (p instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.mechanical.rootmother.cut"));
    }

    // ------------------------------------------------------------------ body

    private void cry(SoundEvent sound, float volume, float pitch) {
        if (!isSilent()) level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FIRE)) amount *= 2;
        if (action() == STUNNED) amount *= 1.5F;
        return super.hurtServer(level, source, amount);
    }

    /** Rooted (Levels I-III) nothing moves her; walking, she is still too heavy to push. */
    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
        if (walks()) super.push(x, y, z);
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** Her brood, her roots and hearts go with her. */
    private void clearBrood() {
        for (Entity e : level().getEntitiesOfClass(Entity.class, getBoundingBox().inflate(48), e -> e.entityTags().contains(BROOD_TAG) && e.isAlive()))
            if (e instanceof LivingEntity l && level() instanceof ServerLevel sl) {
                sl.sendParticles(BLIGHT, l.getX(), l.getY() + 0.5, l.getZ(), 10, 0.3, 0.4, 0.3, 0.02);
                l.discard();
            }
        for (RootmotherHeart h : hearts) h.discard();
        hearts.clear();
        for (RootmotherRoot r : level().getEntitiesOfClass(RootmotherRoot.class, getBoundingBox().inflate(48), r -> r.owner == this)) r.discard();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide()) clearBrood();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && reason == RemovalReason.DISCARDED) clearBrood();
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
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("ritual_level", ritualLevel());
        out.putInt("participants", participants);
        out.putBoolean("sized", sized);
        out.putBoolean("phase2", phase2);
        out.putBoolean("phase3", phase3);
    }

    /** {@code /summon mechanical:rootmother ~ ~ ~ {ritual_level:5,participants:2}} makes her as a ritual would. */
    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(LEVEL, Mth.clamp(in.getIntOr("ritual_level", 1), 1, Ritual.LEVELS));
        participants = Math.max(1, in.getIntOr("participants", 1));
        sized = in.getBooleanOr("sized", false);
        phase2 = in.getBooleanOr("phase2", false);
        phase3 = in.getBooleanOr("phase3", false);
        if (sized) grow();
    }

    // ------------------------------------------------------------------ client

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACTION.equals(key) && level().isClientSide()) actionStart = tickCount;
        if (LEVEL.equals(key)) refreshDimensions();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) return;
        if (tickCount - actionStart >= BLEND) lastAction = action();
        clientParticles();
    }

    /** Spores always drifting off her; drawn in to the mouth before she breathes; rising to her in the Bloom; embers at V. */
    private void clientParticles() {
        double w = getBbWidth(), h = getBbHeight();
        if (random.nextInt(4) == 0)
            level().addParticle(ParticleTypes.SPORE_BLOSSOM_AIR, getX() + (random.nextDouble() - 0.5) * w * 2, getY() + random.nextDouble() * h,
                    getZ() + (random.nextDouble() - 0.5) * w * 2, 0, 0, 0);
        if (ritualLevel() >= 5 && random.nextInt(3) == 0)
            level().addParticle(EMBER, getX() + (random.nextDouble() - 0.5) * w, getY() + h * (0.4 + random.nextDouble() * 0.3), getZ() + (random.nextDouble() - 0.5) * w, 0, 0.04, 0);
        Vec3 mouth = position().add(Vec3.directionFromRotation(0, yBodyRot).scale(w * 0.4)).add(0, h * 0.82, 0);
        if (action() == SPORE_TELL) for (int i = 0; i < 2; i++) {
            Vec3 from = mouth.add((random.nextDouble() - 0.5) * 4, (random.nextDouble() - 0.5) * 2, (random.nextDouble() - 0.5) * 4);
            Vec3 v = mouth.subtract(from).scale(0.08);
            level().addParticle(BLIGHT, from.x, from.y, from.z, v.x, v.y, v.z);
        }
        if (action() == SLAM_TELL) level().addParticle(ParticleTypes.FALLING_SPORE_BLOSSOM, getX() + (random.nextDouble() - 0.5) * w * 2, getY() + h,
                getZ() + (random.nextDouble() - 0.5) * w * 2, 0, 0, 0);
        if (action() == BLOOM) for (int i = 0; i < 2; i++) {
            double a = random.nextDouble() * Mth.TWO_PI, r = 2 + random.nextDouble() * 5;
            level().addParticle(BLIGHT, getX() + Math.cos(a) * r, getY() + 0.1, getZ() + Math.sin(a) * r, -Math.cos(a) * r * 0.03, 0.06, -Math.sin(a) * r * 0.03);
        }
    }

    public int lastAction() {
        return lastAction;
    }

    /** Ticks into the current action (client). */
    public float actionTime(float partial) {
        return tickCount - actionStart + partial;
    }

    public float blend(float partial) {
        return Mth.clamp(actionTime(partial) / BLEND, 0, 1);
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.CREAKING_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.CREAKING_HEART_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.CREAKING_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.CREAKING_STEP, 1.2F, 0.5F);
    }

    @Override
    protected float getSoundVolume() {
        return 2.5F;
    }

    @Override
    public float getVoicePitch() {
        return 0.5F + random.nextFloat() * 0.1F;
    }

    /** Thorns and rot keep the brood from harming her, and her from harming them. */
    @Override
    public boolean canAttack(LivingEntity target) {
        return prey(target) && super.canAttack(target);
    }
}
