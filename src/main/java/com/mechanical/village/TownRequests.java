package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mechanical.people.Tribe;
import com.mechanical.people.TribeDialog;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The residents' own requests (docs/town-life-plan.md 3b, phase 10). When the store is short of what a resident works with
 * ({@link TownWork#SHORT}), they ask for it: "Can I help?" in their talk. The miller wants wheat, the baker wheat for her flour,
 * the smith ore or charcoal, the weaver wool, the tanner leather, the sawyer logs, the carpenter planks. What is brought goes into
 * the store, raises the standing with the town and wins the resident's <b>favour</b>: each point a twentieth off their prices, at
 * most a quarter (SavedData {@code town_favour}, per player and bed). The farmer asks for help with the harvest instead: for
 * {@link #HELP_TICKS} the player may break and sow crops on the fields round the farmer (an exception to Towns#onBreak and
 * Towns#onPlace) and is thanked after {@link #SHEAVES} ripe ones.
 */
public final class TownRequests {
    /** What a job asks for: the store's good it watches, the item, how many, the good it goes into. */
    record Ask(String short_, Item item, int count, String into) {}

    static final Map<String, Ask> ASKS = Map.of(
            "miller", new Ask("wheat", Items.WHEAT, 16, "wheat"), "baker", new Ask("flour", Items.WHEAT, 12, "flour"),
            "smith", new Ask("iron", Items.RAW_IRON, 6, "iron"), "smith_help", new Ask("charcoal", Items.CHARCOAL, 12, "charcoal"),
            "weaver", new Ask("wool", Items.WOOL.white(), 8, "wool"), "tanner", new Ask("hides", Items.LEATHER, 6, "hides"),
            "sawyer", new Ask("logs", Items.OAK_LOG, 12, "logs"), "carpenter", new Ask("planks", Items.OAK_PLANKS, 24, "planks"));
    static final int MAX_FAVOUR = 5, STANDING = 1, SHEAVES = 16, HELP_TICKS = 6000, FIELDS = 48;

    private TownRequests() {}

    // ---- favour ----

    static final class Favour extends SavedData {
        static final Codec<Favour> CODEC = Codec.unboundedMap(Codec.STRING, Codec.INT).xmap(m -> {
            Favour f = new Favour();
            f.points.putAll(m);
            return f;
        }, f -> f.points);
        static final SavedDataType<Favour> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(MODID, "town_favour"), Favour::new, CODEC);
        final Map<String, Integer> points = new HashMap<>();

        static Favour get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }
    }

    private static String key(ServerPlayer p, TownResident r) {
        return p.getUUID() + "/" + r.town.key() + "/" + r.person.slot();
    }

    static int favour(ServerPlayer p, TownResident r) {
        if (r.town == null || r.person == null) return 0;
        return Favour.get(p.level()).points.getOrDefault(key(p, r), 0);
    }

    /** Copper off a price of {@code n} for the resident's favour: a twentieth a point. */
    static int discount(ServerPlayer p, TownResident r, int n) {
        return n * favour(p, r) / 20;
    }

    private static void win(ServerPlayer p, TownResident r) {
        Favour f = Favour.get(p.level());
        f.points.merge(key(p, r), 1, (a, b) -> Math.min(MAX_FAVOUR, a + b));
        f.setDirty();
        Tribe town = Towns.tribeAt(p.level(), r.blockPosition());
        if (town != null) town.addReputation(p, STANDING);
        p.level().playSound(null, r.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.0F, 1.0F);
    }

    // ---- the talk ----

    /** Has this resident something to ask of the player now? */
    static boolean asks(TownResident r, ServerPlayer p) {
        if (r.town == null || r.person == null) return false;
        if (r.person.job().equals("farmer")) return !helping(p, r);
        Ask a = ASKS.get(r.person.job());
        return a != null && TownWork.stock(p.level(), r.town.key()).get(a.short_()) < TownWork.SHORT;
    }

    static int buttons(TownResident r, ServerPlayer p) {
        return asks(r, p) ? TribeDialog.REQUEST : 0;
    }

    static boolean answer(TownResident r, ServerPlayer p, int choice) {
        if (choice != TribeDialog.CHOOSE_REQUEST) return false;
        TribeDialog.open(p, r, help(p, r), 0);
        return true;
    }

    /** "Can I help?": the farmer's fields opened to the player; anyone else's want brought (if carried) or told. */
    static Component help(ServerPlayer p, TownResident r) {
        if (!asks(r, p)) return Component.translatable("talk.mechanical.request.none");
        if (r.person.job().equals("farmer")) {
            HELP.put(p.getUUID(), new Help(r.town.key(), r.person.slot(), r.person.post(), p.level().getGameTime() + HELP_TICKS));
            return Component.translatable("talk.mechanical.request.harvest", SHEAVES);
        }
        Ask a = ASKS.get(r.person.job());
        ItemStack shown = new ItemStack(a.item());
        if (p.getInventory().countItem(a.item()) < a.count()) return Component.translatable("talk.mechanical.request.ask", a.count(), shown.getHoverName());
        TownNotices.take(p.getInventory(), a.item(), a.count());
        TownWork.Store store = TownWork.Store.get(p.level());
        store.of(r.town.key()).add(a.into(), a.count());
        store.setDirty();
        win(p, r);
        Towns.award(p, "town_request");
        return Component.translatable("talk.mechanical.request.thanks", shown.getHoverName());
    }

    // ---- the harvest ----

    /** A player helping a farmer: whose fields (the town and the farmer's bed, round their post), until when, ripe crops so far. */
    record Help(long town, int slot, BlockPos fields, long until, int[] cut) {
        Help(long town, int slot, BlockPos fields, long until) {
            this(town, slot, fields, until, new int[1]);
        }
    }

    static final Map<UUID, Help> HELP = new HashMap<>();

    private static boolean helping(ServerPlayer p, TownResident r) {
        Help h = HELP.get(p.getUUID());
        return h != null && h.town() == r.town.key() && p.level().getGameTime() < h.until();
    }

    private static @Nullable Help fields(ServerPlayer p, BlockPos pos) {
        Help h = HELP.get(p.getUUID());
        return h != null && p.level().getGameTime() < h.until() && pos.closerThan(h.fields(), FIELDS) ? h : null;
    }

    /** Towns#onBreak: a crop on the fields of a farmer the player helps may be cut (a ripe one counts toward the thanks). */
    static boolean harvest(ServerPlayer p, BlockPos pos, BlockState s) {
        Help h = s.is(BlockTags.CROPS) ? fields(p, pos) : null;
        if (h == null) return false;
        if (s.getBlock() instanceof CropBlock c && c.isMaxAge(s) && ++h.cut()[0] == SHEAVES) {
            HELP.remove(p.getUUID());
            Favour f = Favour.get(p.level());
            f.points.merge(p.getUUID() + "/" + h.town() + "/" + h.slot(), 1, (a, b) -> Math.min(MAX_FAVOUR, a + b));
            f.setDirty();
            Tribe town = Towns.tribeAt(p.level(), pos);
            if (town != null) town.addReputation(p, STANDING * 2);
            Towns.award(p, "town_harvest");
            p.sendSystemMessage(Component.translatable("message.mechanical.request.harvested", SHEAVES));
        }
        return true;
    }

    /** Towns#onPlace and onRightClick: sowing on the farmland of those fields. */
    static boolean sowing(ServerPlayer p, BlockPos pos, @Nullable BlockState placed, ItemStack held) {
        if (fields(p, pos) == null) return false;
        BlockState s = placed != null ? placed : held.getItem() instanceof BlockItem b ? b.getBlock().defaultBlockState() : null;
        return s != null && s.getBlock() instanceof CropBlock && (placed == null ? p.level().getBlockState(pos).is(Blocks.FARMLAND) : p.level().getBlockState(pos.below()).is(Blocks.FARMLAND));
    }
}
