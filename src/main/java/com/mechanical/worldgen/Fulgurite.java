package com.mechanical.worldgen;

import com.mechanical.Mechanical;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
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
    public static final DeferredBlock<Block> FULGURITE = Mechanical.BLOCKS.registerSimpleBlock("fulgurite", p -> p
            .mapColor(MapColor.TERRACOTTA_BLACK).strength(0.9F, 1.5F).sound(SoundType.GLASS));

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
        return n;
    }

    private static int glass(WorldGenLevel level, BlockPos pos) {
        if (!fusible(level.getBlockState(pos))) return 0;
        level.setBlock(pos, FULGURITE.get().defaultBlockState(), Block.UPDATE_CLIENTS);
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
