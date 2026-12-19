package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.capital.ArcherKind;
import com.mechanical.capital.CapitalArcher;
import com.mechanical.capital.CapitalFighter;
import com.mechanical.capital.CapitalFurniture;
import com.mechanical.capital.CapitalMage;
import com.mechanical.capital.MageKind;
import com.mechanical.capital.MeleeKind;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.Equipment;
import com.mechanical.magic.SpellBolt;
import com.mechanical.people.TribeDialog;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The town guilds' membership (docs/town-life-plan.md, phase 5). town_guild_trial_melee: the bout ends when the partner is down to half
 * (Apprentice) or the player is (nothing), and nobody stays sparring. town_guild_trial_archery: ten arrows at a target's middle pass, only
 * with the trial's level. town_guild_trial_magic: six spells at the arcane target pass. town_guild_rank: a rank counts with the master of
 * another town's guild of that kind, not with another kind's; Journeyman brings the Badge, Master the Cloak (+2 to the skill when worn).
 * Phase 6: town_guild_training (an hour paid gives XP a hit, only in its own skill and yard), town_guild_training_cap (nothing past the
 * day's XP or level 30), town_guild_goods (only members, only up to their rank and age, a tenth off with the Badge).
 * Phase 7: town_guild_quest_hunt (only kills of the hunted kind count, and pay when handed in), town_guild_quest_contest (handing in
 * starts the contest in the yard, winning it finishes the task), town_guild_quest_rank (each rank's three tasks give the next rank).
 */
@EventBusSubscriber(modid = MODID)
public final class TownGuildTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] NAMES = {"town_guild_trial_melee", "town_guild_trial_archery", "town_guild_trial_magic", "town_guild_rank",
            "town_guild_training", "town_guild_training_cap", "town_guild_goods",
            "town_guild_quest_hunt", "town_guild_quest_contest", "town_guild_quest_rank"};

    static {
        TEST_FUNCTIONS.register(NAMES[0], () -> TownGuildTest::melee);
        TEST_FUNCTIONS.register(NAMES[1], () -> TownGuildTest::archery);
        TEST_FUNCTIONS.register(NAMES[2], () -> TownGuildTest::magic);
        TEST_FUNCTIONS.register(NAMES[3], () -> TownGuildTest::rank);
        TEST_FUNCTIONS.register(NAMES[4], () -> TownGuildTest::training);
        TEST_FUNCTIONS.register(NAMES[5], () -> TownGuildTest::trainingCap);
        TEST_FUNCTIONS.register(NAMES[6], () -> TownGuildTest::goods);
        TEST_FUNCTIONS.register(NAMES[7], () -> TownGuildTest::questHunt);
        TEST_FUNCTIONS.register(NAMES[8], () -> TownGuildTest::questContest);
        TEST_FUNCTIONS.register(NAMES[9], () -> TownGuildTest::questRank);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "town_guild"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String n : NAMES)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, n), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION,
                    Identifier.fromNamespaceAndPath(MODID, n)), com.mechanical.TestArea.of(env, 1200, true)));
    }

    static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    /** A stone floor, clear air over it. */
    static void floor(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) {
                level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 1; y <= 4; y++) level.setBlock(h.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState(), 3);
            }
    }

    static ServerPlayer player(GameTestHelper h, String name, Vec3 at) {
        ServerPlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        p.snapTo(at.x, at.y, at.z, 0, 0);
        return p;
    }

    static <T extends Entity> T guild(T e) {
        e.addTag(TownGuild.TAG);
        return e;
    }

    /** A master of the {@code kind} guild at x, z on the floor. */
    static Entity master(GameTestHelper h, int kind, int x, int z) {
        List<BlockPos> at = List.of(h.absolutePos(new BlockPos(x, 1, z)));
        List<Integer> yaw = List.of(0);
        return guild(switch (kind) {
            case 0 -> CapitalMage.spawn(h.getLevel(), MageKind.ENCHANTER, false, 0, at, yaw);
            case 1 -> CapitalArcher.spawn(h.getLevel(), ArcherKind.GUILDMASTER, false, 0, at, yaw);
            default -> CapitalFighter.spawn(h.getLevel(), MeleeKind.GUILDMASTER, false, 0, MeleeKind.Act.OWN, at, yaw, true);
        });
    }

    static void skilled(ServerPlayer p, int kind, int level) {
        Skills.addXp(p, GuildRanks.SKILLS[kind], Skills.xpForLevel(level) - Skills.xp(p, GuildRanks.SKILLS[kind]));
    }

    private static void melee(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        Entity master = master(h, 2, 2, 2);
        CapitalFighter yard = guild(CapitalFighter.spawn(level, MeleeKind.RECRUIT, false, 1, MeleeKind.Act.DUMMY, List.of(h.absolutePos(new BlockPos(8, 1, 8))), List.of(0), true));
        ServerPlayer win = player(h, "guild-melee-a", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 1, 6)))),
                lose = player(h, "guild-melee-b", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(6, 1, 8))));
        TownGuild.answer(win, master, TribeDialog.CHOOSE_TRIAL);
        check(h, GuildYard.running(win) == null, "under level " + GuildRanks.TRIAL_LEVEL + " the master gives no trial");
        skilled(win, 2, GuildRanks.TRIAL_LEVEL);
        skilled(lose, 2, GuildRanks.TRIAL_LEVEL);
        TownGuild.answer(win, master, TribeDialog.CHOOSE_TRIAL);
        check(h, GuildYard.running(win) != null && yard.sparring == win, "the trial: a bout with one of the yard, not the master");
        check(h, yard.hurtServer(level, level.damageSources().playerAttack(win), 55) && yard.getHealth() <= 50, "the one sparring may strike the partner");
        h.runAfterDelay(3, () -> {
            check(h, GuildYard.running(win) == null && GuildRanks.rank(win, 2) == GuildRanks.APPRENTICE, "the partner down to half: taken on as Apprentice");
            check(h, yard.sparring == null && yard.getHealth() == yard.getMaxHealth(), "the bout over, the partner whole again");
            check(h, !yard.hurtServer(level, level.damageSources().playerAttack(win), 5), "out of a bout the guild takes no harm");
            TownGuild.answer(lose, master, TribeDialog.CHOOSE_TRIAL);
            check(h, yard.sparring == lose, "a second bout with the same partner");
            lose.setHealth(lose.getMaxHealth() / 2 - 1);
            h.runAfterDelay(3, () -> {
                check(h, GuildYard.running(lose) == null && GuildRanks.rank(lose, 2) == GuildRanks.NONE && lose.isAlive(),
                        "down to half: the trial is lost, nobody dies, no rank");
                check(h, yard.sparring == null, "and the partner goes back to the straw man");
                h.succeed();
            });
        });
    }

    /** A target two blocks high at x, z, facing north. */
    static void target(GameTestHelper h, String name, int x, int z, int parts) {
        for (int y = 0; y < parts; y++)
            h.getLevel().setBlock(h.absolutePos(new BlockPos(x, 1 + y, z)), CapitalFurniture.of(name, Direction.NORTH, y), 3);
    }

    private static void archery(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        target(h, "archery_target", 8, 14, 2);
        Entity master = master(h, 1, 2, 2);
        ServerPlayer p = player(h, "guild-archer", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 1, 4))));
        skilled(p, 1, GuildRanks.TRIAL_LEVEL);
        check(h, (TownGuild.talk(p, master) & TribeDialog.TRIAL) != 0, "at the trial's level the master offers it");
        TownGuild.answer(p, master, TribeDialog.CHOOSE_TRIAL);
        check(h, GuildYard.running(p) != null, "the trial at the butts begins");
        Vec3 aim = Vec3.atLowerCornerOf(h.absolutePos(new BlockPos(8, 2, 14))).add(0.5, 0, 0.15);
        for (int i = 0; i < GuildYard.ARROWS; i++) {
            int n = i;
            h.runAfterDelay(1 + 4 * n, () -> {
                Arrow a = new Arrow(level, p, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
                Vec3 d = aim.subtract(a.position());
                a.shoot(d.x, d.y, d.z, 3.0F, 0.0F);
                level.addFreshEntity(a);
            });
        }
        h.runAfterDelay(4 * GuildYard.ARROWS + 80, () -> {
            check(h, GuildYard.running(p) == null, "ten arrows loosed and landed: the trial is judged");
            check(h, GuildRanks.rank(p, 1) == GuildRanks.APPRENTICE, "ten arrows in the middle: taken on as Apprentice");
            h.succeed();
        });
    }

    private static void magic(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        target(h, "arcane_target", 8, 14, 2);
        Entity master = master(h, 0, 2, 2);
        ServerPlayer p = player(h, "guild-mage", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 1, 6))));
        skilled(p, 0, GuildRanks.TRIAL_LEVEL);
        TownGuild.answer(p, master, TribeDialog.CHOOSE_TRIAL);
        check(h, GuildYard.running(p) != null, "the trial in the yard begins");
        Vec3 aim = Vec3.atCenterOf(h.absolutePos(new BlockPos(8, 2, 14)));
        int need = GuildYard.need(0, 0);
        for (int i = 0; i < need; i++)
            h.runAfterDelay(1 + 6 * i, () -> {
                Vec3 from = p.getEyePosition();
                SpellBolt.shoot("ice_shard", p, from, aim.subtract(from), 1.0F);
            });
        h.runAfterDelay(6 * need + 40, () -> {
            check(h, GuildRanks.rank(p, 0) == GuildRanks.APPRENTICE, need + " spells at the target: taken on as Apprentice");
            h.succeed();
        });
    }

    private static void rank(GameTestHelper h) {
        floor(h);
        Entity here = master(h, 1, 2, 2), there = master(h, 1, 14, 14), mages = master(h, 0, 2, 14);
        ServerPlayer p = player(h, "guild-rank", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 1, 8))));
        skilled(p, 0, GuildRanks.TRIAL_LEVEL);
        skilled(p, 1, GuildRanks.TRIAL_LEVEL);
        check(h, GuildRanks.promote(p, 1, GuildRanks.JOURNEYMAN) && !GuildRanks.promote(p, 1, GuildRanks.APPRENTICE), "a rank is only ever raised");
        check(h, p.getInventory().countItem(GuildRanks.BADGES.get(1).get()) == 1, "Journeyman brings the guild's Badge");
        check(h, (TownGuild.talk(p, here) & TribeDialog.TRIAL) == 0 && (TownGuild.talk(p, there) & TribeDialog.TRIAL) == 0
                && GuildRanks.rank(p, 1) == GuildRanks.JOURNEYMAN, "the rank counts with the master of another town's guild of the bow");
        check(h, (TownGuild.talk(p, mages) & TribeDialog.TRIAL) != 0 && GuildRanks.rank(p, 0) == GuildRanks.NONE, "but not with a guild of another kind");
        int before = Skills.effectiveLevel(p, Skill.ARCHERY);
        GuildRanks.promote(p, 1, GuildRanks.MASTER);
        ItemStack cloak = new ItemStack(GuildRanks.CLOAKS.get(1).get());
        check(h, p.getInventory().countItem(cloak.getItem()) == 1, "Master brings the guild's Cloak");
        check(h, Equipment.fits(Accessory.CLOAK, cloak) && Equipment.fits(Accessory.CHARM, new ItemStack(GuildRanks.BADGES.get(1).get())),
                "the Cloak goes in the Cloak slot, the Badge in the Charm slot");
        Equipment.of(p).set(Accessory.CLOAK, cloak);
        check(h, Skills.effectiveLevel(p, Skill.ARCHERY) == before + GuildRanks.CLOAK_LEVELS && Skills.effectiveLevel(p, Skill.MAGIC) == GuildRanks.TRIAL_LEVEL,
                "the worn Cloak adds 2 to its own guild's skill only");
        h.succeed();
    }

    private static void training(GameTestHelper h) {
        floor(h);
        Entity master = master(h, 2, 2, 2);
        ServerPlayer p = player(h, "guild-train", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 1, 8))));
        BlockPos straw = h.absolutePos(new BlockPos(8, 1, 10));
        Skill melee = GuildRanks.SKILLS[2];
        check(h, GuildTraining.hit(p, 2, straw, GuildTraining.BLOW_XP) == 0, "no hour paid for: a blow teaches nothing");
        TownGuild.answer(p, master, TribeDialog.CHOOSE_TRAIN);
        check(h, !GuildTraining.training(p, 2, straw), "no coin, no hour");
        com.mechanical.Coins.give(p, 10);
        int xp = Skills.xp(p, melee);
        TownGuild.answer(p, master, TribeDialog.CHOOSE_TRAIN);
        check(h, com.mechanical.Coins.worth(p) == 5 && GuildTraining.training(p, 2, straw), "an hour costs a stranger 5 copper");
        check(h, GuildTraining.hit(p, 2, straw, GuildTraining.BLOW_XP) == GuildTraining.BLOW_XP && Skills.xp(p, melee) == xp + GuildTraining.BLOW_XP,
                "a blow in the hour teaches Melee");
        check(h, GuildTraining.hit(p, 0, straw, GuildTraining.SPELL_XP) == 0, "an hour of the blade teaches no magic");
        check(h, GuildTraining.hit(p, 2, straw.offset((int) GuildYard.REACH + 10, 0, 0), GuildTraining.BLOW_XP) == 0, "only in the master's own yard");
        GuildRanks.promote(p, 2, GuildRanks.ADEPT);
        check(h, GuildTraining.price(p, 2) == 3, "an Adept pays two copper less");
        h.succeed();
    }

    private static void trainingCap(GameTestHelper h) {
        floor(h);
        Entity master = master(h, 0, 2, 2);
        BlockPos target = h.absolutePos(new BlockPos(8, 1, 10));
        Skill magic = GuildRanks.SKILLS[0];
        ServerPlayer high = player(h, "guild-cap-a", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 1, 8)))),
                tired = player(h, "guild-cap-b", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(6, 1, 8))));
        com.mechanical.Coins.give(high, 10);
        skilled(high, 0, GuildTraining.LEVEL_CAP);
        TownGuild.answer(high, master, TribeDialog.CHOOSE_TRAIN);
        check(h, com.mechanical.Coins.worth(high) == 10 && !GuildTraining.training(high, 0, target), "at level 30 the yard takes no coin: nothing left to learn");
        com.mechanical.Coins.give(tired, 10);
        skilled(tired, 0, 20);
        TownGuild.answer(tired, master, TribeDialog.CHOOSE_TRAIN);
        int xp = Skills.xp(tired, magic), given = 0;
        for (int i = 0; i < 100; i++) given += GuildTraining.hit(tired, 0, target, GuildTraining.SPELL_XP);
        check(h, given == GuildTraining.XP_PER_DAY && Skills.xp(tired, magic) == xp + GuildTraining.XP_PER_DAY, "no more than " + GuildTraining.XP_PER_DAY + " XP a day");
        h.succeed();
    }

    private static void goods(GameTestHelper h) {
        floor(h);
        Entity mages = master(h, 0, 2, 2);
        ServerPlayer p = player(h, "guild-goods", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 1, 4))));
        check(h, !GuildGoods.open(p, mages, 0) && GuildGoods.offers(p, 0).isEmpty(), "a stranger is sold nothing");
        GuildRanks.promote(p, 0, GuildRanks.APPRENTICE);
        var offers = GuildGoods.offers(p, 0);
        check(h, offers.size() == 2 && offers.stream().allMatch(o -> o.getResult().is(com.mechanical.people.MagicGoods.RUNE_OF_FLAME.get())
                || o.getResult().is(com.mechanical.people.MagicGoods.RUNE_OF_FROST.get())), "an Apprentice of the circle: the two common runes");
        check(h, offers.get(0).getBaseCostA().is(com.mechanical.Coins.GOLD_COIN.get()) && offers.get(0).getBaseCostA().getCount() == 4, "a rune for 4 Gold");
        GuildRanks.promote(p, 0, GuildRanks.ADEPT);
        long upTo = GuildGoods.GOODS.stream().filter(g -> g.kind() == 0 && g.rank() <= GuildRanks.ADEPT).count();
        offers = GuildGoods.offers(p, 0);
        check(h, offers.size() == upTo && upTo > 2 && offers.stream().anyMatch(o -> o.getResult().getItem() instanceof com.mechanical.magic.Staffs.StaffItem),
                "an Adept: more runes and the novice staves");
        Equipment.of(p).set(Accessory.CHARM, new ItemStack(GuildRanks.BADGES.get(0).get()));
        check(h, GuildGoods.offers(p, 0).get(0).getBaseCostA().is(com.mechanical.Coins.SILVER_COIN.get())
                && GuildGoods.offers(p, 0).get(0).getBaseCostA().getCount() == 36, "the Badge worn: a tenth off (36 Silver)");
        GuildRanks.promote(p, 1, GuildRanks.MASTER);
        check(h, GuildGoods.offers(p, 1).isEmpty(), "the bow's goods wait for their ages (Bronze, Iron): none in the Stone Age");
        check(h, GuildGoods.GOODS.stream().anyMatch(g -> g.kind() == 1 && g.rank() == GuildRanks.ADEPT && g.item().get().is(GuildGoods.GUILD_LONGBOW.get())),
                "the Guild Longbow for an Adept of the bow");
        h.succeed();
    }

    private static void questHunt(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        Entity master = master(h, 1, 2, 2);
        ServerPlayer p = player(h, "guild-hunt", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 1, 8))));
        check(h, GuildQuests.current(p, 1) == null, "no tasks for a stranger");
        GuildRanks.promote(p, 1, GuildRanks.APPRENTICE);
        GuildQuests.set(p, 1, 1, GuildQuests.QUESTS.get(1).get(1).count() - 1);
        check(h, GuildQuests.current(p, 1).task() == com.mechanical.people.OakQuests.Task.HUNT, "the second task of the bow: a hunt");
        var skeleton = net.minecraft.world.entity.EntityTypes.SKELETON.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        skeleton.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(12, 1, 12))));
        level.addFreshEntity(skeleton);
        skeleton.hurtServer(level, level.damageSources().playerAttack(p), 1000);
        int before = GuildQuests.done(p, 1);
        check(h, !skeleton.isAlive() && before == GuildQuests.QUESTS.get(1).get(1).count() - 1, "a skeleton is no Draugr");
        var draugr = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        draugr.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(12, 1, 10))));
        level.addFreshEntity(draugr);
        draugr.hurtServer(level, level.damageSources().playerAttack(p), 1000);
        check(h, GuildQuests.done(p, 1) == before + 1, "a Draugr slain counts");
        int silver = p.getInventory().countItem(com.mechanical.Coins.SILVER_COIN.get());
        check(h, GuildQuests.handIn(p, 1, master) == 1 && GuildQuests.stage(p, 1) == 2 && GuildQuests.done(p, 1) == 0,
                "the hunt handed in: on to the next task");
        check(h, p.getInventory().countItem(com.mechanical.Coins.SILVER_COIN.get()) == silver + 5, "an Apprentice's task pays 5 Silver");
        h.succeed();
    }

    private static void questContest(GameTestHelper h) {
        floor(h);
        target(h, "arcane_target", 8, 14, 2);
        Entity master = master(h, 0, 2, 2);
        ServerPlayer p = player(h, "guild-contest", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 1, 6))));
        GuildRanks.promote(p, 0, GuildRanks.APPRENTICE);
        GuildQuests.set(p, 0, 2, 0);
        check(h, GuildQuests.handIn(p, 0, master) == 0 && GuildYard.running(p) != null && GuildYard.running(p).contest != null,
                "handing in the contest starts it in the yard");
        Vec3 aim = Vec3.atCenterOf(h.absolutePos(new BlockPos(8, 2, 14)));
        int need = GuildYard.need(0, 1);
        for (int i = 0; i < need; i++)
            h.runAfterDelay(1 + 5 * i, () -> {
                Vec3 from = p.getEyePosition();
                SpellBolt.shoot("ice_shard", p, from, aim.subtract(from), 1.0F);
            });
        h.runAfterDelay(5 * need + 40, () -> {
            check(h, GuildYard.running(p) == null && GuildQuests.done(p, 0) == 1, need + " spells on the targets: the contest is won");
            check(h, GuildRanks.rank(p, 0) == GuildRanks.APPRENTICE, "a contest won gives no rank by itself");
            check(h, GuildQuests.handIn(p, 0, master) == 1 && GuildRanks.rank(p, 0) == GuildRanks.JOURNEYMAN,
                    "the third of the Apprentice's tasks handed in: Journeyman");
            h.succeed();
        });
    }

    private static void questRank(GameTestHelper h) {
        floor(h);
        Entity master = master(h, 1, 2, 2);
        ServerPlayer p = player(h, "guild-ranks", Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 1, 8))));
        GuildRanks.promote(p, 1, GuildRanks.APPRENTICE);
        p.getInventory().add(new ItemStack(Items.FEATHER, 20));
        check(h, GuildQuests.handIn(p, 1, master) == 0 && GuildQuests.done(p, 1) == 20 && p.getInventory().countItem(Items.FEATHER) == 0,
                "feathers handed in a few at a time");
        p.getInventory().add(new ItemStack(Items.FEATHER, 20));
        check(h, GuildQuests.handIn(p, 1, master) == 1 && GuildQuests.stage(p, 1) == 1 && p.getInventory().countItem(Items.FEATHER) == 8,
                "only what the task asks is taken");
        int[] ranks = {GuildRanks.JOURNEYMAN, GuildRanks.ADEPT, GuildRanks.MASTER};
        for (int r = 0; r < 3; r++) {
            for (int i = r == 0 ? 1 : 0; i < GuildQuests.PER_RANK; i++) {
                check(h, GuildRanks.rank(p, 1) == ranks[r] - 1, "no rank before the rank's three tasks are done");
                int stage = r * GuildQuests.PER_RANK + i;
                GuildQuests.set(p, 1, stage, GuildQuests.QUESTS.get(1).get(stage).count()); // as if hunted, brought or won
                if (GuildQuests.QUESTS.get(1).get(stage).task() == com.mechanical.people.OakQuests.Task.BRING) {
                    GuildQuests.set(p, 1, stage, 0);
                    p.getInventory().add(new ItemStack(GuildQuests.QUESTS.get(1).get(stage).item().get(), GuildQuests.QUESTS.get(1).get(stage).count()));
                }
                check(h, GuildQuests.handIn(p, 1, master) == 1, "task " + stage + " handed in");
            }
            check(h, GuildRanks.rank(p, 1) == ranks[r], "a rank's three tasks: the next rank");
        }
        check(h, GuildQuests.current(p, 1) == null && p.getInventory().countItem(GuildRanks.CLOAKS.get(1).get()) == 1, "all nine done: Master, and the Cloak");
        h.succeed();
    }

    private TownGuildTest() {}
}
