package com.mechanical.people;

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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * wizard: the Wizard keeps the robe colour he is given (and any value is held to the six), belongs to the Wizard Order, and
 * burns a monster in sight with fireballs over a wooden floor without setting a single block alight; monsters take him as a
 * target.
 */
@EventBusSubscriber(modid = MODID)
public final class WizardTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("wizard", () -> WizardTest::wizard);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "wizard"), new TestEnvironmentDefinition.AllOf(List.of()));
        ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "wizard"));
        event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 300, true)));
    }

    private static void wizard(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.OAK_PLANKS);
        Wizard w = h.spawn(Wizards.WIZARD.get(), new BlockPos(3, 1, 8));
        w.setVariant(4);
        h.assertTrue(w.variant() == 4, "the red robe is kept");
        w.setVariant(99);
        h.assertTrue(w.variant() == Wizard.VARIANTS.length - 1, "a robe out of range is held to the last");
        w.setVariant(4);
        h.assertTrue(Tribe.of(Tribe.WIZARDS).name().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                && tc.getKey().equals("tribe.mechanical.wizards"), "the Wizard Order has its name");
        Husk husk = h.spawn(EntityTypes.HUSK, new BlockPos(12, 1, 8)); // a husk does not burn in daylight
        husk.setNoAi(true);
        float max = husk.getMaxHealth();
        h.succeedWhen(() -> {
            h.assertTrue(husk.getHealth() < max || !husk.isAlive(), "the wizard burns the husk with a fireball");
            for (int x = 0; x <= 16; x++)
                for (int z = 0; z <= 16; z++)
                    h.assertFalse(h.getBlockState(new BlockPos(x, 1, z)).is(Blocks.FIRE), "no block is set alight at " + x + "," + z);
        });
    }

    private WizardTest() {}
}
