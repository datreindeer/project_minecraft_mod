package com.mechanical.client.people;

import java.util.ArrayDeque;
import java.util.Deque;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.people.Capling;
import com.mechanical.people.FisherFolk;
import com.mechanical.people.LindholtFolk;
import com.mechanical.people.Tribesperson;
import com.mechanical.people.Wizard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;

/**
 * Spoken lines (scripts/gen_voices.py): the sound event mechanical:voice.&lt;lang key&gt; belongs to the words of that key.
 * One instance reads some words aloud, their clips one after the other; call {@link #tick} while it is on screen.
 */
final class Voices {
    private final Deque<Identifier> queue = new ArrayDeque<>();
    private @Nullable SoundInstance sound;

    private final String who;

    /** Starts reading these words, or null if none of their lang keys has a clip. */
    static @Nullable Voices play(Component words) {
        return play(words, "");
    }

    /** {@code who}: "man." or "woman." where the same words have a clip per sex, else "". */
    static @Nullable Voices play(Component words, String who) {
        Voices voices = new Voices(who);
        voices.find(words);
        if (voices.queue.isEmpty()) return null;
        voices.tick();
        return voices;
    }

    /** The prefix of {@code speaker}'s own clips. Only the wandering Wizard: not the town wizard, Guild Master or Eldrin. */
    static String who(@Nullable Entity speaker) {
        return speaker instanceof Tribesperson t ? t.voiceName() + "."
                : speaker instanceof Capling c ? c.voiceName() + "."
                : speaker instanceof FisherFolk f ? "fisher_" + new String[] {"man", "wife", "child"}[f.kind()] + "."
                : speaker instanceof LindholtFolk l ? "lindholt_" + l.kindName() + "."
                : speaker != null && speaker.getClass() == Wizard.class ? "wizard." : "";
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
            Identifier id = Identifier.fromNamespaceAndPath(Mechanical.MODID, "voice." + who + t.getKey());
            if (Minecraft.getInstance().getSoundManager().getSoundEvent(id) != null) queue.add(id);
            for (Object arg : t.getArgs()) if (arg instanceof Component c) find(c); // a quest's name ends its line
        }
        for (Component part : words.getSiblings()) find(part);
    }

    private Voices(String who) {
        this.who = who;
    }
}
