package com.mechanical.capital;

import static com.mechanical.capital.MageKind.*;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.people.GuildMaster;
import com.mechanical.people.Wizards;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

/**
 * Where the Mage Guild's mages are set (docs/capital-plan.md, "Mage Guild"). The guild is not built yet: every spot is a guess on the flat
 * plateau of the 'magic' district (landmark 14 at plan -470, 8; level 30) and is moved here when the hall exists. Each chunk sets the mages
 * whose first stop lies in it, as it is generated, checking the real blocks there (floor, two free blocks above, no fluid).
 */
final class CapitalMageSpawns {
    private static final int S = 0, W = 90, N = 180, E = 270; // facing south, west, north, east (yaw)

    /** kind, plan x/z of each stop (one: a post, more: a route walked in a loop), the way to face at each stop. */
    private record Spot(MageKind kind, int[][] stops, int[] yaws) {}

    private static Spot post(MageKind k, int x, int z, int yaw) {
        return new Spot(k, new int[][] {{x, z}}, new int[] {yaw});
    }

    private static Spot walk(MageKind k, int x0, int z0, int yaw0, int x1, int z1, int yaw1) {
        return new Spot(k, new int[][] {{x0, z0}, {x1, z1}}, new int[] {yaw0, yaw1});
    }

    // ==================== THE ONE TABLE: move these when the guild's hall is built ====================
    private static final List<Spot> SPOTS = List.of(
            // the wardens: two flanking the gate on the east side, two patrolling the approach
            post(WARDEN, -430, 3, E), post(WARDEN, -430, 13, E),
            walk(WARDEN, -436, -14, E, -436, 30, E), walk(WARDEN, -440, 30, E, -440, -14, E),
            // workers at their stations round the hall
            post(PYROMANCER, -492, 30, S), post(PYROMANCER, -486, 34, W),
            post(CRYOMANCER, -492, -14, N), post(CRYOMANCER, -486, -18, W),
            post(STORMCALLER, -504, 8, W), post(STORMCALLER, -502, 18, W),
            post(GEOMANCER, -466, 36, S), post(GEOMANCER, -476, 38, S),
            post(ILLUSIONIST, -458, -22, N), post(ILLUSIONIST, -448, -18, E),
            post(ENCHANTER, -480, -2, S), post(ENCHANTER, -480, 18, N),
            post(ALCHEMIST, -460, 22, W), post(ALCHEMIST, -456, 28, N),
            post(HEALER, -450, 24, E), post(HEALER, -446, 18, E),
            post(SUMMONER, -498, -4, W), post(SUMMONER, -496, 24, S),
            post(DIVINER, -508, -14, W), post(DIVINER, -470, -30, N),
            walk(ARCHIVIST, -462, -8, W, -462, -16, E), walk(ARCHIVIST, -455, -8, E, -475, -10, W),
            // apprentices running errands between the hall and the courtyard
            walk(APPRENTICE, -468, 2, S, -444, 8, E), walk(APPRENTICE, -468, 14, N, -450, -6, E),
            walk(APPRENTICE, -474, 12, W, -474, 30, S), walk(APPRENTICE, -474, 4, W, -488, -8, N),
            walk(APPRENTICE, -452, 10, W, -438, 24, S));

    /** The Guild Master (people.GuildMaster): plan x, z, yaw. The middle of the plateau (the hall's centre), facing the gate to the east. */
    private static final int[] MASTER = {-470, 8, E};

    /** Sets the Capital's Guild Master on {@code at}. */
    static @Nullable GuildMaster master(ServerLevelAccessor level, BlockPos at, int yaw, ChunkPos c) {
        GuildMaster g = Wizards.GUILD_MASTER.get().create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (g == null) return null;
        g.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        g.yBodyRot = g.yHeadRot = yaw;
        g.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.STRUCTURE, null);
        g.keepPost(at, yaw, c.pack());
        level.addFreshEntity(g);
        return g;
    }

    /** Gender and skin from the spot itself, so every world has the same people. */
    private static boolean female(Spot s) {
        return (SPOTS.indexOf(s) & 1) != 0;
    }

    private static int skin(Spot s) {
        return (SPOTS.indexOf(s) * 3 + 1) % MageKind.SKINS;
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

    /** Sets the mages whose first stop lies in chunk c, as it is generated (each chunk once, so each mage once). */
    static void man(ServerLevelAccessor level, BlockPos centre, int base, ChunkPos c) {
        if (CapitalPatrols.in(centre, MASTER[0], MASTER[1], c)) {
            int y = CapitalPatrols.floor(base, MASTER[0], MASTER[1]);
            BlockPos at = y == Integer.MIN_VALUE ? null : stand(level, centre.getX() + MASTER[0], centre.getZ() + MASTER[1], y);
            if (at != null) master(level, at, MASTER[2], c);
        }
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
            if (stops.size() == s.stops.length) CapitalMage.spawn(level, s.kind, female(s), skin(s), stops, yaws);
        }
    }

    /** Takes away the mages that began in chunk c before /capital rebuild sets them again (found round their route, by where they began). */
    static void clear(ServerLevel level, BlockPos centre, ChunkPos c) {
        long key = c.pack();
        if (CapitalPatrols.in(centre, MASTER[0], MASTER[1], c)) {
            AABB at = new AABB(centre.getX() + MASTER[0] - 8, level.getMinY(), centre.getZ() + MASTER[1] - 8, centre.getX() + MASTER[0] + 9, level.getMaxY() + 1,
                    centre.getZ() + MASTER[1] + 9);
            level.getEntitiesOfClass(GuildMaster.class, at, e -> e.setBy(key)).forEach(Entity::discard);
        }
        for (Spot s : SPOTS) {
            if (!CapitalPatrols.in(centre, s.stops[0][0], s.stops[0][1], c)) continue;
            AABB box = new AABB(centre.getX() + s.stops[0][0] - 60, level.getMinY(), centre.getZ() + s.stops[0][1] - 60, centre.getX() + s.stops[0][0] + 61, level.getMaxY() + 1,
                    centre.getZ() + s.stops[0][1] + 61);
            level.getEntitiesOfClass(CapitalMage.class, box, e -> e.origin == key).forEach(Entity::discard);
        }
    }

    private CapitalMageSpawns() {}
}
