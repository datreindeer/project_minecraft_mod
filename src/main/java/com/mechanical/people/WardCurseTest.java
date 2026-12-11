package com.mechanical.people;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.Equipment;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Ward's Curse (WardCurse) against a wall of the test's own (a straight line through the test area, distances
 * stretched so a few blocks reach the whole dark): without a light the dark grows and takes you home, by depth or by
 * lingering; creative is free. A lit lantern worn or held lets you pass, a snuffed one does not; the Spawn Spirit's
 * lighting turns a snuffed one into a lit one in place. The Warden's Coffer gives each player their own share once, and
 * again after seven days; it cannot be broken. The lantern stays in the Charm slot on death.
 */
@EventBusSubscriber(modid = MODID)
public final class WardCurseTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"ward_curse_return", "ward_curse_lantern", "ward_curse_coffer", "ward_curse_death"};

    static {
        TEST_FUNCTIONS.register("ward_curse_return", () -> WardCurseTest::curseReturn);
        TEST_FUNCTIONS.register("ward_curse_lantern", () -> WardCurseTest::lantern);
        TEST_FUNCTIONS.register("ward_curse_coffer", () -> WardCurseTest::coffer);
        TEST_FUNCTIONS.register("ward_curse_death", () -> WardCurseTest::death);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ward_curse"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 40, true)));
    }

    /**
     * A wall along x = the test's x 8 (inside: smaller x), each block counting {@code stretch} blocks, and a clearing
     * {@link #WIDTH} wide beyond it; it counts its homes, inside and out.
     */
    static final class TestWard implements WardCurse.Ward {
        static final double WIDTH = 96;
        final double wallX, stretch;
        final double[] home;
        int homes, outs;

        TestWard(GameTestHelper h, double stretch) {
            this.wallX = h.absoluteVec(new Vec3(8, 0, 0)).x;
            this.stretch = stretch;
            Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 8.5));
            this.home = new double[] {at.x, at.z, 90};
        }

        @Override
        public double distance(double x, double z) {
            return (x - wallX) * stretch;
        }

        @Override
        public double width(double x, double z) {
            return WIDTH;
        }

        @Override
        public double[] home(double x, double z, boolean outside) {
            if (outside) outs++;
            else homes++;
            return home;
        }
    }

    /** A survival ServerPlayer outside the player list whose packets go nowhere (as DownedTest's). */
    static ServerPlayer player(GameTestHelper h, double x, double z) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "ward-test"), ClientInformation.createDefault());
        p.connection = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ward-test-net")).connection;
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(h.absoluteVec(new Vec3(x, 1, z)));
        return p;
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    /** Ticks the curse n times; true if it took the player home (inside) in that time. */
    private static boolean run(ServerPlayer p, TestWard ward, int n) {
        int before = ward.homes;
        for (int i = 0; i < n; i++) WardCurse.tick(p, ward);
        return ward.homes > before;
    }

    /** Ticks the curse n times; true if it set the player down outside, beyond the clearing, in that time. */
    private static boolean runOut(ServerPlayer p, TestWard ward, int n) {
        int before = ward.outs;
        for (int i = 0; i < n; i++) WardCurse.tick(p, ward);
        return ward.outs > before;
    }

    private static void curseReturn(GameTestHelper h) {
        floor(h);
        double w = TestWard.WIDTH, m = WardCurse.MARGIN, dp = WardCurse.DEPTH;
        h.assertTrue(WardCurse.darkness(0, w) == 0 && WardCurse.darkness(m, w) == 0, "no dark on the wall or within its margin");
        h.assertTrue(Math.abs(WardCurse.darkness(m + dp / 2, w) - 0.5F) < 1e-4, "half dark half way in from the wall");
        h.assertTrue(WardCurse.darkness(m + dp, w) == 1 && WardCurse.darkness(w / 2, w) == 1, "whole dark at depth and mid-band");
        h.assertTrue(Math.abs(WardCurse.darkness(w - m - dp / 2, w) - 0.5F) < 1e-4, "half dark half way in from the outer edge");
        h.assertTrue(WardCurse.darkness(w - m, w) == 0 && WardCurse.darkness(500, w) == 0, "no dark at the outer wall and beyond the clearing");
        TestWard ward = new TestWard(h, 8);
        // inside, and on the wall: nothing ever happens
        ServerPlayer inside = player(h, 4.5, 8.5);
        h.assertFalse(run(inside, ward, WardCurse.LINGER + WardCurse.FADE + 10), "inside the wall: never taken");
        ServerPlayer onWall = player(h, 9.5, 8.5); // 1.5 * 8 = 12 = the margin
        h.assertFalse(run(onWall, ward, WardCurse.LINGER + WardCurse.FADE + 10), "on the wall's margin: never taken");
        // deep in the band from the inside (4.5 * 8 = 36 blocks): taken once the screen has faded, not before
        ServerPlayer out = player(h, 12.5, 8.5);
        h.assertFalse(run(out, ward, WardCurse.FADE - 2), "not before the fade is done");
        h.assertTrue(WardCurse.taking(out), "the dark is taking him");
        int ticks = 0;
        while (!run(out, ward, 1) && ticks < 10) ticks++;
        h.assertTrue(ticks < 10, "deep beyond the wall: taken home");
        h.assertFalse(WardCurse.taking(out), "and awake again"); // (the test's player is not really moved: its connection drops teleports)
        h.assertTrue(out.getHealth() == out.getMaxHealth(), "no harm done");
        // a little way into the dark (14 blocks past the wall, under the depth): taken only after lingering
        ServerPlayer lingers = player(h, 9.75, 8.5);
        double d = ward.distance(lingers.getX(), lingers.getZ());
        h.assertTrue(WardCurse.darkness(d, w) > 0 && WardCurse.darkness(d, w) < 1, "in the dark but not at its end: " + d);
        h.assertFalse(run(lingers, ward, WardCurse.LINGER - 5), "not taken while it lingers a while");
        h.assertTrue(run(lingers, ward, WardCurse.FADE + 10), "taken after lingering too long");
        // beyond the clearing (100 blocks): free, never taken
        ServerPlayer beyond = player(h, 20.5, 8.5);
        h.assertFalse(run(beyond, ward, WardCurse.LINGER + WardCurse.FADE + 10) || ward.outs > 0, "beyond the clearing: never taken");
        // into the band from the outside (60 blocks): driven back out, never in
        ServerPlayer comer = player(h, 15.5, 8.5);
        int homes = ward.homes;
        h.assertTrue(runOut(comer, ward, WardCurse.FADE + 10), "from the outside: set down outside");
        h.assertTrue(ward.homes == homes, "and never inside");
        // lingering at the outer edge's dark (76 blocks): driven out after a while
        ServerPlayer edge = player(h, 17.5, 8.5);
        h.assertFalse(runOut(edge, ward, WardCurse.LINGER - 5), "not while it lingers a while at the outer edge");
        h.assertTrue(runOut(edge, ward, WardCurse.FADE + 10), "driven out after lingering");
        // over the band without a light (a pearl, the Nether): taken back to the side they belong to
        ServerPlayer pearl = player(h, 4.5, 8.5);
        run(pearl, ward, 1);
        pearl.setPos(h.absoluteVec(new Vec3(20.5, 1, 8.5)));
        h.assertTrue(run(pearl, ward, WardCurse.FADE + 10), "inside player beyond the clearing without a light: taken back in");
        // creative: free
        ServerPlayer creative = player(h, 12.5, 8.5);
        creative.setGameMode(GameType.CREATIVE);
        h.assertFalse(run(creative, ward, WardCurse.FADE + 10), "creative is never taken");
        h.succeed();
    }

    private static void lantern(GameTestHelper h) {
        floor(h);
        TestWard ward = new TestWard(h, 8);
        ServerPlayer worn = player(h, 12.5, 8.5);
        Equipment.of(worn).setItem(Accessory.CHARM.ordinal(), new ItemStack(WardensLantern.LIT.get()));
        h.assertTrue(WardensLantern.carriesLight(worn), "a lit lantern in the Charm slot is a light");
        h.assertFalse(run(worn, ward, WardCurse.LINGER + WardCurse.FADE + 10), "with a lit lantern worn: passes");
        ServerPlayer held = player(h, 12.5, 8.5);
        held.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(WardensLantern.LIT.get()));
        h.assertFalse(run(held, ward, WardCurse.FADE + 10), "with a lit lantern held: passes");
        // crossing with a light makes the outside home: beyond the clearing the lantern may come off, and a pearl back in is driven out
        held.setPos(h.absoluteVec(new Vec3(20.5, 1, 8.5)));
        run(held, ward, 1);
        held.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
        h.assertFalse(run(held, ward, WardCurse.LINGER + WardCurse.FADE + 10) || ward.outs > 0, "over with a light, then free without it");
        held.setPos(h.absoluteVec(new Vec3(4.5, 1, 8.5)));
        h.assertTrue(runOut(held, ward, WardCurse.FADE + 10), "back inside without a light: driven out again");
        ServerPlayer snuffed = player(h, 12.5, 8.5);
        Equipment.of(snuffed).setItem(Accessory.CHARM.ordinal(), new ItemStack(WardensLantern.SNUFFED.get()));
        h.assertFalse(WardensLantern.carriesLight(snuffed), "a snuffed lantern is no light");
        h.assertTrue(run(snuffed, ward, WardCurse.FADE + 10), "with a snuffed lantern: taken home");
        ServerPlayer pocket = player(h, 12.5, 8.5);
        pocket.getInventory().setItem(20, new ItemStack(WardensLantern.LIT.get()));
        h.assertTrue(run(pocket, ward, WardCurse.FADE + 10), "a lit lantern left in the pack does not count");
        // the Spawn Spirit lights it only at total level LIGHT_LEVEL: a fresh player is refused, one short too, then yes
        h.assertFalse(WardensLantern.mayLight(snuffed), "a fresh player: refused");
        var skill = com.mechanical.skills.Skill.values()[0];
        int others = com.mechanical.skills.Skill.values().length - 1;
        snuffed.setData(com.mechanical.skills.Skills.XP.get(), java.util.Map.of(skill.key(),
                com.mechanical.skills.Skills.xpForLevel(WardensLantern.LIGHT_LEVEL - others - 1)));
        h.assertTrue(com.mechanical.skills.Skills.totalLevel(snuffed) == WardensLantern.LIGHT_LEVEL - 1, "one short: " + com.mechanical.skills.Skills.totalLevel(snuffed));
        h.assertFalse(WardensLantern.mayLight(snuffed), "one level short: refused");
        snuffed.setData(com.mechanical.skills.Skills.XP.get(), java.util.Map.of(skill.key(),
                com.mechanical.skills.Skills.xpForLevel(WardensLantern.LIGHT_LEVEL - others)));
        h.assertTrue(WardensLantern.mayLight(snuffed), "at total level " + WardensLantern.LIGHT_LEVEL + ": lit");
        // the Spawn Spirit's lighting: a snuffed lantern in the Charm slot becomes a lit one there
        h.assertTrue(WardensLantern.light(snuffed) && Equipment.get(snuffed, Accessory.CHARM).is(WardensLantern.LIT.get()), "lit in place");
        h.assertFalse(WardensLantern.light(snuffed), "nothing left to light");
        h.assertFalse(run(snuffed, ward, WardCurse.FADE + 10), "lit now: passes");
        h.succeed();
    }

    private static void coffer(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        h.setBlock(8, 1, 8, WardensLantern.COFFER.get());
        BlockPos pos = h.absolutePos(new BlockPos(8, 1, 8));
        BlockState state = level.getBlockState(pos);
        h.assertTrue(state.getDestroySpeed(level, pos) < 0, "unbreakable in survival");
        var be = (WardensCoffer.Entity) level.getBlockEntity(pos);
        ServerPlayer a = player(h, 8.5, 6.5), b = player(h, 6.5, 6.5);
        List<ItemStack> first = WardensCoffer.open(level, pos, state, be, a);
        h.assertTrue(first.stream().anyMatch(s -> s.is(WardensLantern.SNUFFED.get())), "a snuffed lantern in the share: " + first);
        h.assertTrue(first.stream().allMatch(s -> s.is(WardensLantern.SNUFFED.get()) || s.is(Items.FLINT) || s.is(Items.STICK)
                || s.is(com.mechanical.Coins.COPPER_COIN.get())), "the rest is junk: " + first);
        h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3)).size() >= first.size(), "the share pops out");
        h.assertTrue(WardensCoffer.open(level, pos, state, be, a).isEmpty(), "the same player again: nothing");
        h.assertFalse(WardensCoffer.open(level, pos, state, be, b).isEmpty(), "another player: a share of their own");
        long now = level.getGameTime();
        be.opened.put(a.getUUID(), now - WardensCoffer.REFILL + 100);
        h.assertTrue(WardensCoffer.open(level, pos, state, be, a).isEmpty(), "not yet seven days");
        be.opened.put(a.getUUID(), now - WardensCoffer.REFILL);
        h.assertFalse(WardensCoffer.open(level, pos, state, be, a).isEmpty(), "after seven days it holds something again");
        h.assertTrue(WardensCoffer.open(level, pos, state, be, b).isEmpty(), "the other's share is still taken");
        // saved and loaded: the record survives
        var saved = be.saveWithoutMetadata(level.registryAccess());
        h.assertTrue(saved.contains("opened"), "the record is saved");
        h.succeed();
    }

    private static void death(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, 8.5, 8.5);
        Equipment.of(p).setItem(Accessory.CHARM.ordinal(), new ItemStack(WardensLantern.LIT.get()));
        Equipment.of(p).setItem(Accessory.RING_1.ordinal(), new ItemStack(Items.STICK));
        Equipment.dropOnDeath(p, level);
        h.assertTrue(Equipment.get(p, Accessory.CHARM).is(WardensLantern.LIT.get()), "the lantern stays in the Charm slot");
        h.assertTrue(Equipment.get(p, Accessory.RING_1).isEmpty(), "other worn things drop as before");
        ServerPlayer q = player(h, 8.5, 8.5);
        Equipment.of(q).setItem(Accessory.CHARM.ordinal(), new ItemStack(WardensLantern.SNUFFED.get()));
        Equipment.dropOnDeath(q, level);
        h.assertTrue(Equipment.get(q, Accessory.CHARM).is(WardensLantern.SNUFFED.get()), "a snuffed one stays too");
        h.succeed();
    }

    private WardCurseTest() {}
}
