package com.mechanical.people;

import static com.mechanical.Mechanical.ITEMS;

import java.util.function.Consumer;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.Equipment;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Warden's Lantern (docs/wardens-clearing-plan.md §10): found snuffed in a {@link WardensCoffer}, lit by the Spawn
 * Spirit, worn in the Charm slot (client.WornLanternModel) or held. Lit, it lets its bearer through The Old Ward
 * ({@link WardCurse}). It stays in the Charm slot on death (Equipment.dropOnDeath).
 */
public final class WardensLantern {
    public static final DeferredItem<Item> SNUFFED = ITEMS.registerItem("snuffed_wardens_lantern", p -> new Tipped(p, "snuffed_wardens_lantern"),
            p -> p.stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<Item> LIT = ITEMS.registerItem("wardens_lantern", p -> new Tipped(p, "wardens_lantern"), p -> p.stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC));

    /** Unbreakable in survival, like the spawn's stones; one in every ruined tower and gatehouse of The Old Ward. */
    public static final DeferredBlock<WardensCoffer> COFFER = Mechanical.BLOCKS.registerBlock("wardens_coffer", WardensCoffer::new,
            p -> p.mapColor(MapColor.WOOD).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE).sound(SoundType.WOOD)
                    .noOcclusion().isValidSpawn((s, l, pos, e) -> false));
    public static final Supplier<BlockEntityType<WardensCoffer.Entity>> COFFER_ENTITY = Mechanical.BLOCK_ENTITIES.register("wardens_coffer",
            () -> new BlockEntityType<>(WardensCoffer.Entity::new, COFFER.get()));

    public static void init() {}

    static final class Tipped extends Item {
        private final String key;

        Tipped(Properties p, String key) {
            super(p);
            this.key = key;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
            builder.accept(Component.translatable("tooltip.mechanical." + key).withStyle(ChatFormatting.GRAY));
        }
    }

    /** The total skill level (skills.Skills.totalLevel) the Spawn Spirit asks before she lights a lantern: no rushing out. */
    public static final int LIGHT_LEVEL = 100;

    /** Whether the Spawn Spirit will light this player's lantern: they have lived long enough in the Wood. */
    public static boolean mayLight(Player player) {
        return com.mechanical.skills.Skills.totalLevel(player) >= LIGHT_LEVEL;
    }

    /** Whether the player carries a lit lantern where it counts: worn in the Charm slot, or in either hand. */
    public static boolean carriesLight(Player player) {
        return Equipment.get(player, Accessory.CHARM).is(LIT.get()) || player.getMainHandItem().is(LIT.get())
                || player.getOffhandItem().is(LIT.get());
    }

    /**
     * Lights the first snuffed lantern the player has (the hands, the Charm slot, then the inventory): it becomes a lit
     * one in the same place. Returns whether there was one.
     */
    public static boolean light(Player player) {
        for (InteractionHand hand : InteractionHand.values())
            if (player.getItemInHand(hand).is(SNUFFED.get())) {
                player.setItemInHand(hand, new ItemStack(LIT.get()));
                return true;
            }
        if (Equipment.get(player, Accessory.CHARM).is(SNUFFED.get())) {
            Equipment.of(player).setItem(Accessory.CHARM.ordinal(), new ItemStack(LIT.get()));
            return true;
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++)
            if (inv.getItem(i).is(SNUFFED.get())) {
                inv.setItem(i, new ItemStack(LIT.get()));
                return true;
            }
        return false;
    }

    /** The snuffed lantern the player holds (main hand first), or null. */
    static @Nullable InteractionHand holdingSnuffed(Player player) {
        for (InteractionHand hand : InteractionHand.values()) if (player.getItemInHand(hand).is(SNUFFED.get())) return hand;
        return null;
    }

    /** Whether the player has a lantern of either kind anywhere (hands, Charm slot, inventory). */
    static boolean hasAny(Player player, Item item) {
        return Equipment.get(player, Accessory.CHARM).is(item) || player.getInventory().contains(s -> s.is(item));
    }

    private WardensLantern() {}
}
