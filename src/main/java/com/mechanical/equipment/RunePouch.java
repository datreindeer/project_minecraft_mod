package com.mechanical.equipment;

import com.mechanical.magic.Runes;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The worn {@link RunePouchItem} (either Hip slot, at most one): picked-up runes go into it first ({@link Quiver#pickUp}), and a
 * staff inscribed at the Novice bench takes its runes from it first (magic.Runes). Its contents are handled as a quiver's.
 */
public final class RunePouch {
    /** The pouch this player wears, or EMPTY. */
    public static ItemStack worn(Player player) {
        for (ItemStack stack : Equipment.hips(player)) if (stack.getItem() instanceof RunePouchItem) return stack;
        return ItemStack.EMPTY;
    }

    private static ItemStack find(Player player, Item rune) {
        for (ItemStack s : Quiver.contents(worn(player))) if (s.is(rune)) return s;
        return ItemStack.EMPTY;
    }

    public static boolean holds(Player player, Item rune) {
        return !find(player, rune).isEmpty();
    }

    /** Takes one such rune out of the worn pouch; false if it holds none. */
    public static boolean take(Player player, Item rune) {
        ItemStack kind = find(player, rune);
        if (kind.isEmpty()) return false;
        Quiver.take(worn(player), kind, 1);
        Equipment.of(player).setChanged();
        return true;
    }

    /** Puts as much of a stack of runes as fits into the worn pouch, shrinking it. True if any went in. */
    public static boolean insert(Player player, ItemStack stack) {
        return Runes.isRune(stack) && Quiver.insertInto(player, worn(player), stack);
    }

    private RunePouch() {}
}
