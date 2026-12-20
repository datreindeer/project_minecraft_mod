package com.mechanical.client;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.magic.SpellParticles;
import com.mechanical.worldgen.fun.GlowingMarsh;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GrassColor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/**
 * The Glowing Marsh at night: fireflies, and will-o'-wisps over the deep water that drift away, always out over the pools,
 * as you come near, and go out if you reach them. Also the Glow Sedge's seasonal tint.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class GlowingMarshClient {
    private static final int MAX_WISPS = 5;
    private static final List<Wisp> WISPS = new ArrayList<>();
    private static int ticks;

    @SubscribeEvent
    static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(GlowingMarsh.WISP.get(), sprites -> (type, level, x, y, z, a, b, c, random) -> new Wisp(level, x, y, z, sprites.get(random)));
    }

    @SubscribeEvent
    static void registerTints(RegisterColorHandlersEvent.BlockTintSources event) {
        event.register(List.of(new BlockTintSource() {
            @Override
            public int color(BlockState state) {
                return GrassColor.getDefaultColor();
            }

            @Override
            public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
                return level.getBlockTint(pos, SeasonalFoliage.GRASS);
            }
        }), GlowingMarsh.SEDGE.get());
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null || mc.isPaused() || ++ticks % 4 != 0) return;
        WISPS.removeIf(w -> !w.isAlive() || w.world() != level);
        if (!level.isDarkOutside() || !level.getBiome(player.blockPosition()).is(GlowingMarsh.BIOME)) return;
        RandomSource random = player.getRandom();
        int fx = player.getBlockX() + random.nextInt(29) - 14, fz = player.getBlockZ() + random.nextInt(29) - 14;
        level.addParticle(ParticleTypes.FIREFLY, fx + random.nextDouble(), level.getHeight(Heightmap.Types.MOTION_BLOCKING, fx, fz) + random.nextDouble() * 2.5,
                fz + random.nextDouble(), 0, 0, 0);
        if (ticks % 20 != 0 || WISPS.size() >= MAX_WISPS) return;
        double angle = random.nextDouble() * Math.PI * 2, dist = 12 + random.nextDouble() * 18;
        int x = Mth.floor(player.getX() + Math.cos(angle) * dist), z = Mth.floor(player.getZ() + Math.sin(angle) * dist);
        BlockPos water = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
        // lily pads make the surface one block higher
        if (!GlowingMarsh.deepWater(level, water) && !GlowingMarsh.deepWater(level, water = water.below())) return;
        for (Wisp other : WISPS) if (other.distanceSq(x + 0.5, z + 0.5) < 64) return;
        var particle = mc.particleEngine.createParticle(GlowingMarsh.WISP.get(), x + 0.5, water.getY() + 2.2, z + 0.5, 0, 0, 0);
        if (particle instanceof Wisp wisp) WISPS.add(wisp);
    }

    private static final class Wisp extends SingleQuadParticle {
        private final double height;
        private final float phase;

        Wisp(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
            super(level, x, y, z, sprite);
            height = y;
            phase = random.nextFloat() * 6.28F;
            lifetime = 600 + random.nextInt(600);
            hasPhysics = false;
            alpha = 0;
            quadSize = 0.3F;
        }

        ClientLevel world() {
            return level;
        }

        double distanceSq(double px, double pz) {
            return (x - px) * (x - px) + (z - pz) * (z - pz);
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            LocalPlayer player = Minecraft.getInstance().player;
            if (age++ >= lifetime || player == null) {
                remove();
                return;
            }
            if (!level.isDarkOutside()) lifetime = Math.min(lifetime, age + 40);
            double dx = x - player.getX(), dz = z - player.getZ(), near = Math.sqrt(dx * dx + dz * dz);
            if (near < 2.5) { // caught: it goes out with a little chime
                level.playLocalSound(x, y, z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 0.6F, 0.6F, false);
                remove();
                return;
            }
            double vx = 0, vz = 0;
            if (near < 9) { // lure: away from the player, but only out over water
                double away = Math.atan2(dz, dx);
                for (double turn : new double[] {0, 0.8, -0.8, 1.6, -1.6}) {
                    double cx = Math.cos(away + turn), cz = Math.sin(away + turn);
                    BlockPos ahead = BlockPos.containing(x + cx, height - 2, z + cz);
                    if (level.getFluidState(ahead).is(FluidTags.WATER) || level.getFluidState(ahead.below()).is(FluidTags.WATER)) {
                        vx = cx * 0.09;
                        vz = cz * 0.09;
                        break;
                    }
                }
            }
            x += vx + Math.sin(age * 0.031 + phase) * 0.008;
            z += vz + Math.cos(age * 0.043 + phase) * 0.008;
            y = height + Math.sin(age * 0.07 + phase) * 0.35;
            float fade = Math.min(1, Math.min(age, lifetime - age) / 30F);
            alpha = fade * (0.8F + 0.2F * Mth.sin(age * 0.23F + phase));
            quadSize = 0.3F + 0.05F * Mth.sin(age * 0.17F);
            if (age % 5 == 0 && fade > 0.5F)
                level.addParticle(SpellParticles.glow(0x8CFFD8, 0.7F), x, y - 0.1, z, (random.nextFloat() - 0.5) * 0.02, -0.01, (random.nextFloat() - 0.5) * 0.02);
        }

        @Override
        public Layer getLayer() {
            return Layer.TRANSLUCENT;
        }

        @Override
        public int getLightCoords(float partialTick) {
            return 15728880;
        }
    }

    private GlowingMarshClient() {}
}
