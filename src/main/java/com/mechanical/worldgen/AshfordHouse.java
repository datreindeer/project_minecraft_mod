package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.SootBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The burnt buildings of Ashford (docs/warded-wood-ruins-plan.md §3), one {@link AshfordTown.Kind} each: cottages with a
 * stone gable or chimney left standing, townhouses with the charred frame of their timber storey over a stone ground
 * floor, a smithy round a cold forge, a tall storehouse, the chapel with its bell-wall, and houses burnt down to their
 * footings. Walls are light fieldstone with dressed quoins, window and door frames; soot only round the openings and up
 * where it burnt hottest. One stretch of wall has fallen outwards into a fan of rubble; the wood is taking the rest back.
 * <p>
 * Everything is drawn in local coordinates: u across the front (0..width-1), v from the front wall (0) to the back
 * (depth-1), y 0 where one stands on the floor. {@link #build} turns the drawing to face any way and varies it by seed.
 */
public final class AshfordHouse {
    public static final int MIN_WIDTH = 7, MAX_WIDTH = 11, MIN_DEPTH = 6, MAX_DEPTH = 9;

    /** What was built: the floor's middle, the size, the front's direction and the chests. */
    public record Built(BlockPos origin, int width, int depth, Direction front, List<BlockPos> chests) {
        public BlockPos chest() {
            return chests.isEmpty() ? origin : chests.getFirst();
        }
    }

    /** The turn that makes the drawing's front (north) face {@code front}. */
    static Rotation turn(Direction front) {
        return switch (front) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    /**
     * /structure ashford_house: a cottage or townhouse of seed-chosen size and facing on the ground at column x, z (its
     * middle), the ground round it levelled. The floor goes at the footprint's median ground height.
     */
    public static Built place(ServerLevel level, int x, int z, long seed) {
        RandomSource r = RandomSource.create(seed);
        AshfordTown.Kind kind = r.nextBoolean() ? AshfordTown.Kind.COTTAGE : AshfordTown.Kind.TOWNHOUSE;
        int width = MIN_WIDTH + r.nextInt(MAX_WIDTH - MIN_WIDTH + 1), depth = MIN_DEPTH + r.nextInt(MAX_DEPTH - MIN_DEPTH + 1);
        Direction front = Direction.from2DDataValue(r.nextInt(4));
        List<Integer> heights = new ArrayList<>();
        for (int dx = -width / 2; dx <= width / 2; dx++)
            for (int dz = -depth / 2; dz <= depth / 2; dz++) heights.add(Waystones.ground(level, x + dx, z + dz).getY());
        Collections.sort(heights);
        return build(level, new BlockPos(x, heights.get(heights.size() / 2), z), kind, width, depth, front, 1, seed, true);
    }

    /**
     * A building of {@code kind}, {@code width} x {@code depth}, with its middle at {@code origin} (y = the floor one stands
     * on), its door wall towards {@code front}, holding {@code chests} Ashford Chests. {@code alone}: level and clear the
     * ground round it (the town grades its own ground first and builds the houses close together).
     */
    public static Built build(ServerLevel level, BlockPos origin, AshfordTown.Kind kind, int width, int depth, Direction front, int chests, long seed,
            boolean alone) {
        Site s = new Site(level, origin, kind, width, depth, front, RandomSource.create(seed ^ 0x415348464F5244L), seed);
        if (alone) s.ground();
        else s.clearAbove();
        if (kind == AshfordTown.Kind.CHAPEL) s.chapel();
        else {
            s.walls();
            s.gable();
            s.chimney();
            s.storey();
            s.trade();
            s.collapse();
            s.floor();
            s.ruin();
        }
        List<BlockPos> placed = s.chests(chests);
        s.nature();
        return new Built(origin, width, depth, front, placed);
    }

    private enum Side { FRONT, BACK, LEFT, RIGHT }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, id));
    }

    private static final class Site {
        final ServerLevel level;
        final BlockPos origin;
        final AshfordTown.Kind kind;
        final int w, d;
        final Rotation turn;
        final RandomSource r;
        final long seed;
        /** Height of the stone ground floor: y 0..wall-1. */
        final int wall;
        /** A townhouse: the charred frame of its timber storey stands on the stone. */
        final boolean upper;
        /** How hard it burnt, 0..1: soot, ash and the broken crown. */
        final double burn;
        /** The end wall whose stone gable still stands, the end wall with the chimney, the wall that fell (null: none). */
        Side gable, chimney, fall;
        int fallFrom, fallTo;
        /** Stone height of every wall column (0 = gone), by u, v. */
        final int[][] height;
        /** Floor cells taken by something (hearth, chest, tree, beams) that ash and plants keep off. */
        final boolean[][] taken;
        int treeU = -1, treeV = -1;

        Site(ServerLevel level, BlockPos origin, AshfordTown.Kind kind, int w, int d, Direction front, RandomSource r, long seed) {
            this.level = level;
            this.origin = origin;
            this.kind = kind;
            this.w = w;
            this.d = d;
            this.r = r;
            this.seed = seed;
            turn = AshfordHouse.turn(front);
            height = new int[w][d];
            taken = new boolean[w][d];
            burn = 0.3 + r.nextDouble() * 0.6;
            Side[] ends = w >= d ? new Side[] {Side.LEFT, Side.RIGHT} : new Side[] {Side.FRONT, Side.BACK};
            int e = r.nextInt(2);
            switch (kind) {
                case COTTAGE -> {
                    wall = 3 + r.nextInt(2);
                    upper = false;
                    if (r.nextDouble() < 0.6) gable = ends[e];
                    if (r.nextDouble() < 0.7) chimney = ends[1 - e];
                }
                case TOWNHOUSE -> {
                    wall = 4;
                    upper = true;
                    if (r.nextDouble() < 0.7) gable = ends[e];
                    if (r.nextDouble() < 0.8) chimney = ends[1 - e];
                }
                case SMITHY -> {
                    wall = 4;
                    upper = false;
                    if (r.nextDouble() < 0.4) gable = ends[e];
                }
                case STOREHOUSE -> {
                    wall = 5;
                    upper = false;
                    gable = r.nextDouble() < 0.8 ? Side.BACK : null; // the front keeps its wide door; the back gable stands
                }
                case FOUNDATION -> {
                    wall = 1 + r.nextInt(2);
                    upper = false;
                    if (r.nextDouble() < 0.5) chimney = ends[e];
                }
                default -> { // the chapel draws itself
                    wall = 8;
                    upper = false;
                }
            }
            if (kind != AshfordTown.Kind.FOUNDATION && kind != AshfordTown.Kind.CHAPEL) {
                List<Side> can = new ArrayList<>();
                for (Side sd : Side.values())
                    if (sd != gable && sd != chimney && sd != Side.FRONT && !(sd == Side.BACK && kind == AshfordTown.Kind.SMITHY)) can.add(sd);
                if (can.isEmpty()) can.add(Side.FRONT);
                fall = can.get(r.nextInt(can.size()));
                int len = len(fall), n = 2 + r.nextInt(Math.max(1, Math.min(4, len - 4)));
                fallFrom = 1 + r.nextInt(Math.max(1, len - 2 - n));
                fallTo = Math.min(len - 2, fallFrom + n - 1);
            }
        }

        // ---------------------------------------------------------------- placing

        BlockPos at(int u, int y, int v) {
            return origin.offset(new BlockPos(u - w / 2, y, v - d / 2).rotate(turn));
        }

        void set(int u, int y, int v, BlockState state) {
            level.setBlock(at(u, y, v), state.rotate(turn), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        void set(int u, int y, int v, Block block) {
            set(u, y, v, block.defaultBlockState());
        }

        BlockState get(int u, int y, int v) {
            return level.getBlockState(at(u, y, v));
        }

        boolean air(int u, int y, int v) {
            return get(u, y, v).isAir();
        }

        /** Air or something rubble may cover (grass, a flower). */
        boolean open(int u, int y, int v) {
            BlockState st = get(u, y, v);
            return st.isAir() || st.canBeReplaced() && st.getFluidState().isEmpty();
        }

        /** 0..1 per cell and salt, the same for the same seed. */
        double hash(int u, int v, int salt) {
            long h = seed * 0x9E3779B97F4A7C15L + u * 0xBF58476D1CE4E5B9L + v * 0x94D049BB133111EBL + salt * 0x2545F4914F6CDD1DL;
            h ^= h >>> 31;
            h *= 0x9E3779B97F4A7C15L;
            h ^= h >>> 29;
            return (h >>> 11) * 0x1.0p-53;
        }

        boolean inside(int u, int v) {
            return u > 0 && u < w - 1 && v > 0 && v < d - 1;
        }

        boolean wall(int u, int v) {
            return (u == 0 || u == w - 1 || v == 0 || v == d - 1) && u >= 0 && u < w && v >= 0 && v < d;
        }

        boolean corner(int u, int v) {
            return (u == 0 || u == w - 1) && (v == 0 || v == d - 1);
        }

        int len(Side s) {
            return s == Side.FRONT || s == Side.BACK ? w : d;
        }

        int cu(Side s, int i) {
            return switch (s) {
                case FRONT, BACK -> i;
                case LEFT -> 0;
                case RIGHT -> w - 1;
            };
        }

        int cv(Side s, int i) {
            return switch (s) {
                case FRONT -> 0;
                case BACK -> d - 1;
                case LEFT, RIGHT -> i;
            };
        }

        /** The way out of the house through that wall, in the drawing. */
        Direction out(Side s) {
            return switch (s) {
                case FRONT -> Direction.NORTH;
                case BACK -> Direction.SOUTH;
                case LEFT -> Direction.WEST;
                case RIGHT -> Direction.EAST;
            };
        }

        /** The way along that wall as i grows. */
        Direction along(Side s) {
            return s == Side.FRONT || s == Side.BACK ? Direction.EAST : Direction.SOUTH;
        }

        boolean fallen(int u, int v) {
            if (fall == null) return false;
            for (int i = fallFrom; i <= fallTo; i++) if (cu(fall, i) == u && cv(fall, i) == v) return true;
            return false;
        }

        Side sideOf(int u, int v) {
            if (v == 0) return Side.FRONT;
            if (v == d - 1) return Side.BACK;
            return u == 0 ? Side.LEFT : Side.RIGHT;
        }

        BlockState beam(Direction.Axis axis) {
            return Ashford.CHARRED_BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
        }

        BlockState stair(Block b, Direction facing, boolean top) {
            return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
        }

        BlockState slab(Block b, boolean top) {
            return b.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
        }

        /**
         * Masonry for one block of wall: light fieldstone (cobble, andesite, stone) with dressed quoins at the corners, moss
         * low down and on the shaded back, soot only where the fire licked hottest (high up).
         */
        BlockState stone(int u, int y, int v) {
            double n = hash(u, v, 31 + y), m = hash(u, v, 131 + y);
            if (corner(u, v) && y < wall) {
                if (m < burn * 0.12 * y) return Ashford.SOOTY_STONE.get().defaultBlockState();
                return (y % 2 == 0 ? Blocks.STONE_BRICKS : n < 0.5 ? Blocks.CRACKED_STONE_BRICKS : Blocks.MOSSY_STONE_BRICKS).defaultBlockState();
            }
            if (m < burn * (0.04 + 0.16 * y / Math.max(1, wall))) return (n < 0.2 ? Ashford.MOSSY_SOOTY_STONE : Ashford.SOOTY_STONE).get().defaultBlockState();
            double moss = y <= 0 ? 0.4 : y == 1 ? 0.2 : 0.07;
            if (v == d - 1) moss += 0.12;
            if (n < moss) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            double k = (n - moss) / (1 - moss);
            return (k < 0.5 ? Blocks.COBBLESTONE : k < 0.72 ? Blocks.ANDESITE : k < 0.9 ? Blocks.STONE : Blocks.TUFF).defaultBlockState();
        }

        /** Chimney stone: rubble with dressed courses. */
        BlockState stack(int u, int y, int v) {
            double n = hash(u, v, 141 + y);
            return (n < 0.4 ? Blocks.COBBLESTONE : n < 0.75 ? Blocks.STONE_BRICKS : n < 0.88 ? Blocks.CRACKED_STONE_BRICKS : Blocks.MOSSY_COBBLESTONE).defaultBlockState();
        }

        BlockState ash(int layers) {
            return Ashford.ASH_LAYER.get().defaultBlockState().setValue(SnowLayerBlock.LAYERS, Math.clamp(layers, 1, 8));
        }

        /** A face block (vines, soot, lichen) in the air at u, y, v, stuck to the side towards {@code to}. */
        void face(int u, int y, int v, Block block, Direction to) {
            if (!air(u, y, v)) return;
            BlockState s = block.defaultBlockState();
            if (block instanceof VineBlock) s = s.setValue(VineBlock.getPropertyForFace(to), true);
            else s = s.setValue(MultifaceBlock.getFaceProperty(to), true);
            if (block instanceof SootBlock) s = s.setValue(SootBlock.STAGE, 2 + r.nextInt(2));
            set(u, y, v, s);
        }

        /** Soot from flames that came out of an opening: a few blocks of it up the wall from the air at u, y, v. */
        void soot(int u, int y, int v, Direction to, int up) {
            for (int i = 0; i < up; i++) {
                if (!get(u + to.getStepX(), y + i, v + to.getStepZ()).isSolid()) break;
                face(u, y + i, v, Mechanical.SOOT.get(), to);
            }
        }

        // ---------------------------------------------------------------- the ground

        /** Alone: trees and plants gone round the house, the ground levelled to the floor (sloping off beyond), grass outside. */
        void ground() {
            int m = 4;
            for (int u = -m - 3; u < w + m + 3; u++)
                for (int v = -m - 3; v < d + m + 3; v++) {
                    int out = Math.max(Math.max(-m - u, u - (w - 1) - m), Math.max(-m - v, v - (d - 1) - m));
                    for (int y = 24; y >= -8; y--) {
                        BlockState st = get(u, y, v);
                        if (st.isAir()) continue;
                        if (st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES) || y >= Math.max(0, out) && st.getFluidState().isEmpty())
                            level.setBlock(at(u, y, v), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    if (out > 0) continue;
                    if (!get(u, -1, v).is(Blocks.GRASS_BLOCK)) set(u, -1, v, Blocks.GRASS_BLOCK);
                    for (int y = -2; y > -12; y--) {
                        BlockState below = get(u, y, v);
                        if (below.isSolid() && below.getFluidState().isEmpty()) break;
                        set(u, y, v, Blocks.DIRT);
                    }
                }
        }

        /** In the town (graded already): only the plants on the pad go, so nothing grows out of the floorboards' edges. */
        void clearAbove() {
            for (int u = 0; u < w; u++)
                for (int v = 0; v < d; v++)
                    for (int y = 0; y < 3; y++)
                        if (!air(u, y, v)) level.setBlock(at(u, y, v), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        // ---------------------------------------------------------------- the stone ground floor

        /**
         * The stone ground floor on a footing: a ragged crown, quoins, the door and windows framed in dressed stone under
         * charred lintels with sills outside, soot licking up over them. A foundation keeps a course or two and its door gap.
         */
        void walls() {
            boolean low = kind == AshfordTown.Kind.FOUNDATION;
            for (int u = 0; u < w; u++)
                for (int v = 0; v < d; v++) {
                    if (!wall(u, v)) continue;
                    set(u, -1, v, Blocks.COBBLESTONE); // the footing
                    double n = hash(u / 2, v / 2, 7) * 0.6 + hash(u, v, 8) * 0.4;
                    int h = low ? (n < 0.25 ? 0 : n < 0.85 ? wall : wall + 1)
                            : n < 0.55 - burn * 0.2 ? wall : n < 0.85 ? wall - 1 : wall - 2;
                    if (corner(u, v) && !low) h = wall;
                    height[u][v] = Math.max(h, 0);
                    for (int y = 0; y < h; y++) set(u, y, v, stone(u, y, v));
                    if (!low && h < wall && h > 0 && hash(u, v, 9) < 0.45) set(u, h, v, slab(hash(u, v, 10) < 0.5 ? Blocks.COBBLESTONE_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB, false));
                }
            // the door: in the front wall's middle (the storehouse's wide cart door three across)
            int doorW = kind == AshfordTown.Kind.STOREHOUSE ? 3 : 1, doorH = kind == AshfordTown.Kind.STOREHOUSE ? 3 : 2;
            int d0 = w / 2 - doorW / 2;
            for (int u = d0; u < d0 + doorW; u++) {
                for (int y = 0; y < Math.max(doorH, height[u][0]) + 1; y++) set(u, y, 0, Blocks.AIR);
                set(u, -1, 0, Blocks.COARSE_DIRT);
                if (low) {
                    height[u][0] = 0;
                    continue;
                }
                height[u][0] = Math.max(height[u][0], doorH + 1);
                set(u, doorH, 0, beam(Direction.Axis.X));
                for (int y = doorH + 1; y < Math.min(wall, height[u][0]); y++) set(u, y, 0, stone(u, y, 0));
            }
            if (low) return;
            for (int y = 0; y < doorH; y++) { // jambs of dressed stone
                set(d0 - 1, y, 0, (y == 0 ? Blocks.STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS).defaultBlockState());
                set(d0 + doorW, y, 0, Blocks.STONE_BRICKS.defaultBlockState());
                height[d0 - 1][0] = Math.max(height[d0 - 1][0], y + 1);
                height[d0 + doorW][0] = Math.max(height[d0 + doorW][0], y + 1);
            }
            soot(d0, doorH, -1, Direction.SOUTH, 2);
            // the windows
            for (Side sd : Side.values()) {
                if (sd == gable && kind != AshfordTown.Kind.STOREHOUSE || sd == chimney) continue;
                int len = len(sd);
                if (kind == AshfordTown.Kind.STOREHOUSE) { // slits high up, every third block
                    for (int i = 2; i < len - 2; i += 3) if (sd != Side.FRONT || Math.abs(i - w / 2) > 2) window(sd, i, 3, 1);
                    continue;
                }
                int tall = wall >= 4 ? 2 : 1;
                if (sd == Side.LEFT || sd == Side.RIGHT) {
                    if (len >= 8) window(sd, len / 2 + (r.nextBoolean() ? 0 : -1), 1, tall);
                    continue;
                }
                int mid = w / 2;
                if (sd == Side.FRONT) {
                    if (w >= 9) {
                        window(sd, mid - 2 - r.nextInt(2), 1, tall);
                        window(sd, mid + 2 + r.nextInt(2), 1, tall);
                    } else window(sd, mid + (r.nextBoolean() ? 2 : -2), 1, tall);
                } else window(sd, mid + (r.nextBoolean() ? 1 : -1), 1, tall);
            }
            // soot on the walls inside, high up where the room burnt hottest
            for (int u = 1; u < w - 1; u++)
                for (int v = 1; v < d - 1; v++)
                    for (Direction to : Direction.Plane.HORIZONTAL) {
                        int nu = u + to.getStepX(), nv = v + to.getStepZ();
                        if (!wall(nu, nv)) continue;
                        for (int y = 1; y < height[nu][nv]; y++)
                            if (hash(u * 4 + to.get2DDataValue(), v, 40 + y) < burn * 0.18 * y) face(u, y, v, Mechanical.SOOT.get(), to);
                    }
        }

        /** A window in wall {@code sd} at i: open from y0 for {@code tall} blocks, dressed jambs, a charred lintel and a stone sill outside. */
        void window(Side sd, int i, int y0, int tall) {
            int len = len(sd);
            if (i <= 1 || i >= len - 2) return;
            int u = cu(sd, i), v = cv(sd, i);
            Direction out = out(sd), al = along(sd);
            int top = y0 + tall;
            height[u][v] = Math.max(height[u][v], top + 1);
            for (int y = 0; y <= top; y++)
                set(u, y, v, y >= y0 && y < top ? Blocks.AIR.defaultBlockState() : y == top ? beam(al.getAxis()) : stone(u, y, v));
            for (int s = -1; s <= 1; s += 2) {
                int ju = u + al.getStepX() * s, jv = v + al.getStepZ() * s;
                if (!wall(ju, jv) || corner(ju, jv)) continue;
                for (int y = y0; y < top; y++)
                    if (y < height[ju][jv]) set(ju, y, jv, (hash(ju, jv, 20 + y) < 0.3 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState());
            }
            int ou = u + out.getStepX(), ov = v + out.getStepZ();
            if (y0 >= 1 && open(ou, y0 - 1, ov) && get(ou, y0 - 2, ov).isSolid()) set(ou, y0 - 1, ov, slab(Blocks.STONE_BRICK_SLAB, true));
            if (hash(u, v, 21) < burn) soot(ou, top, ov, out.getOpposite(), 2);
        }

        /**
         * The stone gable of one end wall left standing over the burnt roof: stepped up at 45° to a peak (higher still over a
         * townhouse's storey), capped with stairs, its top broken on one slope; a loft window, and the ridge beam's charred
         * stump still lodged in it.
         */
        void gable() {
            if (gable == null) return;
            int len = len(gable), base = wall + (upper ? 3 : 0);
            int broken = hash(0, 0, 50) < 0.5 ? -1 : r.nextInt(2); // which slope lost its top course (none: -1)
            int mid2 = len - 1; // twice the middle
            Direction al = along(gable);
            for (int i = 0; i < len; i++) {
                int u = cu(gable, i), v = cv(gable, i);
                int e = Math.min(i, len - 1 - i);
                boolean lostTop = broken >= 0 && (broken == 0 ? i * 2 < mid2 - 2 : i * 2 > mid2 + 2) && e > 0;
                int top = base - 1 + e - (lostTop ? 1 + (int) (hash(u, v, 51) * 2) : 0);
                for (int y = Math.min(height[u][v], wall); y <= top; y++) set(u, y, v, stone(u, Math.min(y, wall - 1), v));
                height[u][v] = top + 1;
                if (lostTop) continue;
                if (i * 2 == mid2) set(u, top + 1, v, slab(Blocks.STONE_BRICK_SLAB, false));
                else set(u, top + 1, v, stair(Blocks.STONE_BRICK_STAIRS, i * 2 < mid2 ? al : al.getOpposite(), false));
                height[u][v] = top + 2;
            }
            int m = len / 2, peak = base - 1 + Math.min(m, len - 1 - m);
            int mu = cu(gable, m), mv = cv(gable, m);
            Direction in = out(gable).getOpposite();
            if (peak - base >= 3) { // a loft window under the peak
                set(mu, base + 1, mv, Blocks.AIR);
                set(mu, base + 2, mv, beam(al.getAxis()));
            }
            int stub = 2 + r.nextInt(3);
            for (int k = 1; k <= stub; k++) {
                int u = mu + in.getStepX() * k, v = mv + in.getStepZ() * k;
                if (!inside(u, v)) break;
                set(u, peak - 1, v, beam(in.getAxis()));
            }
        }

        /** The chimney of one end wall, whole above the ruin: a breast inside with a cold hearth, the stack capped in stone. */
        void chimney() {
            if (chimney == null) return;
            int len = len(chimney), i0 = len / 2;
            Direction in = out(chimney).getOpposite(), al = along(chimney);
            boolean stump = kind == AshfordTown.Kind.FOUNDATION;
            int breastH = stump ? 1 : wall + 2;
            int top = stump ? 2 + r.nextInt(2) : wall + 5 + r.nextInt(2) + (upper ? 3 : 0);
            for (int i = i0 - 1; i <= i0 + 1; i++) {
                int u = cu(chimney, i), v = cv(chimney, i);
                for (int y = 0; y < breastH; y++) set(u, y, v, stack(u, y, v));
                height[u][v] = Math.max(height[u][v], breastH);
                int iu = u + in.getStepX(), iv = v + in.getStepZ(); // the breast inside
                if (i != i0) {
                    for (int y = 0; y < Math.min(breastH, wall); y++) set(iu, y, iv, stack(iu, y, iv));
                    taken[iu][iv] = true;
                }
            }
            int u0 = cu(chimney, i0), v0 = cv(chimney, i0);
            for (int y = breastH; y < top; y++) set(u0, y, v0, stack(u0, y, v0));
            height[u0][v0] = Math.max(top, breastH) + 1;
            if (!stump) {
                for (int i : new int[] {i0 - 1, i0 + 1})
                    set(cu(chimney, i), breastH, cv(chimney, i), stair(Blocks.STONE_BRICK_STAIRS, i < i0 ? al : al.getOpposite(), false));
                set(u0, top, v0, slab(Blocks.STONE_BRICK_SLAB, false));
                for (Direction f : Direction.Plane.HORIZONTAL) // black at the mouth
                    if (hash(f.get2DDataValue(), 0, 55) < 0.6) face(u0 + f.getStepX(), top - 1, v0 + f.getStepZ(), Mechanical.SOOT.get(), f.getOpposite());
            }
            // the fireplace: a cold campfire in the breast's opening, a charred lintel over it
            int hu = u0 + in.getStepX(), hv = v0 + in.getStepZ();
            set(hu, -1, hv, Ashford.SOOTY_STONE.get());
            set(hu, 0, hv, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false).setValue(CampfireBlock.FACING, in));
            taken[hu][hv] = true;
            if (!stump) {
                set(hu, 1, hv, Blocks.AIR);
                set(hu, 2, hv, beam(al.getAxis()));
                for (int y = 3; y < wall; y++) set(hu, y, hv, stack(hu, y, hv));
                soot(hu + in.getStepX(), 2, hv + in.getStepZ(), in.getOpposite(), 2);
            }
            for (int s = -1; s <= 1; s += 2) {
                int au = hu + in.getStepX() + al.getStepX() * s, av = hv + in.getStepZ() + al.getStepZ() * s;
                if (inside(au, av) && open(au, 0, av)) set(au, 0, av, ash(1 + r.nextInt(2)));
            }
        }

        /**
         * The charred frame of a townhouse's timber storey: a sole beam along the wall heads, thin posts standing up from it
         * at the corners and every other block (burnt down to different heights), a head beam where two still reach, panels
         * of wattle and daub or plaster left between some; joists across the room and a scrap of the upper floor.
         */
        void storey() {
            if (!upper) {
                if (kind == AshfordTown.Kind.COTTAGE || kind == AshfordTown.Kind.SMITHY) // a few rafters' stubs on the wall heads
                    for (int u = 0; u < w; u++)
                        for (int v = 0; v < d; v++)
                            if (wall(u, v) && !corner(u, v) && height[u][v] == wall && hash(u, v, 61) < 0.12 && air(u, wall, v))
                                set(u, wall, v, slab(Ashford.CHARRED_SLAB.get(), false));
                return;
            }
            Block daub = block("wattle_and_daub"), plaster = block("white_lime_plaster");
            for (Side sd : Side.values()) {
                if (sd == gable) continue;
                int len = len(sd);
                Direction al = along(sd);
                int[] post = new int[len];
                boolean[] sole = new boolean[len];
                for (int i = 0; i < len; i++) {
                    int u = cu(sd, i), v = cv(sd, i);
                    if (height[u][v] < wall || fallen(u, v) || !air(u, wall, v) && !get(u, wall, v).is(Ashford.CHARRED_POST.get())) continue;
                    sole[i] = !corner(u, v) && hash(u, v, 62) < 0.8;
                    if (sole[i]) set(u, wall, v, beam(al.getAxis()));
                    if (i % 2 == 0 || i == len - 1) {
                        double n = hash(u, v, 60);
                        post[i] = n < 0.15 ? 0 : 1 + (int) (n * 3.3); // 0..3 above the sole
                        int y0 = sole[i] ? wall + 1 : wall;
                        for (int y = y0; y < wall + 1 + post[i] && post[i] > 0; y++) set(u, y, v, Ashford.CHARRED_POST.get().defaultBlockState());
                        height[u][v] = Math.max(height[u][v], wall + 1 + post[i]);
                    }
                }
                for (int i = 1; i < len - 1; i += 2) {
                    if (post[i - 1] < 2 || post[i + 1] < 2 || !sole[i]) continue;
                    int u = cu(sd, i), v = cv(sd, i);
                    double n = hash(u, v, 63);
                    if (n < 0.45) {
                        Block panel = n < 0.28 ? daub : plaster;
                        int up = Math.min(post[i - 1], post[i + 1]) >= 3 && n < 0.3 ? 2 : 1;
                        for (int y = wall + 1; y <= wall + up; y++) set(u, y, v, panel);
                        Direction out = out(sd);
                        if (hash(u, v, 64) < burn) face(u + out.getStepX(), wall + up, v + out.getStepZ(), Mechanical.SOOT.get(), out.getOpposite());
                    }
                    if (post[i - 1] >= 3 && post[i + 1] >= 3 && hash(u, v, 65) < 0.6) // the head beam across the two posts
                        for (int k = -1; k <= 1; k++) set(cu(sd, i + k), wall + 4, cv(sd, i + k), beam(al.getAxis()));
                }
            }
            // joists across the short way, each burnt through somewhere
            boolean acrossV = w >= d;
            int span = acrossV ? w : d, run = acrossV ? d : w;
            for (int a = 2; a < span - 2; a += 2) {
                if (hash(a, 0, 66) < 0.3) continue;
                int gapAt = 1 + (int) (hash(a, 1, 67) * (run - 2)), gap = 1 + (int) (hash(a, 2, 68) * 3);
                for (int b = 1; b < run - 1; b++)
                    if (b < gapAt || b >= gapAt + gap) {
                        int u = acrossV ? a : b, v = acrossV ? b : a;
                        if (air(u, wall - 1, v)) set(u, wall - 1, v, beam(acrossV ? Direction.Axis.Z : Direction.Axis.X));
                    }
            }
            // a scrap of the upper floor in the back corner, ash on it
            for (int u = 1; u <= 2; u++)
                for (int v = d - 3; v <= d - 2; v++) {
                    if (u == 2 && v == d - 3 || taken[u][v] || !air(u, wall - 1, v) && !get(u, wall - 1, v).is(Ashford.CHARRED_BEAM.get())) continue;
                    set(u, wall - 1, v, Ashford.CHARRED_PLANKS.get());
                    if (hash(u, v, 69) < 0.6 && air(u, wall, v)) set(u, wall, v, ash(1));
                }
        }

        /** What the trade left: the smithy's cold forge, anvil and quench tub; the storehouse's barrels and fallen beams. */
        void trade() {
            if (kind == AshfordTown.Kind.SMITHY) {
                int c = w / 2, v0 = d - 3;
                // the forge: a stone hearth against the back wall, a cold fire in its bed, a hood and a stack over it
                for (int u = c - 1; u <= c + 1; u++) {
                    set(u, 0, d - 2, Blocks.STONE_BRICKS);
                    set(u, 0, v0, Blocks.STONE_BRICKS);
                    taken[u][d - 2] = taken[u][v0] = true;
                }
                set(c, 1, v0, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false).setValue(CampfireBlock.FACING, Direction.NORTH));
                set(c - 1, 1, v0, Blocks.STONE_BRICK_WALL);
                set(c + 1, 1, v0, Blocks.STONE_BRICK_WALL);
                for (int u = c - 1; u <= c + 1; u++) set(u, 2, v0, stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, true));
                for (int u = c - 1; u <= c + 1; u++) for (int y = 1; y < wall + 1; y++) set(u, y, d - 2, stack(u, y, d - 2));
                int top = wall + 4 + r.nextInt(2);
                for (int y = 0; y < top; y++) set(c, y, d - 1, stack(c, y, d - 1));
                for (int y = wall + 1; y < top; y++) set(c, y, d - 2, stack(c, y, d - 2));
                set(c, top, d - 1, slab(Blocks.STONE_BRICK_SLAB, false));
                height[c][d - 1] = top + 1;
                soot(c, 3, v0, Direction.SOUTH, 2);
                set(c, 0, v0 - 2, Blocks.DAMAGED_ANVIL.defaultBlockState().setValue(net.minecraft.world.level.block.AnvilBlock.FACING, Direction.EAST));
                taken[c][v0 - 2] = true;
                if (inside(c + 2, v0 - 1)) {
                    set(c + 2, 0, v0 - 1, Blocks.CAULDRON);
                    taken[c + 2][v0 - 1] = true;
                }
                if (inside(1, 2)) {
                    set(1, 0, 2, Blocks.GRINDSTONE.defaultBlockState().setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE,
                            net.minecraft.world.level.block.state.properties.AttachFace.FLOOR).setValue(net.minecraft.world.level.block.GrindstoneBlock.FACING, Direction.SOUTH));
                    taken[1][2] = true;
                }
            } else if (kind == AshfordTown.Kind.STOREHOUSE) {
                for (int k = 0; k < 4 + r.nextInt(3); k++) {
                    int u = 1 + r.nextInt(w - 2), v = 3 + r.nextInt(d - 4);
                    if (taken[u][v] || u == w / 2) continue;
                    set(u, 0, v, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING,
                            r.nextInt(3) == 0 ? Direction.Plane.HORIZONTAL.getRandomDirection(r) : Direction.UP));
                    taken[u][v] = true;
                }
                // the roof came down inside: beams heaped along the middle
                for (int k = 0; k < 3; k++) {
                    int v0 = 3 + r.nextInt(d - 5), u0 = 1 + r.nextInt(Math.max(1, w - 5));
                    for (int u = u0; u < Math.min(w - 1, u0 + 3 + r.nextInt(2)); u++)
                        if (!taken[u][v0]) {
                            set(u, 0, v0, beam(Direction.Axis.X));
                            taken[u][v0] = true;
                        }
                }
            }
        }

        /** One wall's fallen stretch: down to a course or nothing, its stones spilled out in a fan, moss on them; some fell in. */
        void collapse() {
            if (fall == null) return;
            Direction out = out(fall), in = out.getOpposite();
            for (int i = fallFrom; i <= fallTo; i++) {
                int u = cu(fall, i), v = cv(fall, i);
                int h = hash(u, v, 70) < 0.5 ? 0 : 1;
                height[u][v] = h;
                for (int y = h; y < wall + 9; y++) set(u, y, v, Blocks.AIR);
                if (h == 1 && hash(u, v, 71) < 0.5) set(u, 1, v, slab(Blocks.COBBLESTONE_SLAB, false));
            }
            for (int k = 1; k <= 4; k++)
                for (int i = fallFrom - 1; i <= fallTo + 1; i++) {
                    if (i < 0 || i >= len(fall)) continue;
                    double chance = 0.85 - k * 0.2 - (i < fallFrom || i > fallTo ? 0.25 : 0);
                    int u = cu(fall, i) + out.getStepX() * k, v = cv(fall, i) + out.getStepZ() * k;
                    double n = hash(u, v, 72);
                    if (!open(u, 0, v) || !get(u, -1, v).isSolid()) continue;
                    if (n > chance) {
                        if (n < chance + 0.25) rock(u, v);
                        continue;
                    }
                    if (k == 1 && n < chance * 0.4) {
                        set(u, 0, v, stone(u, 0, v));
                        if (open(u, 1, v)) set(u, 1, v, slab(Blocks.COBBLESTONE_SLAB, false));
                    } else if (n < chance * 0.7) set(u, 0, v, hash(u, v, 73) < 0.4 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : stone(u, 0, v));
                    else set(u, 0, v, slab(hash(u, v, 74) < 0.5 ? Blocks.COBBLESTONE_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB, false));
                    if (open(u, 1, v) && get(u, 0, v).isCollisionShapeFullBlock(level, at(u, 0, v)) && hash(u, v, 75) < 0.3) set(u, 1, v, Blocks.MOSS_CARPET);
                }
            for (int i = fallFrom; i <= fallTo; i++) {
                int u = cu(fall, i) + in.getStepX(), v = cv(fall, i) + in.getStepZ();
                if (!inside(u, v) || taken[u][v]) continue;
                if (hash(u, v, 76) < 0.6) set(u, 0, v, hash(u, v, 77) < 0.5 ? slab(Blocks.COBBLESTONE_SLAB, false) : stone(u, 0, v));
                taken[u][v] = true;
            }
        }

        /**
         * The fire and a century of weather: most walls broken down to one to four courses, ragged and gapped, a whole side
         * often gone to its footing and lying as rubble out on the ground; only now and then one piece still stands tall (the
         * gable end, the chimney stack or a corner) over the rest. A quarter are razed to a corner and their footings.
         */
        void ruin() {
            double a = hash(0, 0, 300);
            boolean razed = kind == AshfordTown.Kind.FOUNDATION || a > 0.72;
            boolean keepGable = !razed && gable != null && a < 0.12, keepChimney = !razed && chimney != null && a >= 0.12 && a < 0.24;
            int cu0 = hash(0, 1, 301) < 0.5 ? 0 : w - 1, cv0 = hash(1, 0, 301) < 0.5 ? 0 : d - 1; // the corner that stands highest
            int cornerH = razed ? 2 + (int) (hash(0, 2, 302) * 3) : a < 0.32 && !keepGable && !keepChimney ? 5 + (int) (hash(0, 3, 302) * 2) : 0;
            Side gone = !razed && hash(0, 4, 303) < 0.45 ? Side.values()[1 + (int) (hash(0, 5, 303) * 3)] : null; // never the front
            int top = wall + 16;
            for (int u = -1; u <= w; u++)
                for (int v = -1; v <= d; v++) {
                    boolean in = u >= 0 && u < w && v >= 0 && v < d;
                    if (!in) continue;
                    int cap;
                    if (wall(u, v)) {
                        double n = hash(u / 2, v / 2, 304) * 0.55 + hash(u, v, 305) * 0.45;
                        cap = razed ? (n < 0.45 ? 0 : 1) : n < 0.16 ? 0 : 1 + (int) (n * n * 4.2);
                        if (gone != null && sideOf(u, v) == gone && !corner(u, v)) cap = n < 0.5 ? 0 : 1;
                        if (Math.abs(u - cu0) + Math.abs(v - cv0) <= (cornerH >= 5 ? 2 : 1) && cornerH > 0)
                            cap = Math.max(cap, cornerH - Math.abs(u - cu0) - Math.abs(v - cv0));
                    } else cap = razed ? 1 : kind == AshfordTown.Kind.SMITHY ? 3 : 2;
                    if (keepGable && !razed && sideOf(u, v) == gable && wall(u, v)) cap = top;
                    if (keepChimney && nearChimney(u, v)) cap = top;
                    int had = 0;
                    for (int y = Math.max(cap, 0); y < top; y++)
                        if (!air(u, y, v)) {
                            if (!get(u, y, v).is(Ashford.ASHFORD_CHEST.get())) set(u, y, v, Blocks.AIR);
                            had++;
                        }
                    if (wall(u, v)) {
                        height[u][v] = Math.min(height[u][v], cap);
                        if (cap > 0 && cap < 5 && had > 0 && hash(u, v, 306) < 0.35 && air(u, cap, v))
                            set(u, cap, v, slab(hash(u, v, 307) < 0.5 ? Blocks.COBBLESTONE_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB, false));
                        if (had >= 2 && !corner(u, v)) spill(u, v, sideOf(u, v), had, gone != null && sideOf(u, v) == gone);
                    }
                }
            // soot and lichen left hanging on air where the stone they clung to came down
            for (int u = -1; u <= w; u++)
                for (int v = -1; v <= d; v++)
                    for (int y = 0; y < top; y++) {
                        BlockState st = get(u, y, v);
                        if (!(st.getBlock() instanceof MultifaceBlock) || st.is(Blocks.VINE)) continue;
                        boolean held = false;
                        for (Direction f : Direction.values()) held |= st.getValue(MultifaceBlock.getFaceProperty(f)) && get(u + f.getStepX(), y + f.getStepY(), v + f.getStepZ()).isSolid();
                        if (!held) set(u, y, v, Blocks.AIR);
                    }
            if (treeU < 0 && hash(0, 6, 308) < 0.45 && w > 4 && d > 4) { // a young tree come up in the ruin
                int u = 2 + (int) (hash(0, 7, 308) * (w - 4)), v = 2 + (int) (hash(0, 8, 308) * (d - 4));
                if (!taken[u][v] && air(u, 0, v) && air(u, 1, v)) {
                    set(u, -1, v, Blocks.DIRT);
                    treeU = u;
                    treeV = v;
                    taken[u][v] = true;
                }
            }
        }

        boolean nearChimney(int u, int v) {
            if (chimney == null) return false;
            int i0 = len(chimney) / 2;
            Direction in = out(chimney).getOpposite();
            for (int i = i0 - 1; i <= i0 + 1; i++)
                for (int k = 0; k <= 1; k++)
                    if (cu(chimney, i) + in.getStepX() * k == u && cv(chimney, i) + in.getStepZ() * k == v) return true;
            return false;
        }

        /** The stones of a wall column that came down, lying out from it: a heap at the foot, a fallen wall laid flat further out. */
        void spill(int u, int v, Side sd, int had, boolean laidFlat) {
            Direction out = out(sd);
            int reach = laidFlat ? Math.min(had, 4) : 1 + Math.min(had / 3, 2);
            for (int k = 1; k <= reach; k++) {
                int ou = u + out.getStepX() * k, ov = v + out.getStepZ() * k;
                double n = hash(ou, ov, 310 + k);
                if (n > (laidFlat ? 0.85 : 0.75 - k * 0.15)) continue;
                int y = open(ou, 0, ov) && get(ou, -1, ov).isSolid() ? 0 : open(ou, -1, ov) && get(ou, -2, ov).isSolid() ? -1 : 9;
                if (y == 9) continue;
                if (laidFlat || n < 0.35) set(ou, y, ov, n < 0.12 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : stone(ou, 0, ov));
                else if (n < 0.55) set(ou, y, ov, slab(n < 0.45 ? Blocks.COBBLESTONE_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB, false));
                else if (y == 0) rock(ou, ov);
                if (!laidFlat && k == 1 && had >= 4 && n < 0.2 && open(ou, y + 1, ov)) set(ou, y + 1, ov, slab(Blocks.COBBLESTONE_SLAB, false)); // a heap
                if (open(ou, y + 1, ov) && hash(ou, ov, 315) < 0.15 && get(ou, y, ov).isCollisionShapeFullBlock(level, at(ou, y, ov))) set(ou, y + 1, ov, Blocks.MOSS_CARPET);
            }
        }

        void rock(int u, int v) {
            if (!open(u, 0, v)) return;
            Block loose = hash(u, v, 78) < 0.7 ? Mechanical.LOOSE_STONE.get() : block("loose_andesite");
            set(u, 0, v, loose.defaultBlockState().setValue(com.mechanical.RockBlock.SIZE, 1 + (int) (hash(u, v, 79) * 3)));
        }

        /**
         * The floor: burnt boards where they held, black earth where they burnt through, grass where the light gets in;
         * ash over it, heaped against the walls and thickest where it burnt hottest; a fallen beam or two lying across.
         */
        void floor() {
            boolean grassy = kind == AshfordTown.Kind.FOUNDATION;
            double treeChance = grassy ? 0.75 : kind == AshfordTown.Kind.STOREHOUSE ? 0.3 : 0.45;
            if (hash(1, 1, 86) < treeChance)
                for (int tries = 0; tries < 20 && treeU < 0; tries++) {
                    int u = 2 + r.nextInt(Math.max(1, w - 4)), v = 2 + r.nextInt(Math.max(1, d - 4));
                    if (u % 2 == 1 && !taken[u][v] && air(u, 0, v) && air(u, wall - 1, v)) {
                        treeU = u;
                        treeV = v;
                    }
                }
            for (int u = 1; u < w - 1; u++)
                for (int v = 1; v < d - 1; v++) {
                    if (taken[u][v] || !open(u, 0, v)) continue;
                    double n = hash(u / 2, v / 2, 80) * 0.5 + hash(u, v, 81) * 0.5;
                    double light = fall == null ? 0 : Math.max(0, 1 - distToFall(u, v) / 3.0);
                    double nearTree = treeU < 0 ? 0 : Math.max(0, 1 - (Math.abs(u - treeU) + Math.abs(v - treeV)) / 2.5);
                    BlockState under;
                    if (n + light * 0.5 + nearTree * 0.6 + (grassy ? 0.35 : 0) > 0.82) under = Blocks.GRASS_BLOCK.defaultBlockState();
                    else if (n < 0.45 && !grassy) under = Ashford.CHARRED_PLANKS.get().defaultBlockState();
                    else under = (hash(u, v, 82) < 0.5 ? ScorchedBarrens.BURNT_SOIL.get() : Blocks.COARSE_DIRT).defaultBlockState();
                    set(u, -1, v, under);
                }
            // fallen beams across the floor
            if (kind != AshfordTown.Kind.FOUNDATION)
                for (int i = 0; i < 1 + r.nextInt(2); i++) {
                    boolean alongU = r.nextBoolean();
                    int len = 2 + r.nextInt(2);
                    int u0 = 1 + r.nextInt(Math.max(1, w - 2 - (alongU ? len : 0))), v0 = 2 + r.nextInt(Math.max(1, d - 3 - (alongU ? 0 : len)));
                    for (int k = 0; k < len; k++) {
                        int u = u0 + (alongU ? k : 0), v = v0 + (alongU ? 0 : k);
                        if (!inside(u, v) || taken[u][v] || u == treeU && v == treeV || !open(u, 0, v) || u == w / 2 && v == 1) break;
                        set(u, 0, v, beam(alongU ? Direction.Axis.X : Direction.Axis.Z));
                        taken[u][v] = true;
                    }
                }
            // ash: drifted against the walls, thick where it burnt hottest, none on the grass
            for (int u = 1; u < w - 1; u++)
                for (int v = 1; v < d - 1; v++) {
                    if (taken[u][v] || !air(u, 0, v) || get(u, -1, v).is(Blocks.GRASS_BLOCK) || u == treeU && v == treeV) continue;
                    int walls = 0;
                    for (Direction to : Direction.Plane.HORIZONTAL)
                        if (wall(u + to.getStepX(), v + to.getStepZ()) && height[u + to.getStepX()][v + to.getStepZ()] > 1) walls++;
                    double n = hash(u, v, 85);
                    if (n > burn * (0.45 + walls * 0.25)) continue;
                    set(u, 0, v, ash(1 + walls / 2 + (n < burn * 0.2 ? 1 : 0)));
                }
        }

        double distToFall(int u, int v) {
            double best = 99;
            for (int i = fallFrom; i <= fallTo; i++) best = Math.min(best, Math.abs(u - cu(fall, i)) + Math.abs(v - cv(fall, i)));
            return best;
        }

        /** {@code n} Ashford Chests in the corners away from the door, facing the room, on a board of their own. */
        List<BlockPos> chests(int n) {
            List<BlockPos> out = new ArrayList<>();
            int[][] spots = kind == AshfordTown.Kind.CHAPEL ? new int[][] {{2, d - 3}, {w - 2, 2}, {1, 4}}
                    : new int[][] {{w - 2, d - 2}, {1, d - 2}, {w - 2, 1}, {1, 1}, {w / 2 + 1, d - 2}, {w / 2 - 1, d - 2}};
            for (int[] s : spots) {
                if (out.size() >= n) break;
                int u = s[0], v = s[1];
                if (!inside(u, v) || taken[u][v] || Math.abs(u - w / 2) <= 1 && v == 1 || !open(u, 0, v) || !open(u, 1, v) || u == treeU && v == treeV) continue;
                Direction face = u < w / 2 ? Direction.EAST : Direction.WEST;
                set(u, -1, v, Ashford.CHARRED_PLANKS.get());
                set(u, 0, v, Ashford.ASHFORD_CHEST.get().defaultBlockState().setValue(AshfordChest.FACING, face));
                taken[u][v] = true;
                out.add(at(u, 0, v));
            }
            return out;
        }

        /** The wood coming back: a young tree in the room, grass and fireweed, vines down the walls, moss on their heads. */
        void nature() {
            boolean birch = hash(0, 0, 90) < 0.5;
            if (treeU > 0) tree(treeU, treeV, birch);
            for (int u = 1; u < w - 1; u++)
                for (int v = 1; v < d - 1; v++) {
                    if (taken[u][v] || !air(u, 0, v) || !get(u, -1, v).is(Blocks.GRASS_BLOCK) || Math.abs(u - w / 2) <= 1 && v <= 2) continue; // the way in stays open
                    double n = hash(u, v, 91);
                    if (n < 0.12 && air(u, 1, v)) tall(u, v, ScorchedBarrens.FIREWEED.get());
                    else if (n < 0.2) set(u, 0, v, Blocks.FERN);
                    else if (n < 0.6) set(u, 0, v, Blocks.SHORT_GRASS);
                    else if (n < 0.67) set(u, 0, v, Blocks.BUSH);
                    else if (n < 0.7) set(u, 0, v, (birch ? Blocks.BIRCH_SAPLING : Blocks.OAK_SAPLING));
                }
            // vines down the outside of the walls (thickest on the back), moss and lichen on the wall heads
            for (int u = 0; u < w; u++)
                for (int v = 0; v < d; v++) {
                    if (!wall(u, v)) continue;
                    int h = Math.min(height[u][v], wall + 6);
                    for (Direction out : Direction.Plane.HORIZONTAL) {
                        int ou = u + out.getStepX(), ov = v + out.getStepZ();
                        if (ou >= 0 && ou < w && ov >= 0 && ov < d) continue; // only faces looking out of the house
                        double chance = out == Direction.SOUTH ? 0.65 : 0.4;
                        if (h < 2 || hash(u * 4 + out.get2DDataValue(), v, 93) > chance) continue;
                        int hang = 1 + (int) (hash(u, v, 94 + out.get2DDataValue()) * (h - 1));
                        for (int y = h - 1; y >= h - hang && y >= 0; y--) {
                            if (!get(u, y, v).isCollisionShapeFullBlock(level, at(u, y, v))) break;
                            face(ou, y, ov, Blocks.VINE, out.getOpposite());
                        }
                    }
                    int top = 0;
                    while (top < wall + 16 && !air(u, top, v)) top++;
                    double n = hash(u, v, 95);
                    BlockState under = get(u, top - 1, v);
                    if (top > 0 && n < 0.5 && under.isFaceSturdy(level, at(u, top - 1, v), Direction.UP) && !under.is(Ashford.CHARRED_BEAM.get()))
                        set(u, top, v, Blocks.MOSS_CARPET);
                    else if (n > 0.92 && h > 1)
                        for (Direction out : Direction.Plane.HORIZONTAL) {
                            int ou = u + out.getStepX(), ov = v + out.getStepZ();
                            if ((ou < 0 || ou >= w || ov < 0 || ov >= d) && get(u, h - 1, v).isCollisionShapeFullBlock(level, at(u, h - 1, v))) {
                                face(ou, h - 1, ov, WardensFinds.LICHEN.get(), out.getOpposite());
                                break;
                            }
                        }
                }
        }

        void tall(int u, int v, Block plant) {
            BlockState s = plant.defaultBlockState();
            set(u, 0, v, s.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
            set(u, 1, v, s.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        }

        /** A young birch or oak grown up through the floor since the fire, its crown over the wall heads. */
        void tree(int u, int v, boolean birch) {
            BlockState log = (birch ? Blocks.BIRCH_LOG : Blocks.OAK_LOG).defaultBlockState();
            BlockState leaves = (birch ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            int h = Math.max(5, Math.min(wall, 6) + 2) + r.nextInt(2);
            set(u, -1, v, Blocks.DIRT);
            for (int y = 0; y < h; y++) {
                if (y > 0 && !open(u, y, v)) {
                    h = y;
                    break;
                }
                set(u, y, v, log);
            }
            for (int y = h - 2; y <= h + 1; y++) {
                int rad = y == h - 2 || y == h + 1 ? 1 : 2;
                for (int du = -rad; du <= rad; du++)
                    for (int dv = -rad; dv <= rad; dv++) {
                        if (du == 0 && dv == 0 && y < h) continue;
                        if (rad == 1 && Math.abs(du) + Math.abs(dv) > 1) continue;
                        if (rad == 2 && Math.abs(du) == 2 && Math.abs(dv) == 2) continue;
                        if (rad == 2 && (Math.abs(du) == 2 || Math.abs(dv) == 2) && hash(u + du, v + dv, 96 + y) < 0.35) continue;
                        if (air(u + du, y, v + dv)) set(u + du, y, v + dv, leaves);
                    }
            }
            taken[u][v] = true;
        }

        // ---------------------------------------------------------------- the chapel

        /** Chapel masonry: dressed stone brick, cracked and mossy, a little soot high up. */
        BlockState ashlar(int u, int y, int v) {
            double n = hash(u, v, 231 + y), m = hash(u, v, 331 + y);
            if (m < 0.03 + 0.01 * y) return (n < 0.2 ? Ashford.MOSSY_SOOTY_STONE : Ashford.SOOTY_STONE).get().defaultBlockState();
            double moss = y <= 0 ? 0.35 : y <= 2 ? 0.18 : 0.06;
            if (n < moss) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            return (n < moss + 0.22 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
        }

        /**
         * The chapel, the town's landmark: a long nave of dressed stone with buttresses and tall windows, roofless, one side
         * wall fallen in a long stretch and the east end down to its footing; the west front stands whole with its arched
         * door and round window, its gable rising to the bell-wall whose bell lies on the floor inside. Rows of charred pews,
         * the altar, roof timbers fallen across the nave, ash down its middle and a tree in it.
         */
        void chapel() {
            int H = 8, mid = w / 2;
            Side side = hash(0, 0, 200) < 0.5 ? Side.LEFT : Side.RIGHT;
            int f0 = 5 + r.nextInt(4), f1 = f0 + 3 + r.nextInt(4);
            for (int u = 0; u < w; u++)
                for (int v = 0; v < d; v++) {
                    if (wall(u, v)) {
                        set(u, -1, v, Blocks.STONE_BRICKS);
                        int h;
                        double n = hash(u / 2, v / 3, 201) * 0.6 + hash(u, v, 202) * 0.4;
                        if (v == 0) h = H + 1;
                        else if (v == d - 1) h = 1 + (int) (n * 3);
                        else if (sideOf(u, v) == side && v >= f0 && v <= f1) h = n < 0.5 ? 0 : 1;
                        else h = v > d - 5 ? 1 + (int) (n * 3) : n < 0.3 ? H - 1 : n < 0.55 ? H - 3 : n < 0.8 ? 3 : 1 + (int) (n * 2);
                        height[u][v] = h;
                        for (int y = 0; y < h; y++) set(u, y, v, ashlar(u, y, v));
                        if (h > 0 && h < H && hash(u, v, 203) < 0.4) set(u, h, v, slab(Blocks.STONE_BRICK_SLAB, false));
                    } else {
                        double n = hash(u, v, 204);
                        set(u, -1, v, (n < 0.18 ? Blocks.GRASS_BLOCK : n < 0.45 ? Blocks.CRACKED_STONE_BRICKS : n < 0.6 ? Blocks.MOSSY_STONE_BRICKS
                                : n < 0.68 ? Blocks.COARSE_DIRT : Blocks.STONE_BRICKS).defaultBlockState());
                    }
                }
            // buttresses along both sides between the windows, their tops weathered back
            for (int v = 4; v < d - 2; v += 4)
                for (int s = 0; s < 2; s++) {
                    int u = s == 0 ? -1 : w, wu = s == 0 ? 0 : w - 1;
                    int bh = Math.min(hash(v, s, 209) < 0.5 ? 1 : 3, Math.max(1, height[wu][v] - 2)); // stubs
                    if (!get(u, -1, v).isSolid()) set(u, -1, v, Blocks.STONE_BRICKS);
                    for (int y = 0; y < bh; y++) set(u, y, v, ashlar(u, y, v));
                    if (bh >= 3) set(u, bh, v, stair(Blocks.STONE_BRICK_STAIRS, s == 0 ? Direction.EAST : Direction.WEST, false));
                }
            // tall windows between them, where the wall still stands high enough
            for (int v = 2; v < d - 3; v += 4)
                for (int u : new int[] {0, w - 1}) {
                    if (height[u][v] < 7) continue;
                    for (int y = 2; y <= 5; y++) set(u, y, v, Blocks.AIR);
                    int ou = u == 0 ? -1 : w;
                    if (open(ou, 1, v)) set(ou, 1, v, slab(Blocks.STONE_BRICK_SLAB, true));
                    soot(ou, 6, v, u == 0 ? Direction.EAST : Direction.WEST, 2);
                }
            // the west front: an arched door, a round window, the gable up to the bell-wall
            for (int u = mid - 1; u <= mid + 1; u++) {
                for (int y = 0; y < 4; y++) set(u, y, 0, Blocks.AIR);
                set(u, -1, 0, Blocks.STONE_BRICKS);
            }
            set(mid - 1, 3, 0, stair(Blocks.STONE_BRICK_STAIRS, Direction.WEST, true));
            set(mid + 1, 3, 0, stair(Blocks.STONE_BRICK_STAIRS, Direction.EAST, true));
            set(mid, 4, 0, Blocks.CHISELED_STONE_BRICKS);
            for (int[] o : new int[][] {{0, 6}, {-1, 7}, {0, 7}, {1, 7}, {0, 8}}) set(mid + o[0], o[1], 0, Blocks.AIR);
            soot(mid, 4, -1, Direction.SOUTH, 2);
            int base = H + 1;
            for (int u = 0; u < w; u++) {
                int e = Math.min(u, w - 1 - u), top = base - 1 + e;
                for (int y = base; y <= top; y++) set(u, y, 0, ashlar(u, y, 0));
                if (u == mid) continue;
                if (Math.abs(u - mid) == 1) set(u, top + 1, 0, ashlar(u, top + 1, 0));
                else set(u, top + 1, 0, stair(Blocks.STONE_BRICK_STAIRS, u < mid ? Direction.EAST : Direction.WEST, false));
                height[u][0] = top + 2;
            }
            int peak = base - 1 + mid; // the peak's top full block
            for (int y = peak + 1; y <= peak + 3; y++) {
                set(mid - 1, y, 0, ashlar(mid - 1, y, 0));
                set(mid + 1, y, 0, ashlar(mid + 1, y, 0));
            }
            set(mid, peak + 3, 0, Blocks.CHISELED_STONE_BRICKS);
            set(mid - 1, peak + 4, 0, stair(Blocks.STONE_BRICK_STAIRS, Direction.EAST, false));
            set(mid + 1, peak + 4, 0, stair(Blocks.STONE_BRICK_STAIRS, Direction.WEST, false));
            set(mid, peak + 4, 0, Blocks.STONE_BRICK_WALL);
            height[mid][0] = height[mid - 1][0] = height[mid + 1][0] = peak + 5;
            // the front broken: one shoulder of the gable fallen in a ragged notch, holes knocked through lower down
            int lost = hash(0, 1, 210) < 0.5 ? -1 : 1;
            for (int u = 0; u < w; u++) {
                int off = (u - mid) * lost;
                if (off < 2) continue;
                int cut = H - 4 + (int) (hash(u, 0, 211) * 3) - Math.min(off - 2, 3);
                for (int y = Math.max(cut, 1); y < H + 1 + mid + 2; y++) set(u, y, 0, Blocks.AIR);
                height[u][0] = Math.max(cut, 1);
                if (hash(u, 0, 212) < 0.4) set(u, Math.max(cut, 1), 0, slab(Blocks.STONE_BRICK_SLAB, false));
            }
            for (int[] hole : new int[][] {{mid - 3 * lost, 5}, {mid - 4 * lost, 2}, {mid + 3 * lost, 3}})
                if (hole[0] > 0 && hole[0] < w - 1 && hash(hole[0], hole[1], 213) < 0.75) {
                    set(hole[0], hole[1], 0, Blocks.AIR);
                    if (hash(hole[0], hole[1], 214) < 0.5) set(hole[0], hole[1] + 1, 0, Blocks.AIR);
                }
            // the bell fell when the roof burnt: it lies inside the door
            set(mid + 2, 0, 3, Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR).setValue(BellBlock.FACING, Direction.EAST));
            taken[mid + 2][3] = true;
            // the fallen stretch of the side wall: rubble out and in
            int su = side == Side.LEFT ? 0 : w - 1, out = side == Side.LEFT ? -1 : 1;
            for (int v = f0 - 1; v <= f1 + 1; v++)
                for (int k = -3; k <= 4; k++) {
                    if (k == 0) continue;
                    int u = su + out * k;
                    double chance = (k > 0 ? 0.8 - k * 0.17 : 0.55 + k * 0.15) - (v < f0 || v > f1 ? 0.3 : 0);
                    double n = hash(u, v, 205);
                    if (n > chance || !open(u, 0, v) || !get(u, -1, v).isSolid()) continue;
                    if (u > 0 && u < w - 1) taken[u][v] = true;
                    set(u, 0, v, n < chance * 0.5 ? ashlar(u, 0, v) : slab(hash(u, v, 206) < 0.5 ? Blocks.STONE_BRICK_SLAB : Blocks.MOSSY_STONE_BRICK_SLAB, false));
                    if (n < chance * 0.25 && open(u, 1, v)) set(u, 1, v, slab(Blocks.STONE_BRICK_SLAB, false));
                }
            // the altar at the east end, two cold candles on it
            int av = d - 3;
            for (int u = mid - 1; u <= mid + 1; u++) {
                set(u, 0, av, u == mid ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICKS);
                taken[u][av] = true;
            }
            set(mid - 1, 1, av, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2));
            set(mid + 1, 1, av, Blocks.CANDLE.defaultBlockState());
            // pews in two rows, most burnt away
            for (int v = 5; v < d - 5; v += 2)
                for (int u = 2; u < w - 2; u++) {
                    if (Math.abs(u - mid) <= 1 || taken[u][v] || !open(u, 0, v)) continue;
                    double n = hash(u, v, 207);
                    if (n < 0.42) set(u, 0, v, stair(Ashford.CHARRED_STAIRS.get(), Direction.NORTH, false));
                    else if (n < 0.55) set(u, 0, v, slab(Ashford.CHARRED_SLAB.get(), false));
                    else continue;
                    taken[u][v] = true;
                }
            // the roof timbers that fell across the nave
            for (int k = 0; k < 4 + r.nextInt(3); k++) {
                int v = 3 + r.nextInt(d - 7), u0 = 1 + r.nextInt(Math.max(1, w - 6)), len = 3 + r.nextInt(3);
                for (int u = u0; u < Math.min(w - 1, u0 + len); u++) {
                    if (taken[u][v] || !open(u, 0, v)) continue;
                    set(u, 0, v, beam(Direction.Axis.X));
                    taken[u][v] = true;
                }
            }
            // ash down the middle where the roof came down, soot high on the walls inside
            for (int u = 1; u < w - 1; u++)
                for (int v = 1; v < d - 1; v++) {
                    if (taken[u][v] || !air(u, 0, v) || get(u, -1, v).is(Blocks.GRASS_BLOCK)) continue;
                    double c = 1 - Math.abs(u - mid) / (double) mid, n = hash(u, v, 208);
                    if (n < c * 0.6) set(u, 0, v, ash(1 + (n < c * 0.2 ? 1 : 0)));
                }
            for (int u = 1; u < w - 1; u++)
                for (int v = 1; v < d - 1; v++)
                    for (Direction to : Direction.Plane.HORIZONTAL) {
                        int nu = u + to.getStepX(), nv = v + to.getStepZ();
                        if (!wall(nu, nv)) continue;
                        for (int y = 3; y < height[nu][nv] && y < 9; y++)
                            if (hash(u * 4 + to.get2DDataValue(), v, 209 + y) < 0.05 * y) face(u, y, v, Mechanical.SOOT.get(), to);
                    }
            // a young tree in the nave, by the fallen wall where the light gets in
            int tv = f0 + 1, tu = side == Side.LEFT ? 2 : w - 3;
            if (open(tu, 0, tv) && !taken[tu][tv]) {
                treeU = tu;
                treeV = tv;
                set(tu, -1, tv, Blocks.GRASS_BLOCK);
            }
            // nothing left hanging where the wall broke away under it (a hole under a gable stub): it fell
            for (int u = -1; u <= w; u++)
                for (int v = -1; v <= d; v++)
                    for (int y = 1; y < H + mid + 8; y++) {
                        if (!get(u, y, v).isSolid() || get(u, y - 1, v).isSolid()) continue;
                        boolean leans = false;
                        for (Direction to : Direction.Plane.HORIZONTAL) leans |= get(u + to.getStepX(), y, v + to.getStepZ()).isSolid();
                        if (!leans) set(u, y, v, Blocks.AIR);
                    }
        }
    }

    private AshfordHouse() {}
}
