package com.mechanical.capital;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Capital's common folk (docs/capital-plan.md, "Common folk"): men, women, boys and girls without a trade, who just live in
 * the city. One entity type; the synced {@link #VARIANT} says who this one is: group (0 man, 1 woman, 2 boy, 3 girl) | skin 0..35
 * (tier = skin / 12: 0 poor, 1 common, 2 well-off) | build (height and width scale) | idle pose | gait. Looks, model and skins:
 * scripts/gen_capital_commoners.py ({@link CapitalCommonerLook}). Placeholders like the guards: nothing harms them (only /kill),
 * they are not pushed, never despawn, and no monster goes for them. They stand (mostly), stroll to a spot within
 * {@link #ROAM} blocks of home and stand again, talk in twos, and the children run about, spin and sit. Set by
 * {@link CapitalCommonerSpawns}.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public class CapitalCommoner extends PathfinderMob {
    public static final DeferredHolder<EntityType<?>, EntityType<CapitalCommoner>> TYPE = ENTITY_TYPES.registerEntityType("capital_commoner", CapitalCommoner::new,
            MobCategory.MISC, b -> b.sized(0.6F, 1.85F).eyeHeight(1.66F).clientTrackingRange(8));
    public static final DeferredItem<SpawnEggItem> EGG = ITEMS.registerItem("capital_commoner_spawn_egg", SpawnEggItem::new, p -> p.spawnEgg(TYPE.get()));

    public static final int MAN = 0, WOMAN = 1, BOY = 2, GIRL = 3;
    /** What they are doing, synced for the animations. */
    public static final int STAND = 0, CHAT = 1, SIT = 2, SPIN = 3, PLAY = 4;
    /** How far from home they stroll. */
    public static final int ROAM = 12;

    public static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(CapitalCommoner.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(CapitalCommoner.class, EntityDataSerializers.INT);

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, -1);
        builder.define(ACT, STAND);
    }

    // ---- the variant: group | skin << 2 | build << 8 | pose << 11 | gait << 14

    public static int variant(int group, int skin, int build, int pose, int gait) {
        return group | skin << 2 | build << 8 | pose << 11 | gait << 14;
    }

    public static int group(int v) {
        return v & 3;
    }

    public static int skin(int v) {
        return v >> 2 & 63;
    }

    public static int tier(int v) {
        return Math.min(CapitalCommonerLook.TIERS - 1, skin(v) / CapitalCommonerLook.PER_TIER);
    }

    public static int build(int v) {
        return v >> 8 & 7;
    }

    public static int pose(int v) {
        return v >> 11 & 7;
    }

    public static int gait(int v) {
        return v >> 14 & 3;
    }

    public static boolean child(int v) {
        return group(v) >= BOY;
    }

    public static boolean elder(int v) {
        return v >= 0 && CapitalCommonerLook.ELDER[group(v)][Math.min(skin(v), CapitalCommonerLook.SKINS - 1)];
    }

    /** A random one of the group at wealth tier; weathered (tanned, wool caps, oilskin) mostly for the harbour. */
    public static int random(RandomSource r, int group, int tier, boolean weathered) {
        int per = CapitalCommonerLook.PER_TIER, n;
        float roll = r.nextFloat();
        boolean kid = group >= BOY;
        if (weathered && roll < 0.5F) n = CapitalCommonerLook.WEATHERED + r.nextInt(2);
        else if (!kid && roll > 0.88F) n = CapitalCommonerLook.ELDERLY + r.nextInt(2);
        else n = kid && roll > 0.9F ? CapitalCommonerLook.ELDERLY + r.nextInt(2) : r.nextInt(CapitalCommonerLook.WEATHERED);
        int skin = Mth.clamp(tier, 0, CapitalCommonerLook.TIERS - 1) * per + n;
        int gait = kid ? 3 : n >= CapitalCommonerLook.ELDERLY ? 2 : r.nextInt(2);
        return variant(group, skin, r.nextInt(CapitalCommonerLook.BUILDS), r.nextInt(CapitalCommonerLook.POSES), gait);
    }

    public int variant() {
        return entityData.get(VARIANT);
    }

    public int act() {
        return entityData.get(ACT);
    }

    public void setVariant(int v) {
        entityData.set(VARIANT, v);
        refreshDimensions();
    }

    private void setAct(int a) {
        if (act() != a) entityData.set(ACT, a);
    }

    /** The hitbox of a variant: adults 0.6 wide, children 0.5 wide and about 1.2 tall, scaled by the build. */
    public static EntityDimensions dimensions(int v) {
        v = Math.max(0, v);
        int g = group(v), b = Math.min(build(v), CapitalCommonerLook.BUILDS - 1);
        float hs = CapitalCommonerLook.BUILD[b][0] * CapitalCommonerLook.BASE_H[g], ws = CapitalCommonerLook.BUILD[b][1];
        float height = (child(v) ? 1.22F : 1.85F) * hs;
        return EntityDimensions.scalable((child(v) ? 0.5F : 0.6F) * Math.min(1.0F, ws), height).withEyeHeight(height * 0.9F);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        SynchedEntityData data = this.entityData; // called from the constructors before it exists
        return data == null ? super.getDefaultDimensions(pose) : dimensions(data.get(VARIANT));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (VARIANT.equals(key)) refreshDimensions();
    }

    // ---- behaviour

    @Nullable BlockPos home;
    /** The chunk it was set in (what /capital rebuild takes away with it), or Long.MIN_VALUE. */
    long origin = Long.MIN_VALUE;
    @Nullable UUID partner;
    private int timer;
    @Nullable private BlockPos goal;
    private int walkTicks, spinDir = 1;

    public CapitalCommoner(EntityType<? extends CapitalCommoner> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setPathfindingMalus(PathType.WATER, -1.0F);
        setPathfindingMalus(PathType.WATER_BORDER, -1.0F);
        setPathfindingMalus(PathType.DOOR_WOOD_CLOSED, -1.0F);
        setPathfindingMalus(PathType.DOOR_IRON_CLOSED, -1.0F);
        setPathfindingMalus(PathType.TRAPDOOR, -1.0F);
        setPathfindingMalus(PathType.FENCE, -1.0F);
        setPathfindingMalus(PathType.DAMAGING, -1.0F);
    }

    public static void init() {}

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(TYPE.get(), PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 100.0).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 20.0).build());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F, 0.05F));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        SpawnGroupData out = super.finalizeSpawn(level, difficulty, reason, data);
        if (variant() < 0) { // from an egg or /summon: anyone
            RandomSource r = level.getRandom();
            setVariant(random(r, r.nextInt(4), 1, false));
        }
        return out;
    }

    /** Puts it on the block it stands in, facing yaw; this is its home. */
    public void setUp(BlockPos at, float yaw) {
        home = at.immutable();
        snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        yBodyRot = yHeadRot = yaw;
    }

    private double speed() {
        int v = variant();
        if (act() == PLAY) return 1.0;
        if (elder(v)) return 0.32;
        return switch (gait(Math.max(0, v))) {
            case 0 -> 0.6;
            case 1 -> 0.45;
            case 2 -> 0.34;
            default -> child(v) ? 0.75 : 0.6;
        };
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (home == null) home = blockPosition();
        int a = act();
        if (goal != null) { // strolling or running to a spot
            walkTicks++;
            Vec3 to = Vec3.atBottomCenterOf(goal);
            if (position().subtract(to).horizontalDistanceSqr() < 1.2 || walkTicks > 300 || (walkTicks > 20 && getNavigation().isDone())) {
                goal = null;
                getNavigation().stop();
                if (a != PLAY) timer = standTime();
            } else if (walkTicks % 80 == 0 && getNavigation().isDone()) {
                getNavigation().moveTo(to.x, to.y, to.z, speed());
            }
            if (goal != null) return;
        }
        double off = position().subtract(Vec3.atBottomCenterOf(home)).horizontalDistance();
        if (off > 40) {
            teleportTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
            return;
        }
        switch (a) {
            case CHAT -> {
                Entity p = partner == null ? null : level.getEntity(partner);
                if (!(p instanceof CapitalCommoner other) || !other.isAlive() || distanceToSqr(p) > 36 || --timer <= 0) {
                    partner = null;
                    setAct(STAND);
                    timer = 40 + random.nextInt(100);
                    break;
                }
                if (tickCount % 10 == 0) {
                    double dx = p.getX() - getX(), dz = p.getZ() - getZ();
                    float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
                    setYRot(yaw);
                    yBodyRot = yHeadRot = yaw;
                }
            }
            case SPIN -> {
                getNavigation().stop();
                setYRot(getYRot() + 19.0F * spinDir);
                yBodyRot = yHeadRot = getYRot();
                if (--timer <= 0) {
                    setAct(STAND);
                    timer = 30 + random.nextInt(60);
                }
            }
            case SIT -> {
                getNavigation().stop();
                if (--timer <= 0) {
                    setAct(STAND);
                    timer = 30 + random.nextInt(60);
                }
            }
            case PLAY -> {
                if (--timer <= 0) {
                    setAct(STAND);
                    timer = 40;
                } else if (tickCount % 10 == 0 && getNavigation().isDone() && goal == null) {
                    startWalk(level, 5);
                }
            }
            default -> {
                if (--timer > 0) {
                    if (off > ROAM + 4 && getNavigation().isDone()) timer = 0; // back home soon
                    return;
                }
                decide(level, off);
            }
        }
    }

    private int standTime() {
        return child(variant()) ? 40 + random.nextInt(100) : 80 + random.nextInt(280);
    }

    /** The next thing to do after standing a while. */
    private void decide(ServerLevel level, double off) {
        int v = variant();
        float r = random.nextFloat();
        if (off > ROAM + 2) {
            if (startWalkTo(level, home)) return;
        }
        if (child(v)) {
            if (r < 0.35F) {
                setAct(PLAY);
                timer = 200 + random.nextInt(300);
            } else if (r < 0.5F) {
                setAct(SPIN);
                spinDir = random.nextBoolean() ? 1 : -1;
                timer = 30 + random.nextInt(40);
            } else if (r < 0.62F) {
                setAct(SIT);
                timer = 100 + random.nextInt(140);
            } else if (r < 0.8F) {
                if (!startWalk(level, 6)) timer = standTime();
            } else {
                timer = standTime();
            }
            return;
        }
        if (r < 0.14F && talk(level)) return;
        if (r < (elder(v) ? 0.3F : 0.38F)) {
            if (!startWalk(level, ROAM)) timer = standTime();
            return;
        }
        if (elder(v) && r < 0.42F) {
            setAct(SIT);
            timer = 160 + random.nextInt(240);
            return;
        }
        timer = standTime();
    }

    /** Begins a chat with a grown-up standing nearby. */
    private boolean talk(ServerLevel level) {
        List<CapitalCommoner> near = level.getEntitiesOfClass(CapitalCommoner.class, getBoundingBox().inflate(5.0, 1.0, 5.0),
                e -> e != this && e.isAlive() && !child(e.variant()) && e.act() == STAND && e.goal == null && e.partner == null);
        if (near.isEmpty()) return false;
        CapitalCommoner o = near.get(random.nextInt(near.size()));
        int t = 500 + random.nextInt(900);
        for (CapitalCommoner e : new CapitalCommoner[] {this, o}) {
            e.getNavigation().stop();
            e.setAct(CHAT);
            e.timer = t;
        }
        partner = o.getUUID();
        o.partner = getUUID();
        return true;
    }

    private boolean startWalk(ServerLevel level, int radius) {
        BlockPos h = home;
        for (int i = 0; i < 5; i++) {
            int x = h.getX() + random.nextInt(2 * radius + 1) - radius, z = h.getZ() + random.nextInt(2 * radius + 1) - radius;
            for (int dy : new int[] {0, 1, -1}) {
                BlockPos p = new BlockPos(x, h.getY() + dy, z);
                if (free(level, p) && startWalkTo(level, p)) return true;
            }
        }
        return false;
    }

    private boolean startWalkTo(ServerLevel level, BlockPos p) {
        Path path = getNavigation().createPath(p, 0);
        if (path == null || !path.canReach() || !getNavigation().moveTo(path, speed())) return false;
        goal = p;
        walkTicks = 0;
        return true;
    }

    /** An open-air street block to stand on: solid floor, two free blocks, no roof, awning or stall over it. */
    private static boolean free(ServerLevel level, BlockPos p) {
        BlockPos below = p.below();
        return !level.getBlockState(below).getCollisionShape(level, below).isEmpty() && level.getFluidState(p).isEmpty()
                && level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                && level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) <= p.getY();
    }

    // ---- spawning (shared by the city, the tests and the egg)

    /** One standing on the floor near {@code at} (up to 3 blocks up out of the ground, 3 down off the air), home set, not yet added; null if it cannot stand there. */
    static @Nullable CapitalCommoner make(ServerLevelAccessor level, int variant, BlockPos column, int floor, float yaw, long origin) {
        BlockPos at = column.atY(floor);
        for (int i = 0; i < 3 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); i++) at = at.above();
        while (at.getY() > floor - 3 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()) at = at.below();
        if (level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty() || !level.getBlockState(at).getCollisionShape(level, at).isEmpty()
                || !level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()) return null;
        CapitalCommoner c = TYPE.get().create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (c == null) return null;
        c.setVariant(variant);
        c.setUp(at, yaw);
        c.origin = origin == Long.MIN_VALUE ? ChunkPos.containing(column).pack() : origin;
        c.timer = 20 + level.getRandom().nextInt(200);
        c.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.STRUCTURE, null);
        return c;
    }

    /** Sets one down, facing yaw; null if it could not be made. */
    public static @Nullable CapitalCommoner spawn(ServerLevelAccessor level, int variant, BlockPos column, int floor, float yaw) {
        CapitalCommoner c = make(level, variant, column, floor, yaw, Long.MIN_VALUE);
        if (c != null) level.addFreshEntity(c);
        return c;
    }

    /** Two grown-ups who stand talking, facing each other. */
    static void chatting(CapitalCommoner a, CapitalCommoner b) {
        a.partner = b.getUUID();
        b.partner = a.getUUID();
        int t = 600 + a.random.nextInt(1200);
        a.timer = b.timer = t;
        a.setAct(CHAT);
        b.setAct(CHAT);
        float yaw = (float) (Mth.atan2(b.getZ() - a.getZ(), b.getX() - a.getX()) * Mth.RAD_TO_DEG) - 90.0F;
        a.setYRot(yaw);
        a.yBodyRot = a.yHeadRot = yaw;
        b.setYRot(yaw + 180.0F);
        b.yBodyRot = b.yHeadRot = yaw + 180.0F;
    }

    /** Children playing: they run about from the start. */
    static void playing(CapitalCommoner c) {
        c.setAct(PLAY);
        c.timer = 300 + c.random.nextInt(400);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("variant", variant());
        output.putInt("act", act());
        if (home != null) output.store("home", BlockPos.CODEC, home);
        output.putLong("origin", origin);
        if (partner != null) output.store("partner", UUIDUtil.CODEC, partner);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        int v = input.getIntOr("variant", -1);
        if (v >= 0) setVariant(v);
        int a = input.getIntOr("act", STAND);
        setAct(a == CHAT || a == PLAY ? a : STAND);
        home = input.read("home", BlockPos.CODEC).orElse(null);
        origin = input.getLongOr("origin", Long.MIN_VALUE);
        partner = input.read("partner", UUIDUtil.CODEC).orElse(null);
        timer = 20 + random.nextInt(100);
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
    protected void doPush(Entity entity) {}

    /** Placeholders for now: nothing harms them (only /kill takes one away), and no monster takes them for prey. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, damage);
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }
}
