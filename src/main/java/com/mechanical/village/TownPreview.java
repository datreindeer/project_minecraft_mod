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
                Medieval m = new Medieval();
                long start = System.nanoTime();
                PLANS.get(name).accept(m.at(BlockPos.ZERO, Rotation.NONE));
                Mechanical.LOGGER.info("Town preview {}: drawn in {} ms", name, (System.nanoTime() - start) / 1_000_000);
                Mechanical.LOGGER.info("Town preview {}: not reached on foot {}", name, lost(m));
                write(Path.of("preview_" + name + ".json"), m.blocks);
                Mechanical.LOGGER.info("Town preview {}: {} blocks", name, m.blocks.size());
            } catch (RuntimeException | IOException e) {
                Mechanical.LOGGER.error("Town preview {} failed", name, e);
                failed++;
            }
            Runtime.getRuntime().halt(failed);
        });
    }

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
