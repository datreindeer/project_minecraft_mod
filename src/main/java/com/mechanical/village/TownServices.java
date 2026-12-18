package com.mechanical.village;

import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.Calendar;
import com.mechanical.Coins;
import com.mechanical.Mechanical;
import com.mechanical.people.TribeDialog;
import com.mechanical.tools.ToolParts;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The towns' services (docs/town-life-plan.md, phase 2): the smith mends and reinforces tools for coins, the saddler sells
 * Saddlebags (nine slots on a horse), and the stablemaster hires out a horse against a deposit. A hired horse goes home after
 * {@link #HIRE_DAYS} days (no deposit back); left unridden at any town's stablemaster with its hirer by, it goes into the stable
 * and the deposit comes back. The hires are kept in SavedData, so a horse far off and unloaded still counts its days.
 */
@EventBusSubscriber(modid = MODID)
public final class TownServices {
    /** Reinforced: a quarter more durability, once per tool. */
    public static final float REINFORCE = 1.25F;
    public static final int HIRE_DAYS = 3, HIRE_DEPOSIT = 2 * Coins.GOLD, HIRE_FEE = 3 * Coins.SILVER;
    /** How near the stablemaster a hired horse must be left. */
    static final double STABLE_REACH = 12;

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> REINFORCED = com.mechanical.Casting.COMPONENTS.registerComponentType(
            "reinforced", b -> b.persistent(Unit.CODEC).networkSynchronized(net.minecraft.network.codec.StreamCodec.unit(Unit.INSTANCE)));
    public static final DeferredItem<Item> SADDLEBAGS = ITEMS.registerSimpleItem("saddlebags", p -> p.stacksTo(1));
    /** A horse's saddlebags: absent without them, else their nine slots. */
    public static final Supplier<AttachmentType<ItemContainerContents>> BAGS = Mechanical.ATTACHMENTS.register("saddlebags",
            () -> AttachmentType.builder(() -> ItemContainerContents.EMPTY).serialize(ItemContainerContents.CODEC.fieldOf("bags")).build());
    /** A hired horse: its hire's id in the book. */
    public static final Supplier<AttachmentType<Long>> HIRED = Mechanical.ATTACHMENTS.register("hired_horse",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG.fieldOf("hire")).build());

    // ---- the dialog ----

    /** Extra buttons a resident at work offers this player: the smith mends and reinforces what they hold, the stablemaster hires. */
    static int buttons(TownResident r, ServerPlayer player) {
        if (r.person == null) return 0;
        int rumour = TownInn.tells(r) ? TribeDialog.RUMOUR : 0; // phase 3: the inn's folk and those on the square
        if (!r.atWork()) return rumour;
        return rumour | switch (r.person.job()) {
            case "smith", "toolsmith", "armorer", "weaponsmith" -> {
                ItemStack held = player.getMainHandItem();
                if (!held.isDamageableItem()) yield 0;
                yield (held.isDamaged() ? TribeDialog.MEND : 0) | (held.has(REINFORCED.get()) ? 0 : TribeDialog.REINFORCE);
            }
            case "stablemaster" -> TribeDialog.HIRE_HORSE;
            case "innkeeper" -> TribeDialog.RENT_BED;
            case "steward" -> TribeDialog.VAULT | TribeDialog.EXCHANGE;
            default -> 0;
        };
    }

    /** A click on one of those buttons; false: not one of them. */
    static boolean answer(TownResident r, ServerPlayer player, int choice) {
        switch (choice) {
            case TribeDialog.CHOOSE_MEND -> say(player, r, mend(player, player.getMainHandItem()));
            case TribeDialog.CHOOSE_REINFORCE -> say(player, r, reinforce(player, player.getMainHandItem()));
            case TribeDialog.CHOOSE_HIRE_HORSE -> say(player, r, hire(player, r));
            case TribeDialog.CHOOSE_RENT_BED -> say(player, r, TownInn.rent(player, r));
            case TribeDialog.CHOOSE_VAULT -> TownVault.open(player);
            case TribeDialog.CHOOSE_EXCHANGE -> r.openTrade(player);
            case TribeDialog.CHOOSE_RUMOUR -> say(player, r, TownInn.tell(player, r, TownInn.rumour((ServerLevel) r.level(), r)));
            default -> {
                return false;
            }
        }
        return true;
    }

    private static void say(ServerPlayer player, TownResident r, Component line) {
        boolean trades = r.person != null && !TownWork.trades(r.person.job(), r.person.slot()).isEmpty() && r.atWork();
        TribeDialog.open(player, r, line, (trades ? TribeDialog.TRADE : 0) | buttons(r, player));
    }

    // ---- the smith ----

    /** The metal's worth in copper: what a whole mend of it costs (half for a tool half worn). */
    static int metal(ItemStack tool) {
        int tier = ToolParts.tier(tool.getItem());
        String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(tool.getItem()).getPath();
        if (path.startsWith("diamond") || path.startsWith("netherite")) tier = 5;
        return 10 + 10 * tier;
    }

    static int mendPrice(ItemStack tool) {
        return Math.max(1, (int) Math.ceil(metal(tool) * tool.getDamageValue() / (double) tool.getMaxDamage()));
    }

    static int reinforcePrice(ItemStack tool) {
        return 2 * metal(tool) + 20;
    }

    /** Mends the tool whole for {@link #mendPrice}. */
    static Component mend(ServerPlayer player, ItemStack tool) {
        if (!tool.isDamageableItem() || !tool.isDamaged()) return Component.translatable("talk.mechanical.town.smith.nothing");
        int price = mendPrice(tool);
        if (!Coins.pay(player, price)) return Component.translatable("talk.mechanical.town.short", coins(price));
        tool.setDamageValue(0);
        player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.NEUTRAL, 0.6F, 1.1F);
        Towns.award(player, "town_mended");
        return Component.translatable("talk.mechanical.town.smith.mended", tool.getHoverName(), coins(price));
    }

    /** A quarter more durability, once per tool, for {@link #reinforcePrice}. */
    static Component reinforce(ServerPlayer player, ItemStack tool) {
        if (!tool.isDamageableItem()) return Component.translatable("talk.mechanical.town.smith.nothing");
        if (tool.has(REINFORCED.get())) return Component.translatable("talk.mechanical.town.smith.already");
        int price = reinforcePrice(tool);
        if (!Coins.pay(player, price)) return Component.translatable("talk.mechanical.town.short", coins(price));
        tool.set(REINFORCED.get(), Unit.INSTANCE);
        tool.set(DataComponents.MAX_DAMAGE, Math.round(tool.getMaxDamage() * REINFORCE));
        player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.NEUTRAL, 0.6F, 0.8F);
        Towns.award(player, "town_reinforced");
        return Component.translatable("talk.mechanical.town.smith.reinforced", tool.getHoverName(), coins(price));
    }

    /** A price in words: "3 Silver 4 Copper". */
    static Component coins(int copper) {
        int[] s = Coins.split(copper);
        return Component.translatable("talk.mechanical.town.coins", s[0], s[1], s[2]);
    }

    // ---- saddlebags ----

    static boolean hasBags(AbstractHorse horse) {
        return horse.hasData(BAGS);
    }

    @SubscribeEvent
    static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof AbstractHorse horse) || !(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) return;
        ItemStack held = player.getMainHandItem();
        if (held.is(SADDLEBAGS.get()) && !hasBags(horse) && horse.isTamed() && horse.isSaddled()) {
            put(horse);
            if (!player.isCreative()) held.shrink(1);
            horse.playSound(SoundEvents.HORSE_SADDLE.value(), 0.8F, 1.0F);
            Towns.award(player, "town_saddlebags");
        } else if (held.isEmpty() && player.isShiftKeyDown() && hasBags(horse)) open(player, horse);
        else return;
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
    }

    static void put(AbstractHorse horse) {
        horse.setData(BAGS, ItemContainerContents.EMPTY);
    }

    /** The bags' nine slots, written back to the horse as they change. */
    static SimpleContainer bags(AbstractHorse horse) {
        SimpleContainer c = new SimpleContainer(9) {
            @Override
            public void setChanged() {
                super.setChanged();
                horse.setData(BAGS, ItemContainerContents.fromItems(getItems()));
            }

            @Override
            public boolean stillValid(net.minecraft.world.entity.player.Player p) {
                return horse.isAlive() && hasBags(horse) && p.distanceToSqr(horse) < 64;
            }
        };
        List<ItemStack> items = net.minecraft.core.NonNullList.withSize(9, ItemStack.EMPTY);
        horse.getData(BAGS).copyInto((net.minecraft.core.NonNullList<ItemStack>) items);
        for (int i = 0; i < 9; i++) c.setItem(i, items.get(i));
        return c;
    }

    static void open(ServerPlayer player, AbstractHorse horse) {
        SimpleContainer c = bags(horse);
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new ChestMenu(MenuType.GENERIC_9x1, id, inv, c, 1),
                Component.translatable("container.mechanical.saddlebags", horse.getDisplayName())));
    }

    /** A horse that dies drops its bags and what was in them. */
    @SubscribeEvent
    static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof AbstractHorse horse) || !hasBags(horse)) return;
        List<ItemStack> out = new ArrayList<>(List.of(new ItemStack(SADDLEBAGS.get())));
        horse.getData(BAGS).nonEmptyItemCopyStream().forEach(out::add);
        for (ItemStack s : out) event.getDrops().add(new ItemEntity(horse.level(), horse.getX(), horse.getY() + 0.5, horse.getZ(), s));
        horse.removeData(BAGS);
    }

    // ---- the hired horse ----

    /** A hire: who, the horse, the town it came from, when it ends (overworld clock), the deposit. */
    record Hire(long id, UUID player, UUID horse, long town, long until, int deposit) {
        static final Codec<Hire> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("id").forGetter(Hire::id),
                UUIDUtil.CODEC.fieldOf("player").forGetter(Hire::player), UUIDUtil.CODEC.fieldOf("horse").forGetter(Hire::horse),
                Codec.LONG.fieldOf("town").forGetter(Hire::town), Codec.LONG.fieldOf("until").forGetter(Hire::until),
                Codec.INT.fieldOf("deposit").forGetter(Hire::deposit)).apply(i, Hire::new));
    }

    static final class Book extends SavedData {
        static final Codec<Book> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("next").forGetter(b -> b.next),
                Hire.CODEC.listOf().fieldOf("hires").forGetter(b -> new ArrayList<>(b.hires.values()))).apply(i, Book::new));
        static final SavedDataType<Book> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(MODID, "town_horse_hires"), Book::new, CODEC);
        long next = 1;
        final Map<Long, Hire> hires = new HashMap<>();

        Book() {}

        Book(long next, List<Hire> list) {
            this.next = next;
            for (Hire h : list) hires.put(h.id(), h);
        }

        static Book get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }
    }

    /** Hires a saddled horse to the player beside the stablemaster: the fee and the deposit paid, at most one hire at a time. */
    static Component hire(ServerPlayer player, TownResident master) {
        if (!(player.level() instanceof ServerLevel level) || master.town == null) return Component.empty();
        Book book = Book.get(level);
        if (book.hires.values().stream().anyMatch(h -> h.player().equals(player.getUUID()))) return Component.translatable("talk.mechanical.town.stable.one");
        if (!Coins.pay(player, HIRE_FEE + HIRE_DEPOSIT)) return Component.translatable("talk.mechanical.town.short", coins(HIRE_FEE + HIRE_DEPOSIT));
        Horse horse = net.minecraft.world.entity.EntityTypes.HORSE.create(level, EntitySpawnReason.EVENT);
        if (horse == null) return Component.empty();
        horse.snapTo(master.getX() + 1.5, master.getY(), master.getZ() + 1.5, master.getYRot(), 0);
        horse.finalizeSpawn(level, level.getCurrentDifficultyAt(horse.blockPosition()), EntitySpawnReason.EVENT, null);
        horse.setAge(0);
        horse.tameWithName(player);
        horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
        horse.setCustomName(Component.translatable("entity.mechanical.hired_horse", master.town.name()));
        Hire h = new Hire(book.next++, player.getUUID(), horse.getUUID(), master.town.key(), level.getOverworldClockTime() + HIRE_DAYS * Calendar.CLOCK_DAY, HIRE_DEPOSIT);
        horse.setData(HIRED, h.id());
        book.hires.put(h.id(), h);
        book.setDirty();
        level.addFreshEntity(horse);
        Towns.award(player, "town_hired_horse");
        return Component.translatable("talk.mechanical.town.stable.hired", coins(HIRE_FEE), coins(HIRE_DEPOSIT), HIRE_DAYS);
    }

    /** Once a second: a hire run out goes home (its horse, where loaded, leaves); one left at a stablemaster ends with the deposit back. */
    @SubscribeEvent
    static void onTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD && level.getGameTime() % 20 == 7)
            step(level, id -> level.getServer().getPlayerList().getPlayer(id));
    }

    /** The hires' second: {@code players} finds a hirer by id (online, or null). */
    static void step(ServerLevel level, java.util.function.Function<UUID, @Nullable ServerPlayer> players) {
        Book book = Book.get(level);
        if (book.hires.isEmpty()) return;
        long now = level.getOverworldClockTime();
        for (Hire h : new ArrayList<>(book.hires.values())) {
            AbstractHorse horse = level.getEntity(h.horse()) instanceof AbstractHorse a ? a : null;
            ServerPlayer hirer = players.apply(h.player());
            if (now >= h.until()) {
                end(level, book, h, horse, hirer, false);
                continue;
            }
            if (horse == null || horse.isVehicle()) continue;
            if (hirer == null || hirer.distanceToSqr(horse) > 16 * 16) continue;
            boolean stabled = !level.getEntitiesOfClass(TownResident.class, horse.getBoundingBox().inflate(STABLE_REACH),
                    r -> r.person != null && r.person.job().equals("stablemaster")).isEmpty();
            if (stabled) end(level, book, h, horse, hirer, true);
        }
    }

    /** Ends a hire: the horse taken in (its bags, if any, left on the ground), the deposit back if it was brought to a stable. */
    static void end(ServerLevel level, Book book, Hire h, @Nullable AbstractHorse horse, @Nullable ServerPlayer p, boolean returned) {
        book.hires.remove(h.id());
        book.setDirty();
        if (horse != null) {
            if (hasBags(horse)) {
                horse.spawnAtLocation(level, new ItemStack(SADDLEBAGS.get()));
                horse.getData(BAGS).nonEmptyItemCopyStream().forEach(s -> horse.spawnAtLocation(level, s));
            }
            horse.discard();
        }
        if (returned) {
            if (p != null) {
                Coins.give(p, h.deposit());
                p.sendSystemMessage(Component.translatable("message.mechanical.town.horse_returned", coins(h.deposit())));
            }
        } else if (p != null) p.sendSystemMessage(Component.translatable("message.mechanical.town.horse_home"));
    }

    static void init() {}

    private TownServices() {}
}
