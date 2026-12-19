package com.mechanical.people;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.mechanical.AncientOak;
import com.mechanical.Coins;
import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The Oak Folk's quest line (F4): {@link #QUESTS}, handed out one at a time by the keeper (right-click, screen
 * client.people.OakQuestScreen). Each asks for items, brought in any number of hand-ins; the progress belongs to the
 * player's tribe (clan.Clans#sharerOf: shared by all members) or to the player outside one, saved here. Each finished
 * quest gives its reward to whoever handed in the last of it, and raises the standing with the Oak Folk. Falling to a
 * hostile standing ({@link #close}, from Tribe#addReputation) closes the line for good. Rewards: docs/ages (F4 table).
 * The Stone Watchers (StoneWatchers) use the same machinery for a line of their own ({@link Line#WATCHERS}, saved apart),
 * which a hostile standing only pauses. The methods without a {@link Line} are the Oak Folk's.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class OakQuests extends SavedData {
    /** What a quest asks: items handed in, waystone pairs travelled, large wild game butchered, monsters slain, a skill level (the mayor's)
     * or a fee paid to someone else (the Mage Guild's, GuildMaster): never handed in to the giver. PLANT: a Mother's Acorn grown
     * into a full sacred grove (OakGrove, {@link #groveGrown}). */
    public enum Task { BRING, PAIRS, BUTCHER, BOSS, SLAY, SKILL, BEACONS, FEE, PLANT, /** the town guilds' (village.GuildQuests) */ HUNT, CONTEST,
        /** the town notice board's (village.TownNotices): a cart seen safe to a village, someone lost brought home; the lord's chain: a town defended */ ESCORT, FIND, DEFEND }

    /** One quest: {@code count} of its task (for {@link Task#BRING} of {@code item}, else that is just its icon); get {@code rewards}. */
    public record Quest(String id, Task task, Supplier<? extends Item> item, int count, List<Supplier<ItemStack>> rewards) {
        public Quest(String id, Supplier<? extends Item> item, int count, List<Supplier<ItemStack>> rewards) {
            this(id, Task.BRING, item, count, rewards);
        }
    }

    public static final int STANDING_PER_QUEST = 4;

    private static Supplier<ItemStack> give(Supplier<? extends Item> item, int n) {
        return () -> new ItemStack(item.get(), n);
    }

    /**
     * The line (docs/oak-quest-plan.md): the Mother Oak is failing, the Elkwight is her enemy, and the line ends in a new grove.
     * Each step sends the player somewhere else in the world. Step 5 takes the Mother's Acorn and gives it back blessed (the
     * same item), to be planted in step 6. harvest_wreath ... mothers_acorn come from OakGifts / OakGrove, looked up by id.
     */
    public static final List<Quest> QUESTS = List.of(
            new Quest("wreath", oak("harvest_wreath"), 1, List.of(give(oak("keepers_salve"), 4))),
            new Quest("idol", oak("sunken_idol"), 1, List.of(give(oak("light_bearers_candle"), 1))),
            new Quest("comb", com.mechanical.folklore.Beings.HULDRA_COMB, 1, List.of(give(oak("sprite_glass"), 1))),
            new Quest("stag", com.mechanical.wildlife.elkwight.Elkwights.ANTLER_CROWN_ITEM, 1, List.of(give(OakFolk.ANCIENT_RITUAL_KNIFE, 1))),
            new Quest("acorn", oak("mothers_acorn"), 1, List.of(give(oak("mothers_acorn"), 1))), // handed back, blessed
            new Quest("grove", Task.PLANT, oak("mothers_acorn"), 1, List.of(give(OakFolk.VERDANT_STAFF, 1)))); // + Friend of the Oak

    /** An item of the Oak Folk's own by id (mechanical:{@code id}), looked up when needed. */
    private static Supplier<Item> oak(String id) {
        return () -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, id));
    }

    /** The Wizard Order's line: collect magic goods (rewards and prices: {@link WizardGoods}). */
    public static final List<Quest> WIZARD_QUESTS = WizardGoods.QUESTS;

    /** The Stone Watchers' line, hard: travel and the hunt between flawless gems and the rarest magic. One line for every Watcher. */
    public static final List<Quest> WATCHER_QUESTS = List.of(
            new Quest("paths", Task.PAIRS, () -> com.mechanical.worldgen.Waystones.WAYSTONE.get().asItem(), 2, List.of(give(StoneWatchers.HOMEWARD_RUNE, 2))),
            new Quest("amethysts", rare("flawless_amethyst"), 4, List.of(give(StoneWatchers.WAYFINDER_EYE, 1))),
            new Quest("hunt", Task.BUTCHER, () -> Mechanical.FLINT_KNIFE.get(), 10, List.of(give(Coins.GOLD_COIN, 5))),
            new Quest("embers", rare("wisp_ember"), 8, List.of(give(StoneWatchers.HOMEWARD_RUNE, 3))),
            new Quest("string", rare("nacken_string"), 1, List.of(give(StoneWatchers.WAYSTONE_AMULET, 1), give(StoneWatchers.HOMEWARD_RUNE, 5))), // one a year per player (Nacken#gift)
            // trials 6 to 9 lie inside the Rift: each opens the gate after it (rift/RiftQuests)
            new Quest("rift_embers", () -> com.mechanical.rift.RiftQuests.EMBER_SHARD.get(), 12,
                    List.of(give(() -> AncientOak.ANCIENT_AMBER.get().asItem(), 1), give(rare("rough_bleedstone"), 3))),
            new Quest("rift_beacons", Task.BEACONS, () -> com.mechanical.rift.RiftQuests.beaconIcon(), 4, List.of(give(rare("rough_duskglass"), 2), give(rare("umbrite_nugget"), 4))),
            new Quest("rift_seals", () -> com.mechanical.rift.RiftQuests.SEAL_FRAGMENT.get(), 3,
                    List.of(give(rare("umbrite_ingot"), 1), give(rare("runed_shard"), 3), give(Coins.GOLD_COIN, 8))),
            new Quest("rift_sigil", () -> com.mechanical.rift.RiftQuests.WARDEN_SIGIL.get(), 1,
                    List.of(give(StoneWatchers.WATCHERS_HEART, 1))),
            // shortcut: nothing completes BOSS yet. The boss behind the Corrupt Waystone and its reward (two stable
            // waystones) come with that dimension: complete the quest from its death and fill in the rewards then
            new Quest("rift", Task.BOSS, () -> com.mechanical.worldgen.CorruptWaystones.STONE.get().asItem(), 1, List.of()));

    private static Supplier<Item> rare(String id) {
        return () -> StoneWatchers.item(id);
    }

    /** Whose quest line: its tribe and its lang prefix ({@code quest.mechanical.<key>.<id>}). */
    public enum Line {
        OAK(Tribe.OAK, "oak"), WATCHERS(Tribe.WATCHERS, "watcher"), WIZARDS(Tribe.WIZARDS, "wizard");

        public final UUID tribe;
        public final String key;

        Line(UUID tribe, String key) {
            this.tribe = tribe;
            this.key = key;
        }

        public List<Quest> quests() {
            return this == OAK ? QUESTS : this == WATCHERS ? WATCHER_QUESTS : WIZARD_QUESTS;
        }
    }

    /** A tribe's (or lone player's) place in the line: quests done, items brought for the current one, closed for good. */
    public record Progress(int stage, int delivered, boolean closed) {
        static final Codec<Progress> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("stage").forGetter(Progress::stage), Codec.INT.fieldOf("delivered").forGetter(Progress::delivered),
                Codec.BOOL.fieldOf("closed").forGetter(Progress::closed)).apply(i, Progress::new));
        static final Progress START = new Progress(0, 0, false);

        public boolean finished(Line line) {
            return stage >= line.quests().size();
        }

        public boolean finished() {
            return finished(Line.OAK);
        }
    }

    static final Codec<OakQuests> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Progress.CODEC).xmap(OakQuests::new, q -> q.progress);
    /** The line as reworked in 2026-12 (six steps): everyone starts over; the old file (oak_quests) is left as it was. */
    private static final SavedDataType<OakQuests> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "oak_quests_v2"),
            () -> new OakQuests(Map.of()), CODEC);

    private static final SavedDataType<OakQuests> WATCHER_TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "watcher_quests"),
            () -> new OakQuests(Map.of()), CODEC);

    /** The Order's line as reworked in v0.323.0; the old one ({@link #OLD_WIZARD_TYPE}) is carried over once ({@link #fromOldWizardLine}). */
    private static final SavedDataType<OakQuests> WIZARD_TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "wizard_quests_v2"),
            () -> new OakQuests(Map.of()), CODEC);
    private static final SavedDataType<OakQuests> OLD_WIZARD_TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "wizard_quests"),
            () -> new OakQuests(Map.of()), CODEC);

    private final Map<UUID, Progress> progress;

    private OakQuests(Map<UUID, Progress> progress) {
        this.progress = new HashMap<>(progress);
    }

    static OakQuests get(Line line, MinecraftServer server) {
        var storage = server.overworld().getDataStorage();
        if (line != Line.WIZARDS) return storage.computeIfAbsent(line == Line.OAK ? TYPE : WATCHER_TYPE);
        OakQuests data = storage.get(WIZARD_TYPE);
        if (data == null) { // first load since the rework: carry the old line's progress over (the old file is left as it was)
            OakQuests old = storage.get(OLD_WIZARD_TYPE);
            Map<UUID, Progress> moved = new HashMap<>();
            if (old != null) old.progress.forEach((who, p) -> moved.put(who, fromOldWizardLine(p)));
            storage.set(WIZARD_TYPE, data = new OakQuests(moved));
        }
        return data;
    }

    /**
     * Old Order line (dust, shards, eye, two Runes of Flame, three Runed Shards) to the new one (dust, shards, eye, Runed Core,
     * Mage Guild): the first three tasks are the same and keep what was brought; anyone past them, finished included, stands
     * at the Runed Core with nothing brought (old hand-ins were other items), so they still earn the Atlas Charm and the guild.
     */
    static Progress fromOldWizardLine(Progress old) {
        return old.stage() < 3 ? old : new Progress(3, 0, old.closed());
    }

    /** The progress {@code player} shares with their tribe. */
    public static Progress of(Line line, Player player) {
        if (!(player.level() instanceof ServerLevel level)) return Progress.START;
        return get(line, level.getServer()).progress.getOrDefault(com.mechanical.clan.Clans.sharerOf(player), Progress.START);
    }

    public static Progress of(Player player) {
        return of(Line.OAK, player);
    }

    /** For game tests: put the player's tribe at this point of the line (null: forget it). */
    static void set(Line line, Player player, Progress p) {
        OakQuests data = get(line, ((ServerLevel) player.level()).getServer());
        if (p == null) data.progress.remove(com.mechanical.clan.Clans.sharerOf(player));
        else data.progress.put(com.mechanical.clan.Clans.sharerOf(player), p);
        data.setDirty();
    }

    static void set(Player player, Progress p) {
        set(Line.OAK, player, p);
    }

    /**
     * Clans#carryQuests: {@code from}'s progress becomes {@code to}'s; {@code joining}: the further of the two, and a line is only
     * closed if it was for both.
     */
    public static void carry(MinecraftServer server, UUID from, UUID to, boolean joining) {
        for (Line line : Line.values()) {
            OakQuests data = get(line, server);
            Progress p = data.progress.get(from);
            if (p == null) continue;
            Progress old = data.progress.getOrDefault(to, Progress.START);
            boolean further = p.stage() != old.stage() ? p.stage() > old.stage() : p.delivered() > old.delivered();
            Progress best = further ? p : old;
            data.progress.put(to, joining ? new Progress(best.stage(), best.delivered(), p.closed() && old.closed()) : p);
            data.setDirty();
        }
    }

    /** For /rift ready: the player's tribe has the first five trials behind it, so the corrupt stone lets it through.
     * False if it is already that far or further, and then nothing is touched. */
    public static boolean skipToRift(Player player) {
        int first = 0;
        while (!WATCHER_QUESTS.get(first).id().startsWith("rift_")) first++;
        if (of(Line.WATCHERS, player).stage() >= first) return false;
        set(Line.WATCHERS, player, new Progress(first, 0, false));
        return true;
    }

    /** The last trial: the lord of the other side is dead, and the player's tribe has walked home. */
    public static void completeRift(Player player) {
        Progress p = of(Line.WATCHERS, player);
        if (p.stage() != WATCHER_QUESTS.size() - 1) return;
        set(Line.WATCHERS, player, new Progress(p.stage() + 1, 0, false));
        Tribe.of(Tribe.WATCHERS).addReputation(player, STANDING_PER_QUEST);
        player.sendSystemMessage(Component.translatable("message.mechanical.watcher_quest.done",
                Component.translatable("quest.mechanical.watcher.rift")));
    }

    /** A hostile standing with the Oak Folk: their quest line is closed to this player's tribe for good. */
    static void close(Player player) {
        if (!(player.level() instanceof ServerLevel)) return;
        Progress p = of(player);
        if (!p.closed()) set(player, new Progress(p.stage(), p.delivered(), true));
    }

    /** Closed for good, or hostile right now. */
    public static boolean closed(Line line, Player player) {
        return of(line, player).closed() || Tribe.of(line.tribe).hostileTo(player);
    }

    public static boolean closed(Player player) {
        return closed(Line.OAK, player);
    }

    /**
     * Brings what the player carries of the current quest's item (up to what is still missing). Finishing it gives the
     * rewards to this player and moves the line on. Returns how many items were taken.
     */
    public static int handIn(Line line, Player player) {
        Progress p = of(line, player);
        if (closed(line, player) || p.finished(line)) return 0;
        Quest q = line.quests().get(p.stage());
        // BRING takes from the inventory; the others only report what has been done
        int taken = q.task() == Task.BRING ? take(player.getInventory(), q.item().get(), q.count() - p.delivered()) : 0;
        int delivered = q.task() == Task.BRING ? p.delivered() + taken : done(q, p, player);
        if (taken == 0 && (q.task() == Task.BRING || delivered < q.count())) return 0;
        if (delivered < q.count()) {
            set(line, player, new Progress(p.stage(), delivered, false));
            return taken;
        }
        set(line, player, new Progress(p.stage() + 1, 0, false));
        for (Supplier<ItemStack> r : q.rewards()) player.getInventory().placeItemBackInInventory(r.get(), net.minecraft.util.Prediction.SERVER_ONLY);
        Tribe.of(line.tribe).addReputation(player, STANDING_PER_QUEST);
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.0F);
        player.sendSystemMessage(Component.translatable("message.mechanical." + line.key + "_quest.done",
                Component.translatable("quest.mechanical." + line.key + "." + q.id())));
        if (line == Line.OAK && p.stage() + 1 == QUESTS.size()) OakFolk.befriend(player); // the new grove planted
        if (player instanceof ServerPlayer sp) {
            if (line == Line.OAK) TribeVisits.award(sp, "oak_" + q.id());
            else if (line == Line.WIZARDS) com.mechanical.FirePit.award(sp, "folklore/wizard_quest");
            else com.mechanical.FirePit.award(sp, "wilderness/watcher_quest");
        }
        return q.task() == Task.BRING ? taken : q.count();
    }

    /** How far {@code player} has come on {@code q}: pairs are their own travels, the rest is the shared progress. */
    private static int done(Quest q, Progress p, Player player) {
        if (q.task() == Task.BEACONS && player instanceof ServerPlayer sp)
            return Math.min(q.count(), com.mechanical.rift.RiftQuests.beaconsLit(sp));
        return q.task() == Task.PAIRS ? Math.min(q.count(), com.mechanical.worldgen.Waystones.pairsUsed(player)) : p.delivered();
    }

    /** A body butchered to the end (CarcassEntity): counts for a Watchers' hunt in progress, if it was large wild game. */
    public static void butchered(Player player, net.minecraft.world.entity.EntityType<?> animal) {
        Progress p = of(Line.WATCHERS, player);
        if (!(player.level() instanceof ServerLevel) || p.finished(Line.WATCHERS) || closed(Line.WATCHERS, player)) return;
        Quest q = WATCHER_QUESTS.get(p.stage());
        if (q.task() != Task.BUTCHER || p.delivered() >= q.count() || !largeGame(animal)) return;
        set(Line.WATCHERS, player, new Progress(p.stage(), p.delivered() + 1, false));
        player.sendSystemMessage(Component.translatable("message.mechanical.watcher_quest.hunt", p.delivered() + 1, q.count()));
    }

    /** A sacred grove planted by the tribe (or lone player) {@code sharer} has fully grown (OakGrove): if its current Oak quest
     * is {@link Task#PLANT}, that quest is done and waits at the Keeper to be claimed (handIn). The planter may be offline. */
    public static boolean groveGrown(MinecraftServer server, UUID sharer) {
        OakQuests data = get(Line.OAK, server);
        Progress p = data.progress.getOrDefault(sharer, Progress.START);
        if (p.closed() || p.finished(Line.OAK)) return false;
        Quest q = QUESTS.get(p.stage());
        if (q.task() != Task.PLANT || p.delivered() >= q.count()) return false;
        data.progress.put(sharer, new Progress(p.stage(), q.count(), false));
        data.setDirty();
        return true;
    }

    /** At least 1.4 blocks long or tall, and wild: no farm animals, undead or birds. */
    static boolean largeGame(net.minecraft.world.entity.EntityType<?> animal) {
        return Math.max(animal.getWidth(), animal.getHeight()) >= 1.4F && !com.mechanical.Butchery.isDomestic(animal)
                && !com.mechanical.Birds.isBird(animal)
                && com.mechanical.Butchery.yieldFor(animal).meat().get() != net.minecraft.world.item.Items.ROTTEN_FLESH;
    }

    public static int handIn(Player player) {
        return handIn(Line.OAK, player);
    }

    private static int take(Inventory inv, Item item, int max) {
        int taken = 0;
        for (int i = 0; i < inv.getContainerSize() && taken < max; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(item)) continue;
            int n = Math.min(s.getCount(), max - taken);
            s.shrink(n);
            taken += n;
        }
        if (taken > 0) inv.setChanged();
        return taken;
    }

    // ---- the screen ----

    /** Server -> client: open (or refresh) the quest screen for the keeper or Stone Watcher {@code entity}. */
    public record Open(int entity, Component name, int stage, int delivered, boolean closed, int standing, Line line) implements CustomPacketPayload {
        public Open(int entity, Component name, int stage, int delivered, boolean closed, int standing) {
            this(entity, name, stage, delivered, closed, standing, Line.OAK);
        }

        public static final Type<Open> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "oak_quests"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Open::entity, net.minecraft.network.chat.ComponentSerialization.TRUSTED_STREAM_CODEC, Open::name,
                ByteBufCodecs.VAR_INT, Open::stage, ByteBufCodecs.VAR_INT, Open::delivered, ByteBufCodecs.BOOL, Open::closed,
                ByteBufCodecs.VAR_INT, Open::standing,
                ByteBufCodecs.idMapper(i -> Line.values()[i], Line::ordinal), Open::line, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** Client -> server: hand in to the keeper or Stone Watcher {@code entity}. */
    public record HandIn(int entity) implements CustomPacketPayload {
        public static final Type<HandIn> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "oak_hand_in"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HandIn> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, HandIn::entity, HandIn::new);

        @Override
        public Type<HandIn> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Open.TYPE, Open.CODEC).playToServer(HandIn.TYPE, HandIn.CODEC, OakQuests::onHandIn);
    }

    /** The keeper was right-clicked: the talk screen, with Quest unless the line is closed. */
    static void talk(ServerPlayer player, Tribesperson keeper) {
        TribeVisits.award(player, "oak_folk");
        if (WardensLantern.holdingSnuffed(player) != null) { // the Ward's Curse: not their kind of light
            TribeDialog.open(player, keeper, Component.translatable("talk.mechanical.oak_keeper.lantern"), 0);
            return;
        }
        if (closed(player)) close(player);
        TribeDialog.open(player, keeper, NpcTalk.join(NpcTalk.mood("oak", Tribe.of(Tribe.OAK).reputation(player)),
                Component.translatable(OakFolk.friend(player) ? keeper.oakFriendGreeting()
                        : "chat.mechanical.tribesperson.greet.oak_keeper." + keeper.getRandom().nextInt(TribeRole.GREETINGS)),
                questWords(Line.OAK, player)), of(player).closed() ? 0 : TribeDialog.QUEST);
    }

    /** What the giver of {@code line} says of where this player stands in it. */
    static Component questWords(Line line, Player player) {
        String who = line == Line.OAK ? "oak" : line == Line.WATCHERS ? "watcher" : "wizard";
        Progress p = of(line, player);
        if (p.closed()) return Component.translatable("talk.mechanical." + who + ".quest.closed");
        if (p.finished(line)) return Component.translatable("talk.mechanical." + who + ".quest.finished");
        Quest q = line.quests().get(p.stage());
        if (q.task() == Task.FEE) return Component.translatable("talk.mechanical." + who + ".quest.fee", q.count());
        return NpcTalk.quest(who, NpcTalk.state(q, p.stage(), done(q, p, player), player), "quest.mechanical." + line.key + "." + q.id());
    }

    /** Where {@code player} stands in {@code line}, for the quest screen (no giver, no name). */
    static Open summary(Line line, ServerPlayer player) {
        Progress p = of(line, player);
        int delivered = p.finished(line) ? 0 : done(line.quests().get(p.stage()), p, player);
        return new Open(-1, Component.empty(), p.stage(), delivered, p.closed(), Tribe.of(line.tribe).reputation(player), line);
    }

    /** The keeper's quest screen. */
    static void open(ServerPlayer player, Tribesperson keeper) {
        if (closed(player)) close(player);
        Progress p = of(player);
        PacketDistributor.sendToPlayer(player, new Open(keeper.getId(), keeper.getDisplayName(), p.stage(), p.delivered(), p.closed(),
                Tribe.of(Tribe.OAK).reputation(player)));
    }

    /** A Stone Watcher was right-clicked: its quests. */
    static void open(ServerPlayer player, StoneWatcher watcher) {
        Progress p = of(Line.WATCHERS, player);
        int delivered = p.finished(Line.WATCHERS) ? 0 : done(WATCHER_QUESTS.get(p.stage()), p, player);
        PacketDistributor.sendToPlayer(player, new Open(watcher.getId(), watcher.getDisplayName(), p.stage(), delivered, p.closed(),
                Tribe.of(Tribe.WATCHERS).reputation(player), Line.WATCHERS));
    }

    /** A Wizard's quests (his talk screen's Quest button). */
    static void open(ServerPlayer player, Wizard wizard) {
        Progress p = of(Line.WIZARDS, player);
        int delivered = p.finished(Line.WIZARDS) ? 0 : done(WIZARD_QUESTS.get(p.stage()), p, player);
        PacketDistributor.sendToPlayer(player, new Open(wizard.getId(), wizard.getDisplayName(), p.stage(), delivered, p.closed(),
                Tribe.of(Tribe.WIZARDS).reputation(player), Line.WIZARDS));
    }

    private static void onHandIn(HandIn msg, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) return;
        if (player.level().getEntity(msg.entity()) instanceof Wizard wizard) {
            if (!wizard.isAlive() || wizard.distanceToSqr(player) > TribeDialog.REACH * TribeDialog.REACH) return;
            handIn(Line.WIZARDS, player);
            open(player, wizard);
            return;
        }
        if (player.level().getEntity(msg.entity()) instanceof StoneWatcher watcher) {
            if (!watcher.isAlive() || watcher.distanceToSqr(player) > TribeDialog.REACH * TribeDialog.REACH) return;
            handIn(Line.WATCHERS, player);
            open(player, watcher);
            return;
        }
        if (!(player.level().getEntity(msg.entity()) instanceof Tribesperson keeper) || !keeper.isAlive() || keeper.role() != TribeRole.OAK_KEEPER
                || keeper.distanceToSqr(player) > TribeDialog.REACH * TribeDialog.REACH) return;
        handIn(player);
        open(player, keeper);
    }
}
