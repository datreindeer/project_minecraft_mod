package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * The Capital's ordinary houses (docs/capital-plan.md, step 5): each plot of a district with a style is split into
 * houses, found once from the plan alone, and every chunk writes its own columns of them ({@link #shape}), like the bridges.
 * <p>
 * Packing: the plot less its 1-block border, from its north-west, the largest of a few random footprints that fits at
 * each free block, a 1-block alley round each house; what is left is yard. A house's ridge runs along its longer side,
 * its door faces the side nearest ground off the plot (the street or quay).
 * <p>
 * A house: a stone foundation, a timber frame (corner posts, a post every 4 blocks, a beam at each floor), the ground floor
 * filled in its lower infill and the floors over it in its upper, windows between the posts, a hanging lantern in each
 * room, a gable roof of stairs overhanging a block all round with the gables filled. Warehouses are wider, one or two tall
 * storeys with double doors. Some have a chimney with a campfire on top.
 */
final class CapitalHouses {
    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    /** The districts built so far. */
    static final Set<String> STYLED = Set.of("harbour");
    private static final int MIN = 5;

    /** Materials of one house. */
    record Look(BlockState frame, BlockState lower, BlockState upper, BlockState floor, BlockState roofStairs, BlockState roofFull, BlockState door) {}

    /**
     * A house on plan blocks x0..x1, z0..z1 (inclusive) at plan level {@code level}: its ridge along x or z, floors of
     * {@code storey} blocks (floor to floor), the door's wall (a world direction out of it), a chimney or not.
     */
    record House(int x0, int z0, int x1, int z1, int level, boolean ridgeX, int floors, int storey, Direction door, boolean wide, boolean chimney, Look look) {
        int len() {
            return ridgeX ? x1 - x0 + 1 : z1 - z0 + 1;
        }

        int wid() {
            return ridgeX ? z1 - z0 + 1 : x1 - x0 + 1;
        }

        int height() {
            return floors * storey;
        }

        Direction aDir() {
            return ridgeX ? Direction.EAST : Direction.SOUTH;
        }

        Direction bDir() {
            return ridgeX ? Direction.SOUTH : Direction.EAST;
        }

        /** The highest block over the ground: the chimney's campfire. */
        int top() {
            return height() + (wid() + 1) / 2 + 3;
        }
    }

    static final CapitalHouses HOUSES = new CapitalHouses();
    final List<House> houses = new ArrayList<>();

    private CapitalHouses() {
        int w = PLAN.width, h = PLAN.height;
        boolean[] seen = new boolean[w * h];
        int[] queue = new int[w * h];
        for (int s = 0; s < w * h; s++) {
            if (seen[s]) continue;
            int pd = PLAN.plotDistrict(PLAN.x0 + s % w, PLAN.z0 + s / w);
            if (pd < 0 || !STYLED.contains(PLAN.districts.get(pd))) continue;
            int head = 0, tail = 0;
            queue[tail++] = s;
            seen[s] = true;
            int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            while (head < tail) {
                int k = queue[head++], x = k % w, z = k / w;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
                for (int m : new int[] {x > 0 ? k - 1 : -1, x < w - 1 ? k + 1 : -1, k - w, k + w})
                    if (m >= 0 && m < w * h && !seen[m] && PLAN.plotDistrict(PLAN.x0 + m % w, PLAN.z0 + m / w) == pd) {
                        seen[m] = true;
                        queue[tail++] = m;
                    }
            }
            pack(PLAN.x0 + minX, PLAN.z0 + minZ, PLAN.x0 + maxX, PLAN.z0 + maxZ, pd, tail);
        }
    }

    /** Splits the plot of district pd inside plan box x0..x1, z0..z1 ({@code size} blocks) into houses. */
    private void pack(int x0, int z0, int x1, int z1, int pd, int size) {
        int w = x1 - x0 + 1, d = z1 - z0 + 1;
        boolean[][] free = new boolean[w][d];
        for (int i = 0; i < w; i++)
            for (int j = 0; j < d; j++)
                free[i][j] = PLAN.plotDistrict(x0 + i, z0 + j) == pd && !PLAN.plotBorder(x0 + i, z0 + j);
        Random rng = new Random(x0 * 341873128712L + z0 * 132897987541L);
        for (int j = 0; j < d; j++)
            for (int i = 0; i < w; i++) {
                if (!free[i][j]) continue;
                int[] best = null;
                for (int t = 0; t < 6; t++) {
                    boolean store = size > 900 && rng.nextInt(3) == 0;
                    int a = store ? 14 + rng.nextInt(7) : 7 + rng.nextInt(6), b = store ? 10 + rng.nextInt(5) : 6 + rng.nextInt(5);
                    for (int[] f : new int[][] {{a, b}, {b, a}}) {
                        int[] fit = fit(free, i, j, f[0], f[1]);
                        if (fit != null && (best == null || fit[0] * fit[1] > best[0] * best[1])) best = fit;
                    }
                }
                if (best == null) {
                    free[i][j] = false;
                    continue;
                }
                for (int u = Math.max(0, i - 1); u < Math.min(w, i + best[0] + 1); u++)
                    for (int v = Math.max(0, j - 1); v < Math.min(d, j + best[1] + 1); v++) free[u][v] = false;
                houses.add(house(x0 + i, z0 + j, x0 + i + best[0] - 1, z0 + j + best[1] - 1, pd, rng));
            }
    }

    /** The largest footprint up to a x b (at least MIN each way) free from (i, j) east and south, or null. */
    private static int[] fit(boolean[][] free, int i, int j, int a, int b) {
        int[] best = null;
        for (int u = a; u >= MIN; u--) {
            if (i + u > free.length) continue;
            for (int v = b; v >= MIN; v--) {
                if (j + v > free[0].length || !clear(free, i, j, u, v)) continue;
                if (best == null || u * v > best[0] * best[1]) best = new int[] {u, v};
                break;
            }
        }
        return best;
    }

    private static boolean clear(boolean[][] free, int i, int j, int u, int v) {
        for (int x = i; x < i + u; x++)
            for (int z = j; z < j + v; z++) if (!free[x][z]) return false;
        return true;
    }

    private static House house(int x0, int z0, int x1, int z1, int pd, Random rng) {
        int sx = x1 - x0 + 1, sz = z1 - z0 + 1;
        boolean wide = Math.min(sx, sz) >= 10 && Math.max(sx, sz) >= 14;
        // the door faces the side with the most blocks that reach ground off the plot within 3
        Direction door = Direction.NORTH;
        int most = -1;
        for (Direction dir : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
            int n = 0;
            boolean alongX = dir.getAxis() == Direction.Axis.Z;
            for (int k = 0; k < (alongX ? sx : sz); k++) {
                int x = alongX ? x0 + k : dir == Direction.EAST ? x1 : x0, z = alongX ? (dir == Direction.SOUTH ? z1 : z0) : z0 + k;
                for (int r = 1; r <= 3; r++)
                    if (PLAN.plotDistrict(x + dir.getStepX() * r, z + dir.getStepZ() * r) < 0) {
                        n++;
                        break;
                    }
            }
            if (n > most || n == most && rng.nextBoolean()) {
                most = n;
                door = dir;
            }
        }
        int floors = wide ? 1 + rng.nextInt(2) : new int[] {1, 2, 2, 2, 3, 3}[rng.nextInt(6)];
        if (Math.min(sx, sz) < 7) floors = Math.min(floors, 2); // a narrow house of three floors stands like a tower
        int storey = wide ? (floors == 1 ? 6 : 5) : 4;
        return new House(x0, z0, x1, z1, PLAN.level(x0, z0), sx >= sz, floors, storey, door, wide, !wide && rng.nextInt(5) < 2, look(PLAN.districts.get(pd), wide, rng));
    }

    private static Look look(String district, boolean wide, Random rng) {
        // harbour: dark timber frames, wood above a stone or plank ground floor, wood or slate roofs
        BlockState[] frames = {Blocks.DARK_OAK_LOG.defaultBlockState(), Blocks.SPRUCE_LOG.defaultBlockState()};
        BlockState[] lowers = wide ? new BlockState[] {Blocks.STONE_BRICKS.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState()}
                : new BlockState[] {Blocks.COBBLESTONE.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState()};
        BlockState[] uppers = {Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(), Blocks.BIRCH_PLANKS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState()};
        BlockState[][] roofs = {{Blocks.DARK_OAK_STAIRS.defaultBlockState(), Blocks.DARK_OAK_PLANKS.defaultBlockState()},
                {Blocks.SPRUCE_STAIRS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState()},
                {Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState(), Blocks.DEEPSLATE_TILES.defaultBlockState()}};
        BlockState frame = frames[rng.nextInt(frames.length)];
        BlockState[] roof = roofs[rng.nextInt(roofs.length)];
        BlockState upper = uppers[rng.nextInt(uppers.length)];
        if (frame.is(Blocks.SPRUCE_LOG) && upper.is(Blocks.SPRUCE_PLANKS)) upper = Blocks.OAK_PLANKS.defaultBlockState(); // a frame that shows
        return new Look(frame, lowers[rng.nextInt(lowers.length)], upper, Blocks.SPRUCE_PLANKS.defaultBlockState(), roof[0], roof[1],
                (frame.is(Blocks.DARK_OAK_LOG) ? Blocks.DARK_OAK_DOOR : Blocks.SPRUCE_DOOR).defaultBlockState());
    }

    private static final SimplexNoise YARD = new SimplexNoise(net.minecraft.util.RandomSource.create(2411));

    /** The ground of a styled district's plot where no house stands: trodden earth, gravel and mud for the harbour. */
    static BlockState yard(int x, int z) {
        double n = YARD.get(x / 6.0, z / 6.0) + (CapitalRelief.hash(x, z) - 0.5) * 0.5;
        return (n > 0.45 ? Blocks.GRAVEL : n < -0.4 ? Blocks.COARSE_DIRT : Blocks.PACKED_MUD).defaultBlockState();
    }

    /** Whether plan block (x, z) is on a plot of a district with houses. */
    static boolean styled(int x, int z) {
        int pd = PLAN.plotDistrict(x, z);
        return pd >= 0 && STYLED.contains(PLAN.districts.get(pd));
    }

    /** Writes chunk c's columns of every house, the Capital's middle at centre, its river's surface at base. */
    void shape(WorldGenLevel level, ChunkPos c, BlockPos centre, int base) {
        int px0 = c.getMinBlockX() - centre.getX(), pz0 = c.getMinBlockZ() - centre.getZ(), px1 = px0 + 15, pz1 = pz0 + 15;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (House h : houses) {
            if (h.x1() + 1 < px0 || h.x0() - 1 > px1 || h.z1() + 1 < pz0 || h.z0() - 1 > pz1) continue;
            int s = base + h.level(), top = h.top();
            for (int x = Math.max(px0, h.x0() - 1); x <= Math.min(px1, h.x1() + 1); x++)
                for (int z = Math.max(pz0, h.z0() - 1); z <= Math.min(pz1, h.z1() + 1); z++) {
                    int a = h.ridgeX() ? x - h.x0() : z - h.z0(), b = h.ridgeX() ? z - h.z0() : x - h.x0();
                    for (int y = 0; y <= top; y++) {
                        BlockState st = at(h, a, b, y);
                        if (st != null) level.setBlock(p.set(centre.getX() + x, s + y, centre.getZ() + z), st, Block.UPDATE_CLIENTS);
                    }
                }
        }
    }

    /** The door's place along its wall: the middle, off a post. */
    private static int doorPos(int len) {
        int pos = len / 2;
        return pos % 4 == 0 ? pos + 1 : pos;
    }

    /**
     * House h's block at a along its ridge, b across it (both from its north-west footprint corner; -1 and len/wid are the
     * roof's overhang) and y over its ground block (0 the foundation and floor); null for nothing (air, or left alone).
     */
    static BlockState at(House h, int a, int b, int y) {
        int L = h.len(), W = h.wid(), sh = h.storey(), H = h.height();
        Look k = h.look();
        Direction aDir = h.aDir(), bDir = h.bDir();
        boolean inA = a >= 0 && a < L, inB = b >= 0 && b < W;
        int t = Math.min(b + 1, W - b), roofY = H + t, ridgeTop = H + (W + 1) / 2;
        int ca = 1, cb = W / 2; // the chimney
        if (h.chimney() && a == ca && b == cb && y >= 1) {
            if (y <= ridgeTop + 1) return Blocks.COBBLESTONE.defaultBlockState();
            return y == ridgeTop + 2 ? Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.SIGNAL_FIRE, false) : null;
        }
        if (a >= -1 && a <= L && b >= -1 && b <= W && y == roofY) {
            if (b + 1 == W - b) return k.roofFull();
            return k.roofStairs().setValue(BlockStateProperties.HORIZONTAL_FACING, b + 1 < W - b ? bDir : bDir.getOpposite());
        }
        if (!inA || !inB) return null;
        boolean endWall = a == 0 || a == L - 1, sideWall = b == 0 || b == W - 1;
        if (y > H) {
            if (!endWall || y >= roofY) return null;
            boolean light = b == (W - 1) / 2 && y == H + 2 && ridgeTop - H >= 4;
            return light ? pane(bDir) : k.upper();
        }
        if (y == 0) return endWall || sideWall ? foundation(h, a, b) : k.floor();
        if (!endWall && !sideWall) {
            if (y % sh == 0) return k.floor();
            if (y % sh == sh - 1 && a == L / 2 && b == W / 2) return Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true);
            return null;
        }
        if (endWall && sideWall) return log(k.frame(), Direction.Axis.Y);
        Direction along = sideWall ? aDir : bDir; // the wall runs this way
        if (y % sh == 0) return log(k.frame(), along.getAxis());
        int pos = sideWall ? a : b, len = sideWall ? L : W;
        Direction out = sideWall ? (b == 0 ? bDir.getOpposite() : bDir) : (a == 0 ? aDir.getOpposite() : aDir);
        int dp = doorPos(len);
        if (out == h.door() && y <= 2 && (pos == dp || h.wide() && pos == dp + 1)) {
            boolean right = h.wide() && pos == dp + 1;
            return k.door().setValue(BlockStateProperties.HORIZONTAL_FACING, out.getOpposite())
                    .setValue(BlockStateProperties.DOOR_HINGE, right ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT)
                    .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, y == 1 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
        }
        if (pos % 4 == 0 && pos < len - 2) return log(k.frame(), Direction.Axis.Y);
        int yy = y % sh;
        boolean byDoor = out == h.door() && Math.abs(pos - dp) <= (h.wide() ? 2 : 1);
        if (pos % 4 == 2 && pos < len - 1 && !byDoor && (yy == 2 || h.wide() && yy == 3)) return pane(along);
        return y < sh ? k.lower() : k.upper();
    }

    private static BlockState foundation(House h, int a, int b) {
        double r = CapitalRelief.hash(h.x0() * 31 + a, h.z0() * 17 + b);
        return (r < 0.25 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState();
    }

    private static BlockState log(BlockState log, Direction.Axis axis) {
        return log.setValue(BlockStateProperties.AXIS, axis);
    }

    /** A glass pane joined along a wall running {@code along}. */
    private static BlockState pane(Direction along) {
        boolean x = along.getAxis() == Direction.Axis.X;
        return Blocks.GLASS_PANE.defaultBlockState().setValue(BlockStateProperties.EAST, x).setValue(BlockStateProperties.WEST, x)
                .setValue(BlockStateProperties.NORTH, !x).setValue(BlockStateProperties.SOUTH, !x);
    }
}
