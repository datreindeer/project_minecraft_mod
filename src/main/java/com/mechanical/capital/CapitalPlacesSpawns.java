package com.mechanical.capital;

import static com.mechanical.capital.TownRole.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

/**
 * Where the people of the special places are set (docs/capital-plan.md, "Special places"). None of these places is hand-built yet:
 * every spot is a guess round its landmark on the plan and is moved here when the building exists. Each chunk sets the people whose
 * first stop lies in it, as it is generated; a spot that is blocked (a generic house, water) moves to free ground nearby in the same
 * chunk, or the person is left out. The thieves' market is meant to be underground: until there are tunnels it is a back alley.
 */
final class CapitalPlacesSpawns {
    private static final int S = 0, W = 90, N = 180, E = 270; // facing south, west, north, east (yaw)

    /** role, plan x/z of each stop (one: a post, more: a route walked in a loop), the way to face at each stop. */
    private record Spot(TownRole role, int[][] stops, int[] yaws) {}

    private static Spot post(TownRole r, int x, int z, int yaw) {
        return new Spot(r, new int[][] {{x, z}}, new int[] {yaw});
    }

    private static Spot walk(TownRole r, int x0, int z0, int yaw0, int x1, int z1, int yaw1) {
        return new Spot(r, new int[][] {{x0, z0}, {x1, z1}}, new int[] {yaw0, yaw1});
    }

    // ==================== THE ONE TABLE: move these when the places are built ====================
    private static final List<Spot> SPOTS = List.of(
            // bank / exchange (landmark 8 at -138, 62)
            post(BANKER, -138, 60, S), post(CLERK, -143, 61, S), post(CLERK, -133, 61, S), post(MONEYCOUNTER, -140, 65, S),
            post(BANKGUARD, -141, 70, S), post(BANKGUARD, -135, 70, S),
            // ordering hall (9 at -118, 190)
            post(ORDERCLERK, -121, 190, S), post(ORDERCLERK, -115, 190, S),
            // library (17 at 55, -185)
            post(LIBRARIAN, 50, -190, N), post(LIBRARIAN, 61, -190, N), post(SCHOLAR, 51, -183, S), post(SCHOLAR, 55, -183, S), post(SCHOLAR, 59, -181, N),
            post(MAPMAKER, 62, -183, W),
            // arena (18 at -425, 245)
            post(GLADIATOR, -427, 245, E), post(GLADIATOR, -423, 245, W), post(GLADIATOR, -425, 252, N), post(ANNOUNCER, -425, 236, S),
            post(BETTAKER, -415, 240, E), post(BETTAKER, -415, 250, E),
            // prison (22 at -125, 484)
            post(WARDEN, -125, 478, S), walk(JAILER, -132, 484, N, -118, 484, N), post(PRISONER, -131, 489, N), post(PRISONER, -127, 489, N),
            post(PRISONER, -123, 489, N), post(PRISONER, -119, 489, N),
            // barracks (21 at 88, 492): two tables, eating and dicing, facing each other across them
            walk(DRILLSERGEANT, 80, 484, S, 96, 484, S), post(SOLDIER, 82, 492, S), post(SOLDIER, 82, 494, N), post(SOLDIER, 85, 492, S),
            post(DICER, 93, 492, S), post(DICER, 93, 494, N),
            // stables (23 at -515, 181)
            post(STABLEMASTER, -515, 184, S),
            // travel quay (11 at 455, 278 is the water off it; the landing is about x 475, the river to the west)
            post(FERRYMAN, 477, 266, W), post(FERRYMAN, 476, 290, W), post(CAPTAIN, 480, 260, W), post(BOATCLERK, 484, 284, W),
            // inns (20): the first has everyone, the others a few each
            post(BARD, 52, 241, S), post(CARDPLAYER, 48, 246, S), post(CARDPLAYER, 48, 248, N), post(DRUNK, 56, 248, W),
            walk(SERVER, 50, 244, W, 55, 245, E), post(TRAVELLER, 57, 241, W),
            post(BARD, -70, 411, S), walk(SERVER, -72, 414, W, -66, 415, E), post(DRUNK, -65, 418, W), post(TRAVELLER, -75, 417, E),
            post(CARDPLAYER, -524, 233, S), post(CARDPLAYER, -524, 235, N), walk(SERVER, -521, 232, W, -527, 230, E), post(DRUNK, -519, 236, W),
            post(BARD, 452, -108, S), post(TRAVELLER, 449, -104, E), post(CARDPLAYER, 455, -104, S), post(CARDPLAYER, 455, -102, N),
            // thieves' market (28 at 80, 348), a back alley for now
            post(FENCE, 78, 346, S), post(DEALER, 83, 348, W), post(SMUGGLER, 76, 352, E), walk(PICKPOCKET, 74, 345, E, 86, 351, W),
            post(DEALER, 84, 354, N),
            // the slum (25 at 125, 420)
            post(BEGGAR, 122, 418, S), post(BEGGAR, 131, 424, W), post(BEGGAR, 116, 428, E),
            walk(URCHIN, 120, 422, E, 132, 416, W), walk(URCHIN, 128, 428, N, 118, 414, S), walk(URCHIN, 112, 420, E, 124, 432, N));

