package com.mechanical.worldgen.region;

import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Interval;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Density function type {@code mechanical:region} (docs/region-engine-plan.md): one router value from the region
 * engine, chosen by {@code "value"} (offset, factor, jaggedness, continents, erosion, ridges, temperature, vegetation,
 * capital_rock).
 * gen_terrain.py puts these in place of vanilla's overworld functions. The engine is per world seed, taken from the
 * compile context's seeded random, so every RandomState of one world (worldgen, BiomeMap, Areas) shares one engine.
 */
public record RegionDensity(Value value) implements DensityFunction {
    public enum Value implements StringRepresentable {
        OFFSET(RouterValues.Kind.OFFSET, -1.2F, 1.4F),
        FACTOR(RouterValues.Kind.FACTOR, 2.2F, 7.0F),
        JAGGEDNESS(RouterValues.Kind.JAGGEDNESS, 0F, 0.16F),
        CONTINENTS(RouterValues.Kind.CONTINENTS, -1.1F, 1.0F),
        EROSION(RouterValues.Kind.EROSION, -1.2F, 0.8F),
        RIDGES(RouterValues.Kind.RIDGES, -0.67F, 0.67F),
        TEMPERATURE(RouterValues.Kind.TEMPERATURE, -3F, 9F), // up to the Capital's (ModBiomes.CAPITAL_T)
        VEGETATION(RouterValues.Kind.VEGETATION, -3F, 3F),
        CAPITAL_ROCK(RouterValues.Kind.CAPITAL_ROCK, -10F, 2F);

        public static final Codec<Value> CODEC = StringRepresentable.fromEnum(Value::values);
        final RouterValues.Kind kind;
        final Interval range;

        Value(RouterValues.Kind kind, float min, float max) {
            this.kind = kind;
            this.range = Interval.of(min, max);
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final MapCodec<RegionDensity> CODEC = Value.CODEC.fieldOf("value").xmap(RegionDensity::new, RegionDensity::value);

    private static final DeferredRegister<MapCodec<? extends DensityFunction>> TYPES =
            DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, Mechanical.MODID);
    static {
        TYPES.register("region", () -> CODEC);
    }

    public static void init(IEventBus modEventBus) {
        TYPES.register(modEventBus);
    }

    @Override
    public DensitySampler compileSampler(DensityFunction.CompileContext context) {
        long seed = context.createRandom(Identifier.fromNamespaceAndPath(Mechanical.MODID, "region")).nextLong();
        return new Sampler(RegionEngine.of(seed), value.kind);
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        return this;
    }

    @Override
    public Interval range() {
        return value.range;
    }

    @Override
    public @DensityFunction.Axes int domainAxes() {
        return AXIS_X | AXIS_Z;
    }

    @Override
    public MapCodec<RegionDensity> codec() {
        return CODEC;
    }

    private record Sampler(RegionEngine engine, RouterValues.Kind kind) implements DensitySampler {
        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
            for (int z = 0; z < volume.sizeZ(); z++) {
                int bz = volume.blockZ(z);
                for (int x = 0; x < volume.sizeX(); x++) {
                    out.setRange(volume.indexUnchecked(x, 0, z), volume.sizeY(), RouterValues.get(engine, kind, volume.blockX(x), bz));
                }
            }
        }

        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            return RouterValues.get(engine, kind, blockX, blockZ);
        }
    }
}
