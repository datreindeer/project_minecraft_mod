package com.mechanical.magic;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The kinds of magic (docs/staff-crafting-plan.md, "Element"): 12 base elements from common gems and woods, and 7 high-end
 * ones from magic gems, the Wizards' stones and Moonwood, which only count from MAGIC 50.
 */
public enum Element {
    FIRE(0xE8542A, false), WATER(0x3A78E0, false), ICE(0x9ED8F2, false), EARTH(0x8A6238, false), WIND(0xD4EAD2, false),
    LIGHTNING(0xF4EC8A, false), NATURE(0x4CAE48, false), LIGHT(0xF0C040, false), SHADOW(0x5A2E78, false), DEATH(0x8A9A7A, false),
    BLOOD(0x8E1626, false), ARCANE(0xA060E8, false),
    RIFT(0xC0306A, true), SOUL(0x7AE0D8, true), MIND(0xE08AE8, true), CELESTIAL(0xC8D8FF, true), MOON(0xB4C8F0, true),
    DAWN(0xFFB070, true), EMBER(0xFF7A1E, true);

    /** MAGIC level a high-end element starts to count at. */
    public static final int HIGH_END_LEVEL = 50;

    public static final Codec<Element> CODEC = Codec.stringResolver(Element::key, Element::byKey);
    public static final StreamCodec<ByteBuf, Element> STREAM = ByteBufCodecs.VAR_INT.map(i -> values()[i], Element::ordinal);

    private final int colour;
    private final boolean highEnd;

    Element(int colour, boolean highEnd) {
        this.colour = colour;
        this.highEnd = highEnd;
    }

    public int colour() {
        return colour;
    }

    public boolean highEnd() {
        return highEnd;
    }

    /** Saved under this key (staff tooltips, later spells), so never rename. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    private static @Nullable Element byKey(String key) {
        for (Element e : values()) if (e.key().equals(key)) return e;
        return null;
    }

    public Component title() {
        return Component.translatable("element.mechanical." + key()).withColor(colour);
    }
}
