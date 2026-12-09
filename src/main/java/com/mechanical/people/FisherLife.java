package com.mechanical.people;

import java.util.EnumSet;
import java.util.List;

import com.mechanical.worldgen.FisherLanding;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * A day at the Fisherman's Landing: by day each of the three goes from place to place for a minute or so (the jetty's head,
 * the nets, the drying racks, the garden, the fire) and does what the place is for ({@link FisherFolk.Task}: the client draws a
 * pose for each); by night, and in a storm, all three are indoors by their beds. Places are drawing coordinates, laid out
 * by {@link FisherLanding#spot}. Someone stuck for ten seconds is set down at the place.
 */
public final class FisherLife extends Goal {
    /** A place: where to stand (drawing x, z), what to look at (drawing x, z), what to do, and who goes there (bit per kind). */
    private record Place(int x, int z, int lx, int lz, FisherFolk.Task task, int who) {}

    private static final int FISHERMAN = 1, WIFE = 2, CHILD = 4, ALL = 7;

    private final FisherFolk mob;
    private Place place;
    private boolean indoors;
    private long until;
    private int stuck;
    private double lastDist;

    public FisherLife(FisherFolk mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private List<Place> places(int end) {
        int j = end - 1;
        return List.of(
                new Place(-4, j, -4, end + 3, FisherFolk.Task.FISH, FISHERMAN),
                new Place(-5, j - 1, -5, end + 3, FisherFolk.Task.SIT, CHILD),
                new Place(10, 5, 10, 6, FisherFolk.Task.MEND, FISHERMAN | WIFE),
                new Place(7, 1, 8, 0, FisherFolk.Task.TEND, WIFE | FISHERMAN),
                new Place(9, 1, 10, 0, FisherFolk.Task.TEND, WIFE),
                new Place(-10, 1, -12, 1, FisherFolk.Task.DIG, WIFE | CHILD),
                new Place(0, 4, 2, 4, FisherFolk.Task.SIT, ALL),
                new Place(2, 2, 2, 4, FisherFolk.Task.SIT, WIFE | CHILD),
                new Place(3, 3, 2, 4, FisherFolk.Task.IDLE, CHILD));
    }

    /** Where each sleeps, drawing coordinates. */
    private static int[] bed(int kind) {
        return switch (kind) {
            case FisherFolk.FISHERMAN -> new int[] {-2, -3};
            case FisherFolk.WIFE -> new int[] {-4, -2};
            default -> new int[] {-5, -3};
        };
    }

    @Override
    public boolean canUse() {
        return mob.level() instanceof ServerLevel level && FisherLanding.centre(level) != null && !mob.talking();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        place = null;
        stuck = 0;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        mob.setTask(FisherFolk.Task.IDLE);
    }

    private BlockPos at(ServerLevel level, int x, int z, boolean inside) {
        return FisherLanding.spot(level, x, z, inside);
    }

    @Override
    public void tick() {
        ServerLevel level = (ServerLevel) mob.level();
        boolean night = FisherLanding.night(level);
        if (place == null || night != indoors || level.getGameTime() > until) choose(level, night);
        boolean inside = indoors;
        BlockPos stand = at(level, place.x(), place.z(), inside);
        Vec3 goal = Vec3.atBottomCenterOf(stand);
        double d = mob.position().distanceTo(goal);
        if (d > 1.2) {
            mob.setTask(FisherFolk.Task.IDLE);
            if (mob.getNavigation().isDone() || mob.tickCount % 20 == 0) mob.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.0);
            stuck = d < lastDist - 0.05 ? 0 : stuck + 1;
            lastDist = d;
            if (stuck > 200) { // wedged: set them down
                mob.teleportTo(goal.x, goal.y, goal.z);
                stuck = 0;
            }
            return;
        }
        mob.getNavigation().stop();
        stuck = 0;
        mob.setTask(place.task());
        BlockPos look = at(level, place.lx(), place.lz(), false);
        mob.getLookControl().setLookAt(look.getX() + 0.5, look.getY() + 0.8, look.getZ() + 0.5);
        if (place.task() == FisherFolk.Task.FISH && mob.tickCount % 110 == 0) {
            mob.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
            level.sendParticles(ParticleTypes.SPLASH, look.getX() + 0.5, look.getY() + 0.9, look.getZ() + 0.5, 8, 0.3, 0.0, 0.3, 0.05);
        } else if ((place.task() == FisherFolk.Task.TEND || place.task() == FisherFolk.Task.MEND) && mob.tickCount % 60 == 0) {
            mob.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
        }
    }

    private void choose(ServerLevel level, boolean night) {
        indoors = night;
        int kind = mob.kind();
        if (night) {
            int[] b = bed(kind);
            place = new Place(b[0], b[1], b[0], b[1] + 3, FisherFolk.Task.IDLE, ALL);
            until = Long.MAX_VALUE;
            return;
        }
        List<Place> mine = places(FisherLanding.jettyEnd(level)).stream().filter(p -> (p.who() & 1 << kind) != 0 && p != place).toList();
        place = mine.get(mob.getRandom().nextInt(mine.size()));
        until = level.getGameTime() + 600 + mob.getRandom().nextInt(800);
    }
}
