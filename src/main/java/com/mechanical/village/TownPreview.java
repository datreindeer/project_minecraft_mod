package com.mechanical.village;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import com.mechanical.Mechanical;

import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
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
    }

    private TownPreview() {}

    @SubscribeEvent
    static void onLoaded(FMLLoadCompleteEvent event) {
        String want = System.getenv("MECHANICAL_TOWNPREVIEW");
        if (want == null) return;
        event.enqueueWork(() -> {
            int failed = 0;
            for (String name : want.split(",")) try {
                Medieval m = new Medieval();
                PLANS.get(name).accept(m.at(BlockPos.ZERO, Rotation.NONE));
                unreached(m, name);
                write(Path.of("preview_" + name + ".json"), m.blocks);
                Mechanical.LOGGER.info("Town preview {}: {} blocks", name, m.blocks.size());
            } catch (RuntimeException | IOException e) {
                Mechanical.LOGGER.error("Town preview {} failed", name, e);
                failed++;
            }
            Runtime.getRuntime().halt(failed);
        });
    }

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
