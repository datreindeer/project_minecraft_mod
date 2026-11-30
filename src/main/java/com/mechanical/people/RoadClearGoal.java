package com.mechanical.people;

import java.util.EnumSet;

import com.mechanical.FallingTreeEntity;
import com.mechanical.FelledLogEntity;
import com.mechanical.RockBlock;
import com.mechanical.TreeFelling;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Growing tribes phase 7 (docs/growing-tribes-plan.md, part G): the first of a road's two builders goes ahead of the other
 * and clears the way as a player would. Grass, flowers, bushes and loose stones on and beside the next cells are broken
 * ({@link NpcBreaking}), a tree standing on the road is felled forward along it and hewn up block by block, and what falls
 * goes into the pack (to the stores at home, StoreGoal; a camp without stores lets it go, as before). The second builder
 * lays only cleared cells (RoadBuildGoal), and the clearer never gets more than {@link RoadBuilding#CLEAR_AHEAD} cells ahead.
 */
class RoadClearGoal extends Goal {
    private static final int SWING = 14, FELL = SWING * 6;
    private final Tribesperson mob;
    private RoadBuilding.Road road;
    private BlockPos target;
    /** A felled tree on the road being hewn up ({@code target} is its last block), or null. */
    private FelledLogEntity log;
    private int work;

    RoadClearGoal(Tribesperson mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if ((mob.tickCount + mob.getId()) % 10 != 0 || mob.getTarget() != null || mob.errand != null || mob.home() == null || mob.curfew()) return false;
        road = RoadBuilding.get(((ServerLevel) mob.level()).getServer()).roadOf(mob.getUUID());
        return road != null && RoadBuilding.clears(road, mob.getUUID());
    }

    @Override
    public boolean canContinueToUse() {
        return mob.getTarget() == null && !mob.curfew() && road != null && RoadBuilding.get(((ServerLevel) mob.level()).getServer()).roadOf(mob.getUUID()) == road
                && RoadBuilding.clears(road, mob.getUUID());
    }

    @Override
    public void tick() {
        ServerLevel level = (ServerLevel) mob.level();
        int i = road.clearedTo();
        if (i >= road.cells.size() || i >= road.built + RoadBuilding.CLEAR_AHEAD) { // far enough ahead, or the next section is not planned yet
            stand(road.cells.isEmpty() ? road.frontier() : road.cell(Math.max(0, Math.min(i, road.cells.size()) - 1)));
            return;
        }
        if (target != null && !still(level)) quit(level);
        if (target == null) {
            if (!level.getEntitiesOfClass(FallingTreeEntity.class, new AABB(road.cell(i)).inflate(16)).isEmpty()) return; // a tree is coming down
            pick(level, i);
            if (target == null) {
                road.cleared = i + 1;
                RoadBuilding.get(level.getServer()).setDirty();
                for (var p : level.getEntitiesOfClass(net.minecraft.server.level.ServerPlayer.class, mob.getBoundingBox().inflate(24))) TribeVisits.award(p, "tribe_road_crew");
                return;
            }
        }
        Vec3 c = Vec3.atCenterOf(target);
        double dx = mob.getX() - c.x, dz = mob.getZ() - c.z;
        if (dx * dx + dz * dz > 2.3 * 2.3 || Math.abs(mob.getY() - target.getY()) > 2.5) {
            mob.travelling = dx * dx + dz * dz > 8 * 8;
            if (mob.getNavigation().isDone()) ErrandGoal.walk(mob, target, 0.8);
            return;
        }
        mob.travelling = false;
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(c);
        work(level);
    }

    /** One tick of work on {@link #target}: a felled log hewn piece by piece, a standing tree felled, anything else broken. */
    private void work(ServerLevel level) {
        ItemStack tool = mob.getMainHandItem();
        work++;
        if (log != null) {
            int total = FelledLogEntity.npcChops(tool) * SWING, at = log.indexAt(target);
            if (work % SWING == 0) mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            if (work < total) {
                if (work % SWING == 0) log.crack(at, work * 10 / total);
                return;
            }
            log.hewOff(level, at, tool);
            gather(level);
            return;
        }
        BlockState st = level.getBlockState(target);
        if (st.is(BlockTags.LOGS)) {
            if (work % SWING == 0) mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            if (work < FELL) return;
            var tree = TreeFelling.find(level, target);
            if (tree != null) TreeFelling.fell(level, target, tree, forward(), mob, tool); // it lies on the road ahead, to be hewn up next
            done();
            return;
        }
        int total = Math.max(10, NpcBreaking.ticks(st, level, target, tool));
        if (work % 10 == 0) mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        NpcBreaking.crack(level, mob, target, work, total);
        if (work < total) return;
        if (stores()) NpcBreaking.breakBlock(level, mob, target, tool);
        else {
            level.destroyBlockProgress(mob.getId(), target, -1);
            level.destroyBlock(target, false, mob);
        }
        gather(level);
    }

    private void gather(ServerLevel level) {
        if (stores()) NpcBreaking.collect(mob, target, 3);
        else for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(target).inflate(3), e -> e.getAge() < NpcBreaking.FRESH)) e.discard();
        done();
    }

    /** Whether the camp keeps stores (a Warehouse): then what is cleared is kept. */
    private boolean stores() {
        Neighbours.Settlement s = Settlements.of(mob);
        return s != null && s.ware != null;
    }

    private void done() {
        work = 0;
        target = null;
        log = null;
    }

    private void quit(ServerLevel level) {
        if (log != null && log.isAlive()) log.crack(-1, 0);
        else if (target != null) level.destroyBlockProgress(mob.getId(), target, -1);
        done();
    }

    private boolean still(ServerLevel level) {
        return log != null ? log.isAlive() && !log.isPulled() && log.indexAt(target) >= 0 : obstacle(level, target) || level.getBlockState(target).is(BlockTags.LOGS);
    }

    /** Down the road from the cell being cleared, where a felled tree falls. */
    private Direction forward() {
        int i = Math.min(road.clearedTo(), road.cells.size() - 1);
        BlockPos a = road.cell(i), b = road.cell(Math.min(i + 3, road.cells.size() - 1));
        if (a.equals(b)) {
            a = road.base;
            b = road.end;
        }
        return Direction.getApproximateNearest(b.getX() - a.getX(), 0, b.getZ() - a.getZ());
    }

    /** Wild plants and loose stones: what is cleared off and beside the road. */
    static boolean obstacle(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getBlock() instanceof RockBlock || RoadBuilding.plant(s);
    }

    /**
     * What is in the way of cell {@code i}, into {@link #target}/{@link #log}, or nothing: first a felled tree lying on the next
     * cells, then a natural tree standing on the road (its foot), then plants and loose stones on and beside the road (the
     * strip buildCell clears).
     */
    void pick(ServerLevel level, int i) {
        int last = Math.min(road.cells.size() - 1, i + RoadBuilding.CLEAR_AHEAD);
        BlockPos c = road.cell(i);
        for (FelledLogEntity l : level.getEntitiesOfClass(FelledLogEntity.class, new AABB(c).inflate(16, 8, 16), l -> !l.isPassenger() && !l.isPulled() && l.size() > 0)) {
            for (int k = 0; k < l.size(); k++) {
                BlockPos lp = l.cellPos(k);
                for (int j = i; j <= last; j++) {
                    BlockPos rc = road.cell(j);
                    if (Math.abs(lp.getX() - rc.getX()) <= 3 && Math.abs(lp.getZ() - rc.getZ()) <= 3 && Math.abs(lp.getY() - rc.getY()) <= 3) {
                        log = l;
                        target = l.cellPos(l.size() - 1);
                        return;
                    }
                }
            }
        }
        int lo = RoadBuilding.brush(road), hi = 1;
        for (int dx = lo; dx <= hi; dx++)
            for (int dz = lo; dz <= hi; dz++)
                for (int k = 1; k <= 24; k++) {
                    BlockPos p = new BlockPos(c.getX() + dx, c.getY() + k, c.getZ() + dz);
                    if (!level.getBlockState(p).is(BlockTags.LOGS)) continue;
                    BlockPos foot = p;
                    while (foot.getY() > c.getY() - 4 && level.getBlockState(foot.below()).is(BlockTags.LOGS)) foot = foot.below();
                    if (ChopWoodGoal.naturalTrunk(level, foot) && TreeFelling.find(level, foot) != null) {
                        target = foot;
                        return;
                    }
                    break; // not a tree that grew: buildCell sees to it, or leaves it
                }
        for (int dx = lo - 2; dx <= hi + 2; dx++)
            for (int dz = lo - 2; dz <= hi + 2; dz++) {
                BlockPos col = new BlockPos(c.getX() + dx, 0, c.getZ() + dz);
                if (!level.hasChunkAt(col)) continue;
                BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, col).below();
                while (p.getY() > level.getMinY() && (obstacle(level, p) || level.getBlockState(p).is(Blocks.SNOW))) p = p.below();
                if (Math.abs(p.getY() - c.getY()) > 4) continue;
                for (int k = 3; k >= 1; k--) // from the top, so a tall plant comes off whole
                    if (obstacle(level, p.above(k))) {
                        target = p.above(k);
                        return;
                    }
            }
    }

    private void stand(BlockPos at) {
        Vec3 c = Vec3.atBottomCenterOf(at);
        double dx = mob.getX() - c.x, dz = mob.getZ() - c.z;
        if (dx * dx + dz * dz > 3 * 3) {
            mob.travelling = true;
            if (mob.getNavigation().isDone()) ErrandGoal.walk(mob, at.above(), 0.8);
            return;
        }
        mob.travelling = false;
        mob.getNavigation().stop();
    }

    @Override
    public void stop() {
        if (mob.level() instanceof ServerLevel level) quit(level);
        mob.travelling = false;
        mob.getNavigation().stop();
        road = null;
    }
}
