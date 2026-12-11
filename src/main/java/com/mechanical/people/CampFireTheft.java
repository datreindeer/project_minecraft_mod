package com.mechanical.people;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

/**
 * Crimes against a camp: breaking its campfire angers the people living by it (for a day, like hitting one of them), and
 * opening or breaking a chest, barrel or pot near their fire while one of them sees it counts as stealing. Both lower the
 * player's standing with the tribe. A settled tribe's own stores chest (its Warehouse) cannot be opened, broken or drained by a
 * hopper placed under it at all, seen or not (creative players excepted); its own people fill and empty it directly.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class CampFireTheft {
    private static final double CAMP_RANGE = 48, STORAGE_RANGE = 24, WITNESS_RANGE = 16;

    @SubscribeEvent
    static void onBreak(BreakBlockEvent event) {
        if (event.getLevel().isClientSide() || event.getPlayer().isCreative()) return;
        BlockPos pos = event.getPos();
        if (refuse(event.getLevel(), pos, event.getPlayer())) {
            event.setCanceled(true);
            return;
        }
        if (event.getState().is(Blocks.CAMPFIRE)) {
            event.getLevel().getEntitiesOfClass(Tribesperson.class, new AABB(pos).inflate(CAMP_RANGE), t -> pos.equals(t.home()))
                    .stream().findFirst().ifPresent(t -> t.fireTakenBy(event.getPlayer()));
        } else if (isStorage(event.getLevel().getBlockEntity(pos))) {
            stealing(event.getLevel(), pos, event.getPlayer());
        } else if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            // a tent, rack or stake of a settled camp (Neighbours): theft if they see it
            Neighbours data = Neighbours.get(level);
            Neighbours.Settlement s = data.builtBy(pos);
            if (s != null) {
                s.built.remove(Long.valueOf(pos.asLong()));
                data.setDirty();
                stealing(level, pos, event.getPlayer());
            }
        }
    }

    @SubscribeEvent
    static void onOpen(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (level.isClientSide() || event.getEntity().isCreative()) return;
        if (refuse(level, event.getPos(), event.getEntity())) {
            event.setCanceled(true);
            return;
        }
        if (event.getEntity().isSecondaryUseActive()) return;
        if (isStorage(level.getBlockEntity(event.getPos()))) stealing(level, event.getPos(), event.getEntity());
    }

    @SubscribeEvent
    static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player p) || p.isCreative()) return;
        BlockPos pos = event.getPos();
        if (event.getPlacedBlock().is(Blocks.HOPPER) && refuse(event.getLevel(), pos.above(), p)) event.setCanceled(true);
        // a chest beside it would join it into a double chest, opened through the player's half
        if (event.getPlacedBlock().getBlock() instanceof net.minecraft.world.level.block.ChestBlock) {
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL)
                if (refuse(event.getLevel(), pos.relative(d), p)) {
                    event.setCanceled(true);
                    return;
                }
        }
    }

    @SubscribeEvent
    static void onExplosion(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(p -> tribeChest(event.getLevel(), p));
    }

    /** Whether {@code pos} is a settled tribe's stores chest (Warehouse.chest). */
    public static boolean tribeChest(LevelAccessor level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl) || sl.dimension() != Level.OVERWORLD) return false;
        for (Neighbours.Settlement s : Neighbours.get(sl).settlementsNear(pos, 16))
            if (s.ware != null && s.ware.chest.isPresent() && s.ware.chest.get().equals(pos)) return true;
        return false;
    }

    /** A tribe chest is refused with a word on the action bar. */
    private static boolean refuse(LevelAccessor level, BlockPos pos, Player player) {
        if (!tribeChest(level, pos)) return false;
        player.sendOverlayMessage(Component.translatable("chat.mechanical.tribe.stores_closed"));
        return true;
    }

    private static boolean isStorage(BlockEntity be) {
        return be instanceof Container || be instanceof DecoratedPotBlockEntity;
    }

    /** Someone living near the container who can see the player calls them a thief. */
    private static void stealing(LevelAccessor level, BlockPos pos, Player player) {
        level.getEntitiesOfClass(Tribesperson.class, new AABB(pos).inflate(STORAGE_RANGE), t -> t.isAlive() && t.home() != null
                        && t.home().closerThan(pos, STORAGE_RANGE) && t.distanceToSqr(player) < WITNESS_RANGE * WITNESS_RANGE && t.hasLineOfSight(player))
                .stream().findFirst().ifPresent(t -> t.caughtStealing(player));
    }

    private CampFireTheft() {}
}
