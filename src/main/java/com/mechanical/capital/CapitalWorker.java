package com.mechanical.capital;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Capital's workers (docs/capital-plan.md, "Workers"): people with a trade doing visible work at their workspot, placeholders
 * like the guards (only /kill harms them, no monster takes them for prey, nobody can push them). {@link #variant()} packs job (bits
 * 0-7), gender (bit 8) and skin (bits 9+); {@link #mode()} is 0 on a break, 1 walking (carrying their tools), 2 at work.
 * A worker with one stop stays at its post: work 30-90 s, a break of 5-15 s, work again. With two or more stops it walks them in a
 * loop, working (and breaking) at each. Model, skins and key frames: scripts/gen_capital_workers.py; set by {@link CapitalWorkerSpawns}.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public class CapitalWorker extends PathfinderMob {
    public static final DeferredHolder<EntityType<?>, EntityType<CapitalWorker>> TYPE = ENTITY_TYPES.registerEntityType("capital_worker", CapitalWorker::new,
            MobCategory.MISC, b -> b.sized(0.6F, 1.85F).eyeHeight(1.68F).clientTrackingRange(10).fireImmune());
    public static final DeferredItem<SpawnEggItem> EGG = ITEMS.registerItem("capital_worker_spawn_egg", SpawnEggItem::new, p -> p.spawnEgg(TYPE.get()));

    public static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(CapitalWorker.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(CapitalWorker.class, EntityDataSerializers.INT);

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, -1);
        builder.define(MODE, 0);
    }

    public static int encode(WorkerJob job, boolean female, int skin) {
        return job.ordinal() | (female ? 1 << 8 : 0) | (Math.floorMod(skin, WorkerJob.SKINS) << 9);
    }

    public int variant() {
        return Math.max(0, entityData.get(VARIANT));
    }

    public WorkerJob job() {
        return WorkerJob.of(variant() & 0xFF);
    }

    public boolean female() {
        return (variant() >> 8 & 1) != 0;
    }

    public int skin() {
        return variant() >> 9 & 127;
    }

    private static final int PLACED = 1 << 16;

    /** Whether a build set it at real furniture (a desk, a case, a frame): the model then shows no worksite of its own. */
    public boolean placed() {
        return (variant() & PLACED) != 0;
    }

    /** A variant for one a build sets at real furniture. The flag must be in before the entity is added: a chunk still being made keeps only what it is then. */
    public static int placed(int variant, boolean placed) {
        return placed ? variant | PLACED : variant;
    }

    public int mode() {
        return entityData.get(MODE);
    }

    /** How far one may be moved from a stop before it walks back. */
    private static final double LEASH = 0.7;

    @Nullable BlockPos post;
    float postYaw;
    /** The stops (one: stays at the post) with the way to face at each, the one it goes to, and what it does: 0 break, 1 walk, 2 work. */
    List<BlockPos> route = List.of();
    List<Integer> yaws = List.of();
    int wp, phase = 2, timer, stuck;
    /** Ticks it stands still to hear out whoever spoke to it. */
    protected int hold;
    /** Stops seen to be sound (solid floor, two free blocks above, no fluid) and stops given up on; a stop is looked at once, when its chunk is loaded. */
    private final BitSet settled = new BitSet(), skipped = new BitSet();
    /** The chunk it was set in (what /capital rebuild takes away with it), or Long.MIN_VALUE. */
    long origin = Long.MIN_VALUE;
    private Vec3 lastPos = Vec3.ZERO;

    public CapitalWorker(EntityType<? extends CapitalWorker> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static void init() {}

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        AttributeSupplier a = PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 100.0).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 16.0).build();
        event.put(TYPE.get(), a);
        event.put(CapitalTownsperson.TOWN.get(), a); // here: a subclass may not subscribe to events itself
        event.put(CapitalCitizen.CITIZEN.get(), a);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8.0F, 1.0F) {
            @Override
            public boolean canUse() {
                return phase != 2 && super.canUse(); // at work they look at their work
            }
        });
    }

    /** A random job, gender and skin when it comes from an egg or a command (the spawns set theirs first). */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        if (entityData.get(VARIANT) < 0) {
            WorkerJob[] all = WorkerJob.values();
            entityData.set(VARIANT, encode(all[random.nextInt(all.length)], random.nextBoolean(), random.nextInt(WorkerJob.SKINS)));
        }
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    private void setPhase(int p, int ticks) {
        phase = p;
        timer = ticks;
        if (p != mode()) entityData.set(MODE, p);
    }

    private int workTicks() {
        return 600 + random.nextInt(1200); // 30-90 s
    }

    private int breakTicks() {
        return 100 + random.nextInt(200); // 5-15 s
    }

    private float yawAt(int i) {
        return i < yaws.size() ? yaws.get(i) : postYaw;
    }

    private void face(float yaw) {
        yBodyRot = yHeadRot = yaw;
        setYRot(yaw);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        act(level);
    }

    /** What it does each tick: keeps its post or walks its stops. The town lands' residents live by a day of their own instead. */
    protected void act(ServerLevel level) {
        if (post == null) { // from an egg or a command: stays where it is
            post = blockPosition();
            postYaw = getYRot();
        }
        if (hold > 0) { // someone spoke to it
            hold--;
            getNavigation().stop();
            return;
        }
        if (route.size() >= 2) routeStep();
        else postStep();
        if (entityData.get(MODE) != phase) entityData.set(MODE, phase);
    }

    /** Works at the post, breaks, works again. */
    private void postStep() {
        Vec3 at = Vec3.atBottomCenterOf(post);
        double off = position().subtract(at).horizontalDistance();
        if (off > 8) {
            teleportTo(at.x, at.y, at.z);
            getNavigation().stop();
        } else if (off > LEASH) {
            if (getNavigation().isDone()) getNavigation().moveTo(at.x, at.y, at.z, 0.8);
            phase = 1;
            return;
        }
        if (phase == 1) setPhase(2, workTicks());
        if (--timer <= 0) setPhase(phase == 2 ? 0 : 2, phase == 2 ? breakTicks() : workTicks());
        if (phase == 2 || level().getNearestPlayer(this, 8) == null) face(postYaw);
    }

    /** Solid floor, two free blocks above, no fluid in any of the three. */
    public static boolean sound(Level level, BlockPos p) {
        BlockPos below = p.below();
        return !level.getBlockState(below).getCollisionShape(level, below).isEmpty()
                && level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                && level.getFluidState(below).isEmpty() && level.getFluidState(p).isEmpty() && level.getFluidState(p.above()).isEmpty();
    }

    /**
     * Makes wp a stop it may go to: a stop is checked against the real blocks the first time (when its chunk is loaded), a stop that fails is
     * skipped for good, one in an unloaded chunk is passed over for now. False if there is none (it then stays at its post).
     */
    private boolean pickStop() {
        for (int tries = 0; tries < route.size(); tries++) {
            if (!skipped.get(wp)) {
                if (settled.get(wp)) return true;
                BlockPos p = route.get(wp);
                if (level().hasChunkAt(p)) {
                    if (sound(level(), p)) {
                        settled.set(wp);
                        return true;
                    }
                    skipped.set(wp);
                }
            }
            wp = (wp + 1) % route.size();
        }
        return false;
    }

    /** For the tests: sets what it does (0 break, 1 walk, 2 work) and for how long. */
    void skip(int p, int ticks) {
        setPhase(p, ticks);
    }

    boolean skipped(int stop) {
        return skipped.get(stop);
    }

    /** Walks the stops in a loop: works and breaks at each. */
    private void routeStep() {
        if (!pickStop()) {
            postStep();
            return;
        }
        BlockPos t = route.get(wp);
        Vec3 to = Vec3.atBottomCenterOf(t);
        double off = to.subtract(position()).horizontalDistance();
        switch (phase) {
            case 1 -> {
                if (off < 1.4) {
                    getNavigation().stop();
                    setPhase(2, workTicks());
                    return;
                }
                if (getNavigation().isDone() || tickCount % 40 == 0) getNavigation().moveTo(to.x, to.y, to.z, 0.7);
                if (tickCount % 100 == 0) { // not getting anywhere: set down on the stop (only ever a stop that was checked)
                    if (position().distanceToSqr(lastPos) < 0.25 || off > 60) teleportTo(to.x, to.y, to.z);
                    lastPos = position();
                }
            }
            case 2 -> {
                if (off > LEASH + 1) {
                    setPhase(1, 0);
                    return;
                }
                face(yawAt(wp));
                if (--timer <= 0) setPhase(0, breakTicks());
            }
            default -> {
                if (--timer <= 0) {
                    wp = (wp + 1) % route.size();
                    setPhase(1, 0);
                }
            }
        }
    }

    // ---- spawning (shared by the Capital's spawns, the tests and commands) ----

    /**
     * Sets a worker on the first stop (up to 8 blocks up out of the ground, 6 down off the air), facing the first yaw; one stop is a
     * post, more a route walked in a loop. Null if it could not be made.
     */
    public static @Nullable CapitalWorker spawn(ServerLevelAccessor level, WorkerJob job, boolean female, int skin, List<BlockPos> stops, List<Integer> yaws) {
        return spawn(level, job, female, skin, stops, yaws, false);
    }

    /** The same; {@code placed} for one a build sets at real furniture (see {@link #placed()}). */
    static @Nullable CapitalWorker spawn(ServerLevelAccessor level, WorkerJob job, boolean female, int skin, List<BlockPos> stops, List<Integer> yaws, boolean placed) {
        return place(level, TYPE.get().create(level.getLevel(), EntitySpawnReason.STRUCTURE), placed(encode(job, female, skin), placed), stops, yaws);
    }

    /** {@link #spawn} for any kind of worker (the Capital's townspeople too). */
    static <T extends CapitalWorker> @Nullable T place(ServerLevelAccessor level, @Nullable T w, int variant, List<BlockPos> stops, List<Integer> yaws) {
        BlockPos column = stops.get(0), at = column;
        for (int i = 0; i < 8 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); i++) at = at.above();
        while (at.getY() > column.getY() - 6 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()) at = at.below();
        if (w == null) return null;
        ((CapitalWorker) w).entityData.set(VARIANT, variant);
        w.post = at.immutable();
        w.postYaw = yaws.isEmpty() ? 0 : yaws.get(0);
        w.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, w.postYaw, 0);
        w.yBodyRot = w.yHeadRot = w.postYaw;
        w.route = stops.size() >= 2 ? List.copyOf(stops) : List.of();
        w.yaws = List.copyOf(yaws);
        w.wp = 0;
        w.origin = ChunkPos.containing(column).pack();
        ((CapitalWorker) w).setPhase(2, 100 + w.getRandom().nextInt(1200)); // not all in step
        w.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.STRUCTURE, null);
        level.addFreshEntity(w);
        return w;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            hold = 100; // halts to hear them out
            getNavigation().stop();
            com.mechanical.people.TribeDialog.open(sp, this, Component.translatable(job().line(random.nextBoolean())), 0);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("variant", entityData.get(VARIANT));
        if (post != null) output.store("post", BlockPos.CODEC, post);
        output.putFloat("post_yaw", postYaw);
        if (!route.isEmpty()) {
            output.store("route", BlockPos.CODEC.listOf(), route);
            output.store("yaws", Codec.INT.listOf(), yaws);
        }
        output.putInt("wp", wp);
        output.putInt("phase", phase);
        output.putLong("origin", origin);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(VARIANT, input.getIntOr("variant", -1));
        post = input.read("post", BlockPos.CODEC).orElse(null);
        postYaw = input.getFloatOr("post_yaw", 0);
        route = input.read("route", BlockPos.CODEC.listOf()).orElse(List.of());
        yaws = new ArrayList<>(input.read("yaws", Codec.INT.listOf()).orElse(List.of()));
        wp = Math.max(0, Math.min(input.getIntOr("wp", 0), Math.max(0, route.size() - 1)));
        origin = input.getLongOr("origin", Long.MIN_VALUE);
        setPhase(input.getIntOr("phase", 2) == 1 ? 1 : 2, 60);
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
        return (mortal() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) && super.hurtServer(level, source, damage);
    }

    /** Whether it can be hurt and killed like anyone (the town lands' residents); the Capital's are placeholders. */
    protected boolean mortal() {
        return false;
    }

    /** The Capital's placeholders are no one's prey; a town land's residents are anyone's (monsters target them). */
    @Override
    public boolean canBeSeenAsEnemy() {
        return mortal() && super.canBeSeenAsEnemy();
    }

    @Override
    public boolean isAttackable() {
        return mortal();
    }
}
