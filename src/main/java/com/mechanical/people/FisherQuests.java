package com.mechanical.people;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.mechanical.Coins;
import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.skills.Skills;
import com.mechanical.skills.Skill;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The fisherman's small errands (docs/fisherman-plan.md): bring so many of one fish, get a few coins and fishing experience; the
 * next errand comes {@link #WAIT} days later. Progress belongs to the player's tribe (clan.Clans#sharerOf). After the last
 * of the ten he gives a rod. A player thrown out of the cottage at night ({@link #anger}) gets nothing for {@link #ANGER} days.
 * The line is told in his talk screen: asking, handing in (whatever fish is carried) and paying are one right-click.
 */
public final class FisherQuests extends SavedData {
    public static final int WAIT = 3, ANGER = 3, DAY = 24000;

    /** {@code rod}: given with the coins, or null. */
    public record Quest(Supplier<? extends Item> fish, int count, int copper, Supplier<? extends Item> rod) {}

    public static final List<Quest> QUESTS = List.of(
            new Quest(Mechanical.WHOLE_COD, 4, 6, null),
            new Quest(Mechanical.WHOLE_SALMON, 3, 8, null),
            new Quest(com.mechanical.wildlife.coast.CoastFauna.WHOLE_PIKE, 2, 10, null),
            new Quest(Mechanical.WHOLE_COD, 8, 12, null),
            new Quest(Mechanical.WHOLE_SALMON, 5, 16, Mechanical.BONE_HOOK_FISHING_ROD),
            new Quest(com.mechanical.wildlife.coast.CoastFauna.WHOLE_PIKE, 4, 20, null),
            new Quest(Mechanical.WHOLE_SALMON, 8, 24, null),
            new Quest(com.mechanical.wildlife.coast.CoastFauna.WHOLE_STURGEON, 1, 30, null),
            new Quest(Mechanical.WHOLE_COD, 16, 24, null),
            new Quest(com.mechanical.wildlife.coast.CoastFauna.WHOLE_STURGEON, 2, 40, com.mechanical.BronzeTools.BRONZE_HOOK_FISHING_ROD));

    /** How far a tribe has come: errands done and the day the next may be asked. */
    public record Progress(int stage, long ready) {
        static final Codec<Progress> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("stage").forGetter(Progress::stage), Codec.LONG.fieldOf("ready").forGetter(Progress::ready)).apply(i, Progress::new));
    }

    private record Saved(Map<UUID, Progress> progress, Map<UUID, Long> angry) {}

    private static final Codec<FisherQuests> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Progress.CODEC).optionalFieldOf("progress", Map.of()).forGetter((FisherQuests q) -> q.progress),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("angry", Map.of()).forGetter((FisherQuests q) -> q.angry))
            .apply(i, FisherQuests::new));
    private static final SavedDataType<FisherQuests> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "fisher_quests"),
            () -> new FisherQuests(Map.of(), Map.of()), CODEC);

    private final Map<UUID, Progress> progress;
    /** Player -> the day they may be spoken to again. */
    private final Map<UUID, Long> angry;

    private FisherQuests(Map<UUID, Progress> progress, Map<UUID, Long> angry) {
        this.progress = new HashMap<>(progress);
        this.angry = new HashMap<>(angry);
    }

    private static FisherQuests get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    static long today(ServerLevel level) {
        return level.getGameTime() / DAY;
    }

    public static Progress of(ServerPlayer player) {
        return get(player.level()).progress.getOrDefault(com.mechanical.clan.Clans.sharerOf(player), new Progress(0, 0));
    }

    /** For tests and commands: put the player's tribe at this point. */
    public static void set(ServerPlayer player, int stage, long ready) {
        FisherQuests q = get(player.level());
        q.progress.put(com.mechanical.clan.Clans.sharerOf(player), new Progress(stage, ready));
        q.setDirty();
    }

    /** Clans#carryQuests: {@code from}'s progress becomes {@code to}'s; {@code joining}: the further of the two. */
    public static void carry(net.minecraft.server.MinecraftServer server, UUID from, UUID to, boolean joining) {
        FisherQuests q = get(server.overworld());
        Progress p = q.progress.get(from);
        if (p == null) return;
        q.progress.merge(to, p, (old, in) -> joining && old.stage() >= in.stage() ? old : in);
        q.setDirty();
    }

    /** The family is angry with {@code player}: no talk and no errands for {@link #ANGER} days. */
    public static void anger(ServerLevel level, ServerPlayer player) {
        FisherQuests q = get(level);
        q.angry.put(player.getUUID(), today(level) + ANGER);
        q.setDirty();
    }

    public static boolean angry(ServerLevel level, ServerPlayer player) {
        Long until = get(level).angry.get(player.getUUID());
        return until != null && today(level) < until;
    }

    private static ServerLevel level(ServerPlayer p) {
        return (ServerLevel) p.level();
    }

    /** The fisherman talks to {@code player}: asks for the next fish, or takes what is carried and pays. */
    static void talk(ServerPlayer player, FisherFolk fisher) {
        ServerLevel level = level(player);
        FirePit.award(player, "wilderness/fisher_family");
        if (angry(level, player)) {
            TribeDialog.open(player, fisher, Component.translatable("talk.mechanical.fisher.angry"), 0);
            return;
        }
        Progress p = of(player);
        if (p.stage() >= QUESTS.size()) {
            TribeDialog.open(player, fisher, Component.translatable("talk.mechanical.fisher.done"), 0);
            return;
        }
        Quest q = QUESTS.get(p.stage());
        Component fish = new ItemStack(q.fish().get()).getHoverName();
        if (today(level) < p.ready()) {
            TribeDialog.open(player, fisher, Component.translatable("talk.mechanical.fisher.wait"), 0);
            return;
        }
        if (count(player.getInventory(), q.fish().get()) < q.count()) {
            TribeDialog.open(player, fisher, Component.translatable("talk.mechanical.fisher.ask." + p.stage() % 3, q.count(), fish, q.copper()), 0);
            return;
        }
        boolean last = pay(player, p, q);
        TribeDialog.open(player, fisher, Component.translatable(last ? "talk.mechanical.fisher.last" : "talk.mechanical.fisher.thanks", q.copper()), 0);
    }

    /** Takes the fish, pays, and moves the tribe on (also for tests). Returns whether that was the last errand. */
    public static boolean pay(ServerPlayer player, Progress p, Quest q) {
        ServerLevel level = level(player);
        take(player.getInventory(), q.fish().get(), q.count());
        set(player, p.stage() + 1, today(level) + WAIT);
        Coins.give(player, q.copper());
        Skills.addXp(player, Skill.FISHING, 30 + 15 * p.stage());
        if (q.rod() != null) Coins.hand(player, new ItemStack(q.rod().get()));
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.0F);
        FirePit.award(player, "wilderness/fisher_quest");
        boolean last = p.stage() + 1 == QUESTS.size();
        if (last) FirePit.award(player, "wilderness/fisher_friend");
        return last;
    }

    public static int stage(ServerPlayer player) {
        return of(player).stage();
    }

    public static Progress progress(ServerPlayer player) {
        return of(player);
    }

    private static int count(Inventory inv, Item item) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
        return n;
    }

    private static void take(Inventory inv, Item item, int n) {
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(item)) continue;
            int t = Math.min(n, s.getCount());
            s.shrink(t);
            n -= t;
        }
        inv.setChanged();
    }
}
