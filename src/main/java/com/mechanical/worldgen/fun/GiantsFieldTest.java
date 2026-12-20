package com.mechanical.worldgen.fun;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every piece of Giants' Field stands on level grass, and its chest (if it has one) opens with loot and a book. */
@EventBusSubscriber(modid = MODID)
public final class GiantsFieldTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("giants_field", () -> GiantsFieldTest::pieces);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "giants_field"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "giants_field"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "giants_field")), TestArea.of(env, 200, true)));
    }

    private static void pieces(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos c = h.absolutePos(new BlockPos(8, 4, 8));
        for (GiantsField.Kind kind : GiantsField.Kind.values()) {
            for (BlockPos p : BlockPos.betweenClosed(c.offset(-14, -3, -14), c.offset(14, 20, 14)))
                level.setBlock(p, (p.getY() < c.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
            GiantsField.build(kind, level, level.getRandom(), c);
            int made = 0, chests = 0;
            for (BlockPos p : BlockPos.betweenClosed(c.offset(-14, 0, -14), c.offset(14, 18, 14))) {
                var s = level.getBlockState(p);
                if (GiantsField.blocksMade(s)) made++;
                if (level.getBlockEntity(p) instanceof ChestBlockEntity chest) {
                    chests++;
                    chest.unpackLootTable(null);
                    boolean book = false;
                    for (int i = 0; i < chest.getContainerSize(); i++) book |= chest.getItem(i).is(net.minecraft.world.item.Items.WRITTEN_BOOK);
                    h.assertTrue(book, kind + ": a lore book in the chest");
                }
            }
            h.assertTrue(made > 40, kind + " stands: " + made + " blocks");
            h.assertTrue(chests == 1 || kind == GiantsField.Kind.HELMET, kind + " has a chest: " + chests);
        }
        h.succeed();
    }
}
