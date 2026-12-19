package com.mechanical.village;

import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mechanical.Calendar;
import com.mechanical.Coins;
import com.mechanical.people.OakQuests.Task;
import com.mechanical.people.Tribe;
import com.mechanical.people.TribeDialog;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The notice board on a town's square (docs/town-life-plan.md 3a, phases 8-9): the Capital's street notice board, set by the
 * square's benches (TownBuildings#dress). Each dawn the town pins up 3 to 5 notices (one more in a big town), the same for every
 * player: goods its store is short of ({@link Task#BRING}), a wolf pack at the fold ({@link Task#HUNT}: only that pack counts), a
 * cart to see to the nearest poor village ({@link Task#ESCORT}) and someone lost out on the land ({@link Task#FIND}). A player
 * takes a notice (a Posted Notice item naming the job, who wrote it and the pay), at most {@link #MAX_TAKEN} at a time, does the
 * job and hands the notice to the resident who wrote it (button "Hand in the notice"); an escort and a lost person are paid where
 * the job ends. A notice is for coins and standing with the town. Kept as SavedData {@code town_notices}: each town's board of the
 * day and each player's notices taken.
 */
@EventBusSubscriber(modid = MODID)
public final class TownNotices {
    public static final DeferredItem<Item> POSTED_NOTICE = ITEMS.registerSimpleItem("posted_notice", p -> p.stacksTo(1));
    /** The board's block (the Capital's street notice board, two cells tall). */
    static final Identifier BOARD = Identifier.fromNamespaceAndPath(MODID, "castle_street_notice_board");
    static final int MAX_TAKEN = 2, STANDING = 2, ODD_JOBS = 10;
    /** A resident count from which a town is big: one notice more. */
    static final int BIG = 200;

    /** A good the store may want: what is brought for it, how many, the pay (copper), who wants it, in order of who is asked. */
    record Want(Item item, int count, int pay, List<String> posters) {}

    static final Map<String, Want> WANTS = new LinkedHashMap<>();

    static {
        WANTS.put("wheat", new Want(Items.WHEAT, 16, 12, List.of("miller", "baker")));
        WANTS.put("ore", new Want(Items.RAW_IRON, 8, 30, List.of("smith_help", "smith")));
        WANTS.put("charcoal", new Want(Items.CHARCOAL, 16, 16, List.of("smith_help", "smith")));
        WANTS.put("logs", new Want(Items.OAK_LOG, 16, 14, List.of("sawyer", "carpenter")));
        WANTS.put("planks", new Want(Items.OAK_PLANKS, 32, 12, List.of("carpenter")));
        WANTS.put("wool", new Want(Items.WOOL.white(), 12, 20, List.of("weaver")));
        WANTS.put("hides", new Want(Items.LEATHER, 8, 24, List.of("tanner")));
        WANTS.put("fish", new Want(Items.COD, 10, 15, List.of("innkeeper", "fisher")));
        WANTS.put("eggs", new Want(Items.EGG, 12, 10, List.of("baker", "innkeeper")));
        WANTS.put("honey", new Want(Items.HONEY_BOTTLE, 4, 18, List.of("innkeeper")));
        WANTS.put("iron", new Want(Items.IRON_INGOT, 6, 40, List.of("smith")));
    }

    /** Who asks for a wolf pack to be cut down, in order. */
    static final List<String> HERDERS = List.of("shepherd", "milker", "farmer", "steward");

    /** One notice: its job, what it is about (a good, the prey, a place's name), how many, its pay in copper, its writer's job, where it leads. */
    public record Notice(Task task, String what, int count, int pay, String poster, BlockPos at) {
        static final Codec<Notice> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.xmap(Task::valueOf, Task::name).fieldOf("task").forGetter(Notice::task),
                Codec.STRING.fieldOf("what").forGetter(Notice::what), Codec.INT.fieldOf("count").forGetter(Notice::count), Codec.INT.fieldOf("pay").forGetter(Notice::pay),
                Codec.STRING.fieldOf("poster").forGetter(Notice::poster), BlockPos.CODEC.fieldOf("at").forGetter(Notice::at)).apply(i, Notice::new));
    }

    record Board(long day, List<Notice> notices) {
        static final Codec<Board> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("day").forGetter(Board::day),
                Notice.CODEC.listOf().fieldOf("notices").forGetter(Board::notices)).apply(i, Board::new));
    }

    /** A notice a player took: which board and day, how far it is (kills; an escort or a lost person 1 when there), done and handed in. */
    static final class Taken {
        static final Codec<Taken> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("town").forGetter(t -> t.town),
                Codec.LONG.fieldOf("day").forGetter(t -> t.day), Codec.INT.fieldOf("index").forGetter(t -> t.index), Codec.INT.fieldOf("done").forGetter(t -> t.done),
                Codec.BOOL.fieldOf("over").forGetter(t -> t.over), Codec.LONG.optionalFieldOf("since", 0L).forGetter(t -> t.since),
                net.minecraft.core.UUIDUtil.CODEC.optionalFieldOf("who").forGetter(t -> java.util.Optional.ofNullable(t.who))).apply(i, Taken::new));
        final long town, day;
        final int index;
        int done;
        /** Handed in (or failed): kept for the day so the same notice is not taken twice. */
        boolean over;
        /** Game time it was taken (an escort's or a search's time runs from it). */
        long since;
        /** The cart's leader or the lost one, once out. */
        @Nullable UUID who;

        Taken(long town, long day, int index, int done, boolean over, long since, java.util.Optional<UUID> who) {
            this(town, day, index, done, over, since);
            this.who = who.orElse(null);
        }

        Taken(long town, long day, int index, int done, boolean over, long since) {
            this.town = town;
            this.day = day;
            this.index = index;
            this.done = done;
            this.over = over;
            this.since = since;
        }

        String key() {
            return town + "/" + day + "/" + index;
        }
    }

    static final class Data extends SavedData {
        static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Board.CODEC).fieldOf("boards").forGetter(d -> d.boards),
                Codec.unboundedMap(Codec.STRING, Taken.CODEC.listOf()).fieldOf("taken").forGetter(d -> d.taken),
                Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("finished").forGetter(d -> d.finished)).apply(i, Data::new));
        static final SavedDataType<Data> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(MODID, "town_notices"), Data::new, CODEC);
        final Map<String, Board> boards = new HashMap<>();
        /** Player id -> their notices of the last days. */
        final Map<String, List<Taken>> taken = new HashMap<>();
        /** Player id -> notices handed in, ever. */
        final Map<String, Integer> finished = new HashMap<>();

        Data() {}

        Data(Map<String, Board> boards, Map<String, List<Taken>> taken, Map<String, Integer> finished) {
            this.boards.putAll(boards);
            taken.forEach((k, v) -> this.taken.put(k, new ArrayList<>(v)));
            this.finished.putAll(finished);
        }

        static Data get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        List<Taken> of(Player p) {
            return taken.computeIfAbsent(p.getUUID().toString(), k -> new ArrayList<>());
        }
    }

    private TownNotices() {}

    // ---- the day's board ----

    static long day(ServerLevel level, TownResidents.Town town) {
        return Calendar.day(town.clock().applyAsLong(level));
    }

    /** The town's notices of today: made at the first look after dawn, the same for everyone all day. */
    static List<Notice> board(ServerLevel level, TownResidents.Town town) {
        Data data = Data.get(level);
        long day = day(level, town);
        Board b = data.boards.get(Long.toString(town.key()));
        if (b == null || b.day() != day) {
            b = new Board(day, make(level, town, day));
            data.boards.put(Long.toString(town.key()), b);
            data.setDirty();
        }
        return b.notices();
    }

    private static @Nullable String poster(List<String> who, Set<String> jobs) {
        for (String j : who) if (jobs.contains(j)) return j;
        return null;
    }

    private static TownResidents.@Nullable Person person(TownResidents.Town town, String job) {
        for (TownResidents.Person p : town.people()) if (p.job().equals(job)) return p;
        return null;
    }

    /** The day's notices, by the town's seed and the day: the jobs that can be offered, the goods the store has least of. */
    static List<Notice> make(ServerLevel level, TownResidents.Town town, long day) {
        Random r = new Random(TownResidents.mix(town.key(), day));
        Set<String> jobs = TownWork.alive(level, town).keySet();
        int n = (town.people().size() >= BIG ? 4 : 3) + r.nextInt(2);
        List<Notice> out = new ArrayList<>();
        String herder = poster(HERDERS, jobs);
        if (herder != null && r.nextInt(3) > 0) {
            int wolves = 3 + r.nextInt(2);
            out.add(new Notice(Task.HUNT, "grey_wolf", wolves, 40 + 15 * wolves, herder, person(town, herder).post()));
        }
        TownEscorts.add(level, town, r, jobs, out); // phase 9: the cart and the lost
        TownWork.Stock s = TownWork.stock(level, town.key());
        List<String> goods = new ArrayList<>(WANTS.keySet());
        goods.removeIf(g -> poster(WANTS.get(g).posters(), jobs) == null);
        java.util.Collections.shuffle(goods, r);
        goods.sort(java.util.Comparator.comparingDouble(g -> Math.floor(s.get(g) / TownWork.SHORT))); // the shortest first, ties by chance
        for (String g : goods) {
            if (out.size() >= n) break;
            Want w = WANTS.get(g);
            String who = poster(w.posters(), jobs);
            out.add(new Notice(Task.BRING, g, w.count(), w.pay(), who, person(town, who).post()));
        }
        return out;
    }

    // ---- the Posted Notice ----

    /** What a notice says, on the board and on the item: its heading, who wants it and the pay. */
    static ItemStack paper(TownResidents.Town town, long day, int index, Notice n) {
        ItemStack s = new ItemStack(POSTED_NOTICE.get());
        CompoundTag t = new CompoundTag();
        t.putLong("town", town.key());
        t.putLong("day", day);
        t.putInt("index", index);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        s.set(DataComponents.CUSTOM_NAME, heading(n).copy().withStyle(s2 -> s2.withItalic(false).withColor(ChatFormatting.GOLD)));
        List<Component> lore = new ArrayList<>(List.of(
                Component.translatable("notice.mechanical." + n.task().name().toLowerCase(java.util.Locale.ROOT) + ".text", n.count(), what(n)).withStyle(ChatFormatting.GRAY)));
        if (n.task() == Task.FIND) lore.add(TownEscorts.where(town, n).copy().withStyle(ChatFormatting.GRAY));
        lore.add(Component.translatable("notice.mechanical.from", Component.translatable("notice.mechanical.poster." + n.poster()), town.name()).withStyle(ChatFormatting.GRAY));
        lore.add(Component.translatable("notice.mechanical.pay", coins(n.pay())).withStyle(ChatFormatting.YELLOW));
        s.set(DataComponents.LORE, new ItemLore(lore));
        return s;
    }

    /** Copper as its coins, biggest first: "1 Silver 5 Copper". */
    static Component coins(int copper) {
        int[] c = Coins.split(copper);
        String[] names = {"gold", "silver", "copper"};
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        for (int i = 0; i < 3; i++)
            if (c[i] > 0 || copper == 0 && i == 2) out.append(out.getSiblings().isEmpty() ? Component.empty() : Component.literal(" "))
                    .append(Component.translatable("notice.mechanical.coins." + names[i], c[i]));
        return out;
    }

    static Component heading(Notice n) {
        return Component.translatable("notice.mechanical." + n.task().name().toLowerCase(java.util.Locale.ROOT), n.count(), what(n));
    }

    /** The good, the prey or the place a notice is about, by name. */
    static Component what(Notice n) {
        return switch (n.task()) {
            case BRING -> new ItemStack(WANTS.get(n.what()).item()).getHoverName();
            case HUNT -> Component.translatable("entity.mechanical." + n.what());
            default -> Component.literal(n.what());
        };
    }

    /** The board, day and index on a Posted Notice; null for anything else. */
    static long[] of(ItemStack s) {
        CustomData d = s.is(POSTED_NOTICE.get()) ? s.get(DataComponents.CUSTOM_DATA) : null;
        if (d == null) return null;
        CompoundTag t = d.copyTag();
        return new long[] {t.getLongOr("town", 0), t.getLongOr("day", 0), t.getIntOr("index", 0)};
    }

    /** The slot holding the paper of {@code t}, or -1. */
    static int slot(Player p, Taken t) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            long[] k = of(inv.getItem(i));
            if (k != null && k[0] == t.town && k[1] == t.day && k[2] == t.index) return i;
        }
        return -1;
    }

    /** The notices the player is on: taken, not handed in, its paper still carried (a paper thrown away gives the job up). */
    static List<Taken> open(Player p, Data data) {
        List<Taken> out = new ArrayList<>();
        for (Taken t : data.of(p)) if (!t.over && slot(p, t) >= 0) out.add(t);
        return out;
    }

    static @Nullable Notice notice(ServerLevel level, Taken t) {
        Board b = Data.get(level).boards.get(Long.toString(t.town));
        return b != null && b.day() == t.day && t.index < b.notices().size() ? b.notices().get(t.index) : null;
    }

    /** Takes notice {@code index} of today's board: its paper into the inventory, a wolf pack set loose for a hunt. The words said back. */
    static Component take(ServerPlayer p, TownResidents.Town town, int index) {
        ServerLevel level = p.level();
        List<Notice> board = board(level, town);
        if (index < 0 || index >= board.size()) return Component.empty();
        Data data = Data.get(level);
        long day = day(level, town);
        List<Taken> mine = data.of(p);
        mine.removeIf(t -> t.day < day - 3); // a few days kept, so an escort under way still counts
        for (Taken t : mine)
            if (t.town == town.key() && t.day == day && t.index == index && (t.over || slot(p, t) >= 0))
                return Component.translatable(t.over ? "message.mechanical.notice.done_today" : "message.mechanical.notice.have");
        if (open(p, data).size() >= MAX_TAKEN) return Component.translatable("message.mechanical.notice.two", MAX_TAKEN);
        mine.removeIf(t -> t.town == town.key() && t.day == day && t.index == index); // its paper was lost: start over
        Taken t = new Taken(town.key(), day, index, 0, false, level.getGameTime());
        mine.add(t);
        data.setDirty();
        Notice n = board.get(index);
        Coins.hand(p, paper(town, day, index, n));
        TownEscorts.HOMES.put(town.key(), TownEscorts.home(town));
        if (n.task() == Task.HUNT) pack(level, p, t, n);
        else if (n.task() == Task.ESCORT || n.task() == Task.FIND) TownEscorts.start(level, p, town, t, n);
        Towns.award(p, "town_notice");
        level.playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
        return Component.translatable("message.mechanical.notice.taken", heading(n));
    }

    // ---- the hunt ----

    /** The persistent tag on a notice's wolves: "player/town/day/index". */
    static final String MARK = "mechanical_notice";

    /** The pack: a notice's wolves, 24 to 32 blocks out from the fold, every one marked with the player's notice. */
    static List<Mob> pack(ServerLevel level, ServerPlayer p, Taken t, Notice n) {
        List<Mob> out = new ArrayList<>();
        double a = level.getRandom().nextDouble() * Math.PI * 2, d = 24 + level.getRandom().nextInt(9);
        BlockPos den = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, n.at().offset((int) (Math.cos(a) * d), 0, (int) (Math.sin(a) * d)));
        for (int i = 0; i < n.count(); i++) {
            Mob wolf = com.mechanical.wildlife.Wildlife.GREY_WOLF.get().create(level, EntitySpawnReason.EVENT);
            if (wolf == null) continue;
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, den.offset(i % 2 * 2 - 1, 0, i / 2 * 2 - 1));
            wolf.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
            wolf.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.EVENT, null);
            wolf.setPersistenceRequired();
            wolf.getPersistentData().putString(MARK, p.getUUID() + "/" + t.key());
            level.addFreshEntity(wolf);
            out.add(wolf);
        }
        return out;
    }

    /** One of a notice's wolves died, by whoever's hand: it counts for the notice. */
    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        String mark = event.getEntity().getPersistentData().getStringOr(MARK, "");
        if (mark.isEmpty()) return;
        int cut = mark.indexOf('/');
        String player = mark.substring(0, cut), key = mark.substring(cut + 1);
        Data data = Data.get(level);
        for (Taken t : data.taken.getOrDefault(player, List.of()))
            if (t.key().equals(key) && !t.over) {
                Notice was = notice(level, t);
                if (was != null && was.task() != Task.HUNT) { // the cart's leader, the lost one
                    TownEscorts.died(level, player, t, was);
                    return;
                }
                t.done++;
                data.setDirty();
                Notice n = notice(level, t);
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(UUID.fromString(player));
                if (p != null && n != null) p.sendOverlayMessage(Component.translatable("message.mechanical.notice.wolves", Math.min(t.done, n.count()), n.count()));
            }
    }

    // ---- handing in ----

    /** The player's notice this resident wrote (its job, its town), or null. */
    static @Nullable Taken forPoster(ServerPlayer p, TownResident r) {
        if (r.town == null || r.person == null) return null;
        for (Taken t : open(p, Data.get(p.level()))) {
            Notice n = notice(p.level(), t);
            if (t.town == r.town.key() && n != null && n.poster().equals(r.person.job()) && (n.task() == Task.BRING || n.task() == Task.HUNT)) return t;
        }
        return null;
    }

    /** "Hand in the notice" for one who wrote one of the player's notices. */
    static int buttons(TownResident r, ServerPlayer p) {
        return forPoster(p, r) != null ? TribeDialog.NOTICE : 0;
    }

    static boolean answer(TownResident r, ServerPlayer p, int choice) {
        if (choice != TribeDialog.CHOOSE_NOTICE) return false;
        TribeDialog.open(p, r, handIn(p, r), buttons(r, p));
        return true;
    }

    /** Hands the resident the notice they wrote: what it asks taken (goods into the town's store), the pay and standing given. */
    static Component handIn(ServerPlayer p, TownResident r) {
        Taken t = forPoster(p, r);
        if (t == null) return Component.translatable("message.mechanical.notice.none");
        Notice n = notice(p.level(), t);
        if (n.task() == Task.BRING) {
            Want w = WANTS.get(n.what());
            if (p.getInventory().countItem(w.item()) < n.count()) return Component.translatable("talk.mechanical.notice.bring", n.count(), new ItemStack(w.item()).getHoverName());
            take(p.getInventory(), w.item(), n.count());
            TownWork.Store store = TownWork.Store.get(p.level());
            store.of(r.town.key()).add(n.what(), n.count());
            store.setDirty();
        } else if (t.done < n.count()) return Component.translatable("talk.mechanical.notice.wolves", n.count() - t.done);
        finish(p, t, n, r.town.key(), r);
        return Component.translatable("talk.mechanical.notice.thanks");
    }

    /** A notice done: its paper taken, the pay and standing given, the count of odd jobs. */
    static void finish(ServerPlayer p, Taken t, Notice n, long town, @Nullable Entity by) {
        ServerLevel level = p.level();
        int at = slot(p, t);
        if (at >= 0) p.getInventory().removeItem(at, 1);
        t.over = true;
        Data data = Data.get(level);
        int done = data.finished.merge(p.getUUID().toString(), 1, Integer::sum);
        data.setDirty();
        Coins.give(p, n.pay());
        Tribe tribe = Towns.tribeAt(level, by != null ? by.blockPosition() : p.blockPosition());
        if (tribe != null) tribe.addReputation(p, STANDING);
        if (done >= ODD_JOBS) Towns.award(p, "town_notices_10");
        level.playSound(null, p.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.0F, 1.0F);
        p.sendSystemMessage(Component.translatable("message.mechanical.notice.paid", heading(n)).withStyle(ChatFormatting.GOLD));
    }

    /** A notice given up (the cart lost, the lost one dead, the time out): its paper taken back; tomorrow's board is another. */
    static void fail(ServerPlayer p, Taken t, Notice n) {
        int at = slot(p, t);
        if (at >= 0) p.getInventory().removeItem(at, 1);
        t.over = true;
        Data.get(p.level()).setDirty();
        p.sendSystemMessage(Component.translatable("message.mechanical.notice.failed", heading(n)).withStyle(ChatFormatting.RED));
    }

    // ---- the board itself ----

    /** A right-click on a town's notice board (inside a town land): its screen, today's notices to take. */
    @SubscribeEvent
    static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer p)
                || !BuiltInRegistries.BLOCK.getKey(level.getBlockState(event.getPos()).getBlock()).equals(BOARD)) return;
        var site = TownLands.at(level, event.getPos());
        TownResidents.Town town = site == null ? null : TownResidents.town(level, site);
        if (town == null) return;
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        open(p, town);
    }

    static void open(ServerPlayer p, TownResidents.Town town) {
        SimpleContainer c = new SimpleContainer(9);
        fill(p, town, c);
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new BoardMenu(id, inv, c, town), Component.translatable("container.mechanical.notice_board", town.name())));
    }

    private static void fill(ServerPlayer p, TownResidents.Town town, Container c) {
        List<Notice> board = board(p.level(), town);
        long day = day(p.level(), town);
        for (int i = 0; i < c.getContainerSize(); i++) c.setItem(i, i < board.size() ? paper(town, day, i, board.get(i)) : ItemStack.EMPTY);
    }

    /** The board's screen: a chest row of papers; a click takes a copy of one (TownNotices#take), nothing is put in. */
    public static final class BoardMenu extends ChestMenu {
        private final TownResidents.Town town;
        private final Container board;

        BoardMenu(int id, Inventory inv, Container board, TownResidents.Town town) {
            super(MenuType.GENERIC_9x1, id, inv, board, 1);
            this.town = town;
            this.board = board;
        }

        @Override
        public void clicked(int slotId, int button, ContainerInput type, Player player) {
            if (slotId >= 0 && slotId < board.getContainerSize() && player instanceof ServerPlayer sp && (type == ContainerInput.PICKUP || type == ContainerInput.QUICK_MOVE)) {
                sp.sendOverlayMessage(take(sp, town, slotId));
                fill(sp, town, board);
            }
            sendAllDataToRemote(); // the client's guess at the click is put right
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }
    }

    /** Takes up to {@code max} of {@code item} from the inventory; how many. */
    static int take(Inventory inv, Item item, int max) {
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

    // ---- for tests ----

    static Data data(ServerLevel level) {
        return Data.get(level);
    }
}
