package com.mechanical.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * One chunk of a Stone Spike (SpellVisuals): a still, upright square of the rock's own texture. A spike is a column of them,
 * wide at the foot and narrowing to a point, so from any side it reads as a stepped stone spike. It shoots up out of the
 * ground ({@link #RISE} ticks), holds and sinks back in, the ground hiding what is below it.
 */
final class SpikeChip extends TerrainParticle {
    static final int RISE = 3, HOLD = 16, SINK = 6;

    private final double top;
    private final double drop;
    private final int delay;

    private SpikeChip(ClientLevel level, Vec3 at, BlockState rock, float size, double drop, int delay, float shade) {
        super(level, at.x, at.y, at.z, 0, 0, 0, rock);
        this.top = at.y;
        this.drop = drop;
        this.delay = delay;
        gravity = 0;
        hasPhysics = false;
        xd = yd = zd = 0;
        quadSize = size;
        rCol *= shade / 0.6F;
        gCol *= shade / 0.6F;
        bCol *= shade / 0.6F;
        lifetime = delay + RISE + HOLD + SINK;
        setPos(at.x, height(0), at.z);
        yo = y;
    }

    /** A spike from {@code base} up {@code height} blocks, its foot {@code width} wide, leaning {@code leanX, leanZ} per block up. */
    static void spike(Minecraft mc, ClientLevel level, BlockState rock, Vec3 base, double leanX, double leanZ, double height, double width, int delay) {
        double step = 0.15;
        int layers = (int) (height / step);
        for (int k = 0; k <= layers; k++) {
            double h = k * step, t = h / height;
            float size = (float) (width / 2 * (1 - t) + 0.03);
            float shade = (float) (0.62 + 0.33 * t); // dark at the foot, lit toward the point
            Vec3 at = base.add(leanX * h, h, leanZ * h);
            mc.particleEngine.add(new SpikeChip(level, at, rock, size, height + 0.3, delay, shade));
            if (t < 0.45 && k % 2 == 0) { // chunky shoulders low on the spike
                double off = width * 0.3 * (1 - t);
                for (int s = -1; s <= 1; s += 2)
                    mc.particleEngine.add(new SpikeChip(level, at.add(s * off * (k % 4 == 0 ? 1 : 0.6), -0.05, s * off * (k % 4 == 0 ? 0.6 : 1)), rock,
                            size * 0.7F, height + 0.3, delay, shade * 0.95F));
            }
        }
    }

    private double height(int age) {
        double grow = Math.clamp((age - delay) / (double) RISE, 0, 1);
        grow = 1 - (1 - grow) * (1 - grow);
        double sink = Math.clamp((age - delay - RISE - HOLD) / (double) SINK, 0, 1);
        return top - drop * (1 - grow) - drop * sink * sink;
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        setPos(x, height(age), z);
    }

    /** Lit as where it stands at full height: rising out of the ground it would otherwise take the ground's darkness. */
    @Override
    protected int getLightCoords(float partial) {
        BlockPos pos = BlockPos.containing(x, top + 0.1, z);
        return level.hasChunkAt(pos) ? LightCoordsUtil.getLightCoords(level, pos) : 15728640;
    }

    @Override
    public FacingCameraMode getFacingCameraMode() {
        return FacingCameraMode.LOOKAT_Y;
    }
}
