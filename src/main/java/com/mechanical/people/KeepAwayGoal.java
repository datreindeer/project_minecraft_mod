package com.mechanical.people;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

/** A ranged fighter backs off from a target that comes close, then stands to shoot a while. Cornered, he just shoots. */
public class KeepAwayGoal extends Goal {
    private static final double NEAR = 7, SAFE = 11;
    private final PathfinderMob mob;
    private final BooleanSupplier when;
    private int next;

    public KeepAwayGoal(PathfinderMob mob, BooleanSupplier when) {
        this.mob = mob;
        this.when = when;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        LivingEntity t = mob.getTarget();
        if (mob.tickCount < next || t == null || !t.isAlive() || mob.distanceToSqr(t) > NEAR * NEAR || !when.getAsBoolean()) return false;
        Vec3 to = DefaultRandomPos.getPosAway(mob, 12, 4, t.position());
        return to != null && t.distanceToSqr(to) > t.distanceToSqr(mob) && mob.getNavigation().moveTo(to.x, to.y, to.z, 1.1);
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity t = mob.getTarget();
        return t != null && t.isAlive() && !mob.getNavigation().isDone() && mob.distanceToSqr(t) < SAFE * SAFE;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        next = mob.tickCount + 40;
    }
}
