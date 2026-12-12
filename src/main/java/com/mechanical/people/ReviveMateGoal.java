package com.mechanical.people;

import java.util.EnumSet;

import com.mechanical.clan.Downed;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * Threats come first: they fight them before anyone is helped. Tribe members walk over to a downed mate and help them up, with the players' rules (clan.Downed): they must reach them,
 * the surroundings must be safe (no hostile or raider within {@link Downed#SAFE_RADIUS}, the helper not hurt lately) and
 * there must be room to stand; it takes {@link Downed#REVIVE_TICKS}.
 */
class ReviveMateGoal extends Goal {
    private final Tribesperson mob;
    private Tribesperson target;
    private int held;

    ReviveMateGoal(Tribesperson mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean safe(Tribesperson t) {
        if (mob.tickCount - mob.getLastHurtByMobTimestamp() < Downed.SAFE_HURT_TICKS && mob.getLastHurtByMob() != null) return false;
        return t.level().getEntitiesOfClass(Mob.class, t.getBoundingBox().inflate(Downed.SAFE_RADIUS),
                m -> m.isAlive() && (m instanceof Enemy || m instanceof Tribesperson r && r.isRaider()) && m.distanceToSqr(t) <= Downed.SAFE_RADIUS * Downed.SAFE_RADIUS).isEmpty();
    }

    /** Room to stand up where they lie. */
    private boolean room(Tribesperson t) {
        return t.level().noCollision(t, t.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(t.position()));
    }

    @Override
    public boolean canUse() {
        if (mob.isDowned() || mob.isBaby() || mob.isRaider() || mob.getTarget() != null || (mob.tickCount + mob.getId()) % 10 != 0) return false;
        target = mob.level().getEntitiesOfClass(Tribesperson.class, mob.getBoundingBox().inflate(24),
                t -> t != mob && t.isDowned() && t.isAlive() && mob.inGroup(t) && safe(t)).stream()
                .min(java.util.Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
        return target != null;
    }

    // tick() counts mob.tickCount; ticked every other tick, a mob with an odd id never hit "% 10 == 0" and never walked over
    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        held = 0;
    }

    @Override
    public boolean canContinueToUse() {
        return target.isAlive() && target.isDowned() && !mob.isDowned() && mob.getTarget() == null && safe(target) && mob.distanceToSqr(target) < 40 * 40;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        target = null;
    }

    @Override
    public void tick() {
        mob.getLookControl().setLookAt(target);
        if (mob.distanceTo(target) > Downed.HELP_REACH * 0.4) {
            held = 0;
            if (mob.tickCount % 10 == 0) mob.getNavigation().moveTo(target, 1.1);
            return;
        }
        mob.getNavigation().stop();
        if (!room(target)) {
            held = 0;
            return;
        }
        if (held % 10 == 0) mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        if (++held >= Downed.REVIVE_TICKS) target.getUp();
    }
}
