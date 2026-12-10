package com.mechanical.capital;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

/**
 * Where the common folk (docs/capital-plan.md, "Common folk") are set: on the Capital's streets and squares, chunk by chunk as
 * the city is generated, each chunk once and the same in every world (seeded by the chunk). A street cell is a candidate when it
 * is level paving (no stair beside it, no way or the parade), at least 3 blocks from a door and 14 from a gate, with no water
 * round it. The district gives how many a chunk gets (at most {@link #CAP}, scaled by how much street the chunk has) and the
 * wealth of the folk (poor, common, well-off), so the slums are grey and the noble streets finer. A few are set as a talking
 * pair, a few as children playing in twos or threes. {@code /capital rebuild} takes them away by the chunk they began in.
 */
final class CapitalCommonerSpawns {
    /** Per district: people a chunk with a full share of street gets, and the shares of poor, common and well-off among them (per cent). */
    private record Dist(float perChunk, int poor, int common, int rich) {}

    private static final Map<String, Dist> TABLE = Map.of(
            "common", new Dist(2.4F, 15, 65, 20),
            "east", new Dist(3.0F, 20, 60, 20),
            "harbour", new Dist(2.2F, 35, 55, 10),
            "slum", new Dist(2.4F, 75, 25, 0),
            "craft", new Dist(1.8F, 10, 65, 25),
            "scholar", new Dist(1.0F, 5, 45, 50),
            "noble", new Dist(0.5F, 0, 15, 85),
            "castle", new Dist(0.2F, 0, 10, 90),
            "magic", new Dist(0.5F, 5, 35, 60));
    /** At most this many in one chunk (a pair or a group counts as its members). */
    static final int CAP = 5;
    /** Cells a chunk needs for a full share (a chunk with fewer street cells gets a share in proportion). */
    private static final float FULL = 60.0F;

    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int STREET = PLAN.kinds.indexOf("street"), MAIN = PLAN.kinds.indexOf("main_street"), SQUARE = PLAN.kinds.indexOf("square"),
            WATER = PLAN.kinds.indexOf("water"), PIER = PLAN.kinds.indexOf("pier"), BRIDGE = PLAN.kinds.indexOf("bridge");
    private static final Set<Long> DOORS = new HashSet<>();

