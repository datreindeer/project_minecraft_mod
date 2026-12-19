package com.mechanical.village;

import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mechanical.BloodMoon;
import com.mechanical.Calendar;
import com.mechanical.Coins;
import com.mechanical.equipment.Accessory;
import com.mechanical.people.Tribe;
import com.mechanical.worldgen.region.TownSites;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The town's defence (docs/town-life-plan.md 3c, phase 11). Under a Blood Moon or while a town land's alarm sounds (TownAlarm),
 * every foe a player kills on its land is counted. From the next dawn (the clock's day after the kills') any man of the town's
 * watch pays it out when spoken to: {@link #PER_KILL} copper a head, {@link #BLOOD_MOON} more for a Blood Moon night, standing
 * with the town. A night of {@link #NIGHT_KILLS} or more is a night defended; after {@link #BADGE_NIGHTS} of them in a town its
 * watch gives the <b>Watch Badge</b> (Neck slot): the guards then set on what its wearer fights, as for the Town Tabard
 * (TownFolk), and the bell of any town within {@link #HEARS} is heard by its wearer. SavedData {@code town_defence}.
 */
@EventBusSubscriber(modid = MODID)
public final class TownDefence {
    public static final DeferredItem<Item> WATCH_BADGE = ITEMS.registerSimpleItem("watch_badge", p -> p.stacksTo(1).rarity(Rarity.UNCOMMON));
    static final int PER_KILL = 4, BLOOD_MOON = 30, NIGHT_KILLS = 3, BADGE_NIGHTS = 3, HEARS = 400;

    /** A player's watch with a town: the day of the kills not yet paid, their count, whether under a Blood Moon; nights defended, Blood Moons among them. */
    static final class Record {
        static final Codec<Record> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("day").forGetter(r -> r.day),
                Codec.INT.fieldOf("kills").forGetter(r -> r.kills), Codec.BOOL.fieldOf("blood").forGetter(r -> r.blood),
                Codec.INT.fieldOf("nights").forGetter(r -> r.nights), Codec.INT.fieldOf("bloodNights").forGetter(r -> r.bloodNights)).apply(i, Record::new));
        long day;
        int kills, nights, bloodNights;
        boolean blood;

        Record(long day, int kills, boolean blood, int nights, int bloodNights) {
            this.day = day;
            this.kills = kills;
            this.blood = blood;
            this.nights = nights;
            this.bloodNights = bloodNights;
        }
    }

    static final class Data extends SavedData {
        static final Codec<Data> CODEC = Codec.unboundedMap(Codec.STRING, Record.CODEC).xmap(m -> {
            Data d = new Data();
            d.records.putAll(m);
            return d;
        }, d -> d.records);
        static final SavedDataType<Data> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(MODID, "town_defence"), Data::new, CODEC);
        /** "player/town" -> record. */
        final Map<String, Record> records = new HashMap<>();

        static Data get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        Record of(Player p, long town) {
            return records.computeIfAbsent(p.getUUID() + "/" + town, k -> new Record(Long.MIN_VALUE, 0, false, 0, 0));
        }
    }

    private TownDefence() {}

    /** A foe killed for the town at clock time {@code clock}; {@code blood}: under a Blood Moon. Kills of a day before go unpaid if never collected. */
    static void kill(ServerLevel level, Player p, long town, long clock, boolean blood) {
        Data data = Data.get(level);
        Record r = data.of(p, town);
        long day = Calendar.day(clock);
        if (r.day != day) {
            settle(r);
            r.day = day;
            r.kills = 0;
            r.blood = false;
        }
        r.kills++;
        r.blood |= blood;
        data.setDirty();
    }

    /** The night of the kills ends unpaid: it still counts as defended. */
    private static void settle(Record r) {
        if (r.kills >= NIGHT_KILLS) {
            r.nights++;
            if (r.blood) r.bloodNights++;
        }
        r.kills = 0;
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level) || !(event.getSource().getEntity() instanceof ServerPlayer p) || !(dead instanceof Enemy || TownAlarm.isFoe(dead))) return;
        TownSites.Site site = TownLands.at(level, dead.blockPosition());
        if (site == null) return;
        boolean blood = BloodMoon.isActive(level);
        if (blood || TownAlarm.alarmed(level, site.seed())) kill(level, p, site.seed(), level.getOverworldClockTime(), blood);
    }

    /** The watch's pay, from the dawn after the kills; returns what is said. A third night defended brings the badge. */
    static Component pay(ServerPlayer p, long town, long clock, Tribe tribe) {
        Data data = Data.get(p.level());
        Record r = data.of(p, town);
        if (r.kills == 0) return Component.translatable("talk.mechanical.watch.nothing");
        if (Calendar.day(clock) <= r.day) return Component.translatable("talk.mechanical.watch.dawn", r.kills);
        int kills = r.kills, copper = kills * PER_KILL + (r.blood ? BLOOD_MOON : 0);
        int before = r.nights;
        settle(r);
        data.setDirty();
        Coins.give(p, copper);
        if (tribe != null) tribe.addReputation(p, Math.min(5, 1 + kills / 3));
        p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.0F, 1.0F);
        Towns.award(p, "town_defender");
        if (r.blood && tribe != null) MayorQuests.defended(p, tribe);
        if (before < BADGE_NIGHTS && r.nights >= BADGE_NIGHTS) {
            Coins.hand(p, new ItemStack(WATCH_BADGE.get()));
            Towns.award(p, "town_watch_badge");
            return Component.translatable("talk.mechanical.watch.badge", kills, TownNotices.coins(copper));
        }
        return Component.translatable("talk.mechanical.watch.paid", kills, TownNotices.coins(copper));
    }

    /** Kills not yet paid. */
    static int owed(ServerLevel level, Player p, long town) {
        Record r = Data.get(level).records.get(p.getUUID() + "/" + town);
        return r == null ? 0 : r.kills;
    }

    /** Blood Moon nights a player has defended this town through (the lord's chain asks one). */
    static int bloodNights(ServerLevel level, Player p, long town) {
        Record r = Data.get(level).records.get(p.getUUID() + "/" + town);
        return r == null ? 0 : r.bloodNights;
    }

    /** A watchman of a town land, right-clicked: what is owed is paid. */
    @SubscribeEvent
    static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof TownWatch w) || w.home == null || !(event.getEntity() instanceof ServerPlayer p) || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        Tribe tribe = Towns.tribeAt(p.level(), w.blockPosition());
        if (tribe != null && tribe.reputation(p) < 0 || owed(p.level(), p, w.home.key()) == 0) return; // nothing owed: the guard as ever
        com.mechanical.people.TribeDialog.open(p, w, pay(p, w.home.key(), w.home.clock().applyAsLong(p.level()), tribe), 0);
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
    }

    // ---- the Watch Badge ----

    /** Wears the Watch Badge: one of the watch. */
    public static boolean ofTheWatch(Player p) {
        return com.mechanical.equipment.Equipment.get(p, Accessory.NECK).is(WATCH_BADGE.get());
    }

    /** The towns whose alarm each badge wearer was last told of, until when. */
    private static final Map<UUID, Long> TOLD = new HashMap<>();

    /** Every few seconds: a badge wearer hears the bell of a town near by when its alarm goes up. */
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 60 != 0 || !ofTheWatch(p) || p.level().dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        TownSites.Site s = TownLands.site(p.level(), p.getBlockX(), p.getBlockZ(), HEARS);
        if (s == null || !TownAlarm.alarmed(p.level(), s.seed())) return;
        long now = p.level().getGameTime();
        Long until = TOLD.get(p.getUUID());
        if (until != null && now < until) return;
        TOLD.put(p.getUUID(), now + TownAlarm.LASTS);
        p.sendSystemMessage(Component.translatable("message.mechanical.watch.alarm", TownLands.name(p.level().getSeed(), s)).withStyle(ChatFormatting.RED));
        double dx = s.x() - p.getX(), dz = s.z() - p.getZ(), far = Math.max(1, Math.sqrt(dx * dx + dz * dz)) / 12; // the far bell, heard from the town's side
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(net.minecraft.core.Holder.direct(SoundEvents.BELL_BLOCK), SoundSource.BLOCKS, p.getX() + dx / far, p.getY() + 4, p.getZ() + dz / far, 0.7F, 1.0F, p.getRandom().nextLong()));
    }
}
