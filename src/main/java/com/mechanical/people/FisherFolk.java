package com.mechanical.people;

import static com.mechanical.Mechanical.ENTITY_TYPES;

import com.mechanical.Mechanical;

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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * One of the three who live at the Fisherman's Landing (docs/fisherman-plan.md, worldgen.FisherLanding): the fisherman, his wife
 * and their child, all this one entity with a {@link #kind()}. They cannot be harmed by anyone. Their day (a walk between the
 * landing's places, fishing, tending, the night indoors behind a locked door) is {@link FisherLife}; their talk and the
 * fisherman's quests are {@link FisherQuests}.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public class FisherFolk extends PathfinderMob implements TribeDialog.Talker {
    public static final int FISHERMAN = 0, WIFE = 1, CHILD = 2;

    /** What they are busy with: the client draws a pose for each. */
    public enum Task {
        /** Standing or walking about. */
        IDLE,
        /** Holding a rod out over the water (the cast and the bites are swings). */
        FISH,
        /** Both hands low and busy: mending a net, rinsing, sorting. */
        MEND,
        /** Arms up at a rack, hanging or taking down fish. */
        TEND,
        /** Bent over at the garden. */
        DIG,
        /** Sitting, legs forward (on the jetty's edge, a log by the fire). */
        SIT
    }

    public static final DeferredHolder<EntityType<?>, EntityType<FisherFolk>> TYPE = ENTITY_TYPES.registerEntityType(
            "fisher_folk", FisherFolk::new, MobCategory.MISC, b -> b.sized(0.6F, 1.9F).eyeHeight(1.65F).clientTrackingRange(10));

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(FisherFolk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TASK = SynchedEntityData.defineId(FisherFolk.class, EntityDataSerializers.INT);

    public static void init() {}

    public FisherFolk(EntityType<? extends FisherFolk> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(TYPE.get(), createAttributes().build());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, FISHERMAN).define(TASK, Task.IDLE.ordinal());
    }

    /** {@link #FISHERMAN}, {@link #WIFE} or {@link #CHILD}. */
    public int kind() {
        return Mth.clamp(entityData.get(KIND), FISHERMAN, CHILD);
    }

    public void setKind(int kind) {
        entityData.set(KIND, Mth.clamp(kind, FISHERMAN, CHILD));
        refreshDimensions();
    }

    public boolean isChildKind() {
        return kind() == CHILD;
    }

    public Task task() {
        return Task.values()[Mth.clamp(entityData.get(TASK), 0, Task.values().length - 1)];
    }

    public void setTask(Task task) {
        entityData.set(TASK, task.ordinal());
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        return isChildKind() ? super.getDefaultDimensions(pose).scale(0.62F) : super.getDefaultDimensions(pose);
    }

    @Override
    public Component getName() {
        return Component.translatable("entity.mechanical.fisher_folk." + kind());
    }

    // ---- nobody can hurt them, or move them off by force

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

    @Override
    public boolean canAttack(LivingEntity target) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public void answer(ServerPlayer player, int choice) {}

    private long talkUntil;

    /** Someone is talking to them: they stand still for a few seconds. */
    public boolean talking() {
        return tickCount < talkUntil;
    }

    @Override
    protected void registerGoals() {
        if (getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation nav) nav.setCanOpenDoors(true);
        goalSelector.addGoal(1, new net.minecraft.world.entity.ai.goal.FloatGoal(this));
        goalSelector.addGoal(2, new net.minecraft.world.entity.ai.goal.OpenDoorGoal(this, true));
        goalSelector.addGoal(5, new FisherLife(this));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isAlive()) return InteractionResult.PASS;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        talkUntil = tickCount + 100;
        getNavigation().stop();
        getLookControl().setLookAt(player);
        if (kind() == FISHERMAN) FisherQuests.talk(sp, this);
        else if (FisherQuests.angry((ServerLevel) level(), sp)) TribeDialog.open(sp, this, Component.translatable("talk.mechanical.fisher.angry"), 0);
        else {
            com.mechanical.FirePit.award(sp, "wilderness/fisher_family");
            TribeDialog.open(sp, this, Component.translatable("talk.mechanical.fisher." + (kind() == WIFE ? "wife." : "child.") + random.nextInt(3)), 0);
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Kind", kind());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setKind(input.getIntOr("Kind", FISHERMAN));
    }
}
