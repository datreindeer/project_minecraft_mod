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
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Melee Guild's people (docs/capital-plan.md, "Melee Guild"; type {@code capital_fighter}, a {@link MeleeKind} each): placeholders
 * like the guards: only /kill harms them, no monster takes them for prey, nobody can push them. {@link #variant()} packs kind (bits
 * 0-7), gender (bit 8), skin (bits 9-11), the {@link MeleeKind.Act} done at work (bits 12-15) and whether the guild's build set it at
 * real furniture, so its model's own standing props are left out (bit 16, {@link #placed()}); {@link #mode()} is 0 resting, 1 walking,
 * 2 at work. One with one stop stays at its post (works 30-90 s, rests 5-15 s), with two or more walks them in a loop. Sparring pairs and
 * the drill line work and rest by the world's clock, so partners never fall out of step. Model, skins and motion:
 * scripts/gen_capital_melee.py; set by {@link CapitalMeleeYard#people()}.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public class CapitalFighter extends PathfinderMob {
    public static final DeferredHolder<EntityType<?>, EntityType<CapitalFighter>> TYPE = ENTITY_TYPES.registerEntityType("capital_fighter", CapitalFighter::new,
            MobCategory.MISC, b -> b.sized(0.6F, 1.85F).eyeHeight(1.68F).clientTrackingRange(10).fireImmune());
    public static final DeferredItem<SpawnEggItem> EGG = ITEMS.registerItem("capital_fighter_spawn_egg", SpawnEggItem::new, p -> p.spawnEgg(TYPE.get()));

    public static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(CapitalFighter.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(CapitalFighter.class, EntityDataSerializers.INT);

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, -1);
        builder.define(MODE, 0);
    }

    public static int encode(MeleeKind kind, boolean female, int skin, MeleeKind.Act act) {
        return kind.ordinal() | (female ? 1 << 8 : 0) | (Math.floorMod(skin, MeleeKind.SKINS) << 9) | (act.ordinal() << 12);
    }

    public int variant() {
        return Math.max(0, entityData.get(VARIANT));
    }

    public MeleeKind kind() {
        return MeleeKind.of(variant() & 0xFF);
    }

    public boolean female() {
        return (variant() >> 8 & 1) != 0;
    }

    public int skin() {
        return variant() >> 9 & 7;
    }

    public MeleeKind.Act act() {
        MeleeKind.Act[] all = MeleeKind.Act.values();
        return all[Math.floorMod(variant() >> 12 & 15, all.length)];
    }

    private static final int PLACED = 1 << 16;

    /** Whether the build set it before a real straw man, grindstone, desk or weights: the model then shows none of its own. */
    public boolean placed() {
        return (variant() & PLACED) != 0;
    }


    /** Whether this one keeps time with others (a sparring partner, the drill line). */
    public boolean inStep() {
        MeleeKind.Act a = act();
        return a == MeleeKind.Act.SPAR_A || a == MeleeKind.Act.SPAR_B || a == MeleeKind.Act.DRILL;
    }

    public int mode() {
        return entityData.get(MODE);
    }

    /** How far one may be moved from a stop before it walks back. */
    private static final double LEASH = 0.7;

    @Nullable BlockPos post;
    float postYaw;
    /** The stops (one: stays at the post) with the way to face at each, the one it goes to, and what it does: 0 rest, 1 walk, 2 work. */
    List<BlockPos> route = List.of();
    List<Integer> yaws = List.of();
    int wp, phase = 2, timer, hold, stuck;
    /** Stops seen to be sound (solid floor, two free blocks above, no fluid) and stops given up on; a stop is looked at once, when its chunk is loaded. */
    private final BitSet settled = new BitSet(), skipped = new BitSet();
    /** The chunk it was set in (what /capital rebuild takes away with it), or Long.MIN_VALUE. */
    long origin = Long.MIN_VALUE;
    private Vec3 lastPos = Vec3.ZERO;
    /** A town guild's trial bout (village.GuildYard): the one it spars with until either is down to half its health, or null. */
    public @Nullable Player sparring;
    /** What each of its blows deals in a bout; one every {@link #BLOW_TICKS}. */
    public float sparHit = 1.5F;
    private static final int BLOW_TICKS = 30;
    private int blow;

    public CapitalFighter(EntityType<? extends CapitalFighter> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static void init() {}

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        AttributeSupplier a = PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 100.0).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 16.0).build();
        event.put(TYPE.get(), a);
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

    /** A random kind, gender and skin from an egg or a command (the spawns set theirs first). */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        if (entityData.get(VARIANT) < 0) {
            MeleeKind[] all = MeleeKind.values();
            entityData.set(VARIANT, encode(all[random.nextInt(all.length)], random.nextBoolean(), random.nextInt(MeleeKind.SKINS), MeleeKind.Act.OWN));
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
        if (post == null) { // from an egg or a command: stays where it is
            post = blockPosition();
            postYaw = getYRot();
        }
        if (sparring != null) {
            spar(level, sparring);
            return;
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

    /** The bout: closes in, faces the other, and strikes when in reach (a shield takes it as any blow). */
    private void spar(ServerLevel level, Player foe) {
        if (!foe.isAlive() || foe.level() != level) {
            sparring = null;
            return;
        }
        getLookControl().setLookAt(foe, 30.0F, 30.0F);
        if (entityData.get(MODE) != 2) entityData.set(MODE, 2);
        if (distanceToSqr(foe) > 2.4 * 2.4) {
            if (tickCount % 10 == 0) getNavigation().moveTo(foe, 0.95);
            return;
        }
        getNavigation().stop();
        if (++blow < BLOW_TICKS) return;
        blow = random.nextInt(8); // not a clock
        if (hasLineOfSight(foe)) foe.hurtServer(level, damageSources().mobAttack(this), sparHit);
    }

    /** Works at the post, rests, works again. */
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
        if (inStep()) { // bouts of 65 s with 15 s of breath, the drill half a turn off the sparring
            setPhase((level().getGameTime() + (act() == MeleeKind.Act.DRILL ? 800 : 0)) % 1600 < 1300 ? 2 : 0, 0);
        } else {
            if (phase == 1) setPhase(2, workTicks());
            if (--timer <= 0) setPhase(phase == 2 ? 0 : 2, phase == 2 ? breakTicks() : workTicks());
        }
        if (phase == 2 || level().getNearestPlayer(this, 8) == null) face(postYaw);
    }

    /** Makes wp a stop it may go to (a stop is checked against the real blocks once, when its chunk is loaded; one that fails is skipped for good). */
    private boolean pickStop() {
        for (int tries = 0; tries < route.size(); tries++) {
            if (!skipped.get(wp)) {
                if (settled.get(wp)) return true;
                BlockPos p = route.get(wp);
                if (level().hasChunkAt(p)) {
                    if (CapitalMage.sound(level(), p)) {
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

    /** For the tests: sets what it does (0 rest, 1 walk, 2 work) and for how long. */
    void skip(int p, int ticks) {
        setPhase(p, ticks);
    }

    boolean skipped(int stop) {
        return skipped.get(stop);
    }

    /** Walks the stops in a loop: works and rests at each. */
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

    // ---- spawning (shared by the Capital's spawns, the tests and commands)

    /**
     * Sets a fighter on the first stop (up to 8 blocks up out of the ground, 6 down off the air), facing the first yaw; one stop is a post, more a
     * route walked in a loop. Null if it could not be made.
     */
    public static @Nullable CapitalFighter spawn(ServerLevelAccessor level, MeleeKind kind, boolean female, int skin, MeleeKind.Act act, List<BlockPos> stops,
            List<Integer> yaws) {
        return spawn(level, kind, female, skin, act, stops, yaws, false);
    }

    /** The same; {@code placed} for one the guild's build sets at real furniture (see {@link #placed()}). */
    public static @Nullable CapitalFighter spawn(ServerLevelAccessor level, MeleeKind kind, boolean female, int skin, MeleeKind.Act act, List<BlockPos> stops,
            List<Integer> yaws, boolean placed) {
        BlockPos column = stops.get(0), at = column;
        for (int i = 0; i < 8 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); i++) at = at.above();
        while (at.getY() > column.getY() - 6 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()) at = at.below();
        CapitalFighter w = TYPE.get().create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (w == null) return null;
        // all of it before it is added: a chunk still being made keeps the entity as it was written at that moment
        w.entityData.set(VARIANT, encode(kind, female, skin, act) | (placed ? PLACED : 0));
        w.post = at.immutable();
        w.postYaw = yaws.isEmpty() ? 0 : yaws.get(0);
        w.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, w.postYaw, 0);
        w.yBodyRot = w.yHeadRot = w.postYaw;
        w.route = stops.size() >= 2 ? List.copyOf(stops) : List.of();
        w.yaws = List.copyOf(yaws);
        w.wp = 0;
        w.origin = ChunkPos.containing(column).pack();
        w.setPhase(2, 100 + w.random.nextInt(1200)); // not all in step
        w.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.STRUCTURE, null);
        level.addFreshEntity(w);
        return w;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            hold = 100; // halts to hear them out
            getNavigation().stop();
            Component line = Component.translatable(kind().line(random.nextBoolean()));
            com.mechanical.people.TribeDialog.open(sp, this, line, 0);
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

    /** Placeholders for now: nothing harms them (only /kill takes one away, and in a bout the one sparring), and no monster takes them for prey. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || sparring != null && source.getEntity() == sparring) && super.hurtServer(level, source, damage);
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return sparring != null;
    }
}
