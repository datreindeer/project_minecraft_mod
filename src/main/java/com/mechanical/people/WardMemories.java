package com.mechanical.people;

import static com.mechanical.Mechanical.ITEMS;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.mechanical.Casting;
import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.capital.FurnitureUse;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;
import com.mojang.serialization.Codec;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Memories of the Warded Wood (docs/warded-wood-ruins-plan.md §5). Twelve Weathered Letters (one item, {@link #LETTER} 1–12) in
 * the old tongue, rolled into personal ruin chests by {@link #stock}, never the same one twice to a player ({@link #FOUND}).
 * They read as runes until Eldrin translates all twelve ({@link #eldrin}): then he tells what the watch saw, the player's copies
 * read in English ({@link #TRANSLATED}), and the player gets What the Watch Saw and a Scroll of Experience. Old Ward Insignia
 * (badge, shield fragment, helm) are handed to Eldrin or Aldric for a short story and a little Defense XP. Carved stones in
 * Highwatch's and The Old Ward's walls show one line when right-clicked. Art and lang: scripts/gen_ward_memories.py.
 */
public final class WardMemories {
    public static final int LETTERS = 12, CARVINGS = 16, INSIGNIA_XP = 150;
    /** Ashford Chests roll these (the hook {@link #stock}). */
    public static final float LETTER_CHANCE = 0.7F, INSIGNIA_CHANCE = 0.15F;
    /** A Lore key with this in front opens in the enchanting table's glyphs (client.FurnitureClient). */
    public static final String RUNES = "runes:";

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> LETTER = Casting.COMPONENTS.registerComponentType(
            "ward_letter", b -> b.persistent(Codec.intRange(1, LETTERS)).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final DeferredItem<Letter> WEATHERED_LETTER = ITEMS.registerItem("weathered_letter", Letter::new,
            p -> p.stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final List<DeferredItem<Item>> INSIGNIA = List.of(
            ITEMS.registerItem("old_ward_insignia", Item::new, p -> p.stacksTo(16)),
            ITEMS.registerItem("ward_shield_fragment", Item::new, p -> p.stacksTo(16)),
            ITEMS.registerItem("rusted_warden_helm", Item::new, p -> p.stacksTo(16)));

    public static final DeferredBlock<Carved> CARVED_STONE_BRICKS = Mechanical.BLOCKS.registerBlock("carved_stone_bricks", Carved::new,
            p -> p.mapColor(MapColor.STONE).strength(1.5F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE));
    public static final DeferredBlock<Carved> CARVED_DOLOMITE_BRICKS = Mechanical.BLOCKS.registerBlock("carved_dolomite_bricks", Carved::new,
            p -> p.mapColor(MapColor.QUARTZ).strength(1.5F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE));

    static {
        ITEMS.registerSimpleBlockItem(CARVED_STONE_BRICKS);
        ITEMS.registerSimpleBlockItem(CARVED_DOLOMITE_BRICKS);
    }

    /** The letters this player has ever been given, bit n-1 for letter n (kept through death). */
    public static final Supplier<AttachmentType<Integer>> FOUND = Mechanical.ATTACHMENTS.register("ward_letters",
            () -> AttachmentType.<Integer>builder(() -> 0).serialize(Codec.INT.fieldOf("found")).copyOnDeath().build());
    /** Whether Eldrin has translated the letters for this player. */
    public static final Supplier<AttachmentType<Boolean>> TRANSLATED = Mechanical.ATTACHMENTS.register("ward_letters_read",
            () -> AttachmentType.<Boolean>builder(() -> false).serialize(Codec.BOOL.fieldOf("read")).copyOnDeath().build());

    public static void init() {}

    // ---- the hook for personal ruin chests

    /**
     * Adds this player's share of memories to a personal chest's freshly rolled contents: with {@code letterChance} a Weathered
     * Letter they have never had, with {@code insigniaChance} an Old Ward Insignia, each in a free slot. One line in any personal
     * chest's first roll (AshfordChest.Entity#contents does it for every Ashford Chest).
     */
    public static void stock(ServerPlayer player, Container box, float letterChance, float insigniaChance) {
        RandomSource r = player.getRandom();
        if (r.nextFloat() < letterChance) put(box, letter(player, r), r);
        if (r.nextFloat() < insigniaChance) put(box, new ItemStack(INSIGNIA.get(r.nextInt(INSIGNIA.size())).get()), r);
    }

    private static void put(Container box, ItemStack stack, RandomSource r) {
        if (stack.isEmpty()) return;
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < box.getContainerSize(); i++) if (box.getItem(i).isEmpty()) free.add(i);
        if (!free.isEmpty()) box.setItem(free.get(r.nextInt(free.size())), stack);
    }

    /** A letter this player has never been given (and now has), or empty once they have had all twelve. */
    public static ItemStack letter(ServerPlayer player, RandomSource r) {
        int found = player.getData(FOUND);
        List<Integer> left = new ArrayList<>();
        for (int n = 1; n <= LETTERS; n++) if ((found & 1 << n - 1) == 0) left.add(n);
        if (left.isEmpty()) return ItemStack.EMPTY;
        int n = left.get(r.nextInt(left.size()));
        player.setData(FOUND, found | 1 << n - 1);
        return letter(n);
    }

    public static ItemStack letter(int n) {
        ItemStack stack = new ItemStack(WEATHERED_LETTER.get());
        stack.set(LETTER.get(), n);
        return stack;
    }

    /** The different letters the player carries, as a mask like {@link #FOUND}. */
    static int carried(Player player) {
        int mask = 0;
        for (ItemStack s : player.getInventory()) {
            Integer n = s.get(LETTER.get());
            if (n != null) mask |= 1 << n - 1;
        }
        return mask;
    }

    // ---- Eldrin and Aldric

    /**
     * What Eldrin says about the player's memories, or null for his usual talk: an insignia in hand is taken and told of; carrying
     * letters before the translation, he comments on how many there are, and with all twelve translates them (once).
     */
    static Component eldrin(ServerPlayer player) {
        Component insignia = handIn(player, "eldrin");
        if (insignia != null) return insignia;
        if (player.getData(TRANSLATED)) return null;
        int count = Integer.bitCount(carried(player));
        if (count == 0) return null;
        if (count < LETTERS) return Component.translatable("talk.mechanical.eldrin.letters.some", count);
        translate(player);
        Component[] more = new Component[4];
        for (int i = 0; i < more.length; i++) more[i] = Component.translatable("talk.mechanical.eldrin.letters.translate." + (i + 1));
        return NpcTalk.join(Component.translatable("talk.mechanical.eldrin.letters.translate.0"), more);
    }

    /** Marks the letters read and gives What the Watch Saw and one Scroll of Experience; false if already done. */
    public static boolean translate(ServerPlayer player) {
        if (player.getData(TRANSLATED)) return false;
        player.setData(TRANSLATED, true);
        FirePit.award(player, "stone_age/what_the_watch_saw");
        ItemStack scroll = new ItemStack(ExperienceScrolls.SCROLL.get());
        if (!player.getInventory().add(scroll)) player.drop(scroll, false, net.minecraft.util.Prediction.SERVER_ONLY);
        return true;
    }

    /** An insignia in the main hand handed to {@code who} (eldrin or aldric): one taken, its story, Defense XP; else null. */
    public static Component handIn(ServerPlayer player, String who) {
        ItemStack held = player.getMainHandItem();
        for (DeferredItem<Item> kind : INSIGNIA) {
            if (!held.is(kind.get())) continue;
            held.shrink(1);
            Skills.addXp(player, Skill.DEFENSE, INSIGNIA_XP);
            return Component.translatable("talk.mechanical." + who + ".insignia." + kind.getId().getPath());
        }
        return null;
    }

    /** The line carved in the stone at pos (carving.mechanical.N), the same every time for that stone. */
    public static String carving(BlockPos pos) {
        return "carving.mechanical." + Math.floorMod(pos.hashCode() * 31 + 7, CARVINGS);
    }

    // ---- items and blocks

    /** A Weathered Letter: right-click to read, in runes until Eldrin has translated. */
    public static final class Letter extends Item {
        Letter(Item.Properties p) {
            super(p);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            Integer n = player.getItemInHand(hand).get(LETTER.get());
            if (n != null && player instanceof ServerPlayer sp && !(sp instanceof FakePlayer))
                PacketDistributor.sendToPlayer(sp, new FurnitureUse.Lore((sp.getData(TRANSLATED) ? "" : RUNES) + "lore.mechanical.ward_letter." + n));
            return InteractionResult.SUCCESS;
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
            Integer n = stack.get(LETTER.get());
            if (n != null) builder.accept(Component.translatable("tooltip.mechanical.weathered_letter.number", n, LETTERS).withStyle(ChatFormatting.GRAY));
            builder.accept(Component.translatable("tooltip.mechanical.weathered_letter.use").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** Wall stone with something scratched in it: right-click shows the line in the action bar. */
    public static final class Carved extends Block {
        public Carved(Properties properties) {
            super(properties);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer sp)
                sp.sendOverlayMessage(Component.translatable(carving(pos)).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return InteractionResult.SUCCESS;
        }
    }

    private WardMemories() {}
}
