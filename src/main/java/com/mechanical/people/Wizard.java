package com.mechanical.people;

import java.util.EnumSet;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import com.mechanical.Coins;
import com.mechanical.clan.Clans;
import com.mechanical.worldgen.Waystones;
import net.minecraft.world.phys.Vec3;

/**
 * A Wizard of the Wizard Order ({@link Tribe#WIZARDS}): a lone wanderer in a long robe, pointed hat and beard, a staff with a
 * glowing orb in his hand. He goes where he likes and burns monsters he sees with fireballs (a short wind-up with the staff
 * raised, then a cooldown); the fire does not catch on blocks. He can be hurt, and monsters hunt him (MonstersHuntPeople).
 * Six robe colours, chosen at spawn and saved. Boxes and skins: scripts/gen_wizards.py. Trade, home teleport and the Order's quest line (WizardGoods).
 */
public class Wizard extends PathfinderMob implements TribeDialog.Talker, Merchant {
    /** Robe colours, in the order of scripts/gen_wizards.py VARIANTS. */
    public static final String[] VARIANTS = {"grey", "white", "blue", "brown", "red", "green"};
    /** Ticks of the casting pose; the fireball leaves the staff when this many are left. */
    public static final int CAST_TICKS = 22, FIRE_AT = 8, RANGE = 20, REACH = 12;

    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(Wizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CASTING = SynchedEntityData.defineId(Wizard.class, EntityDataSerializers.INT);

    /** Ticks between two rides home for one player. */
    public static final long HOME_COOLDOWN = 12000;

    /** A town's resident Wizard: the spot he keeps to and the town he serves (null for a wanderer). */
    private BlockPos hall;
    private UUID town;

    private int cooldown;
    private MerchantOffers offers;
    private Player tradingPlayer;
    private long tradeUntil, restockDay = -1;
    private int metTick = -1000;

    public Wizard(EntityType<? extends Wizard> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 30.0).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    public int variant() {
        return Mth.clamp(entityData.get(VARIANT), 0, VARIANTS.length - 1);
    }

    public void setVariant(int v) {
        entityData.set(VARIANT, Mth.clamp(v, 0, VARIANTS.length - 1));
    }

    /** Ticks left of the casting pose, 0 when at ease. */
    public int casting() {
        return entityData.get(CASTING);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0).define(CASTING, 0);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, SpawnGroupData data) {
        setVariant(random.nextInt(VARIANTS.length));
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Variant", variant());
        if (hall != null) output.putLong("hall", hall.asLong());
        if (town != null) output.putString("town", town.toString());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setVariant(input.getIntOr("Variant", 0));
        input.getLong("hall").ifPresent(p -> settle(BlockPos.of(p)));
        input.getString("town").ifPresent(t -> town = UUID.fromString(t));
    }

    /** Makes him a town's resident: he keeps within {@link #REACH} of {@code hall}. */
    public void settle(BlockPos hall) {
        this.hall = hall.immutable();
        setHomeTo(this.hall, REACH);
    }

    public boolean isTownWizard() {
        return hall != null;
    }

    /** The town he serves: the one he stands in, found once and kept. */
    UUID townId() {
        if (town == null && hall != null && level() instanceof ServerLevel level) {
            Tribe t = com.mechanical.village.Towns.tribeAt(level, hall);
            if (t != null) town = t.id;
        }
        return town;
    }

    void setTown(UUID id) {
        town = id;
    }

