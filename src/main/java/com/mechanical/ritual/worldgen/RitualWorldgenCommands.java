package com.mechanical.ritual.worldgen;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.ritual.Ritual;
import com.mechanical.ritual.RitualAltarBlockEntity;
import com.mechanical.ritual.RitualBlocks;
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
 * {@code /ritual regen [radius]}: every missing circle in explored land round you. {@code /ritual generate [radius]}: builds a circle near you on the first spot within the radius that the worldgen rules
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
                .then(Commands.literal("find").executes(RitualWorldgenCommands::find))
                .then(Commands.literal("regen").executes(ctx -> regen(ctx.getSource(), 2000))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(64, 6000))
                                .executes(ctx -> regen(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius"))))));
    }

    /**
     * /ritual regen [radius]: in land already explored round you, builds a circle at every site of the worldgen grid that
     * has none, and builds anew one of the old, smaller kind (its arena ended at 8.6 blocks; who has used it up is kept), by the worldgen rules (a spot within 24 blocks of the site's middle). Land not generated yet is left to worldgen.
     */
    static int regen(CommandSourceStack source, int radius) {
        ServerLevel level = source.getLevel();
        var set = level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET)
                .get(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE_SET, net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "ritual_circle"))).orElse(null);
        if (set == null || !(set.value().placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement spread)) {
            source.sendFailure(Component.literal("No ritual_circle structure set"));
            return 0;
        }
        var regions = level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
        var folder = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(level.dimension(), regions).resolve("region");
        BlockPos at = BlockPos.containing(source.getPosition());
        int sp = spread.spacing(), cr = (radius >> 4) + sp;
        int built = 0, renewed = 0, had = 0, unfit = 0;
        for (int gx = Math.floorDiv((at.getX() >> 4) - cr, sp); gx <= Math.floorDiv((at.getX() >> 4) + cr, sp); gx++)
            for (int gz = Math.floorDiv((at.getZ() >> 4) - cr, sp); gz <= Math.floorDiv((at.getZ() >> 4) + cr, sp); gz++) {
                var c = spread.getPotentialStructureChunk(level.getSeed(), gx * sp, gz * sp);
                int x = c.getMiddleBlockX(), z = c.getMiddleBlockZ();
                if (Math.hypot(x - at.getX(), z - at.getZ()) > radius || Math.abs(x) < 400 && Math.abs(z) < 400) continue;
                // only explored land: unexplored chunks get theirs from worldgen
                if (!java.nio.file.Files.exists(folder.resolve("r." + (c.x() >> 5) + "." + (c.z() >> 5) + ".mca"))) continue;
                if (!level.getChunk(c.x(), c.z(), net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS).getPersistedStatus()
                        .isOrAfter(net.minecraft.world.level.chunk.status.ChunkStatus.FULL)) continue;
                var old = altarNear(level, x, z);
                if (old != null) {
                    if (renew(level, old)) renewed++;
                    else had++;
                    continue;
                }
                BlockPos feet = null;
                for (int r = 0; r <= 24 && feet == null; r += 4)
                    for (int i = 0, n = Math.max(1, (int) (r * Math.PI / 2)); i < n && feet == null; i++) {
                        double a = i * Math.PI * 2 / n;
                        feet = spot(level, x + (int) Math.round(Math.cos(a) * r), z + (int) Math.round(Math.sin(a) * r));
                    }
                if (feet == null) { unfit++; continue; }
                RitualCircleStructure.draw(level, feet, RitualCircleStructure.levelAt(feet.getX(), feet.getZ(), WardLine.of(level)),
                        RitualCircleStructure.group(level.getBiome(feet)), null);
                built++;
            }
        int b = built, n = renewed, h = had, u = unfit;
        source.sendSuccess(() -> Component.literal("Ritual regen within " + radius + ": " + b + " circles built, " + n + " old ones built anew, " + h
                + " already there, " + u + " sites unfit (water, steep, wrong biome, wall, Capital, town or spawn)"), true);
        return built + renewed;
    }

    /** Builds a circle of the old size anew where it stands; false if it is new already, running, or holds someone's reward. */
    static boolean renew(ServerLevel level, RitualAltarBlockEntity altar) {
        BlockPos at = altar.getBlockPos();
        if (altar.running() || level.getBlockState(altar.cachePos()).is(RitualBlocks.CACHE.get())) return false;
        boolean old = false; // its ring of stones stood at 9.6; nothing of a new one's stands between the braziers and 10
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-10, -5, -10), at.offset(10, 5, 10))) {
            double d = Math.hypot(p.getX() - at.getX(), p.getZ() - at.getZ());
            if (d > 8.8 && d < 10 && level.getBlockState(p).is(RitualBlocks.RUIN.get())) old = true;
        }
        if (!old) return false;
        var used = java.util.Set.copyOf(altar.usedBy());
        RitualCircleStructure.draw(level, at, altar.ritualLevel(), altar.group(), null);
        if (level.getBlockEntity(at) instanceof RitualAltarBlockEntity now) {
            now.usedBy().addAll(used);
            now.setChanged();
            level.sendBlockUpdated(at, now.getBlockState(), now.getBlockState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
        return true;
    }

    /** The ritual altar within 24 blocks of x, z, or null. */
    private static @Nullable RitualAltarBlockEntity altarNear(ServerLevel level, int x, int z) {
        for (int cx = (x - 24) >> 4; cx <= (x + 24) >> 4; cx++)
            for (int cz = (z - 24) >> 4; cz <= (z + 24) >> 4; cz++)
                for (var be : level.getChunk(cx, cz).getBlockEntities().values())
                    if (be instanceof RitualAltarBlockEntity altar
                            && Math.abs(be.getBlockPos().getX() - x) <= 24 && Math.abs(be.getBlockPos().getZ() - z) <= 24) return altar;
        return null;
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
            int px = x + (int) Math.round(Math.cos(a) * 10.5), pz = z + (int) Math.round(Math.sin(a) * 10.5);
            level.getChunk(px >> 4, pz >> 4);
            int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
            if (Math.abs(h - g) > 4 || !level.getFluidState(new BlockPos(px, h - 1, pz)).isEmpty()) return null;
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
