package com.mechanical.client;

import com.mechanical.magic.SpellParticles;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.ColorParticleOption;

/**
 * The spells' particles (magic.SpellParticles), full-bright and tinted, their size carried in the option's alpha.
 * <ul>
 * <li>Glow: a soft round light. Sent still, it is one frame of a bolt's body or a beam and is gone in a few ticks; sent
 * moving, it billows out, slows and fades, shrinking as it cools.</li>
 * <li>Spark: a four-pointed twinkle that drifts, sinks a little and winks out.</li>
 * <li>Shard: a splinter of ice that spins as it falls and bounces on the ground.</li>
 * </ul>
 */
public class SpellParticle extends SingleQuadParticle {
    private enum Kind { GLOW, SPARK, SHARD }

    /** The translucent particles' layer, but hiding nothing behind it (the weather's pipeline draws particles so). Clouds and rain drawn later cover it. */
    private static final Layer BLENDING = new Layer(true, net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_PARTICLES,
            net.minecraft.client.renderer.RenderPipelines.WEATHER, net.minecraft.client.renderer.RenderPipelines.OIT_PARTICLE);

    /** For a dense wall of glows low over the ground: the faint edge of one must not cut a hole in those behind it. */
    boolean blends;
    private final SpriteSet sprites;
    private final Kind kind;
    private final float size;
    private float spin;
    private final int phase;

    private SpellParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, ColorParticleOption option,
            SpriteSet sprites, Kind kind) {
        super(level, x, y, z, sprites.first());
        this.sprites = sprites;
        this.kind = kind;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        boolean still = xd == 0 && yd == 0 && zd == 0;
        float s = SpellParticles.size(option);
        float shade = 0.94F + random.nextFloat() * 0.06F;
        setColor(option.getRed() * shade, option.getGreen() * shade, option.getBlue() * shade);
        phase = random.nextInt(8);
        switch (kind) {
            case GLOW -> {
                size = 0.06F * s * (0.85F + random.nextFloat() * 0.3F);
                lifetime = still ? 3 + random.nextInt(2) : 8 + random.nextInt(8);
                hasPhysics = false;
                friction = 0.86F;
                spin = 0;
            }
            case SPARK -> {
                size = 0.045F * s * (0.7F + random.nextFloat() * 0.6F);
                lifetime = 10 + random.nextInt(10);
                hasPhysics = false;
                friction = 0.9F;
                gravity = 0.01F;
                spin = 0;
            }
            default -> {
                size = 0.05F * s * (0.7F + random.nextFloat() * 0.6F);
                lifetime = still ? 2 : 14 + random.nextInt(10);
                hasPhysics = !still;
                friction = 0.92F;
                gravity = still ? 0 : 0.05F;
                spin = (random.nextFloat() - 0.5F) * 0.5F;
                roll = random.nextFloat() * 6.28F;
                oRoll = roll;
            }
        }
        quadSize = size;
        setSize(0.05F, 0.05F);
        frame();
    }

    private void frame() {
        int n = kind == Kind.SPARK ? 4 : 2;
        int f = kind == Kind.SPARK ? (age + phase) / 3 % 4 : kind == Kind.GLOW ? Math.min(1, age * 2 / Math.max(1, lifetime)) : phase % 2;
        setSprite(sprites.get(f, n - 1));
    }

    @Override
    public void tick() {
        oRoll = roll;
        super.tick();
        if (removed) return;
        float t = age / (float) lifetime;
        roll += spin;
        if (kind == Kind.SHARD && onGround) spin *= 0.5F;
        switch (kind) {
            case GLOW -> {
                quadSize = size * (1 - 0.55F * t);
                setAlpha(Math.min(1, (1 - t) * 1.6F) * 0.9F);
            }
            case SPARK -> setAlpha(Math.min(1, (1 - t) * 2.5F));
            default -> setAlpha(Math.min(1, (1 - t) * 3));
        }
        frame();
    }

    @Override
    public Layer getLayer() {
        return blends ? BLENDING : Layer.TRANSLUCENT;
    }

    @Override
    public int getLightCoords(float partialTick) {
        return 15728880;
    }

    public static ParticleProvider<ColorParticleOption> glow(SpriteSet sprites) {
        return (type, level, x, y, z, a, b, c, random) -> new SpellParticle(level, x, y, z, a, b, c, type, sprites, Kind.GLOW);
    }

    public static ParticleProvider<ColorParticleOption> spark(SpriteSet sprites) {
        return (type, level, x, y, z, a, b, c, random) -> new SpellParticle(level, x, y, z, a, b, c, type, sprites, Kind.SPARK);
    }

    public static ParticleProvider<ColorParticleOption> shard(SpriteSet sprites) {
        return (type, level, x, y, z, a, b, c, random) -> new SpellParticle(level, x, y, z, a, b, c, type, sprites, Kind.SHARD);
    }
}
