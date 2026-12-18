package com.mechanical.village;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mechanical.Mechanical;
import com.mechanical.people.Tribe;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The mayor (docs/villages-plan.md phase 3): one to a town, in his robe and chain of office. He keeps to the town hall and
 * the square before it; right-click him for his quest line (MayorQuests), which he will not even discuss while the town
 * dislikes you; he also changes coins, ten to one either way ({@link #getOffers}). Hurt, he runs; killed, the town gets a new one a few days later ({@link Seat}).
 */
public class TownMayor extends PathfinderMob implements MayorQuests.Ruler, net.minecraft.world.item.trading.Merchant, Npc {
    /** He keeps to his hall: within three steps of the spot inside its door, which the doorway and the street are not; days before a dead mayor's successor arrives. */
    static final int REACH = 3, DAYS_TO_REPLACE = 3;
    private BlockPos hall;
    private UUID town;

    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> ARMS =
            net.minecraft.network.syncher.SynchedEntityData.defineId(TownMayor.class, net.minecraft.network.syncher.EntityDataSerializers.INT);

    /** His town's arms, once known (for his colours): null before. */
    public Heraldry arms() {
        return Heraldry.unpack(entityData.get(ARMS));
    }

    public TownMayor(EntityType<? extends TownMayor> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        getNavigation().setCanOpenDoors(true);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ARMS, -1);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.MOVEMENT_SPEED, 0.5).add(Attributes.FOLLOW_RANGE, 16);
    }

    public void setup(BlockPos hall) {
        this.hall = hall.immutable();
        setHomeTo(this.hall, REACH);
    }

    public Tribe town() {
        if (town == null && level() instanceof ServerLevel level) {
            Tribe t = Towns.tribeAt(level, hall != null ? hall : blockPosition());
            if (t != null) town = t.id;
        }
        return town == null ? null : Tribe.of(town);
    }

    @Override
    public Tribe ruled() {
        return town();
    }

    @Override
    public String who() {
        return "mayor";
    }

    @Override
    public boolean exchanges() {
        return true;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new net.minecraft.world.entity.ai.goal.OpenDoorGoal(this, true));
        goalSelector.addGoal(1, new PanicGoal(this, 0.75));
        goalSelector.addGoal(3, new MoveTowardsRestrictionGoal(this, 0.5));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.35));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    public void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (entityData.get(ARMS) < 0 && tickCount % 40 == 7) { // wear the town's colours once its arms are known
            Tribe t = town();
            if (t != null) entityData.set(ARMS, Heraldry.of(t.id).pack());
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) MayorQuests.talk(sp, this);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void answer(ServerPlayer player, int choice) {
        if (choice == com.mechanical.people.TribeDialog.CHOOSE_QUEST) MayorQuests.open(player, this);
        if (choice == com.mechanical.people.TribeDialog.CHOOSE_CAPITAL) MayorQuests.capital(player, this);
        else if (choice == com.mechanical.people.TribeDialog.CHOOSE_TRADE) {
            setTradingPlayer(player);
            getNavigation().stop();
            openTradingScreen(player, getDisplayName(), 1);
        }
    }

    // ---- the town's exchange: the Merchant path (as the dwarves), never out of stock

    private Player tradingPlayer;
    private net.minecraft.world.item.trading.MerchantOffers offers;

    private static net.minecraft.world.item.trading.MerchantOffer change(net.minecraft.world.item.Item from, int n, net.minecraft.world.item.Item to, int m) {
        return new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(from, n),
                new net.minecraft.world.item.ItemStack(to, m), Integer.MAX_VALUE, 0, 0);
    }

    /** Copper to Silver to Gold and back, at {@link com.mechanical.Coins}' own rates: no fee. */
    @Override
    public net.minecraft.world.item.trading.MerchantOffers getOffers() {
        if (offers == null) {
            var c = com.mechanical.Coins.COPPER_COIN.get();
            var s = com.mechanical.Coins.SILVER_COIN.get();
            var g = com.mechanical.Coins.GOLD_COIN.get();
            int cs = com.mechanical.Coins.SILVER_IN_COPPER, sg = com.mechanical.Coins.GOLD_IN_SILVER;
            offers = new net.minecraft.world.item.trading.MerchantOffers();
            offers.add(change(c, cs, s, 1));
            offers.add(change(s, sg, g, 1));
            offers.add(change(g, 1, s, sg));
            offers.add(change(s, 1, c, cs));
        }
        return offers;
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
    public void overrideOffers(net.minecraft.world.item.trading.MerchantOffers offers) {}

    @Override
    public void notifyTrade(net.minecraft.world.item.trading.MerchantOffer offer) {
        if (tradingPlayer instanceof ServerPlayer sp) Towns.award(sp, "town_exchange");
    }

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
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean isClientSide() {
        return level().isClientSide();
    }

    public boolean stillValid(Player player) {
        return tradingPlayer == player && isAlive() && distanceToSqr(player) < 8 * 8;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level && town() != null && hall != null) Seat.get(level).vacate(town, hall, level);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (entityData.get(ARMS) >= 0) out.putInt("arms", entityData.get(ARMS));
        if (hall != null) out.putLong("hall", hall.asLong());
        if (town != null) out.putString("town", town.toString());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        in.getInt("arms").ifPresent(a -> entityData.set(ARMS, a));
        in.getLong("hall").ifPresent(p -> setup(BlockPos.of(p)));
        in.getString("town").ifPresent(t -> town = UUID.fromString(t));
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.VILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VILLAGER_DEATH;
    }

    /** Towns whose mayor died: where his hall is and the day he died, until a new one takes the seat. */
    static final class Seat extends SavedData {
        record Empty(BlockPos hall, long since) {
            static final Codec<Empty> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("hall").forGetter(Empty::hall),
                    Codec.LONG.fieldOf("since").forGetter(Empty::since)).apply(i, Empty::new));
        }

        static final Codec<Seat> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Empty.CODEC).xmap(Seat::new, s -> s.empty);
        static final SavedDataType<Seat> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "town_mayors"),
                () -> new Seat(Map.of()), CODEC);
        final Map<UUID, Empty> empty;

        Seat(Map<UUID, Empty> empty) {
            this.empty = new HashMap<>(empty);
        }

        static Seat get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        void vacate(UUID town, BlockPos hall, ServerLevel level) {
            empty.put(town, new Empty(hall, com.mechanical.Calendar.day(level.getOverworldClockTime())));
            setDirty();
        }

        /** Seats empty long enough get a new mayor, once someone is near enough for his hall to be loaded. */
        void fill(ServerLevel level) {
            long today = com.mechanical.Calendar.day(level.getOverworldClockTime());
            var it = empty.entrySet().iterator();
            while (it.hasNext()) {
                var e = it.next();
                BlockPos hall = e.getValue().hall();
                if (today < e.getValue().since() + DAYS_TO_REPLACE || !level.isLoaded(hall) || level.getNearestPlayer(hall.getX(), hall.getY(), hall.getZ(), 96, false) == null)
                    continue;
                TownMayor mayor = TownFolk.MAYOR.get().create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                if (mayor == null) continue;
                mayor.snapTo(hall.getX() + 0.5, hall.getY(), hall.getZ() + 0.5, 0, 0);
                mayor.setup(hall);
                mayor.town = e.getKey();
                level.addFreshEntity(mayor);
                it.remove();
                setDirty();
            }
        }
    }
}
