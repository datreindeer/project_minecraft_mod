package com.mechanical.client.people;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Spoken lines (scripts/gen_voices.py): the sound event mechanical:voice.&lt;lang key&gt; belongs to the words of that key. */
final class Voices {
    /** Starts the voice for these words: the last of their lang keys that has a clip, so a longer speech wins. Null if none. */
    static @Nullable SoundInstance play(Component words) {
        Identifier clip = find(words);
        if (clip == null) return null;
        SoundInstance sound = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(clip), 1.0F, 1.0F);
        Minecraft.getInstance().getSoundManager().play(sound);
        return sound;
    }

    static void stop(@Nullable SoundInstance sound) {
        if (sound != null) Minecraft.getInstance().getSoundManager().stop(sound);
    }

    private static @Nullable Identifier find(Component words) {
        Identifier found = null;
        if (words.getContents() instanceof TranslatableContents t) {
            Identifier id = Identifier.fromNamespaceAndPath(Mechanical.MODID, "voice." + t.getKey());
            if (Minecraft.getInstance().getSoundManager().getSoundEvent(id) != null) found = id;
        }
        for (Component part : words.getSiblings()) {
            Identifier id = find(part);
            if (id != null) found = id;
        }
        return found;
    }

    private Voices() {}
}
