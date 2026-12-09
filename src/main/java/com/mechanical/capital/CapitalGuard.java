package com.mechanical.capital;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.util.Mth;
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
 * The Capital's guards (docs/capital-plan.md): black knights in the Capital's blue and gold who keep its gates, two at
 * each, and their Captain before them: placeholders for now. They stand at their posts and turn to whoever comes near;
 * nothing harms them, no monster goes for them, they cannot be pushed, and one moved off his post walks back onto it. Right-click the Captain: the Capital is closed
 * for now. Model and skins: scripts/gen_capital_guard.py; set at the gates by {@link CapitalGate}.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public class CapitalGuard extends PathfinderMob implements com.mechanical.people.TribeDialog.Talker {
    /** One entity type and one spawn egg per {@link GuardKind}. */
    public static final java.util.Map<GuardKind, DeferredHolder<EntityType<?>, EntityType<CapitalGuard>>> TYPES = new java.util.EnumMap<>(GuardKind.class);
    public static final java.util.Map<GuardKind, DeferredItem<SpawnEggItem>> EGGS = new java.util.EnumMap<>(GuardKind.class);
    static {
        for (GuardKind k : GuardKind.values()) {
            DeferredHolder<EntityType<?>, EntityType<CapitalGuard>> type = ENTITY_TYPES.registerEntityType(k.entityId(), CapitalGuard::new, MobCategory.MISC,
                    b -> b.sized(k == GuardKind.GENERAL ? 0.9F : 0.7F, k == GuardKind.GENERAL ? 2.6F : 2.1F).eyeHeight(k == GuardKind.GENERAL ? 2.3F : 1.85F)
                            .clientTrackingRange(10).fireImmune());
            TYPES.put(k, type);
            EGGS.put(k, ITEMS.registerItem(k.entityId() + "_spawn_egg", SpawnEggItem::new, p -> p.spawnEgg(type.get())));
        }
    }
    public static final DeferredHolder<EntityType<?>, EntityType<CapitalGuard>> GUARD = TYPES.get(GuardKind.GUARD);
    public static final DeferredHolder<EntityType<?>, EntityType<CapitalGuard>> CAPTAIN = TYPES.get(GuardKind.CAPTAIN);

    /** 0 stands at a post, 1 patrols alone, 2 marches in a squad; slot is the place in the squad's column (0 leads). Synced for the animations. */
    public static final net.minecraft.network.syncher.EntityDataAccessor<Integer> MODE = net.minecraft.network.syncher.SynchedEntityData.defineId(CapitalGuard.class,
            net.minecraft.network.syncher.EntityDataSerializers.INT);
    public static final net.minecraft.network.syncher.EntityDataAccessor<Integer> SLOT = net.minecraft.network.syncher.SynchedEntityData.defineId(CapitalGuard.class,
            net.minecraft.network.syncher.EntityDataSerializers.INT);

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MODE, 0);
        builder.define(SLOT, 0);
    }

    public GuardKind kind() {
        for (var e : TYPES.entrySet()) if (e.getValue().get() == getType()) return e.getKey();
        return GuardKind.GUARD;
    }

    public int mode() {
        return entityData.get(MODE);
    }

    public int slot() {
        return entityData.get(SLOT);
    }

    /** How far one may be moved from his post before he walks back. */
    private static final double LEASH = 0.6;

    @Nullable BlockPos post;
    float postYaw;
    /** Patrol: the waypoints (2..4), the one he walks to, which way along them, and the ticks left standing at the last. */
    List<BlockPos> route = List.of();
    int wp, step = 1, pause, leaderLost;
    /** A squad follower's leader. */
    @Nullable UUID leader;
    /** Which way he is walking (the way a squad's column lies behind its leader); zero until he walks. */
    Vec3 heading = Vec3.ZERO;
    /** The chunk he was set in (what /capital rebuild takes away with it), or Long.MIN_VALUE. */
    long origin = Long.MIN_VALUE;
    private Vec3 lastPos = Vec3.ZERO;
    /** Keeps the castle's outer gate: nobody without a pass goes by (see {@link #keepGate}). */
    boolean gate;
    /** Entity tag of whoever may enter the castle: later given by the signed paper of a higher rank. */
    public static final String CASTLE_PASS = "capital_castle_pass";
    private final java.util.Map<UUID, Integer> asked = new java.util.HashMap<>(), greeted = new java.util.HashMap<>();

    public CapitalGuard(EntityType<? extends CapitalGuard> type, Level level) {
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

    public boolean captain() {
        return getType() == CAPTAIN.get();
    }

    /** Puts him on his post (the block he stands in), facing {@code yaw}. */
    public void setUp(BlockPos at, float yaw) {
        post = at.immutable();
        postYaw = yaw;
        snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        yBodyRot = yHeadRot = yaw;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 10.0F, 1.0F));
    }

    private void setMode(int mode, int slot) {
        entityData.set(MODE, mode);
        entityData.set(SLOT, slot);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (gate) keepGate(level);
        switch (mode()) {
            case 1 -> walk(level);
            case 2 -> {
                if (slot() == 0) {
                    walk(level);
                    break;
                }
                CapitalGuard lead = leader != null && level.getEntity(leader) instanceof CapitalGuard g && g.isAlive() ? g : null;
                if (lead != null) {
                    leaderLost = 0;
                    follow(lead);
                } else if (++leaderLost > 400) { // no leader: patrols the route alone, or stands where he is
                    leader = null;
                    if (route.size() >= 2) {
                        wp = nearest(position());
                        setMode(1, 0);
                    } else {
                        setMode(0, 0);
                    }
                }
            }
            default -> stand(level);
        }
    }

    /** The gate stops whoever walks at it: back out of the passage, and the guard asks their business (at most every 5 s). */
    private void keepGate(ServerLevel level) {
        Vec3 out = Vec3.directionFromRotation(0, postYaw), side = new Vec3(-out.z, 0, out.x), at = Vec3.atBottomCenterOf(post == null ? blockPosition() : post);
        asked.values().removeIf(t -> tickCount - t > 6000);
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(6, 4, 6))) {
            if (p.isCreative() || p.isSpectator()) continue;
            if (p.entityTags().contains(CASTLE_PASS)) {
                greet(level, p);
                continue;
            }
            Vec3 d = p.position().subtract(at);
            double along = d.dot(out);
            if (along < -0.6 || along > 1.4 || Math.abs(d.dot(side)) > 8) continue; // only the passage itself
            Vec3 back = at.add(out.scale(1.8)).add(side.scale(d.dot(side)));
            p.connection.teleport(back.x, p.getY(), back.z, p.getYRot(), p.getXRot());
            Integer last = asked.get(p.getUUID());
            if (last == null || tickCount - last > 100) {
                asked.put(p.getUUID(), tickCount);
                halt(p);
            }
        }
    }

    /** Whoever has a pass gets a word from the keeper nearest them, now and then (scripts/gen_voices.py). */
    private void greet(ServerLevel level, ServerPlayer p) {
        greeted.values().removeIf(t -> tickCount - t > 2400);
        if (greeted.containsKey(p.getUUID()) || distanceToSqr(p) > 36) return;
        for (CapitalGuard other : level.getEntitiesOfClass(CapitalGuard.class, getBoundingBox().inflate(12)))
            if (other != this && other.gate && other.distanceToSqr(p) < distanceToSqr(p)) return; // his mate is nearer
        greeted.put(p.getUUID(), tickCount);
        getLookControl().setLookAt(p);
        playSound(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "gate_guard.greet")), 1.5F, 1.0F);
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        return gate ? net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "gate_guard.idle")) : null;
    }

    @Override
    public void playAmbientSound() {
        if (gate) playSound(getAmbientSound(), 1.0F, 1.0F); // as recorded, not pitched
        else super.playAmbientSound();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 600;
    }

    private void halt(ServerPlayer p) {
        getLookControl().setLookAt(p);
        com.mechanical.people.TribeDialog.open(p, this, Component.translatable("entity.mechanical.capital_guard.gate.halt"), com.mechanical.people.TribeDialog.AUDIENCE);
        level().playSound(null, blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.NEUTRAL, 0.8F, 0.7F);
    }

    @Override
    public void answer(ServerPlayer player, int choice) {
        if (gate && choice == com.mechanical.people.TribeDialog.CHOOSE_AUDIENCE)
            com.mechanical.people.TribeDialog.open(player, this, Component.translatable("entity.mechanical.capital_guard.gate.paper"), 0);
    }

    private void stand(ServerLevel level) {
        if (post == null) { // summoned or spawned from an egg: stands where he is
            post = blockPosition();
            postYaw = getYRot();
        }
        Vec3 at = Vec3.atBottomCenterOf(post);
        double off = position().subtract(at).horizontalDistance();
        if (off > 8) teleportTo(at.x, at.y, at.z);
        else if (off > LEASH) {
            if (getNavigation().isDone()) getNavigation().moveTo(at.x, at.y, at.z, 1.0);
        } else if (getNavigation().isDone() && getTarget() == null && level.getNearestPlayer(this, 10) == null) {
            yBodyRot = yHeadRot = postYaw; // back to facing out when no one is near
            setYRot(postYaw);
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

    /** Alone or leading: walks the route to and fro, standing a few seconds at each waypoint. */
    private void walk(ServerLevel level) {
        if (route.size() < 2) {
            setMode(0, 0);
            return;
        }
        int near = nearest(position());
        if (Vec3.atBottomCenterOf(route.get(near)).subtract(position()).horizontalDistance() > 40) { // lost: back to the nearest waypoint
            jump(route.get(near));
            wp = near;
        }
        if (pause > 0) {
            pause--;
            getNavigation().stop();
            if (pause % 50 == 0) getLookControl().setLookAt(getX() + random.nextInt(9) - 4, getEyeY(), getZ() + random.nextInt(9) - 4);
            return;
        }
        BlockPos t = route.get(wp);
        Vec3 to = Vec3.atBottomCenterOf(t);
        double off = to.subtract(position()).horizontalDistance();
        if (off < 1.6) {
            pause = 60 + random.nextInt(100);
            wp += step;
            if (wp < 0 || wp >= route.size()) {
                step = -step;
                wp += 2 * step;
            }
            return;
        }
        heading = new Vec3(to.x - getX(), 0, to.z - getZ()).normalize();
        if (getNavigation().isDone() || tickCount % 40 == 0) getNavigation().moveTo(to.x, to.y, to.z, mode() == 2 ? 0.6 : 0.8);
        if (tickCount % 100 == 0) { // not getting anywhere: set down on the waypoint
            if (position().distanceToSqr(lastPos) < 0.25) jump(t);
            lastPos = position();
        }
    }

    /** Keeps his place in the column behind the leader, or in rank beside him while the leader stands. */
    private void follow(CapitalGuard lead) {
        Vec3 h = lead.heading.lengthSqr() > 1e-4 ? lead.heading : Vec3.directionFromRotation(0, lead.getYRot());
        int slot = slot();
        Vec3 target;
        if (lead.pause > 0) {
            Vec3 side = new Vec3(-h.z, 0, h.x);
            target = lead.position().add(side.scale((slot % 2 == 1 ? 1 : -1) * 1.5 * ((slot + 1) / 2)));
        } else {
            target = lead.position().subtract(h.scale(1.6 * slot));
        }
        double d = target.subtract(position()).horizontalDistance();
        if (d > 24) {
            teleportTo(target.x, lead.getY(), target.z);
            getNavigation().stop();
        } else if (d > 0.8) {
            if (tickCount % 10 == slot % 10 || getNavigation().isDone())
                getNavigation().moveTo(target.x, target.y, target.z, Math.min(1.6, 0.6 + 0.3 * (d - 0.8)));
        } else {
            getNavigation().stop();
            yBodyRot = yHeadRot = (float) Math.toDegrees(Math.atan2(-h.x, h.z));
        }
    }

    // ---- spawning (shared by the gates, the patrols, the tests and the commands) ----

    /** A guard standing on the floor near {@code column} (up to 8 blocks up out of the ground, 6 down off the air), post set, not yet added. */
    static @Nullable CapitalGuard make(ServerLevelAccessor level, GuardKind kind, BlockPos column, int floor, float yaw) {
        BlockPos at = column.atY(floor);
        for (int i = 0; i < 8 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); i++) at = at.above();
        while (at.getY() > floor - 6 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()) at = at.below();
        CapitalGuard guard = TYPES.get(kind).get().create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (guard == null) return null;
        guard.setUp(at, yaw);
        guard.origin = ChunkPos.containing(column).pack();
        guard.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.STRUCTURE, null);
        return guard;
    }

    /** Sets one at a post, facing yaw; null if it could not be made. */
    public static @Nullable CapitalGuard postUp(ServerLevelAccessor level, GuardKind kind, BlockPos column, int floor, float yaw) {
        CapitalGuard g = make(level, kind, column, floor, yaw);
        if (g != null) level.addFreshEntity(g);
        return g;
    }

    private static float yawTo(BlockPos from, BlockPos to) {
        return (float) Math.toDegrees(Math.atan2(from.getX() - to.getX(), to.getZ() - from.getZ()));
    }

    /** One patrolling alone along route (2..4 waypoints, y the floor), starting at the first. */
    public static @Nullable CapitalGuard spawnSolo(ServerLevelAccessor level, GuardKind kind, List<BlockPos> route) {
        CapitalGuard g = make(level, kind, route.get(0), route.get(0).getY(), yawTo(route.get(0), route.get(1)));
        if (g == null) return null;
        g.post = null;
        g.route = List.copyOf(route);
        g.wp = 1;
        g.setMode(1, 0);
        level.addFreshEntity(g);
        return g;
    }

    /** A squad marching route: the leader first (slot 0), then the followers in a column behind him. Those that could be made. */
    public static List<CapitalGuard> spawnSquad(ServerLevelAccessor level, GuardKind lead, List<GuardKind> followers, List<BlockPos> route) {
        List<CapitalGuard> out = new ArrayList<>();
        BlockPos p0 = route.get(0);
        float yaw = yawTo(p0, route.get(1));
        double dx = route.get(1).getX() - p0.getX(), dz = route.get(1).getZ() - p0.getZ(), len = Math.max(1, Math.hypot(dx, dz));
        for (int slot = 0; slot <= followers.size(); slot++) {
            BlockPos column = BlockPos.containing(p0.getX() + 0.5 - dx / len * 1.6 * slot, p0.getY(), p0.getZ() + 0.5 - dz / len * 1.6 * slot);
            CapitalGuard g = make(level, slot == 0 ? lead : followers.get(slot - 1), column, p0.getY(), yaw);
            if (g == null) continue;
            g.post = null;
            g.route = List.copyOf(route);
            g.wp = 1;
            g.origin = ChunkPos.containing(p0).pack();
            g.heading = new Vec3(dx / len, 0, dz / len);
            g.setMode(2, slot);
            if (slot > 0 && !out.isEmpty() && out.get(0).slot() == 0) g.leader = out.get(0).getUUID();
            level.addFreshEntity(g);
            out.add(g);
        }
        return out;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        GuardKind k = kind();
        if (gate && player instanceof ServerPlayer sp) {
            if (sp.entityTags().contains(CASTLE_PASS)) com.mechanical.people.TribeDialog.open(sp, this, Component.translatable("entity.mechanical.capital_guard.gate.pass"), 0);
            else halt(sp);
            return InteractionResult.SUCCESS;
        }
        if (k != GuardKind.CAPTAIN && k != GuardKind.SERGEANT && k != GuardKind.ROYAL_CHAMPION && k != GuardKind.GENERAL) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            if (mode() != 0 && slot() == 0) pause = Math.max(pause, 100); // halts to hear him out
            com.mechanical.people.TribeDialog.open(sp, this, Component.translatable("entity.mechanical." + k.entityId() + ".closed"), 0);
            level().playSound(null, blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.NEUTRAL, 0.8F, 0.7F);
            FirePit.award(sp, "wilderness/capital_gates");
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (post != null) output.store("post", BlockPos.CODEC, post);
        output.putFloat("post_yaw", postYaw);
        output.putInt("mode", mode());
        output.putInt("slot", slot());
        if (!route.isEmpty()) output.store("route", BlockPos.CODEC.listOf(), route);
        output.putInt("wp", wp);
        output.putInt("step", step);
        if (leader != null) output.store("leader", UUIDUtil.CODEC, leader);
        output.putLong("origin", origin);
        output.putBoolean("gate", gate);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        post = input.read("post", BlockPos.CODEC).orElse(null);
        postYaw = input.getFloatOr("post_yaw", 0);
        route = input.read("route", BlockPos.CODEC.listOf()).orElse(List.of());
        wp = Mth.clamp(input.getIntOr("wp", 0), 0, Math.max(0, route.size() - 1));
        step = input.getIntOr("step", 1) < 0 ? -1 : 1;
        leader = input.read("leader", UUIDUtil.CODEC).orElse(null);
        origin = input.getLongOr("origin", Long.MIN_VALUE);
        gate = input.getBooleanOr("gate", false);
        setMode(input.getIntOr("mode", 0), input.getIntOr("slot", 0));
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
