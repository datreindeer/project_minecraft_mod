package com.mechanical.magic;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * What a staff ingredient gives to magic, for its tooltip: rough logs, cut/flawless gems, magic gems and the dusts. Every number
 * comes from the {@link StaffStats} tables. The client's ItemTooltipEvent handler (client/StaffBenchScreen.Tooltip) adds them.
 */
public final class StaffTooltips {
    private static final String K = "tooltip.mechanical.staff_part.";

    /** Whether this player sees the staff lines at all: only once magic has woken in them (Mana.awakened), like the mana orb. */
    public static boolean visible(@Nullable Player player) {
        return player != null && Mana.awakened(player);
    }

    /** The lines for this stack: its item's, with an attuned gem's new element. */
    public static List<Component> lines(ItemStack stack) {
        return lines(stack.getItem(), stack.get(Staffs.GEM_ATTUNEMENT.get()));
    }

    /** The lines for this item (empty if it is no staff ingredient). */
    public static List<Component> lines(Item item) {
        return lines(item, null);
    }

    private static List<Component> lines(Item item, @Nullable Element attuned) {
        List<Component> out = new ArrayList<>();
        StaffStats.Wood wood = StaffStats.wood(item);
        if (wood != null) {
            out.add(Component.translatable(K + "wood").withStyle(ChatFormatting.GRAY));
            List<Component> stats = new ArrayList<>(List.of(stat("power", "+" + num(wood.power())), stat("mana", "+" + num(wood.mana())),
                    stat("regen", "+" + num(wood.regen()))));
            if (wood.cooldown() > 0) stats.add(stat("cooldown", "-" + num(wood.cooldown()) + "%"));
            out.add(join(stats));
            List<Component> second = new ArrayList<>();
            wood.affinity().forEach((e, v) -> second.add(affinity(e, v)));
            second.add(stat("durability", num(wood.durability())));
            out.add(join(second));
            return out;
        }
        StaffStats.Gem gem = StaffStats.gem(item);
        if (gem != null) {
            Element element = attuned != null ? attuned : gem.element();
            if (attuned != null) out.add(Component.translatable("tooltip.mechanical.staff.attuned", attuned.title()).withStyle(ChatFormatting.GRAY));
            MutableComponent head = Component.translatable(K + "gem", element.title()).withStyle(ChatFormatting.GRAY);
            if (StaffStats.flawless(item)) {
                String special = StaffStats.special(item);
                Component extra = "clear_quartz".equals(special) ? Component.translatable(K + "more_mana")
                        : "opal".equals(special) ? Component.translatable(K + "random_element")
                        : gem.second().title();
                head.append(Component.translatable(K + "and", extra, StaffStats.FLAWLESS_PARTIAL).withStyle(ChatFormatting.GRAY));
            }
            out.add(head);
            double[] base = StaffStats.base(gem);
            List<Component> stats = new ArrayList<>(List.of(stat("power", "+" + num(base[0])), stat("mana", "+" + num(base[1]))));
            if (base[2] > 0) stats.add(stat("regen", "+" + num(base[2])));
            stats.add(affinity(element, base[3]));
            if (gem.cooldown() > 0) stats.add(stat("cooldown", "-" + num(gem.cooldown()) + "%"));
            out.add(join(stats));
            List<Component> third = new ArrayList<>();
            third.add(Component.translatable(K + "tier", gem.tier()).withStyle(ChatFormatting.DARK_GRAY));
            if (gem.lean() != StaffStats.Lean.NONE) third.add(Component.translatable(K + "lean." + gem.lean().name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.DARK_GRAY));
            if (StaffStats.flawless(item)) third.add(Component.translatable(K + "flawless", StaffStats.FLAWLESS_FULL).withStyle(ChatFormatting.DARK_GRAY));
            out.add(join(third));
            return out;
        }
        Element magic = StaffStats.magicGem(item);
        if (magic != null) {
            MutableComponent head = Component.translatable(K + "gem", magic.title()).withStyle(ChatFormatting.GRAY);
            if (magic.highEnd()) head.append(Component.translatable(K + "high_end", Element.HIGH_END_LEVEL).withStyle(ChatFormatting.DARK_GRAY));
            out.add(head);
            out.add(Component.translatable(K + "arcane_only").withStyle(ChatFormatting.DARK_GRAY));
            return out;
        }
        Runes.Rune rune = Runes.of(item);
        if (rune != null) {
            MutableComponent fits = Component.empty();
            for (Element e : rune.fits()) fits.append(fits.getSiblings().isEmpty() ? "" : ", ").append(e.title());
            out.add(Component.translatable(K + "rune", Component.translatable("spell.mechanical." + rune.spell().id()).withColor(rune.spell().element().colour()), Runes.INSCRIBE_LEVEL)
                    .withStyle(ChatFormatting.GRAY));
            out.add(Component.translatable(K + "rune_fits", fits).withStyle(ChatFormatting.GRAY));
            return out;
        }
        if (item == com.mechanical.people.MagicGoods.RUNED_CORE.get()) {
            out.add(Component.translatable(K + "core", Runes.CORE_LEVEL).withStyle(ChatFormatting.GRAY));
            return out;
        }
        double dust = StaffStats.dust(item);
        if (dust > 0) out.add(Component.translatable(K + "dust", Component.literal("×" + num(dust)).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
        return out;
    }

    private static Component stat(String key, String value) {
        return Component.translatable(K + key, Component.literal(value).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.BLUE);
    }

    private static Component affinity(Element e, double v) {
        MutableComponent c = Component.empty().append(e.title()).append(Component.literal(" +" + num(v) + "%").withStyle(ChatFormatting.WHITE));
        if (e.highEnd()) c.append(Component.translatable(K + "high_end", Element.HIGH_END_LEVEL).withStyle(ChatFormatting.DARK_GRAY));
        return c;
    }

    private static Component join(List<Component> parts) {
        MutableComponent out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
            out.append(parts.get(i));
        }
        return out;
    }

    /** 6, 0.3, 8.75: no trailing zeros. */
    static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.2f", v).replaceAll("0+$", "");
    }

    private StaffTooltips() {}
}
