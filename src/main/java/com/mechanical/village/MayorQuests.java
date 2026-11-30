package com.mechanical.village;

import static com.mechanical.Mechanical.ITEMS;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.mechanical.Coins;
import com.mechanical.Mechanical;
import com.mechanical.people.OakQuests;
import com.mechanical.people.Tribe;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The mayor's quest line (docs/villages-plan.md phase 6): the town's needs, one at a time, from bread for the almshouse to
 * a gift for the guild. Each town keeps its own line for each player tribe (clan.Clans#sharerOf, or the lone player); every
 * quest raises the standing with that town. The unique rewards: the Town Tabard (guards fight beside you), the Writ of the
 * Mayor's Stable (a fine horse) and the Town Signet (better prices in every town, guards greet you); the last asks to be
 * counted a friend of the town first. Shown in the quest screen the Oak Folk use (client.people.OakQuestScreen).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class MayorQuests extends SavedData {
    public static final int STANDING_PER_QUEST = 4;

    public static final net.neoforged.neoforge.registries.DeferredItem<TownTabardItem> TOWN_TABARD = ITEMS.registerItem("town_tabard",
            p -> new TownTabardItem(p), p -> com.mechanical.equipment.CloakItem.properties(p.stacksTo(1), TownTabardItem.MATERIAL));
    public static final net.neoforged.neoforge.registries.DeferredItem<StableWritItem> STABLE_WRIT = ITEMS.registerItem("stable_writ",
            StableWritItem::new, p -> p.stacksTo(1));
    public static final net.neoforged.neoforge.registries.DeferredItem<TownSignetItem> TOWN_SIGNET = ITEMS.registerItem("town_signet", TownSignetItem::new,
            p -> p.stacksTo(1));

    private static Supplier<ItemStack> give(Supplier<? extends Item> item, int n) {
        return () -> new ItemStack(item.get(), n);
    }

    /** The line, easy to hard. */
    public static final List<OakQuests.Quest> QUESTS = List.of(
            new OakQuests.Quest("bread", () -> Items.BREAD, 24, List.of(give(Coins.SILVER_COIN, 2))),
            new OakQuests.Quest("arrows", () -> Items.ARROW, 32, List.of(give(Coins.SILVER_COIN, 3))),
            new OakQuests.Quest("iron", com.mechanical.Ironworking.WROUGHT_IRON_INGOT, 8, List.of(give(TOWN_TABARD, 1))),
            new OakQuests.Quest("stone", () -> Items.STONE_BRICKS, 64, List.of(give(Coins.GOLD_COIN, 1))),
            new OakQuests.Quest("hay", () -> Items.HAY_BLOCK, 16, List.of(give(STABLE_WRIT, 1))),
            new OakQuests.Quest("gold", () -> Items.GOLD_INGOT, 6, List.of(give(TOWN_SIGNET, 1))));

    /** The last quest is only for friends of the town. */
    static final int FRIEND_QUEST = QUESTS.size() - 1;

    record Progress(int stage, int delivered) {
        static final Codec<Progress> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("stage").forGetter(Progress::stage),
                Codec.INT.fieldOf("delivered").forGetter(Progress::delivered)).apply(i, Progress::new));
        static final Progress START = new Progress(0, 0);
    }

    private static final Codec<MayorQuests> CODEC = Codec.unboundedMap(Codec.STRING, Progress.CODEC).xmap(MayorQuests::new, q -> q.progress);
    private static final SavedDataType<MayorQuests> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "mayor_quests"),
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
        if (closed(player, town) || p.stage() >= QUESTS.size()) return 0;
        if (p.stage() == FRIEND_QUEST && town.reputation(player) < Tribe.FRIENDLY) {
            player.sendSystemMessage(Component.translatable("message.mechanical.mayor.friends_only", town.name()));
            return 0;
        }
        OakQuests.Quest q = QUESTS.get(p.stage());
        int taken = take(player.getInventory(), q.item().get(), q.count() - p.delivered());
        if (taken == 0) return 0;
        int delivered = p.delivered() + taken;
        if (delivered < q.count()) {
            set(player, town, new Progress(p.stage(), delivered));
            return taken;
        }
        set(player, town, new Progress(p.stage() + 1, 0));
        for (Supplier<ItemStack> r : q.rewards()) {
            ItemStack reward = r.get();
            if (reward.getItem() instanceof TownReward named) named.forTown(reward, town);
            player.getInventory().placeItemBackInInventory(reward, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        town.addReputation(player, STANDING_PER_QUEST);
        if (player instanceof ServerPlayer sp) Towns.award(sp, "mayor_quest");
        player.level().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.0F, 1.0F);
        player.sendSystemMessage(Component.translatable("message.mechanical.mayor.done", Component.translatable("quest.mechanical.mayor." + q.id())));
        return taken;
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

    /** The mayor was right-clicked: his screen, or (disliked) the door. */
    static void open(ServerPlayer player, TownMayor mayor) {
        Tribe town = mayor.town();
        if (town == null) return;
        if (closed(player, town)) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.mayor.refuses", town.name()));
            mayor.playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
            return;
        }
        Towns.award(player, "town_mayor");
        Progress p = of(player, town);
        PacketDistributor.sendToPlayer(player, new Open(new OakQuests.Open(mayor.getId(), mayor.getDisplayName(), p.stage(), p.delivered(), false,
                town.reputation(player), false)));
    }

    private static void onHandIn(HandIn msg, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) return;
        if (!(player.level().getEntity(msg.entity()) instanceof TownMayor mayor) || !mayor.isAlive() || mayor.distanceToSqr(player) > 100) return;
        Tribe town = mayor.town();
        if (town == null) return;
        handIn(player, town);
        open(player, mayor);
    }
}
