package com.mechanical.people;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import com.mechanical.FallenLogBlock;
import com.mechanical.RockBlock;
import com.mechanical.StumpBlock;
import com.mechanical.TreeFelling;
import com.mechanical.TwigsBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/**
 * By day camp folk keep the ground round their fire clear: bushes, brush, grass, saplings, leaves, moss, twigs, small
 * stones, stumps, fallen logs and whole trees within {@link #RADIUS}, nearest the fire first. Only with mobGriefing.
 */
public class ClearCampGoal extends Goal {
    public static final int RADIUS = 12;
    private static final int GIVE_UP = 300;
    private final Tribesperson mob;
    /** Spots that could not be reached, so they are not walked to again and again. */
    private final Set<BlockPos> skipped = new HashSet<>();
    private BlockPos target;
    private int ticks, work;

    ClearCampGoal(Tribesperson mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    /** Growth and litter, never anything built: placed leaves and crops on farmland stay. */
    public static boolean clutter(BlockState st, BlockState below) {
        if (st.getBlock() instanceof LeavesBlock) return !st.getValue(LeavesBlock.PERSISTENT);
        if (st.getBlock() instanceof VegetationBlock) return !below.is(Blocks.FARMLAND) && st.getFluidState().isEmpty();
        return st.getBlock() instanceof RockBlock || st.getBlock() instanceof TwigsBlock || st.getBlock() instanceof StumpBlock
                || st.getBlock() instanceof FallenLogBlock || st.getBlock() instanceof VineBlock
                || st.is(Blocks.MOSS_CARPET) || st.is(Blocks.PALE_MOSS_CARPET);
    }

    private boolean wanted(ServerLevel level, BlockPos p, Neighbours.Settlement camp) {
        BlockState st = level.getBlockState(p);
        if (st.isAir() || camp != null && camp.built.contains(p.asLong())) return false;
        // the ring of stones round the fire stays
        if (st.getBlock() instanceof RockBlock && p.closerThan(mob.home(), 3.5)) return false;
        return clutter(st, level.getBlockState(p.below())) || ChopWoodGoal.naturalTrunk(level, p);
    }

    @Override
    public boolean canUse() {
        TribeRole role = mob.role();
        BlockPos home = mob.home();
        if (home == null || role == TribeRole.HUNTER || role == TribeRole.MINER || role.caravan() || role.oak() || !mob.canWork(role)
                || mob.carryingWood || mob.errand != null || mob.visit != null || mob.getRandom().nextInt(40) != 0
                || !mob.blockPosition().closerThan(home, RADIUS * 3)) return false;
        ServerLevel level = (ServerLevel) mob.level();
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) return false;
        Neighbours.Settlement camp = Settlements.of(mob);
        if (skipped.size() > 200) skipped.clear();
        target = null;
        double best = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(home.offset(-RADIUS, -3, -RADIUS), home.offset(RADIUS, 5, RADIUS))) {
            double dx = p.getX() - home.getX(), dz = p.getZ() - home.getZ(), d = dx * dx + dz * dz;
            if (d > RADIUS * RADIUS || d >= best || !level.isLoaded(p) || skipped.contains(p) || !wanted(level, p, camp)) continue;
            best = d;
            target = p.immutable();
        }
        return target != null;
    }

    @Override
    public void start() {
        ticks = work = 0;
    }

    @Override
    public boolean canContinueToUse() {
        return target != null && mob.getTarget() == null && !mob.level().isDarkOutside();
    }

    @Override
    public void tick() {
        ServerLevel level = (ServerLevel) mob.level();
        Neighbours.Settlement camp = Settlements.of(mob);
        if (!wanted(level, target, camp)) { // gone meanwhile
            target = null;
            return;
        }
        Vec3 c = Vec3.atCenterOf(target);
        double dx = mob.getX() - c.x, dz = mob.getZ() - c.z, up = target.getY() - mob.getY();
        if (dx * dx + dz * dz > 2.5 * 2.5 || up > 4 || up < -3) {
            if (++ticks > GIVE_UP) {
                skipped.add(target);
                target = null;
            } else ErrandGoal.walk(mob, target, 0.6);
            return;
        }
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(c);
        ItemStack tool = mob.getMainHandItem();
        TreeFelling.Tree tree = ChopWoodGoal.naturalTrunk(level, target) ? TreeFelling.find(level, target) : null;
        int total = tree != null ? 14 * 6 : Math.max(10, NpcBreaking.ticks(level.getBlockState(target), level, target, tool));
        if (++work % 10 == 0) mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        if (tree == null) NpcBreaking.crack(level, mob, target, work, total);
        if (work < total) return;
        if (tree != null) { // away from the fire
            TreeFelling.fell(level, target, tree, Direction.getApproximateNearest(target.getX() - mob.home().getX(), 0, target.getZ() - mob.home().getZ()), mob, tool);
        } else if (camp != null && camp.ware != null) { // the camp's stores take what it gives
            NpcBreaking.breakBlock(level, mob, target, tool);
            NpcBreaking.collect(mob, target, 3);
        } else { // no drops to litter the camp with
            level.destroyBlockProgress(mob.getId(), target, -1);
            level.destroyBlock(target, false, mob);
        }
        for (var p : level.getEntitiesOfClass(net.minecraft.server.level.ServerPlayer.class, mob.getBoundingBox().inflate(24))) TribeVisits.award(p, "tribe_clearing");
        target = null;
    }

    @Override
    public void stop() {
        if (target != null) ((ServerLevel) mob.level()).destroyBlockProgress(mob.getId(), target, -1);
        target = null;
    }
}
