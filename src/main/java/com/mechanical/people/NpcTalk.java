package com.mechanical.people;

import com.mechanical.Mechanical;
import com.mechanical.village.Towns;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * What people say in the talk screen (TribeDialog): a greeting after how they stand to you, their own words and, for
 * those with a quest line, how far it has come. The lines are talk.mechanical.* (scripts/gen_dialog.py). Also gives
 * villagers the talk screen before their trade.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class NpcTalk {
    /** Lines in a row, a blank line between them. */
    public static Component join(Component first, Component... more) {
        MutableComponent out = Component.empty().append(first);
        for (Component line : more) out.append("\n\n").append(line);
        return out;
    }

    /** The greeting of {@code who} (tribe, oak, watcher, town, mayor) for this standing. */
    public static Component mood(String who, int reputation) {
        return Component.translatable("talk.mechanical." + who + ".mood." + Tribe.tier(reputation));
    }

    /** What {@code who} says of the quest at hand. {@code state}: first, next, progress or ready. */
    public static Component quest(String who, String state, String questNameKey) {
        return Component.translatable("talk.mechanical." + who + ".quest." + state, Component.translatable(questNameKey));
    }

    /** Which of those states: {@code done} of the quest's count so far, and what the player carries of a thing to bring. */
    public static String state(OakQuests.Quest q, int stage, int done, Player player) {
        int has = done;
        if (q.task() == OakQuests.Task.BRING) has += player.getInventory().countItem(q.item().get());
        if (has >= q.count()) return "ready";
        return done > 0 ? "progress" : stage == 0 ? "first" : "next";
    }

    /** Right-click on a villager: the talk screen; Trade there opens vanilla's trade. LOW: a town's refusal comes first. */
    @SubscribeEvent(priority = EventPriority.LOW)
    static void onVillager(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Villager villager) || !(event.getEntity() instanceof ServerPlayer player)
                || event.getHand() != InteractionHand.MAIN_HAND || player.isSpectator()) return;
        ItemStack held = event.getItemStack(); // these do something of their own to a villager
        if (!villager.isAlive() || villager.isSleeping() || villager.isTrading() || held.is(Items.NAME_TAG) || held.is(Items.LEAD)
                || held.getItem() instanceof SpawnEggItem) return;
        talk(player, villager);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS_SERVER);
    }

    static void talk(ServerPlayer player, Villager villager) {
        String job = villager.isBaby() ? "child" : villager.getVillagerData().profession().unwrapKey().map(k -> k.identifier().getPath()).orElse("none");
        Component line = Component.translatable("talk.mechanical.villager." + job);
        Tribe town = Towns.tribeAt((ServerLevel) villager.level(), villager.blockPosition());
        if (town != null) line = join(mood("town", town.reputation(player)), line);
        villager.getLookControl().setLookAt(player);
        TribeDialog.open(player, villager, line, villager.isBaby() || villager.getOffers().isEmpty() ? 0 : TribeDialog.TRADE);
    }

    private NpcTalk() {}
}
