package com.mechanical.capital;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import java.util.EnumMap;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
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
 * The Capital's royal family and the castle's servants (docs/capital-plan.md, "Court and servants"): placeholders like the
 * guards, nothing harms them. Each has a post (its seat) and maybe a short route of waypoints it loops, pausing at each; the
 * Princess wanders within 8 blocks of her post instead. {@link #mode()}: 0 standing, 1 walking, 2 at work (a servant busy at a
 * workspot), set every tick from what it does. Set by {@link CapitalCourtSpawns}.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public class CapitalCourt extends PathfinderMob {
    public static final EnumMap<CourtKind, DeferredHolder<EntityType<?>, EntityType<CapitalCourt>>> TYPES = new EnumMap<>(CourtKind.class);
    public static final EnumMap<CourtKind, DeferredItem<SpawnEggItem>> EGGS = new EnumMap<>(CourtKind.class);
    static {
        for (CourtKind k : CourtKind.values()) {
            DeferredHolder<EntityType<?>, EntityType<CapitalCourt>> type = ENTITY_TYPES.registerEntityType(k.entityId(), CapitalCourt::new, MobCategory.MISC,
                    b -> b.sized(k.child ? 0.5F : 0.7F, k == CourtKind.PRINCESS ? 1.4F : k.child ? 1.5F : k == CourtKind.KING ? 2.05F : 2.0F).eyeHeight(k == CourtKind.PRINCESS ? 1.2F : k.child ? 1.3F : k == CourtKind.KING ? 1.8F : 1.75F)
                            .clientTrackingRange(10).fireImmune());
            TYPES.put(k, type);
            EGGS.put(k, ITEMS.registerItem(k.entityId() + "_spawn_egg", SpawnEggItem::new, p -> p.spawnEgg(type.get())));
        }
    }

    /** 0 stands, 1 walks, 2 at work. Synced for the animations. */
    public static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(CapitalCourt.class, EntityDataSerializers.INT);

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MODE, 0);
    }

    private static final double LEASH = 0.6;

    private @Nullable CourtKind kind;
    @Nullable BlockPos post;
    float postYaw;
    /** The waypoints (empty or one: stays at the post), the one it walks to, and the ticks left standing at the last. */
    List<BlockPos> route = List.of();
    int wp, pause, stuck;
    /** A servant is busy at the workspot it stands at (until {@code pause} runs out). */
    boolean working;
    /** The Princess's current wander goal. */
    private @Nullable BlockPos goal;
    /** The chunk it was set in (what /capital rebuild takes away with it), or Long.MIN_VALUE. */
    long origin = Long.MIN_VALUE;
    private Vec3 lastPos = Vec3.ZERO;

    public CapitalCourt(EntityType<? extends CapitalCourt> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static void init() {}

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        AttributeSupplier attributes = PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 100.0).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 16.0).build();
        for (var type : TYPES.values()) event.put(type.get(), attributes);
    }

    public CourtKind kind() {
        if (kind == null) {
            kind = CourtKind.KING;
            for (var e : TYPES.entrySet()) if (e.getValue().get() == getType()) kind = e.getKey();
        }
        return kind;
    }

    public int mode() {
        return entityData.get(MODE);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 10.0F, 1.0F));
    }

    private double speed() {
        return switch (kind()) {
            case PAGE -> 1.2;
            case PRINCESS -> 0.9;
            default -> 0.7;
        };
    }

    /** How long it stands at waypoint i. */
    private int stopTicks(int i) {
        return switch (kind()) {
            case KING, QUEEN, PRINCE -> i == 0 ? 1200 + random.nextInt(2400) : 400 + random.nextInt(800); // mostly on the seat, 20-60 s elsewhere
            case STEWARD -> 100 + random.nextInt(140);
            case MAID -> 160 + random.nextInt(240);
            case PAGE -> 20 + random.nextInt(40);
            default -> 100 + random.nextInt(200);
        };
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (post == null) { // from an egg or a command: stays where it is
            post = blockPosition();
            postYaw = getYRot();
        }
        if (kind() == CourtKind.PRINCESS) wander();
        else if (route.size() >= 2) walk();
        else stand(level);
        int mode = working && pause > 0 ? 2 : !getNavigation().isDone() ? 1 : 0;
        if (mode != mode()) entityData.set(MODE, mode);
    }

    private void stand(ServerLevel level) {
        Vec3 at = Vec3.atBottomCenterOf(post);
        double off = position().subtract(at).horizontalDistance();
        if (off > 8) teleportTo(at.x, at.y, at.z);
        else if (off > LEASH) {
            if (getNavigation().isDone()) getNavigation().moveTo(at.x, at.y, at.z, 0.8);
        } else if (pause > 0) {
            pause--; // someone spoke to it
        } else if (getNavigation().isDone() && getTarget() == null && level.getNearestPlayer(this, 10) == null) {
            yBodyRot = yHeadRot = postYaw;
            setYRot(postYaw);
        }
    }

    /** The Princess: a short wander within 8 blocks of her post, then a pause. */
    private void wander() {
        Vec3 at = Vec3.atBottomCenterOf(post);
        if (position().subtract(at).horizontalDistance() > 14) {
            teleportTo(at.x, at.y, at.z);
            getNavigation().stop();
            goal = null;
        }
        if (pause > 0) {
            pause--;
            getNavigation().stop();
            return;
        }
        if (goal == null) {
            goal = post.offset(random.nextInt(17) - 8, 0, random.nextInt(17) - 8);
            stuck = 0;
            getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, speed());
        } else if (getNavigation().isDone() || ++stuck > 200) {
            goal = null;
            pause = 40 + random.nextInt(160);
        }
    }

    private int nearest(Vec3 from) {
        int best = 0;
        double d = Double.MAX_VALUE;
        for (int i = 0; i < route.size(); i++) {
            double e = Vec3.atBottomCenterOf(route.get(i)).subtract(from).horizontalDistanceSqr();
            if (e < d) {
                d = e;
                best = i;
            }
        }
        return best;
    }

    private void jump(BlockPos to) {
        teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        getNavigation().stop();
        lastPos = position();
    }

    /** Loops the route, standing at each waypoint (at work there, for a servant). */
    private void walk() {
        int near = nearest(position());
        if (Vec3.atBottomCenterOf(route.get(near)).subtract(position()).horizontalDistance() > 40) { // lost
            jump(route.get(near));
            wp = near;
        }
        if (pause > 0) {
            pause--;
            getNavigation().stop();
            if (pause % 50 == 0) getLookControl().setLookAt(getX() + random.nextInt(9) - 4, getEyeY(), getZ() + random.nextInt(9) - 4);
            return;
        }
        working = false;
        BlockPos t = route.get(wp);
        Vec3 to = Vec3.atBottomCenterOf(t);
        if (to.subtract(position()).horizontalDistance() < 1.6) {
            pause = stopTicks(wp);
            working = kind() == CourtKind.STEWARD || kind() == CourtKind.MAID;
            getNavigation().stop();
            wp = (wp + 1) % route.size();
            return;
        }
        if (getNavigation().isDone() || tickCount % 40 == 0) getNavigation().moveTo(to.x, to.y, to.z, speed());
        if (tickCount % 100 == 0) { // not getting anywhere: set down on the waypoint
            if (position().distanceToSqr(lastPos) < 0.25) jump(t);
            lastPos = position();
        }
    }

    // ---- spawning (shared by the castle's spawns and the tests) ----

    /**
     * Sets one on its first waypoint (up to 8 blocks up out of the ground, 6 down off the air), facing yaw; one waypoint is a
     * post, more a route it loops. Null if it could not be made.
     */
    public static @Nullable CapitalCourt spawn(ServerLevelAccessor level, CourtKind kind, List<BlockPos> route, float yaw) {
        BlockPos column = route.get(0), at = column;
        for (int i = 0; i < 8 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); i++) at = at.above();
        while (at.getY() > column.getY() - 6 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()) at = at.below();
        CapitalCourt c = TYPES.get(kind).get().create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (c == null) return null;
        c.post = at.immutable();
        c.postYaw = yaw;
        c.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        c.yBodyRot = c.yHeadRot = yaw;
        c.route = route.size() >= 2 ? List.copyOf(route) : List.of();
        c.origin = ChunkPos.containing(column).pack();
        c.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.STRUCTURE, null);
        level.addFreshEntity(c);
        return c;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            pause = Math.max(pause, 100); // halts to hear them out
            getNavigation().stop();
            com.mechanical.people.TribeDialog.open(sp, this, Component.translatable("entity.mechanical." + kind().entityId() + ".closed"), 0);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (post != null) output.store("post", BlockPos.CODEC, post);
        output.putFloat("post_yaw", postYaw);
        if (!route.isEmpty()) output.store("route", BlockPos.CODEC.listOf(), route);
        output.putInt("wp", wp);
        output.putLong("origin", origin);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        post = input.read("post", BlockPos.CODEC).orElse(null);
        postYaw = input.getFloatOr("post_yaw", 0);
        route = input.read("route", BlockPos.CODEC.listOf()).orElse(List.of());
        wp = Mth.clamp(input.getIntOr("wp", 0), 0, Math.max(0, route.size() - 1));
        origin = input.getLongOr("origin", Long.MIN_VALUE);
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

    /** Placeholders for now: nothing harms them (only /kill), and no monster takes them for prey. */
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
