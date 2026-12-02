package com.mechanical.client.people;

import java.util.List;
import java.util.function.Supplier;

import com.mechanical.people.OakQuests;
import com.mechanical.people.QuestSync;
import com.mechanical.people.StoneWatchers;

import net.minecraft.world.item.ItemStack;

/** The NPC quest lines the player has met, as the server last told the quest screen (QuestSync): oak, mayors (one per town), watcher. */
public final class NpcQuestLines {
    /** {@code kind} is oak, mayor or watcher; {@code style} is null for the Oak Folk and the Watchers. */
    public record Line(String kind, OakQuests.Open open, OakQuestScreen.Style style, Supplier<ItemStack> icon) {
        public List<OakQuests.Quest> quests() {
            return style != null ? style.quests() : open.line().quests();
        }
    }

    private static List<Line> lines = List.of();

    static void set(List<QuestSync.Entry> entries, OakQuestScreen.Style mayor) {
        lines = entries.stream().map(e -> new Line(e.kind(), e.open(), e.kind().equals("mayor") ? mayor : null,
                e.kind().equals("mayor") ? mayor.medal() : () -> new ItemStack(e.kind().equals("watcher") ? StoneWatchers.WATCHERS_HEART.get()
                        : e.kind().equals("wizard") ? com.mechanical.people.MagicGoods.SEERS_EYE.get() : com.mechanical.people.OakFolk.VERDANT_STAFF.get()))).toList();
    }

    static void clear() {
        lines = List.of();
    }

    public static List<Line> all() {
        return lines;
    }

    private NpcQuestLines() {}
}
