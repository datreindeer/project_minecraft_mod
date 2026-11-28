package com.mechanical;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.wildlife.desert.DesertFauna;
import com.mechanical.wildlife.forestbirds.ForestBirdsFauna;
import com.mechanical.wildlife.savanna.SavannaFauna;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game test for dynamic arrows ({@link ArrowParts}): the stats, what the fletching table makes, and a shot arrow's flight. */
@EventBusSubscriber(modid = MODID)
public final class ArrowPartsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("arrow_parts", () -> ArrowPartsTest::arrowParts);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "arrow_parts"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "arrow_parts"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "arrow_parts")), TestArea.of(env, 40, true)));
    }

    private static void arrowParts(GameTestHelper h) {
        ArrowParts.Stats flint = ArrowParts.stats(new ItemStack(Items.ARROW));
        h.assertTrue(flint.damage() == 2.0 && flint.speed() == 1.0F && flint.gravity() == 1.0F, "a plain arrow is vanilla's: " + flint);
        h.assertTrue(ArrowParts.stats(new ItemStack(ForestBirdsFauna.EAGLE_FLETCHED_ARROW.get())).damage() == 2.75, "an old Eagle-Fletched Arrow keeps 2.75");
        h.assertTrue(ArrowParts.stats(new ItemStack(ForestBirdsFauna.SILENT_ARROW.get())).silent(), "an old Silent Arrow stays silent");

        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        Inventory inventory = p.getInventory();
        var menu = new FletchingMenu(1, inventory, ContainerLevelAccess.NULL);
        inventory.add(new ItemStack(Items.FLINT));
        inventory.add(new ItemStack(Items.BAMBOO));
        inventory.add(new ItemStack(ForestBirdsFauna.OWL_FEATHER.get()));
        menu.clickMenuButton(p, 0); // the chosen Stick and Feather aren't carried: nothing is laid in
        h.assertTrue(menu.getSlot(3).getItem().isEmpty(), "no result without the chosen parts");
        menu.clickMenuButton(p, FletchingMenu.PICK_SHAFT + ArrowParts.shafts().indexOf(Items.BAMBOO));
        menu.clickMenuButton(p, FletchingMenu.PICK_FLETCHING + ArrowParts.fletchings().indexOf(ForestBirdsFauna.OWL_FEATHER.get()));
        ItemStack made = menu.getSlot(3).getItem();
        h.assertTrue(made.is(ForestBirdsFauna.SILENT_ARROW.get()) && made.getCount() == 4 && ArrowParts.build(made).shaft() == Items.BAMBOO,
                "bamboo + owl feather on flint: 4 Silent Arrows on bamboo, got " + made);

        var picky = new FletchingMenu(3, inventory, ContainerLevelAccess.NULL);
        h.assertTrue(picky.getSlot(0).mayPlace(new ItemStack(Items.FLINT)) && !picky.getSlot(0).mayPlace(new ItemStack(Items.DIRT)),
                "the tip pocket takes tips only");
        h.assertTrue(picky.getSlot(1).mayPlace(new ItemStack(Smithing.IRON_TOOL_ROD.get())) && !picky.getSlot(1).mayPlace(new ItemStack(Items.FLINT)),
                "the shaft pocket takes shafts only");
        h.assertTrue(picky.getSlot(2).mayPlace(new ItemStack(SavannaFauna.OSTRICH_FEATHER.get())) && !picky.getSlot(2).mayPlace(new ItemStack(Items.STICK)),
                "the vane pocket takes vanes only");

        var again = new FletchingMenu(2, inventory, ContainerLevelAccess.NULL);
        inventory.clearContent();
        again.getSlot(0).set(new ItemStack(Items.FLINT));
        again.getSlot(1).set(new ItemStack(Items.STICK));
        again.getSlot(2).set(new ItemStack(DesertFauna.CONDOR_FEATHER.get()));
        ItemStack condor = again.getSlot(3).getItem();
        h.assertTrue(condor.getCount() == 6 && ItemStack.isSameItemSameComponents(condor, new ItemStack(ForestBirdsFauna.EAGLE_FLETCHED_ARROW.get())),
                "a condor feather: 6 plain Eagle-Fletched Arrows, got " + condor);

        ItemStack heavy = ArrowParts.apply(new ItemStack(Bronze.BRONZE_ARROW.get()), Mechanical.TOOL_ROD.get(), Items.FEATHER);
        Arrow arrow = (Arrow) ((ArrowItem) heavy.getItem()).createArrow(h.getLevel(), heavy, p, new ItemStack(Items.BOW));
        arrow.setPos(h.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5)));
        arrow.setDeltaMovement(0, 0, 3);
        h.getLevel().addFreshEntity(arrow);
        ArrowParts.Stats stats = ArrowParts.stats(heavy);
        h.assertTrue(stats.gravity() > 1 && Math.abs(arrow.getGravity() - 0.05 * stats.gravity()) < 1.0E-6, "a heavy arrow sinks faster: " + arrow.getGravity());
        h.assertTrue(Math.abs(arrow.getDeltaMovement().z - 3 * stats.speed()) < 1.0E-6 && stats.speed() < 1, "and leaves slower: " + arrow.getDeltaMovement().z);
        h.assertTrue(stats.drop(30) > flint.drop(30), "it drops further at 30 blocks");
        arrow.discard();
        h.succeed();
    }

    private ArrowPartsTest() {}
}
