package com.mechanical.map;

import java.util.ArrayDeque;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.ChunkPos;

/**
 * The shape of the land, on a coarse grid of {@link #CELL} block cells: a flood fill from one cell out to the sea. The grid
 * is fixed to the world, so every start on the same landmass finds the same cells.
 */
public final class Landmass {
    public static final int CELL = 64;

    /** Is the middle of this cell land? */
    public interface Ground {
        boolean land(int cx, int cz);
    }

    /**
     * The cells of one landmass. {@code whole} false: the fill gave up at its limit, a landmass too large to be an island
     * (its cells are then only the part that was reached).
     */
    public record Mass(LongOpenHashSet cells, boolean whole) {
        /** The same for every start: the lowest packed cell. */
        public long id() {
            long id = Long.MAX_VALUE;
            for (long c : cells) id = Math.min(id, c);
            return id;
        }
    }

    // shortcut: 4-way on cell middles, so land bridges thinner than a cell may split and straits thinner than one may join
    public static Mass fill(Ground ground, int cx, int cz, int limit) {
        LongOpenHashSet cells = new LongOpenHashSet(), sea = new LongOpenHashSet();
        ArrayDeque<long[]> queue = new ArrayDeque<>();
        cells.add(ChunkPos.pack(cx, cz));
        queue.add(new long[] {cx, cz});
        int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            long[] at = queue.poll();
            for (int[] s : steps) {
                int x = (int) at[0] + s[0], z = (int) at[1] + s[1];
                long key = ChunkPos.pack(x, z);
                if (cells.contains(key) || sea.contains(key)) continue;
                if (!ground.land(x, z)) {
                    sea.add(key);
                    continue;
                }
                cells.add(key);
                if (cells.size() > limit) return new Mass(cells, false);
                queue.add(new long[] {x, z});
            }
        }
        return new Mass(cells, true);
    }

    private Landmass() {}
}
