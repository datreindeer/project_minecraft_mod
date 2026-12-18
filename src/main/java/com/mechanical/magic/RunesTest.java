package com.mechanical.magic;

import static com.mechanical.Mechanical.MODID;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.mechanical.Mechanical;
import com.mechanical.TestArea;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.Equipment;
import com.mechanical.equipment.Quiver;
import com.mechanical.equipment.RunePouch;
import com.mechanical.people.MagicGoods;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Runes. "rune_second": Rune Thrift, the Runed Core's second slot (gates, switching, scraping, whose ammunition). "runes": the bench's rune pockets (level gate, a finished staff keeps all it has, scrape), old staffs without one,
 * the match numbers, ammunition (pouch before inventory, none left, permanent, creative), the Rune Pouch. "rune_spells": the
 * first four special spells and what they leave behind, and the zone's pulses, end and lost caster. "rune_spells_more": the
 * other eight, each zone's end, Blood Rite's price, and no block, caster or wolf harmed. "rune_brood": Brood Call's spirits. "rune_drops": who carries runes.
 */
@EventBusSubscriber(modid = MODID)
public final class RunesTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("runes", () -> h -> guard(h, RunesTest::runes));
        TEST_FUNCTIONS.register("rune_second", () -> h -> guard(h, RunesTest::second));
        TEST_FUNCTIONS.register("rune_spells", () -> h -> guard(h, RunesTest::spells));
        TEST_FUNCTIONS.register("rune_spells_more", () -> h -> guard(h, RunesTest::moreSpells));
        TEST_FUNCTIONS.register("rune_brood", () -> h -> guard(h, RunesTest::broodCall));
        TEST_FUNCTIONS.register("rune_drops", () -> h -> guard(h, RunesTest::drops));
    }

    /** An exception without a message would crash the test server's own report. */
    private static void guard(GameTestHelper h, Consumer<GameTestHelper> test) {
        try {
            test.accept(h);
        } catch (net.minecraft.gametest.framework.GameTestAssertException e) {
            throw e;
        } catch (RuntimeException e) {
            throw h.assertionException(e + " at " + java.util.Arrays.toString(java.util.Arrays.copyOf(e.getStackTrace(), 6)));
        }
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : List.of("runes", "rune_second", "rune_spells", "rune_spells_more", "rune_brood", "rune_drops")) {
            Identifier id = Identifier.fromNamespaceAndPath(MODID, name);
            var env = event.registerEnvironment(id, new TestEnvironmentDefinition.AllOf(List.of()));
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), TestArea.of(env, 40, true)));
        }
    }

    private static Item mod(String name) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(MODID, name));
    }

    private static ItemStack staff(Item gem) {
        Item log = Mechanical.ROUGH_LOGS.get("oak").get();
        return Staffs.make(new StaffStats.Parts(log, log, gem, MagicGoods.ARCANE_DUST.get(), StaffStats.NOVICE_BENCH, 1, 0));
    }

    private static ServerPlayer caster(GameTestHelper h, int level) {
        ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "runes"));
        p.setData(Skills.XP.get(), new HashMap<>(Map.of(Skill.MAGIC.key(), Skills.xpForLevel(level))));
        p.setData(Mana.AWAKENED, true);
        Vec3 stand = h.absoluteVec(new Vec3(8.5, 1, 4.5));
        p.snapTo(stand.x, stand.y, stand.z, 0, 0); // looking south (+z)
        p.setYHeadRot(0); // a new player's head starts turned up to 6 degrees
        return p;
    }

    /** Shift + right-click with full mana and no cooldown left. */
    private static InteractionResult cast(ServerPlayer p, ItemStack staff) {
        for (var rune : MagicGoods.RUNES) p.getCooldowns().removeCooldown(rune.getId());
        Mana.set(p, Mana.max(p));
        p.setItemInHand(InteractionHand.MAIN_HAND, staff);
        p.setShiftKeyDown(true);
        InteractionResult result = staff.use(p.level(), p, InteractionHand.MAIN_HAND);
        p.setShiftKeyDown(false);
        return result;
    }

    private static int magicXp(ServerPlayer p) {
        return Skills.xp(p, Skill.MAGIC);
    }

    private static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type, double x, double z) {
        T mob = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
        mob.addTag("mechanical.undead"); // no Undead traits: plain vanilla stats
        Vec3 at = h.absoluteVec(new Vec3(x, 1, z));
        mob.snapTo(at.x, at.y, at.z, 180, 0);
        mob.setNoAi(true);
        h.getLevel().addFreshEntity(mob);
        return mob;
    }

    private static void runes(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Item flame = MagicGoods.RUNE_OF_FLAME.get(), frost = MagicGoods.RUNE_OF_FROST.get(), ward = MagicGoods.RUNE_OF_WARD.get();
        h.assertTrue(MagicGoods.RUNES.stream().allMatch(r -> Runes.of(r.get()) != null) && Runes.all().size() == MagicGoods.RUNES.size(), "every rune item holds a spell");

        // ---- the bench: a finished staff + rune, from Magic 10
        ServerPlayer novice = caster(h, 9), p = caster(h, 10);
        StaffBenchMenu locked = new StaffBenchMenu(1, novice.getInventory(), ContainerLevelAccess.NULL, StaffStats.NOVICE_BENCH, null);
        h.assertTrue(!locked.getSlot(StaffBenchMenu.RUNE).mayPlace(new ItemStack(flame)), "Magic 9: the rune pocket is locked");
        locked.getSlot(StaffBenchMenu.STAFF).set(staff(mod("ruby")));
        locked.getSlot(StaffBenchMenu.RUNE).set(new ItemStack(flame)); // past the pocket: the result is checked too
        h.assertTrue(!locked.getSlot(StaffBenchMenu.RESULT).hasItem(), "Magic 9: nothing to take");

        StaffBenchMenu menu = new StaffBenchMenu(1, p.getInventory(), ContainerLevelAccess.NULL, StaffStats.NOVICE_BENCH, null);
        h.assertTrue(menu.getSlot(StaffBenchMenu.RUNE).mayPlace(new ItemStack(flame)) && !menu.getSlot(StaffBenchMenu.RUNE).mayPlace(new ItemStack(MagicGoods.ARCANE_DUST.get()))
                && !menu.getSlot(StaffBenchMenu.STAFF).mayPlace(new ItemStack(net.minecraft.world.item.Items.STICK)), "the pockets take runes and staffs only");
        ItemStack old = staff(mod("ruby"));
        old.setDamageValue(37);
        old.set(DataComponents.CUSTOM_NAME, Component.literal("Old Faithful"));
        old.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING), 2);
        ItemStack before = old.copy();
        menu.getSlot(StaffBenchMenu.STAFF).set(old);
        h.assertTrue(!menu.getSlot(StaffBenchMenu.RESULT).hasItem(), "a staff alone makes nothing");
        menu.getSlot(StaffBenchMenu.RUNE).set(new ItemStack(flame, 3));
        int xp = magicXp(p);
        h.assertTrue(!menu.quickMoveStack(p, StaffBenchMenu.RESULT).isEmpty(), "shift-click takes the inscribed staff");
        ItemStack inscribed = ItemStack.EMPTY;
        for (int i = 0; i < 36; i++) if (p.getInventory().getItem(i).has(Staffs.STAFF_PARTS.get())) inscribed = p.getInventory().getItem(i);
        h.assertTrue(Runes.on(inscribed) != null && Runes.on(inscribed).rune() == flame && !Runes.on(inscribed).permanent(), "a Novice bench's Rune of Flame: " + Runes.on(inscribed));
        h.assertTrue(!menu.getSlot(StaffBenchMenu.STAFF).hasItem() && menu.getSlot(StaffBenchMenu.RUNE).getItem().getCount() == 2, "the staff and one rune are used");
        h.assertTrue(magicXp(p) - xp == Runes.INSCRIBE_XP, "inscribing pays " + Runes.INSCRIBE_XP + " XP: " + (magicXp(p) - xp));
        ItemStack bare = inscribed.copy();
        bare.remove(Runes.STAFF_RUNES.get());
        h.assertTrue(ItemStack.isSameItemSameComponents(bare, before), "parts, wear, name and enchantment are kept: " + inscribed.getComponentsPatch());

        // a second rune only after scraping; scraping gives nothing back and leaves the staff as it was
        menu.getSlot(StaffBenchMenu.STAFF).set(inscribed.copy());
        h.assertTrue(!menu.getSlot(StaffBenchMenu.RESULT).hasItem(), "an inscribed staff takes no second rune");
        h.assertTrue(menu.clickMenuButton(p, StaffBenchMenu.SCRAPE), "scraped");
        h.assertTrue(ItemStack.isSameItemSameComponents(menu.getSlot(StaffBenchMenu.STAFF).getItem(), before) && menu.getSlot(StaffBenchMenu.RUNE).getItem().getCount() == 2,
                "the rune is gone, the staff as before");
        h.assertTrue(menu.getSlot(StaffBenchMenu.RESULT).hasItem() && !menu.clickMenuButton(p, StaffBenchMenu.SCRAPE), "now it can be inscribed, and there is nothing to scrape");
        menu.getSlot(StaffBenchMenu.STAFF).set(ItemStack.EMPTY);

        // a new staff with a rune, at the Arcane bench
        StaffBenchMenu arcane = new StaffBenchMenu(1, p.getInventory(), ContainerLevelAccess.NULL, StaffStats.ARCANE_BENCH, null);
        Item log = Mechanical.ROUGH_LOGS.get("oak").get();
        arcane.getSlot(StaffBenchMenu.RUNE).set(new ItemStack(ward));
        arcane.getSlot(StaffBenchMenu.GEM).set(new ItemStack(mod("ruby")));
        arcane.getSlot(StaffBenchMenu.DUST).set(new ItemStack(MagicGoods.ARCANE_DUST.get()));
        arcane.getSlot(StaffBenchMenu.LOG1).set(new ItemStack(log));
        h.assertTrue(!arcane.getSlot(StaffBenchMenu.RESULT).hasItem(), "all four parts are still needed");
        arcane.getSlot(StaffBenchMenu.LOG2).set(new ItemStack(log));
        Runes.Inscription on = Runes.on(arcane.getSlot(StaffBenchMenu.RESULT).getItem());
        h.assertTrue(on != null && on.rune() == ward && on.permanent(), "the Arcane bench's is permanent: " + on);

        // ---- saved staffs: one from before runes loads, an inscribed one comes back the same
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        for (ItemStack stack : List.of(before, inscribed)) {
            var saved = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
            h.assertTrue(saved.toString().contains("staff_runes") == (stack == inscribed), "only an inscribed staff saves a rune");
            h.assertTrue(ItemStack.isSameItemSameComponents(ItemStack.CODEC.parse(ops, saved).getOrThrow(), stack), "it loads as it was");
        }

        // ---- matching: a ruby (Fire) staff fits Flame, not Frost
        ItemStack fire = staff(mod("ruby"));
        Runes.Rune f = Runes.of(flame), i = Runes.of(frost);
        StaffStats.Stats stats = Spells.stats(p, fire);
        h.assertTrue(Math.abs(Runes.mana(fire, f) - f.spell().mana() * 0.75F) < 1e-4 && Math.abs(Runes.mana(fire, i) - i.spell().mana() * 1.25F) < 1e-4, "mana x0.75 and x1.25");
        h.assertTrue(Math.abs(Runes.power(fire, f, stats) - Spells.multiplier(stats, Element.FIRE) * 1.25F) < 1e-4
                && Math.abs(Runes.power(fire, i, stats) - Spells.multiplier(stats, Element.ICE)) < 1e-4, "power x1.25 only when it fits");

        // ---- the Rune Pouch: runes only, one at a time, pick-ups go in
        ItemStack pouch = new ItemStack(Mechanical.RUNE_POUCH.get());
        h.assertTrue(!RunePouch.insert(p, new ItemStack(flame)), "no pouch worn, nothing goes in");
        h.assertTrue(Equipment.fits(Accessory.HIP, pouch) && Equipment.canWear(p, Accessory.HIP, pouch), "worn at the hip");
        Equipment.of(p).set(Accessory.HIP, pouch);
        h.assertTrue(!Equipment.canWear(p, Accessory.HIP_2, new ItemStack(Mechanical.RUNE_POUCH.get())) && Equipment.canWear(p, Accessory.HIP_2, new ItemStack(Mechanical.QUIVER.get())),
                "one rune pouch, but a quiver beside it");
        ItemStack lying = new ItemStack(flame, 2), dust = new ItemStack(MagicGoods.ARCANE_DUST.get());
        h.assertTrue(Quiver.pickUp(p, lying, s -> false) && lying.isEmpty() && RunePouch.holds(p, flame), "a picked-up rune goes into the pouch");
        h.assertTrue(!RunePouch.insert(p, dust) && dust.getCount() == 1, "dust does not");
        h.assertTrue(!RunePouch.insert(p, inscribed.copy()), "nor a staff");

        // ---- ammunition: the pouch's two, then the inventory's one, then a fizzle that costs nothing
        p.getInventory().clearContent();
        p.getInventory().setItem(20, new ItemStack(flame));
        ItemStack s = Runes.inscribe(staff(mod("ruby")), flame, false);
        for (int left = 2; left > 0; left--) {
            h.assertTrue(cast(p, s) == InteractionResult.SUCCESS, "cast with " + left + " in the pouch");
            h.assertTrue(p.getInventory().getItem(20).getCount() == 1 && RunePouch.holds(p, flame) == (left > 1), "from the pouch first");
        }
        h.assertTrue(Math.abs(Mana.max(p) - Mana.get(p) - f.spell().mana() * 0.75F) < 1e-3, "the cast cost its mana: " + (Mana.max(p) - Mana.get(p)));
        h.assertTrue(s.getDamageValue() == 2, "one wear a cast: " + s.getDamageValue());
        h.assertTrue(cast(p, s) == InteractionResult.SUCCESS && p.getInventory().getItem(20).isEmpty(), "then from the inventory");
        h.assertTrue(cast(p, s) == InteractionResult.FAIL && Mana.get(p) == Mana.max(p) && s.getDamageValue() == 3, "no rune: no mana or wear spent");
        p.getAbilities().instabuild = true;
        h.assertTrue(cast(p, s) == InteractionResult.SUCCESS, "creative needs no rune");
        p.getAbilities().instabuild = false;
        ItemStack permanent = Runes.inscribe(staff(mod("ruby")), flame, true);
        h.assertTrue(cast(p, permanent) == InteractionResult.SUCCESS && Mana.get(p) < Mana.max(p), "permanent: mana alone");

        // its own cooldown, beside the base spell's; no rune or too little mana: nothing happens
        p.setShiftKeyDown(true);
        h.assertTrue(permanent.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.PASS, "the special spell cools down");
        p.setShiftKeyDown(false);
        Mana.set(p, Mana.max(p));
        h.assertTrue(!p.getCooldowns().isOnCooldown(permanent) && permanent.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.SUCCESS, "the base spell does not wait for it");
        h.assertTrue(cast(p, staff(mod("ruby"))) == InteractionResult.PASS && Mana.get(p) == Mana.max(p), "no rune on the staff: nothing");
        p.getCooldowns().removeCooldown(BuiltInRegistries.ITEM.getKey(flame));
        p.getInventory().setItem(20, new ItemStack(flame));
        Mana.set(p, 5);
        p.setItemInHand(InteractionHand.MAIN_HAND, s);
        p.setShiftKeyDown(true);
        h.assertTrue(s.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && Mana.get(p) == 5 && p.getInventory().getItem(20).getCount() == 1, "too little mana: the rune is kept");
        p.setShiftKeyDown(false);
        h.succeed();
    }

    private static void second(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Item flame = MagicGoods.RUNE_OF_FLAME.get(), frost = MagicGoods.RUNE_OF_FROST.get(), ward = MagicGoods.RUNE_OF_WARD.get();
        ItemStack core = new ItemStack(MagicGoods.RUNED_CORE.get());

        // ---- Rune Thrift: 10, 20, 30 % at 30, 60, 90; Novice ammunition only
        var thrift = com.mechanical.skills.SkillPerks.MAGIC_THRIFT;
        h.assertTrue(thrift.valueAt(29) == 0 && thrift.valueAt(30) == 0.10 && thrift.valueAt(60) == 0.20 && thrift.valueAt(90) == 0.30, "thrift's steps");
        for (int lvl : new int[] {29, 90}) {
            ServerPlayer q = caster(h, lvl);
            int used = 0;
            for (int n = 0; n < 300; n++) {
                q.setData(Skills.XP.get(), new HashMap<>(Map.of(Skill.MAGIC.key(), Skills.xpForLevel(lvl)))); // the casts pay XP: stay at the level
                q.getInventory().setItem(20, new ItemStack(ward));
                cast(q, Runes.inscribe(staff(mod("ruby")), ward, false));
                if (q.getInventory().getItem(20).isEmpty()) used++;
            }
            h.assertTrue(lvl == 29 ? used == 300 : used > 150 && used < 270, "Magic " + lvl + ": " + used + " of 300 runes used");
        }

        // ---- the gate: Magic 75, the Arcane bench, an unopened staff
        ServerPlayer low = caster(h, 74), p = caster(h, 75);
        StaffBenchMenu lowMenu = new StaffBenchMenu(1, low.getInventory(), ContainerLevelAccess.NULL, StaffStats.ARCANE_BENCH, null);
        StaffBenchMenu novice = new StaffBenchMenu(1, p.getInventory(), ContainerLevelAccess.NULL, StaffStats.NOVICE_BENCH, null);
        StaffBenchMenu menu = new StaffBenchMenu(1, p.getInventory(), ContainerLevelAccess.NULL, StaffStats.ARCANE_BENCH, null);
        ItemStack one = Runes.inscribe(staff(mod("ruby")), flame, false);
        for (StaffBenchMenu m : List.of(lowMenu, novice)) {
            h.assertTrue(!m.getSlot(StaffBenchMenu.RUNE).mayPlace(core), "no core at Magic 74, nor at the Novice bench");
            m.getSlot(StaffBenchMenu.STAFF).set(one.copy());
            m.getSlot(StaffBenchMenu.RUNE).set(core.copy()); // past the pocket
            h.assertTrue(!m.getSlot(StaffBenchMenu.RESULT).hasItem(), "and nothing to take");
            m.getSlot(StaffBenchMenu.STAFF).set(ItemStack.EMPTY);
        }
        // a new staff with a core that cannot go on it: the staff is made, the core stays
        Item log = Mechanical.ROUGH_LOGS.get("oak").get();
        int slot = 0;
        for (Item part : List.of(mod("ruby"), MagicGoods.ARCANE_DUST.get(), log, log)) novice.getSlot(slot++).set(new ItemStack(part));
        h.assertTrue(!novice.quickMoveStack(p, StaffBenchMenu.RESULT).isEmpty() && Runes.isCore(novice.getSlot(StaffBenchMenu.RUNE).getItem()), "an unused core is not consumed");
        p.getInventory().clearContent();

        // ---- opening it, then the second rune (permanent here, the first one stays a Novice bench's)
        h.assertTrue(menu.getSlot(StaffBenchMenu.RUNE).mayPlace(core), "Magic 75: the Arcane bench takes a core");
        ItemStack two = work(h, menu, p, one, core.copy());
        h.assertTrue(Runes.twoSlots(two) && !Runes.canSwitch(two) && Runes.on(two).rune() == flame && !menu.getSlot(StaffBenchMenu.RUNE).hasItem(), "a second slot, the core consumed");
        menu.getSlot(StaffBenchMenu.STAFF).set(two.copy());
        for (ItemStack no : List.of(core, new ItemStack(flame))) {
            menu.getSlot(StaffBenchMenu.RUNE).set(no.copy());
            h.assertTrue(!menu.getSlot(StaffBenchMenu.RESULT).hasItem(), "no second core, nor the same rune twice");
        }
        two = work(h, menu, p, two, new ItemStack(frost));
        h.assertTrue(Runes.canSwitch(two) && Runes.on(two).rune() == frost && Runes.on(two).permanent() && Runes.runes(two).getFirst().rune() == flame && !Runes.runes(two).getFirst().permanent(),
                "two runes, the new one active: " + Runes.runes(two));
        menu.getSlot(StaffBenchMenu.STAFF).set(two.copy());
        menu.getSlot(StaffBenchMenu.RUNE).set(new ItemStack(ward));
        h.assertTrue(!menu.getSlot(StaffBenchMenu.RESULT).hasItem(), "no third rune");
        menu.getSlot(StaffBenchMenu.RUNE).set(ItemStack.EMPTY);
        menu.getSlot(StaffBenchMenu.STAFF).set(ItemStack.EMPTY);

        // it saves and loads
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        h.assertTrue(ItemStack.isSameItemSameComponents(ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, two).getOrThrow()).getOrThrow(), two), "it loads as it was");

        // ---- switching: the held staff only, and it must have two runes
        p.setItemInHand(InteractionHand.MAIN_HAND, one.copy());
        h.assertTrue(!Runes.switchRune(p), "one rune: nothing to switch");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.STICK));
        p.getInventory().setItem(9, two.copy());
        h.assertTrue(!Runes.switchRune(p) && Runes.on(p.getInventory().getItem(9)).rune() == frost, "not a staff lying in the pack");
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, two);
        h.assertTrue(Runes.look(two).equals("rune_of_frost") && Runes.switchRune(p) && Runes.on(two).rune() == flame && Runes.look(two).equals("rune_of_flame"), "switched, the glyph with it");
        String lines = Staffs.lines(two, 75).stream().map(Component::getString).reduce("", (a, b) -> a + "|" + b);
        h.assertTrue(lines.indexOf("Flame Burst") > 0 && lines.indexOf("Flame Burst") < lines.indexOf("Resting: ") && lines.indexOf("Resting: ") < lines.indexOf("Frost Nova"), "the active rune first: " + lines);

        // the active rune casts, with its own ammunition and cooldown
        p.getInventory().setItem(20, new ItemStack(frost));
        h.assertTrue(cast(p, two) == InteractionResult.FAIL && p.getInventory().getItem(20).getCount() == 1, "Flame needs a Rune of Flame, whatever else is there");
        h.assertTrue(Runes.switchRune(p) && cast(p, two) == InteractionResult.SUCCESS && p.getInventory().getItem(20).getCount() == 1, "Frost is permanent");
        h.assertTrue(p.getCooldowns().isOnCooldown(new ItemStack(frost)) && !p.getCooldowns().isOnCooldown(new ItemStack(flame)), "each has its own cooldown");

        // ---- scraping takes the active one; the slot stays open
        menu.getSlot(StaffBenchMenu.STAFF).set(two.copy());
        h.assertTrue(menu.clickMenuButton(p, StaffBenchMenu.SCRAPE), "scraped");
        ItemStack left = menu.getSlot(StaffBenchMenu.STAFF).getItem();
        h.assertTrue(Runes.runes(left).size() == 1 && Runes.on(left).rune() == flame && Runes.twoSlots(left), "Frost is gone, Flame and the slot are left: " + Runes.runes(left));
        h.assertTrue(menu.clickMenuButton(p, StaffBenchMenu.SCRAPE) && Runes.on(left) == null && Runes.twoSlots(left) && !menu.clickMenuButton(p, StaffBenchMenu.SCRAPE), "then Flame, then nothing");
        menu.getSlot(StaffBenchMenu.RUNE).set(new ItemStack(ward));
        h.assertTrue(Runes.on(menu.getSlot(StaffBenchMenu.RESULT).getItem()).rune() == ward, "and it can be inscribed again");
        h.succeed();
    }

    /** Puts the staff and the rune (or core) in the bench and takes what it makes. */
    private static ItemStack work(GameTestHelper h, StaffBenchMenu menu, ServerPlayer p, ItemStack staff, ItemStack rune) {
        menu.getSlot(StaffBenchMenu.STAFF).set(staff.copy());
        menu.getSlot(StaffBenchMenu.RUNE).set(rune);
        ItemStack out = menu.getSlot(StaffBenchMenu.RESULT).getItem().copy();
        int xp = magicXp(p);
        h.assertTrue(!menu.quickMoveStack(p, StaffBenchMenu.RESULT).isEmpty() && magicXp(p) - xp == Runes.INSCRIBE_XP && !menu.getSlot(StaffBenchMenu.STAFF).hasItem(), "the bench works it, for XP");
        p.getInventory().clearContent();
        return out;
    }

    private static void spells(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = caster(h, 10);
        p.getAbilities().instabuild = true; // runes are tested above

        // ---- Flame Burst: ahead, not behind; not the caster's wolf
        Mob ahead = mob(h, EntityTypes.ZOMBIE, 8.5, 8.5), behind = mob(h, EntityTypes.ZOMBIE, 8.5, 1.5);
        var wolf = mob(h, EntityTypes.WOLF, 9.2, 7.5);
        wolf.tame(p);
        int xp = magicXp(p);
        h.assertTrue(cast(p, Runes.inscribe(staff(mod("ruby")), MagicGoods.RUNE_OF_FLAME.get(), true)) == InteractionResult.SUCCESS, "Flame Burst casts");
        h.assertTrue(ahead.getHealth() < ahead.getMaxHealth() && ahead.isOnFire(), "it burns what is ahead: " + ahead.getHealth());
        h.assertTrue(behind.getHealth() == behind.getMaxHealth() && !behind.isOnFire(), "nothing behind");
        h.assertTrue(wolf.getHealth() == wolf.getMaxHealth() && !wolf.isOnFire(), "nor a tamed wolf");
        h.assertTrue(magicXp(p) - xp == Runes.CAST_XP, "one hit pays " + Runes.CAST_XP + " XP: " + (magicXp(p) - xp));

        // ---- Frost Nova: all round, slows, freezes water; the ice thaws back
        ahead.discard();
        behind.discard();
        BlockPos water = new BlockPos(8, 0, 6);
        for (int x = 6; x <= 10; x++) for (int z = 5; z <= 8; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        h.setBlock(water, Blocks.WATER);
        ahead = mob(h, EntityTypes.ZOMBIE, 8.5, 8);
        behind = mob(h, EntityTypes.ZOMBIE, 8.5, 2);
        Mob far = mob(h, EntityTypes.ZOMBIE, 8.5, 12);
        cast(p, Runes.inscribe(staff(mod("ruby")), MagicGoods.RUNE_OF_FROST.get(), true));
        for (Mob m : List.of(ahead, behind))
            h.assertTrue(m.getHealth() < m.getMaxHealth() && m.hasEffect(MobEffects.SLOWNESS) && m.getTicksFrozen() > 0, "the nova reaches all round");
        h.assertTrue(far.getHealth() == far.getMaxHealth() && wolf.getHealth() == wolf.getMaxHealth() && !wolf.hasEffect(MobEffects.SLOWNESS), "not out of reach, nor the wolf");
        BlockPos ice = h.absolutePos(water);
        h.assertTrue(level.getBlockState(ice).is(RuneSpells.SPELL_FROST.get()) && level.getBlockTicks().hasScheduledTick(ice, RuneSpells.SPELL_FROST.get()), "water freezes, its thaw is set");
        for (int n = 0; n < 4; n++) level.getBlockState(ice).tick(level, ice, level.getRandom());
        h.assertTrue(level.getBlockState(ice).is(Blocks.WATER) && level.getFluidState(ice).isSource(), "and thaws to water: " + level.getBlockState(ice));

        // ---- Dawnflare: the bolt opens into a light that sears the undead alone, places no block and goes out
        behind.discard();
        far.discard();
        ahead.discard(); // a fresh one: the last hit's pause would refuse the next
        ahead = mob(h, EntityTypes.ZOMBIE, 8.5, 8);
        Mob cow = mob(h, EntityTypes.COW, 7, 8);
        BlockPos from = h.absolutePos(new BlockPos(0, 0, 0)), to = h.absolutePos(new BlockPos(16, 8, 16));
        List<net.minecraft.world.level.block.state.BlockState> blocks = BlockPos.betweenClosedStream(from, to).map(level::getBlockState).toList();
        AABB area = new AABB(Vec3.atLowerCornerOf(from), Vec3.atLowerCornerOf(to)).inflate(8);
        xp = magicXp(p);
        cast(p, Runes.inscribe(staff(mod("ruby")), MagicGoods.RUNE_OF_LIGHT.get(), true));
        SpellBolt bolt = level.getEntitiesOfClass(SpellBolt.class, area).getFirst();
        for (int n = 0; n < 40 && !bolt.isRemoved(); n++) bolt.tick();
        h.assertTrue(bolt.isRemoved(), "the bolt lands on the zombie");
        SpellZone flare = level.getEntitiesOfClass(SpellZone.class, area).getFirst();
        h.assertTrue(bolt.isRemoved() && flare.light() == 15, "it hangs as a light");
        flare.tick();
        h.assertTrue(ahead.getHealth() < ahead.getMaxHealth() && cow.getHealth() == cow.getMaxHealth(), "a zombie is seared, a cow is not: " + ahead.getHealth() + " " + cow.getHealth());
        for (int n = 1; n < RuneSpells.FLARE_LIFE; n++) flare.tick();
        h.assertTrue(!flare.isRemoved(), "it lasts 30 s");
        h.assertTrue(magicXp(p) - xp == Runes.CAST_XP, "paid once: " + (magicXp(p) - xp));
        flare.tick();
        h.assertTrue(flare.isRemoved() && BlockPos.betweenClosedStream(from, to).map(level::getBlockState).toList().equals(blocks), "then it goes out, and no block was changed");

        // ---- Warding: takes damage until it is worn down, gone after 6 s
        xp = magicXp(p);
        cast(p, Runes.inscribe(staff(mod("ruby")), MagicGoods.RUNE_OF_WARD.get(), true));
        float shield = p.getData(RuneSpells.WARDED).left();
        h.assertTrue(shield >= RuneSpells.WARDING.damage() && p.getData(RuneSpells.WARDED).until() == level.getGameTime() + RuneSpells.WARD_TICKS, "a shield for 6 s: " + shield);
        h.assertTrue(magicXp(p) - xp == Runes.CAST_XP, "a Warding cast pays its XP");
        h.assertTrue(RuneSpells.absorb(p, 3) == 0 && Math.abs(p.getData(RuneSpells.WARDED).left() - (shield - 3)) < 1e-4, "it takes 3");
        h.assertTrue(Math.abs(RuneSpells.absorb(p, shield) - 3) < 1e-4 && RuneSpells.absorb(p, 5) == 5, "what is left of it, then nothing");
        p.setData(RuneSpells.WARDED, new RuneSpells.Ward(8, level.getGameTime()));
        h.assertTrue(RuneSpells.absorb(p, 5) == 5, "an old shield takes nothing");

        // ---- a zone: pulses, spares the caster and the wolf, ends; goes at once when its caster is gone; never saved
        ahead.discard();
        ahead = mob(h, EntityTypes.ZOMBIE, 8.5, 8);
        wolf.snapTo(ahead.getX() + 1, ahead.getY(), ahead.getZ());
        int[] pulses = {0};
        SpellZone.KINDS.put("test_zone", new SpellZone.Kind(3, 2, 20, 5, 0, (z, l, e) -> {
            if (e.getType() == EntityTypes.ZOMBIE) pulses[0]++;
            return z.hurt(l, e, z.damage);
        }, z -> {}));
        SpellZone zone = SpellZone.place(level, p, "test_zone", 2, ahead.position());
        p.snapTo(ahead.getX(), ahead.getY(), ahead.getZ() - 1);
        float health = p.getHealth();
        for (int n = 0; n < 20; n++) zone.tick();
        h.assertTrue(pulses[0] == 4 && ahead.getHealth() < ahead.getMaxHealth(), "four pulses in 20 ticks: " + pulses[0]);
        h.assertTrue(p.getHealth() == health && wolf.getHealth() == wolf.getMaxHealth(), "the caster and the wolf are spared");
        zone.tick();
        h.assertTrue(zone.isRemoved(), "its time is up");
        ServerPlayer leaver = caster(h, 10);
        zone = SpellZone.place(level, leaver, "test_zone", 2, ahead.position());
        zone.tick();
        h.assertTrue(!zone.isRemoved(), "it stands while its caster is there");
        leaver.discard();
        zone.tick();
        h.assertTrue(zone.isRemoved() && !SpellZone.TYPE.get().canSerialize(), "gone with its caster, and never saved");
        SpellZone.KINDS.remove("test_zone");
        h.succeed();
    }

    /** Casts the rune's zone at a fresh zombie 4 blocks ahead, hand-ticks it through {@code ticks} and checks that it goes. */
    private static Mob zone(GameTestHelper h, ServerPlayer p, Mob wolf, Item rune, String id, int ticks) {
        ServerLevel level = h.getLevel();
        Mob foe = mob(h, EntityTypes.ZOMBIE, 8.5, 8.5);
        foe.setOnGround(true);
        wolf.snapTo(foe.getX() + 1, foe.getY(), foe.getZ());
        wolf.setOnGround(true);
        ServerPlayer leaver = caster(h, 10);
        SpellZone left = SpellZone.place(level, leaver, id, 0, foe.position().add(0, 20, 0)); // up where nobody is
        left.tick();
        h.assertTrue(!left.isRemoved(), id + " stands while its caster is there");
        leaver.discard();
        left.tick();
        h.assertTrue(left.isRemoved(), id + " goes with its caster");

        int xp = magicXp(p);
        h.assertTrue(cast(p, Runes.inscribe(staff(mod("ruby")), rune, true)) == InteractionResult.SUCCESS, id + " casts");
        SpellZone zone = level.getEntitiesOfClass(SpellZone.class, foe.getBoundingBox().inflate(4)).stream().filter(z -> z.kindId().equals(id)).findFirst()
                .orElseThrow(() -> h.assertionException(id + " opens no zone"));
        h.assertTrue(zone.position().distanceTo(foe.position()) < 0.2, id + " lies under the one looked at");
        zone.tick();
        h.assertTrue(foe.getHealth() < foe.getMaxHealth() && magicXp(p) - xp == Runes.CAST_XP, id + " harms and pays: " + foe.getHealth() + ", " + (magicXp(p) - xp));
        for (int n = 1; n < ticks; n++) zone.tick();
        h.assertTrue(!zone.isRemoved(), id + " stands its time");
        zone.tick();
        h.assertTrue(zone.isRemoved() && magicXp(p) - xp == Runes.CAST_XP, id + " ends, paid once");
        h.assertTrue(wolf.getHealth() == wolf.getMaxHealth() && wolf.getActiveEffects().isEmpty(), id + " spares the wolf: " + wolf.getActiveEffects());
        return foe;
    }

    private static void moreSpells(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = caster(h, 10);
        p.getAbilities().instabuild = true;
        var wolf = mob(h, EntityTypes.WOLF, 9.5, 5.5);
        wolf.tame(p);
        BlockPos from = h.absolutePos(new BlockPos(0, 0, 0)), to = h.absolutePos(new BlockPos(16, 8, 16));
        List<net.minecraft.world.level.block.state.BlockState> blocks = BlockPos.betweenClosedStream(from, to).map(level::getBlockState).toList();
        ItemStack ruby = staff(mod("ruby"));
        Vec3 stand = p.position();

        // ---- Thunderclap: thrown back and stunned, all round
        Mob ahead = mob(h, EntityTypes.ZOMBIE, 8.5, 7.5), behind = mob(h, EntityTypes.ZOMBIE, 8.5, 1.5), far = mob(h, EntityTypes.ZOMBIE, 8.5, 12);
        int xp = magicXp(p);
        cast(p, Runes.inscribe(ruby, MagicGoods.RUNE_OF_STORM.get(), true));
        for (Mob m : List.of(ahead, behind))
            h.assertTrue(m.getHealth() < m.getMaxHealth() && m.hasEffect(MobEffects.SLOWNESS) && m.getEffect(MobEffects.SLOWNESS).getAmplifier() == 9 && m.hasEffect(MobEffects.WEAKNESS), "Thunderclap stuns");
        h.assertTrue(ahead.getDeltaMovement().z > 0.5 && behind.getDeltaMovement().z < -0.5 && ahead.getDeltaMovement().y > 0, "and throws back: " + ahead.getDeltaMovement() + " " + behind.getDeltaMovement());
        h.assertTrue(far.getHealth() == far.getMaxHealth() && wolf.getHealth() == wolf.getMaxHealth() && wolf.getActiveEffects().isEmpty() && wolf.getDeltaMovement().horizontalDistance() < 0.01, "not out of reach, nor the wolf");
        h.assertTrue(magicXp(p) - xp == Runes.CAST_XP, "a nova pays once: " + (magicXp(p) - xp));

        // ---- Veil: blind, the target lost and not found again from afar
        ahead.discard();
        behind.discard();
        ahead = mob(h, EntityTypes.ZOMBIE, 8.5, 8.5);
        Mob cow = mob(h, EntityTypes.COW, 8.5, 12.5), near = mob(h, EntityTypes.COW, 8.5, 9.8);
        ahead.setTarget(cow);
        h.assertTrue(ahead.getTarget() == cow, "it has a target");
        cast(p, Runes.inscribe(ruby, MagicGoods.RUNE_OF_SHADE.get(), true));
        h.assertTrue(ahead.hasEffect(MobEffects.BLINDNESS) && ahead.getHealth() < ahead.getMaxHealth() && ahead.getTarget() == null, "Veil blinds, and the target is lost");
        ahead.setTarget(cow);
        h.assertTrue(ahead.getTarget() == null, "a blind mob finds nobody 4 blocks off");
        ahead.setTarget(near);
        h.assertTrue(ahead.getTarget() == near, "but whoever is beside it");
        h.assertTrue(!wolf.hasEffect(MobEffects.BLINDNESS) && !p.hasEffect(MobEffects.BLINDNESS), "neither wolf nor caster is blinded");
        for (Mob m : List.of(ahead, far, cow, near)) m.discard();

        // ---- Blood Rite: paid in health (4 x1.25, the ruby staff is no Blood staff), no mana; refused when it would kill
        ahead = mob(h, EntityTypes.ZOMBIE, 8.5, 7.5);
        ItemStack blood = Runes.inscribe(ruby, MagicGoods.RUNE_OF_BLOOD.get(), true);
        p.setHealth(20);
        h.assertTrue(cast(p, blood) == InteractionResult.SUCCESS && p.getHealth() == 15 && Mana.get(p) == Mana.max(p), "it costs 5 health: " + p.getHealth());
        h.assertTrue(ahead.getHealth() < ahead.getMaxHealth() - 5 && ahead.hasEffect(MobEffects.WITHER) && wolf.getHealth() == wolf.getMaxHealth(), "it cuts those round: " + ahead.getHealth());
        p.setHealth(5.9F);
        int wear = blood.getDamageValue();
        h.assertTrue(cast(p, blood) == InteractionResult.FAIL && p.getHealth() == 5.9F && blood.getDamageValue() == wear, "refused rather than leave less than " + Spells.BLOOD_HEALTH_LEFT);
        p.setHealth(6);
        h.assertTrue(cast(p, blood) == InteractionResult.SUCCESS && p.getHealth() == 1, "at 6 it leaves 1: " + p.getHealth());
        p.setHealth(20);
        ahead.discard();

        // ---- the zones; what each leaves on the one in it
        Mob foe = zone(h, p, wolf, MagicGoods.RUNE_OF_GALE.get(), "updraft", RuneSpells.UPDRAFT_LIFE);
        h.assertTrue(foe.hasEffect(MobEffects.LEVITATION), "Updraft lifts");
        h.assertTrue(!p.hasEffect(MobEffects.LEVITATION), "not a caster outside it");
        p.snapTo(foe.getX(), foe.getY(), foe.getZ());
        SpellZone draft = SpellZone.place(level, p, "updraft", 1, foe.position());
        p.setShiftKeyDown(true);
        draft.tick();
        h.assertTrue(!p.hasEffect(MobEffects.LEVITATION), "a sneaking caster stays down");
        p.setShiftKeyDown(false);
        for (int n = 0; n < 5; n++) draft.tick();
        h.assertTrue(p.hasEffect(MobEffects.LEVITATION) && p.hasEffect(MobEffects.SLOW_FALLING) && p.getHealth() == p.getMaxHealth(), "the caster rides it, lands softly, unharmed");
        draft.discard();
        p.removeAllEffects();
        p.snapTo(stand.x, stand.y, stand.z, 0, 0);
        p.setYHeadRot(0);
        foe.discard();

        foe = zone(h, p, wolf, MagicGoods.RUNE_OF_STONE.get(), "quake", RuneSpells.QUAKE_LIFE);
        h.assertTrue(foe.hasEffect(MobEffects.SLOWNESS), "Quake slows");
        foe.discard();
        foe = mob(h, EntityTypes.ZOMBIE, 8.5, 8.5);
        foe.setOnGround(false);
        SpellZone quake = SpellZone.place(level, p, "quake", 1, foe.position());
        quake.tick();
        h.assertTrue(foe.getHealth() == foe.getMaxHealth(), "who is in the air is not shaken");
        quake.discard();
        foe.discard();

        foe = zone(h, p, wolf, MagicGoods.RUNE_OF_GROWTH.get(), "bramble_field", RuneSpells.BRAMBLE_LIFE);
        h.assertTrue(foe.hasEffect(MobEffects.SLOWNESS) && foe.getEffect(MobEffects.SLOWNESS).getAmplifier() == 6, "Bramble Field roots");
        foe.discard();
        Mob cowInThorns = mob(h, EntityTypes.COW, 8.5, 8.5); // poison does not bite the undead
        SpellZone thorns = SpellZone.place(level, p, "bramble_field", 1, cowInThorns.position());
        thorns.tick();
        h.assertTrue(cowInThorns.hasEffect(MobEffects.POISON), "and poisons");
        thorns.discard();
        cowInThorns.discard();

        foe = zone(h, p, wolf, MagicGoods.RUNE_OF_GRAVE.get(), "withering_ground", RuneSpells.WITHER_LIFE);
        foe.discard();

        foe = zone(h, p, wolf, MagicGoods.RUNE_OF_MIND.get(), "mind_snare", RuneSpells.SNARE_LIFE);
        h.assertTrue(foe.hasEffect(MobEffects.NAUSEA), "Mind Snare dazes");
        foe.setTarget(p);
        h.assertTrue(foe.getTarget() == null, "the dazed find no target");
        foe.discard();

        h.assertTrue(p.getHealth() == p.getMaxHealth(), "nothing harmed the caster");
        h.assertTrue(BlockPos.betweenClosedStream(from, to).map(level::getBlockState).toList().equals(blocks), "no block was changed");
        h.succeed();
    }

    /** Brood Call: two spirits (three when the rune fits) bite the one looked at and pay once, spare the wolf, are sent away by a new call, and go when their time is up. */
    private static void broodCall(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = caster(h, 10);
        p.getAbilities().instabuild = true;
        var wolf = mob(h, EntityTypes.WOLF, 9.5, 5.5);
        wolf.tame(p);
        Item brood = MagicGoods.RUNE_OF_BROOD.get();
        AABB area = new AABB(p.blockPosition()).inflate(20);
        Mob foe = mob(h, EntityTypes.ZOMBIE, 8.5, 9.5);
        int xp = magicXp(p);
        h.assertTrue(cast(p, Runes.inscribe(staff(mod("ruby")), brood, true)) == InteractionResult.SUCCESS, "Brood Call casts");
        List<BroodSpirit> two = level.getEntitiesOfClass(BroodSpirit.class, area);
        h.assertTrue(two.size() == RuneSpells.BROOD && two.stream().allMatch(s -> s.prey() == foe), "two, after the one looked at: " + two.size());
        cast(p, Runes.inscribe(staff(mod("phantom_eye")), brood, true));
        List<BroodSpirit> three = level.getEntitiesOfClass(BroodSpirit.class, area);
        h.assertTrue(three.size() == RuneSpells.BROOD_MATCH && two.stream().allMatch(BroodSpirit::isRemoved), "three from a Phantom Eye staff, and the first two are gone: " + three.size());
        for (int n = 0; n < 60; n++) run(three);
        h.assertTrue(foe.getHealth() < foe.getMaxHealth() && magicXp(p) - xp == Runes.CAST_XP, "they bite, paid once: " + foe.getHealth() + ", " + (magicXp(p) - xp));
        foe.discard();
        for (int n = 0; n < 60; n++) run(three);
        h.assertTrue(three.stream().allMatch(s -> !s.isRemoved() && s.prey() == null && s.distanceTo(p) < 8), "no prey left: they keep watch over the caster");
        Mob second = mob(h, EntityTypes.SKELETON, 8.5, 11.5); // not a zombie: some lurk (NightDangers) and will not take a target 7 off
        p.setPermanentlyInvulnerable(false); // a FakePlayer is invulnerable, and Mob.setTarget/getTarget drop an invulnerable target
        second.setTarget(p);
        for (int n = 0; n < 110 && second.getHealth() == second.getMaxHealth(); n++) run(three); // a look every 10 ticks, a rest of 25-36, the flight over, a dive
        h.assertTrue(second.getHealth() < second.getMaxHealth(), "a mob that is after the caster is theirs too: " + second.getHealth());
        h.assertTrue(wolf.getHealth() == wolf.getMaxHealth() && p.getHealth() == p.getMaxHealth(), "neither wolf nor caster is bitten");
        for (int n = 0; n < BroodSpirit.LIFE; n++) run(three);
        h.assertTrue(three.stream().allMatch(BroodSpirit::isRemoved), "their time is up");
        second.discard();
        wolf.discard();
        h.succeed();
    }

    /** One tick of each, as the level would do it. */
    private static void run(List<BroodSpirit> spirits) {
        for (BroodSpirit s : spirits) if (!s.isRemoved()) {
            s.tickCount++;
            s.tick();
        }
    }

    private static void drops(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = caster(h, 10);
        for (RuneDrops.Drop d : RuneDrops.DROPS)
            h.assertTrue(BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(d.mob())) && d.chance() > 0 && d.chance() <= 0.15F, "a creature that exists: " + d);
        for (var rune : MagicGoods.RUNES.subList(4, 12)) h.assertTrue(RuneDrops.DROPS.stream().anyMatch(d -> d.rune().get() == rune.get()), "someone carries " + rune.getId());
        AABB area = new AABB(p.blockPosition()).inflate(12);
        Item mind = MagicGoods.RUNE_OF_MIND.get();
        for (boolean player : new boolean[] {false, true}) {
            int found = 0;
            for (int n = 0; n < 200 && found == 0 && (player || n < 40); n++) { // 15 %: 200 without one is 1 in 10^14
                Mob evoker = mob(h, EntityTypes.EVOKER, 8.5, 8.5);
                evoker.hurtServer(level, player ? level.damageSources().playerAttack(p) : level.damageSources().generic(), 1000);
                found = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area, i -> i.getItem().is(mind)).size();
                evoker.discard();
            }
            h.assertTrue(found == (player ? 1 : 0), player ? "an evoker a player kills may drop a Rune of Mind" : "one that dies alone drops none");
        }
        level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, area, e -> !(e instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
        h.succeed();
    }

    private RunesTest() {}
}
