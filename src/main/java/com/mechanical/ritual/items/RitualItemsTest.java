package com.mechanical.ritual.items;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.GemBench;
import com.mechanical.Smithing;
import com.mechanical.Temperature;
import com.mechanical.TestArea;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.Equipment;
import com.mechanical.tools.ToolStats;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** {@code ritual_items_levels}: a unique's level scales its stats and rarity; {@code ritual_items_cloak}: a worn cloak's effect; {@code ritual_items_crown}: the Crown of the Mound's guards. */
@EventBusSubscriber(modid = MODID)
public final class RitualItemsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final List<String> TESTS = List.of("ritual_items_levels", "ritual_items_cloak", "ritual_items_crown");

    static {
        TEST_FUNCTIONS.register("ritual_items_levels", () -> RitualItemsTest::levels);
        TEST_FUNCTIONS.register("ritual_items_cloak", () -> RitualItemsTest::cloak);
        TEST_FUNCTIONS.register("ritual_items_crown", () -> RitualItemsTest::crown);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ritual_items"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String name : TESTS) {
            Identifier id = Identifier.fromNamespaceAndPath(MODID, name);
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), TestArea.of(env, 100, true)));
        }
    }

    private static void levels(GameTestHelper h) {
        ItemStack one = RitualItems.makeUnique(RitualItems.RIME_EDGE.get(), 1), three = RitualItems.makeUnique(RitualItems.RIME_EDGE.get(), 3),
                five = RitualItems.makeUnique(RitualItems.RIME_EDGE.get(), 5);
        float d1 = ToolStats.of(one).damage(), d3 = ToolStats.of(three).damage(), d5 = ToolStats.of(five).damage();
        h.assertTrue(d1 < d3 && d3 < d5, "damage rises with the level: " + d1 + " " + d3 + " " + d5);
        h.assertTrue(Math.abs(d3 - ToolStats.of(new ItemStack(RitualItems.RIME_EDGE.get())).damage()) < 0.01, "a plain stack is Level III");
        float iron = ToolStats.of(new ItemStack(Items.IRON_SWORD)).damage(), steel = ToolStats.of(new ItemStack(Smithing.STEEL_SWORD.get())).damage();
        h.assertTrue(d3 >= iron && d3 < steel * 1.1F, "Level III is about Iron: " + d3 + " vs " + iron);
        h.assertTrue(d5 >= steel * 1.1F && d5 <= steel * 1.25F, "Level V is about Steel +15%: " + d5 + " vs " + steel);
        h.assertTrue(one.getRarity() == Rarity.EPIC && three.getRarity() == Rarity.EPIC && RitualItems.level(five) == 5, "rarity and level");
        String effect = "Below half health two skeleton guards fight for you for 30 s. Once every 300 s";
        java.util.List<String> wrapped = RitualEffects.wrap(effect);
        h.assertTrue(wrapped.size() > 1 && wrapped.stream().allMatch(l -> l.length() <= 40) && String.join(" ", wrapped).equals(effect), "tooltip lines wrap at 40: " + wrapped);
        h.assertTrue(RitualEffects.rootEvery(RitualItems.makeUnique(RitualItems.ROOTBITE_AXE.get(), 5)) < RitualEffects.rootEvery(new ItemStack(RitualItems.ROOTBITE_AXE.get())),
                "a higher level roots more often");
        ItemStack cloak = RitualItems.makeUnique(RitualItems.HOARFROST_MANTLE.get(), 5);
        h.assertTrue(cloak.getOrDefault(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY)
                .modifiers().stream().anyMatch(e -> Math.abs(e.modifier().amount() - 6) < 0.01), "the Level V mantle has 6 armour");
        h.assertTrue(new ItemStack(RitualItems.RIME_EDGE.get()).is(GemBench.TOOLS) && !new ItemStack(RitualItems.MIRE_CLOAK.get()).is(GemBench.TOOLS),
                "weapons take a gem, cloaks none");
        h.succeed();
    }

    private static void cloak(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(p.addEffect(new MobEffectInstance(MobEffects.POISON, 100)), "poison takes hold without the cloak");
        p.removeAllEffects();
        Equipment.of(p).set(Accessory.CLOAK, new ItemStack(RitualItems.MIRE_CLOAK.get()));
        h.assertTrue(!p.addEffect(new MobEffectInstance(MobEffects.POISON, 100)), "the Mire Cloak keeps poison off");
        h.assertTrue(Temperature.insulation(new ItemStack(RitualItems.HOARFROST_MANTLE.get())) == 0.5F, "the Hoarfrost Mantle halves the cold");
        h.succeed();
    }

    private static void crown(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(new Vec3(8, 2, 8));
        p.snapTo(at.x, at.y, at.z, 0, 0);
        Equipment.of(p).set(Accessory.CHARM, RitualItems.makeUnique(RitualItems.CROWN_OF_THE_MOUND.get(), 3));
        h.assertTrue(!RitualEffects.tryCrown(p, h.getLevel()), "no guards at full health");
        p.setHealth(6);
        h.assertTrue(RitualEffects.tryCrown(p, h.getLevel()), "below half health the guards rise");
        AABB box = new AABB(at, at).inflate(4);
        List<Skeleton> guards = h.getLevel().getEntitiesOfClass(Skeleton.class, box, RitualEffects::isGuard);
        h.assertTrue(guards.size() == 2, "two guards: " + guards.size());
        h.assertTrue(!RitualEffects.tryCrown(p, h.getLevel()), "then the crown rests");
        guards.forEach(Skeleton::discard);
        h.succeed();
    }

    private RitualItemsTest() {}
}
