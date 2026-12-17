package com.mechanical.magic;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.capital.CapitalFurniture;
import com.mechanical.people.MagicGoods;
import com.mechanical.people.Wizards;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game test for the Gem Cutter's benches: the chance maths, the roll, the tiers, the magic chisel, the Order's lock, click safety. */
@EventBusSubscriber(modid = MODID)
public final class GemCutterTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("gem_cutters", () -> GemCutterTest::benches);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "gem_cutters"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "gem_cutters"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "gem_cutters")), TestArea.of(env, 40, true)));
    }

    private static Item item(String name) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(MODID, name));
    }

    private static void near(GameTestHelper h, double got, double want, String what) {
        h.assertTrue(Math.abs(got - want) < 1e-9, what + ": want " + want + ", got " + got);
    }

    private static int count(Inventory inv, Item item) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
        return n;
    }

    private static void setLevel(ServerPlayer p, int level) {
        p.setData(Skills.XP.get(), java.util.Map.of(Skill.MAGIC.key(), Skills.xpForLevel(level)));
    }

    private static void benches(GameTestHelper h) {
        Item arcane = MagicGoods.ARCANE_DUST.get(), superior = MagicGoods.SUPERIOR_ARCANE_DUST.get();

        // the chance: tier x dust; Novice half and blind to MAGIC; Arcane + level/4 points, at most 90
        near(h, GemCutting.chance(1, 0.8, true, 0), 40, "tier 1 Arcane dust, level 0");
        near(h, GemCutting.chance(2, 1.2, true, 40), 35 * 1.2 + 10, "tier 2 Superior, level 40");
        near(h, GemCutting.chance(4, 0.8, true, 100), 8 + 25, "tier 4 Arcane dust, level 100");
        near(h, GemCutting.chance(1, 2.0, true, 100), 90, "capped at 90");
        near(h, GemCutting.chance(1, 0.8, false, 100), 20, "Novice tier 1: half of 40, level not counted");
        near(h, GemCutting.chance(2, 1.2, false, 0), 21, "Novice tier 2 Superior: half of 42");

        // what each job is
        GemCutting.Job topaz = GemCutting.job(false, item("topaz"), arcane, 0);
        h.assertTrue(topaz != null && topaz.out() == item("flawless_topaz") && topaz.kind() == GemCutting.Kind.FLAWLESS, "a Topaz goes to Flawless Topaz");
        h.assertTrue(GemCutting.job(false, item("sapphire"), arcane, 0) == null && GemCutting.job(false, item("ruby"), arcane, 0) == null,
                "the Novice bench does nothing for tier 3 and 4");
        h.assertTrue(GemCutting.job(true, item("ruby"), arcane, 0) != null, "the Arcane bench does tier 4");
        h.assertTrue(GemCutting.job(false, item("flawless_topaz"), arcane, 0) == null && GemCutting.job(false, item("topaz"), net.minecraft.world.item.Items.DIRT, 0) == null,
                "a Flawless gem or no dust: nothing");
        h.assertTrue(GemCutting.job(false, item("rough_bleedstone"), arcane, 99) == null && GemCutting.job(false, item("bleedstone"), arcane, 99) == null,
                "the Novice bench never touches magic gems");
        for (String[] pair : new String[][] {{"rough_bleedstone", "bleedstone"}, {"rough_duskglass", "duskglass"}, {"rough_grave_onyx", "grave_onyx"},
                {"rough_eyestone", "eyestone"}, {"uncut_seers_eye", "seers_eye"}}) {
            GemCutting.Job cut = GemCutting.job(true, item(pair[0]), arcane, 0);
            h.assertTrue(cut != null && cut.out() == item(pair[1]) && cut.chance() == 100 && cut.needs() == 25, pair[0] + " is cut to " + pair[1] + ", sure, Magic 25");
        }
        h.assertTrue(StaffStats.flawlessOf(item("seers_eye")) == null && GemCutting.job(true, item("emberheart"), arcane, 0) == null,
                "a Wizard stone has no Flawless form");
        GemCutting.Job flawlessMagic = GemCutting.job(true, item("bleedstone"), superior, 40);
        h.assertTrue(flawlessMagic != null && flawlessMagic.out() == item("flawless_bleedstone"), "a cut Bleedstone goes to Flawless at the Arcane bench");
        near(h, flawlessMagic.chance(), 12 + 10, "its chance: tier 4 x 1.2 + 10");

        // the magic gems in staffs (tier 4 x1.25), the elements
        for (String name : List.of("bleedstone", "duskglass", "grave_onyx", "eyestone", "seers_eye", "emberheart", "dawnstone", "nightglass", "starfall_shard", "phantom_eye"))
            h.assertTrue(StaffStats.row(item(name)) != null && StaffStats.row(item(name)).magic() && StaffStats.gem(item(name)) == null, name + " has a magic row");
        h.assertTrue(StaffStats.magicGem(item("duskglass")) == Element.SHADOW && StaffStats.row(item("duskglass")).second() == Element.RIFT
                && StaffStats.magicGem(item("bleedstone")) == Element.RIFT && StaffStats.row(item("bleedstone")).second() == Element.BLOOD
                && StaffStats.magicGem(item("grave_onyx")) == Element.SOUL && StaffStats.magicGem(item("nightglass")) == Element.MOON && StaffStats.magicGem(item("phantom_eye")) == Element.WIND, "elements");
        near(h, StaffStats.base(StaffStats.row(item("bleedstone")))[0], 7 * 1.25, "a magic gem's power is tier 4 x1.25");
        Item oak = com.mechanical.Mechanical.ROUGH_LOGS.get("oak").get();
        StaffStats.Stats shadow = StaffStats.of(new StaffStats.Parts(oak, oak, item("duskglass"), arcane, StaffStats.ARCANE_BENCH, 1, 0), 1);
        h.assertTrue(shadow.affinities().containsKey(Element.SHADOW) && shadow.locked().isEmpty(), "a Duskglass staff's Shadow counts below Magic 50");
        StaffStats.Stats rift = StaffStats.of(new StaffStats.Parts(oak, oak, item("bleedstone"), arcane, StaffStats.ARCANE_BENCH, 1, 0), 1);
        h.assertTrue(rift.locked().get(Element.RIFT) == 50 && !rift.affinities().containsKey(Element.RIFT), "a Bleedstone staff's Rift is locked until Magic 50: " + rift);

        // the benches
        ServerPlayer sp = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(h.getLevel()); // no connection: the XP packet is skipped
        Inventory inv = sp.getInventory();
        GemCutterMenu novice = new GemCutterMenu(1, inv, ContainerLevelAccess.NULL, false, null);
        h.assertTrue(novice.getSlot(GemCutterMenu.GEM).mayPlace(new ItemStack(item("topaz"))) && !novice.getSlot(GemCutterMenu.GEM).mayPlace(new ItemStack(item("rough_bleedstone")))
                && !novice.getSlot(GemCutterMenu.RUNE).mayPlace(new ItemStack(MagicGoods.RUNE_OF_FLAME.get())) && !novice.getSlot(GemCutterMenu.DUST).mayPlace(new ItemStack(item("topaz"))),
                "the Novice bench's pockets: gems and dust only, no magic rough, no runes");
        setLevel(sp, 60);
        novice.getSlot(GemCutterMenu.GEM).set(new ItemStack(item("topaz"), 1));
        novice.getSlot(GemCutterMenu.DUST).set(new ItemStack(arcane, 2));
        h.assertTrue(novice.getSlot(GemCutterMenu.RESULT).getItem().is(item("flawless_topaz")), "the result shows the Flawless Topaz");
        near(h, novice.job(Skills.level(sp, Skill.MAGIC)).chance(), 14, "35% x 0.8, halved, MAGIC 60 not counted");
        int xp = Skills.xp(sp, Skill.MAGIC);
        novice.cut(sp, 14.5); // a failure: the dust goes, the gem stays
        h.assertTrue(novice.getSlot(GemCutterMenu.GEM).getItem().is(item("topaz")) && novice.getSlot(GemCutterMenu.DUST).getItem().getCount() == 1
                && count(inv, item("flawless_topaz")) == 0, "a failed cut loses one dust only");
        h.assertTrue(Skills.xp(sp, Skill.MAGIC) - xp == 10, "failure pays 10 XP, got " + (Skills.xp(sp, Skill.MAGIC) - xp));
        xp = Skills.xp(sp, Skill.MAGIC);
        novice.cut(sp, 13.9); // a success
        h.assertTrue(!novice.getSlot(GemCutterMenu.GEM).hasItem() && !novice.getSlot(GemCutterMenu.DUST).hasItem() && count(inv, item("flawless_topaz")) == 1,
                "a successful cut spends gem and dust and gives the Flawless gem");
        h.assertTrue(Skills.xp(sp, Skill.MAGIC) - xp == 40, "success pays 40 XP, got " + (Skills.xp(sp, Skill.MAGIC) - xp));
        h.assertTrue(!novice.getSlot(GemCutterMenu.RESULT).hasItem(), "nothing left to show");

        // clicks: the result pocket never lends its stack, shift-click works it once, nothing is made from nothing
        novice.getSlot(GemCutterMenu.GEM).set(new ItemStack(item("topaz"), 3));
        novice.getSlot(GemCutterMenu.DUST).set(new ItemStack(arcane, 3));
        int before = count(inv, item("flawless_topaz"));
        novice.clicked(GemCutterMenu.RESULT, 0, ContainerInput.PICKUP, sp); // one cut: a roll, never the stack itself
        h.assertTrue(novice.getCarried().isEmpty() && novice.quickMoveStack(sp, GemCutterMenu.RESULT).isEmpty(), "the result pocket never hands out its stack");
        novice.clicked(GemCutterMenu.RESULT, 0, ContainerInput.QUICK_MOVE, sp); // another
        int topazLeft = novice.getSlot(GemCutterMenu.GEM).getItem().getCount(), made = count(inv, item("flawless_topaz")) - before;
        h.assertTrue(topazLeft + made == 3 && made <= 2 && novice.getSlot(GemCutterMenu.DUST).getItem().getCount() == 1,
                "two clicks: two dust spent, gems conserved (cut + left = 3): " + topazLeft + " " + made);
        novice.clicked(GemCutterMenu.RESULT, 0, ContainerInput.CLONE, sp);
        novice.clicked(GemCutterMenu.RESULT, 1, ContainerInput.THROW, sp);
        h.assertTrue(novice.getSlot(GemCutterMenu.DUST).getItem().getCount() == 1 && novice.getSlot(GemCutterMenu.GEM).getItem().getCount() == topazLeft
                && count(inv, item("flawless_topaz")) - before == made, "clone and throw do nothing");

        // the Castle Arcane Gem Bench: the Order's
        var state = CapitalFurniture.of("arcane_gem_bench", Direction.NORTH, 0);
        var pos = h.absolutePos(BlockPos.ZERO);
        h.assertTrue(Staffs.castleMenu(Staffs.GEM_BENCH, state, h.getLevel(), pos, sp) == null, "a non-member is refused at the castle gem bench");
        sp.setData(Wizards.MAGE_GUILD, true);
        var provider = Staffs.castleMenu(Staffs.GEM_BENCH, state, h.getLevel(), pos, sp);
        h.assertTrue(provider != null && provider.createMenu(2, inv, sp) instanceof GemCutterMenu m && m.arcane(), "a member gets the Arcane gem menu");

        // the magic chisel: Magic 25, never fails, 60 XP
        GemCutterMenu order = new GemCutterMenu(3, inv, ContainerLevelAccess.NULL, true, null);
        h.assertTrue(order.getSlot(GemCutterMenu.GEM).mayPlace(new ItemStack(item("rough_duskglass"))) && order.getSlot(GemCutterMenu.GEM).mayPlace(new ItemStack(MagicGoods.UNCUT_SEERS_EYE.get())),
                "the Arcane bench takes rough magic gems");
        setLevel(sp, 24);
        order.getSlot(GemCutterMenu.GEM).set(new ItemStack(item("rough_duskglass")));
        order.getSlot(GemCutterMenu.DUST).set(new ItemStack(arcane));
        h.assertTrue(!order.getSlot(GemCutterMenu.RESULT).hasItem(), "Magic 24: no result");
        xp = Skills.xp(sp, Skill.MAGIC);
        order.cut(sp, 0);
        h.assertTrue(order.getSlot(GemCutterMenu.GEM).hasItem() && order.getSlot(GemCutterMenu.DUST).hasItem() && Skills.xp(sp, Skill.MAGIC) == xp && count(inv, item("duskglass")) == 0,
                "Magic 24 cuts nothing and spends nothing");
        setLevel(sp, 25);
        order.slotsChanged(order.getSlot(GemCutterMenu.GEM).container);
        h.assertTrue(order.getSlot(GemCutterMenu.RESULT).getItem().is(item("duskglass")), "Magic 25 shows the Duskglass");
        xp = Skills.xp(sp, Skill.MAGIC);
        order.cut(sp, 99.99);
        h.assertTrue(count(inv, item("duskglass")) == 1 && !order.getSlot(GemCutterMenu.GEM).hasItem() && !order.getSlot(GemCutterMenu.DUST).hasItem(), "the cut always succeeds");
        h.assertTrue(Skills.xp(sp, Skill.MAGIC) - xp == 60, "a magic cut pays 60 XP, got " + (Skills.xp(sp, Skill.MAGIC) - xp));

        // a cut Bleedstone to Flawless on the Arcane bench: level bonus in the chance
        setLevel(sp, 40);
        order.getSlot(GemCutterMenu.GEM).set(new ItemStack(item("bleedstone")));
        order.getSlot(GemCutterMenu.DUST).set(new ItemStack(arcane));
        near(h, order.job(40).chance(), 8 + 10, "Arcane: 10% x 0.8 + 40/4");

        // the staff benches: magic gems fit the Arcane one only
        StaffBenchMenu arcaneStaff = new StaffBenchMenu(4, inv, ContainerLevelAccess.NULL, StaffStats.ARCANE_BENCH, null);
        StaffBenchMenu noviceStaff = new StaffBenchMenu(5, inv, ContainerLevelAccess.NULL, StaffStats.NOVICE_BENCH, null);
        for (String name : List.of("bleedstone", "flawless_bleedstone", "duskglass", "grave_onyx", "eyestone", "seers_eye", "emberheart", "dawnstone", "nightglass", "starfall_shard", "phantom_eye")) {
            h.assertTrue(arcaneStaff.getSlot(StaffBenchMenu.GEM).mayPlace(new ItemStack(item(name))), "the Arcane staff bench takes " + name);
            h.assertTrue(!noviceStaff.getSlot(StaffBenchMenu.GEM).mayPlace(new ItemStack(item(name))), "the Novice staff bench refuses " + name);
        }
        arcaneStaff.getSlot(StaffBenchMenu.GEM).set(new ItemStack(item("duskglass")));
        arcaneStaff.getSlot(StaffBenchMenu.DUST).set(new ItemStack(arcane));
        arcaneStaff.getSlot(StaffBenchMenu.LOG1).set(new ItemStack(oak));
        arcaneStaff.getSlot(StaffBenchMenu.LOG2).set(new ItemStack(oak));
        ItemStack staff = arcaneStaff.getSlot(StaffBenchMenu.RESULT).getItem();
        h.assertTrue(staff.is(Staffs.MAGE_STAFF.get()) && StaffStats.element(staff.get(Staffs.STAFF_PARTS.get())) == Element.SHADOW, "a Duskglass staff is a Shadow staff");

        // attuning: a cut gem and a rune, Magic 25, at the Arcane bench
        Item frost = MagicGoods.RUNE_OF_FROST.get(), mind = MagicGoods.RUNE_OF_MIND.get(), flame = MagicGoods.RUNE_OF_FLAME.get();
        h.assertTrue(order.getSlot(GemCutterMenu.RUNE).mayPlace(new ItemStack(frost)) && !order.getSlot(GemCutterMenu.RUNE).mayPlace(new ItemStack(arcane)), "the Arcane bench's rune pocket takes runes only");
        for (String no : List.of("bleedstone", "flawless_bleedstone", "duskglass", "seers_eye", "emberheart", "rough_duskglass"))
            h.assertTrue(GemCutting.attune(new ItemStack(item(no)), frost) == null, no + " cannot be attuned");
        h.assertTrue(GemCutting.attune(new ItemStack(item("ruby")), flame) == null && GemCutting.attune(new ItemStack(item("ruby")), arcane) == null && GemCutting.attune(ItemStack.EMPTY, frost) == null,
                "nor a Fire gem to Fire, nor without a rune, nor without a gem");
        for (var slot : List.of(GemCutterMenu.GEM, GemCutterMenu.DUST, GemCutterMenu.RUNE)) order.getSlot(slot).set(ItemStack.EMPTY);
        inv.clearContent();
        setLevel(sp, 24);
        order.getSlot(GemCutterMenu.GEM).set(new ItemStack(item("flawless_ruby"), 2));
        order.getSlot(GemCutterMenu.DUST).set(new ItemStack(arcane));
        order.getSlot(GemCutterMenu.RUNE).set(new ItemStack(frost, 2));
        order.cut(sp, 0);
        h.assertTrue(!order.getSlot(GemCutterMenu.RESULT).hasItem() && order.getSlot(GemCutterMenu.RUNE).getItem().getCount() == 2 && inv.isEmpty(), "Magic 24 attunes nothing");
        setLevel(sp, 25);
        order.slotsChanged(order.getSlot(GemCutterMenu.GEM).container);
        ItemStack shown = order.getSlot(GemCutterMenu.RESULT).getItem();
        h.assertTrue(shown.is(item("flawless_ruby")) && shown.get(Staffs.GEM_ATTUNEMENT.get()) == Element.ICE, "the result shows the Ice ruby: " + shown.getComponentsPatch());
        xp = Skills.xp(sp, Skill.MAGIC);
        order.clicked(GemCutterMenu.RESULT, 0, ContainerInput.PICKUP, sp);
        ItemStack attuned = inv.getItem(0).copy();
        h.assertTrue(attuned.getCount() == 1 && attuned.get(Staffs.GEM_ATTUNEMENT.get()) == Element.ICE && order.getSlot(GemCutterMenu.GEM).getItem().getCount() == 1
                && order.getSlot(GemCutterMenu.RUNE).getItem().getCount() == 1 && order.getSlot(GemCutterMenu.DUST).getItem().getCount() == 1, "one gem, one rune, no dust");
        h.assertTrue(Skills.xp(sp, Skill.MAGIC) - xp == GemCutting.XP_ATTUNE, "attuning pays " + GemCutting.XP_ATTUNE + " XP");
        h.assertTrue(GemCutting.attune(attuned, frost) == null && GemCutting.attune(attuned, flame) != null, "attuned to Ice, only another element takes");
        h.assertTrue(StaffTooltips.lines(attuned).size() == StaffTooltips.lines(new ItemStack(item("flawless_ruby"))).size() + 1, "its tooltip says so");

        // a staff of it: Ice in all it does, the rest of the ruby and its second element (Blood) as before
        setLevel(sp, 50);
        var deep = new StaffBenchMenu(6, inv, ContainerLevelAccess.NULL, StaffStats.ARCANE_BENCH, null);
        ItemStack[] staffs = new ItemStack[2];
        for (int i = 0; i < 2; i++) {
            deep.getSlot(StaffBenchMenu.GEM).set(i == 0 ? new ItemStack(item("flawless_ruby")) : attuned.copy());
            deep.getSlot(StaffBenchMenu.DUST).set(new ItemStack(arcane));
            deep.getSlot(StaffBenchMenu.LOG1).set(new ItemStack(oak));
            deep.getSlot(StaffBenchMenu.LOG2).set(new ItemStack(oak));
            staffs[i] = deep.getSlot(StaffBenchMenu.RESULT).getItem().copy();
        }
        StaffStats.Parts plain = staffs[0].get(Staffs.STAFF_PARTS.get()), ice = staffs[1].get(Staffs.STAFF_PARTS.get());
        h.assertTrue(StaffStats.element(plain) == Element.FIRE && StaffStats.element(ice) == Element.ICE && Spells.base(staffs[1]) == BaseSpells.ICE_SHARD && Staffs.look(ice, "element").equals("ice")
                && Staffs.look(ice, "gem").equals(Staffs.look(plain, "gem")) && staffs[1].getHoverName().getString().contains("Ice"), "an Ice staff with a ruby in it: " + staffs[1].getHoverName().getString());
        StaffStats.Stats a = StaffStats.of(plain, 50), b = StaffStats.of(ice, 50);
        h.assertTrue(a.power() == b.power() && a.maxMana() == b.maxMana() && a.cooldown() == b.cooldown() && a.affinities().get(Element.BLOOD).equals(b.affinities().get(Element.BLOOD))
                && a.affinities().get(Element.FIRE).equals(b.affinities().get(Element.ICE)) && !b.affinities().containsKey(Element.FIRE), "only the primary element moved: " + a + " " + b);
        h.assertTrue(GemCutting.attune(attuned, mind) == null && GemCutting.attune(new ItemStack(item("ruby")), mind) == null,
                "a Rune of Mind attunes no gem: Mind staffs need an Eyestone");

        // saved: attuned ones come back, an old gem and an old staff load as they were and save nothing new
        var ops = h.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        for (ItemStack stack : List.of(attuned, staffs[1], staffs[0], new ItemStack(item("ruby")))) {
            var saved = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
            h.assertTrue(saved.toString().contains("attunement") == (stack == attuned || stack == staffs[1]), "only attuned ones say so: " + saved);
            h.assertTrue(ItemStack.isSameItemSameComponents(ItemStack.CODEC.parse(ops, saved).getOrThrow(), stack), "it loads as it was");
        }
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess(), net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
        ItemStack.STREAM_CODEC.encode(buf, staffs[1]);
        h.assertTrue(ItemStack.isSameItemSameComponents(ItemStack.STREAM_CODEC.decode(buf), staffs[1]), "and reaches the client");

        // cut to Flawless afterwards, the gem keeps its attunement
        order.getSlot(GemCutterMenu.RUNE).set(ItemStack.EMPTY);
        ItemStack icy = new ItemStack(item("topaz"));
        icy.set(Staffs.GEM_ATTUNEMENT.get(), Element.ICE);
        order.getSlot(GemCutterMenu.GEM).set(icy);
        inv.clearContent();
        order.cut(sp, 0);
        h.assertTrue(inv.getItem(0).is(item("flawless_topaz")) && inv.getItem(0).get(Staffs.GEM_ATTUNEMENT.get()) == Element.ICE, "a Flawless cut keeps it");
        inv.clearContent();
        h.succeed();
    }

    private GemCutterTest() {}
}
