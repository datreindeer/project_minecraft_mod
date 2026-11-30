package com.mechanical.skills;

import com.mechanical.Mechanical;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * The vanilla level is gone: no XP orbs (so Mending does nothing), and the Enchanting Table waits for the Magic skill.
 * The vanilla anvil is already locked (mechanical:too_advanced). The HUD shows the total level (client.skills.SkillsClient).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class NoVanillaXp {
    private NoVanillaXp() {}

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof ExperienceOrb) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().getBlockState(event.getPos()).is(Blocks.ENCHANTING_TABLE)) return;
        // sneaking with something in hand places a block against it, as with any block
        if (event.getEntity().isSecondaryUseActive() && !event.getItemStack().isEmpty()) return;
        if (!event.getLevel().isClientSide()) event.getEntity().sendOverlayMessage(Component.translatable("message.mechanical.enchanting_waits"));
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }
}
