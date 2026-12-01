package com.mechanical.deepfolk;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mechanical.Bronze;
import com.mechanical.BronzeOres;
import com.mechanical.Coins;
import com.mechanical.IronOres;
import com.mechanical.LampItem;
import com.mechanical.Smithing;
import com.mechanical.worldgen.OreVeins;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A Dwarf (docs/caves-upgrade-plan.md phase 4b): short, broad and bearded, a lamp on his iron helmet, his pickaxe in his
 * fist. He lives in a lantern-lit hall cut into the Deep Rock band (worldgen DwarfHall) and keeps near it ({@link #HOME_RANGE}).
 * Right-clicked he trades (vanilla's merchant menu, drawn by client.people.VillagerTradeScreen): he buys raw ore and raw
 * ore blocks for coin, and sells lamps and lanterns, iron tool heads, Deep Rock masonry and now and then a map to a gold
 * vein. Nothing from a later age: the iron heads go onto the player's own rods in the Tool Station. Offers are made at the
 * first trade and restock each morning. Peaceful, but hit him and he (and every dwarf near) fights back with the pickaxe;
 * whoever hit him gets no trade for {@link #GRUDGE_TICKS}. Never despawns.
 */
public class Dwarf extends PathfinderMob implements com.mechanical.people.TribeDialog.Talker, Merchant, Npc {
    public static final int HOME_RANGE = 10;
    public static final long GRUDGE_TICKS = 6000;
    private MerchantOffers offers;
    private Player tradingPlayer;
    private long tradeUntil, restockDay = -1;
    private final Map<UUID, Long> grudges = new HashMap<>();

    public Dwarf(EntityType<? extends Dwarf> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY); // the pickaxe is part of the model
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 36.0).add(Attributes.MOVEMENT_SPEED, 0.26)
                .add(Attributes.ATTACK_DAMAGE, 6.0).add(Attributes.ARMOR, 6.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.FOLLOW_RANGE, 20.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.8));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.55));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers(Dwarf.class));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, SpawnGroupData data) {
        setHome(blockPosition());
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    /** His hall: he keeps within {@link #HOME_RANGE} of it. */
    public void setHome(BlockPos home) {
        setHomeTo(home, HOME_RANGE);
    }

    // ---------------------------------------------------------------- trading

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isAlive() || player.getItemInHand(hand).is(DeepFolk.DWARF_SPAWN_EGG.get())) return super.mobInteract(player, hand);
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.CONSUME;
        if (getTarget() != null) { // busy fighting
            player.sendOverlayMessage(Component.translatable("chat.mechanical.dwarf.no_trade"));
            playSound(SoundEvents.VILLAGER_NO, 1.0F, getVoicePitch());
            return InteractionResult.CONSUME;
        }
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        getNavigation().stop();
        getLookControl().setLookAt(player);
        boolean grudge = holdsGrudge(player);
        if (grudge) playSound(SoundEvents.VILLAGER_NO, 1.0F, getVoicePitch());
        com.mechanical.people.TribeDialog.open(sp, this,
                Component.translatable("talk.mechanical.dwarf." + (grudge ? "refuse" : "greet." + getRandom().nextInt(3))),
                grudge || getOffers().isEmpty() ? 0 : com.mechanical.people.TribeDialog.TRADE);
        return InteractionResult.SUCCESS_SERVER;
    }

    private boolean holdsGrudge(Player player) {
        return grudges.getOrDefault(player.getUUID(), 0L) > level().getGameTime();
    }

    @Override
    public void answer(ServerPlayer player, int choice) {
        if (choice != com.mechanical.people.TribeDialog.CHOOSE_TRADE || getTarget() != null || holdsGrudge(player)
                || tradingPlayer != null && tradingPlayer != player || getOffers().isEmpty()) return;
        setTradingPlayer(player);
        getNavigation().stop();
        openTradingScreen(player, getDisplayName(), 1);
    }

    @Override
    public void setTradingPlayer(Player player) {
        tradingPlayer = player;
        tradeUntil = level().getGameTime() + 1200;
    }

    @Override
    public Player getTradingPlayer() {
        return tradingPlayer;
    }

    @Override
    public MerchantOffers getOffers() {
        if (offers == null) offers = level() instanceof ServerLevel s ? makeOffers(s) : new MerchantOffers();
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {}

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        ambientSoundTime = -getAmbientSoundInterval();
        playSound(SoundEvents.VILLAGER_YES, 1.0F, getVoicePitch());
        if (tradingPlayer instanceof ServerPlayer sp) DeepFolk.award(sp, "dwarf_trade");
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

    private static Item block(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(com.mechanical.Mechanical.MODID, id));
    }

    private static ItemCost cost(ItemLike item, int n) {
        return new ItemCost(item, n);
    }

    private static ItemStack copper(int n) {
        return new ItemStack(Coins.COPPER_COIN.get(), n);
    }

    private static ItemStack silver(int n) {
        return new ItemStack(Coins.SILVER_COIN.get(), n);
    }

    /** What he buys: raw ore and raw ore blocks (a block pays nine times the ore and a little more). */
    static List<MerchantOffer> buys() {
        return List.of(
                new MerchantOffer(cost(Items.RAW_COPPER, 8), copper(5), 12, 0, 0),
                new MerchantOffer(cost(BronzeOres.CASSITERITE.get(), 6), copper(6), 12, 0, 0),
                new MerchantOffer(cost(IronOres.RAW_GALENA.get(), 6), copper(7), 12, 0, 0),
                new MerchantOffer(cost(Items.RAW_IRON, 6), copper(8), 12, 0, 0),
                new MerchantOffer(cost(Items.RAW_GOLD, 3), silver(1), 12, 0, 0),
                new MerchantOffer(cost(Items.RAW_COPPER_BLOCK, 1), copper(7), 6, 0, 0),
                new MerchantOffer(cost(BronzeOres.RAW_TIN_BLOCK_ITEM.get(), 1), copper(11), 6, 0, 0),
                new MerchantOffer(cost(IronOres.RAW_GALENA_BLOCK_ITEM.get(), 1), copper(12), 6, 0, 0),
                new MerchantOffer(cost(Items.RAW_IRON_BLOCK, 1), copper(14), 6, 0, 0),
                new MerchantOffer(cost(Items.RAW_GOLD_BLOCK, 1), silver(4), 6, 0, 0));
    }

    /** What he sells: light for the deep, iron tool heads, his masonry. */
    static List<MerchantOffer> sells() {
        ItemStack bronzeLantern = new ItemStack(Bronze.BRONZE_LANTERN_ITEM.get());
        LampItem.set(bronzeLantern, 4, false); // filled, ready to light
        return List.of(
                new MerchantOffer(cost(Coins.SILVER_COIN.get(), 1), new ItemStack(Items.LANTERN, 2), 6, 0, 0),
                new MerchantOffer(cost(Coins.COPPER_COIN.get(), 8), bronzeLantern, 4, 0, 0),
                new MerchantOffer(cost(Coins.SILVER_COIN.get(), 3), new ItemStack(Smithing.IRON_PICKAXE_HEAD.get()), 3, 0, 0),
                new MerchantOffer(cost(Coins.SILVER_COIN.get(), 2), new ItemStack(Smithing.IRON_SHOVEL_HEAD.get()), 3, 0, 0),
                new MerchantOffer(cost(Coins.SILVER_COIN.get(), 1), new ItemStack(Smithing.IRON_TOOL_ROD.get()), 3, 0, 0),
                new MerchantOffer(cost(Coins.COPPER_COIN.get(), 4), new ItemStack(block("deep_rock_bricks"), 16), 8, 0, 0),
                new MerchantOffer(cost(Coins.COPPER_COIN.get(), 3), new ItemStack(block("chiseled_deep_rock"), 4), 8, 0, 0));
    }

    /** His offers: all he sells and buys, and one dwarf in three a map to a gold vein (they know where the deep gold is). */
    MerchantOffers makeOffers(ServerLevel level) {
        MerchantOffers out = new MerchantOffers();
        out.addAll(sells());
        if (random.nextInt(3) == 0) {
            BlockPos vein = OreVeins.find(level, OreVeins.Metal.GOLD, blockPosition(), 32, 400, 600, random);
            if (vein != null) out.add(new MerchantOffer(cost(Coins.SILVER_COIN.get(), 2),
                    com.mechanical.people.Miners.veinMap(level, vein, OreVeins.Metal.GOLD), 1, 0, 0));
        }
        out.addAll(buys());
        return out;
    }

    // ---------------------------------------------------------------- life

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tradingPlayer != null) {
            if (!stillValid(tradingPlayer) || level.getGameTime() > tradeUntil || !(tradingPlayer.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu)) {
                tradingPlayer = null;
            } else {
                getNavigation().stop();
                getLookControl().setLookAt(tradingPlayer);
            }
        }
        long day = level.getOverworldClockTime() / 24000;
        if (day != restockDay) {
            restockDay = day;
            if (offers != null) offers.forEach(MerchantOffer::resetUses);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof Player p && !p.isCreative()) grudges.put(p.getUUID(), level.getGameTime() + GRUDGE_TICKS);
        if (tradingPlayer != null && source.getEntity() == tradingPlayer) {
            tradingPlayer.closeContainer();
            tradingPlayer = null;
        }
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void setTarget(LivingEntity target) {
        super.setTarget(target);
        setAggressive(target != null);
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return tradingPlayer != null ? SoundEvents.VILLAGER_TRADE : SoundEvents.VILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VILLAGER_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 0.7F; // a deep voice
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (offers != null) output.store("Offers", MerchantOffers.CODEC, offers);
        output.putLong("RestockDay", restockDay);
        if (hasHome()) output.store("Home", BlockPos.CODEC, getHomePosition());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        offers = input.read("Offers", MerchantOffers.CODEC).orElse(null);
        restockDay = input.getLongOr("RestockDay", -1);
        input.read("Home", BlockPos.CODEC).ifPresent(this::setHome);
    }
}
