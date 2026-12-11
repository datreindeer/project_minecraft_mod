package com.mechanical.magic;

import static com.mechanical.Mechanical.PARTICLE_TYPES;

import java.util.function.Supplier;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * The spells' own particles (their alpha carries a size instead), tinted in the element's colour (client.SpellParticle): a soft glow (cores, beams, bursts;
 * velocity is its drift, and a glow sent with speed 0 holds still and fades fast), a twinkling spark, and an ice shard
 * that tumbles and falls.
 */
public final class SpellParticles {
    public static final Supplier<ParticleType<ColorParticleOption>> GLOW = type("spell_glow");
    public static final Supplier<ParticleType<ColorParticleOption>> SPARK = type("spell_spark");
    public static final Supplier<ParticleType<ColorParticleOption>> SHARD = type("spell_shard");

    public static void init() {}

    private static Supplier<ParticleType<ColorParticleOption>> type(String name) {
        return PARTICLE_TYPES.register(name, () -> new ParticleType<ColorParticleOption>(false) {
            @Override
            public MapCodec<ColorParticleOption> codec() {
                return ColorParticleOption.codec(this);
            }

            @Override
            public StreamCodec<? super RegistryFriendlyByteBuf, ColorParticleOption> streamCodec() {
                return ColorParticleOption.streamCodec(this);
            }
        });
    }

    /** A glow of this colour; {@code size} 1 is a mote, 4 a fist-sized core (sent in the colour's alpha, see {@link #size}). */
    public static ColorParticleOption glow(int rgb, float size) {
        return of(GLOW.get(), rgb, size);
    }

    public static ColorParticleOption spark(int rgb) {
        return of(SPARK.get(), rgb, 1);
    }

    public static ColorParticleOption shard(int rgb, float size) {
        return of(SHARD.get(), rgb, size);
    }

    private static ColorParticleOption of(ParticleType<ColorParticleOption> type, int rgb, float size) {
        return ColorParticleOption.create(type, Math.clamp(Math.round(size * 32), 1, 255) << 24 | (rgb & 0xFFFFFF));
    }

    /** The size a particle option carries (its alpha), 1/32 to about 8. */
    public static float size(ColorParticleOption option) {
        return option.getAlpha() * 255 / 32F;
    }

    private SpellParticles() {}
}
