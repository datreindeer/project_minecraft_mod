package com.mechanical.people;

import java.util.Comparator;
import java.util.EnumSet;

import com.mechanical.Coins;
import com.mechanical.Mechanical;
import com.mechanical.people.Neighbours.Settlement;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Growing tribes phase 12 (docs/growing-tribes-plan.md, part I): at {@link #REP} standing a player may hire one of a growing
 * camp's Hunters from its Elder, {@link #PRICE} a day. He comes along with a bow, hunts and fights beside them, catches up
 * like a pet, and leaves what he kills where it falls for them. When the day is out he asks: another day, or home.
 */
public final class HiredHunter {
    public static final int REP = 75, PRICE = 2 * Coins.SILVER;
    /** A paid day, and how long he waits for an answer once it is out. */
    static final long DAY = 24000, ASK_WAIT = 1200;
    static final double HUNT_RANGE = 16, LEASH = 24;
    private static final String PAID = "mechanical_hunter_until";

    private HiredHunter() {}

    /** The elder of a growing camp that thinks very well of {@code player} offers a hunter. */
    static boolean offered(Player player, Tribesperson elder) {
        Settlement s = Settlements.of(elder);
        return elder.role() == TribeRole.ELDER && elder.employer == null && s != null && s.ware != null && elder.tribe().reputation(player) >= REP;
    }

    private static long paidUntil(Player player) {
        return player.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getLongOr(PAID, 0);
    }

    private static void paidUntil(Player player, long until) {
        CompoundTag kept = player.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        kept.putLong(PAID, until);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }

    private static void tell(Player player, String key, Object... args) {
        player.sendSystemMessage(Component.translatable("message.mechanical.hunter." + key, args));
    }

    /** Asks the elder for a hunter: checked again here, paid, and he is theirs for a day. Returns him, or null. */
    static Tribesperson hire(Player player, Tribesperson elder) {
        if (!offered(player, elder)) return null;
        ServerLevel level = (ServerLevel) elder.level();
        long now = level.getGameTime();
        // one at a time (shortcut: one who died while they were offline still counts until his paid day is out)
        if (now < paidUntil(player)) {
            tell(player, "already");
            return null;
        }
        Tribesperson hunter = level.getEntitiesOfClass(Tribesperson.class, new AABB(elder.blockPosition()).inflate(48, 24, 48), t -> elder.group().equals(t.group())
                && t.isAlive() && t.role() == TribeRole.HUNTER && !t.isBaby() && t.employer == null && t.visit == null && t.errand == null && t.home() != null)
                .stream().min(Comparator.comparingDouble(t -> t.distanceToSqr(elder))).orElse(null);
        if (hunter == null) {
            tell(player, "none");
            return null;
        }
        if (!Coins.pay(player, PRICE)) {
            tell(player, "no_coins");
            return null;
        }
        hunter.employer = player.getUUID();
        hunter.hiredUntil = now + DAY;
        hunter.askedAt = -1;
        hunter.ownWeapon = hunter.getItemBySlot(EquipmentSlot.MAINHAND).copy();
        hunter.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Mechanical.CRUDE_BOW.get()));
        hunter.setTarget(null);
        paidUntil(player, hunter.hiredUntil);
        tell(player, "hired", hunter.getDisplayName());
        if (player instanceof ServerPlayer sp) TribeVisits.award(sp, "tribe_hire");
        return hunter;
    }

    /** His day is out and the player pays for one more. */
    static boolean extend(Player player, Tribesperson hunter) {
        long now = hunter.level().getGameTime();
        if (!player.getUUID().equals(hunter.employer) || now < hunter.hiredUntil) return false;
        if (!Coins.pay(player, PRICE)) {
            tell(player, "no_coins");
            return false;
        }
        hunter.hiredUntil = now + DAY;
        hunter.askedAt = -1;
        paidUntil(player, hunter.hiredUntil);
        tell(player, "extended", hunter.getDisplayName());
        return true;
    }

    /** He walks home. {@code player}: his employer, if they are about. */
    static void dismiss(Tribesperson hunter, Player player) {
        if (player != null && player.getUUID().equals(hunter.employer)) {
            paidUntil(player, 0);
            tell(player, "home", hunter.getDisplayName());
        }
        hunter.employer = null;
        hunter.setTarget(null);
        hunter.setItemSlot(EquipmentSlot.MAINHAND, hunter.ownWeapon);
        hunter.ownWeapon = ItemStack.EMPTY;
        if (hunter.home() != null) {
            ErrandGoal.Errand walk = new ErrandGoal.Errand(hunter.home(), false, hunter.level().getGameTime());
            walk.phase = ErrandGoal.BACK;
            hunter.errand = walk;
        }
    }

    /** He is gone for good: his employer may hire another. */
    static void died(Tribesperson hunter) {
        if (hunter.level() instanceof ServerLevel level && level.getPlayerByUUID(hunter.employer) instanceof Player player) {
            paidUntil(player, 0);
            tell(player, "died", hunter.getDisplayName());
        }
    }

    /** Right-click by his employer. */
    static void openDialog(ServerPlayer player, Tribesperson hunter) {
        boolean over = hunter.level().getGameTime() >= hunter.hiredUntil;
        TribeDialog.open(player, hunter, Component.translatable("dialog.mechanical.tribe." + (over ? "hired_over" : "hired")),
                TribeDialog.HOME | (over ? TribeDialog.PAY : 0));
    }

    /** Every second while hired. {@code player}: the employer, null while they are not in this world. */
    static void tick(Tribesperson hunter, Player player, long now) {
        if (player != null && hunter.isAngryAt(player)) {
            dismiss(hunter, player);
            return;
        }
        if (now < hunter.hiredUntil) return;
        if (hunter.askedAt < 0 && player != null && hunter.distanceToSqr(player) < 32 * 32) {
            hunter.askedAt = now;
            tell(player, "ask", hunter.getDisplayName());
            if (player instanceof ServerPlayer sp && sp.connection != null) openDialog(sp, hunter);
        } else if (hunter.askedAt >= 0 ? now - hunter.askedAt > ASK_WAIT : now - hunter.hiredUntil > 5 * ASK_WAIT) dismiss(hunter, player);
    }

    /** What he should go for: what hurt the player, what the player goes for, then game near them by day. */
    static LivingEntity choose(Tribesperson hunter, Player player) {
        for (LivingEntity t : new LivingEntity[] {player.getLastHurtByMob(), player.getLastHurtMob()})
            if (t != null && t.isAlive() && !(t instanceof Player) && !(t instanceof Tribesperson) && t.distanceToSqr(player) < LEASH * LEASH
                    && !(t instanceof com.mechanical.wildlife.WildAnimal w && w.isTamed())) return t;
        if (hunter.level().isDarkOutside()) return null;
        return hunter.level().getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(HUNT_RANGE, 8, HUNT_RANGE),
                a -> a.isAlive() && Tribesperson.isPrey(a) && !FleeThreatGoal.dreads(hunter, a) && hunter.hasLineOfSight(a))
                .stream().min(Comparator.comparingDouble(a -> a.distanceToSqr(hunter))).orElse(null);
    }

    /** Beside the player, if there is standing room there (as a pet does). */
    static boolean catchUp(Tribesperson hunter, Player player) {
        for (int i = 0; i < 16; i++) {
            BlockPos p = player.blockPosition().offset(hunter.getRandom().nextInt(7) - 3, hunter.getRandom().nextInt(3) - 1, hunter.getRandom().nextInt(7) - 3);
            Vec3 at = Vec3.atBottomCenterOf(p);
            if (!hunter.level().getBlockState(p.below()).isFaceSturdy(hunter.level(), p.below(), net.minecraft.core.Direction.UP)
                    || !hunter.level().getFluidState(p).isEmpty() || !hunter.level().noCollision(hunter, hunter.getBoundingBox().move(at.subtract(hunter.position())))) continue;
            hunter.snapTo(at.x, at.y, at.z, hunter.getYRot(), hunter.getXRot());
            hunter.getNavigation().stop();
            return true;
        }
        return false;
    }

    /** Keeps by the employer while not fighting; holds the move flag so camp work waits. */
    static final class FollowGoal extends Goal {
        private final Tribesperson mob;

        FollowGoal(Tribesperson mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return mob.employer != null && mob.getTarget() == null && mob.getTradingPlayer() == null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (!(mob.level() instanceof ServerLevel level) || !(level.getPlayerByUUID(mob.employer) instanceof Player player)) {
                mob.getNavigation().stop();
                return;
            }
            double d = mob.distanceToSqr(player);
            if (mob.tickCount % 20 == 0) {
                LivingEntity t = choose(mob, player);
                if (t != null) {
                    mob.setTarget(t);
                    return;
                }
            }
            if (d > LEASH * LEASH && catchUp(mob, player)) return;
            mob.getLookControl().setLookAt(player);
            if (d > 5 * 5) {
                if (mob.tickCount % 10 == 0 || mob.getNavigation().isDone()) mob.getNavigation().moveTo(player, 1.15);
            } else mob.getNavigation().stop();
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
        }
    }
}
