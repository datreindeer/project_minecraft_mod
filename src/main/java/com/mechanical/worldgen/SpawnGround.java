package com.mechanical.worldgen;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.EntityStruckByLightningEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

/**
 * The rules of guarded ground ({@link #guarded}: the World Spawn, docs/spawn-monument.md, Eldrin's ward and the Fisherman's Landing): no hostile mob appears
 * there (the Spawn Spirit turns any that is there anyway to light, SpawnSpirit#sweep), and nothing in it can be broken,
 * placed over, blown up, pushed or grabbed, except by creative players and ops. Not covered (no event to hook): fire that
 * spreads by itself and fluid that flows over loose blocks; lightning is stopped and flint, fire charges and buckets are refused.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class SpawnGround {
    /** Whether {@code pos} is held by old magic: the World Spawn ground or the ward round Eldrin's house. */
    public static boolean guarded(LevelAccessor level, BlockPos pos) {
        return SpawnMonument.isProtected(level, pos) || EldrinHouse.warded(level, Vec3.atCenterOf(pos))
                || FisherLanding.warded(level, Vec3.atCenterOf(pos));
    }

    /** Anything hostile: a monster by category or an Enemy (the mod's Rift, deep folk and folklore ones are). */
    public static boolean hostile(Entity e) {
        return e instanceof Mob && (e instanceof Enemy || e.getType().getCategory() == MobCategory.MONSTER);
    }

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        // new ones only (saved ones come back from disk: the spirit's sweep takes those)
        if (!event.loadedFromDisk() && hostile(event.getEntity()) && guarded(event.getLevel(), event.getEntity().blockPosition()))
            event.setCanceled(true);
    }

    private static boolean refuses(Player player, BlockPos pos) {
        if (!guarded(player.level(), pos) || SpawnMonument.canBuild(player)) return false;
        if (player instanceof ServerPlayer sp) sp.sendSystemMessage(Component.translatable("gui.mechanical.spawn_protected"), true);
        return true;
    }

    @SubscribeEvent
    static void onBreak(BreakBlockEvent event) {
        if (refuses(event.getPlayer(), event.getPos())) event.setCanceled(true);
    }

    /** Mining progress fails cleanly: no speed, so no cracks. */
    @SubscribeEvent
    static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player p = event.getEntity();
        if (event.getPosition().isPresent() && guarded(p.level(), event.getPosition().get()) && !SpawnMonument.canBuild(p)) {
            event.setCanceled(true);
            if (p instanceof ServerPlayer sp && p.tickCount % 40 == 0) sp.sendSystemMessage(Component.translatable("gui.mechanical.spawn_protected"), true);
        }
    }

    @SubscribeEvent
    static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player p && refuses(p, event.getPos())) event.setCanceled(true);
    }

    /** Fire and fluid are put down by the item, not as a block: refuse the item. */
    @SubscribeEvent
    static void onUse(PlayerInteractEvent.RightClickBlock event) {
        ItemStack stack = event.getItemStack();
        // the fisher family's catch is theirs: nothing is taken off their racks
        var block = event.getLevel().getBlockState(event.getPos()).getBlock();
        if ((block instanceof com.mechanical.DryingRackBlock || block instanceof com.mechanical.SmokingRackBlock)
                && FisherLanding.warded(event.getLevel(), Vec3.atCenterOf(event.getPos())) && refuses(event.getEntity(), event.getPos())) {
            event.setCanceled(true);
            return;
        }
        if (!(stack.getItem() instanceof FlintAndSteelItem || stack.getItem() instanceof FireChargeItem || stack.getItem() instanceof BucketItem)) return;
        BlockPos at = event.getPos();
        Direction face = event.getFace() == null ? Direction.UP : event.getFace();
        if (refuses(event.getEntity(), at) || refuses(event.getEntity(), at.relative(face))) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(p -> guarded(event.getLevel(), p));
    }

    @SubscribeEvent
    static void onGrief(EntityMobGriefingEvent event) {
        if (guarded(event.getEntity().level(), event.getEntity().blockPosition())) event.setCanGrief(false);
    }

    @SubscribeEvent
    static void onLightning(EntityStruckByLightningEvent event) {
        if (guarded(event.getEntity().level(), event.getEntity().blockPosition())) ((ICancellableEvent) event).setCanceled(true);
    }

    /** A piston whose 13 blocks of reach touch the ground does not move. */
    @SubscribeEvent
    static void onPiston(PistonEvent.Pre event) {
        for (int i = 0; i <= 13; i++)
            if (guarded(event.getLevel(), event.getPos().relative(event.getDirection(), i))) {
                event.setCanceled(true);
                return;
            }
    }

    private SpawnGround() {}
}
