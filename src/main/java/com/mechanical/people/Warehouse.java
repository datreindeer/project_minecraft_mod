package com.mechanical.people;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mechanical.Mechanical;
import com.mechanical.people.Neighbours.Settlement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

/**
 * Growing tribes, phase 2 (docs/growing-tribes-plan.md, part A): the stores of a camp founded after the update are real items.
 * They sit in a chest by the fire (the warehouse; taking from it in sight of the tribe is theft, CampFireTheft) and, for what comes
 * in before the chest stands or while the camp is unloaded, in a buffer in the camp's data that empties into the chest once it can.
 * Members carry what they bring in in their own 9 slots ({@link Tribesperson#pack}) and empty them into the chest (StoreGoal).
 * {@link Settlement#stock} stays the count of what is stored, by kind, so planning and every older check read it as before.
 * Camps without a Warehouse (founded before the update) keep the old counters.
 * <p>Phase 5: food is stores too ({@link #FOOD}: anything edible, one item a portion). Everyone eats a portion a day, and a
 * camp grows only with five days' food for everyone in store (Settlements).
 */
public final class Warehouse {
    public static final int VERSION = 1;
    /** The kind food counts as ({@link #kind}); wood, stone and hides are Settlement.WOOD, STONE, HIDES. */
    public static final int FOOD = 3;
    /** Camp-local spot of the chest: beside the fire, clear of the tents, the rack and the stage 2 stores. */
    static final int[] SPOT = {-4, -2};

    public final int version;
    public Optional<BlockPos> chest;
    public final List<ItemStack> buffer;
    /** The log this camp's woodcutters bring in (its climate's), fixed at founding so unloaded income never looks at the biome. */
    public final Item wood;
    /** Palisade columns left open because a player's block stands there (growing tribes phase 4); they close once it is gone. */
    public final List<BlockPos> gaps;
    /** Food in store (portions), the camp's people as last counted, the day they last ate and how many days running they went short. */
    public int food, people, hungry;
    public long lastMeal;
    /** Phase 6: the camp's families, extra shelters built (beyond the stages' four) and blocks of side builds (a new home) waiting. */
    public final List<Families.Family> families;
    public int extraHomes;
    /** Phase 8: the day the stage-4 build began, plus one; 0 before it. */
    long bigStart;
    /** Phase 11: the game time of the camp's next caravan of its own; 0 before it has one planned. */
    long nextCaravan;
    /** Phase 9: a worldgen Tribe Village that joined (its own palisade and huts), and the homes that stood when it did. */
    boolean village;
    final List<BlockPos> homes = new ArrayList<>();
    public final List<Neighbours.Placement> extra;
    /** What the chest held when last read, by kind. Not saved: rebuilt from the saved count. */
    private int[] inChest;

    Warehouse(int version, Optional<BlockPos> chest, List<ItemStack> buffer, Item wood, List<BlockPos> gaps, int food, int people, long lastMeal, int hungry,
            List<Families.Family> families, int extraHomes, List<Neighbours.Placement> extra) {
        this.version = version;
        this.families = new ArrayList<>(families);
        this.extraHomes = extraHomes;
        this.extra = new ArrayList<>(extra);
        this.food = food;
        this.people = people;
        this.lastMeal = lastMeal;
        this.hungry = hungry;
        this.gaps = new ArrayList<>(gaps);
        this.chest = chest;
        this.buffer = new ArrayList<>(buffer);
        this.wood = wood;
    }

    static Warehouse fresh(Item wood) {
        return new Warehouse(VERSION, Optional.empty(), List.of(), wood, List.of(), 0, 0, 0, 0, List.of(), 0, List.of());
    }

