package com.mechanical.client.people;

import java.util.ArrayDeque;
import java.util.Deque;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * Spoken lines (scripts/gen_voices.py): the sound event mechanical:voice.&lt;lang key&gt; belongs to the words of that key.
 * One instance reads some words aloud, their clips one after the other; call {@link #tick} while it is on screen.
 */
final class Voices {
    private final Deque<Identifier> queue = new ArrayDeque<>();
    private @Nullable SoundInstance sound;

    /** Starts reading these words, or null if none of their lang keys has a clip. */
    static @Nullable Voices play(Component words) {
        Voices voices = new Voices();
        voices.find(words);
        if (voices.queue.isEmpty()) return null;
        voices.tick();
        return voices;
    }

    void tick() {
        SoundManager sounds = Minecraft.getInstance().getSoundManager();
        if (queue.isEmpty() || sound != null && sounds.isActive(sound)) return;
        sound = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(queue.poll()), 1.0F, 1.0F);
        sounds.play(sound);
    }

    void stop() {
        queue.clear();
        if (sound != null) Minecraft.getInstance().getSoundManager().stop(sound);
    }

    private void find(Component words) {
        if (words.getContents() instanceof TranslatableContents t) {
            Identifier id = Identifier.fromNamespaceAndPath(Mechanical.MODID, "voice." + t.getKey());
            if (Minecraft.getInstance().getSoundManager().getSoundEvent(id) != null) queue.add(id);
        }
        for (Component part : words.getSiblings()) find(part);
    }

    private Voices() {}
}
