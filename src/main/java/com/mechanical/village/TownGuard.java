package com.mechanical.village;

import java.util.Comparator;
import java.util.List;

import com.mechanical.people.Tribe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import com.mechanical.wildlife.night.MushroomMan;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A town guard (docs/villages-plan.md phase 2): a villager in a kettle helmet and the town's tabard, with a sword or a bow.
 * Walks the streets round his post and fights the monsters and predators that come in: bow (on the wall, crossbow) for a foe
 * far off, sword (at the gate, spear) for one close by, Mushroom Men only ever shot (they burst). Guards share out their foes ({@link #bestFoe})
 * and while one holds a foe at arm's length the others shoot it ({@link #arm}). He goes for any player the town has turned hostile to (standing -40, {@link Tribe#HOSTILE}) or who hits him. His town is the
 * one he stands in when he first looks (Towns), kept from then on.
 */
public class TownGuard extends PathfinderMob implements RangedAttackMob, Npc {
    /** How far from his post a guard walks. */
    static final int BEAT = 48;
    /**
     * What a guard does: WATCH walks the streets round his post; SENTRY stands at a gate with spear and shield, facing out,
     * and goes back to his spot after a fight; WALL walks the wall walk to and fro between two ends with a crossbow.
     */
    public enum Duty { WATCH, SENTRY, WALL }

    /** A foe nearer than DRAW is met with the blade; one farther off than SHOOT with the bow again. */
    private static final double DRAW = 4, SHOOT = 8;

    private BlockPos post, end;
    private Duty duty = Duty.WATCH;
    /** Which way a sentry faces (yaw), outward through his gate. */
    private float facing;
    java.util.UUID town;
    private int greeted = -100000;
    /** A reserve called out by the alarm leaves at this game time; 0 for the standing watch. */
    long until;

    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> ARMS =
            net.minecraft.network.syncher.SynchedEntityData.defineId(TownGuard.class, net.minecraft.network.syncher.EntityDataSerializers.INT);

    /** His town's arms, once known (for his colours): null before. */
    public Heraldry arms() {
        return Heraldry.unpack(entityData.get(ARMS));
    }

    public TownGuard(EntityType<? extends TownGuard> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        getNavigation().setRequiredPathLength(Households.PATH_LENGTH); // his post may be across the town
        getNavigation().setCanOpenDoors(true);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ARMS, -1);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.ARMOR, 4).add(Attributes.FOLLOW_RANGE, 32);
    }

    /** A post to guard round, and the bow (or else a sword). */
    public void setup(BlockPos post, boolean bowman) {
        this.post = post.immutable();
        setHomeTo(this.post, BEAT);
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(bowman ? Items.BOW : Items.IRON_SWORD));
        setDropChance(EquipmentSlot.MAINHAND, 0);
    }

    /**
     * A sentry at a gate: spear in hand, a shield bearing the town's arms, standing on {@code post} facing {@code facing}.
     */
    public void setupSentry(BlockPos post, float facing, Heraldry arms) {
        this.post = post.immutable();
        this.facing = facing;
        duty = Duty.SENTRY;
        entityData.set(ARMS, arms.pack());
        setHomeTo(this.post, 12);
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SPEAR));
        setItemSlot(EquipmentSlot.OFFHAND, shield(arms));
        setDropChance(EquipmentSlot.MAINHAND, 0);
        setDropChance(EquipmentSlot.OFFHAND, 0);
        snapTo(getX(), getY(), getZ(), facing, 0);
    }

    /** A crossbowman on the wall walk, pacing between {@code a} and {@code b}. */
    public void setupWall(BlockPos a, BlockPos b) {
        post = a.immutable();
        end = b.immutable();
        duty = Duty.WALL;
        BlockPos mid = new BlockPos((a.getX() + b.getX()) / 2, a.getY(), (a.getZ() + b.getZ()) / 2);
        setHomeTo(mid, (int) Math.ceil(Math.sqrt(a.distSqr(b)) / 2) + 2);
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        setDropChance(EquipmentSlot.MAINHAND, 0);
    }

    /** A shield painted with the town's arms. */
    private ItemStack shield(Heraldry arms) {
        ItemStack shield = new ItemStack(Items.SHIELD);
        shield.set(net.minecraft.core.component.DataComponents.BASE_COLOR, arms.field());
        shield.set(net.minecraft.core.component.DataComponents.BANNER_PATTERNS, arms.layers(level().registryAccess()));
        return shield;
    }

    public Duty duty() {
        return duty;
    }

    boolean bowman() {
        return isHolding(s -> s.getItem() instanceof BowItem);
    }

    boolean ranged() {
        return bowman() || crossbowman();
    }

    boolean crossbowman() {
        return isHolding(s -> s.getItem() instanceof net.minecraft.world.item.CrossbowItem);
    }

    /** The people he serves: the town he stands in when first asked. */
    public Tribe town() {
        if (town == null && level() instanceof ServerLevel level) {
            Tribe t = Towns.tribeAt(level, blockPosition());
            if (t != null) town = t.id;
        }
        return town == null ? null : Tribe.of(town);
    }

    /** A player the town is hostile to, inside its walls, warned off and still there after the warning's grace. */
    private boolean hostileTo(Player player) {
        if (player.isCreative() || player.isSpectator() || !(level() instanceof ServerLevel level)) return false;
        Tribe t = town();
        if (t == null || !t.hostileTo(player)) return false;
        Tribe there = Towns.tribeAt(level, player.blockPosition());
        return there != null && there.id.equals(t.id) && Towns.warnedOff(level, player, t);
    }

    void reserve(long until) {
        this.until = until;
    }

    /**
     * Whether a call for help at {@code at} may take him from his post: a sentry only while another free sentry stays at his
     * gate (each gate keeps a man), a man on the wall only for a foe in reach of his crossbow from up there.
     */
    boolean mayLeave(BlockPos at) {
        if (isSleeping() || post == null) return !isSleeping();
        return switch (duty) {
            case WATCH -> true;
            case WALL -> at.closerThan(blockPosition(), 28);
            case SENTRY -> !level().getEntitiesOfClass(TownGuard.class, new AABB(post).inflate(8, 3, 8),
                    g -> g != this && g.isAlive() && g.duty == Duty.SENTRY && g.getTarget() == null && !g.isSleeping()).isEmpty();
        };
    }

    /** With a foe he follows it past his beat (vanilla's fighting stops at the edge of it); back to his post after. */
    @Override
    public boolean isWithinHome(BlockPos pos) {
        return getTarget() != null && getTarget().isAlive() || super.isWithinHome(pos);
    }

    /** Free to keep his post (a town's watchman is not while he walks to it or lies abed). */
    protected boolean free() {
        return true;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new net.minecraft.world.entity.ai.goal.OpenDoorGoal(this, true));
        goalSelector.addGoal(1, new com.mechanical.people.KeepAwayGoal(this, () -> ranged() && duty != Duty.WALL
                && (getTarget() instanceof MushroomMan || held(getTarget()))) {
            @Override
            public boolean canContinueToUse() {
                return ranged() && super.canContinueToUse(); // the blade is out: he stands and fights
            }
        });
        goalSelector.addGoal(2, new RangedBowAttackGoal<>(this, 1.0, 20, 15.0F) {
            @Override
            public boolean canUse() {
                return bowman() && super.canUse();
            }
        });
        goalSelector.addGoal(2, new CrossbowGoal());
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.15, true) {
            @Override
            public boolean canUse() {
                return !ranged() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !ranged() && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(2, new StandGuardGoal());
        goalSelector.addGoal(2, new PaceWallGoal());
        goalSelector.addGoal(3, new MoveTowardsRestrictionGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                return free() && super.canUse();
            }
        });
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.55) {
            @Override
            public boolean canUse() {
                return duty == Duty.WATCH && free() && super.canUse();
            }
        });
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, TownGuard.class, com.mechanical.people.Wizard.class) {
            @Override
            protected void alertOther(Mob other, LivingEntity by) {
                if (!(other instanceof TownGuard g) || g.mayLeave(blockPosition())) super.alertOther(other, by);
            }
        }.setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true, (t, l) -> hostileTo((Player) t)));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, 5, true, false, null) {
            @Override
            protected void findTarget() {
                target = bestFoe();
            }
        });
    }

    /** The guards near by, himself not counted. */
    private List<TownGuard> mates() {
        return level().getEntitiesOfClass(TownGuard.class, getBoundingBox().inflate(32), g -> g != this && g.isAlive());
    }

    /**
     * The monster or predator to go for now, or null: one he sees, or (on the street watch) one a mate sees and fights.
     * Sentries only meet what comes near their gate.
     */
    private Mob bestFoe() {
        List<TownGuard> mates = mates();
        return level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(getAttributeValue(Attributes.FOLLOW_RANGE)),
                m -> m.isAlive() && TownAlarm.isFoe(m) && canAttack(m) && (duty != Duty.SENTRY || distanceToSqr(m) < 14 * 14)
                        && (getSensing().hasLineOfSight(m) || duty == Duty.WATCH
                                && mates.stream().anyMatch(g -> g.getTarget() == m && g.getSensing().hasLineOfSight(m))))
                .stream().min(Comparator.comparingDouble(m -> reluctance(m, mates))).orElse(null);
    }

    /** Lowest for the foe to take first: the nearest, sooner if it is after somebody, later for each mate already on it. */
    private double reluctance(LivingEntity foe, List<TownGuard> mates) {
        LivingEntity prey = foe instanceof Mob m ? m.getTarget() : null;
        double out = distanceTo(foe);
        if (getLastHurtByMob() == foe || prey instanceof Player || prey != null && TownAlarm.people(prey)) out -= 4;
        for (TownGuard g : mates) if (g.getTarget() == foe) out += 4;
        return out;
    }

    /** A mate has this foe at arm's length. */
    private boolean held(LivingEntity foe) {
        return foe != null && mates().stream().anyMatch(g -> !g.ranged() && g.getTarget() == foe && g.distanceToSqr(foe) < DRAW * DRAW);
    }

    /**
     * Takes the weapon that fits the foe: the blade close by, the bow farther off. The bow stays out for a Mushroom Man, for what is
     * above or below him, and for a foe a mate holds that is not after him. With no foe, gate and wall guards take up their own.
     */
    private void arm() {
        LivingEntity t = getTarget();
        boolean shoot;
        if (t == null) shoot = duty == Duty.WALL || duty == Duty.WATCH && ranged();
        else if (t instanceof MushroomMan || Math.abs(t.getY() - getY()) > 2.5) shoot = true;
        else if (!ranged()) shoot = distanceTo(t) > SHOOT;
        else shoot = distanceTo(t) > DRAW || !(t instanceof Mob m && m.getTarget() == this) && held(t);
        if (shoot != ranged()) setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(shoot ? duty == Duty.WALL ? Items.CROSSBOW : Items.BOW
                : duty == Duty.SENTRY ? Items.IRON_SPEAR : Items.IRON_SWORD));
    }

    @Override
    public void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (getTarget() != null && (!getTarget().isAlive() || distanceToSqr(getTarget()) > TownAlarm.CALLS * TownAlarm.CALLS)) setTarget(null);
        long now = level.getGameTime();
        if (until > 0 && now > until && (getTarget() == null || now > until + 1200)) { // a reserve's alarm is over: back in, and gone
            if (post == null || distanceToSqr(Vec3.atCenterOf(post)) < 9 || now > until + 2400 || !level.hasNearbyAlivePlayer(getX(), getY(), getZ(), 24)) {
                discard();
                return;
            }
            setTarget(null);
            if (getNavigation().isDone()) getNavigation().moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0.8);
        }
        if (entityData.get(ARMS) < 0 && tickCount % 40 == 7) { // wear the town's colours once its arms are known
            Tribe t = town();
            if (t != null) entityData.set(ARMS, Heraldry.of(t.id).pack());
        }
        // a player who is no longer hostile (standing mended, or a quest) is let go
        if (getTarget() instanceof Player p && getLastHurtByMob() != p && !hostileTo(p)) setTarget(null);
        if ((tickCount + getId()) % 10 == 0 && getTarget() != null) { // a foe that has come closer, or presses somebody harder
            Mob foe = bestFoe();
            if (foe != null && foe != getTarget()) {
                List<TownGuard> mates = mates();
                if (reluctance(foe, mates) < reluctance(getTarget(), mates) - 2) setTarget(foe); // not to and fro between two alike
            }
        }
        if ((tickCount + getId()) % 5 == 0) arm();
        // a guard turns to greet the bearer of a Town Signet passing close by, now and then
        if (tickCount % 20 == 0 && getTarget() == null) {
            Player near = level.getNearestPlayer(this, 5);
            if (near != null && TownFolk.wears(near, MayorQuests.TOWN_SIGNET.get(), com.mechanical.equipment.Accessory.RING_1, com.mechanical.equipment.Accessory.RING_2)) {
                getLookControl().setLookAt(near, 30, 30);
                getNavigation().stop();
                if (tickCount - greeted > 1200) {
                    greeted = tickCount;
                    playSound(SoundEvents.VILLAGER_YES, 1.0F, 0.9F);
                }
            }
        }
    }

    /** A sentry goes back to his spot and stands still there, facing out through the gate. */
    class StandGuardGoal extends net.minecraft.world.entity.ai.goal.Goal {
        private int nudge;

        StandGuardGoal() {
            setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return duty == Duty.SENTRY && post != null && getTarget() == null && free();
        }

        @Override
        public void tick() {
            // across the ground only: a post a step off the floor he stands on (a gate passage's paving, sand laid over it) is still reached,
            // and he turns out through his gate instead of walking at it for ever with his face wherever the last step left it
            double dx = getX() - post.getX() - 0.5, dz = getZ() - post.getZ() - 0.5, d = dx * dx + dz * dz;
            boolean level = Math.abs(getY() - post.getY()) <= 1.5;
            if (d > 2.25 || !level) {
                nudge = 0;
                if (getNavigation().isDone()) getNavigation().moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0.6);
                return;
            }
            getNavigation().stop();
            // a step from it (vanilla's path calls itself done a block short, or a door or a slab is in the way): straight onto it,
            // and if that gets nowhere set down on it; facing out meanwhile, never left turned to the wall the last step faced
            if (d > 0.36 && ++nudge < 60) getMoveControl().setWantedPosition(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0.5);
            else if (d > 0.36) {
                teleportTo(post.getX() + 0.5, Math.max(getY(), post.getY()), post.getZ() + 0.5);
                nudge = 0;
            }
            setYRot(facing);
            setYHeadRot(facing);
            yBodyRot = facing;
            float rad = facing * (float) (Math.PI / 180);
            getLookControl().setLookAt(getX() - Math.sin(rad) * 8, getEyeY(), getZ() + Math.cos(rad) * 8);
        }
    }

    /** A wall guard walks the wall walk from one end to the other, pausing at each to look out over the land. */
    class PaceWallGoal extends net.minecraft.world.entity.ai.goal.Goal {
        private boolean toEnd = true;
        private int pause;

        PaceWallGoal() {
            setFlags(java.util.EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return duty == Duty.WALL && post != null && end != null && getTarget() == null && free();
        }

        @Override
        public void tick() {
            BlockPos goal = toEnd ? end : post;
            if (distanceToSqr(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5) > 2.0) {
                if (getNavigation().isDone()) getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 0.45);
                return;
            }
            getNavigation().stop();
            if (++pause > 60 + getRandom().nextInt(60)) {
                pause = 0;
                toEnd = !toEnd;
            }
        }
    }

    /** The crossbow: wound (with its sound and pose), loosed at a target in sight, wound again. */
    class CrossbowGoal extends net.minecraft.world.entity.ai.goal.Goal {
        private int ticks, cooldown;
        private boolean loaded;

        CrossbowGoal() {
            setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = getTarget();
            return crossbowman() && t != null && t.isAlive() && distanceToSqr(t) < 28 * 28;
        }

        @Override
        public void stop() {
            if (isUsingItem()) stopUsingItem();
            setAggressive(false);
            ticks = 0;
        }

        @Override
        public void tick() {
            LivingEntity t = getTarget();
            if (t == null) return;
            getNavigation().stop();
            getLookControl().setLookAt(t, 30, 30);
            setAggressive(true);
            if (cooldown > 0) {
                cooldown--;
                return;
            }
            if (!loaded) {
                if (!isUsingItem()) {
                    startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
                    playSound(SoundEvents.CROSSBOW_LOADING_START.value(), 0.8F, 1.0F);
                }
                if (++ticks >= 25) {
                    stopUsingItem();
                    playSound(SoundEvents.CROSSBOW_LOADING_END.value(), 0.8F, 1.0F);
                    loaded = true;
                    ticks = 0;
                }
            } else if (getSensing().hasLineOfSight(t)) {
                performRangedAttack(t, 1.0F);
                loaded = false;
                cooldown = 15;
            }
        }
    }

    /** His arrow or bolt: it flies past townsfolk, mates and players in the way. */
    private AbstractArrow arrow(LivingEntity target, ItemStack item, float power, ItemStack bow) {
        AbstractArrow arrow = new Arrow(level(), this, item, bow) {
            @Override
            protected boolean canHitEntity(Entity e) {
                return super.canHitEntity(e) && (e == target || !(e instanceof Player) && !(e instanceof LivingEntity l && TownAlarm.people(l)));
            }
        };
        arrow.setBaseDamageFromMob(power);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        return arrow;
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (crossbowman()) { // a bolt flies flatter and harder than an arrow
            ItemStack bow = getMainHandItem();
            ItemStack bolt = new ItemStack(Items.ARROW);
            AbstractArrow arrow = arrow(target, bolt, 1.6F, bow);
            double dx = target.getX() - getX(), dy = target.getY(0.3333) - arrow.getY(), dz = target.getZ() - getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (level() instanceof ServerLevel level) Projectile.spawnProjectileUsingShoot(arrow, level, bolt, dx, dy + dist * 0.12F, dz, 2.6F, 2.0F);
            playSound(SoundEvents.CROSSBOW_SHOOT, 1.0F, 1.0F / (getRandom().nextFloat() * 0.4F + 0.8F));
            return;
        }
        ItemStack bow = getItemInHand(ProjectileUtil.getWeaponHoldingHand(this, item -> item instanceof BowItem));
        ItemStack arrowItem = new ItemStack(Items.ARROW);
        AbstractArrow arrow = arrow(target, arrowItem, power, bow);
        double dx = target.getX() - getX(), dy = target.getY(0.3333) - arrow.getY(), dz = target.getZ() - getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (level() instanceof ServerLevel level) Projectile.spawnProjectileUsingShoot(arrow, level, arrowItem, dx, dy + dist * 0.2F, dz, 1.6F, 4.0F);
        playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (getRandom().nextFloat() * 0.4F + 0.8F));
    }

    @Override
    public ItemStack getProjectile(ItemStack weapon) {
        return weapon.getItem() instanceof BowItem ? new ItemStack(Items.ARROW) : ItemStack.EMPTY;
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, SpawnGroupData data) {
        SpawnGroupData out = super.finalizeSpawn(level, difficulty, reason, data);
        if (getMainHandItem().isEmpty()) setup(blockPosition(), getRandom().nextBoolean());
        return out;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (entityData.get(ARMS) >= 0) out.putInt("arms", entityData.get(ARMS));
        if (post != null) out.putLong("post", post.asLong());
        if (end != null) out.putLong("end", end.asLong());
        out.putString("duty", duty.name());
        if (until > 0) out.putLong("until", until);
        out.putFloat("facing", facing);
        if (town != null) out.putString("town", town.toString());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        in.getInt("arms").ifPresent(a -> entityData.set(ARMS, a));
        duty = in.getString("duty").map(d -> {
            try {
                return Duty.valueOf(d);
            } catch (IllegalArgumentException e) {
                return Duty.WATCH;
            }
        }).orElse(Duty.WATCH);
        facing = in.getFloatOr("facing", 0);
        until = in.getLongOr("until", 0);
        in.getLong("end").ifPresent(p -> end = BlockPos.of(p));
        in.getLong("post").ifPresent(p -> {
            post = BlockPos.of(p);
            if (duty == Duty.SENTRY) setHomeTo(post, 12);
            else if (duty == Duty.WATCH) setHomeTo(post, BEAT);
            else if (end != null) setHomeTo(new BlockPos((post.getX() + end.getX()) / 2, post.getY(), (post.getZ() + end.getZ()) / 2),
                    (int) Math.ceil(Math.sqrt(post.distSqr(end)) / 2) + 2);
        });
        in.getString("town").ifPresent(t -> town = java.util.UUID.fromString(t));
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
}
