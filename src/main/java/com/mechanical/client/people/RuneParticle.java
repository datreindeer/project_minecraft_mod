package com.mechanical.client.people;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.ColorParticleOption;

/**
 * The rune sparks of the waystones and their Watchers (people.StoneWatchers): a full-bright, tinted star that twinkles
 * through its frames and fades. A mote drifts the way it was sent; an orbiter circles its birthplace and winds inward as
 * it climbs.
 */
public class RuneParticle extends SingleQuadParticle {
    private final SpriteSet sprites;
    private final int phase;
    private final boolean orbit;
    private final double cx, cz, radius, rise;
    private double angle;

    private RuneParticle(ClientLevel level, double x, double y, double z, double a, double b, double c, ColorParticleOption colour,
            SpriteSet sprites, boolean orbit) {
        super(level, x, y, z, sprites.first());
        this.sprites = sprites;
        this.orbit = orbit;
        cx = x;
        cz = z;
        radius = orbit ? a : 0;
        rise = orbit ? b : 0;
        angle = orbit ? c : 0;
        if (orbit) {
            setPos(x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius);
            xo = this.x;
            zo = this.z;
        } else {
            xd = a;
            yd = b;
            zd = c;
        }
        hasPhysics = false;
        phase = random.nextInt(12);
        lifetime = (orbit ? 30 : 22) + random.nextInt(14);
        quadSize = 0.055F + random.nextFloat() * 0.055F;
        // some sparks burn nearly white, the rest in the stone's own colour
        // dark magic (deep red, black) never burns white
        float white = random.nextInt(4) == 0 && colour.getRed() + colour.getGreen() + colour.getBlue() > 1.3F ? 0.6F : 0.0F;
        setColor(colour.getRed() + (1 - colour.getRed()) * white, colour.getGreen() + (1 - colour.getGreen()) * white,
                colour.getBlue() + (1 - colour.getBlue()) * white);
        setSprite(sprites.get(phase / 3, 3));
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (++age >= lifetime) {
            remove();
            return;
        }
        if (orbit) {
            angle += 0.17;
            double r = radius * (1.0 - 0.55 * age / lifetime);
            setPos(cx + Math.cos(angle) * r, y + rise, cz + Math.sin(angle) * r);
        } else {
            setPos(x + xd, y + yd, z + zd);
            xd *= 0.92;
            yd = yd * 0.92 + 0.0012;
            zd *= 0.92;
        }
        setSprite(sprites.get((age + phase) / 3 % 4, 3));
        float left = 1.0F - (float) age / lifetime;
        setAlpha(Math.min(1.0F, left * 2.2F));
    }

    @Override
    public Layer getLayer() {
        return Layer.TRANSLUCENT;
    }

    @Override
    public int getLightCoords(float partialTick) {
        return 15728880;
    }

    public static ParticleProvider<ColorParticleOption> mote(SpriteSet sprites) {
        return (type, level, x, y, z, a, b, c, random) -> new RuneParticle(level, x, y, z, a, b, c, type, sprites, false);
    }

    public static ParticleProvider<ColorParticleOption> orbit(SpriteSet sprites) {
        return (type, level, x, y, z, a, b, c, random) -> new RuneParticle(level, x, y, z, a, b, c, type, sprites, true);
    }
}
