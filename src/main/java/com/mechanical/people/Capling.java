package com.mechanical.people;

import java.util.EnumSet;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.Coins;
import com.mechanical.FirePit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The Capling: a knee-high forest scout with a toadstool cap (six cap colours) that lives in bands of three or four.
 * A band follows its leader (the member with the lowest id); the Caplings pick and eat wild mushrooms and sow Spore Caps ({@link Caplings.SporeCapBlock}),
 * run from monsters, are immune to Poison (the spores), and cheer up when handed a flower. Boxes and skins:
 * scripts/gen_caplings.py. Faction, trading: later phases of docs/caplings-and-wizards-plan.md.
 */
public class Capling extends PathfinderMob implements TribeDialog.Talker, Merchant {
    public static final int VARIANTS = 6, HAPPY_TICKS = 100;
    /** Any flower (vanilla's #minecraft:flowers). */
    static final TagKey<net.minecraft.world.item.Item> FLOWERS = TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("flowers"));
    /** Cap colour, 0 to {@link #VARIANTS} - 1 (gen_caplings.py paints one skin and glow per colour). */
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(Capling.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HAPPY = SynchedEntityData.defineId(Capling.class, EntityDataSerializers.BOOLEAN);

    boolean follower, ate;
    /** Where the flock's trouble came from, and until when it keeps running (game time). */
    private Vec3 scare;
    private long scareUntil;
    private int happyTicks;
    private Player tradingPlayer;
    private long tradeUntil;
    private MerchantOffers offers;

    public Capling(EntityType<? extends Capling> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 8.0).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    public int variant() {
        return entityData.get(VARIANT);
    }

    public void setVariant(int v) {
        entityData.set(VARIANT, Math.floorMod(v, VARIANTS));
    }

    public boolean happy() {
        return entityData.get(HAPPY);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0).define(HAPPY, false);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("variant", variant());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setVariant(input.getIntOr("variant", 0));
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        setVariant(getRandom().nextInt(VARIANTS));
        boolean wild = reason == EntitySpawnReason.NATURAL || reason == EntitySpawnReason.CHUNK_GENERATION;
        if (wild && data != BAND) {
            // the spawner places one Capling; it brings its band of 3-4 itself, so no Capling is ever met alone
            int mates = 2 + getRandom().nextInt(2);
            for (int i = 0, tries = 0; i < mates && tries < 16; tries++) {
                int x = getBlockX() + getRandom().nextInt(7) - 3, z = getBlockZ() + getRandom().nextInt(7) - 3;
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (Math.abs(y - getBlockY()) > 3) continue;
                Capling mate = Caplings.CAPLING.get().create(level.getLevel(), reason);
                if (mate == null) break;
                mate.snapTo(x + 0.5, y, z + 0.5, getRandom().nextFloat() * 360, 0);
                if (!level.noCollision(mate) || !level.getFluidState(mate.blockPosition()).isEmpty()) continue;
                mate.finalizeSpawn(level, difficulty, reason, BAND);
                level.addFreshEntityWithPassengers(mate);
                i++;
            }
        }
        return super.finalizeSpawn(level, difficulty, reason, wild ? BAND : data);
    }

    /** Marks a Capling spawned as part of a band, so it does not bring a band of its own. */
    static final SpawnGroupData BAND = new SpawnGroupData() {};

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new FlockFlightGoal(this));
        goalSelector.addGoal(2, new FleeMonstersGoal(this));
        goalSelector.addGoal(3, new EatMushroomGoal(this));
        goalSelector.addGoal(4, new PlantSporeCapGoal(this));
        goalSelector.addGoal(5, new FollowBandGoal(this));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7) {
            @Override
            public boolean canUse() {
                return !follower && super.canUse();
            }
        });
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    List<Capling> band(double range) {
        return level().getEntitiesOfClass(Capling.class, getBoundingBox().inflate(range), c -> c != this && c.isAlive());
    }

    /** The spores are theirs: Poison does nothing to a Capling. */
    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return !effect.getEffect().is(MobEffects.POISON) && super.canBeAffected(effect);
    }

    // ---- gifts

    public static Tribe tribe() {
        return Tribe.of(Tribe.CAPLINGS);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!isAlive() || stack.is(Caplings.CAPLING_SPAWN_EGG.get())) return super.mobInteract(player, hand);
        if (stack.is(FLOWERS)) {
            if (level() instanceof ServerLevel level) {
                stack.consume(1, player);
                cheer(level);
                tribe().addReputation(player, Tribe.GIFT);
                if (player instanceof ServerPlayer sp) FirePit.award(sp, "folklore/capling_friend");
            }
            return InteractionResult.SUCCESS;
        }
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        getNavigation().stop();
        getLookControl().setLookAt(player);
        boolean refuse = tribe().hostileTo(player) || !tribe().trades(player);
        TribeDialog.open(sp, this, Component.translatable("talk.mechanical.capling." + (refuse ? "refuse" : "greet." + getRandom().nextInt(3))),
                refuse ? 0 : TribeDialog.TRADE);
        return InteractionResult.SUCCESS_SERVER;
    }

    // ---- trading: the Merchant path (as the dwarves), prices in coins

    @Override
    public void answer(ServerPlayer player, int choice) {
        if (choice != TribeDialog.CHOOSE_TRADE || tribe().hostileTo(player) || !tribe().trades(player) || getTarget() != null
                || tradingPlayer != null && tradingPlayer != player) return;
        for (MerchantOffer o : getOffers()) { // a friend pays less for what they sell
            o.setSpecialPriceDiff(0);
            if (o.getBaseCostA().is(Coins.COPPER_COIN.get())) o.addToSpecialPriceDiff(tribe().priceDiff(player, o.getBaseCostA().getCount()));
        }
        setTradingPlayer(player);
        getNavigation().stop();
        openTradingScreen(player, getDisplayName(), 1);
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(com.mechanical.Mechanical.MODID, id));
    }

    /** Only adds the offer when the item exists (an unknown id gives air). */
    private static void add(MerchantOffers out, ItemCost cost, ItemStack result, int uses) {
        if (!result.isEmpty()) out.add(new MerchantOffer(cost, result, uses, 0, 0));
    }

    /** They buy berries, mushrooms and fruit for copper, and sell mushrooms, berries and fruit (and the odd Spore Cap) for it. */
    static MerchantOffers makeOffers() {
        MerchantOffers out = new MerchantOffers();
        for (String berry : List.of("raspberries", "blueberries", "wild_strawberries", "blackberries", "cloudberries", "lingonberries"))
            add(out, new ItemCost(item(berry), 4), new ItemStack(Coins.COPPER_COIN.get()), 12);
        for (String mushroom : List.of("chanterelle", "porcini", "morel", "oyster_mushroom", "puffball"))
            add(out, new ItemCost(item(mushroom), 3), new ItemStack(Coins.COPPER_COIN.get()), 12);
        for (String fruit : List.of("crab_apple", "wild_plums", "apricots"))
            add(out, new ItemCost(item(fruit), 3), new ItemStack(Coins.COPPER_COIN.get()), 12);
        add(out, new ItemCost(Coins.COPPER_COIN.get(), 2), new ItemStack(item("chanterelle"), 4), 8);
        add(out, new ItemCost(Coins.COPPER_COIN.get(), 2), new ItemStack(item("porcini"), 4), 8);
        add(out, new ItemCost(Coins.COPPER_COIN.get(), 2), new ItemStack(item("raspberries"), 6), 8);
        add(out, new ItemCost(Coins.COPPER_COIN.get(), 2), new ItemStack(item("wild_plums"), 5), 8);
        add(out, new ItemCost(Coins.COPPER_COIN.get(), 4), new ItemStack(Caplings.SPORE_CAP_ITEM.get()), 3);
        return out;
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
        if (offers == null) offers = makeOffers();
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {}

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        playSound(SoundEvents.ALLAY_ITEM_GIVEN, 1.0F, 1.5F);
        if (tradingPlayer != null) {
            tribe().addReputation(tradingPlayer, Tribe.TRADE);
            if (tradingPlayer instanceof ServerPlayer sp) FirePit.award(sp, "folklore/capling_trade");
        }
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
        return SoundEvents.ALLAY_ITEM_GIVEN;
    }

    @Override
    public boolean isClientSide() {
        return level().isClientSide();
    }

    public boolean stillValid(Player player) {
        return tradingPlayer == player && isAlive() && distanceToSqr(player) < 8 * 8;
    }

    // ---- standing: a blow or a death costs the whole people their goodwill

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) { // whoever did it, the flock runs away together (nobody turns hostile)
            Vec3 from = source.getEntity() != null ? source.getEntity().position() : source.getSourcePosition() != null ? source.getSourcePosition() : position();
            scare(level, from);
            for (Capling c : band(FLOCK_RANGE)) if (distanceToSqr(c) <= FLOCK_RANGE * FLOCK_RANGE) c.scare(level, from);
        }
        if (hurt && source.getEntity() instanceof Player p && !p.isCreative()) {
            tribe().addReputation(p, Tribe.HIT);
        }
        return hurt;
    }

    static final double FLOCK_RANGE = 16;
    static final int FLIGHT_TICKS = 160;

    void scare(ServerLevel level, Vec3 from) {
        scare = from;
        scareUntil = level.getGameTime() + FLIGHT_TICKS;
        stopTrading();
    }

    private void stopTrading() {
        if (tradingPlayer != null) {
            tradingPlayer.closeContainer();
            tradingPlayer = null;
        }
    }

    @Override
    public void die(DamageSource source) {
        if (source.getEntity() instanceof Player p && !p.isCreative()) tribe().addReputation(p, Tribe.KILL);
        super.die(source);
    }

    /** Hearts, a hop and arms in the air for a few seconds. */
    void cheer(ServerLevel level) {
        happyTicks = HAPPY_TICKS;
        entityData.set(HAPPY, true);
        level.sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight() + 0.1, getZ(), 5, 0.2, 0.1, 0.2, 0);
        playSound(SoundEvents.ALLAY_ITEM_GIVEN, 1.0F, 1.6F);
        getJumpControl().jump();
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tradingPlayer != null) {
            if (!stillValid(tradingPlayer) || level.getGameTime() > tradeUntil || !(tradingPlayer.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu)) tradingPlayer = null;
            else {
                getNavigation().stop();
                getLookControl().setLookAt(tradingPlayer);
            }
        }
        if (tickCount % 6000 == 0 && offers != null) offers.forEach(MerchantOffer::resetUses);
        if (happyTicks > 0) {
            if (--happyTicks == 0) entityData.set(HAPPY, false);
            else if (happyTicks % 20 == 0) {
                getJumpControl().jump();
                level.sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight() + 0.1, getZ(), 1, 0.2, 0.1, 0.2, 0);
            }
        }
        if (tickCount % 40 == 0 && level.getNearestPlayer(this, 6.0) instanceof ServerPlayer sp && sp.hasLineOfSight(this)) FirePit.award(sp, "folklore/capling");
    }

    // ---- voice

    /** Which voice this one has, for good (scripts/gen_voices.py): half are girls, the boys are a gnome or an elf. */
    public String voiceName() {
        return switch (Math.floorMod(getUUID().hashCode(), 4)) {
            case 0 -> "capling_gnome";
            case 1 -> "capling_elf";
            default -> "capling_girl";
        };
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("mechanical", voiceName() + ".idle"));
    }

    @Override
    public void playAmbientSound() { // the clips are already tiny: not pitched up again
        playSound(getAmbientSound(), 0.8F, 1.0F);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ALLAY_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ALLAY_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() + 0.5F;
    }

    // ---- goals

    /** After a blow to the flock: runs away from where it came from, sowing a Spore Cap now and then on the way. */
    static final class FlockFlightGoal extends Goal {
        private final Capling mob;

        FlockFlightGoal(Capling mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return mob.scare != null && mob.level().getGameTime() < mob.scareUntil && run();
        }

        private boolean run() {
            Vec3 to = DefaultRandomPos.getPosAway(mob, 16, 7, mob.scare);
            return to != null && mob.getNavigation().moveTo(to.x, to.y, to.z, 1.5);
        }

        @Override
        public boolean canContinueToUse() {
            return mob.level().getGameTime() < mob.scareUntil;
        }

        @Override
        public void tick() {
            if (mob.getNavigation().isDone()) run();
            ServerLevel level = (ServerLevel) mob.level();
            if (mob.getRandom().nextInt(30) != 0 || Caplings.sporeCapsNear(level, mob.blockPosition()) >= Caplings.PLANT_MAX) return;
            BlockPos p = mob.blockPosition();
            BlockState cap = Caplings.SPORE_CAP.get().defaultBlockState();
            if (level.isEmptyBlock(p) && cap.canSurvive(level, p)) {
                level.setBlock(p, cap, Block.UPDATE_ALL);
                mob.playSound(SoundEvents.GRASS_PLACE, 0.8F, 1.3F);
            }
        }

        @Override
        public void stop() {
            mob.scare = null;
            mob.getNavigation().stop();
        }
    }

    /** Keeps away from monsters (its own small version: runs straight away from the nearest one). */
    static final class FleeMonstersGoal extends Goal {
        private static final double RANGE = 8;
        private final Capling mob;
        private LivingEntity threat;

        FleeMonstersGoal(Capling mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (mob.getRandom().nextInt(2) != 0) return false; // not tickCount % n: the goal selector only asks on every second tick, so a fixed parity could never match
            threat = mob.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(RANGE), e -> e.isAlive() && FleeThreatGoal.isHostile(e))
                    .stream().min((a, b) -> Double.compare(a.distanceToSqr(mob), b.distanceToSqr(mob))).orElse(null);
            return threat != null && run();
        }

        private boolean run() {
            Vec3 to = DefaultRandomPos.getPosAway(mob, 14, 7, threat.position());
            return to != null && mob.getNavigation().moveTo(to.x, to.y, to.z, 1.5);
        }

        @Override
        public boolean canContinueToUse() {
            return !mob.getNavigation().isDone() && threat != null && threat.isAlive() && mob.distanceToSqr(threat) < (RANGE + 4) * (RANGE + 4);
        }

        @Override
        public void stop() {
            threat = null;
        }
    }

    /** Walks to a wild mushroom nearby, picks it and eats it; every other meal it sows the same kind again a few steps away. */
    static final class EatMushroomGoal extends Goal {
        private static final int RANGE = 10, REPLANT_ONE_IN = 2;
        private final Capling mob;
        private BlockPos target;
        private int ticks;

        EatMushroomGoal(Capling mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (mob.getRandom().nextInt(30) != 0 || mob.happy()) return false;
            double best = Double.MAX_VALUE;
            target = null;
            for (BlockPos p : BlockPos.betweenClosed(mob.blockPosition().offset(-RANGE, -3, -RANGE), mob.blockPosition().offset(RANGE, 3, RANGE))) {
                double d = p.distSqr(mob.blockPosition());
                if (d < best && Caplings.edible(mob.level().getBlockState(p))) {
                    best = d;
                    target = p.immutable();
                }
            }
            return target != null;
        }

        @Override
        public void start() {
            ticks = 0;
            mob.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && ticks < 200 && Caplings.edible(mob.level().getBlockState(target));
        }

        @Override
        public void tick() {
            ticks++;
            mob.getLookControl().setLookAt(target.getX() + 0.5, target.getY() + 0.2, target.getZ() + 0.5);
            if (mob.distanceToSqr(Vec3.atCenterOf(target)) > 2.25) {
                if (mob.getNavigation().isDone()) mob.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.0);
                return;
            }
            ServerLevel level = (ServerLevel) mob.level();
            BlockState eaten = level.getBlockState(target).getBlock().defaultBlockState();
            level.removeBlock(target, false);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX() + 0.5, target.getY() + 0.4, target.getZ() + 0.5, 4, 0.15, 0.1, 0.15, 0);
            if (mob.getRandom().nextInt(REPLANT_ONE_IN) == 0) replant(level, eaten);
            mob.playSound(SoundEvents.GENERIC_EAT.value(), 0.8F, 1.6F);
            mob.heal(2.0F);
            mob.ate = true;
            if (level.getNearestPlayer(mob, 10.0) instanceof ServerPlayer sp) FirePit.award(sp, "folklore/capling_eat");
            target = null;
        }

        /** Sows the same kind of mushroom a few steps away, so a band never picks a wood clean. */
        private void replant(ServerLevel level, BlockState mushroom) {
            for (int i = 0; i < 12; i++) {
                BlockPos p = target.offset(mob.getRandom().nextInt(7) - 3, mob.getRandom().nextInt(3) - 1, mob.getRandom().nextInt(7) - 3);
                if (p.equals(target) || !level.isEmptyBlock(p) || !mushroom.canSurvive(level, p)) continue;
                level.setBlock(p, mushroom, Block.UPDATE_ALL);
                level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, p.getX() + 0.5, p.getY() + 0.3, p.getZ() + 0.5, 6, 0.2, 0.1, 0.2, 0);
                return;
            }
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
        }
    }

    /** Sows a Spore Cap on bare ground nearby, after a meal or now and then, if few grow round here already. */
    static final class PlantSporeCapGoal extends Goal {
        private final Capling mob;
        private BlockPos spot;
        private int ticks;

        PlantSporeCapGoal(Capling mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!(mob.ate || mob.getRandom().nextInt(600) == 0) || mob.happy()) return false;
            ServerLevel level = (ServerLevel) mob.level();
            if (Caplings.sporeCapsNear(level, mob.blockPosition()) >= Caplings.PLANT_MAX) {
                mob.ate = false;
                return false;
            }
            BlockState cap = Caplings.SPORE_CAP.get().defaultBlockState();
            for (int i = 0; i < 10; i++) {
                BlockPos p = mob.blockPosition().offset(mob.getRandom().nextInt(9) - 4, mob.getRandom().nextInt(3) - 1, mob.getRandom().nextInt(9) - 4);
                if (level.isEmptyBlock(p) && cap.canSurvive(level, p)) {
                    spot = p;
                    return true;
                }
            }
            return false;
        }

        @Override
        public void start() {
            ticks = 0;
            mob.getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0.9);
        }

        @Override
        public boolean canContinueToUse() {
            return spot != null && ticks < 160 && mob.level().isEmptyBlock(spot);
        }

        @Override
        public void tick() {
            ticks++;
            mob.getLookControl().setLookAt(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
            if (mob.distanceToSqr(Vec3.atCenterOf(spot)) > 2.25) {
                if (mob.getNavigation().isDone()) mob.getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0.9);
                return;
            }
            ServerLevel level = (ServerLevel) mob.level();
            level.setBlock(spot, Caplings.SPORE_CAP.get().defaultBlockState(), Block.UPDATE_ALL);
            level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, spot.getX() + 0.5, spot.getY() + 0.3, spot.getZ() + 0.5, 8, 0.2, 0.1, 0.2, 0);
            mob.playSound(SoundEvents.GRASS_PLACE, 0.8F, 1.3F);
            mob.ate = false;
            spot = null;
        }

        @Override
        public void stop() {
            mob.ate = false;
            spot = null;
            mob.getNavigation().stop();
        }
    }

    /** A band keeps together: the leader roams (the lowest id among those near takes over), the rest follow. */
    static final class FollowBandGoal extends Goal {
        private static final double FAR = 6, NEAR = 3, SEARCH = 32;
        private final Capling mob;
        private Capling leader;

        FollowBandGoal(Capling mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (mob.getRandom().nextInt(10) != 0) return false;
            // the lowest id among those near leads; alone, a Capling leads itself
            leader = mob.band(SEARCH).stream().min(java.util.Comparator.comparingInt(Capling::getId)).filter(c -> c.getId() < mob.getId()).orElse(null);
            mob.follower = leader != null;
            return leader != null && mob.distanceTo(leader) > FAR;
        }

        @Override
        public void start() {
            mob.getNavigation().moveTo(leader, 0.9);
        }

        @Override
        public boolean canContinueToUse() {
            return leader.isAlive() && mob.distanceTo(leader) > NEAR && !mob.getNavigation().isDone();
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
            leader = null;
        }
    }
}
