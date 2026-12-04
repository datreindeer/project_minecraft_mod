package com.mechanical.capital;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.dashboard.Landmarks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

/**
 * The Capital closed, for now (docs/capital-plan.md): every gate's portcullis is let down and kept down (its windlass is
 * locked when the gatehouse is built), two guards stand either side of the way in before it, and the Captain of the Guard
 * in the middle in front.
 */
public final class CapitalGate {
    /** Where they stand in a gate's frame (u along the wall, v out from the wall's line; the grille is at v 13). */
    private static final int GUARD_U = 4, GUARD_V = 15, CAPTAIN_V = 18;

    /** Sets the guards of a ring built in a loaded world, taking away any already there. */
    static void man(ServerLevel level, CapitalRing.Ring ring) {
        for (CapitalRing.Gate g : ring.gates()) {
            BlockPos mid = ring.centre().offset(g.x(), 0, g.z());
            Direction out = g.out();
            level.getEntitiesOfClass(CapitalGuard.class, new AABB(mid.getX() - 12, g.y() - 4, mid.getZ() - 12, mid.getX() + 12, g.y() + 6, mid.getZ() + 12)
                    .expandTowards(out.getStepX() * 20, 0, out.getStepZ() * 20)).forEach(Entity::discard);
            post(level, ring.centre(), g, null);
        }
        Mechanical.LOGGER.info("The Capital's {} gates are shut and guarded", ring.gates().size());
    }

    /** Sets the guards whose post lies in chunk c, as it is generated (each chunk once, so each guard once). */
    static void man(ServerLevelAccessor level, BlockPos centre, List<CapitalRing.Gate> gates, ChunkPos c) {
        for (CapitalRing.Gate g : gates) post(level, centre, g, c);
    }

    private static void post(ServerLevelAccessor level, BlockPos centre, CapitalRing.Gate g, @Nullable ChunkPos only) {
        BlockPos mid = centre.offset(g.x(), 0, g.z());
        Direction out = g.out(), along = out.getClockWise();
        float yaw = out.toYRot();
        for (int side : new int[] {-1, 1})
            place(level, only, CapitalGuard.GUARD.get(), mid.relative(out, GUARD_V).relative(along, side * GUARD_U), g.y(), yaw);
        if (place(level, only, CapitalGuard.CAPTAIN.get(), mid.relative(out, CAPTAIN_V), g.y(), yaw))
            Landmarks.found("capital", centre.getX(), centre.getZ());
    }

    /** Sets one at its post (only if it lies in chunk {@code only}, where given); true if set. */
    private static boolean place(ServerLevelAccessor level, @Nullable ChunkPos only, EntityType<CapitalGuard> type, BlockPos column, int floor, float yaw) {
        if (only != null && (column.getX() >> 4 != only.x() || column.getZ() >> 4 != only.z())) return false;
        BlockPos at = column.atY(floor);
        for (int i = 0; i < 8 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); i++) at = at.above();
        while (at.getY() > floor - 6 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()) at = at.below();
        CapitalGuard guard = type.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (guard == null) return false;
        guard.setUp(at, yaw);
        guard.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.STRUCTURE, null);
        level.addFreshEntity(guard);
        return true;
    }

    private CapitalGate() {}
}
