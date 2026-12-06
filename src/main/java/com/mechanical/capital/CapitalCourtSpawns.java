package com.mechanical.capital;

import static com.mechanical.capital.CourtKind.FOOTMAN;
import static com.mechanical.capital.CourtKind.KING;
import static com.mechanical.capital.CourtKind.MAID;
import static com.mechanical.capital.CourtKind.PAGE;
import static com.mechanical.capital.CourtKind.PRINCE;
import static com.mechanical.capital.CourtKind.PRINCESS;
import static com.mechanical.capital.CourtKind.QUEEN;
import static com.mechanical.capital.CourtKind.STEWARD;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

/**
 * Where the royal family and the servants of the castle are set (docs/capital-plan.md, "Court and servants"), as plan
 * coordinates (blocks from the city's middle) in the castle district round the keep (door at z -453, its wall z -460). The
 * castle is not hand-built yet, so these are guesses on the shaped ground: move them here once it is. Each is set once, by the
 * chunk its first waypoint lies in, as that chunk is generated.
 */
final class CapitalCourtSpawns {
    /** One waypoint stands at a post; more is a route looped (the first is the seat/start). Waypoints: plan x, z. */
    private record Spot(CourtKind kind, float yaw, int[][] route) {}

    private static final float SOUTH = Direction.SOUTH.toYRot();

    private static final List<Spot> SPOTS = List.of(
            new Spot(KING, SOUTH, new int[][] {{-236, -447}, {-244, -436}, {-224, -436}}),
            new Spot(QUEEN, SOUTH, new int[][] {{-228, -447}, {-218, -438}, {-236, -438}}),
            new Spot(PRINCE, SOUTH, new int[][] {{-210, -420}, {-200, -410}, {-215, -400}}),
            new Spot(PRINCESS, SOUTH, new int[][] {{-226, -443}}),
            new Spot(STEWARD, SOUTH, new int[][] {{-240, -436}, {-210, -436}, {-210, -415}}),
            new Spot(MAID, SOUTH, new int[][] {{-250, -425}, {-250, -410}}),
            new Spot(MAID, SOUTH, new int[][] {{-205, -440}, {-195, -440}}),
            new Spot(MAID, SOUTH, new int[][] {{-200, -390}, {-180, -390}}),
            new Spot(FOOTMAN, SOUTH, new int[][] {{-243, -451}}),
            new Spot(FOOTMAN, SOUTH, new int[][] {{-221, -451}}),
            new Spot(PAGE, SOUTH, new int[][] {{-190, -380}, {-190, -410}, {-232, -438}}),
            new Spot(PAGE, SOUTH, new int[][] {{-185, -380}, {-215, -420}, {-236, -440}}));

    private CapitalCourtSpawns() {}

    /** Sets the court members that begin in chunk c. */
    static void man(ServerLevelAccessor level, BlockPos centre, int base, ChunkPos c) {
        for (Spot s : SPOTS) {
            if (!CapitalPatrols.in(centre, s.route[0][0], s.route[0][1], c)) continue;
            List<BlockPos> route = new ArrayList<>();
            for (int[] w : s.route) {
                int y = CapitalPatrols.floor(base, w[0], w[1]);
                if (y == Integer.MIN_VALUE) break;
                route.add(new BlockPos(centre.getX() + w[0], y, centre.getZ() + w[1]));
            }
            if (route.size() == s.route.length) CapitalCourt.spawn(level, s.kind, route, s.yaw);
        }
    }

    /** Takes away what began in chunk c before /capital rebuild sets them again (found round the castle, by where they began). */
    static void clear(ServerLevel level, BlockPos centre, ChunkPos c) {
        long key = c.pack();
        for (Spot s : SPOTS) {
            if (!CapitalPatrols.in(centre, s.route[0][0], s.route[0][1], c)) continue;
            AABB box = new AABB(centre.getX() + s.route[0][0] - 80, level.getMinY(), centre.getZ() + s.route[0][1] - 80, centre.getX() + s.route[0][0] + 81,
                    level.getMaxY() + 1, centre.getZ() + s.route[0][1] + 81);
            level.getEntitiesOfClass(CapitalCourt.class, box, e -> e.origin == key).forEach(Entity::discard);
        }
    }
}
