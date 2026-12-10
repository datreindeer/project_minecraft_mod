package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.SootBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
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
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * One burnt house of Ashford (docs/warded-wood-ruins-plan.md §3), the prototype the whole city will vary: a stone ground
 * floor blackened by the fire with a ragged crown, the charred posts and joists of the timber storey that burnt away, no
 * roof, a chimney still standing over a cold hearth, ash in the floor, one side wall fallen outwards into a fan of rubble,
 * and the wood taking it back: grass through the floorboards, a young tree in the room, fireweed, vines and moss. One
 * {@link AshfordChest} stands in the back corner.
 * <p>
 * Everything is drawn in local coordinates: u across the front (0..width-1), v from the front wall (0) to the back
 * (depth-1), y 0 where one stands on the floor. {@link #build} turns the drawing to face any way and varies it by seed.
 */
public final class AshfordHouse {
    public static final int MIN_WIDTH = 7, MAX_WIDTH = 11, MIN_DEPTH = 6, MAX_DEPTH = 9;
    /** The stone ground floor's height: y 0..WALL-1. */
    private static final int WALL = 4;

    /** What was built: the floor's middle, the size, the front's direction and the chest. */
    public record Built(BlockPos origin, int width, int depth, Direction front, BlockPos chest) {}

    /**
     * Builds a house of seed-chosen size and facing on the ground at column x, z (its middle): for the command and the
     * city's quick use. The floor goes at the footprint's median ground height.
     */
    public static Built place(ServerLevel level, int x, int z, long seed) {
        RandomSource r = RandomSource.create(seed);
        int width = MIN_WIDTH + r.nextInt(MAX_WIDTH - MIN_WIDTH + 1), depth = MIN_DEPTH + r.nextInt(MAX_DEPTH - MIN_DEPTH + 1);
        Direction front = Direction.from2DDataValue(r.nextInt(4));
        List<Integer> heights = new ArrayList<>();
        for (int dx = -width / 2; dx <= width / 2; dx++)
            for (int dz = -depth / 2; dz <= depth / 2; dz++) heights.add(Waystones.ground(level, x + dx, z + dz).getY());
        Collections.sort(heights);
        return build(level, new BlockPos(x, heights.get(heights.size() / 2), z), width, depth, front, seed);
    }

    /**
     * The city's call: a house {@code width} x {@code depth} (clamped to the sizes above) with its middle at
     * {@code origin} (y = the floor one stands on), its door wall towards {@code front}, varied by {@code seed}.
     */
    public static Built build(ServerLevel level, BlockPos origin, int width, int depth, Direction front, long seed) {
        width = Math.clamp(width, MIN_WIDTH, MAX_WIDTH);
        depth = Math.clamp(depth, MIN_DEPTH, MAX_DEPTH);
        Site s = new Site(level, origin, width, depth, front, RandomSource.create(seed ^ 0x415348464F5244L), seed);
        s.ground();
        s.walls();
        s.chimney();
        s.storey();
        s.collapse();
        s.floor();
        BlockPos chest = s.chest();
        s.nature();
        return new Built(origin, width, depth, front, chest);
    }

    private static final class Site {
        final ServerLevel level;
        final BlockPos origin;
        final int w, d;
        final Rotation turn;
        final RandomSource r;
        final long seed;
        /** Stone height of every wall column (0 = gone), by u, v. */
        final int[][] height;
        /** Floor cells taken by something (hearth, chest, tree, beams) that ash and plants keep off. */
        final boolean[][] taken;
        /** The fallen stretch of the right-hand wall (u = w-1): v from..to. */
        int fallFrom, fallTo;
        int hearthV;
        int treeU = -1, treeV = -1;

        Site(ServerLevel level, BlockPos origin, int w, int d, Direction front, RandomSource r, long seed) {
            this.level = level;
            this.origin = origin;
            this.w = w;
            this.d = d;
            this.r = r;
            this.seed = seed;
            turn = switch (front) {
                case EAST -> Rotation.CLOCKWISE_90;
                case SOUTH -> Rotation.CLOCKWISE_180;
                case WEST -> Rotation.COUNTERCLOCKWISE_90;
                default -> Rotation.NONE;
            };
            height = new int[w][d];
            taken = new boolean[w][d];
            hearthV = (d - 1) / 2;
            int len = 2 + r.nextInt(Math.min(3, d - 3));
            fallFrom = 1 + r.nextInt(Math.max(1, d - 2 - len));
            fallTo = Math.min(d - 2, fallFrom + len - 1);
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

        boolean fallen(int u, int v) {
            return u == w - 1 && v >= fallFrom && v <= fallTo;
        }

        BlockState beam(Direction.Axis axis) {
            return Ashford.CHARRED_BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
        }

        /** Masonry for one block of wall: mossy low down and on the shaded back, sooty above. */
        BlockState stone(int u, int y, int v) {
            double n = hash(u, v, 31 + y);
            double moss = y == 0 ? 0.45 : y == 1 ? 0.2 : 0.06;
            if (v == d - 1) moss += 0.15;
            if (n < moss) return Ashford.MOSSY_SOOTY_STONE.get().defaultBlockState();
            return Ashford.SOOTY_STONE.get().defaultBlockState();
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

        // ---------------------------------------------------------------- the parts

        /** Trees and plants gone round the house, the ground levelled to the floor (sloping off beyond), grass outside. */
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

        /** The stone ground floor: a ragged crown, the door, windows with charred lintels, soot licking up over them. */
        void walls() {
            int door = w / 2;
            List<int[]> windows = new ArrayList<>();
            if (w >= 9) {
                windows.add(new int[] {door - 2 - r.nextInt(2), 0});
                windows.add(new int[] {door + 2 + r.nextInt(2), 0});
            } else windows.add(new int[] {door + (r.nextBoolean() ? 2 : -2), 0});
            windows.add(new int[] {w / 2 + (r.nextBoolean() ? 1 : -1), d - 1});
            for (int u = 0; u < w; u++)
                for (int v = 0; v < d; v++) {
                    if (!wall(u, v)) continue;
                    // the crown: full, or broken down a block or two, in runs along the wall
                    double n = hash(u / 2, v / 2, 7) * 0.6 + hash(u, v, 8) * 0.4;
                    int h = n < 0.5 ? WALL : n < 0.8 ? WALL - 1 : WALL - 2;
                    boolean corner = (u == 0 || u == w - 1) && (v == 0 || v == d - 1);
                    if (corner) h = WALL;
                    height[u][v] = h;
                    for (int y = 0; y < h; y++) set(u, y, v, stone(u, y, v));
                    if (h < WALL && hash(u, v, 9) < 0.55) {
                        // a half block on the broken top, or a step down along the wall
                        if (hash(u, v, 10) < 0.6) set(u, h, v, Ashford.SOOTY_STONE_SLAB.get().defaultBlockState());
                        else set(u, h, v, Ashford.SOOTY_STONE_STAIRS.get().defaultBlockState()
                                .setValue(StairBlock.FACING, v == 0 || v == d - 1 ? (hash(u, v, 11) < 0.5 ? Direction.EAST : Direction.WEST)
                                        : (hash(u, v, 11) < 0.5 ? Direction.NORTH : Direction.SOUTH)));
                    }
                }
            // the doorway, two high, a charred lintel over it, the threshold worn
            for (int y = 0; y < 2; y++) set(door, y, 0, Blocks.AIR);
            height[door][0] = Math.max(height[door][0], WALL - 1);
            set(door, 2, 0, beam(Direction.Axis.X));
            for (int y = 3; y < height[door][0]; y++) set(door, y, 0, stone(door, y, 0));
            set(door, -1, 0, Blocks.COARSE_DIRT);
            soot(door, 2, -1, Direction.SOUTH, 3);
            for (int[] win : windows) {
                int u = win[0], v = win[1];
                if (u <= 0 || u >= w - 1) continue;
                height[u][v] = Math.max(height[u][v], WALL);
                for (int y = 0; y < WALL; y++) set(u, y, v, y == 1 || y == 2 ? Blocks.AIR.defaultBlockState() : stone(u, y, v));
                set(u, 3, v, beam(Direction.Axis.X));
                int out = v == 0 ? -1 : d;
                soot(u, 3, out, v == 0 ? Direction.SOUTH : Direction.NORTH, 2);
            }
            // soot on the walls inside, high up where the room burnt hottest
            for (int u = 1; u < w - 1; u++)
                for (int v = 1; v < d - 1; v++)
                    for (Direction to : Direction.Plane.HORIZONTAL) {
                        int nu = u + to.getStepX(), nv = v + to.getStepZ();
                        if (!wall(nu, nv) || fallen(nu, nv)) continue;
                        for (int y = 1; y < height[nu][nv]; y++)
                            if (hash(u * 4 + to.get2DDataValue(), v, 40 + y) < 0.12 * y) face(u, y, v, Mechanical.SOOT.get(), to);
                    }
        }

        /** Soot from flames that came out of an opening: a few blocks of it up the wall from the air at u, y, v. */
        void soot(int u, int y, int v, Direction to, int up) {
            for (int i = 0; i < up; i++) {
                if (!get(u + to.getStepX(), y + i, v + to.getStepZ()).isSolid()) break;
                face(u, y + i, v, Mechanical.SOOT.get(), to);
                if (i > 0 && hash(u, v, 50 + i) < 0.5 && get(u + 1 + to.getStepX(), y + i, v + to.getStepZ()).isSolid())
                    face(u + 1, y + i, v, Mechanical.SOOT.get(), to);
            }
        }

        /** The chimney on the left gable (u = 0) stands whole above the ruin, its breast and a cold hearth inside. */
        void chimney() {
            int v0 = hearthV;
            for (int v = v0 - 1; v <= v0 + 1; v++) {
                height[0][v] = WALL + 2;
                for (int y = 0; y < WALL + 2; y++) set(0, y, v, stone(0, y, v));
                for (int y = 0; y < WALL; y++) set(1, y, v, stone(1, y, v));
                taken[1][v] = true;
            }
            int top = WALL + 5 + r.nextInt(2);
            for (int y = WALL + 2; y < top; y++) set(0, y, v0, stone(0, y, v0));
            // the shoulders step in to the stack
            for (int v : new int[] {v0 - 1, v0 + 1})
                set(0, WALL + 2, v, Ashford.SOOTY_STONE_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, v < v0 ? Direction.SOUTH : Direction.NORTH));
            set(0, top, v0, Ashford.SOOTY_STONE_SLAB.get().defaultBlockState());
            // the fireplace: an opening in the breast, a cold campfire in ash, the lintel blackest of all
            set(1, 0, v0, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false).setValue(CampfireBlock.FACING, Direction.EAST));
            set(1, 1, v0, Blocks.AIR);
            set(1, 2, v0, beam(Direction.Axis.Z));
            set(1, -1, v0, Ashford.SOOTY_STONE.get());
            soot(2, 2, v0, Direction.WEST, 2);
            for (int v = v0 - 1; v <= v0 + 1; v += 2) set(2, 0, v, ash(2 + r.nextInt(2)));
        }

        /**
         * What is left of the timber storey: charred posts standing up from the wall heads at the corners and along the
         * long walls, a sill here and there, joists across the room at the wall top, a scrap of floor in one corner.
         */
        void storey() {
            for (int u = 0; u < w; u++)
                for (int v = 0; v < d; v++) {
                    if (!wall(u, v) || height[u][v] != WALL || fallen(u, v)) continue;
                    boolean corner = (u == 0 || u == w - 1) && (v == 0 || v == d - 1);
                    boolean bay = (v == 0 || v == d - 1) && u % 3 == 0;
                    if (corner || bay) {
                        // one corner post still stands tall (the front corner on the chimney side); the rest broke off low or burnt away
                        double n = hash(u, v, 60);
                        int post = u == 0 && v == 0 ? 4 + r.nextInt(2) : corner ? (n < 0.35 ? 0 : 1 + (int) (n * 2.9)) : (n < 0.7 ? 0 : 1 + (int) (n * 1.9));
                        for (int y = WALL; y < WALL + post; y++) set(u, y, v, beam(Direction.Axis.Y));
                    } else if (hash(u, v, 61) < 0.35 && air(u, WALL, v)) {
                        set(u, WALL, v, beam(v == 0 || v == d - 1 ? Direction.Axis.X : Direction.Axis.Z));
                    }
                }
            // joists front to back, every other column, each burnt through somewhere
            for (int u = 2; u < w - 2; u += 2) {
                if (hash(u, 0, 62) < 0.25) continue;
                int gapAt = 1 + (int) (hash(u, 1, 63) * (d - 2)), gap = 1 + (int) (hash(u, 2, 64) * 3);
                for (int v = 1; v < d - 1; v++)
                    if (v < gapAt || v >= gapAt + gap) set(u, WALL - 1, v, beam(Direction.Axis.Z));
            }
            // a scrap of the upper floor in the back corner over the hearth side, ash on it
            for (int u = 1; u <= 2; u++)
                for (int v = d - 3; v <= d - 2; v++) {
                    if (u == 2 && v == d - 3) continue;
                    set(u, WALL - 1, v, Ashford.CHARRED_PLANKS.get());
                    if (hash(u, v, 65) < 0.6) set(u, WALL, v, ash(1));
                }
            set(3, WALL - 1, d - 2, Ashford.CHARRED_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        }

        /** The right-hand wall's fallen stretch: down to a course or nothing, its stones spilled out in a fan, moss on them. */
        void collapse() {
            for (int v = fallFrom; v <= fallTo; v++) {
                int h = hash(w - 1, v, 70) < 0.5 ? 0 : 1;
                height[w - 1][v] = h;
                for (int y = h; y < WALL + 1; y++) set(w - 1, y, v, Blocks.AIR);
                if (h == 1 && hash(w - 1, v, 71) < 0.5) set(w - 1, 1, v, Ashford.SOOTY_STONE_SLAB.get().defaultBlockState());
            }
            // the stones fell outwards: thick by the wall, thinning out three or four blocks on
            for (int du = 1; du <= 4; du++)
                for (int v = fallFrom - 1; v <= fallTo + 1; v++) {
                    double chance = 0.85 - du * 0.2 - (v < fallFrom || v > fallTo ? 0.25 : 0);
                    double n = hash(w - 1 + du, v, 72);
                    if (n > chance) {
                        if (n < chance + 0.25) rock(w - 1 + du, v);
                        continue;
                    }
                    int u = w - 1 + du;
                    if (du == 1 && n < chance * 0.4) {
                        set(u, 0, v, stone(u, 0, v));
                        set(u, 1, v, Ashford.SOOTY_STONE_SLAB.get().defaultBlockState());
                    } else if (n < chance * 0.7) set(u, 0, v, hash(u, v, 73) < 0.4 ? Ashford.MOSSY_SOOTY_STONE.get().defaultBlockState() : stone(u, 0, v));
                    else set(u, 0, v, Ashford.SOOTY_STONE_SLAB.get().defaultBlockState());
                    if (air(u, 1, v) && hash(u, v, 74) < 0.3) set(u, 1, v, Blocks.MOSS_CARPET);
                }
            // and some fell in: a heap against the gap inside
            for (int v = fallFrom; v <= fallTo; v++) {
                if (hash(w - 2, v, 75) < 0.6) set(w - 2, 0, v, hash(w - 2, v, 76) < 0.5 ? Ashford.SOOTY_STONE_SLAB.get().defaultBlockState() : stone(w - 2, 0, v));
                taken[w - 2][v] = true;
            }
        }

        void rock(int u, int v) {
            if (!air(u, 0, v)) return;
            Block loose = hash(u, v, 77) < 0.7 ? Mechanical.LOOSE_STONE.get() : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "loose_andesite"));
            set(u, 0, v, loose.defaultBlockState().setValue(com.mechanical.RockBlock.SIZE, 1 + (int) (hash(u, v, 78) * 3)));
        }

        /**
         * The floor: burnt boards where they held, black earth where they burnt through, grass where the light gets in by
         * the fallen wall; ash over all of it, heaped against the walls; a fallen beam or two lying across.
         */
        void floor() {
            // where the tree grows: a cell well inside, away from the hearth
            for (int tries = 0; tries < 20 && treeU < 0; tries++) {
                int u = 2 + r.nextInt(Math.max(1, w - 4)), v = 2 + r.nextInt(Math.max(1, d - 4));
                if (u % 2 == 1 && !taken[u][v] && Math.abs(v - hearthV) + Math.abs(u - 1) > 2) { // odd u: clear of the joists
                    treeU = u;
                    treeV = v;
                }
            }
            for (int u = 1; u < w - 1; u++)
                for (int v = 1; v < d - 1; v++) {
                    double n = hash(u / 2, v / 2, 80) * 0.5 + hash(u, v, 81) * 0.5;
                    double light = Math.max(0, 1 - Math.abs(u - (w - 1)) / 3.0) * (v >= fallFrom - 1 && v <= fallTo + 1 ? 1 : 0.3);
                    double nearTree = treeU < 0 ? 0 : Math.max(0, 1 - (Math.abs(u - treeU) + Math.abs(v - treeV)) / 2.5);
                    BlockState under;
                    if (n + light * 0.5 + nearTree * 0.6 > 0.82) under = Blocks.GRASS_BLOCK.defaultBlockState();
                    else if (n < 0.45) under = Ashford.CHARRED_PLANKS.get().defaultBlockState();
                    else under = (hash(u, v, 82) < 0.5 ? ScorchedBarrens.BURNT_SOIL.get() : Blocks.COARSE_DIRT).defaultBlockState();
                    if (taken[u][v] && u == 1) continue; // the hearth's own floor
                    set(u, -1, v, under);
                }
            // fallen beams across the floor
            for (int i = 0; i < 1 + r.nextInt(2); i++) {
                boolean alongU = r.nextBoolean();
                int len = 2 + r.nextInt(2);
                int u0 = 1 + r.nextInt(Math.max(1, w - 2 - (alongU ? len : 0))), v0 = 1 + r.nextInt(Math.max(1, d - 2 - (alongU ? 0 : len)));
                for (int k = 0; k < len; k++) {
                    int u = u0 + (alongU ? k : 0), v = v0 + (alongU ? 0 : k);
                    if (!inside(u, v) || taken[u][v] || u == treeU && v == treeV) break;
                    set(u, 0, v, beam(alongU ? Direction.Axis.X : Direction.Axis.Z));
                    taken[u][v] = true;
                }
            }
            // ash: a thin skin over the boards and black earth, drifted up against the walls
            for (int u = 1; u < w - 1; u++)
                for (int v = 1; v < d - 1; v++) {
                    if (taken[u][v] || !air(u, 0, v) || get(u, -1, v).is(Blocks.GRASS_BLOCK)) continue;
                    int walls = 0;
                    for (Direction to : Direction.Plane.HORIZONTAL)
                        if (wall(u + to.getStepX(), v + to.getStepZ()) && height[u + to.getStepX()][v + to.getStepZ()] > 1) walls++;
                    double n = hash(u, v, 85);
                    if (n < 0.25 && walls == 0) continue;
                    set(u, 0, v, ash(1 + walls + (n > 0.8 ? 1 : 0)));
                }
        }

        /** The Ashford Chest in the back corner away from the chimney, facing the room, ash banked round its foot. */
        BlockPos chest() {
            int u = w - 2, v = d - 2;
            if (fallen(w - 1, v)) u = w - 3;
            set(u, -1, v, Ashford.CHARRED_PLANKS.get());
            set(u, 0, v, Ashford.ASHFORD_CHEST.get().defaultBlockState().setValue(AshfordChest.FACING, Direction.WEST));
            taken[u][v] = true;
            return at(u, 0, v);
        }

        /** The wood coming back: a young tree in the room, grass and fireweed, vines down the walls, moss on their heads. */
        void nature() {
            boolean birch = hash(0, 0, 90) < 0.5;
            if (treeU > 0) tree(treeU, treeV, birch);
            for (int u = 1; u < w - 1; u++)
                for (int v = 1; v < d - 1; v++) {
                    if (taken[u][v] || !air(u, 0, v) || !get(u, -1, v).is(Blocks.GRASS_BLOCK) || u == w / 2 && v == 1) continue; // the way in stays open
                    double n = hash(u, v, 91);
                    if (n < 0.12 && air(u, 1, v)) tall(u, v, ScorchedBarrens.FIREWEED.get());
                    else if (n < 0.2) set(u, 0, v, Blocks.FERN);
                    else if (n < 0.62) set(u, 0, v, Blocks.SHORT_GRASS);
                    else if (n < 0.7) set(u, 0, v, Blocks.BUSH);
                    else if (n < 0.74) set(u, 0, v, (birch ? Blocks.BIRCH_SAPLING : Blocks.OAK_SAPLING));
                }
            // outside: grass and ferns hugging the foot of the walls, fireweed in the burnt patches, a fire scar or two
            for (int u = -3; u < w + 3; u++)
                for (int v = -3; v < d + 3; v++) {
                    if (u >= 0 && u < w && v >= 0 && v < d) continue;
                    if (!air(u, 0, v) || !get(u, -1, v).is(Blocks.GRASS_BLOCK)) continue;
                    int dist = Math.max(Math.max(-u, u - (w - 1)), Math.max(-v, v - (d - 1)));
                    double n = hash(u, v, 92);
                    if (dist == 1 && n < 0.18) {
                        set(u, -1, v, (n < 0.09 ? ScorchedBarrens.BURNT_SOIL.get() : Blocks.COARSE_DIRT).defaultBlockState());
                        if (n < 0.05) set(u, 0, v, ash(1));
                        continue;
                    }
                    double plant = dist == 1 ? 0.75 : dist == 2 ? 0.5 : 0.3;
                    if (n > plant) continue;
                    double k = n / plant;
                    if (k < 0.12 && air(u, 1, v)) tall(u, v, k < 0.06 ? ScorchedBarrens.FIREWEED.get() : Blocks.TALL_GRASS);
                    else if (k < 0.3) set(u, 0, v, Blocks.FERN);
                    else if (k < 0.38 && dist >= 2) set(u, 0, v, Blocks.BUSH);
                    else set(u, 0, v, Blocks.SHORT_GRASS);
                }
            // vines down the outside of the walls (thickest on the back), moss and lichen on the wall heads
            for (int u = 0; u < w; u++)
                for (int v = 0; v < d; v++) {
                    if (!wall(u, v)) continue;
                    int h = height[u][v];
                    for (Direction out : Direction.Plane.HORIZONTAL) {
                        int ou = u + out.getStepX(), ov = v + out.getStepZ();
                        if (ou >= 0 && ou < w && ov >= 0 && ov < d) continue; // only faces looking out of the house
                        double chance = out == Direction.SOUTH ? 0.55 : 0.25;
                        if (h < 2 || hash(u * 4 + out.get2DDataValue(), v, 93) > chance) continue;
                        int hang = 1 + (int) (hash(u, v, 94 + out.get2DDataValue()) * (h - 1));
                        for (int y = h - 1; y >= h - hang && y >= 0; y--) face(ou, y, ov, Blocks.VINE, out.getOpposite());
                    }
                    int top = h;
                    while (top < WALL + 8 && !air(u, top, v)) top++;
                    double n = hash(u, v, 95);
                    if (top > 0 && n < 0.3 && !get(u, top - 1, v).is(Ashford.CHARRED_BEAM.get()) && get(u, top - 1, v).isFaceSturdy(level, at(u, top - 1, v), Direction.UP))
                        set(u, top, v, Blocks.MOSS_CARPET);
                    else if (n > 0.92 && h > 1)
                        for (Direction out : Direction.Plane.HORIZONTAL) {
                            int ou = u + out.getStepX(), ov = v + out.getStepZ();
                            if (ou < 0 || ou >= w || ov < 0 || ov >= d) {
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
            int h = 6 + r.nextInt(2);
            set(u, -1, v, Blocks.DIRT);
            for (int y = 0; y < h; y++) set(u, y, v, log);
            // a light crown over the wall heads: a ring of two round the top of the trunk, a cross on top, ragged corners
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
    }

    private AshfordHouse() {}
}
