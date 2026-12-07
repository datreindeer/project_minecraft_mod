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
 * Where the Cathedral's and the Temple's people are set (docs/capital-plan.md, "Cathedral and Temple"). Neither building is built yet:
 * every spot is a guess on the bare landmark plot (15 at plan 60, -380; 16 at 397, -330) and is moved here when they stand. Each chunk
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

    // ==================== THE ONE TABLE: move these when the cathedral and the temple are built ====================
    // activities (scripts/gen_capital_clerics.py KINDS): priest 0 read 1 bless 2 censer; monk, sister 0 pray 1 read;
    // gravekeeper 0 sweep 1 lantern; mourner 0 stand 1 kneel; pilgrim 0 kneel 1 staff; paladin 0 guard 1 vigil;
    // elder 0 meditate 1 bless; temple priest 0 bless 1 meditate 2 read; acolyte 0 meditate 1 offering; shrine keeper 0 shrine 1 censer
    static final List<Spot> SPOTS = List.of(
            // the Cathedral: the nave runs north from the two towers (the doors face south), the transept crosses at z -420
            post(ARCHBISHOP, 0, 59, -440, S),
            post(PRIEST, 0, 50, -428, S), post(PRIEST, 1, 59, -328, S), walk(PRIEST, 2, 52, -415, S, 52, -375, N),
            post(MONK, 0, 28, -424, E), post(MONK, 1, 26, -414, E),
            post(SISTER, 0, 90, -424, W), walk(SISTER, 1, 92, -414, W, 70, -400, S),
            post(CHORISTER, 0, 54, -433, S), post(CHORISTER, 0, 59, -433, S), post(CHORISTER, 0, 64, -433, S),
            post(CHOIRCHILD, 0, 56, -430, S), post(CHOIRCHILD, 0, 59, -430, S), post(CHOIRCHILD, 0, 62, -430, S),
            post(BELLRINGER, 0, 43, -331, S), post(BELLRINGER, 0, 76, -331, S), // under the towers
            post(PALADIN, 0, 56, -319, S), post(PALADIN, 0, 63, -319, S), post(PALADIN, 1, 70, -440, W),
            walk(PILGRIM, 1, 59, -296, N, 60, -323, N), post(PILGRIM, 0, 52, -314, N),
            // the graveyard, east of the nave
            post(GRAVEDIGGER, 0, 100, -392, N), walk(GRAVEKEEPER, 1, 92, -350, E, 112, -378, W), post(GRAVEKEEPER, 0, 110, -394, N),
            post(MOURNER, 0, 96, -370, N), post(MOURNER, 1, 106, -362, N), post(MOURNER, 0, 108, -384, W),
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
