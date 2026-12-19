package com.mechanical.ritual.boss;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mechanical.Undead;
import com.mechanical.ritual.Ritual;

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
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Barrow King (docs/ritual-circles-plan.md, Plains/Downs): the gravemound king, lord of the Draugr. One figure for
 * every ritual level, growing with it (scale 1.3 at I to 2.5 at V), each level adding a move:
 * <ul>
 * <li>I: <b>Raise Dead</b>, three dead out of the ground where it shakes and cracks first. He sits on his barrow throne
 * (part of his model) and does not leave it; whoever comes close is swatted (the arm goes up first).</li>
 * <li>II: + <b>Chalk Dust</b>: he draws breath (the dust streams into his mouth) and blows a cone of it that blinds,
 * aimed where he faced when the breath was full. Cold fog lies over the arena.</li>
 * <li>III: at half health he rises from the throne and draws his sword: <b>Bursting Graves</b> under the players,
 * in pale-green rings 1.2 s before they burst, and more dead rise.</li>
 * <li>IV: awakened, on a skeletal horse: <b>Charge</b> (it rears for a second, then runs a straight line), Barrow
 * Knights (armoured Draugr warriors) among the dead.</li>
 * <li>V: true form, crown flaring, on foot: the charge as a rush, and at a third of his health <b>Call of the Mound</b>:
 * a ring of dead keeps rising and the mound drains everyone near until two players stand on the two glowing grave
 * slabs at once (alone: one slab and a shorter window); a sealed call fells the ring and staggers him.</li>
 * </ul>
 * His dead burn in no sun, drop nothing ({@link Ritual#MOB_TAG}) and crumble when he falls. Health in a ritual:
 * {@link Ritual#bossHealth}. In a ritual the altar shows the boss bar, otherwise his own does. Drawn by
 * client.ritual.boss.BarrowKingClient.
 */
public class BarrowKing extends Monster {
    public static final int IDLE = 0, RAISE = 1, SWING = 2, INHALE = 3, BREATH = 4, GRAVES = 5, REAR = 6, CHARGE = 7, CALL = 8, STAGGER = 9, RISE = 10;
    /** How long each tell lasts (ticks): the ground shaking, the arm up, the breath in, the rings, the horse rearing. */
    public static final int RAISE_TELL = 30, SWING_WIND = 14, INHALE_TICKS = 26, BREATH_TICKS = 16, GRAVES_TELL = 24, REAR_TICKS = 20,
            CHARGE_MAX = 30, STAGGER_TICKS = 100, RISE_TICKS = 30;
    /** Ticks a player must hold the slab(s) to seal the mound; how long a Call stays open, together and alone. */
    public static final int SEAL_HOLD = 20, CALL_WINDOW = 300, CALL_WINDOW_SOLO = 160, CALL_PULSE = 40, CALL_AGAIN = 500;
    public static final double SLAB_RADIUS = 4.5, RING_RADIUS = 5.5, ARENA = 7;
    static final float[] SCALES = {1.3F, 1.6F, 1.9F, 2.2F, 2.5F};
    public static final String DEAD_TAG = "mechanical.barrow_dead";
    static final DustParticleOptions GRAVE_GLOW = new DustParticleOptions(0x8DFFB0, 1.2F), CHALK = new DustParticleOptions(0xE8E6DA, 2.2F),
            FOG = new DustParticleOptions(0xB8C8BE, 3.5F);

    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(BarrowKing.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(BarrowKing.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(BarrowKing.class, EntityDataSerializers.INT);
    /** 0: no slabs; 1 or 2 glowing grave slabs at {@link #SLAB_A} and {@link #SLAB_B}. */
    private static final EntityDataAccessor<Integer> SLABS = SynchedEntityData.defineId(BarrowKing.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> SLAB_A = SynchedEntityData.defineId(BarrowKing.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<BlockPos> SLAB_B = SynchedEntityData.defineId(BarrowKing.class, EntityDataSerializers.BLOCK_POS);

    private final ServerBossEvent bossEvent = new ServerBossEvent(getUUID(), Component.translatable("entity.mechanical.barrow_king"),
            BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_10);
    private final List<Mob> dead = new ArrayList<>();
    private final List<Vec3> spots = new ArrayList<>();
    private final Set<UUID> struck = new HashSet<>();
    private int participants = 1, actionTicks, cooldown = 60, moves, sealTicks, callTicks, nextCall;
    private boolean gathered;
    private Vec3 home, aim = Vec3.ZERO;

    // client: the blend between poses
    private int lastAction, actionStart = -100;
    private static final int BLEND = 6;

    public BarrowKing(EntityType<? extends BarrowKing> type, Level level) {
        super(type, level);
        xpReward = 0; // a ritual's rewards come from the altar
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, Ritual.bossHealth(1, 1)).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.ARMOR, 6).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, 40)
                .add(Attributes.MOVEMENT_SPEED, 0.24).add(Attributes.STEP_HEIGHT, 1.0);
    }

    /** What the ritual altar calls: a King of the given level, with health for that many participants, at pos. */
    public static LivingEntity spawnForRitual(ServerLevel level, Vec3 pos, int ritualLevel, int participants) {
        BarrowKing king = BarrowKingMobs.BARROW_KING.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        king.snapTo(pos.x, pos.y, pos.z, level.getRandom().nextFloat() * 360, 0);
        king.setup(ritualLevel, participants);
        king.addTag(Ritual.BOSS_TAG); // before it is seen, so no player gets its own bar beside the altar's
        level.addFreshEntity(king);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 3, 0.6F);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 1, pos.z, 40, 1.2, 0.8, 1.2, 0.02);
        return king;
    }

    /** Level, size and health for this many participants. */
    public void setup(int ritualLevel, int participants) {
        setRitualLevel(ritualLevel);
        this.participants = Math.max(1, participants);
        float hp = Ritual.bossHealth(ritualLevel(), this.participants);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        setHealth(hp);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACTION, IDLE);
        data.define(LEVEL, 1);
        data.define(PHASE, 1);
        data.define(SLABS, 0);
        data.define(SLAB_A, BlockPos.ZERO);
        data.define(SLAB_B, BlockPos.ZERO);
    }

    // ---- state

    public int action() {
        return entityData.get(ACTION);
    }

    void setAction(int action) {
        entityData.set(ACTION, action);
        actionTicks = 0;
    }

    public int ritualLevel() {
        return entityData.get(LEVEL);
    }

    public void setRitualLevel(int level) {
        int l = Mth.clamp(level, 1, Ritual.LEVELS);
        entityData.set(LEVEL, l);
        getAttribute(Attributes.SCALE).setBaseValue(SCALES[l - 1]);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(l == 4 ? 0.3 : 0.24);
        refreshDimensions();
    }

    public int phase() {
        return entityData.get(PHASE);
    }

    /** Levels I-II and the first half of III: on the throne. */
    public boolean seated() {
        int l = ritualLevel();
        return l <= 2 || l == 3 && phase() == 1 && action() != RISE;
    }

    /** Level IV rides. */
    public boolean mounted() {
        return ritualLevel() == 4;
    }

    /** IV and V walk; I-III never leave their place. */
    public boolean walks() {
        return ritualLevel() >= 4;
    }

    public int slabs() {
        return entityData.get(SLABS);
    }

    public BlockPos slab(int i) {
        return entityData.get(i == 0 ? SLAB_A : SLAB_B);
    }

    public List<Mob> dead() {
        dead.removeIf(m -> !m.isAlive());
        return dead;
    }

    boolean solo() {
        return participants <= 1;
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return entityData != null && mounted() ? EntityDimensions.scalable(1.3F, 2.5F).withEyeHeight(2.25F) : super.getDefaultDimensions(pose);
    }

    // ---- the fight

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (home == null) home = position();
        if (!gathered) gather(level);
        bossEvent.setProgress(getHealth() / getMaxHealth());
        keepTheDead(level);
        LivingEntity target = getTarget();
        if (target != null && (!prey(target) || distanceToSqr(target) > 48 * 48)) setTarget(target = null);
        if (target == null && tickCount % 20 == 0 && level.getNearestPlayer(this, 32) instanceof Player p && prey(p)) setTarget(target = p);
        if (ritualLevel() >= 2 && tickCount % 4 == 0) fog(level);
        phases(level);
        actionTicks++;
        switch (action()) {
            case RAISE -> raise(level);
            case SWING -> swing(level);
            case INHALE -> inhale(level);
            case BREATH -> breath(level);
            case GRAVES -> graves(level);
            case REAR -> rear(level, target);
            case CHARGE -> charge(level);
            case CALL -> call(level);
            case STAGGER -> { if (actionTicks >= STAGGER_TICKS) rest(30); }
            case RISE -> { if (actionTicks >= RISE_TICKS) rest(20); }
            default -> idle(level, target);
        }
    }

    /** After a reload: his dead around him are his again. */
    private void gather(ServerLevel level) {
        gathered = true;
        dead.addAll(level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(24), m -> m.isAlive() && m.entityTags().contains(DEAD_TAG)));
    }

    /** No sun burns them (the mound keeps its own); they go for his prey. */
    private void keepTheDead(ServerLevel level) {
        for (Mob m : dead()) {
            if (m.getRemainingFireTicks() > 0 && !m.isInLava()) m.clearFire(); // shortcut: also puts out a fire-aspect blade's fire
            if (tickCount % 20 == 0 && getTarget() != null && (m.getTarget() == null || !m.getTarget().isAlive())) m.setTarget(getTarget());
        }
    }

    private void phases(ServerLevel level) {
        float hp = getHealth() / getMaxHealth();
        int l = ritualLevel();
        if (l >= 3 && phase() == 1 && hp <= 0.5F) {
            entityData.set(PHASE, 2);
            if (l == 3) {
                setAction(RISE);
                tell(level, "message.mechanical.barrow_king.rises");
            } else {
                setAction(RAISE);
                pickSpots(level, 2);
            }
            cry(SoundEvents.WARDEN_EMERGE, 4, 0.5F);
            level.sendParticles(ParticleTypes.SOUL, getX(), getY() + 1, getZ(), 40, 2, 1, 2, 0.05);
        } else if (l == 5 && phase() == 2 && hp <= 1 / 3F) {
            entityData.set(PHASE, 3);
            startCall(level);
        } else if (phase() == 3 && action() == IDLE && --nextCall <= 0) {
            startCall(level);
        }
    }

    /** The next move when its time has come: a swat for who stands close, else one of the level's moves in turn. */
    private void idle(ServerLevel level, LivingEntity target) {
        if (target == null) {
            getNavigation().stop();
            return;
        }
        getLookControl().setLookAt(target, 30, 30);
        if (!walks()) turnTo(target.position(), 4);
        double reach = reach();
        boolean close = distanceToSqr(target) < reach * reach;
        if (walks() && !close) getNavigation().moveTo(target, mounted() ? 1.1 : 1.0);
        else getNavigation().stop();
        if (--cooldown > 0) return;
        if (close) {
            setAction(SWING);
            cry(SoundEvents.WITHER_SKELETON_AMBIENT, 2, 0.5F);
            return;
        }
        List<Integer> moves = new ArrayList<>();
        int l = ritualLevel();
        if (dead().size() < maxDead()) moves.add(RAISE);
        if (l >= 2) moves.add(INHALE);
        if (l >= 3 && phase() >= 2 || l >= 4) moves.add(GRAVES);
        if (l >= 4) moves.add(REAR);
        if (moves.isEmpty()) {
            cooldown = 20;
            return;
        }
        int move = moves.get(this.moves++ % moves.size());
        setAction(move);
        getNavigation().stop();
        switch (move) {
            case RAISE -> {
                pickSpots(level, raiseCount());
                cry(SoundEvents.EVOKER_PREPARE_SUMMON, 3, 0.5F);
            }
            case INHALE -> cry(SoundEvents.WARDEN_SNIFF, 4, 0.55F);
            case GRAVES -> {
                spots.clear();
                for (Player p : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(20), BarrowKing::prey))
                    spots.add(p.position());
                if (spots.isEmpty()) spots.add(target.position());
                cry(SoundEvents.ROOTED_DIRT_BREAK, 3, 0.5F);
            }
            case REAR -> cry(mounted() ? SoundEvents.SKELETON_HORSE_AMBIENT : SoundEvents.RAVAGER_ROAR, 4, mounted() ? 0.6F : 0.7F);
            default -> { }
        }
    }

    double reach() {
        return 1.2 + getScale() * 1.1;
    }

    private void turnTo(Vec3 at, float step) {
        float want = (float) Math.toDegrees(Math.atan2(at.z - getZ(), at.x - getX())) - 90;
        setYRot(Mth.approachDegrees(getYRot(), want, step));
        yBodyRot = getYRot();
    }

    int maxDead() {
        return 3 + ritualLevel() + (participants - 1) * 2;
    }

    int raiseCount() {
        int l = ritualLevel();
        return l == 1 || l == 2 ? 3 : phase() >= 2 ? 5 : 4;
    }

    /** Where the dead will come up: round him, 3-5 blocks out, on the floor. */
    private void pickSpots(ServerLevel level, int n) {
        spots.clear();
        float start = getRandom().nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < n; i++) {
            float a = start + Mth.TWO_PI * i / n + (getRandom().nextFloat() - 0.5F) * 0.6F;
            double r = 3 + getRandom().nextDouble() * 2;
            spots.add(floor(level, getX() + Mth.cos(a) * r, getZ() + Mth.sin(a) * r));
        }
    }

    /** The top of the ground at x z, near his own height. */
    private Vec3 floor(ServerLevel level, double x, double z) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
        double y = Math.abs(top - getY()) <= 3 ? top : getY();
        return new Vec3(x, y, z);
    }

    /** The tell: the ground shakes and cracks where they will come. Then they stand up out of it. */
    private void raise(ServerLevel level) {
        for (Vec3 s : spots) {
            BlockState ground = level.getBlockState(BlockPos.containing(s).below());
            if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), s.x, s.y + 0.1, s.z, 3, 0.35, 0.05, 0.35, 0.05);
            if (actionTicks % 4 == 0) level.sendParticles(GRAVE_GLOW, s.x, s.y + 0.05, s.z, 2, 0.4, 0, 0.4, 0);
        }
        if (actionTicks == RAISE_TELL / 2) cry(SoundEvents.GRAVEL_BREAK, 2, 0.6F);
        if (actionTicks < RAISE_TELL) return;
        int knights = ritualLevel() >= 4 ? (participants > 1 ? 2 : 1) : 0;
        for (Vec3 s : spots) {
            if (dead().size() >= maxDead()) break;
            raiseOne(level, s, knights-- > 0);
        }
        cry(SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 2, 0.5F);
        rest(60);
    }

    /** One of the dead, or a Barrow Knight (an armoured Draugr warrior), up out of the ground at s. */
    Mob raiseOne(ServerLevel level, Vec3 s, boolean knight) {
        Mob m;
        if (knight) {
            Zombie z = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.MOB_SUMMONED);
            do z.setUUID(UUID.randomUUID()); while (Undead.zombieLook(z) != Undead.ZombieLook.WARRIOR);
            z.setCustomName(Component.translatable("entity.mechanical.barrow_knight"));
            z.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
            z.getAttribute(Attributes.ARMOR).setBaseValue(10);
            var reinforce = z.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
            if (reinforce != null) reinforce.setBaseValue(0);
            m = z;
        } else {
            m = EntityTypes.SKELETON.create(level, EntitySpawnReason.MOB_SUMMONED);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(s)), EntitySpawnReason.MOB_SUMMONED, null);
        }
        m.snapTo(s.x, s.y, s.z, getRandom().nextFloat() * 360, 0);
        m.setPersistenceRequired();
        m.addTag(DEAD_TAG);
        m.addTag(Ritual.MOB_TAG);
        m.setTarget(getTarget());
        level.addFreshEntity(m);
        m.setHealth(m.getMaxHealth());
        dead.add(m);
        BlockState ground = level.getBlockState(BlockPos.containing(s).below());
        if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), s.x, s.y + 0.3, s.z, 30, 0.4, 0.3, 0.4, 0.15);
        level.sendParticles(ParticleTypes.SOUL, s.x, s.y + 0.5, s.z, 6, 0.3, 0.4, 0.3, 0.02);
        return m;
    }

    /** The sword arm (or a bony hand on the throne) goes up, then comes down on what stands in front of him. */
    private void swing(ServerLevel level) {
        if (actionTicks < SWING_WIND) return;
        if (actionTicks == SWING_WIND) {
            cry(SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.5F);
            Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
            double reach = reach() + 0.6;
            for (LivingEntity e : foes(level, getBoundingBox().inflate(reach, 1, reach))) {
                Vec3 to = e.position().subtract(position());
                if (to.horizontalDistance() <= reach + e.getBbWidth() / 2 && to.horizontalDistance() > 0.01 && to.normalize().dot(ahead) > 0.2
                        && doHurtTarget(level, e)) {
                    e.push(ahead.x * 0.8, 0.25, ahead.z * 0.8);
                    e.syncVelocity = true;
                }
            }
        }
        if (actionTicks >= SWING_WIND + 10) rest(cooldownAfter());
    }

    /** The breath in: dust streams into his mouth from all round; the aim is locked for the last few ticks. */
    private void inhale(ServerLevel level) {
        LivingEntity target = getTarget();
        if (target != null && actionTicks < INHALE_TICKS - 8) turnTo(target.position(), walks() ? 10 : 6);
        Vec3 mouth = mouth();
        for (int i = 0; i < 3; i++) {
            Vec3 from = mouth.add((getRandom().nextDouble() - 0.5) * 6, (getRandom().nextDouble() - 0.6) * 3, (getRandom().nextDouble() - 0.5) * 6);
            Vec3 v = mouth.subtract(from).scale(0.12);
            level.sendParticles(CHALK, from.x, from.y, from.z, 0, v.x, v.y, v.z, 1);
        }
        if (actionTicks < INHALE_TICKS) return;
        aim = Vec3.directionFromRotation(0, getYRot());
        struck.clear();
        setAction(BREATH);
        cry(SoundEvents.ELDER_GUARDIAN_CURSE, 2, 1.6F);
    }

    Vec3 mouth() {
        return position().add(Vec3.directionFromRotation(0, getYRot()).scale(0.4 * getScale())).add(0, getBbHeight() * 0.82, 0);
    }

    double breathLength() {
        return 6 + getScale() * 1.5;
    }

    /** A cone of chalk dust: whoever is in it is blinded and slowed, once per breath. */
    private void breath(ServerLevel level) {
        Vec3 mouth = mouth();
        double len = breathLength();
        for (int i = 0; i < 6; i++) {
            double d = getRandom().nextDouble() * len;
            Vec3 side = new Vec3(-aim.z, 0, aim.x).scale((getRandom().nextDouble() - 0.5) * d * 0.9);
            Vec3 at = mouth.add(aim.scale(d)).add(side).add(0, -d * 0.12, 0);
            level.sendParticles(CHALK, at.x, at.y, at.z, 1, 0.2, 0.2, 0.2, 0);
            if (i == 0) level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 1, 0.3, 0.2, 0.3, 0.01);
        }
        for (LivingEntity e : foes(level, new AABB(mouth, mouth).inflate(len))) {
            if (!struck.contains(e.getUUID()) && inCone(mouth, aim, len, e.position().add(0, e.getBbHeight() / 2, 0))) {
                struck.add(e.getUUID());
                e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80), this);
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40), this);
                e.hurtServer(level, damageSources().mobAttack(this), 2);
            }
        }
        if (actionTicks >= BREATH_TICKS) rest(cooldownAfter());
    }

    /** Within len of from, and within 32 degrees of the way it blows (seen from above). */
    static boolean inCone(Vec3 from, Vec3 dir, double len, Vec3 at) {
        Vec3 to = at.subtract(from);
        double flat = to.horizontalDistance();
        if (flat > len || Math.abs(to.y) > 3 + flat * 0.4) return false;
        return flat < 0.8 || (to.x * dir.x + to.z * dir.z) / flat > Math.cos(Math.toRadians(32));
    }

    /** Rings of pale light where the players stood; after the tell the graves burst there. */
    private void graves(ServerLevel level) {
        if (actionTicks % 3 == 0) for (Vec3 s : spots) ring(level, s, 1.6, 14);
        if (actionTicks < GRAVES_TELL) return;
        float damage = 5 + ritualLevel();
        boolean rises = true;
        for (Vec3 s : spots) {
            BlockState ground = level.getBlockState(BlockPos.containing(s).below());
            if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), s.x, s.y + 0.3, s.z, 50, 0.8, 0.4, 0.8, 0.2);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, s.x, s.y + 0.2, s.z, 20, 0.6, 0.2, 0.6, 0.08);
            level.playSound(null, s.x, s.y, s.z, SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 2, 0.5F);
            for (LivingEntity e : foes(level, new AABB(s, s).inflate(1.7, 2, 1.7))) {
                if (e.position().subtract(s).horizontalDistance() > 1.7) continue;
                if (e.hurtServer(level, damageSources().mobAttack(this), damage)) {
                    e.push(0, 0.55, 0);
                    e.syncVelocity = true;
                }
            }
            if (rises && dead().size() < maxDead()) { // and one comes up out of the first open grave
                raiseOne(level, s, false);
                rises = false;
            }
        }
        rest(cooldownAfter());
    }

    static void ring(ServerLevel level, Vec3 c, double r, int n) {
        for (int i = 0; i < n; i++) {
            double a = Mth.TWO_PI * i / n;
            level.sendParticles(GRAVE_GLOW, c.x + Math.cos(a) * r, c.y + 0.1, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    /** The horse rears (on foot: he crouches); the line is locked for the last few ticks, then he charges along it. */
    private void rear(ServerLevel level, LivingEntity target) {
        getNavigation().stop();
        if (target != null && actionTicks < REAR_TICKS - 6) turnTo(target.position(), 12);
        if (actionTicks < REAR_TICKS) return;
        aim = Vec3.directionFromRotation(0, getYRot());
        struck.clear();
        setAction(CHARGE);
        cry(mounted() ? SoundEvents.HORSE_ANGRY : SoundEvents.RAVAGER_ROAR, 3, 0.5F);
    }

    double chargeSpeed() {
        return mounted() ? 0.85 : 0.6;
    }

    /** Straight down the line until a wall, the edge of the arena or the time stops him; whoever is in the way is run down. */
    private void charge(ServerLevel level) {
        setDeltaMovement(aim.x * chargeSpeed(), getDeltaMovement().y, aim.z * chargeSpeed());
        yBodyRot = getYRot();
        BlockState ground = level.getBlockState(blockPosition().below());
        if (!ground.isAir() && actionTicks % 2 == 0)
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY() + 0.1, getZ(), 6, 0.5, 0.1, 0.5, 0.1);
        if (mounted() && actionTicks % 6 == 0) cry(SoundEvents.HORSE_GALLOP, 1.5F, 0.6F);
        for (LivingEntity e : foes(level, getBoundingBox().inflate(0.4))) {
            if (struck.add(e.getUUID()) && e.hurtServer(level, damageSources().mobAttack(this), 6 + 2 * ritualLevel())) {
                e.push(aim.x * 1.2, 0.5, aim.z * 1.2);
                e.syncVelocity = true;
            }
        }
        boolean out = home != null && position().add(aim.scale(1.5)).subtract(home).horizontalDistance() > ARENA;
        if (actionTicks > 2 && horizontalCollision || actionTicks >= CHARGE_MAX || out) {
            setDeltaMovement(0, getDeltaMovement().y, 0);
            rest(cooldownAfter() + 10);
        }
    }

    // ---- Call of the Mound

    private void startCall(ServerLevel level) {
        setAction(CALL);
        getNavigation().stop();
        callTicks = 0;
        sealTicks = 0;
        placeSlabs(level);
        cry(SoundEvents.WARDEN_EMERGE, 5, 0.4F);
        tell(level, solo() ? "message.mechanical.barrow_king.call_solo" : "message.mechanical.barrow_king.call");
    }

    /** Two slabs on opposite sides round where he began (alone: one). */
    void placeSlabs(ServerLevel level) {
        Vec3 c = home != null ? home : position();
        double a = getRandom().nextDouble() * Mth.TWO_PI;
        Vec3 sa = floor(level, c.x + Math.cos(a) * SLAB_RADIUS, c.z + Math.sin(a) * SLAB_RADIUS);
        Vec3 sb = floor(level, c.x - Math.cos(a) * SLAB_RADIUS, c.z - Math.sin(a) * SLAB_RADIUS);
        entityData.set(SLAB_A, BlockPos.containing(sa));
        entityData.set(SLAB_B, BlockPos.containing(sb));
        entityData.set(SLABS, solo() ? 1 : 2);
    }

    int window() {
        return solo() ? CALL_WINDOW_SOLO : CALL_WINDOW;
    }

    /** True if a player stands on slab i. */
    boolean held(ServerLevel level, int i) {
        Vec3 c = Vec3.atBottomCenterOf(slab(i));
        return !level.getEntitiesOfClass(Player.class, new AABB(c, c).inflate(0.9, 1.5, 0.9), p -> p.isAlive() && !p.isSpectator()).isEmpty();
    }

    /** The ring of dead keeps rising and the mound drains the living, until the slabs are held together; an open window that runs out surges. */
    private void call(ServerLevel level) {
        callTicks++;
        Vec3 c = home != null ? home : position();
        for (int i = 0; i < slabs(); i++) {
            Vec3 s = Vec3.atBottomCenterOf(slab(i));
            if (actionTicks % 4 == 0) ring(level, s, 0.8, 8);
            level.sendParticles(GRAVE_GLOW, s.x, s.y + 0.2 + getRandom().nextDouble() * 2.5, s.z, 1, 0.15, 0.2, 0.15, 0);
        }
        if (actionTicks % 10 == 0) ring(level, c, RING_RADIUS, 28);
        boolean all = slabs() > 0;
        for (int i = 0; i < slabs(); i++) all &= held(level, i);
        sealTicks = all ? sealTicks + 1 : 0;
        if (sealTicks >= SEAL_HOLD) {
            seal(level);
            return;
        }
        if (callTicks % CALL_PULSE == 0) {
            for (LivingEntity e : foes(level, new AABB(c, c).inflate(10, 4, 10))) e.hurtServer(level, damageSources().magic(), 2);
            if (dead().size() < maxDead() + 2) {
                double a = getRandom().nextDouble() * Mth.TWO_PI;
                raiseOne(level, floor(level, c.x + Math.cos(a) * RING_RADIUS, c.z + Math.sin(a) * RING_RADIUS), false);
            }
            cry(SoundEvents.WITHER_SKELETON_AMBIENT, 3, 0.4F);
        }
        if (callTicks >= window()) { // the mound surges, and the slabs wake elsewhere
            for (LivingEntity e : foes(level, new AABB(c, c).inflate(10, 4, 10))) e.hurtServer(level, damageSources().magic(), 5);
            level.sendParticles(ParticleTypes.SOUL, c.x, c.y + 0.5, c.z, 80, RING_RADIUS, 0.5, RING_RADIUS, 0.05);
            cry(SoundEvents.RAVAGER_ROAR, 4, 0.4F);
            placeSlabs(level);
            callTicks = 0;
        }
    }

    /** Sealed: the ring of dead falls, the slabs go dark and he staggers to one knee. */
    void seal(ServerLevel level) {
        for (Mob m : dead()) crumble(level, m);
        dead.clear();
        entityData.set(SLABS, 0);
        hurtServer(level, damageSources().magic(), getMaxHealth() * 0.08F);
        setAction(STAGGER);
        nextCall = CALL_AGAIN;
        cry(SoundEvents.WITHER_SKELETON_DEATH, 4, 0.5F);
        tell(level, "message.mechanical.barrow_king.sealed");
    }

    private static void crumble(ServerLevel level, Mob m) {
        level.sendParticles(ParticleTypes.SOUL, m.getX(), m.getY() + 1, m.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
        level.sendParticles(ParticleTypes.POOF, m.getX(), m.getY() + 1, m.getZ(), 10, 0.3, 0.6, 0.3, 0.02);
        m.discard();
    }

    // ---- helpers

    private void rest(int ticks) {
        cooldown = ticks;
        setAction(IDLE);
    }

    private int cooldownAfter() {
        return Math.max(25, 75 - 8 * ritualLevel());
    }

    /** Cold fog over the barrow, low on the ground round where he began. */
    private void fog(ServerLevel level) {
        Vec3 c = home != null ? home : position();
        double a = getRandom().nextDouble() * Mth.TWO_PI, r = getRandom().nextDouble() * 8;
        level.sendParticles(FOG, c.x + Math.cos(a) * r, c.y + 0.3, c.z + Math.sin(a) * r, 1, 0.6, 0.1, 0.6, 0);
    }

    private void tell(ServerLevel level, String key) {
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(32))) p.sendOverlayMessage(Component.translatable(key));
    }

    private void cry(SoundEvent sound, float volume, float pitch) {
        if (!isSilent()) level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    private static boolean prey(LivingEntity e) {
        return e.isAlive() && !(e instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    /** The living his blows can hit: not himself, not his dead, not the ritual's other monsters. */
    List<LivingEntity> foes(ServerLevel level, AABB box) {
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> e != this && prey(e) && !e.entityTags().contains(DEAD_TAG)
                && !e.entityTags().contains(Ritual.MOB_TAG) && !(e instanceof BarrowKing));
    }

    /** Seated or standing his ground, nothing moves him but his own charge. */
    @Override
    public void travel(Vec3 input) {
        if (!walks() && action() != CHARGE) {
            super.travel(Vec3.ZERO);
            setDeltaMovement(0, getDeltaMovement().y, 0);
        } else super.travel(input);
    }

    @Override
    public boolean isPushable() {
        return walks();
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
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && getTarget() == null && source.getEntity() instanceof LivingEntity by && by != this && prey(by)) setTarget(by);
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel sl) {
            for (Mob m : dead()) crumble(sl, m);
            entityData.set(SLABS, 0);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel sl && reason == RemovalReason.DISCARDED) for (Mob m : dead()) crumble(sl, m);
        super.remove(reason);
        bossEvent.removeAllPlayers();
    }

    /** In a ritual the altar's bar is his; anywhere else he shows his own. */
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
        if (home != null) {
            out.putBoolean("has_home", true);
            out.putDouble("home_x", home.x);
            out.putDouble("home_y", home.y);
            out.putDouble("home_z", home.z);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        setRitualLevel(in.getIntOr("ritual_level", 1));
        participants = Math.max(1, in.getIntOr("participants", 1));
        entityData.set(PHASE, in.getIntOr("phase", 1));
        if (in.getBooleanOr("has_home", false))
            home = new Vec3(in.getDoubleOr("home_x", 0), in.getDoubleOr("home_y", 0), in.getDoubleOr("home_z", 0));
        if (phase() == 3) nextCall = 100;
    }

    // ---- client

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (LEVEL.equals(key)) refreshDimensions();
        if (ACTION.equals(key) && level().isClientSide()) {
            lastAction = blend(0) >= 1 ? action0 : lastAction;
            action0 = action();
            actionStart = tickCount;
        }
    }

    private int action0;

    /** The pose he comes from, until {@link #blend} reaches 1. */
    public int lastAction() {
        return lastAction;
    }

    public float blend(float partial) {
        return Mth.clamp((tickCount - actionStart + partial) / BLEND, 0, 1);
    }

    /** Ticks into the current action, on the client. */
    public float actionTime(float partial) {
        return tickCount - actionStart + partial;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() || isDeadOrDying()) return;
        if (ritualLevel() == 5 || action() == CALL) { // the crown flares: motes of the grave light off its spikes
            double r = getBbWidth() * 0.35;
            level().addParticle(GRAVE_GLOW, getX() + (random.nextDouble() - 0.5) * r * 2, getY() + getBbHeight() * 1.02 + random.nextDouble() * 0.5,
                    getZ() + (random.nextDouble() - 0.5) * r * 2, 0, 0.04, 0);
        }
        if (action() == RAISE && random.nextInt(3) == 0) // his hands draw the grave light up
            level().addParticle(ParticleTypes.SOUL, getX() + (random.nextDouble() - 0.5) * getBbWidth() * 2, getY() + getBbHeight() * 0.9,
                    getZ() + (random.nextDouble() - 0.5) * getBbWidth() * 2, 0, 0.03, 0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.WITHER_SKELETON_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WITHER_SKELETON_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_SKELETON_DEATH;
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
