package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import com.mechanical.capital.CapitalArcher;
import com.mechanical.capital.CapitalFighter;
import com.mechanical.capital.CapitalMage;
import com.mechanical.people.Tribe;
import com.mechanical.people.Wizard;
import com.mechanical.people.Wizards;
import com.mechanical.worldgen.region.TownSites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Phase 9 of the town lands, the lord and the guild. town_lord_plan: every town (both sizes, each guild) has exactly one ruler, lord or
 * lady, on the hall's seat and the consort up in the chamber, the children in the castle, a guild master and eight members, and one mage.
 * town_lord_court: the ruler gives the town's quests (bread handed in moves the line on), the consort does not. town_guild_yard: by day
 * the guild's figures (of the town's guild) stand at their posts, never two for one post; at night they go in; the mage at its tower
 * is the town's Wizard, kept and not doubled.
 */
@EventBusSubscriber(modid = MODID)
public final class TownLordTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] NAMES = {"town_lord_plan", "town_lord_court", "town_guild_yard"};

    static {
        TEST_FUNCTIONS.register(NAMES[0], () -> TownLordTest::plan);
        TEST_FUNCTIONS.register(NAMES[1], () -> TownLordTest::court);
        TEST_FUNCTIONS.register(NAMES[2], () -> TownLordTest::yard);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "town_lord"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String n : NAMES)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, n), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION,
                    Identifier.fromNamespaceAndPath(MODID, n)), com.mechanical.TestArea.of(env, 3000, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    private static void plan(GameTestHelper h) {
        boolean[] rulers = new boolean[2];
        for (int kind = 0; kind < 3; kind++)
            for (int size : new int[] {TownSites.LARGE, TownSites.SMALL})
                for (long low : new long[] {4242, 977}) {
                    long seed = (long) kind << 20 | low;
                    check(h, TownResidents.guildKind(seed) == kind, "seed " + seed + " should have guild " + kind);
                    TownLand t = new TownLand(new TownSites.Site(3000, -500, seed, (int) (low % 8), size), Heraldry.DEFAULT, (x, z) -> 80);
                    List<TownResidents.Person> people = TownResidents.people(t);
                    Map<String, Integer> jobs = new TreeMap<>();
                    for (TownResidents.Person p : people) jobs.merge(p.job(), 1, Integer::sum);
                    String ruler = TownResidents.ruler(seed), consort = ruler.equals("lord") ? "lady" : "lord", what = "seed " + seed + " size " + size + ": " + jobs;
                    rulers[ruler.equals("lord") ? 0 : 1] = true;
                    check(h, jobs.getOrDefault(ruler, 0) == 1 && jobs.getOrDefault(consort, 0) == 1, "one " + ruler + " who rules and one " + consort + ", " + what);
                    TownResidents.Person r = people.stream().filter(p -> p.job().equals(ruler)).findFirst().orElseThrow(),
                            c = people.stream().filter(p -> p.job().equals(consort)).findFirst().orElseThrow();
                    check(h, r.post().getY() < c.post().getY(), "the " + ruler + " should hold court in the hall, below the consort's chamber, " + what);
                    check(h, jobs.getOrDefault("child", 0) == 2, "two children in the castle, " + what);
                    check(h, jobs.getOrDefault("guild_master", 0) == 1 && jobs.getOrDefault("guild_member", 0) + jobs.getOrDefault("guild_train", 0) == 8,
                            "a guild master and eight members, " + what);
                    check(h, jobs.getOrDefault("town_mage", 0) == 1, "one town mage, " + what);
                    TownLand.Building tower = t.buildings.stream().filter(b -> b.name.equals("mage_tower")).findFirst().orElseThrow();
                    TownResidents.Person mage = people.stream().filter(p -> p.job().equals("town_mage")).findFirst().orElseThrow();
                    check(h, t.drawn(tower).plan().posts.stream().anyMatch(p -> p.job().equals("town_mage") && p.at().equals(mage.post())), "the mage works in its tower, " + what);
                }
        check(h, rulers[0] && rulers[1], "some towns should have a lord and some a lady");
        h.succeed();
    }

    /** A floor and a town of two: the ruler on its seat and the consort beside. */
    private static TownResidents.Town castle(GameTestHelper h, String ruler) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 12; x++)
            for (int z = 0; z <= 12; z++) {
                level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 1; y <= 3; y++) level.setBlock(h.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState(), 3);
            }
        long key = 0;
        while (!TownResidents.ruler(key).equals(ruler)) key++;
        List<TownResidents.Person> people = new ArrayList<>();
        for (String job : new String[] {"lord", "lady"}) {
            BlockPos at = h.absolutePos(new BlockPos(job.equals("lord") ? 4 : 8, 1, 6));
            people.add(new TownResidents.Person(people.size(), job, TownResidents.LOOKS.get(job), at, null, null, at, Direction.EAST, null, null, false));
        }
        return new TownResidents.Town(key, "test", people, (a, b) -> List.of(), l -> 2500L);
    }

    private static void court(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TownResidents.Town town = castle(h, "lady");
        TownResidents.tick(level, town, true);
        h.runAfterDelay(5, () -> {
            List<TownResident> all = level.getEntitiesOfClass(TownResident.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(16), TownResident::isAlive);
            check(h, all.size() == 2, "the lord and the lady should be at court, " + all.size() + " found");
            TownResident lady = all.stream().filter(r -> r.person.job().equals("lady")).findFirst().orElseThrow(),
                    lord = all.stream().filter(r -> r.person.job().equals("lord")).findFirst().orElseThrow();
            check(h, lady.rules() && !lord.rules(), "in this town the lady rules, not the lord");
            Player p = h.makeMockPlayer(GameType.SURVIVAL);
            Tribe tribe = Tribe.of(java.util.UUID.randomUUID());
            while (tribe.reputation(p) < 0) tribe = Tribe.of(java.util.UUID.randomUUID()); // a town that does not dislike strangers by temperament
            lady.ruled = lord.ruled = tribe;
            check(h, lady.ruled() == tribe && lord.ruled() == tribe && lady.who().equals("lord"), "the ruler answers for the town");
            p.getInventory().add(new ItemStack(Items.BREAD, 64));
            int taken = MayorQuests.handIn(p, lady.ruled());
            check(h, taken == 64 && MayorQuests.of(p, tribe).stage() == 1, "the town's first task, bread, done for its ruler: took " + taken + ", stage "
                    + MayorQuests.of(p, tribe) + ", standing " + tribe.reputation(p));
            h.succeed();
        });
    }

    private static void yard(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 20; x++)
            for (int z = 0; z <= 20; z++) {
                level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 1; y <= 3; y++) level.setBlock(h.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState(), 3);
            }
        long[] clock = {2500};
        BlockPos tower = h.absolutePos(new BlockPos(16, 1, 16));
        List<TownResidents.Person> people = new ArrayList<>();
        String[] jobs = {"guild_master", "guild_member", "guild_train", "guild_train", "town_mage"};
        for (int i = 0; i < jobs.length; i++) {
            BlockPos at = i == 4 ? tower : h.absolutePos(new BlockPos(2 + 3 * i, 1, 4));
            people.add(new TownResidents.Person(i, jobs[i], TownResidents.LOOKS.get(jobs[i]), at, null, null, at, Direction.SOUTH, null, null, false));
        }
        long key = System.nanoTime();
        while (TownResidents.guildKind(key) != 2) key += 1L << 20; // a melee town: its sparring pair and straw men
        TownResidents.Town town = new TownResidents.Town(key, "test", people, (a, b) -> List.of(), l -> clock[0]);
        int kind = TownResidents.guildKind(town.key());
        Wizard mage = Wizards.WIZARD.get().create(level, EntitySpawnReason.EVENT);
        mage.snapTo(Vec3.atBottomCenterOf(tower));
        mage.settle(tower);
        level.addFreshEntity(mage);
        AABB round = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32);
        h.startSequence()
                .thenExecute(() -> check(h, TownResidents.tick(level, town, true) == 4, "four of the guild set down by day (the mage is there already)"))
                .thenExecuteAfter(5, () -> {
                    List<Entity> guild = level.getEntities((Entity) null, round, e -> e.entityTags().contains(TownGuild.TAG) && e.isAlive());
                    Class<?> type = kind == 0 ? CapitalMage.class : kind == 1 ? CapitalArcher.class : CapitalFighter.class;
                    check(h, guild.size() == 4 && guild.stream().allMatch(type::isInstance), "four of the town's guild (kind " + kind + ") at their posts: " + guild);
                    check(h, TownResidents.tick(level, town, true) == 0, "nobody set down twice");
                    check(h, level.getEntitiesOfClass(Wizard.class, round, Wizard::isTownWizard).size() == 1, "one mage, the one at its tower");
                    clock[0] = 18000; // 00:00
                    TownResidents.tick(level, town, true);
                })
                .thenExecuteAfter(5, () -> {
                    check(h, level.getEntities((Entity) null, round, e -> e.entityTags().contains(TownGuild.TAG) && e.isAlive()).isEmpty(), "at night the guild has gone in");
                    check(h, mage.isAlive(), "the mage stays");
                    h.succeed();
                });
    }

    private TownLordTest() {}
}
