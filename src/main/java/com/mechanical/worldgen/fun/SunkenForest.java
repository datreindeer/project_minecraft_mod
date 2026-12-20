package com.mechanical.worldgen.fun;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.worldgen.region.RegionCheck;
import com.mechanical.worldgen.region.RegionEngine;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Sunken Forest (docs/fun-biomes-plan.md): the region engine leaves its land dry (low, but above the sea), so this
 * feature floods it, once per chunk and column by column: the ground is dug to a pale sand bed 1-4 blocks under the sea's
 * own surface, then drowned trees, water plants and now and then a small ruin with a chest go in. Towards the biome's
 * border (and near the engine's rivers) the bed climbs back to the natural ground, which holds the water in.
 */
public final class SunkenForest implements Feature {
    static final MapCodec<SunkenForest> CODEC = MapCodec.unit(SunkenForest::new);
    static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, id("sunken_forest"));
    private static final DeferredRegister<MapCodec<? extends Feature>> TYPES = DeferredRegister.create(Registries.FEATURE_TYPE, Mechanical.MODID);

    static {
        TYPES.register("sunken_forest", () -> CODEC);
    }

    public static void init(IEventBus bus) {
        TYPES.register(bus);
    }

    /** Is this column part of the drowned land? */
    interface Inside {
        boolean at(int x, int z);
    }

    /** How far from the border the bed climbs back to the land; the samples of the border are {@code STEP} apart. */
    private static final int REACH = 14, STEP = 2, SAMPLES = (16 + 2 * REACH) / STEP;
    private static final BlockState WATER = Blocks.WATER.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState(),
            SAND = Blocks.SAND.defaultBlockState(), SANDSTONE = Blocks.SANDSTONE.defaultBlockState();

    @Override
    public MapCodec<SunkenForest> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        RegionEngine engine = RegionEngine.of(RegionCheck.engineSeed(level.getSeed()));
        int water = level.getSeaLevel() - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        return build(level, generator, random, origin.getX() & ~15, origin.getZ() & ~15, water,
                // not getBiome: its fuzzed lookup reads the next chunk over, which is past what may be read here (it crashed)
                (x, z) -> level.getUncachedNoiseBiome(x >> 2, (water + 1) >> 2, z >> 2).is(BIOME) && !engine.riverNear(x, z, 6));
    }

    /** Floods and dresses the chunk at x0, z0; {@code water} is the y of the top water block. */
    static boolean build(WorldGenLevel level, ChunkGenerator generator, RandomSource random, int x0, int z0, int water, Inside inside) {
        List<int[]> shore = new ArrayList<>();
        for (int i = 0; i <= SAMPLES; i++)
            for (int j = 0; j <= SAMPLES; j++) {
                int x = i * STEP - REACH, z = j * STEP - REACH;
                if (!inside.at(x0 + x, z0 + z)) shore.add(new int[] {x, z});
            }
        SimplexNoise noise = new SimplexNoise(RandomSource.create(level.getSeed() ^ 0x5D0FE57L));
        int[][] bed = new int[16][16];
        double[][] in = new double[16][16]; // 0 at the border, 1 well inside
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        var map = level.getChunk(x0 >> 4, z0 >> 4) instanceof LevelChunk ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG;
        for (int dx = 0; dx < 16; dx++)
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx, z = z0 + dz;
                double dist = REACH;
                for (int[] s : shore) dist = Math.min(dist, Math.hypot(s[0] - dx, s[1] - dz));
                // the real ground, under any trees and roots that reach in from a neighbour
                int ground = level.getHeight(map, x, z) - 1;
                while (ground > level.getMinY() && !natural(level.getBlockState(p.set(x, ground, z)))) ground--;
                // high ground stays: a hill stands out of the water instead of being cut into a pit
                double s = Math.clamp((dist - 2) / (REACH - 2), 0, 1) * Math.clamp(1 - (ground - water - 10) / 8.0, 0, 1);
                in[dx][dz] = s;
                double islet = noise.get(x / 13.0 + 400, z / 13.0);
                int wanted = islet > 0.66 ? water + (islet > 0.8 ? 1 : 0)
                        : water - (int) Math.round(Math.clamp(2.6 + 2 * noise.get(x / 26.0, z / 26.0), 1, 4));
                int floor = (int) Math.round(ground + (wanted - ground) * s);
                bed[dx][dz] = floor;
                if (s == 0 || floor == ground && floor >= water) continue;
                any = true;
                for (int y = floor + 1; y <= Math.max(ground + 4, water); y++) {
                    BlockState old = level.getBlockState(p.set(x, y, z));
                    if (clearable(old)) set(level, p, y <= water ? WATER : AIR);
                }
                int roll = random.nextInt(24);
                set(level, p.set(x, floor, z), floor >= water ? Blocks.GRASS_BLOCK.defaultBlockState()
                        : roll == 0 ? Blocks.CLAY.defaultBlockState() : roll == 1 ? Blocks.GRAVEL.defaultBlockState() : SAND);
                for (int y = floor - 1; y >= floor - 3; y--)
                    if (!level.getBlockState(p.set(x, y, z)).isSolid()) set(level, p, SANDSTONE);
            }
        if (!any) return false;

        BlockPos ruin = random.nextInt(5) == 0 && wellInside(in) ? new BlockPos(x0 + 8, water - 5, z0 + 8) : null;
        if (ruin != null) ruin(level, random, ruin, water, random.nextInt(3));
        trees(level, generator, random, x0, z0, water, bed, ruin);
        plants(level, random, noise, x0, z0, water, bed);
        return true;
    }

    private static boolean wellInside(double[][] in) {
        for (int dx = 3; dx <= 13; dx++)
            for (int dz = 3; dz <= 13; dz++)
                if (in[dx][dz] < 0.95) return false;
        return true;
    }

    private static void trees(WorldGenLevel level, ChunkGenerator generator, RandomSource random, int x0, int z0, int water, int[][] bed,
            BlockPos ruin) {
        var features = level.registryAccess().lookupOrThrow(Registries.FEATURE);
        for (int i = 0; i < 5; i++) {
            int dx = 3 + random.nextInt(10), dz = 3 + random.nextInt(10);
            BlockPos at = new BlockPos(x0 + dx, bed[dx][dz] + 1, z0 + dz);
            if (bed[dx][dz] > water + 1 || bed[dx][dz] < water - 4) continue;
            if (ruin != null && Math.abs(at.getX() - ruin.getX()) < 7 && Math.abs(at.getZ() - ruin.getZ()) < 7) continue;
            if (i == 0) {
                cypress(level, random, at, water);
            } else {
                var tree = features.getValue(Identifier.withDefaultNamespace(random.nextInt(4) == 0 ? "tall_mangrove" : "mangrove"));
                if (tree != null) tree.place(level, generator, random, at);
            }
        }
    }

    /** A drowned giant: a straight trunk on a flaring foot of roots, a flat crown in layers, vines hanging to the water. */
    static void cypress(WorldGenLevel level, RandomSource random, BlockPos base, int water) {
        int top = water + 7 + random.nextInt(4);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int knee = water + random.nextInt(2);
            for (int y = base.getY(); y <= knee + 1; y++) root(level, base.relative(d).atY(y), water);
            // the outer legs stand a step further out, lower, and down into the bed
            BlockPos leg = base.relative(d, 2).relative(d.getClockWise(), random.nextInt(2));
            for (int y = base.getY() - 1; y <= knee - 1; y++) root(level, leg.atY(y), water);
        }
        for (int y = base.getY(); y <= top; y++) set(level, base.atY(y), Blocks.MANGROVE_LOG.defaultBlockState());
        BlockState leaf = Blocks.MANGROVE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        int[] radius = {4, 3, 1};
        for (int layer = 0; layer < radius.length; layer++) {
            int r = radius[layer];
            for (int x = -r; x <= r; x++)
                for (int z = -r; z <= r; z++) {
                    BlockPos q = base.atY(top - 1 + layer).offset(x, 0, z);
                    if (x * x + z * z <= r * r + random.nextInt(2) && level.getBlockState(q).isAir()) set(level, q, leaf);
                }
        }
        for (Direction d : Direction.Plane.HORIZONTAL)
            for (int side = -2; side <= 2; side++) {
                if (random.nextBoolean()) continue;
                BlockPos q = base.atY(top - 1).relative(d, 4).relative(d.getClockWise(), side);
                while (!level.getBlockState(q.relative(d.getOpposite())).is(Blocks.MANGROVE_LEAVES) && q.distManhattan(base.atY(top - 1)) > 1)
                    q = q.relative(d.getOpposite());
                BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(d.getOpposite()), true);
                for (int k = 0, n = 1 + random.nextInt(4); k < n && level.getBlockState(q.below(k)).isAir(); k++) set(level, q.below(k), vine);
            }
    }

    private static void root(WorldGenLevel level, BlockPos pos, int water) {
        BlockState old = level.getBlockState(pos);
        if (old.canBeReplaced() || old.is(Blocks.SAND))
            set(level, pos, Blocks.MANGROVE_ROOTS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, pos.getY() <= water));
    }

    private static void plants(WorldGenLevel level, RandomSource random, SimplexNoise noise, int x0, int z0, int water, int[][] bed) {
        for (int dx = 0; dx < 16; dx++)
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx, z = z0 + dz, floor = bed[dx][dz];
                BlockPos up = new BlockPos(x, floor + 1, z);
                BlockState ground = level.getBlockState(up.below());
                if (floor >= water) { // islets
                    if (ground.is(Blocks.GRASS_BLOCK) && level.getBlockState(up).isAir() && random.nextInt(3) == 0)
                        set(level, up, (random.nextInt(3) == 0 ? Blocks.FERN : random.nextBoolean() ? Blocks.MOSS_CARPET : Blocks.SHORT_GRASS)
                                .defaultBlockState());
                    continue;
                }
                if (!level.getBlockState(up).is(Blocks.WATER) || !ground.is(Blocks.SAND)) continue;
                // meadows of weed with bare pale sand between them
                if (noise.get(x / 9.0, z / 9.0 + 900) > 0.1 && random.nextInt(3) != 0) {
                    if (floor + 2 <= water && random.nextInt(4) == 0 && level.getBlockState(up.above()).is(Blocks.WATER)) {
                        BlockState tall = Blocks.TALL_SEAGRASS.defaultBlockState();
                        set(level, up, tall.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
                        set(level, up.above(), tall.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
                    } else {
                        set(level, up, Blocks.SEAGRASS.defaultBlockState());
                    }
                } else if (random.nextInt(90) == 0) {
                    set(level, up, Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 1 + random.nextInt(3)));
                }
                BlockPos surface = new BlockPos(x, water + 1, z);
                if (noise.get(x / 7.0 + 90, z / 7.0) > 0.45 && random.nextInt(5) < 2 && level.getBlockState(surface).isAir()
                        && level.getBlockState(surface.below()).is(Blocks.WATER))
                    set(level, surface, Blocks.LILY_PAD.defaultBlockState());
            }
    }

    /** A small drowned ruin on a bed at {@code c}: 0 a ring of pillars round an altar, 1 a cottage, 2 a gate on an old road. */
    static void ruin(WorldGenLevel level, RandomSource random, BlockPos c, int water, int kind) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = -5; x <= 5; x++)
            for (int z = -5; z <= 5; z++) {
                if (x * x + z * z > 30) continue;
                for (int y = c.getY() + 1; y <= water; y++) set(level, p.setWithOffset(c, x, y - c.getY(), z), WATER);
                set(level, p.setWithOffset(c, x, 0, z), SAND);
                for (int y = -1; y >= -3; y--)
                    if (!level.getBlockState(p.setWithOffset(c, x, y, z)).isSolid()) set(level, p, SANDSTONE);
            }
        BlockPos chest = switch (kind) {
            case 0 -> shrine(level, random, c, water);
            case 1 -> cottage(level, random, c, water);
            default -> gate(level, random, c, water);
        };
        sunk(level, chest, Blocks.CHEST.defaultBlockState(), water);
        RandomizableContainer.setBlockEntityLootTable(level, random, chest,
                ResourceKey.create(Registries.LOOT_TABLE, id("chests/sunken_forest_ruin")));
    }

    private static BlockPos shrine(WorldGenLevel level, RandomSource random, BlockPos c, int water) {
        int[][] ring = {{4, 0}, {2, 3}, {-2, 3}, {-4, 0}, {-2, -3}, {2, -3}};
        for (int[] r : ring) {
            int tall = 1 + random.nextInt(4);
            for (int y = 1; y <= tall; y++)
                sunk(level, c.offset(r[0], y, r[1]), y == 4 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : brick(random), water);
        }
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++) sunk(level, c.offset(x, 0, z), brick(random), water);
        sunk(level, c.offset(0, 1, 0), Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), water);
        // the pickles' glow shows the altar from a boat
        BlockState light = Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 3);
        sunk(level, c.offset(1, 1, 1), light, water);
        sunk(level, c.offset(-1, 1, -1), light, water);
        return c.offset(0, 2, 0);
    }

    private static BlockPos cottage(WorldGenLevel level, RandomSource random, BlockPos c, int water) {
        for (int x = -3; x <= 3; x++)
            for (int z = -2; z <= 2; z++) {
                boolean wall = Math.abs(x) == 3 || Math.abs(z) == 2;
                sunk(level, c.offset(x, 0, z), wall || random.nextInt(3) == 0 ? cobble(random) : Blocks.DARK_OAK_PLANKS.defaultBlockState(), water);
                if (!wall || x == 0 && z == 2) continue; // the doorway
                boolean corner = Math.abs(x) == 3 && Math.abs(z) == 2;
                int tall = corner ? 3 : random.nextInt(3);
                for (int y = 1; y <= tall; y++)
                    sunk(level, c.offset(x, y, z), corner ? Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState() : cobble(random), water);
            }
        sunk(level, c.offset(2, 1, -1), Blocks.CAULDRON.defaultBlockState(), water);
        sunk(level, c.offset(1, 1, -1), Blocks.SEA_PICKLE.defaultBlockState(), water);
        return c.offset(-2, 1, -1);
    }

    private static BlockPos gate(WorldGenLevel level, RandomSource random, BlockPos c, int water) {
        for (int z = -5; z <= 5; z++)
            for (int x = -1; x <= 1; x++)
                if (random.nextInt(4) != 0) sunk(level, c.offset(x, 0, z), brick(random), water);
        for (int side = -2; side <= 2; side += 4) {
            for (int y = 1; y <= 3; y++) sunk(level, c.offset(side, y, 0), brick(random), water);
            sunk(level, c.offset(side, 4, 0), Blocks.STONE_BRICK_SLAB.defaultBlockState(), water);
        }
        // the arch: one half still stands, the other lies on the road
        sunk(level, c.offset(-1, 4, 0), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), water);
        sunk(level, c.offset(0, 4, 0), Blocks.STONE_BRICK_SLAB.defaultBlockState(), water);
        sunk(level, c.offset(1, 1, 2), brick(random), water);
        sunk(level, c.offset(0, 1, 3), Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState(), water);
        sunk(level, c.offset(1, 1, -1), Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 4), water);
        return c.offset(-1, 1, 1);
    }

    private static BlockState brick(RandomSource random) {
        int r = random.nextInt(10);
        return (r < 5 ? Blocks.MOSSY_STONE_BRICKS : r < 7 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
    }

    private static BlockState cobble(RandomSource random) {
        return (random.nextBoolean() ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState();
    }

    /** Sets a block, waterlogged if it can be and it lies under the surface. */
    private static void sunk(WorldGenLevel level, BlockPos pos, BlockState state, int water) {
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) state = state.setValue(BlockStateProperties.WATERLOGGED, pos.getY() <= water);
        set(level, pos, state);
    }

    private static boolean natural(BlockState s) {
        return s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.SANDSTONE) || s.is(BlockTags.ORES);
    }

    /** What the digging may take: ground and loose plants, never trees, roots or anything built. */
    private static boolean clearable(BlockState s) {
        return !s.isAir() && (natural(s) || s.canBeReplaced() && !s.is(Blocks.VINE) || s.is(BlockTags.FLOWERS));
    }

    private static void set(WorldGenLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, path);
    }
}
