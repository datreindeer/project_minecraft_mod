package com.mechanical.magic;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.mechanical.Mechanical;
import com.mechanical.TestArea;
import com.mechanical.capital.CapitalFurniture;
import com.mechanical.people.MagicGoods;
import com.mechanical.people.Wizards;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game test for staffs: the stats sums, mixed woods, the flawless lock, the bench's pockets, dust repair and the Wizard Order lock. */
@EventBusSubscriber(modid = MODID)
public final class StaffTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("staffs", () -> StaffTest::staffs);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "staffs"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "staffs"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "staffs")), TestArea.of(env, 40, true)));
    }

    private static Item item(String name) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(MODID, name));
    }

    private static void near(GameTestHelper h, double got, double want, String what) {
        h.assertTrue(Math.abs(got - want) < 1e-6, what + ": want " + want + ", got " + got);
    }

    /** Every part a staff can be made of maps to a layer that scripts/gen_staff_look.py drew, flat and held, and the item definition selects it. */
    private static void looks(GameTestHelper h) {
        String definition;
        try (var in = StaffTest.class.getResourceAsStream("/assets/mechanical/items/mage_staff.json")) {
            definition = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("no items/mage_staff.json", e);
        }
        List<String> layers = new ArrayList<>();
        Item oak = Mechanical.ROUGH_LOGS.get("oak").get(), ruby = item("ruby"), dust = MagicGoods.ARCANE_DUST.get();
        for (String wood : Mechanical.WOODS) {
            Item log = Mechanical.ROUGH_LOGS.get(wood).get();
            StaffStats.Parts p = new StaffStats.Parts(log, log, ruby, dust, StaffStats.NOVICE_BENCH, 0, 0);
            layers.add("lower_" + Staffs.look(p, "log1"));
            layers.add("upper_" + Staffs.look(p, "log2"));
        }
        for (Element e : Element.values()) layers.add("head_" + e.key());
        for (Item gem : BuiltInRegistries.ITEM) {
            if (StaffStats.gem(gem) == null && StaffStats.magicGem(gem) == null) continue;
            for (int seed = 0; seed < 11; seed++) {
                StaffStats.Parts p = new StaffStats.Parts(oak, oak, gem, dust, StaffStats.NOVICE_BENCH, 0, seed);
                layers.add("stone_" + Staffs.look(p, "gem"));
                layers.add("head_" + Staffs.look(p, "element"));
            }
        }
        for (Item d : List.of(MagicGoods.ARCANE_DUST.get(), MagicGoods.SUPERIOR_ARCANE_DUST.get()))
            layers.add("dust_" + Staffs.look(new StaffStats.Parts(oak, oak, ruby, d, StaffStats.NOVICE_BENCH, 0, 0), "dust"));
        for (String bench : List.of(StaffStats.NOVICE_BENCH, StaffStats.ARCANE_BENCH)) layers.add("bench_" + bench);
        h.assertTrue(layers.contains("stone_flawless_opal_blood") && layers.contains("stone_grave_onyx") && layers.contains("stone_diamond"),
                "opal seconds, magic gems and vanilla gems are looked at");
        for (String rune : Runes.all().keySet()) layers.add("rune_" + rune);
        for (String layer : layers) {
            for (String kind : List.of("icon", "held"))
                h.assertTrue(StaffTest.class.getResource("/assets/mechanical/models/item/staff/" + kind + "/" + layer + ".json") != null,
                        "a " + kind + " model for " + layer);
            h.assertTrue(definition.contains("\"mechanical:item/staff/held/" + layer + "\""), "the item definition selects " + layer);
        }
    }

    private static void staffs(GameTestHelper h) {
        looks(h);
        h.assertTrue(StaffStats.everyWood(), "every one of the 40 woods has a row");
        Item moon = Mechanical.ROUGH_LOGS.get("moonwood").get(), oak = Mechanical.ROUGH_LOGS.get("oak").get();
        Item ruby = item("ruby"), flawlessRuby = item("flawless_ruby"), superior = MagicGoods.SUPERIOR_ARCANE_DUST.get();

        // Moonwood + Moonwood, Cut Ruby (tier 4, leans to power: 7x1.25 power, 40x0.75 mana), Superior Dust, novice bench, crafter level 1:
        // m = 1.2 x (0.5 + 1 x 0.002) = 0.6024
        StaffStats.Parts mm = new StaffStats.Parts(moon, moon, ruby, superior, StaffStats.NOVICE_BENCH, 1, 0);
        StaffStats.Stats s = StaffStats.of(mm, 1);
        near(h, s.power(), (6 + 8.75) * 0.6024, "magic power");       // 8.8854
        near(h, s.maxMana(), (60 + 30) * 0.6024, "max mana");         // 54.216
        near(h, s.regen(), 1.0 * 0.6024, "mana regen");               // 0.6024
        near(h, s.affinities().get(Element.FIRE), 25 * 0.6024, "fire"); // 15.06
        near(h, s.affinities().get(Element.ARCANE), 10 * 0.6024, "arcane"); // 6.024
        h.assertTrue(s.durability() == 274, "durability 350 x 1.2 x 0.652 = 274, got " + s.durability());
        h.assertTrue(s.cooldown() == 0, "no cooldown from moonwood and ruby");
        h.assertTrue(!s.affinities().containsKey(Element.MOON) && s.locked().get(Element.MOON) == 50, "Moon waits for Magic 50: " + s.locked());
        h.assertTrue(StaffStats.element(mm) == Element.FIRE, "a ruby makes a fire staff");

        // two woods average: Moonwood + Oak
        StaffStats.Stats mixed = StaffStats.of(new StaffStats.Parts(moon, oak, ruby, superior, StaffStats.NOVICE_BENCH, 1, 0), 1);
        near(h, mixed.power(), (4 + 8.75) * 0.6024, "mixed power");   // 7.6806
        near(h, mixed.affinities().get(Element.EARTH), 7.5 * 0.6024, "mixed earth");
        h.assertTrue(mixed.durability() == 325, "mixed durability (350+480)/2 x 1.2 x 0.652 = 325, got " + mixed.durability());

        // a flawless gem works as a cut one below Magic 25, its second element (Blood) locked
        StaffStats.Parts fl = new StaffStats.Parts(moon, moon, flawlessRuby, superior, StaffStats.NOVICE_BENCH, 1, 0);
        StaffStats.Stats low = StaffStats.of(fl, 10);
        near(h, low.power(), s.power(), "flawless at level 10 = cut");
        near(h, low.maxMana(), s.maxMana(), "flawless mana at level 10 = cut");
        h.assertTrue(low.locked().get(Element.BLOOD) == 25 && !low.affinities().containsKey(Element.BLOOD) && low.flawlessNeeds() == 25,
                "Blood locked until Magic 25: " + low.locked());
        StaffStats.Stats half = StaffStats.of(fl, 30); // 25-49: level/50 of the extra, second element at half strength
        near(h, half.power(), (6 + 8.75 * 1.3) * 0.6024, "flawless power at level 30");
        near(h, half.affinities().get(Element.BLOOD), 12.5 * 0.5 * 0.6024, "blood at level 30");
        StaffStats.Stats full = StaffStats.of(fl, 50);
        near(h, full.power(), (6 + 8.75 * 1.5) * 0.6024, "flawless power at level 50"); // 11.5209
        near(h, full.affinities().get(Element.BLOOD), 12.5 * 0.6024, "blood at level 50");
        near(h, full.affinities().get(Element.MOON), 15 * 0.6024, "moon counts at level 50");
        h.assertTrue(full.locked().isEmpty() && full.flawlessNeeds() == 0, "nothing locked at 50: " + full.locked());

        // the bench: magic gems and rough gems stay out, all four pockets must be filled
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        StaffBenchMenu menu = new StaffBenchMenu(1, p.getInventory(), ContainerLevelAccess.NULL, StaffStats.NOVICE_BENCH, null);
        for (Item magic : new Item[] {item("flawless_bleedstone"), item("bleedstone"), MagicGoods.SEERS_EYE.get(), item("rough_ruby")})
            h.assertTrue(!menu.getSlot(StaffBenchMenu.GEM).mayPlace(new ItemStack(magic)), "the gem pocket refuses " + magic);
        h.assertTrue(menu.getSlot(StaffBenchMenu.GEM).mayPlace(new ItemStack(flawlessRuby)), "the gem pocket takes a Flawless Ruby");
        h.assertTrue(!menu.getSlot(StaffBenchMenu.LOG1).mayPlace(new ItemStack(net.minecraft.world.item.Items.OAK_LOG)), "a plain log is no rough log");
        menu.getSlot(StaffBenchMenu.GEM).set(new ItemStack(ruby));
        menu.getSlot(StaffBenchMenu.DUST).set(new ItemStack(superior));
        menu.getSlot(StaffBenchMenu.LOG1).set(new ItemStack(moon));
        h.assertTrue(!menu.getSlot(StaffBenchMenu.RESULT).hasItem(), "three of four pockets make nothing");
        menu.getSlot(StaffBenchMenu.LOG2).set(new ItemStack(moon));
        ItemStack staff = menu.getSlot(StaffBenchMenu.RESULT).getItem();
        StaffStats.Parts made = staff.get(Staffs.STAFF_PARTS.get());
        h.assertTrue(staff.is(Staffs.MAGE_STAFF.get()) && mm.equals(new StaffStats.Parts(made.log1(), made.log2(), made.gem(), made.dust(), made.bench(), made.crafterLevel(), 0))
                && staff.getMaxDamage() == 274, "all four make the staff, durability 274: " + made + " " + staff.getMaxDamage());

        // repair: 25% per Arcane Dust, 50% per Superior
        staff = staff.copy();
        staff.setDamageValue(200);
        near(h, repair(staff, MagicGoods.ARCANE_DUST.get(), 1).getDamageValue(), 200 - 69, "one Arcane Dust gives back 25% (69 of 274)");
        near(h, repair(staff, MagicGoods.ARCANE_DUST.get(), 2).getDamageValue(), 200 - 137, "two give back 50%");
        near(h, repair(staff, superior, 1).getDamageValue(), 200 - 137, "one Superior gives back 50%");
        h.assertTrue(repair(staff, superior, 1).get(Staffs.STAFF_PARTS.get()).equals(staff.get(Staffs.STAFF_PARTS.get())), "repair keeps the parts");
        h.assertTrue(StaffRepairRecipe.repaired(input(staff, MagicGoods.ARCANE_DUST.get(), 5)) == null, "five dust is too many");
        ItemStack whole = staff.copy();
        whole.setDamageValue(0);
        h.assertTrue(StaffRepairRecipe.repaired(input(whole, MagicGoods.ARCANE_DUST.get(), 1)) == null,
                "an undamaged staff isn't repaired");

        // ingredient tooltips and rarity
        h.assertTrue(StaffTooltips.lines(moon).size() == 3 && StaffTooltips.lines(ruby).size() == 3 && StaffTooltips.lines(superior).size() == 1
                && StaffTooltips.lines(item("bleedstone")).size() == 2 && StaffTooltips.lines(net.minecraft.world.item.Items.DIRT).isEmpty(),
                "tooltip lines: wood 3, gem 3, dust 1, magic gem 2, dirt none");
        h.assertTrue(StaffTooltips.num(0.3).equals("0.3") && StaffTooltips.num(8.75).equals("8.75") && StaffTooltips.num(60).equals("60"), "numbers print short");
        h.assertTrue(Staffs.rarity(mm) == net.minecraft.world.item.Rarity.UNCOMMON && Staffs.rarity(fl) == net.minecraft.world.item.Rarity.RARE
                && Staffs.rarity(new StaffStats.Parts(oak, oak, ruby, superior, StaffStats.NOVICE_BENCH, 1, 0)) == net.minecraft.world.item.Rarity.COMMON
                && Staffs.rarity(new StaffStats.Parts(moon, oak, flawlessRuby, superior, StaffStats.ARCANE_BENCH, 1, 0)) == net.minecraft.world.item.Rarity.EPIC,
                "rarity: oak novice common, moonwood uncommon, +flawless rare, arcane+moonwood+flawless epic");

        // the castle's Arcane Staff Bench: only for sworn members of the Wizard Order
        var state = CapitalFurniture.of("arcane_staff_bench", Direction.NORTH, 0);
        h.assertTrue(Staffs.castleMenu(Staffs.STAFF_BENCH, state, h.getLevel(), h.absolutePos(net.minecraft.core.BlockPos.ZERO), p) == null,
                "a non-member is refused at the castle staff bench");
        p.setData(Wizards.MAGE_GUILD, true);
        var provider = Staffs.castleMenu(Staffs.STAFF_BENCH, state, h.getLevel(), h.absolutePos(net.minecraft.core.BlockPos.ZERO), p);
        h.assertTrue(provider != null && provider.createMenu(2, p.getInventory(), p) instanceof StaffBenchMenu m && m.arcane(),
                "a member gets the staff menu, Arcane");
        h.succeed();
    }

    private static CraftingInput input(ItemStack staff, Item dust, int dusts) {
        List<ItemStack> grid = new ArrayList<>();
        grid.add(staff.copy());
        for (int i = 0; i < 8; i++) grid.add(i < dusts ? new ItemStack(dust) : ItemStack.EMPTY);
        return CraftingInput.of(3, 3, grid);
    }

    private static ItemStack repair(ItemStack staff, Item dust, int dusts) {
        return StaffRepairRecipe.INSTANCE.assemble(input(staff, dust, dusts));
    }

    private StaffTest() {}
}
