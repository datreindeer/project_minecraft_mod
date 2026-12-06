package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * The player's own spawn point (TODO #35): after the skill points a new player picks where their road begins. Here (the world
 * spawn monument) or the nearest desert, snow or jungle, where a small monument in that land's colours is built, with a
 * Spawn Spirit. The choice is the player's respawn point (forced, and the fallback when a bed is gone) and cannot be undone.
 * Not built: coloured orbs and spirits (they stay light blue), ground protection round the small monuments.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class SpawnPoints {
    /** Stone, floor, accent, trim and light block of each monument. */
    public enum Theme {
        DESERT(Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.RED_SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.OCHRE_FROGLIGHT),
        SNOW(Blocks.QUARTZ_BRICKS, Blocks.SMOOTH_QUARTZ, Blocks.SNOW_BLOCK, Blocks.CHISELED_QUARTZ_BLOCK, Blocks.SEA_LANTERN),
        JUNGLE(Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.MOSS_BLOCK, Blocks.CHISELED_STONE_BRICKS, Blocks.VERDANT_FROGLIGHT);

        final Block stone, floor, accent, trim, light;

        Theme(Block stone, Block floor, Block accent, Block trim, Block light) {
            this.stone = stone;
            this.floor = floor;
            this.accent = accent;
            this.trim = trim;
            this.light = light;
        }
    }

    /** The player's chosen start, if they chose a land other than the world spawn. Survives death. */
    public static final Supplier<AttachmentType<BlockPos>> POINT = Mechanical.ATTACHMENTS.register("spawn_point", () -> AttachmentType
            .<BlockPos>builder(() -> BlockPos.ZERO).serialize(BlockPos.CODEC.fieldOf("pos")).copyOnDeath().build());

    static final int RADIUS = 3200;

    /** Loads the class so the attachment registers. */
    public static void init() {}

    // ------------------------------------------------------------------ finding the land

    static boolean is(Theme t, Holder<Biome> biome) {
        String path = biome.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
        return switch (t) {
            case DESERT -> biome.is(BiomeTags.IS_BADLANDS) || List.of("desert", "ochre_badlands", "scorched_barrens", "gypsum_flats").contains(path);
            case SNOW -> path.contains("snowy") || path.contains("frozen") || path.contains("ice") || path.contains("glacial") || path.equals("mammoth_steppe");
            case JUNGLE -> biome.is(BiomeTags.IS_JUNGLE);
        };
    }

    static final int STEP = 96;

    /** The biome on the ground at x, z as the world generator will make it (from the seed, no chunk is generated). */
    static Holder<Biome> surfaceBiome(ServerLevel level, int x, int z) {
        var gen = level.getChunkSource().getGenerator();
        int y = gen.getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
        return level.getBiome(new BlockPos(x, Math.max(y, level.getSeaLevel()), z));
    }

    /**
     * The search for the nearest desert, snow and jungle (flat dry ground in that biome on the surface): sample points in
     * rings {@value #STEP} apart round the player out to {@link #RADIUS}, a few per call, so the screen can open at once and fill in.
     * {@link #out} holds a site per theme once found.
     */
    public static final class Search {
        public final BlockPos[] out = new BlockPos[Theme.values().length];
        private final ServerLevel level;
        private final List<int[]> points = new ArrayList<>();
        private final int px, pz;
        private int next, left = out.length;

        public Search(ServerPlayer player) {
            level = (ServerLevel) player.level();
            px = player.getBlockX();
            pz = player.getBlockZ();
            int n = RADIUS / STEP;
            for (int dx = -n; dx <= n; dx++)
                for (int dz = -n; dz <= n; dz++) points.add(new int[] {dx, dz});
            points.sort(java.util.Comparator.comparingInt(a -> Math.max(Math.abs(a[0]), Math.abs(a[1]))));
        }

        public boolean finished() {
            return left == 0 || next >= points.size();
        }

        /** Works for up to {@code millis}; true when a site was found meanwhile. */
        public boolean advance(long millis) {
            long end = System.nanoTime() + millis * 1_000_000L;
            int before = left;
            while (!finished() && System.nanoTime() < end) {
                int[] d = points.get(next++);
                int x = px + d[0] * STEP, z = pz + d[1] * STEP;
                Holder<Biome> b = surfaceBiome(level, x, z);
                for (Theme t : Theme.values()) {
                    if (out[t.ordinal()] != null || !is(t, b)) continue;
                    // flat, dry ground in that biome close to the hit; none there: keep looking further out
                    out[t.ordinal()] = SpawnMonument.site(level, new BlockPos(x, 0, z), p -> is(t, surfaceBiome(level, p.getX(), p.getZ())));
                    if (out[t.ordinal()] != null) left--;
                }
            }
            return left < before;
        }
    }

    // ------------------------------------------------------------------ going there

    /** Builds the monument of theme {@code t} at {@code at}, moves the player onto it and makes it their respawn point. */
    public static void go(ServerPlayer player, int theme, BlockPos at) {
        ServerLevel level = (ServerLevel) player.level();
        BlockPos c = build(level, at.getX(), at.getZ(), Theme.values()[theme]);
        SpawnMonument.spawnSpirit(level, c);
        player.setData(POINT.get(), c);
        player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(), c, 180.0F, 0.0F), true), false);
        if (!(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) player.connection.teleport(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 180.0F, 0.0F);
    }

    /** Dying with no bed puts you back on your own monument, not at the world spawn. */
    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.isEndConquered() || !(event.getEntity() instanceof ServerPlayer p) || !p.hasData(POINT.get()) || !(p.level() instanceof ServerLevel level)) return;
        if (!SpawnMonument.isProtected(level, p.blockPosition())) return; // a bed or anchor took them elsewhere
        BlockPos c = p.getData(POINT.get());
        p.connection.teleport(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 180.0F, 0.0F);
    }

    // ------------------------------------------------------------------ the small monument

    private static void set(ServerLevel level, BlockPos p, Block b) {
        level.setBlock(p, b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /**
     * A 7 x 7 platform (light at the heart, an accent ring, floor, trimmed edge) with a pillar and light at each corner,
     * founded down to solid ground, the room above cleared. The spirit floats at its north edge. Returns the centre at the
     * feet of whoever stands there.
     */
    static BlockPos build(ServerLevel level, int x, int z, Theme t) {
        RandomSource r = RandomSource.create(BlockPos.asLong(x, 0, z) ^ 0x4D494E49L);
        List<Integer> heights = new ArrayList<>();
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) heights.add(Waystones.ground(level, x + dx, z + dz).getY());
        heights.sort(null);
        int col = Waystones.ground(level, x, z).getY(), water = col;
        while (!level.getFluidState(new BlockPos(x, water, z)).isEmpty() && water < col + 24) water++;
        int y0 = Math.max(heights.get(heights.size() / 2) + 1, water + 1);
        BlockPos c = new BlockPos(x, y0, z);

        // clear the room (trees too), then lay the platform and its foundation
        for (int dx = -6; dx <= 6; dx++)
            for (int dz = -6; dz <= 6; dz++) {
                boolean inside = Math.max(Math.abs(dx), Math.abs(dz)) <= 4;
                for (int y = y0 + 12; y >= y0 - 1; y--) {
                    BlockPos p = new BlockPos(x + dx, y, z + dz);
                    BlockState s = level.getBlockState(p);
                    if (!s.isAir() && (inside && y >= y0 || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES))) set(level, p, Blocks.AIR);
                }
                int ring = Math.max(Math.abs(dx), Math.abs(dz));
                if (ring > 3) continue;
                Block top = ring == 0 ? t.light : ring == 1 ? t.accent : ring == 2 ? t.floor : (r.nextInt(3) == 0 ? t.trim : t.stone);
                BlockPos p = new BlockPos(x + dx, y0 - 1, z + dz);
                set(level, p, top);
                BlockPos q = p.below();
                for (int i = 0; i < 30 && q.getY() > level.getMinY() && (!level.getBlockState(q).isSolid() || !level.getFluidState(q).isEmpty()); i++, q = q.below())
                    set(level, q, t.stone);
            }
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                BlockPos base = c.offset(sx * 3, 0, sz * 3);
                set(level, base.below(), t.trim);
                for (int i = 0; i < 3; i++) set(level, base.above(i), t.stone);
                set(level, base.above(3), t.trim);
                set(level, base.above(4), t.light);
            }
        return c;
    }

    private SpawnPoints() {}
}
