package com.mechanical.worldgen;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Where the Capital stands in a world: chosen with the road network (whose roads lead to its gates), from the seed. */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class CapitalSite {
    /** The Capital's middle (y 0), or null where the world has no road network (another dimension, a flat world). */
    public static @Nullable BlockPos centre(WorldGenLevel level) {
        RoadNetwork net = Trails.network(level, level.getLevel().getChunkSource().getGenerator());
        if (net == null) return null;
        RoadNetwork.Place c = net.capital();
        return new BlockPos(c.x(), 0, c.z());
    }

    /** Whether the world has the mod's road network, and with it the Capital and the town lands: the overworld, not a flat one. */
    public static boolean hasRoads(WorldGenLevel level) {
        return Trails.network(level, level.getLevel().getChunkSource().getGenerator()) != null;
    }

    /**
     * Signed distance from x,z to the Capital's outline (Kingsreach, for PlaceTitles): negative inside. Null where the world
     * has no road network.
     */
    public static @Nullable Double distance(ServerLevel level, double x, double z) {
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        if (net == null) return null;
        RoadNetwork.Place c = net.capital();
        double dx = x - c.x(), dz = z - c.z();
        return Math.hypot(dx, dz) - com.mechanical.capital.CapitalRing.FULL_RADIUS * com.mechanical.capital.CapitalRing.radiusAt(Math.atan2(dz, dx));
    }

    /** Whether a structure start may stand where it is: clear of the Capital and the town lands (RoadNetwork.clearOfCapital), and of the roads (RoadKeep). */
    public static boolean allows(ResourceKey<Level> dimension, long seed, Holder<Structure> selected, StructureStart start) {
        if (dimension != Level.OVERWORLD) return true;
        RoadNetwork net = Trails.known(seed);
        if (net == null) { // the first starts of a new world come before any feature has asked for the network
            var server = ServerLifecycleHooks.getCurrentServer();
            ServerLevel overworld = server == null ? null : server.overworld();
            if (overworld != null && overworld.getSeed() == seed) net = Trails.network(overworld, overworld.getChunkSource().getGenerator());
        }
        if (net == null) return true;
        return RoadNetwork.clearOfCapital(net.capital(), start) && net.clearOfTowns(start) && RoadKeep.clearOfRoads(net, selected, start);
    }

    /** The decorations that still run inside the Capital (CapitalFeature.keepsOut): the roads to its gates and the rivers. */
    public static boolean runsInCapital(Feature feature) {
        return feature instanceof Trails || feature instanceof RiverWater;
    }

    /** /locate capital: its middle, built yet or not. */
    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        // Brigadier merges this into vanilla's /locate
        event.getDispatcher().register(Commands.literal("locate").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("capital").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getServer().getLevel(Level.OVERWORLD);
                    BlockPos p = level == null ? null : centre(level);
                    if (p == null) {
                        ctx.getSource().sendFailure(Component.literal("This world has no Capital"));
                        return 0;
                    }
                    BlockPos at = BlockPos.containing(ctx.getSource().getPosition());
                    int dist = (int) Math.hypot(p.getX() - at.getX(), p.getZ() - at.getZ());
                    ctx.getSource().sendSuccess(() -> Component.literal("The Capital ").append(ComponentUtils.wrapInSquareBrackets(
                            Component.literal(p.getX() + ", ~, " + p.getZ())).withStyle(s -> s.withColor(ChatFormatting.GREEN)
                            .withClickEvent(new ClickEvent.SuggestCommand("/tp @s " + p.getX() + " ~ " + p.getZ()))))
                            .append(" distance " + dist), false);
                    return dist;
                })));
    }

    private CapitalSite() {}
}
