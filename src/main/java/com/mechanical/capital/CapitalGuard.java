package com.mechanical.capital;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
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
public class CapitalGuard extends PathfinderMob {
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

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (post == null) return;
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

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!captain()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            com.mechanical.people.TribeDialog.open(sp, this, Component.translatable("entity.mechanical.capital_guard_captain.closed"), 0);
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
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        post = input.read("post", BlockPos.CODEC).orElse(null);
        postYaw = input.getFloatOr("post_yaw", 0);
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
