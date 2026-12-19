package com.mechanical;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * "Sort my open chest", from the button on the chest screen (client.SortChestButton): part stacks are merged, then the
 * stacks are ordered by name, or by how many of the item the chest holds (most first, then name).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public record SortChest(int containerId, boolean byName) implements CustomPacketPayload {
    public static final Type<SortChest> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "sort_chest"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SortChest> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SortChest::containerId, ByteBufCodecs.BOOL, SortChest::byName, SortChest::new);

    @Override
    public Type<SortChest> type() {
        return TYPE;
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToServer(TYPE, CODEC, (packet, context) -> sort(context.player(), packet));
    }

    static void sort(Player player, SortChest packet) {
        if (player.isSpectator() || !(player.containerMenu instanceof ChestMenu menu) || menu instanceof com.mechanical.village.TownNotices.BoardMenu || menu.containerId != packet.containerId
                || !menu.stillValid(player)) return;
        int size = menu.getRowCount() * 9;
        List<ItemStack> merged = new ArrayList<>();
        Map<Item, Integer> totals = new HashMap<>();
        for (int i = 0; i < size; i++) {
            ItemStack stack = menu.getSlot(i).getItem().copy();
            if (stack.isEmpty()) continue;
            totals.merge(stack.getItem(), stack.getCount(), Integer::sum);
            for (ItemStack into : merged) {
                if (!ItemStack.isSameItemSameComponents(into, stack)) continue;
                int move = Math.max(0, Math.min(stack.getCount(), menu.getSlot(0).getMaxStackSize(into) - into.getCount()));
                into.grow(move);
                stack.shrink(move);
            }
            if (!stack.isEmpty()) merged.add(stack);
        }
        // names are the server's (English), the language the mod is played in
        Comparator<ItemStack> name = Comparator.comparing((ItemStack s) -> s.getHoverName().getString(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(s -> s.getItem().toString()).thenComparing(ItemStack::getCount, Comparator.reverseOrder());
        merged.sort(packet.byName ? name : Comparator.<ItemStack>comparingInt(s -> -totals.get(s.getItem())).thenComparing(name));
        for (int i = 0; i < size; i++) menu.getSlot(i).set(i < merged.size() ? merged.get(i) : ItemStack.EMPTY);
        menu.broadcastChanges();
    }
}
