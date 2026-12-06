package com.mechanical.capital;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.dashboard.Landmarks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

/**
 * The Capital closed, for now (docs/capital-plan.md): every gate's portcullis is let down and kept down (its windlass is
 * locked when the gatehouse is built), two guards stand either side of the way in before it (a mix of guards, spearmen and halberdiers), crossbowmen
 * behind them, and the Captain of the Guard in the middle in front with his Sergeant beside him.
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

    /** The two rank-and-file guards of a gate's left and right, by the gate's place: a gate keeps its own mix. */
    private static final GuardKind[][] PAIRS = {{GuardKind.GUARD, GuardKind.GUARD}, {GuardKind.SPEARMAN, GuardKind.SPEARMAN},
            {GuardKind.HALBERDIER, GuardKind.SPEARMAN}, {GuardKind.SPEARMAN, GuardKind.HALBERDIER}};

    private static void post(ServerLevelAccessor level, BlockPos centre, CapitalRing.Gate g, @Nullable ChunkPos only) {
        BlockPos mid = centre.offset(g.x(), 0, g.z());
        Direction out = g.out(), along = out.getClockWise();
        float yaw = out.toYRot();
        GuardKind[] pair = PAIRS[Math.floorMod(g.x() * 31 + g.z() * 17, PAIRS.length)];
        for (int i = 0; i < 2; i++) {
            int side = i == 0 ? -1 : 1;
            place(level, only, pair[i], mid.relative(out, GUARD_V).relative(along, side * GUARD_U), g.y(), yaw);
            place(level, only, GuardKind.CROSSBOWMAN, mid.relative(out, CAPTAIN_V + 3).relative(along, side * (GUARD_U + 3)), g.y(), yaw);
        }
        place(level, only, GuardKind.SERGEANT, mid.relative(out, CAPTAIN_V).relative(along, 3), g.y(), yaw);
        if (place(level, only, GuardKind.CAPTAIN, mid.relative(out, CAPTAIN_V), g.y(), yaw))
            Landmarks.found("capital", centre.getX(), centre.getZ());
    }

    /** Sets one at its post (only if it lies in chunk {@code only}, where given); true if set. */
    static boolean place(ServerLevelAccessor level, @Nullable ChunkPos only, GuardKind kind, BlockPos column, int floor, float yaw) {
        if (only != null && (column.getX() >> 4 != only.x() || column.getZ() >> 4 != only.z())) return false;
        return CapitalGuard.postUp(level, kind, column, floor, yaw) != null;
    }

    private CapitalGate() {}
}
