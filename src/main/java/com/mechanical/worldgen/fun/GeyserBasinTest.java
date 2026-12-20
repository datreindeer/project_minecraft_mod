package com.mechanical.worldgen.fun;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The set pieces stand on level grass with their water held in, and a geyser ride does no harm. */
@EventBusSubscriber(modid = MODID)
public final class GeyserBasinTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("geyser_basin", () -> GeyserBasinTest::run);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "geyser_basin"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "geyser_basin"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "geyser_basin")), TestArea.of(env, 200, true)));
    }

    private static void run(GameTestHelper h) {
        var level = h.getLevel();
        var features = level.registryAccess().lookupOrThrow(Registries.FEATURE);
        BlockPos at = h.absolutePos(new BlockPos(0, 4, 0));
        BlockPos middle = new BlockPos((at.getX() & ~15) + 8, at.getY(), (at.getZ() & ~15) + 8);
        for (GeyserFeatures kind : GeyserFeatures.values()) {
            String name = kind.name().toLowerCase(java.util.Locale.ROOT);
            var feature = features.getValue(Identifier.fromNamespaceAndPath(MODID, name));
            h.assertTrue(feature != null, "no feature " + name);
            for (BlockPos p : BlockPos.betweenClosed(middle.offset(-15, -5, -15), middle.offset(15, 10, 15)))
                level.setBlock(p, (p.getY() < middle.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
            h.assertTrue(feature.place(level, level.getChunkSource().getGenerator(), level.getRandom(), middle), name + " did not place");
            int water = 0, vents = 0;
            for (BlockPos p : BlockPos.betweenClosed(middle.offset(-15, -5, -15), middle.offset(15, 6, 15))) {
                if (level.getBlockState(p).is(GeyserBasin.VENT.get())) vents++;
                if (!level.getBlockState(p).is(Blocks.WATER)) continue;
                water++;
                h.assertTrue(!level.getBlockState(p.below()).isAir(), name + " leaks down at " + p);
                for (Direction side : Direction.Plane.HORIZONTAL)
                    h.assertTrue(!level.getBlockState(p.relative(side)).isAir(), name + " leaks sideways at " + p);
            }
            if (kind == GeyserFeatures.GEYSER_HOT_SPRING || kind == GeyserFeatures.SINTER_TERRACES) h.assertTrue(water >= 20, name + " water " + water);
            if (kind == GeyserFeatures.GEYSER) h.assertTrue(vents == 1, "vents " + vents);
        }

        // a pig on a vent is thrown up and lands unhurt
        BlockPos vent = new BlockPos(2, 1, 2);
        h.setBlock(vent, GeyserBasin.VENT.get());
        var pig = h.spawnWithNoFreeWill(EntityTypes.PIG, vent.above());
        GeyserBasin.erupt(level, h.absolutePos(vent));
        h.assertTrue(pig.getDeltaMovement().y > 1, "not thrown: " + pig.getDeltaMovement());
        float health = pig.getHealth();
        pig.causeFallDamage(30, 1, level.damageSources().fall());
        h.assertTrue(pig.getHealth() == health, "hurt by the geyser fall");
        pig.causeFallDamage(8, 1, level.damageSources().fall());
        h.assertTrue(pig.getHealth() < health, "an ordinary fall must still hurt");
        h.succeed();
    }
}
