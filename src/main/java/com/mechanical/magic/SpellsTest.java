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
 * durability per cast and per second of channel. The five casts: Stone Spike tosses up, Gust shoves away, Chain Spark jumps, Thorn Lash poisons, Shade Bolt blinds.
 * And five more: Water Jet shoves and douses (and puts out fire), Sunbeam burns the undead twice as hard, Blood Lance costs
 * health (refused when low), Soul Wisp seeks an enemy and goes through armour, Daze confuses (no new target).
 * The high-end five: Unmaking Beam costs the caster health, Starfall lands from the sky (and fizzles under a roof), Moonbeam
 * is stronger at night, Dawnlight heals the caster and burns the undead, Ember Stream harms on in water.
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

    /** Undead's set-up tag: a zombie that has it keeps vanilla stats. */
    private static final String PLAIN = "mechanical.undead";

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
                && Spells.base(Element.ARCANE) == BaseSpells.ARCANE_BEAM && Spells.base(Element.DEATH) == BaseSpells.LIFE_DRAIN
                && Spells.base(Element.EARTH) == BaseSpells.STONE_SPIKE && Spells.base(Element.WIND) == BaseSpells.GUST
                && Spells.base(Element.LIGHTNING) == BaseSpells.CHAIN_SPARK && Spells.base(Element.NATURE) == BaseSpells.THORN_LASH
                && Spells.base(Element.SHADOW) == BaseSpells.SHADE_BOLT && Spells.base(Element.WATER) == BaseSpells.WATER_JET
                && Spells.base(Element.LIGHT) == BaseSpells.SUNBEAM && Spells.base(Element.BLOOD) == BaseSpells.BLOOD_LANCE
                && Spells.base(Element.SOUL) == BaseSpells.SOUL_WISP && Spells.base(Element.MIND) == BaseSpells.DAZE
                && Spells.base(Element.RIFT) == BaseSpells.UNMAKING_BEAM && Spells.base(Element.CELESTIAL) == BaseSpells.STARFALL
                && Spells.base(Element.MOON) == BaseSpells.MOONBEAM && Spells.base(Element.DAWN) == BaseSpells.DAWNLIGHT
                && Spells.base(Element.EMBER) == BaseSpells.EMBER_STREAM, "base spells by element");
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
        float want = BaseSpells.FIREBALL.damage() * Spells.multiplier(StaffStats.held(p), Element.FIRE) * Spells.spellPower(p);
        h.assertTrue(Math.abs(bolts.getFirst().damage - want) < 1e-3 && want > BaseSpells.FIREBALL.damage(),
                "the bolt carries base x staff multiplier x Spell Power: " + bolts.getFirst().damage + " expected " + want);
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

        // every element has its base spell, a cast or a channel
        for (Element e : Element.values())
            h.assertTrue(Spells.base(e) != null && Spells.base(e).element() == e
                    && (Spells.base(e).type() == Spell.Type.CAST || Spells.base(e).type() == Spell.Type.CHANNEL), e + " has a base spell");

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
        zombie.addTag(PLAIN); // no Undead traits (brute, gaunt): the numbers below need a plain zombie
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
        int zombieXp = Math.round(zombie.getMaxHealth() / 2); // Undead traits change a zombie's max health
        h.assertTrue(!zombie.isAlive() && magicXp(p) - xp == zombieXp, "a zombie killed by a spell gives max health / 2 = " + zombieXp + ": " + (magicXp(p) - xp));
        h.assertTrue(Skills.xp(p, Skill.MELEE) == 0, "a spell kill is no melee kill");
        h.assertTrue(Skills.xp(p, Skill.MONSTER_HUNTING) == 0, "nor a Monster Hunting kill");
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
        victim.addTag(PLAIN); // no Undead traits (brute, gaunt): the numbers below need a plain zombie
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

        // the Water Jet puts out its burning caster too
        p.igniteForSeconds(5);
        BaseSpells.WATER_JET.effect().run(new Spell.Cast(level, p, p.getMainHandItem(), BaseSpells.WATER_JET, 1, BaseSpells.PULSE));
        h.assertTrue(!p.isOnFire(), "the jet douses its caster");

        castSpells(h, p, there);
    }

    private static Mob zombie(GameTestHelper h, Vec3 at) {
        Mob z = EntityTypes.ZOMBIE.create(h.getLevel(), EntitySpawnReason.COMMAND);
        z.addTag(PLAIN); // no Undead traits (brute, gaunt): the numbers below need a plain zombie
        z.snapTo(at.x, at.y, at.z, 180, 0);
        z.setNoAi(true);
        h.getLevel().addFreshEntity(z);
        return z;
    }

    /** Casts {@code staff} as a player would, with full mana and no cooldown left from the last one. */
    private static void cast(GameTestHelper h, ServerPlayer p, ItemStack staff, String what) {
        p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(staff));
        p.setItemInHand(InteractionHand.MAIN_HAND, staff);
        Mana.set(p, Mana.max(p));
        h.assertTrue(staff.use(h.getLevel(), p, InteractionHand.MAIN_HAND) == InteractionResult.SUCCESS, what + " casts");
    }

    /** The five newer casts: Stone Spike, Gust, Chain Spark, Thorn Lash, Shade Bolt. */
    private static void castSpells(GameTestHelper h, ServerPlayer p, Vec3 there) throws ReflectiveOperationException {
        var level = h.getLevel();
        for (int dx = -1; dx <= 4; dx++) // rock to rise from under the zombies
            for (int dz = -3; dz <= 1; dz++) h.setBlock(new net.minecraft.core.BlockPos(8 + dx, 0, 9 + dz), net.minecraft.world.level.block.Blocks.STONE);
        // Stone Spike: hurts the zombie it rises under and tosses it up
        Mob z = zombie(h, there);
        cast(h, p, staff("oak", mod("agate")), "the stone spike");
        h.assertTrue(z.getHealth() < z.getMaxHealth(), "the stone spike hurts: " + z.getHealth());
        h.assertTrue(z.getDeltaMovement().y > 0.4, "the stone spike tosses it up: " + z.getDeltaMovement());
        z.discard();

        // Gust: shoves a zombie 3 blocks ahead away (south), a little damage, slow fall for the caster
        z = zombie(h, h.absoluteVec(new Vec3(8.5, 1, 7.5)));
        cast(h, p, staff("oak", mod("turquoise")), "the gust");
        h.assertTrue(z.getDeltaMovement().z > 0.5, "the gust pushes the zombie away: " + z.getDeltaMovement());
        h.assertTrue(z.getHealth() < z.getMaxHealth() && z.getMaxHealth() - z.getHealth() < 4, "the gust hurts a little: " + z.getHealth());
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING), "the caster drifts down slowly");
        z.discard();

        // Chain Spark: the zombie in sight, then a second one 3 blocks beside it, for less
        Mob first = zombie(h, there), second = zombie(h, there.add(3, 0, 0));
        cast(h, p, staff("oak", mod("topaz")), "the chain spark");
        float a = first.getMaxHealth() - first.getHealth(), b = second.getMaxHealth() - second.getHealth();
        h.assertTrue(a > 0 && b > 0, "the spark jumps to the second zombie: " + a + ", " + b);
        h.assertTrue(b < a && b > a * 0.5, "each jump does less (x" + BaseSpells.CHAIN_FALLOFF + " before armour): " + a + " then " + b);
        first.discard();
        second.discard();

        // Thorn Lash: damage and Poison (on a vindicator: undead shrug Poison off)
        z = EntityTypes.VINDICATOR.create(level, EntitySpawnReason.COMMAND);
        z.snapTo(there.x, there.y, there.z, 180, 0);
        z.setNoAi(true);
        level.addFreshEntity(z);
        cast(h, p, staff("oak", mod("amber")), "the thorn lash");
        h.assertTrue(z.getHealth() < z.getMaxHealth() && z.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "the lash hurts and poisons");
        z.discard();

        // Shade Bolt (no gem is Shadow yet): a bolt flies, and where it lands it hurts and blinds
        z = zombie(h, there);
        ItemStack any = staff("dark_oak", Items.AMETHYST_SHARD);
        StaffStats.Stats stats = StaffStats.of(any.get(Staffs.STAFF_PARTS.get()), 1);
        int bolts = level.getEntitiesOfClass(SpellBolt.class, p.getBoundingBox().inflate(4)).size();
        BaseSpells.SHADE_BOLT.effect().run(new Spell.Cast(level, p, any, BaseSpells.SHADE_BOLT, Spells.multiplier(stats, Element.SHADOW), 0));
        List<SpellBolt> shade = level.getEntitiesOfClass(SpellBolt.class, p.getBoundingBox().inflate(4), bolt -> "shade_bolt".equals(bolt.kindId()));
        h.assertTrue(shade.size() == 1 && level.getEntitiesOfClass(SpellBolt.class, p.getBoundingBox().inflate(4)).size() == bolts + 1, "a shade bolt flies");
        SpellBolt.KINDS.get("shade_bolt").impact().land(shade.getFirst(), level, z, z.getBoundingBox().getCenter());
        h.assertTrue(z.getHealth() < z.getMaxHealth() && z.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS), "the shade bolt hurts and blinds");
        shade.getFirst().discard();
        z.discard();

        castMore(h, p, there);
    }

    private static Mob mob(GameTestHelper h, net.minecraft.world.entity.EntityType<? extends Mob> type, Vec3 at) {
        Mob m = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
        m.snapTo(at.x, at.y, at.z, 180, 0);
        m.setNoAi(true);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    /** Starts the staff's channel with full mana and holds it {@code ticks} ticks. */
    private static void channel(GameTestHelper h, ServerPlayer p, ItemStack staff, int ticks, String what) throws ReflectiveOperationException {
        p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(staff));
        p.setItemInHand(InteractionHand.MAIN_HAND, staff);
        Mana.set(p, Mana.max(p));
        h.assertTrue(staff.use(h.getLevel(), p, InteractionHand.MAIN_HAND) == InteractionResult.CONSUME, what + " starts");
        for (int i = 0; i < ticks; i++) useTick(p);
        Spells.stop(p, 0);
    }

    /** Water Jet, Sunbeam, Blood Lance, Soul Wisp, Daze. */
    private static void castMore(GameTestHelper h, ServerPlayer p, Vec3 there) throws ReflectiveOperationException {
        var level = h.getLevel();

        // Water Jet: a burning zombie is put out, pushed away (south) and hurt a little
        ItemStack water = staff("oak", mod("aquamarine"));
        Mob z = zombie(h, there);
        z.igniteForSeconds(5);
        channel(h, p, water, 12, "the water jet");
        h.assertTrue(!z.isOnFire(), "the jet douses the burning zombie");
        h.assertTrue(z.getDeltaMovement().z > 0.3, "the jet pushes it away: " + z.getDeltaMovement());
        h.assertTrue(z.getHealth() < z.getMaxHealth() && z.getMaxHealth() - z.getHealth() < 3, "the jet hurts a little: " + z.getHealth());
        z.discard();
        // ... and puts out a fire it strikes (aimed at the stone under it: fire has no body to stop the ray)
        net.minecraft.core.BlockPos fire = new net.minecraft.core.BlockPos(8, 1, 9);
        h.setBlock(fire, net.minecraft.world.level.block.Blocks.FIRE);
        h.assertTrue(h.getBlockState(fire).is(net.minecraft.world.level.block.Blocks.FIRE), "a fire burns");
        p.snapTo(p.getX(), p.getY(), p.getZ(), 0, 18);
        channel(h, p, water, 2, "the jet at the fire");
        p.snapTo(p.getX(), p.getY(), p.getZ(), 0, 0);
        h.assertTrue(h.getBlockState(fire).isAir(), "the jet puts the fire out: " + h.getBlockState(fire));

        // Sunbeam: one pulse on a zombie (undead) does about twice what it does to a vindicator
        ItemStack light = staff("oak", mod("citrine"));
        z = zombie(h, there);
        channel(h, p, light, 12, "the sunbeam");
        float undead = z.getMaxHealth() - z.getHealth();
        h.assertTrue(z.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING), "the sunbeam makes it glow");
        z.discard();
        Mob v = mob(h, EntityTypes.VINDICATOR, there);
        channel(h, p, light, 12, "the sunbeam again");
        float living = v.getMaxHealth() - v.getHealth();
        h.assertTrue(living > 0 && undead > living * 1.6F, "the sunbeam burns the undead x" + BaseSpells.SUN_BANE + ": " + undead + " vs " + living);
        v.discard();

        // Blood Lance: costs 3 health, no mana; the bolt counts the health x3 for XP; refused below 4 health
        ItemStack blood = staff("oak", mod("bloodstone"));
        p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(blood));
        p.setItemInHand(InteractionHand.MAIN_HAND, blood);
        Mana.set(p, 0);
        p.setHealth(20);
        h.assertTrue(blood.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.SUCCESS, "the blood lance casts with no mana");
        h.assertTrue(Math.abs(p.getHealth() - (20 - BaseSpells.BLOOD_LANCE.mana())) < 1e-3, "it costs 3 health: " + p.getHealth());
        List<SpellBolt> lance = level.getEntitiesOfClass(SpellBolt.class, p.getBoundingBox().inflate(4), b -> "blood_lance".equals(b.kindId()));
        h.assertTrue(lance.size() == 1 && Math.abs(lance.getFirst().mana - BaseSpells.BLOOD_LANCE.mana() * Spells.BLOOD_XP) < 1e-3,
                "a lance flies, worth health x3 in XP: " + (lance.isEmpty() ? "none" : lance.getFirst().mana));
        v = mob(h, EntityTypes.VINDICATOR, there);
        SpellBolt.KINDS.get("blood_lance").impact().land(lance.getFirst(), level, v, v.getBoundingBox().getCenter());
        h.assertTrue(v.getMaxHealth() - v.getHealth() >= BaseSpells.BLOOD_LANCE.damage() && v.hasEffect(net.minecraft.world.effect.MobEffects.WITHER),
                "the lance hits hard and withers: " + v.getHealth());
        lance.getFirst().discard();
        v.discard();
        p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(blood));
        p.setHealth(3.5F);
        h.assertTrue(blood.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && p.getHealth() == 3.5F, "refused below 4 health");
        p.setHealth(20);

        // Soul Wisp (no staff carries Soul yet): looking past an armoured vindicator, the wisp seeks it out and its harm ignores the armour
        v = mob(h, EntityTypes.VINDICATOR, there.add(3, 0, 0));
        v.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(20); // full diamond (worn gear counts only after a tick)
        h.assertTrue(v.getArmorValue() > 8, "the vindicator wears armour: " + v.getArmorValue());
        ItemStack any = staff("dark_oak", Items.AMETHYST_SHARD);
        float mult = Spells.multiplier(StaffStats.of(any.get(Staffs.STAFF_PARTS.get()), 1), Element.SOUL);
        BaseSpells.SOUL_WISP.effect().run(new Spell.Cast(level, p, any, BaseSpells.SOUL_WISP, mult, 0));
        List<SpellBolt> wisp = level.getEntitiesOfClass(SpellBolt.class, p.getBoundingBox().inflate(4), b -> "soul_wisp".equals(b.kindId()));
        h.assertTrue(wisp.size() == 1, "a soul wisp flies");
        for (int i = 0; i < 60 && wisp.getFirst().isAlive(); i++) wisp.getFirst().tick();
        float taken = v.getMaxHealth() - v.getHealth(), want = BaseSpells.SOUL_WISP.damage() * mult;
        h.assertTrue(!wisp.getFirst().isAlive() && taken >= want * 0.98, // full diamond would take off over half (the Magic perk adds a little)
                "the wisp found it, through armour: took " + taken + " of " + want);
        v.discard();

        // Daze (no staff carries Mind yet): the vindicator drops its target, is nauseous and slowed, and cannot take a new one
        v = mob(h, EntityTypes.VINDICATOR, there);
        Mob foe = mob(h, EntityTypes.VILLAGER, there.add(0, 0, 3)); // a fake player is no target the mod lets a mob take
        v.setTarget(foe);
        h.assertTrue(v.getTarget() == foe, "it had a target");
        BaseSpells.DAZE.effect().run(new Spell.Cast(level, p, any, BaseSpells.DAZE, 1, 0));
        h.assertTrue(v.getTarget() == null && v.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA)
                && v.getEffect(net.minecraft.world.effect.MobEffects.SLOWNESS) != null && v.getEffect(net.minecraft.world.effect.MobEffects.SLOWNESS).getAmplifier() == 2,
                "dazed: no target, Nausea, Slowness III");
        h.assertTrue(v.getHealth() < v.getMaxHealth(), "the daze hurts a little");
        v.setTarget(foe);
        h.assertTrue(v.getTarget() == null, "a dazed mob cannot take a new target");
        v.discard();
        foe.discard();

        castHighEnd(h, p, there);
    }

    private static void setClock(GameTestHelper h, long clock) {
        var server = h.getLevel().getServer();
        com.mechanical.Calendar.overworldClock(server).ifPresent(c -> server.clockManager().setTotalTicks(c, clock));
    }

    /** Unmaking Beam, Starfall, Moonbeam, Dawnlight, Ember Stream (magic gems: staffs built from the parts, as the Arcane bench will). */
    private static void castHighEnd(GameTestHelper h, ServerPlayer p, Vec3 there) throws ReflectiveOperationException {
        var level = h.getLevel();

        // Unmaking Beam: hurts hard, and gnaws 0.5 health a second off its caster
        ItemStack rift = staff("oak", mod("bleedstone"));
        h.assertTrue(Spells.base(rift) == BaseSpells.UNMAKING_BEAM, "a bleedstone staff channels the Unmaking Beam");
        Mob z = zombie(h, there);
        p.setHealth(20);
        channel(h, p, rift, 20, "the unmaking beam");
        h.assertTrue(z.getMaxHealth() - z.getHealth() >= BaseSpells.UNMAKING_BEAM.damage(), "the unmaking beam hurts hard: " + z.getHealth());
        h.assertTrue(Math.abs(p.getHealth() - (20 - 2 * BaseSpells.UNMAKE_GNAW)) < 1e-3, "it costs the caster 0.5 health a second: " + p.getHealth());
        z.discard();
        p.setHealth(20);

        // Starfall: a star falls on the zombie and the one beside it; under a roof it fizzles and costs nothing
        ItemStack star = staff("oak", mod("starfall_shard"));
        h.assertTrue(level.canSeeSky(net.minecraft.core.BlockPos.containing(there)), "the test spot is under the open sky");
        z = zombie(h, there);
        Mob beside = zombie(h, there.add(2, 0, 0));
        cast(h, p, star, "the starfall");
        h.assertTrue(Math.abs(Mana.max(p) - Mana.get(p) - BaseSpells.STARFALL.mana()) < 1e-3, "it costs its mana");
        List<SpellBolt> fall = level.getEntitiesOfClass(SpellBolt.class, new net.minecraft.world.phys.AABB(there, there).inflate(8, 30, 8), b -> "starfall".equals(b.kindId()));
        h.assertTrue(fall.size() == 1 && fall.getFirst().getY() > there.y + 20 && fall.getFirst().getDeltaMovement().y < -1, "a star falls from high above");
        for (int i = 0; i < 40 && fall.getFirst().isAlive(); i++) fall.getFirst().tick();
        h.assertTrue(!fall.getFirst().isAlive(), "the star landed");
        float hit = z.getMaxHealth() - z.getHealth(), side = beside.getMaxHealth() - beside.getHealth();
        h.assertTrue(hit > 0 && side > 0 && side < hit, "it strikes the zombie and, less, the one beside it: " + hit + ", " + side);
        h.assertTrue(beside.getDeltaMovement().x > 0.1 && beside.getDeltaMovement().y > 0.1, "it throws the one beside it away and up: " + beside.getDeltaMovement());
        z.discard();
        beside.discard();
        z = zombie(h, there);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) h.setBlock(new net.minecraft.core.BlockPos(8 + dx, 4, 9 + dz), net.minecraft.world.level.block.Blocks.STONE);
        p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(star));
        Mana.set(p, Mana.max(p));
        h.assertTrue(star.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && Mana.get(p) == Mana.max(p), "under a roof the starfall fizzles, no mana spent");
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) h.setBlock(new net.minecraft.core.BlockPos(8 + dx, 4, 9 + dz), net.minecraft.world.level.block.Blocks.AIR);
        z.discard();

        // Moonbeam: the same second at night does far more than by day (the clock is put back in the same tick)
        ItemStack moon = staff("oak", mod("nightglass"));
        long saved = level.getOverworldClockTime(), day = saved - Math.floorMod(saved, 24000L);
        float byDay, atNight;
        try {
            setClock(h, day + 6000);
            Mob v = mob(h, EntityTypes.VINDICATOR, there);
            channel(h, p, moon, 12, "the moonbeam by day");
            byDay = v.getMaxHealth() - v.getHealth();
            v.discard();
            setClock(h, day + 18000);
            v = mob(h, EntityTypes.VINDICATOR, there);
            channel(h, p, moon, 12, "the moonbeam at night");
            atNight = v.getMaxHealth() - v.getHealth();
            v.discard();
        } finally {
            setClock(h, saved);
        }
        h.assertTrue(byDay > 0 && atNight > byDay * 2, "the moonbeam is stronger at night (x" + BaseSpells.MOON_NIGHT + " or more vs x" + BaseSpells.MOON_DAY
                + " by day): " + byDay + " vs " + atNight);

        // Dawnlight: heals the caster and burns a zombie 3 blocks away
        ItemStack dawn = staff("oak", mod("dawnstone"));
        z = zombie(h, h.absoluteVec(new Vec3(8.5, 1, 7.5)));
        p.setHealth(10);
        channel(h, p, dawn, 20, "the dawnlight");
        h.assertTrue(p.getHealth() >= 10 + 2 * BaseSpells.DAWN_HEAL - 1e-3, "the dawnlight heals its caster: " + p.getHealth());
        h.assertTrue(z.getHealth() < z.getMaxHealth(), "it burns the undead near: " + z.getHealth());
        z.discard();
        p.setHealth(20);

        // Ember Stream: a zombie 3 blocks ahead burns; one standing in water still takes the harm
        ItemStack ember = staff("oak", mod("emberheart"));
        Vec3 close = h.absoluteVec(new Vec3(8.5, 1, 7.5));
        z = zombie(h, close);
        channel(h, p, ember, 1, "the ember stream");
        h.assertTrue(z.getHealth() < z.getMaxHealth() && z.isOnFire(), "the ember stream hurts and sets alight: " + z.getHealth());
        z.discard();
        net.minecraft.core.BlockPos wet = new net.minecraft.core.BlockPos(8, 1, 7);
        h.setBlock(wet, net.minecraft.world.level.block.Blocks.WATER);
        h.setBlock(wet.above(), net.minecraft.world.level.block.Blocks.WATER);
        z = zombie(h, close);
        h.assertTrue(z.isInWater() || level.getFluidState(z.blockPosition()).is(net.minecraft.tags.FluidTags.WATER), "the zombie stands in water");
        channel(h, p, ember, 1, "the ember stream in water"); // one pulse: an untouched mob keeps its hurt-time, so a second would be refused here
        h.assertTrue(z.getMaxHealth() - z.getHealth() >= BaseSpells.EMBER_STREAM.damage() * 0.9F, "the full harm in water too: " + z.getHealth());
        z.discard();
        h.setBlock(wet, net.minecraft.world.level.block.Blocks.AIR);
        h.setBlock(wet.above(), net.minecraft.world.level.block.Blocks.AIR);
    }
}
