package com.mechanical.people;

import java.util.EnumSet;

import com.mechanical.people.Neighbours.Settlement;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

/**
 * A member of a camp with a {@link Warehouse} carries their pack to the warehouse chest and empties it there: when the pack is
 * full, and in the evening with anything in it. Before the chest stands they empty it at the fire (into the camp's buffer).
 * One who can't get there in {@link #GIVE_UP} ticks puts it in anyway, so nothing they gathered is ever stuck in a pack.
 */
class StoreGoal extends Goal {
    static final int GIVE_UP = 600;
    private static final double REACH = 2.5;
    private final Tribesperson mob;
    private BlockPos to;
    private int ticks;

    StoreGoal(Tribesperson mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    /** The camp this one stores for, if it keeps a warehouse. */
    private Settlement camp() {
        Settlement s = Settlements.of(mob);
        return s != null && s.ware != null && mob.home() != null ? s : null;
    }

    static boolean full(Tribesperson t) {
        return t.pack.getItems().stream().noneMatch(ItemStack::isEmpty);
    }

    @Override
    public boolean canUse() {
        if ((mob.tickCount + mob.getId()) % 20 != 0 || mob.pack.isEmpty() || mob.getTarget() != null || mob.getTradingPlayer() != null || mob.errand != null) return false;
        if (!full(mob) && !mob.level().isDarkOutside()) return false;
        Settlement s = camp();
        if (s == null) return false;
        to = s.ware.chest.orElse(s.centre);
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return to != null && !mob.pack.isEmpty() && mob.getTarget() == null && ticks < GIVE_UP && camp() != null;
    }

    @Override
    public void start() {
        ticks = 0;
        mob.walkTo(to, 0.8);
    }

    @Override
    public void tick() {
        ticks++;
        mob.getLookControl().setLookAt(Vec3.atCenterOf(to));
        if (mob.distanceToSqr(Vec3.atCenterOf(to)) > REACH * REACH) {
            if (ticks % 40 == 0) mob.walkTo(to, 0.8);
            return;
        }
        unload();
    }

    @Override
    public void stop() {
        if (ticks >= GIVE_UP) unload(); // couldn't get there: it goes in all the same
        to = null;
        mob.getNavigation().stop();
    }

    private void unload() {
        unload(mob, to);
    }

    /** Empties {@code mob}'s pack into its camp's stores, at {@code to}. */
    static void unload(Tribesperson mob, BlockPos to) {
        Settlement s = Settlements.of(mob);
        if (s == null || s.ware == null || mob.pack.isEmpty()) return;
        ServerLevel level = (ServerLevel) mob.level();
        for (ItemStack st : mob.pack.removeAllItems()) s.ware.add(level, s, st);
        Neighbours.get(level).setDirty();
        mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        level.playSound(null, to, SoundEvents.CHEST_CLOSE, SoundSource.NEUTRAL, 0.4F, 1.1F);
    }
}
