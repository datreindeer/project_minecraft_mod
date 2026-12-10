package com.mechanical.people;

import static com.mechanical.Mechanical.ENTITY_TYPES;

import java.util.List;

import com.mechanical.Coins;
import com.mechanical.Mechanical;
import com.mechanical.worldgen.Lindholt;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * The folk of Lindholt (docs/wardens-clearing-plan.md §9, worldgen.Lindholt): hunter-gatherers who have lived in The Warded
 * Wood for generations. One entity with a {@link #kind()}: the men hunt, the women gather, the children play, and Old Aldric
 * walks the village and tells the saga of The Old Ward ({@link Aldric}). Each has a fixed place in the village's roster
 * ({@link Lindholt#ROSTER}: family, kind, name); the dead come back to their house three days later at dawn. Two of them
 * trade. Monsters hunt them like tribespeople (MonstersHuntPeople). Their day: {@link LindholtLife}.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public class LindholtFolk extends PathfinderMob implements TribeDialog.Talker, Merchant {
    public static final int HUNTER = 0, GATHERER = 1, CHILD = 2, ELDER = 3;

    /** What they are busy with: the client draws a pose for each. */
    public enum Task {
        /** Standing or walking about. */
        IDLE,
        /** Spear held low and ready: out on the hunt. */
        READY,
        /** Both hands low in front: scraping a hide, sorting herbs. */
        MEND,
        /** Arms up at a rack or a frame. */
        TEND,
        /** Bent down to the ground: picking berries, mushrooms and herbs. */
        DIG,
        /** Sitting by a fire. */
        SIT
    }

    public static final DeferredHolder<EntityType<?>, EntityType<LindholtFolk>> TYPE = ENTITY_TYPES.registerEntityType(
            "lindholt_folk", LindholtFolk::new, MobCategory.MISC, b -> b.sized(0.6F, 1.9F).eyeHeight(1.65F).clientTrackingRange(10));

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(LindholtFolk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TASK = SynchedEntityData.defineId(LindholtFolk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(LindholtFolk.class, EntityDataSerializers.INT);

    /** Index into {@link Lindholt#ROSTER}, -1 for one made by hand (spawn command): then a hunter of no family. */
    private int slot = -1;
    /** Out on the hunt (LindholtLife sets it): prey in reach is fair game. */
    boolean hunting;
    private long talkUntil;
    private Player tradingPlayer;
    private MerchantOffers offers;

    public static void init(IEventBus modEventBus) {
        Aldric.init();
        com.mechanical.worldgen.LindholtTest.init(modEventBus);
    }

    public LindholtFolk(EntityType<? extends LindholtFolk> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 24.0).add(Attributes.ATTACK_DAMAGE, 4.0);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(TYPE.get(), createAttributes().build());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, HUNTER).define(TASK, Task.IDLE.ordinal()).define(LOOK, 0);
    }

    // ---- who they are

    public int kind() {
        return Mth.clamp(entityData.get(KIND), HUNTER, ELDER);
    }

    /** Which of the kind's skins (scripts/gen_lindholt_art.py): hair, cloth and fur differ from family to family. */
    public int look() {
        return entityData.get(LOOK);
    }

    public int slot() {
        return slot;
    }

    public int family() {
        return slot < 0 ? -1 : Lindholt.ROSTER.get(slot).family();
    }

    /** Takes the place {@code slot} of the roster: kind, skin, name. */
    public void setSlot(int slot) {
        this.slot = slot;
        Lindholt.Member m = Lindholt.ROSTER.get(slot);
        entityData.set(KIND, m.kind());
        entityData.set(LOOK, m.look());
        refreshDimensions();
        if (m.kind() == ELDER) getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.2);
        if (m.kind() == CHILD) getAttribute(Attributes.MAX_HEALTH).setBaseValue(12.0);
        setHealth(getMaxHealth());
    }

    public boolean isChildKind() {
        return kind() == CHILD;
    }

    public boolean trades() {
        return slot >= 0 && Lindholt.ROSTER.get(slot).trader();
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
        if (hasCustomName()) return super.getName();
        return slot < 0 ? Component.translatable("entity.mechanical.lindholt_folk") : Component.translatable("name.mechanical.lindholt." + Lindholt.ROSTER.get(slot).name());
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    // ---- the day

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.3) {
            @Override
            public boolean canUse() {
                return kind() != HUNTER && super.canUse();
            }
        });
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Monster.class, 10.0F, 1.0, 1.25) {
            @Override
            public boolean canUse() {
                return kind() != HUNTER && super.canUse();
            }
        });
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true) {
            @Override
            public boolean canUse() {
                return kind() == HUNTER && super.canUse();
            }
        });
        goalSelector.addGoal(5, new LindholtLife(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));

        // hunters answer what hurts them, except players: the village is sad, never hostile
        targetSelector.addGoal(1, new HurtByTargetGoal(this, LindholtFolk.class) {
            @Override
            public boolean canUse() {
                return kind() == HUNTER && !(getLastHurtByMob() instanceof Player) && super.canUse();
            }
        });
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                (t, l) -> kind() == HUNTER && MonstersHuntPeople.hostile(t) && t.distanceToSqr(this) < 14 * 14));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Animal.class, 20, true, false,
                (t, l) -> kind() == HUNTER && hunting && !level().isDarkOutside() && Tribesperson.isPrey(t)));
    }

    /** Someone is talking to them: they stand still for a few seconds. */
    public boolean talking() {
        return tickCount < talkUntil;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return kind() == HUNTER && !(target instanceof Player) && super.canAttack(target);
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel level && !isRemoved() && !dead && slot >= 0)
            Lindholt.died(level, this, source.getEntity() instanceof Player);
        super.die(source);
    }

    // ---- talk

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isAlive()) return InteractionResult.PASS;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        talkUntil = tickCount + 100;
        getNavigation().stop();
        getLookControl().setLookAt(player);
        talk(sp);
        return InteractionResult.SUCCESS_SERVER;
    }

    /** What they say: a sad word while one of their own is dead by a player's hand, else Aldric's saga or a greeting. */
    void talk(ServerPlayer sp) {
        ServerLevel level = (ServerLevel) level();
        Lindholt.visited(sp);
        if (family() >= 0 && Lindholt.mourning(level, family())) {
            playSound(SoundEvents.VILLAGER_NO, 0.8F, getVoicePitch() * 0.8F);
            TribeDialog.open(sp, this, Component.translatable("talk.mechanical.lindholt.sad." + kindName() + "." + random.nextInt(2)), 0);
            return;
        }
        if (kind() == ELDER) {
            Aldric.talk(sp, this);
            return;
        }
        Component line = Component.translatable("talk.mechanical.lindholt." + kindName() + "." + random.nextInt(3));
        if (trades()) line = NpcTalk.join(line, Component.translatable("talk.mechanical.lindholt.trade." + Lindholt.ROSTER.get(slot).name()));
        TribeDialog.open(sp, this, line, trades() ? TribeDialog.TRADE : 0);
    }

    /** hunter, gatherer, child or elder: the prefix of this one's voice clips (scripts/gen_voices.py). */
    public String kindName() {
        return switch (kind()) {
            case GATHERER -> "gatherer";
            case CHILD -> "child";
            case ELDER -> "elder";
            default -> "hunter";
        };
    }

    @Override
    public void answer(ServerPlayer player, int choice) {
        if (choice != TribeDialog.CHOOSE_TRADE || !trades() || getTarget() != null || family() >= 0 && Lindholt.mourning((ServerLevel) level(), family())
                || tradingPlayer != null && tradingPlayer != player || getOffers().isEmpty()) return;
        setTradingPlayer(player);
        getNavigation().stop();
        openTradingScreen(player, getDisplayName(), 1);
    }

    // ---- trade: meat and hides from the hunter, herbs and what the wood gives from the gatherer

    private static ItemStack item(String id, int n) {
        Item i = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, id));
        return new ItemStack(i, n);
    }

    private static ItemStack copper(int n) {
        return new ItemStack(Coins.COPPER_COIN.get(), n);
    }

    /** What they sell (and the hunter buys raw hides), by roster name: the hunter's meat and hides, the gatherer's herbs. */
    static MerchantOffers offers(String who) {
        MerchantOffers o = new MerchantOffers();
        List<Object[]> sells = who.equals("hild") ? List.of(new Object[] {"thyme", 4, 2}, new Object[] {"yarrow_leaves", 4, 2},
                new Object[] {"chamomile_flowers", 4, 2}, new Object[] {"dried_berries", 6, 2}, new Object[] {"dried_mushrooms", 6, 3})
                : List.of(new Object[] {"smoked_meat", 3, 3}, new Object[] {"jerky", 4, 3}, new Object[] {"scraped_hide", 1, 4},
                        new Object[] {"fox_fur", 1, 6}, new Object[] {"raw_wolf_pelt", 1, 8});
        for (Object[] s : sells) {
            ItemStack goods = item((String) s[0], (Integer) s[1]);
            if (!goods.isEmpty()) o.add(new MerchantOffer(new ItemCost(Coins.COPPER_COIN.get(), (Integer) s[2]), goods, 8, 0, 0));
        }
        if (!who.equals("hild")) o.add(new MerchantOffer(new ItemCost(Mechanical.RAW_HIDE.get(), 2), copper(1), 12, 0, 0));
        return o;
    }

    @Override
    public void setTradingPlayer(Player player) {
        tradingPlayer = player;
    }

    @Override
    public Player getTradingPlayer() {
        return tradingPlayer;
    }

    @Override
    public MerchantOffers getOffers() {
        if (offers == null) offers = trades() ? offers(Lindholt.ROSTER.get(slot).name()) : new MerchantOffers();
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {}

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        playSound(SoundEvents.VILLAGER_YES, 0.8F, getVoicePitch());
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {}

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
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean isClientSide() {
        return level().isClientSide();
    }

    @Override
    public boolean stillValid(Player player) {
        return tradingPlayer == player && isAlive() && distanceToSqr(player) < 8 * 8;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (tradingPlayer != null && !stillValid(tradingPlayer)) tradingPlayer = null;
        // one left behind by a village since moved (or forgotten) goes; the village has made its own anew
        if (level() instanceof ServerLevel server && tickCount % 100 == 0) {
            net.minecraft.core.BlockPos fire = com.mechanical.worldgen.Lindholt.centre(server);
            if (fire == null || fire.distToCenterSqr(position().x, fire.getY(), position().z) > 200 * 200) discard();
        }
        // the stock comes back each dawn
        if (offers != null && !level().isClientSide() && level().getGameTime() % 1200 == 0 && level().getOverworldClockTime() % 24000 < 1200)
            offers.forEach(MerchantOffer::resetUses);
    }

    // ---- save

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Slot", slot);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        int s = input.getIntOr("Slot", -1);
        if (s >= 0 && s < Lindholt.ROSTER.size()) {
            slot = s;
            Lindholt.Member m = Lindholt.ROSTER.get(s);
            entityData.set(KIND, m.kind());
            entityData.set(LOOK, m.look());
            refreshDimensions();
        }
    }
}
