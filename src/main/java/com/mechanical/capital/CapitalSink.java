package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.mechanical.capital.CapitalBlocks.ArrowLoopBlock;
import com.mechanical.capital.CapitalBlocks.MerlonBlock;

import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Where the Capital's builders put their blocks: straight into a live world ({@link Live}: the sample command, the shots)
 * or into a {@link Recorder} whose writes are replayed chunk by chunk as the world generates.
 */
interface CapitalSink {
    /** A test of what stands at a position, made when the write lands (the ground under a road is only known then). */
    interface When {
        boolean test(BlockGetter level, BlockPos pos);
    }

    /** Work on the world at write time (a bridge, a block entity's data), given the part of it this write may touch. */
    interface Op {
        void run(WorldGenLevel level, BoundingBox clip);
    }

    /** Sets s at world x, y, z (only where {@code when} holds, if given). */
    void set(int x, int y, int z, BlockState s, @Nullable When when);

    /** Runs op over world x0..x1, z0..z1 once the blocks set before it stand. */
    void op(int x0, int z0, int x1, int z1, Op op);

    /** Blocks that take their shape from their neighbours: stair corners, joined merlons and loops, fences. */
    static boolean joins(BlockState s) {
        Block b = s.getBlock();
        return b instanceof StairBlock || b instanceof MerlonBlock || b instanceof ArrowLoopBlock || b instanceof FenceBlock;
    }

    /** Writes into a loaded world; {@link #join} shapes the joining blocks once everything stands. */
    final class Live implements CapitalSink {
        private final ServerLevel level;
        private final List<BlockPos> placed = new ArrayList<>();

        Live(ServerLevel level) {
            this.level = level;
        }

        @Override
        public void set(int x, int y, int z, BlockState s, @Nullable When when) {
            BlockPos p = new BlockPos(x, y, z);
            if (when != null && !when.test(level, p)) return;
            level.setBlock(p, s, Block.UPDATE_CLIENTS);
            if (joins(s)) placed.add(p);
        }

        @Override
        public void op(int x0, int z0, int x1, int z1, Op op) {
            op.run(level, new BoundingBox(x0, level.getMinY(), z0, x1, level.getMaxY(), z1));
        }

        void join() {
            for (BlockPos p : placed) {
                BlockState s = level.getBlockState(p), t = Block.updateFromNeighbourShapes(s, level, p);
                if (t != s) level.setBlock(p, t, Block.UPDATE_CLIENTS);
            }
        }
    }

    /**
     * One step's writes, kept by chunk in the order made, as packed positions and palette indices (a curtain is some 45 000
     * writes, about 270 KB). Recorded on one thread; afterwards each chunk's bucket is taken out and replayed by whoever
     * generates that chunk.
     */
    final class Recorder implements CapitalSink {
        private final int minY;
        private final LongSet chunks;
        final List<BlockState> palette = new ArrayList<>();
        private final Reference2IntOpenHashMap<BlockState> ids = new Reference2IntOpenHashMap<>();
        final Map<Long, Bucket> buckets = new ConcurrentHashMap<>();
        int lost;
        private long lastKey = ChunkPos.INVALID_CHUNK_POS;
        private @Nullable Bucket last;

        /** Keeps the writes that fall in {@code chunks} (the step's own: only they replay it). */
        Recorder(int minY, LongSet chunks) {
            this.minY = minY;
            this.chunks = chunks;
            ids.defaultReturnValue(-1);
        }

        private @Nullable Bucket bucket(int x, int z) {
            long key = ChunkPos.pack(x >> 4, z >> 4);
            if (key == lastKey) return last;
            lastKey = key;
            if (!chunks.contains(key)) last = null;
            else last = buckets.computeIfAbsent(key, k -> new Bucket());
            return last;
        }

        @Override
        public void set(int x, int y, int z, BlockState s, @Nullable When when) {
            Bucket b = bucket(x, z);
            if (b == null) {
                lost++;
                return;
            }
            int id = ids.getInt(s);
            if (id < 0) {
                id = palette.size();
                palette.add(s);
                ids.put(s, id);
            }
            b.add((y - minY) << 8 | (z & 15) << 4 | (x & 15), (short) id, when);
        }

        @Override
        public void op(int x0, int z0, int x1, int z1, Op op) {
            for (int cx = x0 >> 4; cx <= x1 >> 4; cx++)
                for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                    Bucket b = bucket(cx << 4, cz << 4);
                    if (b != null) b.special(-1, (short) 0, null, op);
                    else lost++;
                }
        }

        /** One chunk's share: plain writes in arrays, the rare conditional write or op beside them by where it falls in order. */
        final class Bucket {
            private int[] pos = new int[64];
            private short[] id = new short[64];
            private int n;
            private final List<Special> specials = new ArrayList<>(0);

            private record Special(int at, int pos, short id, @Nullable When when, @Nullable Op op) {}

            void add(int p, short i, @Nullable When when) {
                if (when != null) {
                    special(p, i, when, null);
                    return;
                }
                if (n == pos.length) {
                    pos = java.util.Arrays.copyOf(pos, n + (n >> 1));
                    id = java.util.Arrays.copyOf(id, pos.length);
                }
                pos[n] = p;
                id[n++] = i;
            }

            void special(int p, short i, @Nullable When when, @Nullable Op op) {
                specials.add(new Special(n, p, i, when, op));
            }

            /**
             * Writes the bucket into chunk c of a world being generated. Joining blocks are marked for the chunk's post-processing,
             * which shapes them once every neighbouring chunk has its share too.
             */
            void apply(WorldGenLevel level, ChunkPos c) {
                BoundingBox box = new BoundingBox(c.getMinBlockX(), level.getMinY(), c.getMinBlockZ(), c.getMaxBlockX(), level.getMaxY(), c.getMaxBlockZ());
                var chunk = level.getChunk(c.x(), c.z());
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                int s = 0;
                for (int i = 0; i <= n; i++) {
                    for (; s < specials.size() && specials.get(s).at() == i; s++) {
                        Special sp = specials.get(s);
                        if (sp.op() != null) sp.op().run(level, box);
                        else if (sp.when().test(level, at(p, c, sp.pos()))) put(level, chunk, p, palette.get(sp.id()));
                    }
                    if (i < n) put(level, chunk, at(p, c, pos[i]), palette.get(id[i]));
                }
            }

            private BlockPos.MutableBlockPos at(BlockPos.MutableBlockPos p, ChunkPos c, int packed) {
                return p.set(c.getMinBlockX() + (packed & 15), (packed >>> 8) + minY, c.getMinBlockZ() + (packed >> 4 & 15));
            }

            private static void put(WorldGenLevel level, net.minecraft.world.level.chunk.ChunkAccess chunk, BlockPos p, BlockState s) {
                // a loaded chunk (the rebuild) takes no post-processing marks: join now, later neighbours update it themselves
                boolean join = joins(s), live = chunk instanceof LevelChunk;
                level.setBlock(p, join && live ? Block.updateFromNeighbourShapes(s, level, p) : s, Block.UPDATE_CLIENTS);
                if (join && !live) chunk.markPosForPostProcessing(p);
            }
        }
    }
}
