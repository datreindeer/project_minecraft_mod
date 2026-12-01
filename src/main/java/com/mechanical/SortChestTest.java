package com.mechanical;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game test for the chest's Sort button (SortChest): stacks merge, nothing is lost, both orders. */
@EventBusSubscriber(modid = MODID)
public final class SortChestTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("sort_chest", () -> SortChestTest::sort);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "sort_chest"), new TestEnvironmentDefinition.AllOf(List.of()));
        Identifier id = Identifier.fromNamespaceAndPath(MODID, "sort_chest");
        event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), TestArea.of(env, 20, true)));
    }

    private static void sort(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        SimpleContainer chest = new SimpleContainer(27);
        chest.setItem(3, new ItemStack(Items.APPLE, 40));
        chest.setItem(9, new ItemStack(Items.STICK, 50));
        chest.setItem(20, new ItemStack(Items.APPLE, 40));
        chest.setItem(26, new ItemStack(Items.BONE, 2));
        player.containerMenu = ChestMenu.threeRows(1, player.getInventory(), chest);
        SortChest.sort(player, new SortChest(1, false));
        expect(h, chest, "64 minecraft:apple, 16 minecraft:apple, 50 minecraft:stick, 2 minecraft:bone");
        SortChest.sort(player, new SortChest(1, true));
        expect(h, chest, "64 minecraft:apple, 16 minecraft:apple, 2 minecraft:bone, 50 minecraft:stick");
        h.succeed();
    }

    private static void expect(GameTestHelper h, SimpleContainer chest, String want) {
        String got = String.join(", ", chest.getItems().stream().filter(s -> !s.isEmpty()).map(s -> s.getCount() + " " + s.getItem()).toList());
        h.assertTrue(got.equals(want), "sorted: " + got);
    }

    private SortChestTest() {}
}