    static final Codec<Warehouse> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("version").forGetter(w -> w.version),
            BlockPos.CODEC.optionalFieldOf("chest").forGetter(w -> w.chest),
            ItemStack.CODEC.listOf().fieldOf("buffer").forGetter(w -> w.buffer.stream().filter(s -> !s.isEmpty()).toList()),
            BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("wood", Items.OAK_LOG).forGetter(w -> w.wood),
            BlockPos.CODEC.listOf().optionalFieldOf("gaps", List.of()).forGetter(w -> w.gaps),
            Codec.INT.optionalFieldOf("food", 0).forGetter(w -> w.food),
            Codec.INT.optionalFieldOf("people", 0).forGetter(w -> w.people),
            Codec.LONG.optionalFieldOf("last_meal", 0L).forGetter(w -> w.lastMeal),
            Codec.INT.optionalFieldOf("hungry", 0).forGetter(w -> w.hungry),
            Families.Family.CODEC.listOf().optionalFieldOf("families", List.of()).forGetter(w -> w.families),
            Codec.INT.optionalFieldOf("extra_homes", 0).forGetter(w -> w.extraHomes),
            Neighbours.Placement.CODEC.listOf().optionalFieldOf("extra", List.of()).forGetter(w -> w.extra),
            Codec.LONG.optionalFieldOf("big_start", 0L).forGetter(w -> w.bigStart),
            Codec.BOOL.optionalFieldOf("village", false).forGetter(w -> w.village),
            BlockPos.CODEC.listOf().optionalFieldOf("homes", List.of()).forGetter(w -> w.homes),
            Codec.LONG.optionalFieldOf("next_caravan", 0L).forGetter(w -> w.nextCaravan)).apply(i, (v, c, b, wo, g, f, p, m, h, fa, eh, ex, big, village, homes, next) -> {
                Warehouse w = new Warehouse(v, c, b, wo, g, f, p, m, h, fa, eh, ex);
                w.bigStart = big;
                w.village = village;
                w.nextCaravan = next;
                w.homes.addAll(homes);
                return w;
            }));

    private static final net.minecraft.tags.TagKey<Item> ROUGH_LOGS = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
            net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "rough_logs"));

    /** {@link Settlement#WOOD}, STONE or HIDES for an item the stores count, else -1. */
    static int kind(ItemStack st) {
        if (st.is(ItemTags.LOGS) || st.is(ItemTags.BAMBOO_BLOCKS) || st.is(ROUGH_LOGS)) return Settlement.WOOD;
        if (st.is(Mechanical.LOOSE_STONE.get().asItem()) || st.is(Items.COBBLESTONE) || st.is(Mechanical.ROCK_CHUNKS)) return Settlement.STONE;
        if (st.is(Mechanical.RAW_HIDE.get()) || st.is(Mechanical.SCRAPED_HIDE.get())) return Settlement.HIDES;
        if (st.has(net.minecraft.core.component.DataComponents.FOOD)) return FOOD;
        return -1;
    }

    /** What a kind of work brings in at this camp: its climate's logs, loose stones, raw hides. */
    ItemStack item(int kind, int count) {
        Item it = switch (kind) {
            case Settlement.WOOD -> wood;
            case Settlement.STONE -> Mechanical.LOOSE_STONE.get().asItem();
            default -> Mechanical.RAW_HIDE.get();
        };
        return new ItemStack(it, count);
    }

    /** The chest, while it stands and is loaded; else null. */
    Container chest(ServerLevel level) {
        if (chest.isEmpty() || !level.isLoaded(chest.get())) return null;
        BlockPos p = chest.get();
        return level.getBlockState(p).is(Blocks.CHEST) && level.getBlockEntity(p) instanceof Container c ? c : null;
    }

    /** Puts items in the stores: into the chest while it is loaded and has room, the rest into the buffer. */
    void add(ServerLevel level, Settlement s, ItemStack stack) {
        Container c = chest(level);
        ItemStack rest = c == null ? stack.copy() : HopperBlockEntity.addItem(null, c, stack.copy(), null);
        if (!rest.isEmpty() && kind(rest) >= 0) merge(buffer, rest); // other things (bark, sticks) only go in a chest with room
        recount(level, s);
    }

    /** Empties the buffer into the chest as far as it has room. */
    void flush(ServerLevel level, Settlement s) {
        Container c = chest(level);
        if (c != null && !buffer.isEmpty()) {
            List<ItemStack> left = new ArrayList<>();
            for (ItemStack st : buffer) {
                ItemStack rest = HopperBlockEntity.addItem(null, c, st, null);
                if (!rest.isEmpty()) left.add(rest);
            }
            buffer.clear();
            buffer.addAll(left);
        }
        recount(level, s);
    }

    /** Takes {@code cost} (wood, stone, hides) out of the stores, buffer first; false, and nothing taken, if it isn't all there. */
    boolean take(ServerLevel level, Settlement s, int[] cost) {
        recount(level, s);
        for (int k = 0; k < 3; k++) if (s.stock[k] < cost[k]) return false;
        int[] left = cost.clone();
        for (ItemStack st : buffer) takeFrom(st, left);
        buffer.removeIf(ItemStack::isEmpty);
        Container c = chest(level);
        if (c != null) {
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack st = c.getItem(i);
                if (takeFrom(st, left)) c.setItem(i, st.isEmpty() ? ItemStack.EMPTY : st);
            }
            c.setChanged();
        } else for (int k = 0; k < 3; k++) takeUnseen(k, left[k]);
        recount(level, s);
        return true;
    }

    /** Takes up to {@code n} portions of food out of the stores, buffer first; how many there were. */
    int eat(ServerLevel level, Settlement s, int n) {
        int[] left = {0, 0, 0, n};
        for (ItemStack st : buffer) takeFrom(st, left);
        buffer.removeIf(ItemStack::isEmpty);
        Container c = chest(level);
        if (c != null) {
            for (int i = 0; i < c.getContainerSize() && left[FOOD] > 0; i++) {
                ItemStack st = c.getItem(i);
                if (takeFrom(st, left)) c.setItem(i, st.isEmpty() ? ItemStack.EMPTY : st);
            }
            c.setChanged();
        } else left[FOOD] -= takeUnseen(FOOD, left[FOOD]);
        recount(level, s);
        return n - left[FOOD];
    }

    /** Taken from the chest while it was unloaded, by kind: comes out once it is loaded again. Not saved (a restart forgives it). */
    private final int[] pending = new int[4];

    /** Takes up to {@code n} of {@code kind} out of the unloaded chest's last count; how many there were. */
    private int takeUnseen(int kind, int n) {
        if (inChest == null) return 0;
        int got = Math.max(0, Math.min(n, inChest[kind]));
        pending[kind] += got;
        inChest[kind] -= got;
        return got;
    }

    private static boolean takeFrom(ItemStack st, int[] left) {
        int k = kind(st);
        if (k < 0 || k >= left.length || left[k] <= 0) return false;
        int n = Math.min(left[k], st.getCount());
        st.shrink(n);
        left[k] -= n;
        return true;
    }

    /** Sets the camp's count from the chest (if it can be read; a chest that is gone counts as empty) and the buffer. */
    void recount(ServerLevel level, Settlement s) {
        if (inChest == null) {
            inChest = new int[4];
            int[] buf = count(buffer);
            for (int k = 0; k < 3; k++) inChest[k] = Math.max(0, s.stock[k] - buf[k]);
            inChest[FOOD] = Math.max(0, food - buf[FOOD]);
        }
        Container c = chest(level);
        if (c != null && java.util.Arrays.stream(pending).anyMatch(n -> n > 0)) { // what was taken while it was unloaded comes out now
            int[] left = pending.clone();
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack st = c.getItem(i);
                if (takeFrom(st, left)) c.setItem(i, st.isEmpty() ? ItemStack.EMPTY : st);
            }
            java.util.Arrays.fill(pending, 0);
        }
        if (c != null) {
            java.util.Arrays.fill(inChest, 0);
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack st = c.getItem(i);
                int k = kind(st);
                if (k >= 0) inChest[k] += st.getCount();
            }
        } else if (chest.isPresent() && level.isLoaded(chest.get())) {
            chest = Optional.empty(); // broken or taken away: what was in it is gone from the stores
            java.util.Arrays.fill(inChest, 0);
        }
        int[] buf = count(buffer);
        for (int k = 0; k < 3; k++) s.stock[k] = inChest[k] + buf[k];
        food = inChest[FOOD] + buf[FOOD];
    }

    /** Wood, stone, hides and food (portions) in {@code stacks}. */
    static int[] count(Iterable<ItemStack> stacks) {
        int[] n = new int[4];
        for (ItemStack st : stacks) {
            int k = kind(st);
            if (k >= 0) n[k] += st.getCount();
        }
        return n;
    }

    /** Adds {@code st} to a list of stacks, topping up stacks of the same item first. */
    static void merge(List<ItemStack> into, ItemStack st) {
        for (ItemStack have : into) {
            if (st.isEmpty()) return;
            if (ItemStack.isSameItemSameComponents(have, st) && have.getCount() < have.getMaxStackSize()) {
                int n = Math.min(st.getCount(), have.getMaxStackSize() - have.getCount());
                have.grow(n);
                st.shrink(n);
            }
        }
        while (!st.isEmpty()) into.add(st.split(st.getMaxStackSize()));
    }
}
