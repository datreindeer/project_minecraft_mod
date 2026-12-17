package com.mechanical.village;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.mechanical.Mechanical;

import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;

/**
 * Dev only: with the environment variable MECHANICAL_TOWNPREVIEW set to names out of {@link #PLANS} (comma between), the
 * server writes each plan's blocks to preview_NAME.json in the game directory as soon as the mod is loaded, and quits
 * before any world is opened. scripts/build_preview.py draws them.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class TownPreview {
    /** Every plan stands at 0,0,0 with its front (north, -z) as drawn. */
    static final Map<String, Consumer<Medieval>> PLANS = new LinkedHashMap<>();

    static {
        PLANS.put("church", Medieval::parishChurch);
        PLANS.put("wall_gate", m -> TownWallPreview.piece(m, 0, -350, 56));
        PLANS.put("wall_hill", m -> TownWallPreview.piece(m, -245, -252, 62));
        PLANS.put("wall_brook", m -> TownWallPreview.piece(m, 140, -320, 40));
        PLANS.put("wall_check", TownWallPreview::check);
        PLANS.put("windmill", m -> TownFarms.windmill(m, 1));
        PLANS.put("watermill", m -> TownFarms.watermill(m, 1, false));
        PLANS.put("sawmill", m -> TownFarms.watermill(m, 1, true));
        PLANS.put("barn", m -> TownFarms.barn(m, 1));
        PLANS.put("cowhouse", m -> TownFarms.cowhouse(m, 1));
        PLANS.put("henhouse", m -> TownFarms.henhouse(m, 1));
        PLANS.put("sheepfold", m -> TownFarms.sheepfold(m, 1));
        PLANS.put("farmhouse0", m -> TownFarms.farmhouse(m, 1, 0));
        PLANS.put("farmhouse1", m -> TownFarms.farmhouse(m, 2, 1));
        PLANS.put("farmhouse2", m -> TownFarms.farmhouse(m, 3, 2));
        PLANS.put("mine", m -> TownFarms.mineHead(m, 1));
        PLANS.put("charcoal", m -> TownFarms.charcoal(m, 1));
        PLANS.put("woodcutters", m -> TownFarms.woodcutters(m, 1));
        PLANS.put("fishhut", m -> TownFarms.fishHut(m, 1));
        PLANS.put("beeyard", m -> TownFarms.beeYard(m, 1));
        PLANS.put("stonecircle", m -> TownFarms.stoneCircle(m, 1));
        PLANS.put("guild_magic", m -> TownWorks.guild(m, 0, 1));
        PLANS.put("guild_archery", m -> TownWorks.guild(m, 1, 2));
        PLANS.put("guild_melee", m -> TownWorks.guild(m, 2, 3));
        PLANS.put("mage_tower", m -> TownWorks.mageTower(m, 1));
        PLANS.put("smithy", m -> TownWorks.smithy(m, 1));
        PLANS.put("tannery", m -> TownWorks.tannery(m, 1));
        PLANS.put("weavers", m -> TownWorks.weavers(m, 1));
        PLANS.put("potter", m -> TownWorks.potter(m, 1));
        PLANS.put("carpenter", m -> TownWorks.carpenter(m, 1));
        PLANS.put("bathhouse", m -> TownWorks.bathhouse(m, 1));
        PLANS.put("castle", m -> TownCastle.build(m, 1));
    }

    private TownPreview() {}

    @SubscribeEvent
    static void onLoaded(FMLLoadCompleteEvent event) {
        String want = System.getenv("MECHANICAL_TOWNPREVIEW");
        if (want == null) return;
        event.enqueueWork(() -> {
            int failed = 0;
            for (String name : want.split(",")) try {
                if (name.startsWith("land")) { // "land:<world seed>": the first town land of that world, whole
                    land(Long.parseLong(name.substring(5)));
                    continue;
                }
                Medieval m = new Medieval();
                long start = System.nanoTime();
                PLANS.get(name).accept(m.at(BlockPos.ZERO, Rotation.NONE));
                unreached(m, name);
                Mechanical.LOGGER.info("Town preview {}: drawn in {} ms", name, (System.nanoTime() - start) / 1_000_000);
                Mechanical.LOGGER.info("Town preview {}: not reached on foot {}", name, lost(m));
                write(Path.of("preview_" + name + ".json"), m.blocks);
                Mechanical.LOGGER.info("Town preview {}: {} blocks, posts nobody can walk to from the street: {}", name, m.blocks.size(), lost(m));
            } catch (RuntimeException | IOException e) {
                Mechanical.LOGGER.error("Town preview {} failed", name, e);
                failed++;
            }
            Runtime.getRuntime().halt(failed);
        });
    }

    /** A whole town land: preview_land.json (its top blocks and buildings) and preview_land.png, a map. */
    private static void land(long seed) throws IOException {
        var engine = com.mechanical.worldgen.region.RegionEngine.of(com.mechanical.worldgen.region.RegionCheck.engineSeed(seed));
        long t0 = System.nanoTime();
        var sites = engine.towns().within(-10000, -10000, 10000, 10000);
        Mechanical.LOGGER.info("Town preview: {} towns within 10 000 blocks of seed {} in {} ms: {}", sites.size(), seed, (System.nanoTime() - t0) / 1_000_000, sites);
        TownLand t = TownLands.plan(engine, sites.getFirst());
        int n = TownLand.N, r = TownLand.R;
        var img = new java.awt.image.BufferedImage(n * 2, n * 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
        int[] colours = {0x7a9a5a, 0x86a858, 0xc8bca8, 0xb8a890, 0xa08050, 0xd8c8a0, 0xc8a848, 0x4080c0, 0x708060, 0x80603c, 0x904030, 0xa0a0a0, 0x98b850, 0x9ac468, 0x909040, 0x787878, 0x404040, 0x98a070};
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        TownGround ground = new TownGround(t);
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) {
                if (t.half(x, z) == Short.MIN_VALUE) continue;
                double slope = x < r && t.half(x + 1, z) != Short.MIN_VALUE ? t.half(x, z) - t.half(x + 1, z) : 0;
                int c = colours[t.kind(x, z)], rgb = 0;
                double f = Math.clamp(0.75 + 0.1 * slope + 0.008 * (t.ground(x, z) - t.ground(0, 0)), 0.3, 1.3);
                for (int s = 16; s >= 0; s -= 8) rgb = rgb << 8 | (int) Math.clamp((c >> s & 255) * f, 0, 255);
                for (int i = 0; i < 4; i++) img.setRGB((x + r) * 2 + (i & 1), (z + r) * 2 + (i >> 1), rgb);
                int wet = t.kind(x, z) == TownLand.WATER ? t.water(x, z) : TownLand.NONE, s = (wet == TownLand.NONE ? t.ground(x, z) : wet - 3) - 1, X = t.cx + x, Z = t.cz + z;
                for (int y = s - 3; y < s; y++) blocks.put(new BlockPos(X, y, Z), net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
                ground.cover(x, z, s, (y, state) -> blocks.put(new BlockPos(X, y, Z), state));
            }
        for (TownLand.Building b : t.touching(-r, -r, r, r)) blocks.putAll(t.drawn(b).plan().blocks);
        t.wall().emit(t.cx - r, t.cz - r, t.cx + r, t.cz + r, blocks::put);
        for (int[] tree : t.trees) t.tree(tree, (x, y, z, s) -> blocks.putIfAbsent(new BlockPos(x, y, z), s));
        javax.imageio.ImageIO.write(img, "png", Path.of("preview_land.png").toFile());
        Map<String, Integer> count = new java.util.TreeMap<>();
        for (TownLand.Building b : t.buildings) count.merge(b.name, 1, Integer::sum);
        Mechanical.LOGGER.info("Town preview land: centre {} {}, {} beds, {}", t.cx, t.cz, t.beds(), count);
        write(Path.of("preview_land.json"), blocks);
    /** Names the posts nobody can walk to over the plain ground before the building's front. */
    private static void unreached(Medieval m, String name) {
        int x0 = m.blocks.keySet().stream().mapToInt(BlockPos::getX).min().orElse(0), x1 = m.blocks.keySet().stream().mapToInt(BlockPos::getX).max().orElse(0),
                z0 = m.blocks.keySet().stream().mapToInt(BlockPos::getZ).min().orElse(0);
        var starts = new java.util.ArrayList<BlockPos>();
        for (int x = x0 - 1; x <= x1 + 1; x++) starts.add(new BlockPos(x, 0, z0 - 1));
        for (Medieval.Post post : m.posts) { // a bed: from any cell beside its head or foot
            var at = new java.util.ArrayList<BlockPos>();
            if (!post.job().startsWith("bed_")) at.add(post.at());
            else for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                at.add(post.at().relative(d));
                at.add(post.at().relative(post.facing()).relative(d));
            }
            m.landings.addAll(at);
            if (m.unreached(starts, p -> p.getY() < 0).containsAll(at)) Mechanical.LOGGER.warn("Town preview {}: unreached {}", name, post);
            m.landings.removeAll(at);
        }
    /** The posts that cannot be walked to from before the building's front left corner, on level ground. */
    private static java.util.List<String> lost(Medieval m) {
        Map<BlockPos, String> jobs = new LinkedHashMap<>();
        for (Medieval.Post p : m.posts) {
            jobs.put(p.at(), p.job());
            if (p.job().startsWith("bed_")) m.homes.put(p.at(), new Medieval.Home(java.util.List.of(p.at()), java.util.List.of()));
            else m.landings.add(p.at());
        }
        return m.unreached(java.util.List.of(new BlockPos(0, 0, -2)), p -> p.getY() == -1).stream().map(p -> jobs.get(p) + " " + p.toShortString()).toList();
    /** The posts (and stair heads) nobody can walk to from the first post; a bed is reached from beside its head or foot. */
    private static List<String> lost(Medieval m) {
        if (m.posts.isEmpty()) return List.of();
        Map<BlockPos, List<BlockPos>> by = new LinkedHashMap<>();
        for (Medieval.Post p : m.posts) {
            List<BlockPos> near = new ArrayList<>();
            if (!p.job().startsWith("bed_")) near.add(p.at());
            else for (BlockPos b : List.of(p.at(), p.at().relative(p.facing().getOpposite()))) for (Direction d : Direction.Plane.HORIZONTAL) near.add(b.relative(d));
            by.put(p.at(), near);
            m.landings.addAll(near);
        }
        List<BlockPos> missed = m.unreached(List.of(m.posts.getFirst().at()), p -> p.getY() < 0);
        List<String> out = new ArrayList<>();
        for (Medieval.Post p : m.posts) if (missed.containsAll(by.get(p.at()))) out.add(p.job() + " " + p.at().toShortString());
        for (List<BlockPos> near : by.values()) missed.removeAll(near);
        for (BlockPos p : missed) out.add("stair " + p.toShortString());
        return out;
    }

    static void write(Path file, Map<BlockPos, BlockState> blocks) throws IOException {
        Map<BlockState, Integer> palette = new LinkedHashMap<>();
        StringBuilder out = new StringBuilder("{\"blocks\": [");
        blocks.forEach((p, s) -> {
            if (s.isAir()) return;
            out.append('[').append(p.getX()).append(',').append(p.getY()).append(',').append(p.getZ()).append(',')
                    .append(palette.computeIfAbsent(s, k -> palette.size())).append("],");
        });
        out.setLength(out.length() - 1);
        out.append("], \"palette\": [");
        palette.keySet().forEach(s -> out.append('"').append(BlockStateParser.serialize(s)).append("\","));
        out.setLength(out.length() - 1);
        Files.writeString(file, out.append("]}"));
    }
}
