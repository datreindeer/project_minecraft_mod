package com.mechanical.capital;

import static com.mechanical.capital.GuardKind.CROSSBOWMAN;
import static com.mechanical.capital.GuardKind.GENERAL;
import static com.mechanical.capital.GuardKind.GUARD;
import static com.mechanical.capital.GuardKind.HALBERDIER;
import static com.mechanical.capital.GuardKind.ROYAL_CHAMPION;
import static com.mechanical.capital.GuardKind.ROYAL_GUARD;
import static com.mechanical.capital.GuardKind.ROYAL_SHIELD;
import static com.mechanical.capital.GuardKind.SERGEANT;
import static com.mechanical.capital.GuardKind.SPEARMAN;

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
 * The guards inside the Capital's walls (docs/capital-plan.md, "Patrols and squads"): solo patrols walking straight street
 * runs, a squad marching the Parade, the castle's posted royal guards, its royal squad and the General. Every place is a
 * fixed plan coordinate (blocks from the city's middle) read off plan.png: street runs of one level only, so no stairs on
 * a route. Each is set once, by the chunk its first waypoint or post lies in, as that chunk is generated.
 */
final class CapitalPatrols {
    /** A guard standing at a post (plan x, z), facing yaw. */
    private record Post(GuardKind kind, int x, int z, float yaw) {}

    /** One kind patrols alone; more is a squad, the first its leader. Route: plan x, z per waypoint. */
    record Patrol(List<GuardKind> kinds, int[][] route) {}

    private static final float SOUTH = Direction.SOUTH.toYRot();

    private static final List<Post> POSTS = List.of(
            // the castle's inner gate (the long stair at -190, -363): a pair on the bailey side, a champion further in facing the door
            new Post(ROYAL_GUARD, -197, -371, SOUTH), new Post(ROYAL_SHIELD, -183, -371, SOUTH), new Post(ROYAL_CHAMPION, -190, -400, SOUTH),
            // the keep's front on the inner bailey (z -460 is its wall): a pair at the door, the General out on the courtyard before it
            new Post(ROYAL_GUARD, -240, -453, SOUTH), new Post(ROYAL_SHIELD, -224, -453, SOUTH), new Post(GENERAL, -232, -444, SOUTH));

    static final List<Patrol> PATROLS = List.of(
            // solo, rank and file: common (towards the south gate, the Great Square, the inns' street), harbour, slum, east
            new Patrol(List.of(SPEARMAN), new int[][] {{12, 483}, {12, 557}}),
            new Patrol(List.of(GUARD), new int[][] {{-33, 120}, {41, 120}}),
            new Patrol(List.of(HALBERDIER), new int[][] {{-12, 347}, {-12, 421}}),
            new Patrol(List.of(GUARD), new int[][] {{356, 94}, {356, 133}}),
            new Patrol(List.of(SPEARMAN), new int[][] {{310, 408}, {346, 408}}),
            new Patrol(List.of(HALBERDIER), new int[][] {{55, 504}, {129, 504}}),
            new Patrol(List.of(GUARD), new int[][] {{287, -184}, {343, -184}}),
            // the city squad: down the Parade from below the castle gate
            new Patrol(List.of(SERGEANT, SPEARMAN, HALBERDIER, CROSSBOWMAN), new int[][] {{-190, -226}, {-190, -112}}),
            // the royal squad: along the outer bailey under the castle
            new Patrol(List.of(ROYAL_CHAMPION, ROYAL_GUARD, ROYAL_GUARD, ROYAL_GUARD), new int[][] {{-330, -348}, {-120, -348}}));

    static boolean in(BlockPos centre, int x, int z, ChunkPos c) {
        return (centre.getX() + x) >> 4 == c.x() && (centre.getZ() + z) >> 4 == c.z();
    }

    /** The first block over the paving at plan (x, z), or Integer.MIN_VALUE off the plan. */
    static int floor(int base, int x, int z) {
        int l = CapitalPlan.PLAN.level(x, z);
        return l < 0 ? Integer.MIN_VALUE : base + l + CapitalStreetLife.lift(x, z) + 1;
    }

    /** Sets the posts and patrols that begin in chunk c, as it is generated (each chunk once, so each guard once). */
    static void man(ServerLevelAccessor level, BlockPos centre, int base, ChunkPos c) {
        CapitalCourtSpawns.man(level, centre, base, c);
        CapitalCommonerSpawns.man(level, centre, base, c); // the common folk on the streets
        for (Post p : POSTS) {
            int y = floor(base, p.x, p.z);
            if (y != Integer.MIN_VALUE && in(centre, p.x, p.z, c))
                CapitalGuard.postUp(level, p.kind, centre.offset(p.x, 0, p.z), y, p.yaw);
        }
        for (Patrol p : PATROLS) {
            if (!in(centre, p.route[0][0], p.route[0][1], c)) continue;
            List<BlockPos> route = new ArrayList<>();
            for (int[] w : p.route) {
                int y = floor(base, w[0], w[1]);
                if (y == Integer.MIN_VALUE) break;
                route.add(new BlockPos(centre.getX() + w[0], y, centre.getZ() + w[1]));
            }
            if (route.size() != p.route.length) continue;
            if (p.kinds.size() == 1) CapitalGuard.spawnSolo(level, p.kinds.get(0), route);
            else CapitalGuard.spawnSquad(level, p.kinds.get(0), p.kinds.subList(1, p.kinds.size()), route);
        }
    }

    /**
     * Takes away the patrols that began in chunk c before /capital rebuild sets them again (they may have walked off, so by
     * where they began, found round their route; any that stand in a chunk not loaded are missed).
     */
    static void clear(ServerLevel level, BlockPos centre, ChunkPos c) {
        long key = c.pack();
        for (Patrol p : PATROLS) {
            if (!in(centre, p.route[0][0], p.route[0][1], c)) continue;
            int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = x0, z1 = x1;
            for (int[] w : p.route) {
                x0 = Math.min(x0, w[0]);
                x1 = Math.max(x1, w[0]);
                z0 = Math.min(z0, w[1]);
                z1 = Math.max(z1, w[1]);
            }
            AABB box = new AABB(centre.getX() + x0 - 70, level.getMinY(), centre.getZ() + z0 - 70, centre.getX() + x1 + 71, level.getMaxY() + 1, centre.getZ() + z1 + 71);
            level.getEntitiesOfClass(CapitalGuard.class, box, g -> g.mode() != 0 && g.origin == key).forEach(Entity::discard);
        }
    }

    private CapitalPatrols() {}
}
