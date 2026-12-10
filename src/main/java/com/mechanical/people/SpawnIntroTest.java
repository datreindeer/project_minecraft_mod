package com.mechanical.people;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;
import com.mechanical.worldgen.SpawnMonument;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * spawn_intro: the first-arrival state machine (frozen and unharmed while it lasts, the answer checked, points granted, the
 * timeout falling back to an even spread). experience_scroll: the Scrolls of Experience answer checked and used up. spawn_forest: the forest search helper, the forest test and the world name.
 */
@EventBusSubscriber(modid = MODID)
public final class SpawnIntroTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("spawn_intro", () -> SpawnIntroTest::intro);
        TEST_FUNCTIONS.register("spawn_forest", () -> SpawnIntroTest::forest);
        TEST_FUNCTIONS.register("spawn_ground", () -> SpawnIntroTest::ground);
        TEST_FUNCTIONS.register("experience_scroll", () -> SpawnIntroTest::scroll);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : new String[] {"spawn_intro", "spawn_forest", "spawn_ground", "experience_scroll"}) {
            var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, name), new TestEnvironmentDefinition.AllOf(List.of()));
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, name));
            event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 20, true)));
        }
    }

    private static List<Integer> points(int... byOrdinal) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < Skill.values().length; i++) out.add(0);
        for (int i = 0; i + 1 < byOrdinal.length; i += 2) out.set(byOrdinal[i], byOrdinal[i + 1]);
        return out;
    }

    private static ServerPlayer fresh(ServerLevel level, String name) {
        ServerPlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
        p.snapTo(level.getRespawnData().pos().getX() + 0.5, 80, level.getRespawnData().pos().getZ() + 0.5, 180, 0);
        return p;
    }

    private static void intro(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = fresh(level, "intro-a");
        h.assertFalse(SpawnIntro.active(p), "nobody is in the intro yet");
        SpawnIntro.begin(p);
        h.assertTrue(SpawnIntro.active(p) && p.getData(SpawnIntro.STATE.get()) == 1, "begun: frozen, saved as pending");

        // held where they stand, no movement left over
        Vec3 anchor = SpawnIntro.SESSIONS.get(p.getUUID()).anchor;
        p.setDeltaMovement(1, 1, 1);
        SpawnIntro.tick(p);
        h.assertTrue(p.getDeltaMovement().lengthSqr() == 0 && anchor.equals(p.position()), "no movement");
        float health = p.getHealth();
        p.hurtServer(level, level.damageSources().generic(), 5.0F);
        h.assertTrue(p.getHealth() >= health, "no damage while frozen");

        // the answer is checked
        int mining = Skill.MINING.ordinal(), cooking = Skill.COOKING.ordinal();
        h.assertFalse(SpawnIntro.confirm(p, points(mining, 11)), "11 is too many");
        h.assertFalse(SpawnIntro.confirm(p, points(mining, 6, cooking, 5)), "6 and 5 is too many");
        h.assertFalse(SpawnIntro.confirm(p, points(mining, -1)), "a negative number");
        h.assertFalse(SpawnIntro.confirm(p, List.of(10)), "the wrong length");
        h.assertFalse(SpawnIntro.confirm(p, null), "nothing");
        h.assertTrue(SpawnIntro.active(p) && Skills.xp(p, Skill.MINING) == 0, "refused answers change nothing");
        h.assertTrue(SpawnIntro.confirm(p, points(mining, 6, cooking, 4)), "6 and 4 is taken");
        h.assertTrue(!SpawnIntro.active(p) && p.getData(SpawnIntro.STATE.get()) == 2, "unfrozen and saved as done");
        h.assertTrue(Skills.level(p, Skill.MINING) == 7 && Skills.level(p, Skill.COOKING) == 5 && Skills.level(p, Skill.FARMING) == 1, "a point is a level in that skill");
        h.assertFalse(SpawnIntro.confirm(p, points(mining, 1)), "no answer without an intro");

        // five minutes with no answer: an even spread, and free
        ServerPlayer q = fresh(level, "intro-b");
        SpawnIntro.begin(q);
        SpawnIntro.SESSIONS.get(q.getUUID()).ticks = SpawnIntro.TIMEOUT;
        SpawnIntro.tick(q);
        h.assertFalse(SpawnIntro.active(q), "the timeout frees them");
        for (Skill s : Skill.values()) h.assertTrue(Skills.xp(q, s) == SpawnIntro.POINTS * 100 / Skill.values().length, "an equal share of " + s);
        h.assertTrue(q.getData(SpawnIntro.STATE.get()) == 2, "done after the timeout");

        // someone who has played (skill XP) is not new
        h.assertFalse(SpawnIntro.isNew(q), "an old hand is not new");
        h.succeed();
    }

    /** A scroll's answer: only with that scroll in hand, exactly its points, nothing negative, no skill past the top; used up when taken. */
    private static void scroll(GameTestHelper h) {
        ServerPlayer p = fresh(h.getLevel(), "scroll-a");
        int mining = Skill.MINING.ordinal(), cooking = Skill.COOKING.ordinal();
        h.assertFalse(ExperienceScrolls.confirm(p, 5, points(mining, 5)), "no scroll in hand");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(ExperienceScrolls.SCROLL.get(), 2));
        h.assertFalse(ExperienceScrolls.confirm(p, 10, points(mining, 10)), "a Greater scroll is not held");
        h.assertFalse(ExperienceScrolls.confirm(p, 5, points(mining, 4)), "4 is too few");
        h.assertFalse(ExperienceScrolls.confirm(p, 5, points(mining, 4, cooking, 2)), "6 is too many");
        h.assertFalse(ExperienceScrolls.confirm(p, 5, points(mining, 6, cooking, -1)), "a negative number");
        h.assertFalse(ExperienceScrolls.confirm(p, 5, List.of(5)), "the wrong length");
        h.assertFalse(ExperienceScrolls.confirm(p, 5, null), "nothing");
        Skills.addXp(p, Skill.MINING, Skills.xpForLevel(98));
        h.assertTrue(Skills.level(p, Skill.MINING) == 98, "mining at 98");
        h.assertFalse(ExperienceScrolls.confirm(p, 5, points(mining, 3, cooking, 2)), "no skill past " + Skills.MAX_LEVEL);
        h.assertTrue(p.getMainHandItem().getCount() == 2 && Skills.level(p, Skill.COOKING) == 1, "refused answers change nothing and keep the scroll");
        h.assertTrue(ExperienceScrolls.confirm(p, 5, points(mining, 2, cooking, 3)), "2 and 3 is taken");
        h.assertTrue(Skills.level(p, Skill.MINING) == 100 && Skills.level(p, Skill.COOKING) == 4, "a point is a level in that skill");
        h.assertTrue(p.getMainHandItem().getCount() == 1, "one scroll used up");

        // the Superior scroll in the off hand: 15 points
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new net.minecraft.world.item.ItemStack(ExperienceScrolls.SUPERIOR.get()));
        h.assertTrue(ExperienceScrolls.confirm(p, 15, points(Skill.FARMING.ordinal(), 15)), "15 for the Superior scroll");
        h.assertTrue(Skills.level(p, Skill.FARMING) == 16 && p.getOffhandItem().isEmpty() && p.getMainHandItem().getCount() == 1, "the Superior used up, the plain one kept");
        h.succeed();
    }

    private static void forest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        h.assertTrue(SpawnMonument.isForest(biomes.getOrThrow(Biomes.FOREST)), "forest is a forest");
        h.assertTrue(SpawnMonument.isForest(biomes.getOrThrow(Biomes.DARK_FOREST)) && SpawnMonument.isForest(biomes.getOrThrow(Biomes.BIRCH_FOREST)), "dark and birch forests too");
        h.assertTrue(SpawnMonument.isForest(biomes.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(MODID, "deciduous_forest")))), "the mod's Deciduous Forest");
        h.assertFalse(SpawnMonument.isForest(biomes.getOrThrow(Biomes.PLAINS)) || SpawnMonument.isForest(biomes.getOrThrow(Biomes.DESERT)), "plains and desert are not");
        BlockPos any = SpawnMonument.biomeNear(level, BlockPos.ZERO, 256, b -> true);
        h.assertTrue(any != null && Math.abs(any.getX()) <= 256 && Math.abs(any.getZ()) <= 256, "the nearest biome of any kind is right here: " + any);
        h.assertTrue(SpawnMonument.biomeNear(level, BlockPos.ZERO, 128, b -> false) == null, "none found: null, so the old spawn is kept");

        h.assertTrue("Ealdmark".equals(SpawnMonument.worldName()), "every world is Ealdmark");
        h.succeed();
    }

    /** The protected ground: hostile spawns blocked, hostile mobs inside turned to dust with nothing left, building and blasting refused. */
    private static void ground(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x < 12; x++)
            for (int z = 0; z < 12; z++) h.setBlock(x, 0, z, Blocks.STONE);
        BlockPos here = h.absolutePos(new BlockPos(6, 1, 6));
        try {
            // a control: with no monument a blast takes the block
            BlockPos a = h.absolutePos(new BlockPos(2, 1, 2)), b = h.absolutePos(new BlockPos(10, 1, 10));
            level.setBlock(a, Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(b, Blocks.STONE.defaultBlockState(), 3);
            level.explode(null, a.getX() + 0.5, a.getY() + 0.5, a.getZ() + 1.5, 3.0F, Level.ExplosionInteraction.TNT);
            h.assertTrue(level.getBlockState(a).isAir(), "control: the blast breaks stone outside the ground");

            SpawnMonument.setCentreForTest(level, here);
            int cx = here.getX() >> 4, cz = here.getZ() >> 4;
            h.assertTrue(SpawnMonument.isProtected(level, (cx - 1) * 16, (cz + 1) * 16 + 15) && !SpawnMonument.isProtected(level, (cx + 2) * 16, cz * 16)
                    && !SpawnMonument.isProtected(level, cx * 16, (cz - 2) * 16 + 15), "exactly the 3 x 3 chunks");
            level.explode(null, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 1.5, 3.0F, Level.ExplosionInteraction.TNT);
            h.assertTrue(level.getBlockState(b).is(Blocks.STONE), "the blast leaves the ground alone");

            // no hostile arrives; an animal does
            Zombie newcomer = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
            newcomer.setPos(here.getX() + 0.5, here.getY(), here.getZ() + 0.5);
            h.assertFalse(level.addFreshEntity(newcomer), "a hostile cannot appear on the ground");
            Pig pig = EntityTypes.PIG.create(level, EntitySpawnReason.TRIGGERED);
            pig.setPos(here.getX() + 2.5, here.getY(), here.getZ() + 0.5);
            h.assertTrue(level.addFreshEntity(pig), "an animal can");

            // one that is there anyway (no monument yet when it came) is dusted by the spirit: no drops, no carcass, no death
            SpawnMonument.setCentreForTest(level, null);
            Zombie inside = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
            inside.setPos(here.getX() + 4.5, here.getY(), here.getZ() + 0.5);
            inside.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
            level.addFreshEntity(inside);
            SpawnMonument.setCentreForTest(level, here);
            SpawnSpirit spirit = SpawnMonument.SPIRIT.get().create(level, EntitySpawnReason.TRIGGERED);
            spirit.setUp(here, 0.0F);
            level.addFreshEntity(spirit);
            net.minecraft.world.phys.AABB around = new net.minecraft.world.phys.AABB(here).inflate(12);
            level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around).forEach(net.minecraft.world.entity.Entity::discard); // the control blast's rubble
            int dusted = spirit.sweep(level);
            h.assertTrue(dusted == 1 && inside.isRemoved() && inside.getHealth() > 0, "the zombie turned to dust: " + dusted);
            h.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around).isEmpty()
                    && level.getEntitiesOfClass(com.mechanical.CarcassEntity.class, around).isEmpty(), "no drops and no carcass");
            h.assertTrue(!pig.isRemoved() && !spirit.isRemoved(), "the pig and the spirit are untouched");
            pig.discard();
            spirit.discard();

            // building and breaking: refused for a survival player, allowed for a creative one
            BlockState state = level.getBlockState(b);
            Player survivor = h.makeMockPlayer(GameType.SURVIVAL), builder = h.makeMockPlayer(GameType.CREATIVE);
            h.assertTrue(NeoForge.EVENT_BUS.post(new BreakBlockEvent(level, b, state, survivor)).isCanceled(), "a survivor cannot break");
            h.assertFalse(NeoForge.EVENT_BUS.post(new BreakBlockEvent(level, b, state, builder)).isCanceled(), "a creative player can");
            SpawnMonument.setCentreForTest(level, null);
            h.assertFalse(NeoForge.EVENT_BUS.post(new BreakBlockEvent(level, b, state, survivor)).isCanceled(), "and anyone, away from the ground");
        } finally {
            SpawnMonument.setCentreForTest(level, null);
        }
        h.succeed();
    }

    private SpawnIntroTest() {}
}
