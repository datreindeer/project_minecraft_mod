package com.mechanical.rift;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.Jewelry;
import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** {@code rift_items}: the uniques have recipes, the Rift's gems go into jewellery, a staff strikes what is looked at and wears, the Sunless set wards. */
@EventBusSubscriber(modid = MODID)
public final class RiftItemsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("rift_items", () -> RiftItemsTest::items);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "rift_items"), new TestEnvironmentDefinition.AllOf(List.of()));
        Identifier id = Identifier.fromNamespaceAndPath(MODID, "rift_items");
        event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), TestArea.of(env, 100, true)));
    }

    private static void items(GameTestHelper h) {
        for (String gem : List.of("bleedstone", "duskglass", "grave_onyx", "eyestone"))
            for (String form : List.of("", "flawless_")) {
                ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(MODID, form + gem)));
                h.assertTrue(!stack.isEmpty() && Jewelry.gemOf(stack) != null, form + gem + " can be set in jewellery");
            }

        for (String made : List.of("thirsting_blade", "gaolbreaker", "eyepiercer", "cinder_staff", "chain_staff", "sunless_staff",
                "sunless_hood", "sunless_cuirass", "sunless_greaves", "sunless_sabatons"))
            h.assertTrue(h.getLevel().recipeAccess().byKey(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(MODID, made)))
                    .isPresent(), made + " has a recipe that loads");
        var grid = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, java.util.stream.Stream.of("umbrite_ingot", "acolyte_mask",
                "umbrite_ingot", "wraith_thread", "steel_helmet", "wraith_thread", "", "grave_onyx", "")
                .map(n -> n.isEmpty() ? ItemStack.EMPTY
                        : new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(MODID, n)))).toList());
        h.assertTrue(h.getLevel().recipeAccess().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, h.getLevel())
                .map(r -> r.value().assemble(grid).is(RiftItems.SUNLESS_HOOD.get())).orElse(false), "a Steel Helmet becomes a Sunless Hood");

        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        var zombie = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.ZOMBIE, new BlockPos(2, 2, 6));
        player.snapTo(zombie.getX(), zombie.getY(), zombie.getZ() - 4, 0, 0); // yaw 0 looks toward +z
        player.setYHeadRot(0);
        ItemStack staff = new ItemStack(RiftItems.SUNLESS_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        float before = zombie.getHealth();
        staff.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        h.assertTrue(zombie.getHealth() < before, "the Sunless Staff hurts what is looked at");
        h.assertTrue(zombie.hasEffect(MobEffects.GLOWING) && staff.getDamageValue() == 1, "it leaves it glowing and wears 1");
        h.assertTrue(player.getCooldowns().isOnCooldown(staff), "and has a cooldown");

        h.assertTrue(player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100)), "without the set, Blindness takes hold");
        player.removeAllEffects();
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(RiftItems.SUNLESS_HOOD.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(RiftItems.SUNLESS_CUIRASS.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(RiftItems.SUNLESS_GREAVES.get()));
        h.assertTrue(player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100)), "three pieces are not enough");
        player.removeAllEffects();
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(RiftItems.SUNLESS_SABATONS.get()));
        h.assertTrue(!player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100)), "the full set wards off Blindness");
        h.succeed();
    }

    private RiftItemsTest() {}
}
