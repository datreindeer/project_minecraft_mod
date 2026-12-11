package com.mechanical.magic;

import static com.mechanical.Mechanical.MODID;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.mechanical.Mechanical;
import com.mechanical.TestArea;
import com.mechanical.people.MagicGoods;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Spells: a cast costs mana and sets the cooldown (shortened by the staff's Cooldown %), no mana or no spell refuses, a
 * channel drains per tick and stops at 0, the damage formula, XP only on a hit, kill XP (double for magical creatures),
 * durability per cast and per second of channel.
 */
@EventBusSubscriber(modid = MODID)
public final class SpellsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "spells"));

    static {
        TEST_FUNCTIONS.register("spells", () -> SpellsTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "spells"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "spells"), new FunctionGameTestInstance(TEST, TestArea.of(env, 40, true)));
    }

    private static Item mod(String name) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(MODID, name));
    }

    private static ItemStack staff(String wood, Item gem) {
        Item log = Mechanical.ROUGH_LOGS.get(wood).get();
        return Staffs.make(new StaffStats.Parts(log, log, gem, MagicGoods.ARCANE_DUST.get(), StaffStats.NOVICE_BENCH, 1, 0));
    }

    private static int magicXp(ServerPlayer p) {
        return Skills.xp(p, Skill.MAGIC);
    }

    /** One server tick of the held use, as LivingEntity.tick would run it (a FakePlayer does not tick). */
    private static void useTick(ServerPlayer p) throws ReflectiveOperationException {
        var m = LivingEntity.class.getDeclaredMethod("updateUsingItem", ItemStack.class);
        m.setAccessible(true);
        m.invoke(p, p.getUseItem());
    }

    private static void test(GameTestHelper h) {
        try {
            run(h);
            h.succeed();
        } catch (Exception e) {
            e.printStackTrace();
            throw h.assertionException(e + " at " + java.util.Arrays.toString(java.util.Arrays.copyOf(e.getStackTrace(), 6)));
        }
    }

    private static void run(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "spells"));
        p.setData(Skills.XP.get(), new HashMap<>());
        p.setData(Mana.AWAKENED, true);
        Vec3 stand = h.absoluteVec(new Vec3(8.5, 1, 4.5));
        p.snapTo(stand.x, stand.y, stand.z, 0, 0); // looking south (+z)

        // the formula: (1 + power / 10) x (1 + affinity / 100); cooldown x (1 - cooldown %), capped at 50 %
        Map<Element, Double> fire = new EnumMap<>(Element.class);
        fire.put(Element.FIRE, 20.0);
        StaffStats.Stats made = new StaffStats.Stats(5, 0, 0, 80, 100, fire, Map.of(), 0);
        h.assertTrue(Math.abs(Spells.multiplier(made, Element.FIRE) - 1.8F) < 1e-4, "multiplier 1.5 x 1.2: " + Spells.multiplier(made, Element.FIRE));
        h.assertTrue(Math.abs(Spells.multiplier(made, Element.ICE) - 1.5F) < 1e-4, "no ice affinity: x1.5");
        h.assertTrue(Spells.cooldownTicks(BaseSpells.FIREBALL, made) == 15, "cooldown capped at -50 %: " + Spells.cooldownTicks(BaseSpells.FIREBALL, made));
        ItemStack quick = staff("aspen", mod("ruby"));
        StaffStats.Stats quickStats = StaffStats.of(quick.get(Staffs.STAFF_PARTS.get()), 1);
        h.assertTrue(quickStats.cooldown() > 0 && Spells.cooldownTicks(BaseSpells.FIREBALL, quickStats) < BaseSpells.FIREBALL.cooldown(),
                "an aspen staff shortens the fireball's cooldown: " + Spells.cooldownTicks(BaseSpells.FIREBALL, quickStats));

        // every base spell is where its element points
        h.assertTrue(Spells.base(Element.FIRE) == BaseSpells.FIREBALL && Spells.base(Element.ICE) == BaseSpells.ICE_SHARD
                && Spells.base(Element.ARCANE) == BaseSpells.ARCANE_BEAM && Spells.base(Element.DEATH) == BaseSpells.LIFE_DRAIN, "base spells by element");
        h.assertTrue(Spells.base(staff("oak", Items.AMETHYST_SHARD)) == BaseSpells.ARCANE_BEAM, "an amethyst staff channels the Arcane Beam");

        // a cast: mana, cooldown, a bolt, one durability
        ItemStack fireStaff = staff("oak", mod("ruby"));
        p.setItemInHand(InteractionHand.MAIN_HAND, fireStaff);
        Mana.set(p, Mana.max(p));
        float before = Mana.get(p);
        int cd = Spells.cooldownTicks(BaseSpells.FIREBALL, StaffStats.held(p));
        h.assertTrue(cd == BaseSpells.FIREBALL.cooldown(), "an oak ruby staff has no cooldown bonus: " + cd);
        h.assertTrue(fireStaff.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.SUCCESS, "the fireball casts");
        h.assertTrue(Math.abs(before - Mana.get(p) - BaseSpells.FIREBALL.mana()) < 1e-3, "it cost its mana: " + before + " -> " + Mana.get(p));
        h.assertTrue(p.getCooldowns().isOnCooldown(fireStaff), "the staff is on cooldown");
        h.assertTrue(fireStaff.getDamageValue() == 1, "one durability per cast: " + fireStaff.getDamageValue());
        List<SpellBolt> bolts = level.getEntitiesOfClass(SpellBolt.class, p.getBoundingBox().inflate(4));
        h.assertTrue(!bolts.isEmpty(), "a bolt flies");
        float want = BaseSpells.FIREBALL.damage() * Spells.multiplier(StaffStats.held(p), Element.FIRE);
        h.assertTrue(Math.abs(bolts.getFirst().damage - want) < 1e-3 && want > BaseSpells.FIREBALL.damage(),
                "the bolt carries base x staff multiplier: " + bolts.getFirst().damage + " expected " + want);
        h.assertTrue(fireStaff.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.PASS, "no second cast during the cooldown");
        for (int i = 0; i < cd - 1; i++) p.getCooldowns().tick();
        h.assertTrue(p.getCooldowns().isOnCooldown(fireStaff), "still cooling one tick before the end");
        p.getCooldowns().tick();
        h.assertTrue(!p.getCooldowns().isOnCooldown(fireStaff), "the cooldown ends after " + cd + " ticks");
        h.assertTrue(magicXp(p) == 0, "a cast into the air gives no XP: " + magicXp(p));

        // too little mana: refused, nothing spent, a short fizzle pause
        Mana.set(p, BaseSpells.FIREBALL.mana() - 1);
        before = Mana.get(p);
        h.assertTrue(fireStaff.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && Mana.get(p) == before, "refused without mana");
        h.assertTrue(fireStaff.getDamageValue() == 1, "a fizzle costs no durability");
        for (int i = 0; i < Spells.FIZZLE_COOLDOWN; i++) p.getCooldowns().tick();

        // an element without a spell yet: refused politely, nothing spent
        ItemStack wind = staff("oak", mod("turquoise"));
        p.setItemInHand(InteractionHand.MAIN_HAND, wind);
        Mana.set(p, Mana.max(p));
        before = Mana.get(p);
        h.assertTrue(Spells.base(wind) == null && wind.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && Mana.get(p) == before,
                "a Wind staff has no spell yet");

        // a channel drains mana / 20 a tick, hits nothing (no XP), a durability a second, and stops when the mana is gone
        ItemStack beam = staff("oak", Items.AMETHYST_SHARD);
        p.setItemInHand(InteractionHand.MAIN_HAND, beam);
        float perTick = BaseSpells.ARCANE_BEAM.mana() / 20;
        Mana.set(p, perTick * 25 + 0.1F);
        h.assertTrue(beam.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.CONSUME && p.isUsingItem(), "the beam starts");
        h.assertTrue(p.getData(Spells.CHANNEL) != 0, "the channel is marked for the clients");
        before = Mana.get(p);
        for (int i = 0; i < 20; i++) useTick(p);
        h.assertTrue(Math.abs(before - Mana.get(p) - perTick * 20) < 1e-3, "20 ticks drain one second of mana: " + (before - Mana.get(p)));
        h.assertTrue(beam.getDamageValue() == 1, "one durability per second of channel: " + beam.getDamageValue());
        h.assertTrue(magicXp(p) == 0, "a beam into the air gives no XP");
        for (int i = 0; i < 10 && p.isUsingItem(); i++) useTick(p);
        h.assertTrue(!p.isUsingItem() && p.getData(Spells.CHANNEL) == 0, "the channel stops when the mana runs out (" + Mana.get(p) + " left)");

        // the beam on a zombie: it is hurt, and the mana spent pays XP
        p.getCooldowns().tick();
        for (int i = 0; i < Spells.FIZZLE_COOLDOWN; i++) p.getCooldowns().tick();
        Mob zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        Vec3 there = h.absoluteVec(new Vec3(8.5, 1, 9.5));
        zombie.snapTo(there.x, there.y, there.z, 180, 0);
        zombie.setNoAi(true);
        level.addFreshEntity(zombie);
        Mana.set(p, Mana.max(p));
        h.assertTrue(beam.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.CONSUME, "the beam starts again");
        for (int i = 0; i < 30; i++) useTick(p);
        h.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "the beam hurts the zombie: " + zombie.getHealth());
        int expected = (int) (perTick * 30 / 5);
        h.assertTrue(magicXp(p) >= expected - 1 && magicXp(p) <= expected + 1, "XP = mana spent on target / 5: " + magicXp(p) + " expected " + expected);
        Spells.stop(p, 0);

        // kill XP: max health / 2, doubled for a magical creature; melee is not paid for it
        int xp = magicXp(p);
        zombie.setHealth(1);
        zombie.hurtServer(level, Spells.source(level, null, p), 5);
        h.assertTrue(!zombie.isAlive() && magicXp(p) - xp == 10, "a zombie killed by a spell gives 20 / 2 = 10: " + (magicXp(p) - xp));
        h.assertTrue(Skills.xp(p, Skill.MELEE) == 0, "a spell kill is no melee kill");
        Mob enderman = EntityTypes.ENDERMAN.create(level, EntitySpawnReason.COMMAND);
        enderman.snapTo(there.x, there.y, there.z, 0, 0);
        enderman.setNoAi(true);
        level.addFreshEntity(enderman);
        xp = magicXp(p);
        enderman.setHealth(1);
        enderman.hurtServer(level, Spells.source(level, null, p), 5);
        h.assertTrue(!enderman.isAlive() && magicXp(p) - xp == 40, "an enderman (magical) gives 40 / 2 x 2 = 40: " + (magicXp(p) - xp));

        // Life Drain heals its caster for half of what it takes
        ItemStack drain = staff("oak", mod("smoky_quartz"));
        p.setItemInHand(InteractionHand.MAIN_HAND, drain);
        Mob victim = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        victim.snapTo(there.x, there.y, there.z, 180, 0);
        victim.setNoAi(true);
        level.addFreshEntity(victim);
        p.setHealth(10);
        Mana.set(p, Mana.max(p));
        h.assertTrue(drain.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.CONSUME, "the drain starts");
        useTick(p);
        h.assertTrue(p.getData(Spells.CHANNEL) == victim.getId() + 2, "the drain holds the zombie: " + p.getData(Spells.CHANNEL));
        float taken = victim.getMaxHealth() - victim.getHealth();
        h.assertTrue(taken > 0 && Math.abs(p.getHealth() - 10 - taken * BaseSpells.DRAIN_HEAL) < 1e-3,
                "the caster is healed by half the damage: took " + taken + ", health " + p.getHealth());
        Spells.stop(p, 0);
        victim.discard();
    }
}
