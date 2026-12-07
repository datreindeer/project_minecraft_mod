package com.mechanical.capital;

import static com.mechanical.capital.ArcherKind.*;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

/**
 * Where the Archery Guild's people and targets are set (docs/capital-plan.md, "Archery Guild"). The guild and its range are not built
 * yet: every spot is a guess on the level 6 ground of the long green north of landmark 13 (plan 512, 5) and is moved here when they
 * exist. The firing line runs along z 0 facing north, the straw butts stand 22 blocks away at z -22. Each chunk sets those whose first
 * stop lies in it, as it is generated, checking the real blocks there (floor, two free blocks above, no fluid).
 */
final class CapitalArcherSpawns {
    private static final int S = 0, W = 90, N = 180, E = 270; // facing south, west, north, east (yaw)

    /** kind, plan x/z of each stop (one: a post, more: a route walked in a loop), the way to face at each stop. */
    private record Spot(ArcherKind kind, int[][] stops, int[] yaws) {}

    private static Spot post(ArcherKind k, int x, int z, int yaw) {
        return new Spot(k, new int[][] {{x, z}}, new int[] {yaw});
    }

    private static Spot walk(ArcherKind k, int x0, int z0, int yaw0, int x1, int z1, int yaw1) {
        return new Spot(k, new int[][] {{x0, z0}, {x1, z1}}, new int[] {yaw0, yaw1});
    }

    // ==================== THE ONE TABLE: move these when the guild and its range are built ====================
    private static final List<Spot> SPOTS = List.of(
            post(GUILDMASTER, 512, 5, N), // first row: always skin 0 and a man (see female/skin)
            // the firing line, all facing north: recruits west, longbows in the middle, crossbows east
            post(RECRUIT, 484, 0, N), post(RECRUIT, 488, 0, N), post(RECRUIT, 492, 0, N), post(RECRUIT, 496, 0, N),
            post(LONGBOW, 500, 0, N), post(LONGBOW, 504, 0, N), post(LONGBOW, 508, 0, N), post(LONGBOW, 512, 0, N), post(LONGBOW, 516, 0, N),
            post(CROSSBOW, 520, 0, N), post(CROSSBOW, 524, 0, N), post(CROSSBOW, 528, 0, N),
            // one straw butt a lane, facing back at the line
            post(TARGET, 484, -22, S), post(TARGET, 488, -22, S), post(TARGET, 492, -22, S), post(TARGET, 496, -22, S),
            post(TARGET, 500, -22, S), post(TARGET, 504, -22, S), post(TARGET, 508, -22, S), post(TARGET, 512, -22, S),
            post(TARGET, 516, -22, S), post(TARGET, 520, -22, S), post(TARGET, 524, -22, S), post(TARGET, 528, -22, S),
            // keepers: one block before a butt, then back behind the line
            walk(KEEPER, 488, -21, N, 486, 3, N), walk(KEEPER, 504, -21, N, 502, 3, N), walk(KEEPER, 520, -21, N, 522, 3, N),
            post(INSTRUCTOR, 490, 3, N), walk(INSTRUCTOR, 498, 3, N, 518, 3, N),
            // the workshops along the west side
            post(FLETCHER, 478, -4, E), post(FLETCHER, 478, -9, E), post(BOWYER, 478, -14, E), post(BOWYER, 478, -19, E),
            // behind the line
            post(HUNTER, 492, 9, W), post(HUNTER, 496, 10, S), post(FALCONER, 508, 9, E));

    /** Gender and skin from the spot itself, so every world has the same people. */
    private static boolean female(Spot s) {
        return s.kind != GUILDMASTER && s.kind != TARGET && (SPOTS.indexOf(s) & 1) != 0;
    }

    private static int skin(Spot s) {
        return s.kind == GUILDMASTER || s.kind == TARGET ? 0 : (SPOTS.indexOf(s) * 3 + 1) % ArcherKind.SKINS;
    }

    /** The standing block near column (x, z) from floor y up out of the ground / down off the air: solid under, two free above, no fluid. */
    private static @Nullable BlockPos stand(ServerLevelAccessor level, int x, int z, int y) {
        BlockPos at = new BlockPos(x, y, z);
        for (int i = 0; i < 8 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); i++) at = at.above();
        while (at.getY() > y - 6 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty() && level.getFluidState(at.below()).isEmpty()) at = at.below();
        boolean floor = !level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty();
        boolean free = level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty();
        return floor && free && level.getFluidState(at).isEmpty() ? at : null;
    }

    /** Sets the archers whose first stop lies in chunk c, as it is generated (each chunk once, so each one once). */
    static void man(ServerLevelAccessor level, BlockPos centre, int base, ChunkPos c) {
        for (Spot s : SPOTS) {
            if (!CapitalPatrols.in(centre, s.stops[0][0], s.stops[0][1], c)) continue;
            int y = CapitalPatrols.floor(base, s.stops[0][0], s.stops[0][1]);
            if (y == Integer.MIN_VALUE) continue;
            BlockPos first = stand(level, centre.getX() + s.stops[0][0], centre.getZ() + s.stops[0][1], y);
            if (first == null) continue;
            List<BlockPos> stops = new ArrayList<>();
            List<Integer> yaws = new ArrayList<>();
            stops.add(first);
            yaws.add(s.yaws[0]);
            for (int i = 1; i < s.stops.length; i++) {
                int yy = CapitalPatrols.floor(base, s.stops[i][0], s.stops[i][1]);
                if (yy == Integer.MIN_VALUE) break;
                stops.add(new BlockPos(centre.getX() + s.stops[i][0], yy, centre.getZ() + s.stops[i][1]));
                yaws.add(s.yaws[i]);
            }
            if (stops.size() == s.stops.length) CapitalArcher.spawn(level, s.kind, female(s), skin(s), stops, yaws);
        }
    }

    /** Takes away the archers that began in chunk c before /capital rebuild sets them again (found round their route, by where they began). */
    static void clear(ServerLevel level, BlockPos centre, ChunkPos c) {
        long key = c.pack();
        for (Spot s : SPOTS) {
            if (!CapitalPatrols.in(centre, s.stops[0][0], s.stops[0][1], c)) continue;
            AABB box = new AABB(centre.getX() + s.stops[0][0] - 60, level.getMinY(), centre.getZ() + s.stops[0][1] - 60, centre.getX() + s.stops[0][0] + 61, level.getMaxY() + 1,
                    centre.getZ() + s.stops[0][1] + 61);
            level.getEntitiesOfClass(CapitalArcher.class, box, e -> e.origin == key).forEach(Entity::discard);
        }
    }

    private CapitalArcherSpawns() {}
}
