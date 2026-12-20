package com.mechanical.worldgen.fun;

import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mechanical.WildPlantBlock;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Glowing Marsh (docs/fun-biomes-plan.md step 7): dark pools between mud and tussocks, tall Lantern Mushrooms, glowing
 * plants, and will-o'-wisps over the deep water at night (client.GlowingMarshClient). One feature does the whole ground,
 * once per chunk. Data: scripts/fun/glowing_marsh.py (biome), scripts/gen_fun_glowing_marsh.py (blocks).
 */
public final class GlowingMarsh {
    public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(Mechanical.MODID, "glowing_marsh"));

    public static final DeferredBlock<StemBlock> STEM = Mechanical.BLOCKS.registerBlock("lantern_mushroom_stem", StemBlock::new,
            p -> p.mapColor(MapColor.COLOR_LIGHT_GREEN).strength(1.0F).sound(SoundType.STEM).noOcclusion().ignitedByLava());
    public static final DeferredBlock<CapBlock> CAP = Mechanical.BLOCKS.registerBlock("lantern_mushroom_cap", CapBlock::new,
            p -> p.mapColor(MapColor.COLOR_PURPLE).strength(0.4F).sound(SoundType.WART_BLOCK).lightLevel(s -> 11).ignitedByLava());
    public static final DeferredBlock<GillsBlock> GILLS = Mechanical.BLOCKS.registerBlock("lantern_gills", GillsBlock::new,
            p -> p.mapColor(MapColor.COLOR_ORANGE).noCollision().instabreak().sound(SoundType.WEEPING_VINES).lightLevel(s -> 10)
                    .pushReaction(PushReaction.POPPED));
    public static final DeferredBlock<WildPlantBlock> GLOWCAP = plant("marsh_glowcap", MapColor.COLOR_CYAN, 6);
    public static final DeferredBlock<WildPlantBlock> SEDGE = plant("glow_sedge", MapColor.PLANT, 4);
    public static final Supplier<SimpleParticleType> WISP = Mechanical.PARTICLE_TYPES.register("will_o_wisp", () -> new SimpleParticleType(false));

    private static final DeferredRegister<MapCodec<? extends Feature>> FEATURE_TYPES = DeferredRegister.create(Registries.FEATURE_TYPE, Mechanical.MODID);

    static {
        for (DeferredBlock<?> block : java.util.List.of(STEM, CAP, GILLS, GLOWCAP, SEDGE)) Mechanical.ITEMS.registerSimpleBlockItem(block);
        FEATURE_TYPES.register("glowing_marsh", () -> Ground.CODEC);
    }

    private static DeferredBlock<WildPlantBlock> plant(String name, MapColor color, int light) {
        return Mechanical.BLOCKS.registerBlock(name, WildPlantBlock::new, p -> p.mapColor(color).noCollision().instabreak()
                .sound(SoundType.GRASS).lightLevel(s -> light).ignitedByLava().pushReaction(PushReaction.POPPED));
    }

    public static void init(IEventBus bus) {
        FEATURE_TYPES.register(bus);
    }

    public static final class StemBlock extends Block {
        private static final VoxelShape SHAPE = column(8, 0, 16);

        public StemBlock(Properties p) {
            super(p);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }
    }

    public static final class CapBlock extends Block {
        public CapBlock(Properties p) {
            super(p);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (random.nextInt(24) == 0 && level.isEmptyBlock(pos.below()))
                level.addParticle(ParticleTypes.GLOW, pos.getX() + random.nextDouble(), pos.getY() - 0.1, pos.getZ() + random.nextDouble(), 0, -0.02, 0);
        }
    }

    /** Glowing threads under a cap (or under more of themselves). */
    public static final class GillsBlock extends Block {
        private static final VoxelShape SHAPE = column(12, 0, 16);

        public GillsBlock(Properties p) {
            super(p);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            BlockState above = level.getBlockState(pos.above());
            return above.is(CAP.get()) || above.is(this);
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction toNeighbour,
                BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
            return toNeighbour == Direction.UP && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                    : super.updateShape(state, level, ticks, pos, toNeighbour, neighbourPos, neighbour, random);
        }
    }

    /** Smooth value noise, -1..1. */
    private static float noise(long seed, double x, double z) {
        int ix = Mth.floor(x), iz = Mth.floor(z);
        float fx = Mth.smoothstep((float) (x - ix)), fz = Mth.smoothstep((float) (z - iz));
        return Mth.lerp2(fx, fz, lattice(seed, ix, iz), lattice(seed, ix + 1, iz), lattice(seed, ix, iz + 1), lattice(seed, ix + 1, iz + 1));
    }

    private static float lattice(long seed, int x, int z) {
        return RandomSource.create(seed ^ (x * 341873128712L + z * 132897987541L)).nextFloat() * 2 - 1;
    }

    /** Above this (0.12) the ground is pool: deeper toward the middle. */
    static float pool(long seed, int x, int z) {
        return noise(seed, x / 11.0, z / 11.0) + 0.35F * noise(seed + 1, x / 4.0, z / 4.0);
    }

    /** Open water at least two deep, air above: where a will-o'-wisp hovers. */
    public static boolean deepWater(LevelReader level, BlockPos surface) {
        return level.getFluidState(surface).is(FluidTags.WATER) && level.getFluidState(surface.below()).is(FluidTags.WATER)
                && level.getBlockState(surface.above()).isAir();
    }

    /** Whether water in this block would stay: every side is solid or water. */
    private static boolean holds(WorldGenLevel level, BlockPos pos) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState s = level.getBlockState(pos.relative(d));
            if (!s.isSolid() && !(s.getFluidState().is(FluidTags.WATER) && s.getFluidState().isSource())) return false;
        }
        return true;
    }

    private static boolean soil(BlockState s) {
        return s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(Blocks.CLAY) || s.is(Blocks.GRAVEL) || s.is(Blocks.SAND);
    }

    private static boolean free(BlockState s) {
        return s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty();
    }

    /** The ground block of a column, looking down past a neighbouring mushroom's cap. */
    private static BlockPos ground(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1, z);
        for (int i = 0; i < 16; i++) {
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && !s.is(CAP.get()) && !s.is(GILLS.get())) break;
            p.move(Direction.DOWN);
        }
        return p.immutable();
    }

    private static void set(WorldGenLevel level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), 2);
    }

    private static void sprout(WorldGenLevel level, BlockPos pos, Block plant) {
        if (level.getBlockState(pos).isAir() && plant.defaultBlockState().canSurvive(level, pos)) set(level, pos, plant);
    }

    /** One column of the marsh floor: pool, tussock or plants. */
    private static void column(WorldGenLevel level, RandomSource random, long seed, int x, int z) {
        BlockPos at = ground(level, x, z);
        if (!soil(level.getBlockState(at))) return;
        float pool = pool(seed, x, z), fine = noise(seed + 2, x / 2.5, z / 2.5);
        BlockState above = level.getBlockState(at.above());
        if (above.getFluidState().is(FluidTags.WATER)) { // natural shallows: tussocks standing out of them
            int depth = 1;
            while (depth < 3 && level.getFluidState(at.above(depth + 1)).is(FluidTags.WATER)) depth++;
            if (depth > 2 || fine < 0.45F || !level.getBlockState(at.above(depth + 1)).isAir()) return;
            for (int i = 1; i < depth; i++) set(level, at.above(i), Blocks.MUD);
            set(level, at.above(depth), Blocks.GRASS_BLOCK);
            sprout(level, at.above(depth + 1), random.nextBoolean() ? SEDGE.get() : Blocks.SHORT_GRASS);
            return;
        }
        if (!free(above)) return;
        boolean wet = pool > 0.12F;
        if (wet && fine < 0.45F) {
            int depth = 0, wanted = pool > 0.5F ? 3 : pool > 0.3F ? 2 : 1;
            while (depth < wanted && holds(level, at.below(depth)) && level.getBlockState(at.below(depth + 1)).isSolid()) depth++;
            if (depth > 0) {
                if (level.getBlockState(at.above(2)).is(above.getBlock()) && !above.isAir()) set(level, at.above(2), Blocks.AIR); // tall plants
                if (!above.isAir()) set(level, at.above(), Blocks.AIR);
                for (int i = 0; i < depth; i++) set(level, at.below(i), Blocks.WATER);
                set(level, at.below(depth), Blocks.MUD);
                return;
            }
        }
        BlockPos top = at.above();
        float r = random.nextFloat();
        if (wet) { // a tussock in the pool, or the bank that could not hold water
            set(level, at, Blocks.GRASS_BLOCK);
            sprout(level, top, r < 0.55F ? SEDGE.get() : Blocks.SHORT_GRASS);
        } else if (pool > -0.05F) { // muddy rim
            if (r < 0.4F) set(level, at, Blocks.MUD);
            if (random.nextFloat() < 0.22F) sprout(level, top, SEDGE.get());
        } else if (noise(seed + 3, x / 3.0, z / 3.0) > 0.45F) {
            if (r < 0.3F) sprout(level, top, GLOWCAP.get());
        } else if (r < 0.04F) {
            sprout(level, top, SEDGE.get());
        } else if (r < 0.16F) {
            sprout(level, top, Blocks.SHORT_GRASS);
        }
    }

    /** A Lantern Mushroom with its foot at {@code base}: a stem with one kink, a bell-shaped cap, hanging gills. */
    static boolean grow(WorldGenLevel level, BlockPos base, RandomSource random) {
        if (!soil(level.getBlockState(base.below()))) return false;
        int height = 3 + random.nextInt(5);
        double r = height >= 5 ? 3 : 2.2;
        Direction lean = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        BlockPos top = base.relative(lean).above(height - 1); // the rim's layer
        for (int y = 0; y < height - 1; y++)
            if (!free(level.getBlockState(base.above(y))) || !free(level.getBlockState(base.relative(lean).above(y)))) return false;
        for (BlockPos p : BlockPos.betweenClosed(top.offset(-3, 0, -3), top.offset(3, 2, 3)))
            if (!free(level.getBlockState(p))) return false;
        BlockPos.MutableBlockPos stem = base.mutable();
        for (int y = 0; y < height; y++) {
            set(level, stem, STEM.get());
            if (y == height / 2) {
                stem.move(lean);
                set(level, stem, STEM.get());
            }
            stem.move(Direction.UP);
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int d = dx * dx + dz * dz;
                BlockPos rim = top.offset(dx, 0, dz);
                if (d <= (r - 0.7) * (r - 0.7)) set(level, rim.above(), CAP.get());
                if (d <= (r - 1.8) * (r - 1.8)) set(level, rim.above(2), CAP.get());
                if (d > r * r + 0.5) continue;
                if (d > (r - 1) * (r - 1)) { // the rim hangs a block lower than the dome
                    set(level, rim, CAP.get());
                    if (random.nextFloat() < 0.45F) gills(level, rim.below(), 1 + random.nextInt(2));
                } else if (d > 0 && random.nextFloat() < 0.35F) {
                    gills(level, rim, 1);
                }
            }
        }
        return true;
    }

    private static void gills(WorldGenLevel level, BlockPos from, int length) {
        for (int i = 0; i < length && level.getBlockState(from.below(i)).isAir(); i++) set(level, from.below(i), GILLS.get());
    }

    /** The whole chunk starting at {@code min}; {@code anywhere} is for tests and {@code /place}, outside the biome. */
    static void decorate(WorldGenLevel level, BlockPos min, RandomSource random, long seed, boolean anywhere) {
        for (int x = min.getX(); x < min.getX() + 16; x++)
            for (int z = min.getZ(); z < min.getZ() + 16; z++)
                if (anywhere || level.getBiome(new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z)).is(BIOME))
                    column(level, random, seed, x, z);
        for (int i = random.nextInt(4); i > 0; i--) {
            BlockPos at = ground(level, min.getX() + random.nextInt(16), min.getZ() + random.nextInt(16));
            if (anywhere || level.getBiome(at.above()).is(BIOME)) grow(level, at.above(), random);
        }
    }

    record Ground() implements Feature {
        static final MapCodec<Ground> CODEC = MapCodec.unit(Ground::new);

        @Override
        public MapCodec<Ground> codec() {
            return CODEC;
        }

        @Override
        public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
            BlockPos min = new BlockPos(origin.getX() & ~15, origin.getY(), origin.getZ() & ~15);
            boolean inside = level.getBiome(new BlockPos(origin.getX(), level.getHeight(Heightmap.Types.WORLD_SURFACE, origin.getX(), origin.getZ()), origin.getZ())).is(BIOME);
            // in generation the origin is the chunk corner and the biome may only reach part of it; /place elsewhere decorates anyway
            decorate(level, min, random, level.getSeed(), !inside && level instanceof net.minecraft.server.level.ServerLevel);
            return true;
        }
    }

    private GlowingMarsh() {}
}
