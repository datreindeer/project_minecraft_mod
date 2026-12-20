package com.mechanical.worldgen.fun;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Deadwood;
import com.mechanical.worldgen.RoadKeep;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Small finds between the big things (docs/fun-biomes-plan.md): a flower glade, a still tarn with drowned trees, an old cairn
 * over a buried cache, a grove of giant trees, a fairy ring and a hollow log to walk through. Placed by
 * scripts/gen_fun_pockets.py; {@code /place feature mechanical:<name>} by hand. All stand round the middle of their chunk, so
 * nothing reaches past what a feature may write during worldgen. {@code log} and {@code leaves} are the wood of the groves
 * and hollow logs.
 */
public record Pockets(Kind kind, Block log, Block leaves) implements Feature {
    public enum Kind { FLOWER_GLADE, STILL_TARN, OLD_CAIRN, GIANT_GROVE, FAIRY_RING, HOLLOW_LOG }

    static final MapCodec<Pockets> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            com.mojang.serialization.Codec.STRING.xmap(s -> Kind.valueOf(s.toUpperCase(java.util.Locale.ROOT)), k -> k.name().toLowerCase(java.util.Locale.ROOT))
                    .fieldOf("kind").forGetter(Pockets::kind),
            BuiltInRegistries.BLOCK.byNameCodec().optionalFieldOf("log", Blocks.OAK_LOG).forGetter(Pockets::log),
            BuiltInRegistries.BLOCK.byNameCodec().optionalFieldOf("leaves", Blocks.OAK_LEAVES).forGetter(Pockets::leaves))
            .apply(i, Pockets::new));

    private static final DeferredRegister<MapCodec<? extends Feature>> TYPES = DeferredRegister.create(Registries.FEATURE_TYPE, MODID);

    static {
        TYPES.register("pocket", () -> CODEC);
    }

    public static void init(IEventBus bus) {
        TYPES.register(bus);
    }

    @Override
    public MapCodec<Pockets> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        BlockPos c = ground(level, (origin.getX() & ~15) + 8, (origin.getZ() & ~15) + 8);
        // villages and other surface structures keep their place, and so do the roads
        if (level.getChunk(c).getAllReferences().keySet().stream().anyMatch(s -> s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES)) return false;
        for (int dx = -8; dx <= 8; dx += 4)
            for (int dz = -8; dz <= 8; dz += 4)
                if (RoadKeep.keepsOff(level, generator, this, c.offset(dx, 0, dz))) return false;
        return switch (kind) {
            case FLOWER_GLADE -> glade(level, random, c);
            case STILL_TARN -> tarn(level, random, c);
            case OLD_CAIRN -> cairn(level, random, c);
            case GIANT_GROVE -> grove(level, random, c);
            case FAIRY_RING -> ring(level, random, c);
            case HOLLOW_LOG -> hollowLog(level, random, c);
        };
    }

    // ------------------------------------------------------------------ flower glade

    private static final Block[] FLOWERS = {Blocks.DANDELION, Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.AZURE_BLUET,
            Blocks.ALLIUM, Blocks.PINK_TULIP, Blocks.ORANGE_TULIP, Blocks.LILY_OF_THE_VALLEY};
    private static final Block[] TALL = {Blocks.LILAC, Blocks.PEONY, Blocks.ROSE_BUSH};
    private static final int GLADE = 8;

    private static boolean glade(WorldGenLevel level, RandomSource random, BlockPos c) {
        if (!level.getBlockState(c.below()).is(BlockTags.SUBSTRATE_OVERWORLD) || !level(level, c, 5, 3)) return false;
        clearTrees(level, c, GLADE);
        // flowers in drifts, one kind to a drift, thinning towards the edge
        for (int drift = 0; drift < 14; drift++) {
            Block flower = FLOWERS[random.nextInt(FLOWERS.length)];
            int x = c.getX() + random.nextInt(13) - 6, z = c.getZ() + random.nextInt(13) - 6;
            for (int i = 0; i < 10; i++)
                plant(level, ground(level, x + random.nextInt(5) - 2, z + random.nextInt(5) - 2), flower.defaultBlockState());
        }
        for (int i = 0; i < 40; i++)
            plant(level, ground(level, c.getX() + random.nextInt(15) - 7, c.getZ() + random.nextInt(15) - 7), Blocks.SHORT_GRASS.defaultBlockState());
        // the middle: an old stump with a bees' nest on it, tall flowers round it
        set(level, c, Blocks.OAK_LOG.defaultBlockState());
        set(level, c.above(), Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.FACING, Direction.SOUTH));
        if (level.getBlockEntity(c.above()) instanceof BeehiveBlockEntity nest)
            for (int i = 0; i < 2; i++) nest.storeBee(BeehiveBlockEntity.Occupant.create(random.nextInt(599)));
        for (int i = 0; i < 9; i++) {
            BlockPos p = ground(level, c.getX() + random.nextInt(5) - 2, c.getZ() + random.nextInt(5) - 2);
            BlockState tall = TALL[random.nextInt(TALL.length)].defaultBlockState();
            if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir() && tall.canSurvive(level, p)) DoublePlantBlock.placeAt(level, tall, p, 2);
        }
        return true;
    }

    /** Takes away every tree rooted within r of c, whole: its trunk, and then every leaf near that no log holds any more. */
    private static void clearTrees(WorldGenLevel level, BlockPos c, int r) {
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -3, -r), c.offset(r, 30, r)))
            if (dist2(p, c) <= r * r && level.getBlockState(p).is(BlockTags.LOGS)) set(level, p, Blocks.AIR.defaultBlockState());
        int wide = r + 4;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-wide, -1, -wide), c.offset(wide, 32, wide))) {
            BlockState s = level.getBlockState(p);
            if (!s.is(BlockTags.LEAVES) && !s.is(Blocks.VINE) && !s.is(Blocks.BEE_NEST)) continue;
            if (BlockPos.betweenClosedStream(p.offset(-2, -3, -2), p.offset(2, 2, 2)).anyMatch(q -> level.getBlockState(q).is(BlockTags.LOGS))) continue;
            set(level, p, Blocks.AIR.defaultBlockState());
            if (level.getBlockState(p.above()).is(Blocks.SNOW)) set(level, p.above(), Blocks.AIR.defaultBlockState());
        }
    }

    // ------------------------------------------------------------------ still tarn

    private static boolean tarn(WorldGenLevel level, RandomSource random, BlockPos c) {
        double rx = 6 + random.nextDouble() * 2, rz = 4.5 + random.nextDouble() * 2;
        double p1 = random.nextDouble() * 7, p2 = random.nextDouble() * 7;
        List<BlockPos> water = new ArrayList<>(), rim = new ArrayList<>();
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                double a = Math.atan2(dz, dx), wobble = 1 + 0.13 * Math.sin(3 * a + p1) + 0.08 * Math.sin(5 * a + p2);
                double d = Math.sqrt(dx * dx / (rx * rx) + dz * dz / (rz * rz)) / wobble;
                if (d > 1.3) continue;
                BlockPos top = ground(level, c.getX() + dx, c.getZ() + dz);
                BlockState under = level.getBlockState(top.below());
                if (!natural(under) || !level.getFluidState(top.below()).isEmpty() || !level.getFluidState(top).isEmpty()) return false;
                low = Math.min(low, top.getY());
                high = Math.max(high, top.getY());
                (d <= 1 ? water : rim).add(new BlockPos(c.getX() + dx, (int) Math.round(d * 100), c.getZ() + dz));
            }
        }
        if (high - low > 2) return false; // no tarns hanging on a hillside
        int surface = low - 1; // the water lies in the lowest ground block's layer: every rim column holds it in
        for (BlockPos w : water) {
            double d = w.getY() / 100.0;
            int depth = d < 0.45 ? 3 : d < 0.75 ? 2 : 1;
            BlockPos top = w.atY(surface);
            for (int y = 1; y <= 4; y++)
                if (!level.getBlockState(top.above(y)).is(BlockTags.LOGS)) set(level, top.above(y), Blocks.AIR.defaultBlockState());
            for (int y = 0; y < depth; y++) set(level, top.below(y), Blocks.WATER.defaultBlockState());
            set(level, top.below(depth), (random.nextInt(4) == 0 ? Blocks.CLAY : random.nextInt(3) == 0 ? Blocks.GRAVEL : Blocks.MUD).defaultBlockState());
            if (!level.getBlockState(top.below(depth + 1)).isSolid()) set(level, top.below(depth + 1), Blocks.STONE.defaultBlockState());
            if (d > 0.55 && random.nextInt(9) == 0) set(level, top.above(), Blocks.LILY_PAD.defaultBlockState());
            else if (depth > 1 && random.nextInt(10) == 0) set(level, top.below(depth - 1), Blocks.SEAGRASS.defaultBlockState());
        }
        for (BlockPos r : rim) {
            BlockPos top = ground(level, r.getX(), r.getZ());
            if (random.nextInt(3) == 0) set(level, top.below(), (random.nextBoolean() ? Blocks.MOSS_BLOCK : Blocks.COARSE_DIRT).defaultBlockState());
            else if (random.nextInt(3) == 0) plant(level, top, (random.nextBoolean() ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState());
            if (random.nextInt(14) == 0) plant(level, top, Blocks.SUGAR_CANE.defaultBlockState());
        }
        // drowned trees, grey and bare, standing in the water
        int trees = 4 + random.nextInt(3);
        List<BlockPos> stood = new ArrayList<>();
        for (int tries = 0; tries < 60 && stood.size() < trees; tries++) {
            BlockPos w = water.get(random.nextInt(water.size()));
            if (stood.stream().anyMatch(s -> Math.abs(s.getX() - w.getX()) + Math.abs(s.getZ() - w.getZ()) < 4)) continue;
            stood.add(w);
            BlockPos foot = w.atY(surface);
            while (level.getFluidState(foot.below()).isSource()) foot = foot.below();
            deadTree(level, random, foot, surface - foot.getY() + 3 + random.nextInt(5));
        }
        return true;
    }

    private static void deadTree(WorldGenLevel level, RandomSource random, BlockPos foot, int height) {
        for (int y = 0; y < height; y++) set(level, foot.above(y), Deadwood.DEADWOOD.get().defaultBlockState());
        set(level, foot.above(height), Deadwood.BROKEN_DEADWOOD.get().defaultBlockState());
        for (int i = 0; i < 2; i++) {
            Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            BlockPos q = foot.above(height - 1 - random.nextInt(3)).relative(d);
            if (level.getBlockState(q).isAir())
                set(level, q, Deadwood.DEADWOOD_BRANCH.get().defaultBlockState().setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d.getOpposite()), true));
        }
    }

    // ------------------------------------------------------------------ old cairn

    private static boolean cairn(WorldGenLevel level, RandomSource random, BlockPos c) {
        if (!natural(level.getBlockState(c.below())) || !level(level, c, 4, 2)) return false;
        // a broken ring of low stones, half sunk
        for (int i = 0; i < 12; i++) {
            if (random.nextInt(5) == 0) continue;
            double a = i * Math.PI / 6;
            BlockPos p = ground(level, c.getX() + (int) Math.round(Math.cos(a) * 5), c.getZ() + (int) Math.round(Math.sin(a) * 5));
            set(level, random.nextBoolean() ? p : p.below(), oldStone(random));
        }
        // the heap itself
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int d = dx * dx + dz * dz;
                if (d > 8) continue;
                int height = d == 0 ? 4 : d <= 2 ? 3 : d <= 4 ? 2 : 1;
                BlockPos p = ground(level, c.getX() + dx, c.getZ() + dz);
                for (int y = p.getY(); y < c.getY() + height; y++) set(level, p.atY(y), oldStone(random));
            }
        }
        // the marker stone on top, seen from far off
        for (int y = 4; y <= 5; y++) set(level, c.above(y), Blocks.MOSSY_COBBLESTONE_WALL.defaultBlockState());
        set(level, c.above(6), Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState());
        // what they buried, under the middle of the heap
        BlockPos cache = c.below(2);
        set(level, cache, Blocks.BARREL.defaultBlockState());
        RandomizableContainer.setBlockEntityLootTable(level, random, cache,
                ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(MODID, "chests/old_cairn")));
        for (int i = 0; i < 30; i++)
            plant(level, ground(level, c.getX() + random.nextInt(13) - 6, c.getZ() + random.nextInt(13) - 6),
                    (random.nextInt(4) == 0 ? Blocks.OXEYE_DAISY : random.nextBoolean() ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState());
        return true;
    }

    private static BlockState oldStone(RandomSource random) {
        return switch (random.nextInt(5)) {
            case 0 -> Blocks.COBBLESTONE.defaultBlockState();
            case 1 -> Blocks.ANDESITE.defaultBlockState();
            case 2 -> Blocks.STONE.defaultBlockState();
            default -> Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        };
    }

    // ------------------------------------------------------------------ giant grove

    private boolean grove(WorldGenLevel level, RandomSource random, BlockPos c) {
        double turn = random.nextDouble() * Math.PI * 2;
        List<BlockPos> feet = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            double a = turn + i * Math.PI * 2 / 3;
            BlockPos p = ground(level, c.getX() + (int) Math.round(Math.cos(a) * 9), c.getZ() + (int) Math.round(Math.sin(a) * 9));
            if (Math.abs(p.getY() - c.getY()) <= 4 && level.getBlockState(p.below()).is(BlockTags.SUBSTRATE_OVERWORLD)) feet.add(p);
        }
        if (feet.size() < 2) return false;
        boolean conifer = log == Blocks.SPRUCE_LOG;
        for (BlockPos foot : feet) giant(level, random, foot, 18 + random.nextInt(6), conifer);
        for (int i = 0; i < 120; i++)
            plant(level, ground(level, c.getX() + random.nextInt(25) - 12, c.getZ() + random.nextInt(25) - 12),
                    (random.nextInt(5) == 0 ? Blocks.BROWN_MUSHROOM : random.nextBoolean() ? Blocks.FERN : Blocks.MOSS_CARPET).defaultBlockState());
        return true;
    }

    private void giant(WorldGenLevel level, RandomSource random, BlockPos foot, int height, boolean conifer) {
        // the trunk: five wide at the foot with roots running out, three wide above, a plus at the top
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int ax = Math.abs(dx), az = Math.abs(dz);
                int up;
                if (ax <= 1 && az <= 1) up = ax + az < 2 ? height : height - 5 - random.nextInt(3);
                else if (ax + az <= 2 || ax == 2 && az == 1 || ax == 1 && az == 2) up = 1 + random.nextInt(3); // buttresses
                else if (ax * az == 0) up = random.nextBoolean() ? 1 : 0; // root tips
                else continue;
                for (int y = -3; y < up; y++) {
                    BlockPos p = foot.offset(dx, y, dz);
                    if (y >= 0 || !level.getBlockState(p).isSolid()) wood(level, p, Direction.Axis.Y);
                }
            }
        }
        if (conifer) {
            for (int y = height / 3; y <= height + 3; y++) { // tiers, wide and narrow by turns, to a point
                double r = 1.2 + (height + 3 - y) * 0.32 - (y % 2 == 0 ? 0 : 1.3);
                blob(level, random, foot.above(y), r, 0);
            }
            return;
        }
        double turn = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 5; i++) { // limbs, climbing and reaching out, each with its own crown
            double a = turn + i * Math.PI * 2 / 5;
            int y = height - 7 + random.nextInt(4), reach = 4 + random.nextInt(2);
            BlockPos end = foot.above(y);
            for (int s = 1; s <= reach; s++) {
                end = foot.offset((int) Math.round(Math.cos(a) * s), y + s / 2, (int) Math.round(Math.sin(a) * s));
                wood(level, end, Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? Direction.Axis.X : Direction.Axis.Z);
            }
            blob(level, random, end.above(), 3.2 + random.nextDouble(), 2);
        }
        blob(level, random, foot.above(height), 5, 3);
    }

    private void wood(WorldGenLevel level, BlockPos p, Direction.Axis axis) {
        BlockState state = log.defaultBlockState();
        if (state.hasProperty(RotatedPillarBlock.AXIS)) state = state.setValue(RotatedPillarBlock.AXIS, axis);
        set(level, p, state);
    }

    /** A flattened ball of leaves (tall 0: a single disc), ragged at the edge. */
    private void blob(WorldGenLevel level, RandomSource random, BlockPos at, double r, int tall) {
        BlockState leaf = leaves.defaultBlockState();
        if (leaf.hasProperty(LeavesBlock.PERSISTENT)) leaf = leaf.setValue(LeavesBlock.PERSISTENT, true);
        int ir = (int) Math.ceil(r);
        for (int dx = -ir; dx <= ir; dx++)
            for (int dz = -ir; dz <= ir; dz++)
                for (int dy = -Math.min(tall, 1); dy <= tall; dy++) {
                    double squash = tall == 0 ? 0 : dy * dy * (r * r) / (double) ((tall + 0.5) * (tall + 0.5));
                    BlockPos p = at.offset(dx, dy, dz);
                    if (dx * dx + dz * dz + squash <= r * r + random.nextDouble() - 0.5 && level.getBlockState(p).isAir()) set(level, p, leaf);
                }
    }

    // ------------------------------------------------------------------ fairy ring

    private static boolean ring(WorldGenLevel level, RandomSource random, BlockPos c) {
        if (!level.getBlockState(c.below()).is(BlockTags.SUBSTRATE_OVERWORLD) || !level(level, c, 5, 2)) return false;
        clearTrees(level, c, 6);
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > 5.7) continue;
                BlockPos p = ground(level, c.getX() + dx, c.getZ() + dz);
                if (!level.getBlockState(p.below()).is(BlockTags.SUBSTRATE_OVERWORLD)) continue;
                if (d > 4.2 && d <= 5) { // the ring: podzol, so the mushrooms stay in full daylight
                    set(level, p.below(), Blocks.PODZOL.defaultBlockState());
                    if (random.nextInt(5) > 0) plant(level, p, (random.nextInt(3) == 0 ? Blocks.BROWN_MUSHROOM : Blocks.RED_MUSHROOM).defaultBlockState());
                } else if (d < 3) {
                    set(level, p.below(), Blocks.MOSS_BLOCK.defaultBlockState());
                    if (random.nextInt(4) == 0) plant(level, p, Blocks.LILY_OF_THE_VALLEY.defaultBlockState());
                    else if (random.nextInt(5) == 0) plant(level, p, Blocks.MOSS_CARPET.defaultBlockState());
                }
            }
        }
        // a mossy stone in the middle with little lights left on it
        set(level, c, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        set(level, c.above(), Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        return true;
    }

    // ------------------------------------------------------------------ hollow log

    /** A fallen giant, half sunk, three wide and three high inside: walk through it. */
    private boolean hollowLog(WorldGenLevel level, RandomSource random, BlockPos c) {
        Direction along = random.nextBoolean() ? Direction.EAST : Direction.SOUTH, side = along.getClockWise();
        int half = 6 + random.nextInt(2);
        for (int i = -half - 1; i <= half + 1; i++) {
            for (int s = -2; s <= 2; s++) {
                BlockPos at = c.relative(along, i).relative(side, s);
                BlockPos p = ground(level, at.getX(), at.getZ());
                if (Math.abs(p.getY() - c.getY()) > 1 || !natural(level.getBlockState(p.below())) || !level.getFluidState(p.below()).isEmpty()) return false;
            }
        }
        for (int i = -half; i <= half; i++) {
            boolean end = Math.abs(i) == half;
            for (int s = -2; s <= 2; s++) {
                for (int y = -1; y <= 3; y++) {
                    boolean shell = Math.abs(s) == 2 || y == -1 || y == 3, corner = Math.abs(s) == 2 && (y == -1 || y == 3);
                    BlockPos p = c.relative(along, i).relative(side, s).above(y);
                    if (corner) continue;
                    // ragged, broken ends and a few holes in the roof for light
                    if (shell && !(end && y > 0 && random.nextBoolean()) && !(y == 3 && random.nextInt(9) == 0)) wood(level, p, along.getAxis());
                    else set(level, p, Blocks.AIR.defaultBlockState());
                }
                if (Math.abs(s) < 2 && random.nextInt(3) == 0) plant(level, c.relative(along, i).relative(side, s).above(4), Blocks.MOSS_CARPET.defaultBlockState());
            }
            if (random.nextInt(4) == 0) plant(level, c.relative(along, i).relative(side, random.nextBoolean() ? 1 : -1),
                    (random.nextBoolean() ? Blocks.BROWN_MUSHROOM : Blocks.RED_MUSHROOM).defaultBlockState());
            int flank = random.nextBoolean() ? 3 : -3;
            BlockPos out = ground(level, c.relative(along, i).relative(side, flank).getX(), c.relative(along, i).relative(side, flank).getZ());
            plant(level, out, (random.nextBoolean() ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState());
        }
        BlockPos shelf = c.relative(along, random.nextInt(5) - 2).relative(side, 3).above();
        if (level.getBlockState(shelf).isAir())
            set(level, shelf, Deadwood.SHELF_FUNGUS.get().defaultBlockState().setValue(Deadwood.ShelfFungus.FACING, side));
        return true;
    }

    // ------------------------------------------------------------------ ground

    private static void set(WorldGenLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    /** A small plant at pos, if it is free and the plant can live there. */
    private static void plant(WorldGenLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockState(pos).isAir() && state.canSurvive(level, pos)) set(level, pos, state);
    }

    /** The first block above the ground at x,z, looking down past trees, plants and snow. */
    private static BlockPos ground(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        while (p.getY() > level.getMinY() + 1) {
            BlockState under = level.getBlockState(p.move(Direction.DOWN));
            if (!under.isAir() && !under.is(BlockTags.LOGS) && !under.is(BlockTags.LEAVES) && !under.canBeReplaced()) return p.above();
            if (!under.getFluidState().isEmpty()) return p.above();
        }
        return p.immutable();
    }

    private static boolean natural(BlockState s) {
        return s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.GRAVEL)
                || s.is(Blocks.SNOW_BLOCK);
    }

    /** Dry ground within tol of c's height at the points r out from it. */
    private static boolean level(WorldGenLevel level, BlockPos c, int r, int tol) {
        for (int dx = -r; dx <= r; dx += r)
            for (int dz = -r; dz <= r; dz += r) {
                BlockPos p = ground(level, c.getX() + dx, c.getZ() + dz);
                if (Math.abs(p.getY() - c.getY()) > tol || !level.getFluidState(p.below()).isEmpty()) return false;
            }
        return true;
    }

    private static int dist2(BlockPos a, BlockPos b) {
        int dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }
}
