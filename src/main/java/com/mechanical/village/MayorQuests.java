package com.mechanical.village;

import static com.mechanical.Mechanical.ITEMS;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.mechanical.Coins;
import com.mechanical.Mechanical;
import com.mechanical.people.NpcTalk;
import com.mechanical.people.OakQuests;
import com.mechanical.people.Tribe;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The mayor's quest line (docs/villages-plan.md phase 6): the town's needs, one at a time, from winter bread to a ruby for
 * your own signet; some ask for goods, one for the monsters round the town to be cut down, some for a skill level. Each town keeps its own line for each player tribe (clan.Clans#sharerOf, or the lone player); every
 * quest raises the standing with that town. The unique rewards: the Town Tabard (guards fight beside you), the Writ of the
 * Mayor's Stable (a fine horse) and the Town Signet (better prices in every town, guards greet you); the last asks to be
 * counted a friend of the town first. A town land's lord or lady then asks four more, the lord's chain (docs/town-life-plan.md
 * phase 12): the barrow's master slain, a Blood Moon stood through (TownDefence), a tithe of gold and the oath of fealty, which
 * makes the player Baron of the town with a house of his own (TownTitles). Shown in the quest screen the Oak Folk use (client.people.OakQuestScreen).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class MayorQuests extends SavedData {
    public static final int STANDING_PER_QUEST = 4;

    public static final net.neoforged.neoforge.registries.DeferredItem<TownTabardItem> TOWN_TABARD = ITEMS.registerItem("town_tabard",
            p -> new TownTabardItem(p), p -> com.mechanical.equipment.CloakItem.properties(p.stacksTo(1).rarity(net.minecraft.world.item.Rarity.UNCOMMON), TownTabardItem.MATERIAL));
    public static final net.neoforged.neoforge.registries.DeferredItem<StableWritItem> STABLE_WRIT = ITEMS.registerItem("stable_writ",
            StableWritItem::new, p -> p.stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE));
    public static final net.neoforged.neoforge.registries.DeferredItem<TownSignetItem> TOWN_SIGNET = ITEMS.registerItem("town_signet", TownSignetItem::new,
            p -> p.stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE));

    private static Supplier<ItemStack> give(Supplier<? extends Item> item, int n) {
        return () -> new ItemStack(item.get(), n);
    }

    /** The skill each {@link OakQuests.Task#SKILL} quest asks a level of (the quest's count). */
    static final Map<String, Skill> SKILLS = Map.of("mason", Skill.MASONRY, "captain", Skill.MELEE, "charger", Skill.HUSBANDRY);
    /** How far from the middle of a town a slain monster still counts as clearing its roads. */
    static final int HUNT_REACH = 128;

    private static OakQuests.Quest bring(String id, Supplier<? extends Item> item, int count, Supplier<ItemStack> reward) {
        return new OakQuests.Quest(id, item, count, List.of(reward));
    }

    private static OakQuests.Quest skill(String id, Skill skill, int level, Supplier<ItemStack> reward) {
        return new OakQuests.Quest(id, OakQuests.Task.SKILL, () -> skill.icon().getItem(), level, List.of(reward));
    }

    /** The line, easy to hard: the town's winter, its roads, its wall, its watch, and at last a place among its own. */
    public static final List<OakQuests.Quest> QUESTS = List.of(
            bring("bread", () -> Items.BREAD, 64, give(Coins.SILVER_COIN, 8)),
            new OakQuests.Quest("roads", OakQuests.Task.SLAY, () -> Items.IRON_SWORD, 30, List.of(give(Coins.GOLD_COIN, 2))),
            skill("mason", Skill.MASONRY, 15, give(Coins.GOLD_COIN, 2)),
            bring("mortar", com.mechanical.IronOres.LIME_MORTAR, 48, give(Coins.GOLD_COIN, 3)),
            bring("spears", () -> Items.IRON_SPEAR, 6, give(Coins.GOLD_COIN, 4)),
            skill("captain", Skill.MELEE, 25, give(TOWN_TABARD, 1)),
            skill("charger", Skill.HUSBANDRY, 15, give(STABLE_WRIT, 1)),
            bring("signet", () -> com.mechanical.people.StoneWatchers.item("flawless_ruby"), 1, give(TOWN_SIGNET, 1)),
            // the lord's chain (docs/town-life-plan.md phase 12): only a town land's lord or lady asks these; an old town's mayor ends at the signet
            new OakQuests.Quest("barrow", OakQuests.Task.BOSS, () -> Items.SKELETON_SKULL, 1, List.of(give(Coins.GOLD_COIN, 5))),
            new OakQuests.Quest("bloodmoon", OakQuests.Task.DEFEND, () -> Items.BELL, 1, List.of(give(Coins.GOLD_COIN, 4))),
            new OakQuests.Quest("tithe", OakQuests.Task.FEE, Coins.GOLD_COIN, 10, List.of(give(() -> Items.BANNER.white(), 1))),
            new OakQuests.Quest("fealty", OakQuests.Task.SKILL, () -> Items.GOLDEN_HELMET, Tribe.BEST_FRIENDS, List.of(give(TownTitles.LETTERS_PATENT, 1))));

    /** Where an old town's mayor's line ends (the signet), and how far from a town a barrow's master may be slain for it. */
    static final int LORDS_FROM = 8, BARROW_REACH = 600;

    /** Quests done for any one town before every mayor will tell the way to the Capital. */
    static final int CAPITAL_AT = 5;

    /** Has {@code player} (or their tribe) earned the way to the Capital, with whichever town? Kept as an advancement. */
    static boolean knowsTheWay(ServerPlayer player) {
        var holder = player.level().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath(Mechanical.MODID, "main_quest/mayors_road"));
        if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) return true;
        String mine = com.mechanical.clan.Clans.sharerOf(player) + "/";
        boolean earned = get(player.level().getServer()).progress.entrySet().stream()
                .anyMatch(e -> e.getKey().startsWith(mine) && e.getValue().stage() >= CAPITAL_AT);
        if (earned) com.mechanical.FirePit.award(player, "main_quest/mayors_road");
        return earned;
    }

    /**
     * Who gives the line: the old towns' mayor, or the lord or lady of a town land (docs/town-lands-plan.md, phase 9). {@link #who()} names
     * its talk lines (talk.mechanical.&lt;who&gt;.mood.*, .capital, message.mechanical.&lt;who&gt;.refuses); the quests' own lines are shared.
     */
    public interface Ruler extends com.mechanical.people.TribeDialog.Talker {
        /** The town it answers for, or null while not known. */
        Tribe ruled();

        String who();

        /** It changes coins too (the mayor). */
        default boolean exchanges() {
            return false;
        }
    }

    private static Tribe town(Entity ruler) {
        return ruler instanceof Ruler r ? r.ruled() : null;
    }

    private static String who(Entity ruler) {
        return ((Ruler) ruler).who();
    }

    /** What a mayor or lord says of the Capital: which way and how far from where they stand. */
    static void capital(ServerPlayer player, Entity mayor) {
        Tribe town = town(mayor);
        if (town == null || closed(player, town) || !knowsTheWay(player)) return;
        BlockPos at = com.mechanical.worldgen.CapitalSite.centre(player.level());
        com.mechanical.people.TribeDialog.open(player, mayor, at == null ? Component.translatable("talk.mechanical.mayor.capital.unknown")
                : Component.translatable("talk.mechanical." + who(mayor) + ".capital", com.mechanical.worldgen.EldrinHouse.way(mayor.blockPosition(), at)), 0);
    }

    /** The signet is only for friends of the town. */
    static final int FRIEND_QUEST = 7;

    /** How long the player's line with this town is: the lord's chain only in a town land. */
    static int end(Player player, Tribe town) {
        return player.level() instanceof ServerLevel level && TownTitles.lordly(level, town) ? QUESTS.size() : LORDS_FROM;
    }

    record Progress(int stage, int delivered) {
        static final Codec<Progress> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("stage").forGetter(Progress::stage),
                Codec.INT.fieldOf("delivered").forGetter(Progress::delivered)).apply(i, Progress::new));
        static final Progress START = new Progress(0, 0);
    }

    private static final Codec<MayorQuests> CODEC = Codec.unboundedMap(Codec.STRING, Progress.CODEC).xmap(MayorQuests::new, q -> q.progress);
    private static final SavedDataType<MayorQuests> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "mayor_quests_v2"), // v2: the new line starts over
            () -> new MayorQuests(Map.of()), CODEC);

    /** "sharer/town" -> progress. */
    private final Map<String, Progress> progress;

    private MayorQuests(Map<String, Progress> progress) {
        this.progress = new HashMap<>(progress);
    }

    private static MayorQuests get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    private static String key(Player player, Tribe town) {
        return com.mechanical.clan.Clans.sharerOf(player) + "/" + town.id;
    }

    static Progress of(Player player, Tribe town) {
        if (!(player.level() instanceof ServerLevel level)) return Progress.START;
        return get(level.getServer()).progress.getOrDefault(key(player, town), Progress.START);
    }

    /** For game tests: put the player's tribe at this point of the town's line. */
    static void set(Player player, Tribe town, Progress p) {
        MayorQuests data = get(((ServerLevel) player.level()).getServer());
        data.progress.put(key(player, town), p);
        data.setDirty();
    }

    /** Clans#carryQuests: {@code from}'s progress with every town becomes {@code to}'s; {@code joining}: the further of the two. */
    public static void carry(MinecraftServer server, java.util.UUID from, java.util.UUID to, boolean joining) {
        MayorQuests data = get(server);
        for (String key : List.copyOf(data.progress.keySet())) {
            if (!key.startsWith(from + "/")) continue;
            data.progress.merge(to + key.substring(from.toString().length()), data.progress.get(key), (old, in) -> joining
                    && (old.stage() != in.stage() ? old.stage() > in.stage() : old.delivered() >= in.delivered()) ? old : in);
            data.setDirty();
        }
    }

    /** Closed while the town dislikes the player (below 0); the last quest waits until they are its friend. */
    static boolean closed(Player player, Tribe town) {
        return town.reputation(player) < 0;
    }

    /**
     * Brings what the player carries of the current quest's item (up to what is still missing); finishing it gives the
     * rewards and moves the line on. Returns how many items were taken.
     */
    static int handIn(Player player, Tribe town) {
        Progress p = of(player, town);
        if (closed(player, town) || p.stage() >= end(player, town)) return 0;
        if (p.stage() == FRIEND_QUEST && town.reputation(player) < Tribe.FRIENDLY) {
            player.sendSystemMessage(Component.translatable("message.mechanical.mayor.friends_only", town.name()));
            return 0;
        }
        OakQuests.Quest q = QUESTS.get(p.stage());
        boolean bring = q.task() == OakQuests.Task.BRING;
        int taken = bring ? take(player.getInventory(), q.item().get(), q.count() - p.delivered()) : 0;
        int delivered = bring ? p.delivered() + taken : done(q, p, player, town);
        if (bring && taken == 0) return 0;
        if (delivered < q.count()) {
            if (bring) set(player, town, new Progress(p.stage(), delivered));
            return taken;
        }
        if (q.task() == OakQuests.Task.FEE && !Coins.pay(player, q.count() * Coins.GOLD)) return 0;
        if (q.id().equals("fealty") && (!(player instanceof ServerPlayer sp) || !TownTitles.swear(sp, town))) { // one Baron to a town
            player.sendSystemMessage(Component.translatable("message.mechanical.title.taken", town.name()));
            return 0;
        }
        if (!bring) taken = q.count();
        set(player, town, new Progress(p.stage() + 1, 0));
        if (player instanceof ServerPlayer sp) knowsTheWay(sp);
        for (Supplier<ItemStack> r : q.rewards()) {
            ItemStack reward = r.get();
            if (reward.is(Items.BANNER.white())) reward = Heraldry.of(town.id).banner(player.level().registryAccess(), town.name()); // the tithe: the town's own banner
            if (reward.getItem() instanceof TownReward named) named.forTown(reward, town);
            if (reward.is(TownTitles.LETTERS_PATENT.get()) && player.level() instanceof ServerLevel level) TownTitles.seal(reward, TownTitles.seed(level, town));
            player.getInventory().placeItemBackInInventory(reward, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        town.addReputation(player, STANDING_PER_QUEST);
        if (player instanceof ServerPlayer sp) Towns.award(sp, "mayor_quest");
        player.level().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.0F, 1.0F);
        player.sendSystemMessage(Component.translatable("message.mechanical.mayor.done", Component.translatable("quest.mechanical.mayor." + q.id())));
        return taken;
    }

    /** How far the player has come: their own skill level, their standing (the oath), the gold they carry (the tithe), else what has been brought or slain. */
    private static int done(OakQuests.Quest q, Progress p, Player player, Tribe town) {
        if (q.id().equals("fealty")) return Math.clamp(town.reputation(player), 0, q.count());
        if (q.task() == OakQuests.Task.FEE) return Math.min(q.count(), Coins.worth(player) / Coins.GOLD);
        return q.task() == OakQuests.Task.SKILL ? Math.min(q.count(), Skills.level(player, SKILLS.get(q.id()))) : p.delivered();
    }

    /** A monster the player slew at {@code pos}: counts for every town near it whose mayor has asked for the roads cleared. */
    static void slain(Player player, BlockPos pos) {
        slain(player, pos, OakQuests.Task.SLAY, HUNT_REACH);
    }

    /** {@code task} done once more for each town within {@code reach} of pos whose line is at a quest of it. */
    static void slain(Player player, BlockPos pos, OakQuests.Task task, int reach) {
        if (!(player.level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        MayorQuests data = get(level.getServer());
        String mine = com.mechanical.clan.Clans.sharerOf(player) + "/";
        for (var e : data.progress.entrySet()) {
            Progress p = e.getValue();
            if (!e.getKey().startsWith(mine) || p.stage() >= QUESTS.size()) continue;
            OakQuests.Quest q = QUESTS.get(p.stage());
            if (q.task() != task || p.delivered() >= q.count()) continue;
            ChunkPos town = ChunkPos.unpack(java.util.UUID.fromString(e.getKey().substring(mine.length())).getLeastSignificantBits());
            if (Math.hypot(town.getMiddleBlockX() - pos.getX(), town.getMiddleBlockZ() - pos.getZ()) > reach) continue;
            e.setValue(new Progress(p.stage(), p.delivered() + 1));
            data.setDirty();
            player.sendOverlayMessage(Component.translatable("message.mechanical.mayor.slain", p.delivered() + 1, q.count()));
        }
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (event.getEntity() instanceof Enemy) slain(player, event.getEntity().blockPosition());
        // the barrow's master: a Necromancer or a Runic Draugr, out in the ruins round the town
        if (event.getEntity() instanceof com.mechanical.hostile.Necromancer || event.getEntity() instanceof com.mechanical.hostile.RunicDraugr)
            slain(player, event.getEntity().blockPosition(), OakQuests.Task.BOSS, BARROW_REACH);
    }

    /** A Blood Moon night stood through for {@code town} and paid by its watch (TownDefence): the lord's chain's second step. */
    static void defended(Player player, Tribe town) {
        Progress p = of(player, town);
        if (p.stage() < QUESTS.size() && QUESTS.get(p.stage()).task() == OakQuests.Task.DEFEND && p.delivered() == 0) set(player, town, new Progress(p.stage(), 1));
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

    /** A reward that carries the town that gave it (its name on the tooltip). */
    public interface TownReward {
        /** The town's name and arms on the tooltip; the tabard also takes the colour of the town's field. */
        default void forTown(ItemStack stack, Tribe town) {
            Heraldry arms = Heraldry.of(town.id);
            stack.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(
                    Component.translatable("item.mechanical.town_reward.from", town.name()).withStyle(net.minecraft.ChatFormatting.GRAY),
                    Component.literal(arms.blazon()).withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC))));
            if (stack.getItem() instanceof TownTabardItem)
                stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(arms.fieldRgb()));
        }
    }

    // ---- the screen ----

    /** Client -> server: hand in to the mayor {@code entity}. */
    public record HandIn(int entity) implements CustomPacketPayload {
        public static final Type<HandIn> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "mayor_hand_in"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HandIn> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, HandIn::entity, HandIn::new);

        @Override
        public Type<HandIn> type() {
            return TYPE;
        }
    }

    /** Server -> client: the mayor's screen (the same fields as the Oak Folk's). */
    public record Open(OakQuests.Open open) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "mayor_quests"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = OakQuests.Open.CODEC.map(Open::new, Open::open);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Open.TYPE, Open.CODEC).playToServer(HandIn.TYPE, HandIn.CODEC, MayorQuests::onHandIn);
    }

    /** The mayor or lord was right-clicked: the talk screen, with Quest unless the town dislikes the player (then: the door). */
    static void talk(ServerPlayer player, Entity mayor) {
        Tribe town = town(mayor);
        if (town == null) return;
        Component greeting = NpcTalk.mood(who(mayor), town.reputation(player));
        if (closed(player, town)) {
            mayor.playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
            com.mechanical.people.TribeDialog.open(player, mayor, greeting, 0);
            return;
        }
        Towns.award(player, who(mayor).equals("mayor") ? "town_mayor" : "town_lord");
        Progress p = known(player, town);
        Component words;
        if (p.stage() >= end(player, town)) words = Component.translatable("talk.mechanical.mayor.quest.finished");
        else {
            OakQuests.Quest q = QUESTS.get(p.stage());
            String state = p.stage() == FRIEND_QUEST && town.reputation(player) < Tribe.FRIENDLY ? "friends"
                    : NpcTalk.state(q, p.stage(), done(q, p, player, town), player);
            words = NpcTalk.quest("mayor", state, "quest.mechanical.mayor." + q.id());
        }
        boolean coins = ((Ruler) mayor).exchanges();
        com.mechanical.people.TribeDialog.open(player, mayor, coins ? NpcTalk.join(greeting, words, Component.translatable("message.mechanical.mayor.coins")) : NpcTalk.join(greeting, words),
                com.mechanical.people.TribeDialog.QUEST | (coins ? com.mechanical.people.TribeDialog.TRADE : 0)
                        | (knowsTheWay(player) ? com.mechanical.people.TribeDialog.CAPITAL : 0));
    }

    /** The player's progress with the town, saved from now on (so kills count). */
    private static Progress known(Player player, Tribe town) {
        Progress p = of(player, town);
        if (!get(((ServerLevel) player.level()).getServer()).progress.containsKey(key(player, town))) set(player, town, p);
        return p;
    }

    /** For the quest screen: where the player's tribe stands in each town it has begun the line with. */
    public static List<OakQuests.Open> towns(ServerPlayer player) {
        String mine = com.mechanical.clan.Clans.sharerOf(player) + "/";
        List<OakQuests.Open> out = new java.util.ArrayList<>();
        for (var e : get(player.level().getServer()).progress.entrySet()) {
            if (!e.getKey().startsWith(mine)) continue;
            Tribe town = Tribe.of(java.util.UUID.fromString(e.getKey().substring(mine.length())));
            Progress p = e.getValue();
            out.add(new OakQuests.Open(-1, town.name(), p.stage(), p.stage() < end(player, town) ? done(QUESTS.get(p.stage()), p, player, town) : 0,
                    closed(player, town), town.reputation(player), OakQuests.Line.OAK));
        }
        return out;
    }

    /** The mayor's or lord's quest screen. */
    static void open(ServerPlayer player, Entity mayor) {
        Tribe town = town(mayor);
        if (town == null) return;
        if (closed(player, town)) {
            player.sendOverlayMessage(Component.translatable("message.mechanical." + who(mayor) + ".refuses", town.name()));
            mayor.playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
            return;
        }
        Progress p = known(player, town);
        int delivered = p.stage() < end(player, town) ? done(QUESTS.get(p.stage()), p, player, town) : 0;
        PacketDistributor.sendToPlayer(player, new Open(new OakQuests.Open(mayor.getId(), mayor.getDisplayName(), p.stage(), delivered, false,
                town.reputation(player), OakQuests.Line.OAK)));
    }

    private static void onHandIn(HandIn msg, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) return;
        Entity mayor = player.level().getEntity(msg.entity());
        if (!(mayor instanceof Ruler) || !mayor.isAlive() || mayor.distanceToSqr(player) > 100) return;
        Tribe town = town(mayor);
        if (town == null) return;
        handIn(player, town);
        open(player, mayor);
    }
}
