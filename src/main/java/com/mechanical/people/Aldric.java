package com.mechanical.people;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.attachment.AttachmentType;

/**
 * Old Aldric of Lindholt (docs/wardens-clearing-plan.md §9, §10): the whole saga of The Old Ward, one chapter each time a player
 * sits down with him, in order: the Ward raised, the Ward fallen, The Wardens' Clearing, and the curse that keeps the Wood's
 * folk in. Eldrin sends players to him. Once the last chapter is told the player has heard the whole saga
 * (stone_age/aldric_saga) and {@link #CURSE_TOLD} hears of it.
 */
public final class Aldric {
    /** The chapters, each a list of paragraph keys (talk.mechanical.aldric.&lt;key&gt;; the talk screen pages them). */
    static final List<List<String>> CHAPTERS = List.of(
            List.of("raised.0", "raised.1", "raised.2"),
            List.of("fallen.0", "fallen.1", "fallen.2"),
            List.of("clearing.0", "clearing.1"),
            List.of("curse.0", "curse.1", "curse.2", "curse.3"));

    /** How many chapters this player has been told (kept through death). */
    public static final Supplier<AttachmentType<Integer>> HEARD = Mechanical.ATTACHMENTS.register("aldric_saga",
            () -> AttachmentType.<Integer>builder(() -> 0).serialize(Codec.INT.fieldOf("chapters")).copyOnDeath().build());

    /**
     * For the main quest (feat/ward-curse): called with each player the moment Aldric has told them the curse, the saga's last
     * chapter. Add a listener at mod construction; {@link #heardCurse} answers the same question later.
     */
    public static final List<Consumer<ServerPlayer>> CURSE_TOLD = new CopyOnWriteArrayList<>();

    /** Whether Aldric has told {@code player} the whole saga, the curse included. */
    public static boolean heardCurse(ServerPlayer player) {
        return player.getData(HEARD) >= CHAPTERS.size();
    }

    static void init() {} // registers HEARD in time

    static void talk(ServerPlayer sp, LindholtFolk aldric) {
        Component insignia = WardMemories.handIn(sp, "aldric"); // an Old Ward Insignia in hand: its story before the saga
        if (insignia != null) {
            TribeDialog.open(sp, aldric, insignia, 0);
            return;
        }
        int told = sp.getData(HEARD);
        if (told >= CHAPTERS.size()) {
            TribeDialog.open(sp, aldric, Component.translatable("talk.mechanical.aldric.again." + aldric.getRandom().nextInt(3)), 0);
            return;
        }
        List<String> keys = CHAPTERS.get(told);
        Component[] more = new Component[keys.size() - 1];
        for (int i = 1; i < keys.size(); i++) more[i - 1] = Component.translatable("talk.mechanical.aldric." + keys.get(i));
        Component first = Component.translatable("talk.mechanical.aldric." + keys.get(0));
        // the first time he greets; between chapters he says there is more to tell
        if (told == 0) first = NpcTalk.join(Component.translatable("talk.mechanical.aldric.greet"), first);
        Component text = NpcTalk.join(first, more);
        if (told + 1 < CHAPTERS.size()) text = NpcTalk.join(text, Component.translatable("talk.mechanical.aldric.more"));
        TribeDialog.open(sp, aldric, text, 0);
        sp.setData(HEARD, told + 1);
        if (told + 1 == CHAPTERS.size()) {
            FirePit.award(sp, "stone_age/aldric_saga");
            for (Consumer<ServerPlayer> l : CURSE_TOLD) l.accept(sp);
        }
    }

    private Aldric() {}
}