    static {
        for (CapitalHouses.House h : CapitalHouses.HOUSES.houses) {
            int[] d = CapitalHouses.doorStep(h);
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) DOORS.add(key(d[0] + dx, d[1] + dz));
        }
    }

    private CapitalCommonerSpawns() {}

    private static long key(int x, int z) {
        return (long) x << 32 ^ (z & 0xffffffffL);
    }

    private static long mix(long h) {
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        return h ^ h >>> 33;
    }

    private static boolean walkable(int k) {
        return k == STREET || k == MAIN || k == SQUARE;
    }

    /** Whether plan cell (x, z) is a place for someone to stand: level paving with room round it, clear of doors, gates and the parade. */
    private static boolean candidate(int x, int z) {
        if (!walkable(PLAN.kind(x, z)) || PLAN.level(x, z) < 0 || DOORS.contains(key(x, z)) || CapitalParade.in(x, z) || CapitalWays.WAYS.at(x, z) != null || CapitalArena.plot(x, z) || CapitalStables.plot(x, z) || CapitalNobles.plot(x, z) || CapitalSlum.plot(x, z) || CapitalForecourt.plot(x, z)) return false; // the Arena's sand is no street: its people stand at posts
        int lv = PLAN.level(x, z), lf = CapitalStreetLife.lift(x, z);
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}}) {
            int k = PLAN.kind(x + d[0], z + d[1]);
            if (k == WATER || k == PIER || k == BRIDGE || k == 0) return false;
            if (walkable(k) && (PLAN.level(x + d[0], z + d[1]) != lv || CapitalStreetLife.lift(x + d[0], z + d[1]) != lf)) return false;
        }
        for (CapitalPlan.Gate g : PLAN.gates)
            if (Math.abs(g.x() - x) < 14 && Math.abs(g.z() - z) < 14) return false;
        return true;
    }

    private static int tier(Dist d, RandomSource r) {
        int n = r.nextInt(100);
        return n < d.poor ? 0 : n < d.poor + d.common ? 1 : 2;
    }

    private static int adultGroup(RandomSource r) {
        return r.nextBoolean() ? CapitalCommoner.MAN : CapitalCommoner.WOMAN;
    }

    private static int floor(int base, int x, int z) {
        return base + PLAN.level(x, z) + CapitalStreetLife.lift(x, z) + 1;
    }

    /** Sets the folk of chunk c, as it is generated (each chunk once). */
    static void man(ServerLevelAccessor level, BlockPos centre, int base, ChunkPos c) {
        List<int[]> cells = new ArrayList<>();
        for (int dz = 0; dz < 16; dz++)
            for (int dx = 0; dx < 16; dx++) {
                int x = c.getMinBlockX() + dx - centre.getX(), z = c.getMinBlockZ() + dz - centre.getZ();
                if (candidate(x, z)) cells.add(new int[] {x, z});
            }
        if (cells.isEmpty()) return;
        RandomSource r = RandomSource.create(mix(c.x() * 73856093L ^ c.z() * 19349663L ^ 0x7C0DE5L));
        int[] mid = cells.get(cells.size() / 2);
        Dist dist = TABLE.get(PLAN.districtName(mid[0], mid[1]));
        if (dist == null) return;
        float want = dist.perChunk * Math.min(1.5F, cells.size() / FULL);
        int n = (int) want + (r.nextFloat() < want - (int) want ? 1 : 0), made = 0;
        boolean harbour = PLAN.districtName(mid[0], mid[1]).equals("harbour");
        List<int[]> used = new ArrayList<>();
        for (int tries = 0; made < n && made < CAP && tries < 12; tries++) {
            int[] at = cells.get(r.nextInt(cells.size()));
            boolean clear = true;
            for (int[] u : used) clear &= Math.abs(u[0] - at[0]) + Math.abs(u[1] - at[1]) > 4;
            if (!clear) continue;
            used.add(at);
            float roll = r.nextFloat();
            if (roll < 0.18F && made + 2 <= CAP) { // a pair talking: two blocks apart along the street
                int[] to = null;
                for (int[] d : new int[][] {{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
                    final int bx = at[0] + d[0], bz = at[1] + d[1];
                    if (cells.stream().anyMatch(q -> q[0] == bx && q[1] == bz) && candidate(bx, bz)) {
                        to = new int[] {bx, bz};
                        break;
                    }
                }
                if (to != null) {
                    int tier = tier(dist, r);
                    CapitalCommoner a = one(level, centre, base, c, CapitalCommoner.random(r, adultGroup(r), tier, harbour && r.nextBoolean()), at);
                    CapitalCommoner b = one(level, centre, base, c, CapitalCommoner.random(r, adultGroup(r), tier, harbour && r.nextBoolean()), to);
                    if (a != null && b != null) {
                        CapitalCommoner.chatting(a, b);
                        level.addFreshEntity(a);
                        level.addFreshEntity(b);
                        made += 2;
                        continue;
                    }
                    if (a != null) level.addFreshEntity(a);
                    if (b != null) level.addFreshEntity(b);
                    continue;
                }
            }
            if (roll < 0.32F && made + 2 <= CAP) { // children playing, two or three together
                int kids = 2 + r.nextInt(2), tier = tier(dist, r);
                for (int k = 0; k < kids && made < CAP; k++) {
                    int[] q = k == 0 ? at : cells.get(r.nextInt(cells.size()));
                    if (Math.abs(q[0] - at[0]) > 3 || Math.abs(q[1] - at[1]) > 3) continue;
                    CapitalCommoner kid = one(level, centre, base, c, CapitalCommoner.random(r, r.nextBoolean() ? CapitalCommoner.BOY : CapitalCommoner.GIRL, tier, harbour && r.nextBoolean()), q);
                    if (kid == null) continue;
                    CapitalCommoner.playing(kid);
                    level.addFreshEntity(kid);
                    made++;
                }
                continue;
            }
            int g = roll < 0.50F ? CapitalCommoner.BOY + r.nextInt(2) : adultGroup(r);
            CapitalCommoner one = one(level, centre, base, c, CapitalCommoner.random(r, g, tier(dist, r), harbour && r.nextFloat() < 0.6F), at);
            if (one != null) {
                level.addFreshEntity(one);
                made++;
            }
        }
    }

    private static CapitalCommoner one(ServerLevelAccessor level, BlockPos centre, int base, ChunkPos c, int variant, int[] at) {
        CapitalCommoner e = CapitalCommoner.make(level, variant, new BlockPos(centre.getX() + at[0], 0, centre.getZ() + at[1]), floor(base, at[0], at[1]),
                (float) level.getRandom().nextInt(8) * 45.0F, c.pack());
        return e;
    }

    /** Takes away the folk set by chunk c before /capital rebuild sets them again (found round the chunk, by where they began). */
    static void clear(ServerLevel level, BlockPos centre, ChunkPos c) {
        long key = c.pack();
        AABB box = new AABB(c.getMinBlockX() - CapitalCommoner.ROAM - 8, level.getMinY(), c.getMinBlockZ() - CapitalCommoner.ROAM - 8,
                c.getMaxBlockX() + CapitalCommoner.ROAM + 9, level.getMaxY() + 1, c.getMaxBlockZ() + CapitalCommoner.ROAM + 9);
        level.getEntitiesOfClass(CapitalCommoner.class, box, e -> e.origin == key).forEach(Entity::discard);
    }
}
