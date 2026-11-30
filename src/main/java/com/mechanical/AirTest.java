package com.mechanical;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.wildlife.coast.CoastFauna;
import com.mechanical.wildlife.coast.OilLampBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game test for Air: the zones, torches/campfire/lamps choking in bad air, a held torch burning out, and fatigue. */
@EventBusSubscriber(modid = MODID)
public final class AirTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "bad_air"));

    static {
        TEST_FUNCTIONS.register("bad_air", () -> AirTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "bad_air"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "bad_air"), new FunctionGameTestInstance(TEST, TestArea.of(env, 40, true)));
    }

    private static void test(GameTestHelper h) {
        BoundingBox box = BoundingBox.fromCorners(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(16, 16, 16)));
        try {
            run(h, box);
        } catch (RuntimeException e) {
            e.printStackTrace();
            throw h.assertionException(e + " at " + java.util.Arrays.toString(java.util.Arrays.copyOf(e.getStackTrace(), 6)));
        } finally {
            Air.force(h.getLevel(), box, null);
        }
    }

    private static BlockState tick(GameTestHelper h, BlockPos rel, BlockState state) {
        h.setBlock(rel, state);
        h.getBlockState(rel).randomTick(h.getLevel(), h.absolutePos(rel), h.getLevel().getRandom());
        return h.getBlockState(rel);
    }

    private static void run(GameTestHelper h, BoundingBox box) {
        ServerLevel level = h.getLevel();
        // 1. the rule by height: good / thin from 0 / bad below -30 / good again below -80
        h.assertTrue(Air.zone(64) == Air.Quality.GOOD && Air.zone(0) == Air.Quality.GOOD && Air.zone(-1) == Air.Quality.THIN
                && Air.zone(-30) == Air.Quality.THIN && Air.zone(-31) == Air.Quality.BAD && Air.zone(-80) == Air.Quality.BAD
                && Air.zone(-81) == Air.Quality.GOOD, "air zones by height");
        h.assertTrue(Air.Quality.THIN.allows(Air.Quality.THIN) && !Air.Quality.THIN.allows(Air.Quality.BAD) && Air.Quality.BAD.allows(Air.Quality.BAD),
                "lamp tolerance");

        Air.force(level, box, Air.Quality.BAD);
        h.assertTrue(Air.quality(level, h.absolutePos(new BlockPos(3, 3, 3))) == Air.Quality.BAD, "forced bad air");
        for (int x = 0; x < 8; x++) h.setBlock(new BlockPos(x, 0, 1), Blocks.STONE);

        // 2. placed torches choke at once on a random tick in bad air
        h.assertTrue(tick(h, new BlockPos(1, 1, 1), Blocks.TORCH.defaultBlockState()).is(Mechanical.UNLIT_TORCH.get()), "torch out in bad air");
        h.assertTrue(tick(h, new BlockPos(2, 1, 1), Blocks.COPPER_TORCH.defaultBlockState()).is(Mechanical.UNLIT_TORCH.get()), "copper torch out in bad air");
        // 3. a campfire goes out cold, an Oil Lamp chokes, the Bronze Lantern burns on
        h.assertTrue(!tick(h, new BlockPos(3, 1, 1), Blocks.CAMPFIRE.defaultBlockState()).getValue(CampfireBlock.LIT), "campfire out in bad air");
        BlockState lamp = CoastFauna.OIL_LAMP.get().defaultBlockState().setValue(OilLampBlock.FUEL, 4).setValue(OilLampBlock.LIT, true);
        h.assertTrue(!tick(h, new BlockPos(4, 1, 1), lamp).getValue(OilLampBlock.LIT), "oil lamp out in bad air");
        BlockState lantern = Bronze.BRONZE_LANTERN.get().defaultBlockState().setValue(OilLampBlock.FUEL, 4).setValue(OilLampBlock.LIT, true);
        h.assertTrue(tick(h, new BlockPos(5, 1, 1), lantern).getValue(OilLampBlock.LIT), "bronze lantern burns in bad air");

        // 4. a held torch: 45 s in bad air, then an Unlit Torch; relit with Flint and Steel in the other hand
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 2, 8))));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TORCH, 5));
        int seconds = Air.TORCH_LIFE / Air.BAD_RATE;
        for (int i = 0; i < seconds - 1; i++) Air.second(player);
        h.assertTrue(player.getMainHandItem().is(Items.TORCH), "held torch still lit after " + (seconds - 1) + " s");
        Air.second(player);
        h.assertTrue(player.getMainHandItem().is(Mechanical.UNLIT_TORCH_ITEM.get()) && player.getMainHandItem().getCount() == 5,
                "held torches out after " + seconds + " s in bad air");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        player.getMainHandItem().use(level, player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.getMainHandItem().is(Items.TORCH) && player.getOffhandItem().getDamageValue() == 1, "relit with Flint and Steel");

        // 5. a held lamp keeps its fuel in the stack; the lantern stays lit in bad air, the oil lamp chokes
        ItemStack oil = new ItemStack(CoastFauna.OIL_LAMP_ITEM.get());
        LampItem.set(oil, 3, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, oil);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        h.assertTrue(LampItem.light(oil) == OilLampBlock.LIGHT, "lit oil lamp shines in the hand");
        Air.second(player);
        h.assertTrue(!LampItem.lit(player.getMainHandItem()) && LampItem.fuel(player.getMainHandItem()) == 3 && LampItem.light(player.getMainHandItem()) == 0,
                "held oil lamp chokes in bad air, keeps its fuel");
        ItemStack bronze = new ItemStack(Bronze.BRONZE_LANTERN_ITEM.get());
        LampItem.set(bronze, 2, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, bronze);
        Air.second(player);
        h.assertTrue(LampItem.lit(player.getMainHandItem()), "held bronze lantern burns in bad air");

        // 6. two minutes of bad air: Mining Fatigue
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        for (int i = 0; i < Air.FATIGUE_AFTER; i++) Air.second(player);
        h.assertTrue(player.hasEffect(MobEffects.MINING_FATIGUE), "Mining Fatigue after " + Air.FATIGUE_AFTER + " s of bad air");
        h.succeed();
    }

    private AirTest() {}
}
