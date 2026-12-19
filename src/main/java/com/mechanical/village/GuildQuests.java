package com.mechanical.village;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.Coins;
import com.mechanical.Mechanical;
import com.mechanical.people.OakQuests;
import com.mechanical.people.OakQuests.Quest;
import com.mechanical.people.OakQuests.Task;

import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The town guilds' tasks (docs/town-life-plan.md, 2d): for each kind of guild nine, three to each rank from Apprentice to Adept, in the
 * mayor's machinery (OakQuests.Quest, shown in the quest screen the mayor uses). Each rank's three: something to bring, a monster to
 * hunt ({@link Task#HUNT}: only kills of that kind count, anywhere) and a contest in the yard ({@link Task#CONTEST}: the trial again, harder
 * each rank, started from the master's screen). The third of a rank's tasks raises the player to the next rank (GuildRanks#promote). Kept
 * on the player ("quest.&lt;kind&gt;": tasks done, ".done": how far the current one is), so a rank and its tasks go with them to any town
 * with that kind of guild.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class GuildQuests {
    private static Supplier<ItemStack> coins(Supplier<? extends Item> coin, int n) {
        return () -> new ItemStack(coin.get(), n);
    }

    private static Supplier<Item> mod(String id) {
        return () -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, id));
    }

    private static final List<List<Supplier<ItemStack>>> PAY = List.of(List.of(coins(Coins.SILVER_COIN, 5)), List.of(coins(Coins.GOLD_COIN, 1)),
            List.of(coins(Coins.GOLD_COIN, 2)));

    private static Quest bring(int rank, String id, Supplier<? extends Item> item, int n) {
        return new Quest(id, Task.BRING, item, n, PAY.get(rank - 1));
    }

    private static Quest hunt(int rank, String id, Supplier<? extends Item> egg, int n) {
        return new Quest(id, Task.HUNT, egg, n, PAY.get(rank - 1));
    }

    private static Quest contest(int rank, Supplier<? extends Item> icon) {
        return new Quest("contest_" + rank, Task.CONTEST, icon, 1, PAY.get(rank - 1));
    }

    /** What each hunt counts: the monster's kind by the task's id (the Draugr are the mod's zombies). */
    static final Map<String, Supplier<EntityType<?>>> PREY = Map.of(
            "draugr", () -> net.minecraft.world.entity.EntityTypes.ZOMBIE, "gast", com.mechanical.hostile.NightMagic.GAST::get, "mara", com.mechanical.hostile.NightMagic.MARA::get,
            "runic", com.mechanical.hostile.NightMagic.RUNIC_DRAUGR::get, "necromancer", com.mechanical.hostile.NightMagic.NECROMANCER::get,
            "mother", com.mechanical.hostile.HostileMobs.MOTHER_PHANTOM::get);

    /** Per kind (0 magic, 1 archery, 2 melee): Apprentice's three, Journeyman's three, Adept's three. */
    public static final List<List<Quest>> QUESTS = List.of(
            List.of(bring(1, "dust", mod("arcane_dust"), 8), hunt(1, "draugr", () -> Items.ZOMBIE_SPAWN_EGG, 10), contest(1, mod("rune_of_flame")),
                    bring(2, "moonwood", mod("moonwood_rough_log"), 4), hunt(2, "mara", mod("mara_spawn_egg"), 3), contest(2, mod("rune_of_storm")),
                    bring(3, "flawless", mod("flawless_amethyst"), 1), hunt(3, "necromancer", mod("necromancer_spawn_egg"), 1), contest(3, mod("rune_of_ward"))),
            List.of(bring(1, "feathers", () -> Items.FEATHER, 32), hunt(1, "draugr", () -> Items.ZOMBIE_SPAWN_EGG, 10), contest(1, () -> Items.TARGET),
                    bring(2, "eagle", mod("eagle_feather"), 8), hunt(2, "gast", mod("gast_spawn_egg"), 3), contest(2, () -> Items.TARGET),
                    bring(3, "staves", mod("yew_stave"), 4), hunt(3, "mother", mod("mother_phantom_spawn_egg"), 1), contest(3, () -> Items.TARGET)),
            List.of(bring(1, "leather", () -> Items.LEATHER, 16), hunt(1, "draugr", () -> Items.ZOMBIE_SPAWN_EGG, 15), contest(1, () -> Items.HAY_BLOCK),
                    hunt(2, "runic", mod("runic_draugr_spawn_egg"), 3), hunt(2, "mara", mod("mara_spawn_egg"), 3), contest(2, () -> Items.HAY_BLOCK),
                    hunt(3, "necromancer", mod("necromancer_spawn_egg"), 1), hunt(3, "mother", mod("mother_phantom_spawn_egg"), 1),
                    contest(3, () -> Items.HAY_BLOCK)));

    public static final int PER_RANK = 3;

    private GuildQuests() {}

    private static String key(int kind) {
        return "quest." + TownGuild.KINDS[kind];
    }

    /** Tasks of this kind done. */
    static int stage(ServerPlayer player, int kind) {
        return GuildRanks.get(player, key(kind));
    }

    /** How far the current task is (kills, a contest won: 1); things to bring are counted when handed in. */
    static int done(ServerPlayer player, int kind) {
        return GuildRanks.get(player, key(kind) + ".done");
    }

    static @Nullable Quest current(ServerPlayer player, int kind) {
        int s = stage(player, kind);
        return GuildRanks.rank(player, kind) > GuildRanks.NONE && s < QUESTS.get(kind).size() ? QUESTS.get(kind).get(s) : null;
    }

    /** For tests: put the player at this task with this much done. */
    static void set(ServerPlayer player, int kind, int stage, int done) {
        GuildRanks.put(player, key(kind), stage);
        GuildRanks.put(player, key(kind) + ".done", done);
    }

    /**
     * The master's screen's hand in: brings what is carried of the current task's thing, starts its contest (when not yet won), and
     * finishing a task pays and moves on, the third of a rank raising the rank. Returns how far the line moved (0 or 1).
     */
    static int handIn(ServerPlayer player, int kind, @Nullable Entity master) {
        Quest q = current(player, kind);
        if (q == null) return 0;
        int s = stage(player, kind), done = done(player, kind);
        switch (q.task()) {
            case BRING -> {
                done += take(player.getInventory(), q.item().get(), q.count() - done);
                GuildRanks.put(player, key(kind) + ".done", done);
            }
            case CONTEST -> {
                if (done < 1 && master != null && GuildYard.start(player, master, kind, q.id(), s / PER_RANK + 1)) {
                    player.closeContainer();
                    return 0;
                }
            }
            default -> {}
        }
        if (done < q.count()) return 0;
        set(player, kind, s + 1, 0);
        for (Supplier<ItemStack> r : q.rewards()) player.getInventory().placeItemBackInInventory(r.get(), net.minecraft.util.Prediction.SERVER_ONLY);
        player.sendSystemMessage(Component.translatable("message.mechanical.guild.quest.done",
                Component.translatable("quest.mechanical.guild_" + TownGuild.KINDS[kind] + "." + q.id())).withStyle(ChatFormatting.GOLD));
        player.level().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.0F, 1.0F);
        Towns.award(player, "guild_quest");
        if ((s + 1) % PER_RANK == 0) GuildRanks.promote(player, kind, (s + 1) / PER_RANK + 1);
        return 1;
    }

    private static int take(Inventory inv, Item item, int max) {
        int taken = 0;
        for (int i = 0; i < inv.getContainerSize() && taken < max; i++) {
            ItemStack st = inv.getItem(i);
            if (!st.is(item)) continue;
            int n = Math.min(st.getCount(), max - taken);
            st.shrink(n);
            taken += n;
        }
        if (taken > 0) inv.setChanged();
        return taken;
    }

    /** A contest won in the yard (GuildYard): the current task, if it is that contest, is done and waits at the master. */
    static void contestWon(ServerPlayer player, int kind, String id) {
        Quest q = current(player, kind);
        if (q == null || q.task() != Task.CONTEST || !q.id().equals(id)) return;
        GuildRanks.put(player, key(kind) + ".done", 1);
        player.sendSystemMessage(Component.translatable("message.mechanical.guild.quest.contest").withStyle(ChatFormatting.GREEN));
    }

    /** A monster slain by a player: counts for each of their guild hunts that asks for its kind. */
    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        EntityType<?> type = event.getEntity().getType();
        for (int kind = 0; kind < 3; kind++) {
            Quest q = current(player, kind);
            if (q == null || q.task() != Task.HUNT || PREY.get(q.id()).get() != type) continue;
            int done = done(player, kind);
            if (done >= q.count()) continue;
            GuildRanks.put(player, key(kind) + ".done", done + 1);
            player.sendSystemMessage(Component.translatable("message.mechanical.guild.quest.hunt", done + 1, q.count()), true);
        }
    }

    // ---- the screen (the mayor's, in the guild's colours: client.people.PeopleClient)

    /** Server to client: the guild's tasks for one kind. */
    public record Open(int kind, OakQuests.Open open) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "guild_quests"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Open::kind,
                OakQuests.Open.CODEC, Open::open, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** Client to server: hand in to the guild master {@code entity}. */
    public record HandIn(int entity) implements CustomPacketPayload {
        public static final Type<HandIn> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "guild_hand_in"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HandIn> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, HandIn::entity, HandIn::new);

        @Override
        public Type<HandIn> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Open.TYPE, Open.CODEC).playToServer(HandIn.TYPE, HandIn.CODEC, GuildQuests::onHandIn);
    }

    /** The master's screen of tasks; the standing shown is the rank. */
    static void open(ServerPlayer player, Entity master, int kind) {
        if (GuildRanks.rank(player, kind) == GuildRanks.NONE) return;
        int s = stage(player, kind);
        Quest q = current(player, kind);
        int done = q == null ? 0 : done(player, kind);
        PacketDistributor.sendToPlayer(player, new Open(kind, new OakQuests.Open(master.getId(), master.getDisplayName(), s, done, false,
                GuildRanks.rank(player, kind), OakQuests.Line.OAK)));
    }

    private static void onHandIn(HandIn msg, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) return;
        Entity master = player.level().getEntity(msg.entity());
        if (master == null || !master.isAlive() || master.distanceToSqr(player) > 100 || !master.entityTags().contains(TownGuild.TAG) || !TownGuild.master(master)) return;
        int kind = TownGuild.kindOf(master);
        handIn(player, kind, master);
        if (GuildYard.running(player) == null) open(player, master, kind);
    }
}
