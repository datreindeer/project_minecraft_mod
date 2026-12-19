package com.mechanical.village;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.capital.ArcherKind;
import com.mechanical.capital.CapitalArcher;
import com.mechanical.capital.CapitalFighter;
import com.mechanical.capital.CapitalMage;
import com.mechanical.capital.MageKind;
import com.mechanical.capital.MeleeKind;
import com.mechanical.people.Tribe;
import com.mechanical.people.Wizard;
import com.mechanical.people.Wizards;
import com.mechanical.village.TownResident.Place;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * A town land's guild and its mage (docs/town-lands-plan.md, phase 9). The guild's people are the Capital guilds' own figures with their
 * own training (sparring, the straw man, the butts, spells at the targets): the master in the hall, members at their benches, the rest in
 * the yard, set down by the roster by day and gone in at night (when no player is near enough to see it). Like the residents they are
 * never saved. The mage is the old town Wizard (trade, quests, the ride home, the Mage Guild, help in a fight, a successor after a death)
 * in a man's looks, kept at the foot of its tower.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class TownGuild {
    public static final String TAG = "mechanical.town_guild";
    public static final String[] KINDS = {"magic", "archery", "melee"};

    // per kind: the members at the hall's posts, then those in the yard, in the order TownWorks sets the posts
    private static final MageKind[][] MAGES = {{MageKind.HEALER, MageKind.APPRENTICE, MageKind.DIVINER, MageKind.ARCHIVIST},
            {MageKind.PYROMANCER, MageKind.CRYOMANCER, MageKind.STORMCALLER, MageKind.SUMMONER}};
    private static final ArcherKind[][] ARCHERS = {{ArcherKind.HUNTER, ArcherKind.INSTRUCTOR, ArcherKind.BOWYER, ArcherKind.FLETCHER},
            {ArcherKind.RECRUIT, ArcherKind.LONGBOW, ArcherKind.LONGBOW, ArcherKind.CROSSBOW}};
    private static final MeleeKind[][] FIGHTERS = {{MeleeKind.INSTRUCTOR, MeleeKind.SURGEON, MeleeKind.QUARTERMASTER, MeleeKind.ARMOURER},
            {MeleeKind.RECRUIT, MeleeKind.DUELIST, MeleeKind.SHIELD_VETERAN, MeleeKind.DUELIST}};
    /** The melee yard: two at the straw man and the pell, a sparring pair in the ring. */
    private static final MeleeKind.Act[] YARD = {MeleeKind.Act.DUMMY, MeleeKind.Act.DUMMY, MeleeKind.Act.SPAR_A, MeleeKind.Act.SPAR_B};

    private TownGuild() {}

    /** Whether the roster leaves this one to the guild: a guild member or the mage. */
    static boolean own(TownResidents.Person p) {
        return p.job().startsWith("guild_") || p.job().equals("town_mage");
    }

    /** One pass for a guild member or the mage; 1 when one was set down. */
    static int tick(ServerLevel level, TownResidents.Town town, TownResidents.Person p, Place due, Map<Integer, UUID> live, boolean anywhere) {
        UUID id = live.get(p.slot());
        Entity e = id == null ? null : level.getEntity(id);
        if (p.job().equals("town_mage")) return mage(level, p, live, e);
        boolean out = due == Place.WORK || due == Place.BREAK;
        if (e != null && e.isAlive()) {
            if (!out && !level.hasNearbyAlivePlayer(e.getX(), e.getY(), e.getZ(), 24)) { // gone in for the night, out of sight
                e.discard();
                live.remove(p.slot());
            }
            return 0;
        }
        BlockPos at = p.post();
        if (!out || !level.isPositionEntityTicking(at) || !anywhere && !level.hasNearbyAlivePlayer(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 2 * TownResident.NEAR))
            return 0;
        Entity f = figure(level, TownResidents.guildKind(town.key()), town.key(), p, index(town, p));
        if (f == null) return 0;
        f.addTag(TAG);
        live.put(p.slot(), f.getUUID());
        return 1;
    }

    /** Which of its job this one is, in the plan's order. */
    private static int index(TownResidents.Town town, TownResidents.Person p) {
        int n = 0;
        for (TownResidents.Person q : town.people()) {
            if (q == p) return n;
            if (q.job().equals(p.job())) n++;
        }
        return n;
    }

    private static @Nullable Entity figure(ServerLevel level, int kind, long key, TownResidents.Person p, int n) {
        boolean master = p.job().equals("guild_master"), yard = p.job().equals("guild_train");
        long h = TownResidents.mix(key ^ p.slot(), 29);
        boolean female = !master && (h & 1) != 0;
        int skin = master ? 0 : (int) Math.floorMod(h >>> 8, 5L), row = yard ? 1 : 0, i = n % 4;
        List<BlockPos> stops = List.of(TownResident.stand(level, p.post()));
        List<Integer> yaws = List.of((int) p.facing().toYRot());
        return switch (kind) {
            case 0 -> CapitalMage.spawn(level, master ? MageKind.ENCHANTER : MAGES[row][i], female, skin, stops, yaws);
            case 1 -> CapitalArcher.spawn(level, master ? ArcherKind.GUILDMASTER : ARCHERS[row][i], female, skin, stops, yaws);
            default -> CapitalFighter.spawn(level, master ? MeleeKind.GUILDMASTER : FIGHTERS[row][i], female, skin, yard ? YARD[i] : MeleeKind.Act.OWN, stops, yaws, true);
        };
    }

    /** The town's mage: the Wizard found at its tower, else a new one (unless the last one died and the seat waits for the next). */
    private static int mage(ServerLevel level, TownResidents.Person p, Map<Integer, UUID> live, @Nullable Entity e) {
        if (e != null && e.isAlive() || !level.isPositionEntityTicking(p.post())) return 0;
        Wizard w = level.getEntitiesOfClass(Wizard.class, new AABB(p.post()).inflate(24), Wizard::isTownWizard).stream().findFirst().orElse(null);
        int made = 0;
        if (w == null) {
            Tribe town = Towns.tribeAt(level, p.post());
            if (town == null || Wizards.Seat.get(level).vacant(town.id)) return 0;
            w = Wizards.Seat.arrive(level, town.id, TownResident.stand(level, p.post()));
            if (w == null) return 0;
            made = 1;
        }
        live.put(p.slot(), w.getUUID());
        return made;
    }

    /** The guild's people are set down afresh by the roster: one saved with its chunk does not come back. */
    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().entityTags().contains(TAG)) event.setCanceled(true);
    }

    /**
     * Talk with the guild's people: the town guild's own lines. The master takes members on (docs/town-life-plan.md, 2a): the trial once the
     * guild's skill is high enough ({@link GuildRanks#TRIAL_LEVEL}), and for members their rank, which counts in every town with this kind of guild.
     */
    @SubscribeEvent
    static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Entity e = event.getTarget();
        if (!(event.getEntity() instanceof ServerPlayer player) || !e.entityTags().contains(TAG)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        int kind = kindOf(e);
        if (master(e)) {
            talk(player, e);
            Towns.award(player, "town_guild");
            return;
        }
        String key = "entity.mechanical.town_guild." + KINDS[kind] + ".member.line." + (player.getRandom().nextBoolean() ? "b" : "a");
        com.mechanical.people.TribeDialog.open(player, e, Component.translatable(key), 0);
    }

    static boolean master(Entity e) {
        return e instanceof CapitalFighter f ? f.kind() == MeleeKind.GUILDMASTER
                : e instanceof CapitalArcher a ? a.kind() == ArcherKind.GUILDMASTER : e instanceof CapitalMage m && m.kind() == MageKind.ENCHANTER;
    }

    /** The master's words to this player and the buttons with them; returns the buttons (tests). */
    static int talk(ServerPlayer player, Entity master) {
        int kind = kindOf(master), rank = GuildRanks.rank(player, kind), buttons = 0;
        String at = "talk.mechanical.town_guild." + KINDS[kind] + ".master.";
        Component words;
        if (GuildYard.running(player) != null) words = Component.translatable(at + "trial");
        else if (rank > GuildRanks.NONE) {
            words = Component.translatable(at + "member", GuildRanks.title(kind, rank));
            buttons |= com.mechanical.people.TribeDialog.SHOP | com.mechanical.people.TribeDialog.QUEST;
        }
        else if (com.mechanical.skills.Skills.level(player, GuildRanks.SKILLS[kind]) < GuildRanks.TRIAL_LEVEL)
            words = Component.translatable(at + "train", GuildRanks.TRIAL_LEVEL);
        else {
            words = Component.translatable(at + "invite", GuildYard.need(kind, 0));
            buttons |= com.mechanical.people.TribeDialog.TRIAL;
        }
        if (GuildYard.running(player) == null) buttons |= com.mechanical.people.TribeDialog.TRAIN; // anyone may pay for an hour in the yard
        com.mechanical.people.TribeDialog.open(player, master, words, buttons);
        return buttons;
    }

    /** A button at the master's talk screen (TribeDialog routes the guild's people here). */
    public static void answer(ServerPlayer player, Entity speaker, int choice) {
        if (!master(speaker)) return;
        int kind = kindOf(speaker);
        if (choice == com.mechanical.people.TribeDialog.CHOOSE_TRIAL && GuildRanks.rank(player, kind) == GuildRanks.NONE
                && com.mechanical.skills.Skills.level(player, GuildRanks.SKILLS[kind]) >= GuildRanks.TRIAL_LEVEL)
            GuildYard.start(player, speaker, kind, null, 0);
        else if (choice == com.mechanical.people.TribeDialog.CHOOSE_TRAIN && GuildYard.running(player) == null) GuildTraining.start(player, speaker, kind);
        else if (choice == com.mechanical.people.TribeDialog.CHOOSE_SHOP) GuildGoods.open(player, speaker, kind);
        else if (choice == com.mechanical.people.TribeDialog.CHOOSE_QUEST) GuildQuests.open(player, speaker, kind);
    }

    static int kindOf(Entity e) {
        return e instanceof CapitalMage ? 0 : e instanceof CapitalArcher ? 1 : 2;
    }
}
