package com.mechanical.worldgen;

import com.mechanical.Mechanical;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ColorRGBA;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * Fulgurite: lightning that strikes sand, red sand or gravel at night fuses it to a branching root of black glass, the
 * strike point and 2-4 blocks down with short forks (and a scorched star of forks on the surface). Breaking it gives
 * back a little sand and now and then a Nightglass (loot table). Natural lightning needs rain, so deserts and badlands
 * never get it: there, and on beaches, worldgen lays a few old fulgurites ({@link Old}). A lightning rod standing on sand
 * leads its bolt into the sand under it.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Fulgurite {
    public static final DeferredBlock<FulguriteBlock> FULGURITE = Mechanical.BLOCKS.registerBlock("fulgurite", FulguriteBlock::new, p -> p
            .mapColor(MapColor.TERRACOTTA_BLACK).strength(0.9F, 1.5F).sound(SoundType.GLASS));

    /** Scorched ground; HEAVY is the inner ring touching the glass: burnt to the edge on the FACING side (toward the glass), fading away from it. */
    public static final class ScorchedBlock extends ColoredFallingBlock {
        public static final BooleanProperty HEAVY = BooleanProperty.create("heavy");
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

        public ScorchedBlock(ColorRGBA dust, Properties p) {
            super(dust, p);
            registerDefaultState(defaultBlockState().setValue(HEAVY, false).setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(HEAVY, FACING);
        }
    }

    /** What it was fused from: its crust takes that colour, and it crumbles back to it (loot table). */
    public enum Ground implements StringRepresentable {
        SAND, RED_SAND, GRAVEL;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final class FulguriteBlock extends Block {
        public static final EnumProperty<Ground> GROUND = EnumProperty.create("ground", Ground.class);

        public FulguriteBlock(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(GROUND, Ground.SAND));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(GROUND);
        }
    }
    /** The ragged scorched halo round the fused surface: sand, red sand and gravel that fall and drop as before. */
    public static final DeferredBlock<ScorchedBlock> SCORCHED_SAND = scorched("scorched_sand", 0xFF9C8A6A, MapColor.SAND, SoundType.SAND);
    public static final DeferredBlock<ScorchedBlock> SCORCHED_RED_SAND = scorched("scorched_red_sand", 0xFF8A5536, MapColor.COLOR_ORANGE, SoundType.SAND);
    public static final DeferredBlock<ScorchedBlock> SCORCHED_GRAVEL = scorched("scorched_gravel", 0xFF6E6864, MapColor.STONE, SoundType.GRAVEL);

    private static DeferredBlock<ScorchedBlock> scorched(String id, int dust, MapColor color, SoundType sound) {
        return Mechanical.BLOCKS.registerBlock(id, p -> new ScorchedBlock(new ColorRGBA(dust), p),
                p -> p.mapColor(color).strength(sound == SoundType.GRAVEL ? 0.6F : 0.5F).sound(sound));
    }

    /** Night by the clock (13000-23000), not by sky darkness: a daytime thunderstorm darkens the sky too. */
    public static boolean night(ServerLevel level) {
        long t = level.getOverworldClockTime() % 24000;
        return t >= 13000 && t < 23000;
    }

    static boolean fusible(BlockState s) {
        return s.is(Blocks.SAND) || s.is(Blocks.RED_SAND) || s.is(Blocks.GRAVEL);
    }

    @SubscribeEvent
    static void onBolt(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getEntity() instanceof LightningBolt bolt) || !(event.getLevel() instanceof ServerLevel level)) return;
        strike(level, BlockPos.containing(bolt.getX(), bolt.getY() - 1.0E-6, bolt.getZ()), night(level));
    }

    /** Lightning hit the block at hit: fuses it if it is sand or gravel and it is night. True if a fulgurite formed. */
    public static boolean strike(ServerLevel level, BlockPos hit, boolean night) {
        for (int i = 0; i < 8 && level.getBlockState(hit).is(BlockTags.LIGHTNING_RODS); i++) hit = hit.below(); // the rod leads it into the ground
        if (!night || !fusible(level.getBlockState(hit))) return false;
        fuse(level, level.getRandom(), hit);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, hit.getX() + 0.5, hit.getY() + 1.1, hit.getZ() + 0.5, 12, 0.6, 0.2, 0.6, 0.02);
        return true;
    }

    /** The glass root from top down, with forks. Returns how many blocks fused. */
    static int fuse(WorldGenLevel level, RandomSource r, BlockPos top) {
        int n = glass(level, top);
        // the scorched star: 1-3 short forks running out along the surface
        for (int f = 1 + r.nextInt(3); f > 0; f--) {
            Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(r);
            BlockPos b = top;
            for (int k = 1 + r.nextInt(2); k > 0; k--) n += glass(level, b = b.relative(d));
        }
        BlockPos.MutableBlockPos p = top.mutable();
        for (int depth = 2 + r.nextInt(3); depth > 0; depth--) {
            if (r.nextInt(3) == 0) n += glass(level, p.move(Direction.Plane.HORIZONTAL.getRandomDirection(r))); // the root wanders
            int got = glass(level, p.move(Direction.DOWN));
            if (got == 0) break; // stops at anything that is not sand or gravel
            n += got;
            if (r.nextInt(3) == 0) { // a fork sideways and down
                Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(r);
                BlockPos b = p.relative(d);
                n += glass(level, b);
                if (r.nextBoolean()) n += glass(level, r.nextBoolean() ? b.below() : b.relative(d));
            }
        }
        scorch(level, r, top);
        return n;
    }

    /** Scorched sand at random round the fused surface blocks: likely next to the glass, now and then two out, so no grid outline. */
    private static void scorch(WorldGenLevel level, RandomSource r, BlockPos top) {
        java.util.List<BlockPos> fused = new java.util.ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(top.offset(-3, 0, -3), top.offset(3, 0, 3)))
            if (level.getBlockState(q).is(FULGURITE.get())) fused.add(q.immutable());
        for (BlockPos q : BlockPos.betweenClosed(top.offset(-5, 0, -5), top.offset(5, 0, 5))) {
            BlockState s = level.getBlockState(q);
            if (!fusible(s)) continue;
            double d = fused.stream().mapToDouble(f -> Math.sqrt(f.distSqr(q))).min().orElse(99);
            // every block touching the glass burns heavy, darkest on the side toward it; then light smudges thinning out
            Direction toGlass = null;
            for (Direction dir : Direction.Plane.HORIZONTAL) if (level.getBlockState(q.relative(dir)).is(FULGURITE.get())) toGlass = dir;
            float chance = toGlass != null ? 1 : d <= 1.5 ? 0.85F : d <= 2.3 ? 0.4F : d <= 3.2 ? 0.1F : 0;
            if (r.nextFloat() < chance)
                level.setBlock(q, (s.is(Blocks.SAND) ? SCORCHED_SAND : s.is(Blocks.RED_SAND) ? SCORCHED_RED_SAND : SCORCHED_GRAVEL).get().defaultBlockState()
                        .setValue(ScorchedBlock.HEAVY, toGlass != null).setValue(ScorchedBlock.FACING, toGlass != null ? toGlass : Direction.NORTH),
                        Block.UPDATE_CLIENTS);
        }
    }

    private static int glass(WorldGenLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!fusible(s)) return 0;
        Ground g = s.is(Blocks.SAND) ? Ground.SAND : s.is(Blocks.RED_SAND) ? Ground.RED_SAND : Ground.GRAVEL;
        level.setBlock(pos, FULGURITE.get().defaultBlockState().setValue(FulguriteBlock.GROUND, g), Block.UPDATE_CLIENTS);
        return 1;
    }

    /** An old fulgurite in the sand of deserts, badlands and beaches, where it never rains (placed_feature/fulgurite). */
    static final class Old extends StoneAgeFeature {
        static final MapCodec<Old> CODEC = MapCodec.unit(Old::new);

        @Override
        public MapCodec<Old> codec() {
            return CODEC;
        }

        @Override
        public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
            BlockPos top = surface(level, origin.getX(), origin.getZ()).below();
            if (!level.getFluidState(top.above()).isEmpty() || !fusible(level.getBlockState(top))) return false;
            return fuse(level, random, top) > 0;
        }
    }

    public static void init() {}

    private Fulgurite() {}
}