    /** Solid dry floor and two free blocks above. */
    private static boolean free(ServerLevelAccessor level, BlockPos p) {
        return !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty()
                && level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                && level.getFluidState(p).isEmpty() && level.getFluidState(p.below()).isEmpty();
    }

    /**
     * The nearest standing place to column (x, z) at about floor y, in the same chunk, with the cell they face open too (their table or
     * counter stands there); rings outwards up to 6 blocks. Null if there is none.
     */
    static @Nullable BlockPos stand(ServerLevelAccessor level, int x, int z, int y, int yaw) {
        Direction facing = Direction.fromYRot(yaw);
        for (int r = 0; r <= 6; r++)
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r || (x + dx) >> 4 != x >> 4 || (z + dz) >> 4 != z >> 4) continue;
                    for (int dy : new int[] {0, 1, -1}) {
                        BlockPos p = new BlockPos(x + dx, y + dy, z + dz), ahead = p.relative(facing);
                        boolean here = ahead.getX() >> 4 == x >> 4 && ahead.getZ() >> 4 == z >> 4;
                        if (free(level, p) && (!here || level.getBlockState(ahead).getCollisionShape(level, ahead).isEmpty())) return p;
                    }
                }
        return null;
    }

    /** Sets the people whose first stop lies in chunk c, as it is generated (each chunk once, so each person once). */
    static void man(ServerLevelAccessor level, BlockPos centre, int base, ChunkPos c) {
        Set<BlockPos> taken = new HashSet<>();
        for (int n = 0; n < SPOTS.size(); n++) {
            Spot s = SPOTS.get(n);
            if (!CapitalPatrols.in(centre, s.stops[0][0], s.stops[0][1], c)) continue;
            int y = CapitalPatrols.floor(base, s.stops[0][0], s.stops[0][1]);
            if (y == Integer.MIN_VALUE) continue;
            BlockPos first = stand(level, centre.getX() + s.stops[0][0], centre.getZ() + s.stops[0][1], y, s.yaws[0]);
            if (first == null || !taken.add(first)) continue;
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
            // gender and skin from the spot itself, so every world has the same people
            if (stops.size() == s.stops.length) CapitalTownsperson.spawn(level, s.role, (n & 1) != 0, n * 3 + 1, stops, yaws);
        }
    }

    /** Takes away the people who began in chunk c before /capital rebuild sets them again. */
    static void clear(ServerLevel level, BlockPos centre, ChunkPos c) {
        long key = c.pack();
        for (Spot s : SPOTS) {
            if (!CapitalPatrols.in(centre, s.stops[0][0], s.stops[0][1], c)) continue;
            AABB box = new AABB(centre.getX() + s.stops[0][0] - 60, level.getMinY(), centre.getZ() + s.stops[0][1] - 60, centre.getX() + s.stops[0][0] + 61, level.getMaxY() + 1,
                    centre.getZ() + s.stops[0][1] + 61);
            level.getEntitiesOfClass(CapitalTownsperson.class, box, e -> e.origin == key).forEach(Entity::discard);
        }
    }

    private CapitalPlacesSpawns() {}
}
