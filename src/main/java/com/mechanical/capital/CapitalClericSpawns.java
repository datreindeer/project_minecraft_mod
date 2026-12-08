package com.mechanical.capital;

import static com.mechanical.capital.ClericKind.*;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

/**
 * Where the Temple's people are set (docs/capital-plan.md, "Cathedral and Temple"); the Cathedral's stand at their posts by its furniture
 * ({@link CapitalCathedral#POSTS}, set by its build). The Temple is not built yet: every spot is a guess on the bare landmark plot (16 at
 * 397, -330) and is moved here when it stands. Each chunk
 * sets those whose first stop lies in it, as it is generated, checking the real blocks there (floor, two free blocks above, no fluid).
 */
final class CapitalClericSpawns {
    private static final int S = 0, W = 90, N = 180, E = 270; // facing south, west, north, east (yaw)

    /** kind, activity, plan x/z of each stop (one: a post, more: a route walked in a loop), the way to face at each stop. */
    record Spot(ClericKind kind, int activity, int[][] stops, int[] yaws) {}

    private static Spot post(ClericKind k, int act, int x, int z, int yaw) {
        return new Spot(k, act, new int[][] {{x, z}}, new int[] {yaw});
    }

    private static Spot walk(ClericKind k, int act, int x0, int z0, int yaw0, int x1, int z1, int yaw1) {
        return new Spot(k, act, new int[][] {{x0, z0}, {x1, z1}}, new int[] {yaw0, yaw1});
    }

    // ==================== THE ONE TABLE: move these when the temple is built ====================
    // activities (scripts/gen_capital_clerics.py KINDS): priest 0 read 1 bless 2 censer; monk, sister 0 pray 1 read;
    // gravekeeper 0 sweep 1 lantern; mourner 0 stand 1 kneel; pilgrim 0 kneel 1 staff; paladin 0 guard 1 vigil;
    // elder 0 meditate 1 bless; temple priest 0 bless 1 meditate 2 read; acolyte 0 meditate 1 offering; shrine keeper 0 shrine 1 censer
    static final List<Spot> SPOTS = List.of(
            // the Temple in its park
            post(ELDER, 0, 397, -345, S),
            post(TEMPLE_PRIEST, 0, 397, -298, S), post(TEMPLE_PRIEST, 2, 386, -340, E), walk(TEMPLE_PRIEST, 1, 408, -340, W, 418, -300, S),
            post(ACOLYTE, 0, 393, -337, N), post(ACOLYTE, 0, 401, -337, N), walk(ACOLYTE, 1, 397, -310, N, 397, -332, N),
            post(SHRINEKEEPER, 0, 397, -354, N), walk(SHRINEKEEPER, 1, 376, -310, S, 376, -345, N));

    /** Gender from the spot itself, so every world has the same people; the head of each house is a set one. */
    private static boolean female(Spot s, int i) {
        return s.kind == ELDER || s.kind != ARCHBISHOP && (i & 1) != 0;
    }

    /** Sets those whose first stop lies in chunk c, as it is generated (each chunk once, so each of them once). */
    static void man(ServerLevelAccessor level, BlockPos centre, int base, ChunkPos c) {
        for (int n = 0; n < SPOTS.size(); n++) {
            Spot s = SPOTS.get(n);
            if (!CapitalPatrols.in(centre, s.stops[0][0], s.stops[0][1], c)) continue;
            int y = CapitalPatrols.floor(base, s.stops[0][0], s.stops[0][1]);
            if (y == Integer.MIN_VALUE) continue;
            BlockPos first = CapitalMageSpawns.stand(level, centre.getX() + s.stops[0][0], centre.getZ() + s.stops[0][1], y);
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
            if (stops.size() == s.stops.length) CapitalCleric.spawn(level, s.kind, female(s, n), (n * 3 + 1) % ClericKind.SKINS, s.activity, stops, yaws);
        }
    }

    /** Takes away those that began in chunk c before /capital rebuild sets them again (found round their route, by where they began). */
    static void clear(ServerLevel level, BlockPos centre, ChunkPos c) {
        long key = c.pack();
        for (Spot s : SPOTS) {
            if (!CapitalPatrols.in(centre, s.stops[0][0], s.stops[0][1], c)) continue;
            AABB box = new AABB(centre.getX() + s.stops[0][0] - 60, level.getMinY(), centre.getZ() + s.stops[0][1] - 60, centre.getX() + s.stops[0][0] + 61, level.getMaxY() + 1,
                    centre.getZ() + s.stops[0][1] + 61);
            level.getEntitiesOfClass(CapitalCleric.class, box, e -> e.origin == key).forEach(Entity::discard);
        }
    }

    private CapitalClericSpawns() {}
}