    BlockPos hall() {
        return hall;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new KeepAwayGoal(this, () -> casting() == 0 && tradingPlayer == null));
        goalSelector.addGoal(2, new FireGoal());
        goalSelector.addGoal(3, new CloseInGoal());
        goalSelector.addGoal(4, new net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal(this, 0.6));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6) {
            @Override
            public boolean canUse() {
                return tradingPlayer == null && super.canUse();
            }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Wizard.class, com.mechanical.village.TownGuard.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 5, true, false, (t, l) -> com.mechanical.village.TownAlarm.isFoe(t)));
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    /** Where the orb on the staff is: in front of his right hand, or far out ahead with the staff raised to cast (gen_wizards.py). */
    public Vec3 orbPos() {
        double yaw = yBodyRot * Mth.DEG_TO_RAD;
        boolean cast = casting() > 0;
        double right = cast ? 0.15 : 0.33, ahead = cast ? 1.7 : 0.46, up = cast ? 2.17 : 2.22;
        return position().add(-Math.cos(yaw) * right - Math.sin(yaw) * ahead, up, -Math.sin(yaw) * right + Math.cos(yaw) * ahead);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (cooldown > 0) cooldown--;
        if (getTarget() != null && (!getTarget().isAlive() || distanceToSqr(getTarget()) > 64 * 64)) setTarget(null);
        if (tradingPlayer != null) {
            if (!stillValid(tradingPlayer) || level.getGameTime() > tradeUntil || !(tradingPlayer.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu)) tradingPlayer = null;
            else {
                getNavigation().stop();
                getLookControl().setLookAt(tradingPlayer);
            }
        }
        long day = level.getOverworldClockTime() / 24000;
        if (day != restockDay) {
            restockDay = day;
            if (offers != null) offers.forEach(MerchantOffer::resetUses);
        }
        int cast = casting();
        if (cast > 0) entityData.set(CASTING, cast - 1);
        // a player who sees him: advancement
        if (tickCount % 20 == 0 && tickCount - metTick > 100)
            for (ServerPlayer p : level.getPlayers(pl -> pl.distanceToSqr(this) < 144 && pl.hasLineOfSight(this))) {
                com.mechanical.FirePit.award(p, "folklore/wizard");
                metTick = tickCount;
            }
        if (tickCount % 6 == 0) { // the orb's glow
            Vec3 o = orbPos();
            level.sendParticles(ParticleTypes.END_ROD, o.x, o.y, o.z, 1, 0.05, 0.05, 0.05, 0.005);
        }
    }

    /** The bolt: a small fireball that burns what it hits but never sets a block alight. */
    private static final class Bolt extends SmallFireball {
        Bolt(Level level, LivingEntity owner, Vec3 movement) {
            super(level, owner, movement);
        }

        @Override
        protected void onHitBlock(BlockHitResult hit) {}
    }

    private void fire(ServerLevel level, LivingEntity target) {
        Vec3 from = distanceTo(target) < 4 ? getEyePosition() : orbPos(); // the raised orb would overshoot a close foe
        Vec3 d = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(from).normalize();
        Bolt bolt = new Bolt(level, this, d);
        bolt.setPos(from.add(d.scale(0.6)));
        level.addFreshEntity(bolt);
        playSound(SoundEvents.BLAZE_SHOOT, 1.0F, 1.2F);
        level.sendParticles(ParticleTypes.FLAME, from.x, from.y, from.z, 8, 0.15, 0.15, 0.15, 0.02);
    }

    /** Goes after a foe that is out of range or out of sight, home or no home. */
    private final class CloseInGoal extends Goal {
        CloseInGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = getTarget();
            return t != null && t.isAlive() && tradingPlayer == null && (distanceTo(t) > RANGE - 4 || !hasLineOfSight(t));
        }

        @Override
        public void tick() {
            if (getTarget() != null && getNavigation().isDone()) getNavigation().moveTo(getTarget(), 1.1);
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    /** Raises the staff, then throws a fireball at the nearest monster in sight, and rests a while. */
    private final class FireGoal extends Goal {
        FireGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = getTarget();
            if (t == null || !t.isAlive() || cooldown > 0) return false;
            double d = distanceTo(t);
            return d <= RANGE && hasLineOfSight(t);
        }

        @Override
        public boolean canContinueToUse() {
            return casting() > 0 && getTarget() != null && getTarget().isAlive();
        }

        @Override
        public void start() {
            getNavigation().stop();
            entityData.set(CASTING, CAST_TICKS);
            playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 1.0F, 1.3F);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity t = getTarget();
            if (t == null) return;
            getLookControl().setLookAt(t, 40, 40);
            if (casting() == FIRE_AT && level() instanceof ServerLevel sl) {
                fire(sl, t);
                cooldown = 50 + random.nextInt(30);
            }
        }

        @Override
        public void stop() {
            entityData.set(CASTING, 0);
        }
    }

    // ---- talk, trade and the way home

    private Tribe order() {
        return Tribe.of(Tribe.WIZARDS);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isAlive() || player.getItemInHand(hand).is(Wizards.WIZARD_SPAWN_EGG.get())) return super.mobInteract(player, hand);
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.CONSUME;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        getNavigation().stop();
        getLookControl().setLookAt(player);
        ambientSoundTime = -1200; // no muttering over his own words
        boolean refuse = getTarget() != null || order().hostileTo(player);
        if (refuse && getClass() != Wizard.class) playSound(SoundEvents.VILLAGER_NO, 1.0F, getVoicePitch());
        if (!refuse) com.mechanical.FirePit.award(sp, "folklore/wizard_talk");
        TribeDialog.open(sp, this, refuse ? Component.translatable("talk.mechanical.wizard.refuse")
                : NpcTalk.join(NpcTalk.mood("wizard", order().reputation(sp)), Component.translatable("talk.mechanical.wizard.greet." + getRandom().nextInt(3)),
                        OakQuests.questWords(OakQuests.Line.WIZARDS, sp),
                        // the one met out in the wild points the way to those who know more
                        isTownWizard() ? Component.empty() : Component.translatable("talk.mechanical.wizard.seek_town")),
                refuse ? 0 : TribeDialog.TRADE | TribeDialog.QUEST | TribeDialog.TELEPORT | (isTownWizard() ? TribeDialog.GUILD : 0));
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    public void answer(ServerPlayer player, int choice) {
        if (getTarget() != null || order().hostileTo(player)) return;
        if (choice == TribeDialog.CHOOSE_TRADE) {
            if (tradingPlayer != null && tradingPlayer != player) return;
            setTradingPlayer(player);
            getNavigation().stop();
            openTradingScreen(player, getDisplayName(), 1);
        } else if (choice == TribeDialog.CHOOSE_QUEST) OakQuests.open(player, this);
        else if (choice == TribeDialog.CHOOSE_TELEPORT) home(player);
        else if (choice == TribeDialog.CHOOSE_GUILD) TribeDialog.open(player, this, Component.translatable(guildWords(player)), 0);
    }

    /** The Mage Guild button: a member is welcome; the Order's last task (or a tribe that has done it) sends the player to the
     * Guild Master in the capital; anyone else is not worthy. */
    static String guildWords(Player player) {
        if (Wizards.guildMember(player)) return "talk.mechanical.wizard.guild.member";
        return OakQuests.of(OakQuests.Line.WIZARDS, player).stage() >= WizardGoods.QUESTS.size() - 1 ? "talk.mechanical.wizard.guild.capital"
                : "talk.mechanical.wizard.not_worthy";
    }

    /** Takes {@code player} to his tribe's land (a waystone by its Fire Pit), once in {@link #HOME_COOLDOWN} ticks. */
    void home(ServerPlayer player) {
        long now = level().getGameTime(), ready = player.getData(Wizards.HOME_READY);
        if (now < ready) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.wizard.cooldown", (ready - now + 1199) / 1200));
            return;
        }
        GlobalPos home = Clans.homeOf(player);
        ServerLevel there = home == null ? null : player.level().getServer().getLevel(home.dimension());
        if (there == null) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.wizard.no_home"));
            return;
        }
        if (!WardCurse.mayGoTo(player, there, home.pos().getX() + 4, home.pos().getZ() + 4)) {
            TribeDialog.open(player, this, Component.translatable("talk.mechanical.wizard.no_lantern"), 0);
            return;
        }
        if (Waystones.teleport(player, there, home.pos().getX() + 4, home.pos().getZ() + 4, Direction.SOUTH) == null) {
            player.sendOverlayMessage(Component.translatable("block.mechanical.waystone.no_room"));
            return;
        }
        player.setData(Wizards.HOME_READY, now + HOME_COOLDOWN);
        order().addReputation(player, Tribe.TRADE);
        com.mechanical.FirePit.award(player, "folklore/wizard_home");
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
        if (offers == null) offers = sells();
        return offers;
    }

    /** What he sells and buys (prices: WizardGoods). */
    static MerchantOffers sells() {
        return WizardGoods.offers();
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {}

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        ambientSoundTime = -getAmbientSoundInterval();
        playSound(SoundEvents.VILLAGER_YES, 1.0F, getVoicePitch());
        if (tradingPlayer != null) order().addReputation(tradingPlayer, Tribe.TRADE);
        if (tradingPlayer instanceof ServerPlayer sp && !offer.getCostA().is(Coins.GOLD_COIN.get())) com.mechanical.FirePit.award(sp, "folklore/wizard_sale");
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
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof Player p && !p.isCreative()) order().addReputation(p, Tribe.HIT);
        if (tradingPlayer != null && source.getEntity() == tradingPlayer) {
            tradingPlayer.closeContainer();
            tradingPlayer = null;
        }
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (source.getEntity() instanceof Player p && !p.isCreative()) order().addReputation(p, Tribe.KILL);
        if (hall != null && townId() != null && level() instanceof ServerLevel level) Wizards.Seat.get(level).vacate(town, hall, level);
    }

    // ---- his voice: low and grumbling

    @Override
    protected SoundEvent getAmbientSound() {
        return getClass() != Wizard.class ? SoundEvents.VILLAGER_AMBIENT
                : SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("mechanical", "wizard.idle"));
    }

    @Override
    public void playAmbientSound() {
        if (getClass() == Wizard.class) playSound(getAmbientSound(), 1.0F, 1.0F); // his own recorded voice, not pitched down
        else super.playAmbientSound();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 300;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WITCH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITCH_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.55F; // an old man's deep voice; 0.7 still sounded like a witch
    }
}
