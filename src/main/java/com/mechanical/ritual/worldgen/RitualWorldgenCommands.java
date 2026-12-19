package com.mechanical.ritual.worldgen;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.ritual.Ritual;
import com.mechanical.village.TownLands;
import com.mechanical.worldgen.CapitalSite;
import com.mechanical.worldgen.SpawnGround;
import com.mechanical.worldgen.WardLine;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /ritual generate [radius]}: builds a circle near you on the first spot within the radius that the worldgen rules
 * take (level by distance, group by biome, flat-ish, not in the Old Ward, Capital, a town or the spawn ground): the regen
 * command for old and test worlds. {@code /ritual find}: the nearest generated one (as /locate structure
 * mechanical:ritual_circle), with its level and group. Brigadier merges both into Ritual's {@code /ritual}.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
final class RitualWorldgenCommands {
    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ritual").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("generate").executes(ctx -> generate(ctx, 64))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 256))
                                .executes(ctx -> generate(ctx, IntegerArgumentType.getInteger(ctx, "radius")))))
                .then(Commands.literal("find").executes(RitualWorldgenCommands::find)));
    }

    private static int generate(CommandContext<CommandSourceStack> ctx, int radius) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition());
        // rings outward from the player, every 4 blocks
        for (int r = 0; r <= radius; r += 4)
            for (int i = 0, n = Math.max(1, (int) (r * Math.PI / 2)); i < n; i++) {
                double a = i * Math.PI * 2 / n;
                int x = at.getX() + (int) Math.round(Math.cos(a) * r), z = at.getZ() + (int) Math.round(Math.sin(a) * r);
                BlockPos feet = spot(level, x, z);
                if (feet == null) continue;
                Ritual.Group group = RitualCircleStructure.group(level.getBiome(feet));
                int lvl = RitualCircleStructure.levelAt(x, z, com.mechanical.worldgen.WardLine.of(level));
                BlockPos altar = RitualCircleStructure.draw(level, feet, lvl, group, null);
                source.sendSuccess(() -> Component.literal("Generated a level " + lvl + " " + group.key() + " Ritual Circle, altar at "
                        + altar.getX() + " " + altar.getY() + " " + altar.getZ()), true);
                if (source.getEntity() instanceof Player p) p.teleportTo(altar.getX() + 0.5, altar.getY(), altar.getZ() + 2.5);
                return 1;
            }
        source.sendFailure(Component.literal("No spot within " + radius + " blocks takes a Ritual Circle (flat dry land in a ritual biome, "
                + "outside the Old Ward, the Capital, towns and the spawn)"));
        return 0;
    }

    /** The circle's feet at x, z if the worldgen rules take it there, else null. */
    static @Nullable BlockPos spot(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4); // the column must exist to be read
        int g = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (g <= level.getSeaLevel() + 1) return null;
        BlockPos feet = new BlockPos(x, g, z);
        if (RitualCircleStructure.group(level.getBiome(feet)) == null || !level.getFluidState(feet.below()).isEmpty()) return null;
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            int px = x + (int) Math.round(Math.cos(a) * 8), pz = z + (int) Math.round(Math.sin(a) * 8);
            level.getChunk(px >> 4, pz >> 4);
            int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
            if (Math.abs(h - g) > 3 || !level.getFluidState(new BlockPos(px, h - 1, pz)).isEmpty()) return null;
        }
        WardLine ward = WardLine.of(level);
        if (ward != null && ward.distance(x, z) < 24) return null;
        Double capital = CapitalSite.distance(level, x, z);
        if (capital != null && capital < 32) return null;
        if (TownLands.site(level, x, z, 24) != null || SpawnGround.guarded(level, feet)) return null;
        return feet;
    }

    private static int find(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        var holder = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(RitualCircleStructure.KEY);
        BlockPos at = BlockPos.containing(source.getPosition());
        var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(holder), at, 100, false);
        if (found == null) {
            source.sendFailure(Component.literal("No Ritual Circle within reach"));
            return 0;
        }
        BlockPos p = found.getFirst().offset(8, 0, 8); // the start chunk's corner: the circle stands in its middle
        int dist = (int) Math.hypot(p.getX() - at.getX(), p.getZ() - at.getZ());
        String built = level.hasChunkAt(p) ? built(level, p) : "";
        source.sendSuccess(() -> Component.literal("Ritual Circle (level " + RitualCircleStructure.levelAt(p.getX(), p.getZ(), com.mechanical.worldgen.WardLine.of(source.getLevel())) + ") at "
                + p.getX() + " ~ " + p.getZ() + ", " + dist + " blocks away" + built), false);
        return dist;
    }

    /** Where its chunk is loaded: the altar's level and group and how many ritual blocks stand round it. */
    private static String built(ServerLevel level, BlockPos p) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
        for (int y = top + 2; y > top - 16; y--)
            if (level.getBlockEntity(p.atY(y)) instanceof com.mechanical.ritual.RitualAltarBlockEntity altar) {
                int n = 0;
                for (BlockPos q : BlockPos.betweenClosed(p.offset(-9, -2 + y - p.getY(), -9), p.offset(9, 4 + y - p.getY(), 9)))
                    if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(q).getBlock()).getPath().startsWith("ritual_")) n++;
                return "; built: altar y " + y + ", level " + altar.ritualLevel() + ", " + altar.group().key() + ", " + n + " ritual blocks";
            }
        return "; no altar found at its middle";
    }

    private RitualWorldgenCommands() {}
}
