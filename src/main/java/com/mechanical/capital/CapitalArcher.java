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
 * The Archery Guild's people (docs/capital-plan.md, "Archery Guild"; type {@code capital_archer}, an {@link ArcherKind} each): placeholders
 * like the guards: only /kill harms them, no monster takes them for prey, nobody can push them. {@link #variant()} packs kind (bits 0-7),
 * gender (bit 8) and skin (bits 9+); {@link #mode()} is 0 resting, 1 walking, 2 shooting or working. One with one stop stays at its post:
 * works 30-90 s, rests 5-15 s, works again; with two or more stops it walks them in a loop. The target keeper pulls arrows at his first
 * stop (the target) and only rests at the others (the line). {@link ArcherKind#TARGET} is the straw butt: it only stands where it was set.
 * Model and skins: scripts/gen_capital_archers.py; set by {@link CapitalArcherSpawns}. No real projectiles.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public class CapitalArcher extends PathfinderMob implements com.mechanical.people.TribeDialog.Talker, net.minecraft.world.item.trading.Merchant {
    /** The Archery level the Guildmaster asks of a new member. */
    public static final int GUILD_LEVEL = 50;
    public static final java.util.function.Supplier<net.neoforged.neoforge.attachment.AttachmentType<Boolean>> ARCHERY_GUILD = com.mechanical.Mechanical.ATTACHMENTS.register(
            "archery_guild", () -> net.neoforged.neoforge.attachment.AttachmentType.<Boolean>builder(() -> false)
                    .serialize(com.mojang.serialization.Codec.BOOL.fieldOf("member")).copyOnDeath().build());
    private Player shopper;

    public static final DeferredHolder<EntityType<?>, EntityType<CapitalArcher>> TYPE = ENTITY_TYPES.registerEntityType("capital_archer", CapitalArcher::new,
            MobCategory.MISC, b -> b.sized(0.6F, 1.85F).eyeHeight(1.68F).clientTrackingRange(10).fireImmune());
    public static final DeferredItem<SpawnEggItem> EGG = ITEMS.registerItem("capital_archer_spawn_egg", SpawnEggItem::new, p -> p.spawnEgg(TYPE.get()));

    public static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(CapitalArcher.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(CapitalArcher.class, EntityDataSerializers.INT);

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, -1);
        builder.define(MODE, 0);
    }

    public static int encode(ArcherKind kind, boolean female, int skin) {
        return kind.ordinal() | (female ? 1 << 8 : 0) | (Math.floorMod(skin, ArcherKind.SKINS) << 9);
    }

    public int variant() {
        return Math.max(0, entityData.get(VARIANT));
    }

    public ArcherKind kind() {
        return ArcherKind.of(variant() & 0xFF);
    }

    public boolean female() {
        return (variant() >> 8 & 1) != 0;
    }

    public int skin() {
        return variant() >> 9;
    }

    public int mode() {
        return entityData.get(MODE);
    }

    /** The hitbox of a variant: recruits are young and small, the target is a wide low prop. */
    public static EntityDimensions dimensions(int v) {
        ArcherKind k = ArcherKind.of(Math.max(0, v) & 0xFF);
        if (k == ArcherKind.TARGET) return EntityDimensions.scalable(1.0F, 1.6F);
        return k == ArcherKind.RECRUIT ? EntityDimensions.scalable(0.55F, 1.6F).withEyeHeight(1.45F) : EntityDimensions.scalable(0.6F, 1.85F).withEyeHeight(1.68F);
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

    public CapitalArcher(EntityType<? extends CapitalArcher> type, Level level) {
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
                return phase != 2 && kind() != ArcherKind.TARGET && super.canUse(); // at work they look at their work
            }
        });
    }

    /** A random kind, gender and skin from an egg or a command (the spawns set theirs first). */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        if (entityData.get(VARIANT) < 0) {
            ArcherKind[] all = ArcherKind.values();
            entityData.set(VARIANT, encode(all[random.nextInt(ArcherKind.TARGET.ordinal())] /* never a target by chance */, random.nextBoolean(), random.nextInt(ArcherKind.SKINS)));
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
        if (hold > 0) { // someone spoke to it
            hold--;
            getNavigation().stop();
            return;
        }
        if (kind() == ArcherKind.TARGET) {
            standStill();
            return;
        }
        if (route.size() >= 2) routeStep();
        else postStep();
        if (entityData.get(MODE) != phase) entityData.set(MODE, phase);
    }

    private void standStill() {
        Vec3 at = Vec3.atBottomCenterOf(post);
        if (position().subtract(at).horizontalDistanceSqr() > 0.01) teleportTo(at.x, at.y, at.z);
        face(postYaw);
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
        if (phase == 1) setPhase(2, workTicks());
        if (--timer <= 0) setPhase(phase == 2 ? 0 : 2, phase == 2 ? breakTicks() : workTicks());
        if (phase == 2 || level().getNearestPlayer(this, 8) == null) face(postYaw);
    }

    /** Solid floor, two free blocks above, no fluid in any of the three. */
    static boolean sound(Level level, BlockPos p) {
        BlockPos below = p.below();
        return !level.getBlockState(below).getCollisionShape(level, below).isEmpty()
                && level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                && level.getFluidState(below).isEmpty() && level.getFluidState(p).isEmpty() && level.getFluidState(p.above()).isEmpty();
    }

    /** Makes wp a stop it may go to (a stop is checked against the real blocks once, when its chunk is loaded; one that fails is skipped for good). */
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
                    if (kind() == ArcherKind.KEEPER && wp != 0) setPhase(0, breakTicks()); // at the line: hands the arrows over
                    else setPhase(2, workTicks());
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
     * Sets a mage on the first stop (up to 8 blocks up out of the ground, 6 down off the air), facing the first yaw; one stop is a post, more a
     * route walked in a loop. Null if it could not be made.
     */
    public static @Nullable CapitalArcher spawn(ServerLevelAccessor level, ArcherKind kind, boolean female, int skin, List<BlockPos> stops, List<Integer> yaws) {
        BlockPos column = stops.get(0), at = column;
        for (int i = 0; i < 8 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); i++) at = at.above();
        while (at.getY() > column.getY() - 6 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()) at = at.below();
        CapitalArcher w = TYPE.get().create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (w == null) return null;
        w.entityData.set(VARIANT, encode(kind, female, skin));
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
        if (kind() == ArcherKind.TARGET) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            hold = 100; // halts to hear them out
            getNavigation().stop();
            if (kind() == ArcherKind.GUILDMASTER) guildTalk(sp);
            else com.mechanical.people.TribeDialog.open(sp, this, Component.translatable(kind().line(random.nextBoolean())), 0);
        }
        return InteractionResult.SUCCESS;
    }

    // ---- the Guildmaster: joining, and the members' shop (nothing in it yet)

    private static boolean skilled(Player player) {
        return com.mechanical.skills.Skills.level(player, com.mechanical.skills.Skill.ARCHERY) >= GUILD_LEVEL;
    }

    private void guildTalk(ServerPlayer player) {
        String say = player.getData(ARCHERY_GUILD) ? "member" : skilled(player) ? "invite" : "train";
        int buttons = say.equals("member") ? com.mechanical.people.TribeDialog.SHOP : say.equals("invite") ? com.mechanical.people.TribeDialog.JOIN_GUILD : 0;
        com.mechanical.people.TribeDialog.open(player, this, Component.translatable("talk.mechanical.archery_guild." + say, GUILD_LEVEL), buttons);
    }

    @Override
    public void answer(ServerPlayer player, int choice) {
        if (kind() != ArcherKind.GUILDMASTER) return;
        if (choice == com.mechanical.people.TribeDialog.CHOOSE_JOIN_GUILD && skilled(player) && !player.getData(ARCHERY_GUILD)) {
            player.setData(ARCHERY_GUILD, true);
            com.mechanical.FirePit.award(player, "folklore/archery_guild");
            playSound(net.minecraft.sounds.SoundEvents.ARROW_HIT_PLAYER, 1.0F, 1.0F);
            com.mechanical.people.TribeDialog.open(player, this, Component.translatable("talk.mechanical.archery_guild.welcome"), com.mechanical.people.TribeDialog.SHOP);
        } else if (choice == com.mechanical.people.TribeDialog.CHOOSE_SHOP && player.getData(ARCHERY_GUILD)) {
            shopper = player;
            openTradingScreen(player, Component.translatable("gui.mechanical.tribe_dialog.shop"), 1);
        }
    }

    @Override
    public void setTradingPlayer(@Nullable Player player) {
        shopper = player;
    }

    @Override
    public @Nullable Player getTradingPlayer() {
        return shopper;
    }

    @Override
    public net.minecraft.world.item.trading.MerchantOffers getOffers() {
        return new net.minecraft.world.item.trading.MerchantOffers();
    }

    @Override
    public void overrideOffers(net.minecraft.world.item.trading.MerchantOffers offers) {}

    @Override
    public void notifyTrade(net.minecraft.world.item.trading.MerchantOffer offer) {}

    @Override
    public void notifyTradeUpdated(net.minecraft.world.item.ItemStack stack) {}

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {}

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public net.minecraft.sounds.SoundEvent getNotifyTradeSound() {
        return net.minecraft.sounds.SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean isClientSide() {
        return level().isClientSide();
    }

    @Override
    public boolean stillValid(Player player) {
        return shopper == player && isAlive() && distanceToSqr(player) < 8 * 8;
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
