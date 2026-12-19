package com.mechanical.village;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.mechanical.Calendar;
import com.mechanical.Coins;
import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * The town lands' work (docs/town-lands-plan.md, phase 7): what each trade makes from what in a day, the town's one shared
 * store, the goods carried between workplaces, the sound of each trade at work, and the trades players make with the
 * residents at their workplace. The store is simple accounting by elapsed time: every living resident works their day, the
 * chains run raw goods first (wheat to the mill, flour to the baker, bread to everyone; ore and charcoal to the smelter, iron
 * to the smith; logs to the sawmill, planks to the carpenter), everyone eats a little bread, and nobody starves: a shortage
 * only makes the goods dearer and scarcer. A town nobody is near does not count; the first time a player comes back it
 * catches up the days in one go (at most {@link #MAX_DAYS}).
 */
public final class TownWork {
    /** What one worker of a job takes in and gives out in a day's work. */
    record Work(Map<String, Double> in, Map<String, Double> out) {}

    private static Map<String, Double> m(Object... kv) {
        Map<String, Double> out = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) out.put((String) kv[i], ((Number) kv[i + 1]).doubleValue());
        return out;
    }

    /** The day's work of each job that makes or turns goods, raw goods first so a day's wheat is milled the same day. */
    static final Map<String, Work> WORK = new LinkedHashMap<>();

    static {
        WORK.put("farmer", new Work(m(), m("wheat", 5)));
        WORK.put("farmhand", new Work(m(), m("wheat", 4)));
        WORK.put("miner", new Work(m(), m("ore", 4)));
        WORK.put("charcoaler", new Work(m(), m("charcoal", 6)));
        WORK.put("woodcutter", new Work(m(), m("logs", 8)));
        WORK.put("shepherd", new Work(m(), m("wool", 4)));
        WORK.put("milker", new Work(m(), m("milk", 6, "hides", 1)));
        WORK.put("hen_keeper", new Work(m(), m("eggs", 8)));
        WORK.put("beekeeper", new Work(m(), m("honey", 3)));
        WORK.put("fisher", new Work(m(), m("fish", 6)));
        WORK.put("potter", new Work(m(), m("pots", 4))); // clay from the brook
        WORK.put("miller", new Work(m("wheat", 10), m("flour", 10)));
        WORK.put("baker", new Work(m("flour", 8), m("bread", 16)));
        WORK.put("smith_help", new Work(m("ore", 4, "charcoal", 4), m("iron", 4))); // the smelter, at the smithy's hearth
        WORK.put("smith", new Work(m("iron", 3), m("tools", 3)));
        WORK.put("sawyer", new Work(m("logs", 8), m("planks", 16)));
        WORK.put("carpenter", new Work(m("planks", 8), m("furniture", 2)));
        WORK.put("weaver", new Work(m("wool", 4), m("cloth", 2)));
        WORK.put("tanner", new Work(m("hides", 2), m("leather", 2)));
    }

    /** Bread each resident eats a day; most of a good the store holds; days a returning player's town catches up at most. */
    static final double EAT = 0.25, CAP = 400, MAX_DAYS = 30;

    /** A good taken from a workplace to the next: where it goes (the first building of these names the town has) and what is carried. */
    record Trip(String good, List<String> to, String load) {}

    static final Map<String, Trip> TRIPS = Map.ofEntries(Map.entry("farmhand", new Trip("wheat", List.of("windmill", "watermill", "tithe_barn"), "minecraft:hay_block")),
            Map.entry("miller", new Trip("flour", List.of("bakehouse"), "mechanical:castle_sacks")),
            Map.entry("baker", new Trip("bread", List.of("inn", "castle"), "mechanical:castle_eastmarket_stall_baskets")),
            Map.entry("miner", new Trip("ore", List.of("smithy"), "mechanical:castle_crate")),
            Map.entry("charcoaler", new Trip("charcoal", List.of("smithy"), "mechanical:castle_sacks")),
            Map.entry("woodcutter", new Trip("logs", List.of("sawmill", "carpenter"), "minecraft:oak_log")),
            Map.entry("sawyer", new Trip("planks", List.of("carpenter"), "minecraft:oak_planks")),
            Map.entry("shepherd", new Trip("wool", List.of("weavers"), "minecraft:white_wool")),
            Map.entry("milker", new Trip("milk", List.of("inn", "bakehouse"), "minecraft:milk_bucket")),
            Map.entry("hen_keeper", new Trip("eggs", List.of("bakehouse"), "mechanical:castle_eastmarket_stall_baskets")),
            Map.entry("beekeeper", new Trip("honey", List.of("inn"), "mechanical:castle_eastmarket_stall_baskets")),
            Map.entry("fisher", new Trip("fish", List.of("inn"), "mechanical:castle_eastmarket_stall_baskets")),
            Map.entry("smith", new Trip("tools", List.of("castle", "carpenter"), "mechanical:castle_crate")));

    static ItemStack load(Trip t) {
        Item i = BuiltInRegistries.ITEM.getValue(Identifier.parse(t.load()));
        return new ItemStack(i);
    }

    /** What a trade's folk may have in hand off work (on the way to the break or home): one of its goods or tools. */
    private static final Map<String, List<Item>> HELD = new HashMap<>();

    static {
        Item[][] goods = {{Items.BREAD}, {Items.IRON_INGOT, Items.IRON_PICKAXE, Items.IRON_SHOVEL}, {Items.WHEAT, Items.WHEAT, Items.CARROT, Items.BEETROOT},
                {Items.EGG}, {Items.MILK_BUCKET, Items.BUCKET}, {Items.WATER_BUCKET, Items.BUCKET}, {Items.BOWL}, {Items.GLASS_BOTTLE}, {Items.COD, Items.SALMON},
                {Items.IRON_AXE, Items.STICK}, {Items.CHARCOAL}, {Items.STICK, Items.OAK_PLANKS}, {Items.RAW_IRON}, {Items.BRICK}, {Items.PORKCHOP, Items.BEEF},
                {Items.STRING}, {Items.LEATHER}, {Items.FLOWER_POT}, {Items.ARROW}, {Items.BOOK, Items.PAPER, Items.MAP}, {Items.CANDLE},
                {Items.HONEY_BOTTLE, Items.HONEYCOMB}, {Items.CARROT, Items.WHEAT}, {Items.GOLD_INGOT, Items.GOLD_NUGGET}, {Items.APPLE}, {Items.IRON_SWORD, Items.IRON_INGOT}};
        String[][] jobs = {{"baker"}, {"smith", "smith_help", "armorer", "toolsmith"}, {"farmer", "farmhand", "miller"}, {"hen_keeper"}, {"milker"}, {"servant", "attendant"},
                {"cook"}, {"innkeeper", "tapster", "alewife", "herbalist"}, {"fisher", "fisherman"}, {"woodcutter"}, {"charcoaler"}, {"carpenter", "sawyer"}, {"miner"}, {"mason"},
                {"butcher"}, {"weaver", "clothier", "shepherd"}, {"tanner", "leatherworker"}, {"potter"}, {"fletcher"}, {"librarian", "cartographer", "steward", "storekeeper"},
                {"priest", "cleric"}, {"beekeeper"}, {"stablehand"}, {"goldsmith", "moneychanger"}, {"stallkeeper", "child"}, {"weaponsmith"}};
        for (int i = 0; i < jobs.length; i++) for (String j : jobs[i]) HELD.put(j, List.of(goods[i]));
    }

    /** What a resident carries off work: most often nothing, else something of its trade (none for the rest: lords, minstrels, the guild). */
    static ItemStack errand(String job, net.minecraft.util.RandomSource r) {
        List<Item> in = HELD.get(job);
        return in == null || r.nextInt(5) < 3 ? ItemStack.EMPTY : new ItemStack(in.get(r.nextInt(in.size())));
    }

    /** The sound a job makes at work, or null for a quiet one. Played softly now and then while it works near a player. */
    static @Nullable SoundEvent sound(String job) {
        return switch (job) {
            case "smith", "smith_help", "armorer", "toolsmith" -> SoundEvents.ANVIL_USE;
            case "weaponsmith" -> SoundEvents.GRINDSTONE_USE;
            case "carpenter", "sawyer", "fletcher" -> SoundEvents.AXE_STRIP.value();
            case "woodcutter" -> SoundEvents.WOOD_HIT;
            case "miner", "mason" -> SoundEvents.STONE_HIT;
            case "miller" -> SoundEvents.GRINDSTONE_USE;
            case "baker", "cook" -> SoundEvents.FURNACE_FIRE_CRACKLE;
            case "charcoaler" -> SoundEvents.CAMPFIRE_CRACKLE;
            case "farmer", "farmhand" -> SoundEvents.CROP_BREAK;
            case "milker" -> SoundEvents.COW_MILK;
            case "shepherd" -> SoundEvents.SHEEP_SHEAR;
            case "beekeeper" -> SoundEvents.BEEHIVE_WORK;
            case "fisher", "fisherman" -> SoundEvents.FISHING_BOBBER_SPLASH;
            case "weaver", "clothier" -> SoundEvents.UI_LOOM_TAKE_RESULT;
            case "tanner", "leatherworker", "saddler" -> SoundEvents.VILLAGER_WORK_LEATHERWORKER;
            case "potter" -> SoundEvents.MUD_BRICKS_PLACE;
            case "innkeeper", "tapster", "alewife" -> SoundEvents.BOTTLE_FILL;
            case "attendant" -> SoundEvents.BUCKET_EMPTY;
            case "servant" -> SoundEvents.BRUSH_GENERIC;
            case "butcher" -> SoundEvents.VILLAGER_WORK_BUTCHER;
            case "cartographer" -> SoundEvents.VILLAGER_WORK_CARTOGRAPHER;
            case "cleric", "herbalist", "priest" -> SoundEvents.VILLAGER_WORK_CLERIC;
            case "librarian", "steward" -> SoundEvents.BOOK_PAGE_TURN;
            case "moneychanger", "goldsmith" -> SoundEvents.CHAIN_PLACE;
            case "minstrel" -> SoundEvents.NOTE_BLOCK_HARP.value();
            case "hen_keeper", "stallkeeper" -> SoundEvents.BUNDLE_INSERT;
            default -> null;
        };
    }

    // ---- who trades what ----

    /** The trade sets (villager professions, the mod's coin trades) a job sells from; none: it does not trade. */
    static List<Identifier> trades(String job, int slot) {
        return switch (job) {
            case "smith" -> List.of(vanilla("toolsmith"), vanilla("armorer"));
            case "smith_help" -> List.of(vanilla("weaponsmith"));
            case "tanner" -> List.of(vanilla("leatherworker"));
            case "weaver" -> List.of(vanilla("shepherd"));
            case "potter" -> List.of(vanilla("mason"));
            case "carpenter" -> List.of(vanilla("fletcher"));
            case "miller", "farmhand" -> List.of(vanilla("farmer"));
            case "milker" -> List.of(vanilla("butcher"));
            case "fisher" -> List.of(vanilla("fisherman"));
            case "stallkeeper" -> List.of(STALLS[Math.floorMod(slot * 7 + 3, STALLS.length)]);
            case "priest" -> List.of(vanilla("cleric"));
            case "armorer", "butcher", "cartographer", "cleric", "fletcher", "leatherworker", "librarian", "mason", "toolsmith", "weaponsmith", "fisherman" -> List.of(vanilla(job));
            case "clothier" -> List.of(vanilla("shepherd"));
            case "baker", "innkeeper", "herbalist", "beekeeper", "moneychanger", "goldsmith", "minstrel" -> List.of(mod(job));
            case "alewife", "tapster" -> List.of(mod("innkeeper"));
            case "saddler" -> List.of(mod("saddler")); // town-life-plan phase 2: saddle, Saddlebags, leather barding
            default -> List.of();
        };
    }

    private static final Identifier[] STALLS = {vanilla("farmer"), vanilla("butcher"), vanilla("fisherman"), vanilla("shepherd"), mod("herbalist"), mod("baker")};

    private static Identifier vanilla(String p) {
        return Identifier.withDefaultNamespace(p);
    }

    private static Identifier mod(String p) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, p);
    }

    /** The good a job's wares come out of the store as (a sale takes one), or null for wares the store does not keep. */
    static @Nullable String product(String job, int slot) {
        return switch (job) {
            case "baker" -> "bread";
            case "miller", "farmhand" -> "flour";
            case "smith", "smith_help", "toolsmith", "armorer", "weaponsmith" -> "tools";
            case "tanner", "leatherworker", "saddler" -> "leather";
            case "weaver", "clothier" -> "cloth";
            case "potter", "mason" -> "pots";
            case "carpenter", "fletcher" -> "furniture";
            case "fisher", "fisherman" -> "fish";
            case "milker", "butcher" -> "milk";
            case "beekeeper" -> "honey";
            case "innkeeper", "alewife", "tapster" -> "bread";
            case "stallkeeper" -> switch (Math.floorMod(slot * 7 + 3, STALLS.length)) {
                case 0 -> "wheat";
                case 2 -> "fish";
                case 3 -> "cloth";
                case 5 -> "bread";
                default -> null;
            };
            default -> null;
        };
    }

    /** Fewer than this of a trader's good in store: its wares cost half again as much. */
    static final double SHORT = 8;

    /** What a resident of this job sells and buys: a few trades from each level 1-3 of its trade sets (as a villager of those levels would have). */
    static MerchantOffers offers(ServerLevel level, TownResident r, String job, int slot) {
        if (job.equals("steward")) return TownVault.exchange(); // phase 3 of town-life-plan: the steward changes coins
        MerchantOffers out = new MerchantOffers();
        for (Identifier set : trades(job, slot))
            for (int lv = 1; lv <= 3; lv++) add(level, r, out, Identifier.fromNamespaceAndPath(set.getNamespace(), set.getPath() + "/level_" + lv));
        if (r.town != null) for (Identifier set : TownGoods.sets(level, r.town, r.blockPosition(), job)) { // phase 1 of town-life-plan: the town's special goods
            int from = out.size();
            add(level, r, out, set);
            for (int i = from; i < out.size(); i++) TownGoods.dress(level, r.blockPosition(), out.get(i));
        }
        if (job.equals("innkeeper")) out.addAll(TownInn.maps(level, r)); // phase 3: maps to the places round the town
        return out;
    }

    /** As many of a trade set's trades as it gives (a villager of it would have), none for a set that is not there. */
    private static void add(ServerLevel level, TownResident r, MerchantOffers out, Identifier set) {
        TradeSet ts = level.registryAccess().lookupOrThrow(Registries.TRADE_SET).getValue(ResourceKey.create(Registries.TRADE_SET, set));
        if (ts == null) return;
        LootContext ctx = new LootContext.Builder(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, r.position())
                .withParameter(LootContextParams.THIS_ENTITY, r).withParameter(LootContextParams.ADDITIONAL_COST_COMPONENT_ALLOWED, Unit.INSTANCE)
                .create(LootContextParamSets.VILLAGER_TRADE)).create(ts.randomSequence());
        List<Holder<VillagerTrade>> left = new ArrayList<>(ts.trades().stream().toList());
        for (int n = ts.calculateNumberOfTrades(ctx); n > 0 && !left.isEmpty();) {
            MerchantOffer o = left.remove(ctx.getRandom().nextInt(left.size())).value().getOffer(ctx);
            if (o != null) {
                out.add(o);
                n--;
            }
        }
    }

    static boolean coin(ItemStack s) {
        return s.is(Coins.COPPER_COIN.get()) || s.is(Coins.SILVER_COIN.get()) || s.is(Coins.GOLD_COIN.get());
    }

    // ---- the store ----

    /** A town's store: its goods, and the clock time it was last counted up to (MIN_VALUE: never). */
    static final class Stock {
        static final Codec<Stock> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("last").forGetter(s -> s.last),
                Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("goods").forGetter(s -> s.goods)).apply(i, Stock::new));
        long last;
        final Map<String, Double> goods;

        Stock(long last, Map<String, Double> goods) {
            this.last = last;
            this.goods = new TreeMap<>(goods);
        }

        double get(String good) {
            return goods.getOrDefault(good, 0.0);
        }

        void add(String good, double n) {
            goods.put(good, Math.max(0, Math.min(CAP, get(good) + n)));
        }
    }

    static final class Store extends SavedData {
        static final Codec<Store> CODEC = Codec.unboundedMap(Codec.STRING, Stock.CODEC).xmap(m -> {
            Store s = new Store();
            m.forEach((k, v) -> s.towns.put(Long.parseLong(k), v));
            return s;
        }, s -> {
            Map<String, Stock> m = new HashMap<>();
            s.towns.forEach((k, v) -> m.put(Long.toString(k), v));
            return m;
        }).fieldOf("towns").codec();
        static final SavedDataType<Store> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "town_store"), Store::new, CODEC);
        final Map<Long, Stock> towns = new HashMap<>();

        static Store get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        Stock of(long town) {
            return towns.computeIfAbsent(town, k -> new Stock(Long.MIN_VALUE, Map.of()));
        }
    }

    static Stock stock(ServerLevel level, long town) {
        return Store.get(level).of(town);
    }

    /**
     * Counts a town's store up to its clock: the days (and part of a day) since it was last counted, at most {@link #MAX_DAYS}. A town
     * seen for the first time starts with three days' work in store. Called each second for every town a player is near, so a town
     * nobody visits is not counted until somebody comes back, then catches up at once.
     */
    static void advance(ServerLevel level, TownResidents.Town town) {
        Store store = Store.get(level);
        Stock s = store.of(town.key());
        long now = town.clock().applyAsLong(level);
        if (s.last == Long.MIN_VALUE) {
            work(s, alive(level, town), 3);
            s.last = now;
        } else if (now > s.last) {
            work(s, alive(level, town), Math.min(MAX_DAYS, (now - s.last) / (double) Calendar.CLOCK_DAY));
            s.last = now;
        } else if (now < s.last) s.last = now; // the clock set back
        else return;
        store.setDirty();
    }

    /** The jobs of the living, by count. */
    static Map<String, Integer> alive(ServerLevel level, TownResidents.Town town) {
        TownResidents.Roster r = TownResidents.Roster.get(level);
        Map<String, Integer> jobs = new HashMap<>();
        for (TownResidents.Person p : town.people()) if (TownResidents.deadSince(r.get(town.key(), p.slot())) < 0) jobs.merge(p.job(), 1, Integer::sum);
        return jobs;
    }

    /** {@code days} of work by those living (jobs by count), whole days one at a time, then the part left. */
    static void work(Stock s, Map<String, Integer> jobs, double days) {
        for (; days >= 1; days--) day(s, jobs, 1);
        if (days > 0) day(s, jobs, days);
    }

    /** Part {@code f} of a day: each trade in turn works as far as its goods go, then everyone eats. */
    private static void day(Stock s, Map<String, Integer> jobs, double f) {
        int all = 0;
        for (int n : jobs.values()) all += n;
        for (var e : WORK.entrySet()) {
            int n = jobs.getOrDefault(e.getKey(), 0);
            if (n == 0) continue;
            Work w = e.getValue();
            double share = n * f;
            for (var in : w.in().entrySet()) share = Math.min(share, s.get(in.getKey()) / in.getValue());
            if (share <= 0) continue;
            for (var in : w.in().entrySet()) s.add(in.getKey(), -in.getValue() * share);
            for (var out : w.out().entrySet()) s.add(out.getKey(), out.getValue() * share);
        }
        s.add("bread", -EAT * all * f); // nobody starves: an empty store only means no bread to sell
    }

    // ---- where things are ----

    /** Each town's buildings' doors (the cell before each), by building name: where the carried goods go. */
    private static final Map<Long, Map<String, List<BlockPos>>> PLACES = new ConcurrentHashMap<>();

    static void places(long town, TownLand t) {
        Map<String, List<BlockPos>> out = new HashMap<>();
        for (TownLand.Building b : t.buildings)
            if (!b.name.equals("home")) out.computeIfAbsent(b.name, k -> new ArrayList<>()).add(b.name.equals("castle") ? castleGate(t) : TownResidents.doorOf(t, b));
        BlockPos fair = TownFair.stop(t);
        double[] sq = t.square();
        if (fair != null) out.put(TownFair.STOP, List.of(fair, new BlockPos(t.cx + (int) sq[0], t.ground((int) sq[0], (int) sq[1]), t.cz + (int) sq[1])));
        PLACES.put(town, out);
    }

    /** On the square, on its castle side: what is brought to the castle is handed in at its gate there. */
    private static BlockPos castleGate(TownLand t) {
        double[] sq = t.square();
        double d = Math.max(1, Math.hypot(sq[0], sq[1]));
        int x = (int) Math.round(sq[0] - sq[0] / d * 12), z = (int) Math.round(sq[1] - sq[1] / d * 12);
        return new BlockPos(t.cx + x, t.ground(x, z), t.cz + z);
    }

    /** The nearest door of the first kind of building in {@code to} the town has, or null. */
    static @Nullable BlockPos destination(long town, List<String> to, BlockPos from) {
        Map<String, List<BlockPos>> p = PLACES.get(town);
        if (p == null) return null;
        for (String name : to) {
            List<BlockPos> l = p.get(name);
            if (l == null || l.isEmpty()) continue;
            BlockPos best = null;
            for (BlockPos d : l) if (best == null || d.distSqr(from) < best.distSqr(from)) best = d;
            return best;
        }
        return null;
    }

    /** All of the town's places called {@code name}, in the order they were found (empty if none). */
    static List<BlockPos> all(long town, String name) {
        Map<String, List<BlockPos>> p = PLACES.get(town);
        return p == null ? List.of() : p.getOrDefault(name, List.of());
    }

    /** The tests: a building's door in a made-up town. */
    static void place(long town, String name, BlockPos door) {
        PLACES.computeIfAbsent(town, k -> new ConcurrentHashMap<>()).computeIfAbsent(name, k -> new ArrayList<>()).add(door);
    }

    static void forget() {
        PLACES.clear();
    }

    private TownWork() {}
}
