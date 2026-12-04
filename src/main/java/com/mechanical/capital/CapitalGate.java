package com.mechanical.capital;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;

/**
 * The Capital closed, for now (docs/capital-plan.md): every gate's portcullis let down and kept down, two guards either
 * side of the way in before it, and the Captain of the Guard standing in the middle in front. Run again it puts back
 * whoever is missing.
 */
public final class CapitalGate {
    /** Where they stand in a gate's frame (u along the wall, v out from the wall's line; the grille is at v 13). */
    private static final int GUARD_U = 4, GUARD_V = 15, CAPTAIN_V = 18;

    public static void man(ServerLevel level, CapitalRing.Ring ring) {
        for (CapitalRing.Gate g : ring.gates()) {
            BlockPos mid = ring.centre().offset(g.x(), 0, g.z());
            Direction out = g.out(), along = out.getClockWise();
            lock(level, mid.offset(out.getStepX() * 12, 0, out.getStepZ() * 12), g.y());
            float yaw = out.toYRot();
            BlockPos front = mid.relative(out, CAPTAIN_V);
            level.getEntitiesOfClass(CapitalGuard.class, new AABB(mid.getX() - 12, g.y() - 4, mid.getZ() - 12, mid.getX() + 12, g.y() + 6, mid.getZ() + 12)
                    .expandTowards(out.getStepX() * 20, 0, out.getStepZ() * 20)).forEach(e -> e.discard());
            for (int side : new int[] {-1, 1})
                place(level, CapitalGuard.GUARD.get(), mid.relative(out, GUARD_V).relative(along, side * GUARD_U), g.y(), yaw);
            place(level, CapitalGuard.CAPTAIN.get(), front, g.y(), yaw);
        }
        Mechanical.LOGGER.info("The Capital's {} gates are shut and guarded", ring.gates().size());
    }

    /** The windlass over the gate's passage, found up its column, set to keep the grille down. */
    private static void lock(ServerLevel level, BlockPos column, int floor) {
        for (int y = floor + 10; y < floor + 90; y++)
            if (level.getBlockEntity(column.atY(y)) instanceof GateWinchBlockEntity be) {
                be.locked = true;
                be.setChanged();
                return;
            }
        Mechanical.LOGGER.warn("No gate windlass over {}", column);
    }

    private static void place(ServerLevel level, EntityType<CapitalGuard> type, BlockPos column, int floor, float yaw) {
        BlockPos at = column.atY(floor);
        for (int i = 0; i < 8 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); i++) at = at.above();
        while (at.getY() > floor - 6 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()) at = at.below();
        CapitalGuard guard = type.create(level, EntitySpawnReason.STRUCTURE);
        if (guard == null) return;
        guard.setUp(at, yaw);
        level.addFreshEntity(guard);
    }

    private CapitalGate() {}
}
