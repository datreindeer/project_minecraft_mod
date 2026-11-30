package com.mechanical.people;

import java.util.EnumSet;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * Growing tribes, phase 6: a child keeps close to a parent (or home), and runs about playing near them: short dashes to
 * a spot a few blocks off, faster than grown-ups walk.
 */
class ChildGoal extends Goal {
    private static final double FAR = 6, PLAY = 5, RUN = 1.1;
    private final Tribesperson mob;
    private int ticks;

    ChildGoal(Tribesperson mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    /** The parent to keep to (if about), else home. */
    private Vec3 anchor() {
        if (mob.parent != null && mob.level() instanceof ServerLevel level && level.getEntity(mob.parent) instanceof Tribesperson p && p.isAlive()
                && p.distanceToSqr(mob) < 48 * 48) return p.position();
        BlockPos home = mob.home();
        return home != null ? Vec3.atBottomCenterOf(home) : null;
    }

    @Override
    public boolean canUse() {
        if (!mob.isBaby() || mob.getTarget() != null || (mob.tickCount + mob.getId()) % 10 != 0) return false;
        Vec3 a = anchor();
        return a != null && (mob.distanceToSqr(a) > FAR * FAR || mob.getRandom().nextInt(6) == 0);
    }

    @Override
    public void start() {
        ticks = 0;
        Vec3 a = anchor();
        double ang = mob.getRandom().nextDouble() * Math.PI * 2, d = 1.5 + mob.getRandom().nextDouble() * PLAY;
        mob.getNavigation().moveTo(a.x + Math.cos(ang) * d, a.y, a.z + Math.sin(ang) * d, RUN);
    }

    @Override
    public boolean canContinueToUse() {
        return ++ticks < 120 && !mob.getNavigation().isDone() && mob.getTarget() == null;
    }
}
