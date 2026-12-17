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
                write(Path.of("preview_" + name + ".json"), m.blocks);
                Mechanical.LOGGER.info("Town preview {}: {} blocks, posts nobody can walk to from the street: {}", name, m.blocks.size(), lost(m));
            } catch (RuntimeException | IOException e) {
                Mechanical.LOGGER.error("Town preview {} failed", name, e);
                failed++;
            }
            Runtime.getRuntime().halt(failed);
        });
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
