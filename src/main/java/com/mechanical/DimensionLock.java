package com.mechanical;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * The Nether is gone for good: the Underworld under the deep overworld replaced it (worldgen.Deep), so no Nether portal is
 * lit or used outside the Nether whatever the config says, and the player is told kindly where the Nether went. The End
 * is closed for now (config {@code netherAndEndClosed} in mechanical-local.toml, ServerConfig). Nothing travels there (portals: mixin.PortalProcessorMixin, which also stops the Nether from building an exit portal;
 * anything else, commands included: {@link EntityTravelToDimensionEvent}), no Nether portal is lit outside the Nether and no
 * Eye of Ender goes into an End Portal Frame. The way home stays open: portals can still be lit and used in the Nether, the
 * End's exit portal works, and respawning is not travel.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class DimensionLock {
    public static boolean closed() {
        return ServerConfig.NETHER_AND_END_CLOSED.get();
    }

    /** May something in {@code from} not go to {@code to}? Only the way into the Nether (always) and the End is shut. */
    public static boolean blocks(ResourceKey<Level> from, ResourceKey<Level> to) {
        return from != to && (to == Level.NETHER || to == Level.END && closed());
    }

    /** The message for a way that is shut: the Nether's says where it went, the End's that it is closed for now. */
    public static String why(ResourceKey<Level> to) {
        return to == Level.NETHER ? "underworld" : "closed";
    }

    public static void tell(Entity entity, String message) {
        if (entity instanceof ServerPlayer player) player.sendOverlayMessage(Component.translatable("message.mechanical.dimension." + message));
    }

    // before the others (a Downed player's carrier doesn't put him down for a journey that never happens)
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onTravel(EntityTravelToDimensionEvent event) {
        if (!blocks(event.getEntity().level().dimension(), event.getDimension())) return;
        event.setCanceled(true);
        tell(event.getEntity(), why(event.getDimension()));
    }

    @SubscribeEvent
    static void onPortalLit(BlockEvent.PortalSpawnEvent event) {
        if (!(event.getLevel() instanceof Level level) || level.dimension() == Level.NETHER) return;
        event.setCanceled(true);
        // whoever lit it (or stands by): the fire stays fire, and they learn why
        var pos = event.getPos();
        for (var player : level.players())
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < 16 * 16) tell(player, "underworld");
    }

    @SubscribeEvent
    static void onEyeIntoFrame(PlayerInteractEvent.RightClickBlock event) {
        // server side only: the server's config decides (a client's prediction is corrected by the server)
        if (event.getLevel().isClientSide() || !closed() || !event.getItemStack().is(Items.ENDER_EYE)
                || !event.getLevel().getBlockState(event.getPos()).is(Blocks.END_PORTAL_FRAME)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
        tell(event.getEntity(), "frame");
    }

    private DimensionLock() {}
}
