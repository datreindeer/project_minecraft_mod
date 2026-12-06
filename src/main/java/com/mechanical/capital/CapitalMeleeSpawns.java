package com.mechanical.capital;

import static com.mechanical.capital.MeleeKind.*;
import static com.mechanical.capital.MeleeKind.Act.*;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

/**
 * Where the Melee Guild's people are set (docs/capital-plan.md, "Melee Guild"). The hall is not built yet: they stand on the flagged yard
 * south of the guild's plot (landmark 12 at plan -295, 3; level 14), the sparring pairs in and around the plan's rings, and are moved here
 * when the hall exists. Each chunk sets those whose first stop lies in it, as it is generated, checking the real blocks there.
 */
final class CapitalMeleeSpawns {
    private static final int S = 0, W = 90, N = 180, E = 270; // facing south, west, north, east (yaw)

    /** kind, what it does, plan x/z of each stop (one: a post, more: a route walked in a loop), the way to face at each stop. */
    record Spot(MeleeKind kind, MeleeKind.Act act, int[][] stops, int[] yaws) {}

    private static Spot post(MeleeKind k, MeleeKind.Act a, int x, int z, int yaw) {
        return new Spot(k, a, new int[][] {{x, z}}, new int[] {yaw});
    }

    // ==================== THE ONE TABLE: move these when the guild's hall is built ====================
    static final List<Spot> SPOTS = List.of(
            // the guildmaster before the hall, looking over the yard (the first spot: female, skin 0)
            post(GUILDMASTER, OWN, -295, 23, S),
            // sparring: A faces east, B west, two blocks apart (the brawlers one)
            post(SHIELD_VETERAN, SPAR_A, -309, 55, E), post(AXE_FIGHTER, SPAR_B, -307, 55, W),
            post(DUELIST, SPAR_A, -271, 72, E), post(DUELIST, SPAR_B, -269, 72, W),
            post(BRAWLER, SPAR_A, -253, 38, E), post(BRAWLER, SPAR_B, -252, 38, W),
            post(RECRUIT, SPAR_A, -290, 40, E), post(RECRUIT, SPAR_B, -288, 40, W),
            post(TWO_HANDER, SPAR_A, -296, 70, E), post(TWO_HANDER, SPAR_B, -294, 70, W),
            // the straw men along the north side
            post(RECRUIT, DUMMY, -278, 28, N), post(AXE_FIGHTER, DUMMY, -273, 28, N), post(TWO_HANDER, DUMMY, -268, 28, N),
            // the line and the one who counts for it
            post(RECRUIT, DRILL, -325, 71, S), post(RECRUIT, DRILL, -323, 71, S), post(RECRUIT, DRILL, -321, 71, S), post(RECRUIT, DRILL, -319, 71, S),
            post(DRILLMASTER, DRILL, -322, 77, N),
            // instructors: one shows a cut by the first ring, one walks behind the line
            post(INSTRUCTOR, OWN, -308, 50, S),
            new Spot(INSTRUCTOR, OWN, new int[][] {{-328, 67}, {-314, 67}}, new int[] {S, S}),
            // weights by the west wing, then the armourer, the quartermaster and the surgeon along it
            post(BRAWLER, LIFT, -325, 40, E), post(RECRUIT, LIFT, -325, 45, E),
            post(ARMOURER, OWN, -330, 28, E), post(QUARTERMASTER, OWN, -330, 53, E),
            post(SURGEON, OWN, -330, 60, E), post(RECRUIT, WRAP, -329, 63, N));

    /** Gender and skin from the spot itself, so every world has the same people. */
    private static boolean female(int i) {
        return i == 0 || (i * 5 / 3 & 1) != 0;
    }

    private static int skin(int i) {
        return i * 3 % MeleeKind.SKINS;
    }

    /** Sets those whose first stop lies in chunk c, as it is generated (each chunk once, so each fighter once). */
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
            if (stops.size() == s.stops.length) CapitalFighter.spawn(level, s.kind, female(n), skin(n), s.act, stops, yaws);
        }
    }

    /** Takes away those that began in chunk c before /capital rebuild sets them again. */
    static void clear(ServerLevel level, BlockPos centre, ChunkPos c) {
        long key = c.pack();
        for (Spot s : SPOTS) {
            if (!CapitalPatrols.in(centre, s.stops[0][0], s.stops[0][1], c)) continue;
            AABB box = new AABB(centre.getX() + s.stops[0][0] - 40, level.getMinY(), centre.getZ() + s.stops[0][1] - 40, centre.getX() + s.stops[0][0] + 41,
                    level.getMaxY() + 1, centre.getZ() + s.stops[0][1] + 41);
            level.getEntitiesOfClass(CapitalFighter.class, box, e -> e.origin == key).forEach(Entity::discard);
        }
    }

    private CapitalMeleeSpawns() {}
}
