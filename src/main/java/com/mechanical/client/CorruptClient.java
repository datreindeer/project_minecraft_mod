package com.mechanical.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.people.CorruptWatcher;
import com.mechanical.people.StoneWatchers;
import com.mechanical.worldgen.CorruptWaystones;
import com.mechanical.worldgen.Waystones;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The air round a Large Corrupt Waystone: it grows dark as you come near (the sky and fog turn to black blood, DarkNightsMixin
 * takes the daylight), dark magic spits out of the stone's cracks as crooked bolts, a pillar of it stands over the crown
 * and pieces of the stone hang in the air round it. {@link #bolt} also draws the Watchers' beams
 * (client.people.CorruptEntityClient).
 */
public final class CorruptClient {
    /** Full darkness within NEAR blocks of the stone, none beyond FAR. */
    private static final double NEAR = 18, FAR = 76;
    private static final Vector3fc SKY = new Vector3f(0.10F, 0.005F, 0.012F), FOG = new Vector3f(0.065F, 0.0F, 0.008F),
            LIGHT = new Vector3f(0.85F, 0.30F, 0.28F);
    private static final Identifier ROCK = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/block/corrupt_waystone_stone.png");

    /** The height of the beam over the stone: past the top of the world, as a beacon's. */
    private static final int SKY_BEAM = 512, SEGMENT = 16;
    private static double nearest = Double.MAX_VALUE;
    private static float strength;

    /** 0 = untouched, 1 = at the stone. */
    public static float darkness() {
        return strength * strength * (3 - 2 * strength);
    }

    /** Called with BloodMoonClient.addLayers (ClientLevel mixin). */
    public static void addLayers(EnvironmentAttributeSystem.Builder builder) {
        builder.addTimeBasedLayer(EnvironmentAttributes.SKY_COLOR, (c, tick) -> strength > 0 ? ARGB.srgbLerp(darkness() * 0.93F, c, SKY) : c);
        builder.addTimeBasedLayer(EnvironmentAttributes.FOG_COLOR, (c, tick) -> strength > 0 ? ARGB.srgbLerp(darkness() * 0.93F, c, FOG) : c);
        builder.addTimeBasedLayer(EnvironmentAttributes.SKY_LIGHT_COLOR, (c, tick) -> strength > 0 ? ARGB.srgbLerp(darkness() * 0.85F, c, LIGHT) : c);
        builder.addTimeBasedLayer(EnvironmentAttributes.STAR_BRIGHTNESS, (b, tick) -> b * (1 - darkness()));
    }

    /** Each tick of a loaded stone: how near it is, and what bleeds out of it. */
    private static void stoneTick(Level level, BlockPos anchor) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || CorruptWatcher.stable(level, anchor)) return; // a stable stone casts no darkness
        Vec3 c = CorruptWatcher.centre(anchor);
        double far = Math.hypot(mc.player.getX() - c.x, mc.player.getZ() - c.z) + Math.max(0, Math.abs(mc.player.getY() - c.y) - 24);
        nearest = Math.min(nearest, far);
        if (far > 112) return;
        RandomSource r = level.getRandom();
        for (int i = 0; i < 5; i++) { // jets out of the cracks, the middle of each face
            int side = r.nextInt(4);
            double dx = side == 0 ? 1 : side == 1 ? -1 : 0, dz = side == 2 ? 1 : side == 3 ? -1 : 0;
            double y = c.y + 0.5 + r.nextDouble() * 20.0, speed = 0.18 + r.nextDouble() * 0.28;
            for (int k = 0; k < 4; k++)
                level.addParticle(StoneWatchers.mote(r.nextInt(3) == 0 ? CorruptWatcher.BLACK : CorruptWatcher.RED), c.x + dx * 2.05, y, c.z + dz * 2.05,
                        dx * speed + r.nextGaussian() * 0.03, r.nextGaussian() * 0.04 + 0.03, dz * speed + r.nextGaussian() * 0.03);
        }
        if (r.nextInt(2) == 0)
            level.addParticle(StoneWatchers.orbit(r.nextBoolean() ? CorruptWatcher.BLACK : CorruptWatcher.RED), c.x, c.y + r.nextDouble() * 22, c.z,
                    3.2 + r.nextDouble() * 2.6, 0.03, r.nextDouble() * Math.PI * 2);
        // embers and black smoke rising off the burnt ground
        double a = r.nextDouble() * Math.PI * 2, d = 4 + r.nextDouble() * 16;
        level.addParticle(StoneWatchers.mote(CorruptWatcher.RED), c.x + Math.cos(a) * d, c.y + 0.1, c.z + Math.sin(a) * d, 0, 0.02 + r.nextDouble() * 0.03, 0);
        if (r.nextInt(3) == 0) level.addParticle(ParticleTypes.LARGE_SMOKE, c.x + r.nextGaussian() * 0.5, c.y + 24, c.z + r.nextGaussian() * 0.8, 0, 0.05, 0);
        if (r.nextInt(70) == 0) level.playLocalSound(anchor, SoundEvents.WARDEN_HEARTBEAT, SoundSource.BLOCKS, 1.4F, 0.6F, false);
        if (r.nextInt(110) == 0) level.playLocalSound(anchor, SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, 0.7F, 0.45F, false);
        if (r.nextInt(45) == 0) level.playLocalSound(anchor, SoundEvents.RESPAWN_ANCHOR_AMBIENT, SoundSource.BLOCKS, 1.0F, 0.6F, false);
    }

    // ------------------------------------------------------------------ drawing

    private static float rand(long seed, int n) {
        long v = (seed * 31 + n) * 0x9E3779B97F4A7C15L;
        v ^= v >>> 29;
        v *= 0xBF58476D1CE4E5B9L;
        return ((v >>> 40) & 0xFFFF) / 65535.0F;
    }

    /** A crooked bolt of the stone's dark magic: a black core in a red sheath. */
    public static void bolt(PoseStack pose, SubmitNodeCollector collector, Vec3 from, Vec3 to, float jitter, long seed, float width, float time) {
        bolt(pose, collector, from, to, jitter, seed, width, time, 1, CorruptWatcher.BLACK, CorruptWatcher.RED);
    }

    /** The end of a Watcher's beam that the stone has taken back: hotter and thicker than its own bolts, to read against it. */
    private static final int PUSH_CORE = 0xFF6A3C, PUSH_SHEATH = 0xFF1408;
    private static final float PUSH_WIDTH = 1.5F;

    /**
     * A crooked bolt from {@code from} to {@code to} (in the pose's space), the kinks (up to {@code jitter} off the line,
     * none at the ends) jumping every third tick. A {@code core} in a {@code sheath} as far as {@code meet} (0 to 1)
     * along it; past that the stone's red.
     */
    public static void bolt(PoseStack pose, SubmitNodeCollector collector, Vec3 from, Vec3 to, float jitter, long seed, float width, float time,
            float meet, int core, int sheath) {
        double length = from.distanceTo(to);
        int steps = Math.max(2, (int) (length / 0.55));
        long beat = seed * 131 + (long) (time / 3);
        Vec3 last = from;
        float before = 0;
        for (int i = 1; i <= steps; i++) {
            float k = (float) i / steps, taper = Mth.sin(k * Mth.PI) * jitter;
            Vec3 next = from.lerp(to, k).add((rand(beat, i * 3) - 0.5) * 2 * taper, (rand(beat, i * 3 + 1) - 0.5) * 2 * taper,
                    (rand(beat, i * 3 + 2) - 0.5) * 2 * taper);
            if (before < meet && k > meet) { // the kink the two colours meet in is cut exactly there
                Vec3 cut = last.lerp(next, (meet - before) / (k - before));
                segment(pose, collector, last, cut, width, time, core, sheath);
                segment(pose, collector, cut, next, width * PUSH_WIDTH, time, PUSH_CORE, PUSH_SHEATH);
                clash(pose, collector, cut, beat, width, time, core, sheath);
            } else if (k <= meet) segment(pose, collector, last, next, width, time, core, sheath);
            else if (meet < 1) segment(pose, collector, last, next, width * PUSH_WIDTH, time, PUSH_CORE, PUSH_SHEATH);
            last = next;
            before = k;
        }
    }

    /** Short sparks of both colours spraying from where they push against each other. */
    private static void clash(PoseStack pose, SubmitNodeCollector collector, Vec3 at, long beat, float width, float time, int core, int sheath) {
        for (int i = 0; i < 6; i++) {
            Vec3 way = new Vec3(rand(beat, 900 + i * 3) - 0.5, rand(beat, 901 + i * 3) - 0.5, rand(beat, 902 + i * 3) - 0.5).normalize()
                    .scale(0.25 + 0.45 * rand(beat, 940 + i));
            boolean mine = i % 2 == 0;
            segment(pose, collector, at, at.add(way), width * 0.55F, time, mine ? core : PUSH_CORE, mine ? sheath : PUSH_SHEATH);
        }
    }

    private static void segment(PoseStack pose, SubmitNodeCollector collector, Vec3 a, Vec3 b, float width, float time, int core, int sheath) {
        Vec3 way = b.subtract(a);
        float length = (float) way.length();
        if (length < 1.0E-3F) return;
        Vec3 dir = way.normalize();
        pose.pushPose();
        pose.translate(a.x, a.y, a.z);
        pose.rotate(new Quaternionf().rotationTo(0, 1, 0, (float) dir.x, (float) dir.y, (float) dir.z));
        float scroll = -Mth.frac(time * 0.07F);
        PylonBeamRenderer.tube(pose, collector, false, width * 0.42F, length, scroll, ARGB.color(255, core));
        PylonBeamRenderer.tube(pose, collector, true, width, length, scroll, ARGB.color(125, sheath));
        pose.popPose();
    }

    /** A lump of the stone, {@code r} across and {@code h} tall, round the pose's origin. */
    private static void rock(PoseStack pose, SubmitNodeCollector collector, float r, float h, int light) {
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(ROCK), (last, buffer) -> {
            // an eight-faced shard: a point above and below a lopsided square
            float[][] ring = {{-r, 0, -r * 0.6F}, {r * 0.7F, h * 0.12F, -r}, {r, -h * 0.08F, r * 0.7F}, {-r * 0.6F, h * 0.05F, r}};
            for (int tip = -1; tip <= 1; tip += 2)
                for (int i = 0; i < 4; i++) {
                    float[] p = ring[tip > 0 ? i : (i + 1) % 4], q = ring[tip > 0 ? (i + 1) % 4 : i];
                    float[][] quad = {{0, tip * h * 0.5F, 0}, q, p, {0, tip * h * 0.5F, 0}};
                    Vector3f n = new Vector3f(q[0] - quad[0][0], q[1] - quad[0][1], q[2] - quad[0][2])
                            .cross(p[0] - quad[0][0], p[1] - quad[0][1], p[2] - quad[0][2]).normalize();
                    float[][] uv = {{0.3F, 0}, {0.6F, 0.6F}, {0, 0.6F}, {0.3F, 0}};
                    for (int v = 0; v < 4; v++)
                        buffer.addVertex(last, quad[v][0], quad[v][1], quad[v][2]).setColor(-1).setUv(uv[v][0], uv[v][1])
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, n.x(), n.y(), n.z());
                }
        });
    }

    public static final class StoneRenderer implements BlockEntityRenderer<CorruptWaystones.StoneEntity, StoneRenderer.State> {
        private static final Identifier OUTER = circleArt("outer"), INNER = circleArt("inner"), BAND = circleArt("band");

        private static Identifier circleArt(String name) {
            return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/corrupt_circle_" + name + ".png");
        }

        public static class State extends BlockEntityRenderState {
            boolean stable;
            /** From the stone's middle: each standing obelisk's crystal, or null where there is none. */
            final Vec3[] feeds = new Vec3[CorruptWaystones.PYLONS];
            final int[] colours = new int[CorruptWaystones.PYLONS];
            float time, far;
            long seed;
        }

        public StoneRenderer(BlockEntityRendererProvider.Context context) {}

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public void extractRenderState(CorruptWaystones.StoneEntity stone, State state, float partialTicks, Vec3 camera,
                ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
            BlockEntityRenderer.super.extractRenderState(stone, state, partialTicks, camera, breakProgress);
            state.time = (stone.getLevel() == null ? 0 : stone.getLevel().getGameTime() % 24000) + partialTicks;
            state.seed = stone.getBlockPos().asLong();
            state.stable = stone.getLevel() != null && CorruptWatcher.stable(stone.getLevel(), stone.getBlockPos());
            state.far = (float) Math.hypot(stone.getBlockPos().getX() - camera.x, stone.getBlockPos().getZ() - camera.z);
            Vec3 middle = CorruptWaystones.StoneEntity.middle(stone.getBlockPos());
            for (int k = 0; k < CorruptWaystones.PYLONS; k++) {
                BlockPos at = CorruptWaystones.crystal(stone.getBlockPos(), k);
                var crystal = stone.getLevel() == null ? null : stone.getLevel().getBlockState(at);
                boolean standing = crystal != null && crystal.is(CorruptWaystones.CRYSTAL.get());
                if (standing) state.colours[k] = crystal.getValue(Waystones.LOOK).glow;
                state.feeds[k] = standing ? Vec3.atCenterOf(at).add(0, 0.4, 0).subtract(middle) : null;
            }
        }

        @Override
        public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            if (state.stable) return; // the red circles and shards are gone with the corruption
            pose.pushPose();
            pose.translate(CorruptWaystones.WIDTH / 2.0, 0, CorruptWaystones.WIDTH / 2.0); // the stone's middle
            float time = state.time, throb = 0.82F + 0.18F * Mth.sin(time * 0.09F);
            // the great circles: two turning against each other on the flags, one on the dais, two hanging round the stone
            circle(pose, collector, OUTER, 13.0F, -0.96F, time * 0.0035F, throb);
            circle(pose, collector, INNER, 9.2F, -0.93F, -time * 0.006F, 1.64F - throb);
            circle(pose, collector, BAND, 4.5F, 0.03F, time * 0.011F, throb);
            circle(pose, collector, BAND, 5.6F, 10.5F + Mth.sin(time * 0.03F) * 0.5F, -time * 0.014F, 1.64F - throb);
            circle(pose, collector, BAND, 4.8F, 19.0F + Mth.sin(time * 0.03F + 2) * 0.5F, time * 0.019F, throb);
            circle(pose, collector, INNER, 8.0F, 31.0F + Mth.sin(time * 0.02F) * 0.6F, time * 0.008F, 0.9F);
            // wild bolts: each of fourteen lives 9 ticks out of every 16, from a new spot every time
            for (int k = 0; k < 14; k++) {
                float shifted = time + k * 37.3F;
                long window = (long) (shifted / 16);
                if (shifted % 16 > 9) continue;
                long s = state.seed + window * 53 + k * 7919;
                double a = rand(s, 1) * Math.PI * 2, y = 1.0 + rand(s, 2) * 21.0, reach = 3.0 + rand(s, 3) * 5.5;
                double skin = 2.1 - Math.max(0, y - 6) * 0.03;
                Vec3 from = new Vec3(Math.cos(a) * skin, y, Math.sin(a) * skin);
                Vec3 to = new Vec3(Math.cos(a) * (skin + reach), y + (rand(s, 4) - 0.35) * 6.0, Math.sin(a) * (skin + reach));
                bolt(pose, collector, from, to, 0.8F, s, 0.11F, time);
            }
            // the pillar over the crown: four bolts winding up into the sky
            for (int k = 0; k < 4; k++) {
                double a = time * 0.04 + k * Math.PI / 2;
                Vec3 foot = new Vec3(Math.cos(a) * 0.8, 25.0, Math.sin(a) * 0.8);
                Vec3 knee = new Vec3(Math.cos(a + 1.6) * 1.9, 46 + k * 3, Math.sin(a + 1.6) * 1.9);
                bolt(pose, collector, foot, knee, 1.0F, state.seed + k, 0.24F - k * 0.03F, time);
                bolt(pose, collector, knee, new Vec3(Math.cos(a + 3.2) * 1.2, 90 + k * 12, Math.sin(a + 3.2) * 1.2), 1.4F,
                        state.seed + k + 9, 0.18F - k * 0.025F, time);
            }
            // straight out of the crown to the top of the world, like a beacon: black in a red sheath, wider the further
            // off you stand so that it never thins away to nothing
            float wide = Math.max(2.6F, state.far / 64.0F), run = -Mth.frac(time * 0.04F);
            pose.pushPose();
            pose.translate(0, 25.0, 0);
            pose.rotate(new Quaternionf().rotationY(time * 0.03F));
            // in short lengths: fog is reckoned at the corners, so one face reaching far up would fade all the way down
            for (int up = 0; up < SKY_BEAM; up += SEGMENT) {
                PylonBeamRenderer.tube(pose, collector, false, 0.34F * wide * throb, SEGMENT, run + up, ARGB.color(255, CorruptWatcher.BLACK));
                PylonBeamRenderer.tube(pose, collector, true, 0.62F * wide * throb, SEGMENT, run + up, ARGB.color(150, CorruptWatcher.RED));
                PylonBeamRenderer.tube(pose, collector, true, 1.15F * wide, SEGMENT, run * 0.5F + up, ARGB.color(55, CorruptWatcher.RED));
                pose.translate(0, SEGMENT, 0);
            }
            pose.popPose();
            // each obelisk's crystal pushes at the stone, and the stone pushes back as against the Watchers
            for (int k = 0; k < CorruptWaystones.PYLONS; k++) {
                if (state.feeds[k] == null) continue;
                Vec3 from = state.feeds[k];
                bolt(pose, collector, from, CorruptWatcher.onFace(from, 18.0), 0.2F, state.seed + 100 + k, 0.085F, time,
                        CorruptWatcher.tug(k + 8, time), CorruptWatcher.pale(state.colours[k]), state.colours[k]); // seats 8 up: not in step with the ring
            }
            // pieces of the stone torn loose, circling it and bobbing: great ones high round the crown
            for (int k = 0; k < 40; k++) {
                double a = rand(state.seed, k) * Math.PI * 2 + time * (0.003 + 0.005 * rand(state.seed, k + 50)) * (k % 2 == 0 ? 1 : -1);
                boolean high = k < 14;
                double r = (high ? 2.5 : 3.4) + rand(state.seed, k + 100) * (high ? 5.0 : 3.6);
                double y = high ? 24.0 + rand(state.seed, k + 150) * 11.0 : 1.5 + rand(state.seed, k + 150) * 20.0;
                float size = k < 6 ? 0.65F + 0.4F * rand(state.seed, k + 200) : 0.16F + 0.34F * rand(state.seed, k + 200);
                pose.pushPose();
                pose.translate(Math.cos(a) * r, y + Math.sin(time * 0.035 + k * 1.7) * 0.4, Math.sin(a) * r);
                pose.rotate(new Quaternionf().rotationXYZ(time * 0.008F + k, time * 0.013F + k * 2, 0.4F * k));
                rock(pose, collector, size, size * 3.2F, state.lightCoords);
                pose.popPose();
            }
            pose.popPose();
        }

        /** A ritual circle lying flat at height {@code y}, turned by {@code turn} radians, burning at {@code glow}. */
        private static void circle(PoseStack pose, SubmitNodeCollector collector, Identifier art, float radius, float y, float turn, float glow) {
            pose.pushPose();
            pose.translate(0, y, 0);
            pose.rotate(new Quaternionf().rotationY(turn));
            int v = Mth.clamp((int) (glow * 255), 0, 255);
            collector.submitCustomGeometry(pose, RenderTypes.eyes(art), (last, buffer) -> {
                float[][] corners = {{-1, -1, 0, 0}, {-1, 1, 0, 1}, {1, 1, 1, 1}, {1, -1, 1, 0}};
                for (int side = 0; side < 2; side++) // seen from above and from below
                    for (int i = 0; i < 4; i++) {
                        float[] c = corners[side == 0 ? i : 3 - i];
                        buffer.addVertex(last, c[0] * radius, 0, c[1] * radius).setColor(ARGB.color(255, v, v, v)).setUv(c[2], c[3])
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880).setNormal(last, 0, side == 0 ? 1 : -1, 0);
                    }
            });
            pose.popPose();
        }

        @Override
        public AABB getRenderBoundingBox(CorruptWaystones.StoneEntity stone) {
            return new AABB(stone.getBlockPos()).inflate(24, 2, 24).expandTowards(0, SKY_BEAM, 0);
        }

        @Override
        public boolean shouldRenderOffScreen() {
            return true;
        }

        /** As far as the world is drawn, however far below the stone you are: only the distance over the ground counts. */
        @Override
        public int getViewDistance() {
            return Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
        }

        @Override
        public boolean shouldRender(CorruptWaystones.StoneEntity stone, Vec3 camera) {
            return Vec3.atCenterOf(stone.getBlockPos()).multiply(1, 0, 1).closerThan(camera.multiply(1, 0, 1), getViewDistance());
        }
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Events {
        @SubscribeEvent
        static void register(EntityRenderersEvent.RegisterRenderers event) {
            CorruptWaystones.clientTick = CorruptClient::stoneTick;
            event.registerBlockEntityRenderer(CorruptWaystones.STONE_ENTITY.get(), StoneRenderer::new);
        }

        @SubscribeEvent
        static void tick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                strength = 0;
                nearest = Double.MAX_VALUE;
                return;
            }
            if (mc.isPaused()) return;
            float target = (float) Mth.clamp((FAR - nearest) / (FAR - NEAR), 0, 1);
            strength = Mth.approach(strength, target, 0.012F);
            nearest = Double.MAX_VALUE;
        }
    }

    private CorruptClient() {}
}
