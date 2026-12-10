package com.mechanical.people;

import java.util.EnumSet;

import com.mechanical.WildBerryBushBlock;
import com.mechanical.worldgen.Lindholt;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * A day in Lindholt (docs/wardens-clearing-plan.md §9). By night, and in a storm, everyone is home in their house. By day:
 * the hunters go out into the Wood with their spears (prey in reach is fair game, see LindholtFolk's target goals) or work
 * hides at their frames; the gatherers walk out to ripe berry bushes and mushroom patches (GatherGoal#worthPicking) and
 * kneel to pick them, or sit scraping hides; the children run about the fire; Old Aldric walks from house to house and sits by
 * the fire. Nobody goes farther than {@link #LEASH} from the village fire. Someone stuck for ten seconds is set down where
 * they were going.
 */
final class LindholtLife extends Goal {
    static final int LEASH = 64;
    private static final int PICK_TICKS = 50;

    private final LindholtFolk mob;
    private BlockPos goal, look, kindle; // kindle: a fire gone out that this one walks over to light
    private LindholtFolk.Task task = LindholtFolk.Task.IDLE;
    private boolean indoors, picking;
    private long until;
    private int stuck, kneel, round;
    private double lastDist, speed = 1.0;

    LindholtLife(LindholtFolk mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return mob.level() instanceof ServerLevel level && Lindholt.centre(level) != null && mob.family() >= 0 && !mob.talking()
                && mob.getTarget() == null;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        goal = null;
        stuck = 0;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        mob.setTask(LindholtFolk.Task.IDLE);
        mob.hunting = false;
    }

    @Override
    public void tick() {
        ServerLevel level = (ServerLevel) mob.level();
        boolean night = Lindholt.night(level);
        if (goal == null || night != indoors || level.getGameTime() > until || picking && !worth(level, goal)) choose(level, night);
        Vec3 to = Vec3.atBottomCenterOf(goal);
        double d = mob.position().distanceTo(to);
        if (d > (kindle != null ? 2.5 : picking ? 2.0 : 1.3)) {
            mob.setTask(task == LindholtFolk.Task.READY ? task : LindholtFolk.Task.IDLE);
            if (mob.getNavigation().isDone() || mob.tickCount % 20 == 0) mob.getNavigation().moveTo(to.x, to.y, to.z, speed);
            stuck = d < lastDist - 0.05 ? 0 : stuck + 1;
            lastDist = d;
            if (stuck > 200 && kindle != null) { // can't get closer to the fire: close enough
                light(level, kindle);
                kindle = null;
                until = 0;
                stuck = 0;
            } else if (stuck > 200) { // wedged: set them down
                mob.teleportTo(to.x, to.y, to.z);
                stuck = 0;
            }
            return;
        }
        mob.getNavigation().stop();
        stuck = 0;
        if (kindle != null) {
            mob.getLookControl().setLookAt(Vec3.atCenterOf(kindle));
            mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            light(level, kindle);
            kindle = null;
            until = level.getGameTime() + 40; // a moment, then on
        }
        mob.setTask(task);
        if (look != null) mob.getLookControl().setLookAt(look.getX() + 0.5, look.getY() + 0.6, look.getZ() + 0.5);
        if (task == LindholtFolk.Task.TEND || task == LindholtFolk.Task.MEND) {
            if (mob.tickCount % 50 == 0) mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        } else if (picking && ++kneel % 15 == 0) mob.swing(InteractionHand.OFF_HAND, SwingAnimation.DEFAULT, true);
        if (picking && kneel >= PICK_TICKS) {
            pick(level, goal);
            picking = false;
            until = level.getGameTime() + 40; // a moment, then on
        }
        // the children never stand long: off to the next spot
        if (mob.kind() == LindholtFolk.CHILD && task == LindholtFolk.Task.IDLE && mob.getRandom().nextInt(40) == 0) until = 0;
    }

    /** A campfire there that has gone out (or sunk to embers). */
    private static boolean out(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.is(net.minecraft.world.level.block.Blocks.CAMPFIRE) && !s.getValue(net.minecraft.world.level.block.CampfireBlock.LIT);
    }

    /** Lights the campfire again, burning for a fresh while (as tribe folk relight theirs). */
    private static void light(ServerLevel level, BlockPos p) {
        if (!out(level, p)) return; // someone was quicker
        level.setBlock(p, level.getBlockState(p).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                .trySetValue(com.mechanical.Campfires.EMBERS, false), net.minecraft.world.level.block.Block.UPDATE_ALL);
        if (level.getBlockEntity(p) instanceof com.mechanical.CampfireAccess fire) fire.mechanical$relight();
        level.playSound(null, p, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.5F, 1.4F);
    }

    private static boolean worth(ServerLevel level, BlockPos p) {
        return GatherGoal.worthPicking(level, p);
    }

    private static void pick(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.getBlock() instanceof WildBerryBushBlock bush) bush.pick(level, p, s);
        else if (worth(level, p)) {
            level.removeBlock(p, false);
            level.playSound(null, p, SoundEvents.GRASS_BREAK, SoundSource.BLOCKS, 0.7F, 1.3F);
        }
    }

    private void go(BlockPos to, BlockPos lookAt, LindholtFolk.Task t, int ticks, ServerLevel level) {
        goal = to;
        look = lookAt;
        task = t;
        until = level.getGameTime() + ticks;
        lastDist = Double.MAX_VALUE;
    }

    private void choose(ServerLevel level, boolean night) {
        indoors = night;
        picking = false;
        kindle = null;
        kneel = 0;
        mob.hunting = false;
        speed = mob.kind() == LindholtFolk.CHILD ? 1.15 : mob.kind() == LindholtFolk.ELDER ? 0.8 : 1.0;
        int fam = mob.family();
        Lindholt.House house = Lindholt.house(level, fam);
        BlockPos fire = Lindholt.centre(level);
        if (house == null || fire == null) {
            goal = mob.blockPosition();
            until = level.getGameTime() + 200;
            return;
        }
        var r = mob.getRandom();
        // a fire gone out: the grown-ups light their own hearth, and now and then the village fire by day
        if (mob.kind() != LindholtFolk.CHILD) {
            kindle = out(level, house.hearth()) ? house.hearth() : !night && r.nextInt(3) == 0 && out(level, fire) ? fire : null;
            if (kindle != null) {
                go(kindle, kindle, LindholtFolk.Task.TEND, 400, level);
                return;
            }
        }
        if (night) {
            go(house.bed(mob.slot()), house.hearth(), mob.kind() == LindholtFolk.ELDER ? LindholtFolk.Task.SIT : LindholtFolk.Task.IDLE, 1200, level);
            return;
        }
        if (mob.position().distanceTo(Vec3.atCenterOf(fire)) > LEASH + 8) { // strayed: home first
            go(house.yard(), house.rack(), LindholtFolk.Task.TEND, 300, level);
            return;
        }
        float roll = r.nextFloat();
        switch (mob.kind()) {
            case LindholtFolk.HUNTER -> {
                BlockPos out = roll < 0.5F ? wood(level, fire, 28, 56) : null;
                if (out != null) {
                    go(out, out.relative(net.minecraft.core.Direction.Plane.HORIZONTAL.getRandomDirection(r), 6), LindholtFolk.Task.READY, 900 + r.nextInt(600), level);
                    mob.hunting = true;
                } else if (roll < 0.8F) go(house.yard(), house.rack(), LindholtFolk.Task.TEND, 500 + r.nextInt(400), level);
                else seat(level, fire, LindholtFolk.Task.SIT, 600);
            }
            case LindholtFolk.GATHERER -> {
                BlockPos patch = roll < 0.6F ? patch(level, fire) : null;
                if (patch != null) {
                    go(patch, patch, LindholtFolk.Task.DIG, 900, level);
                    picking = true;
                } else if (roll < 0.8F) go(house.yard(), house.rack(), r.nextBoolean() ? LindholtFolk.Task.TEND : LindholtFolk.Task.MEND, 500 + r.nextInt(300), level);
                else seat(level, fire, LindholtFolk.Task.MEND, 600);
            }
            case LindholtFolk.CHILD -> {
                if (roll < 0.15F) seat(level, fire, LindholtFolk.Task.SIT, 300);
                else {
                    double a = r.nextDouble() * Math.PI * 2, d = 3 + r.nextDouble() * 8;
                    BlockPos to = ground(level, fire.offset((int) Math.round(Math.cos(a) * d), 0, (int) Math.round(Math.sin(a) * d)));
                    go(to, fire, LindholtFolk.Task.IDLE, 80 + r.nextInt(120), level);
                }
            }
            default -> { // Aldric walks round the houses, and sits by the fire between
                round++;
                if (round % 3 == 0) seat(level, fire, LindholtFolk.Task.SIT, 700);
                else {
                    Lindholt.House next = Lindholt.house(level, r.nextInt(Lindholt.FAMILIES));
                    if (next != null) go(next.yard(), next.door(), LindholtFolk.Task.IDLE, 300 + r.nextInt(200), level);
                    else seat(level, fire, LindholtFolk.Task.SIT, 700);
                }
            }
        }
    }

    private void seat(ServerLevel level, BlockPos fire, LindholtFolk.Task t, int ticks) {
        go(Lindholt.seat(level, mob.slot() + mob.getRandom().nextInt(3)), fire, t, ticks + mob.getRandom().nextInt(300), level);
    }

    private static BlockPos ground(ServerLevel level, BlockPos p) {
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
    }

    /** A spot out in the Wood, {@code near}..{@code far} from the fire, on loaded dry ground; or null. */
    private BlockPos wood(ServerLevel level, BlockPos fire, int near, int far) {
        var r = mob.getRandom();
        for (int i = 0; i < 6; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = near + r.nextDouble() * (far - near);
            BlockPos p = fire.offset((int) Math.round(Math.cos(a) * d), 0, (int) Math.round(Math.sin(a) * d));
            if (!level.isLoaded(p)) continue;
            BlockPos g = ground(level, p);
            if (level.getFluidState(g.below()).isEmpty() && Math.abs(g.getY() - fire.getY()) < 12) return g;
        }
        return null;
    }

    /** The nearest ripe berry bush or mushroom patch in a random stretch of wood round the village (as GatherGoal looks), or null. */
    private BlockPos patch(ServerLevel level, BlockPos fire) {
        var r = mob.getRandom();
        double a = r.nextDouble() * Math.PI * 2, out = 20 + r.nextInt(18);
        BlockPos c = fire.offset((int) Math.round(Math.cos(a) * out), 0, (int) Math.round(Math.sin(a) * out));
        int range = 12;
        if (!level.hasChunksAt(c.offset(-range, 0, -range), c.offset(range, 0, range))) return null;
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-range, -6, -range), c.offset(range, 6, range))) {
            double dd = p.distSqr(c);
            if (dd < bd && worth(level, p)) {
                bd = dd;
                best = p.immutable();
            }
        }
        return best;
    }
}
