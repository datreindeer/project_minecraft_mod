package com.mechanical.rift;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.ArmorStationRecipes;
import com.mechanical.BloomeryBlockEntity;
import com.mechanical.HighFurnaceBlockEntity;
import com.mechanical.KilnBlockEntity;
import com.mechanical.Jewelry;
import com.mechanical.Mechanical;
import com.mechanical.Smithing;
import com.mechanical.ToolStationRecipes;
import com.mechanical.tools.ToolParts;
import com.mechanical.tools.ToolStats;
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

/** {@code rift_items}: Umbrite forges (but nothing heats it yet) and the uniques are only found, the Rift's gems go into jewellery, a staff strikes what is looked at and wears, the Sunless set wards. */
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

        // Umbrite needs more heat than any fire gives yet; once hot it is struck with the Steel Smithing Hammer only, its parts built into dynamic tools
        ItemStack hot = new ItemStack(UmbriteGear.HOT_UMBRITE_INGOT.get());
        ItemStack cold = new ItemStack(RiftItems.UMBRITE_INGOT.get());
        h.assertTrue(Smithing.UMBRITE_FORGE_TEMP > HighFurnaceBlockEntity.MAX_HEAT && Smithing.hotOf(cold) == null
                && !KilnBlockEntity.canBake(cold) && BloomeryBlockEntity.RECIPES.stream().noneMatch(r -> r.input().test(cold)),
                "no fire there is heats Umbrite yet");
        h.assertTrue(Smithing.forgeable(hot) && Smithing.stacksOn(hot, hot), "hot Umbrite stacks and forges");
        h.assertTrue(Smithing.tooHardFor(hot, new ItemStack(Smithing.IRON_SMITHING_HAMMER.get()))
                && !Smithing.tooHardFor(hot, new ItemStack(Smithing.STEEL_SMITHING_HAMMER.get())), "only the steel hammer works it");
        h.assertTrue(Smithing.Pattern.PICKAXE_HEAD.result(hot).is(UmbriteGear.PICKAXE_HEAD.get()) && !Smithing.Pattern.TONG_ARMS.allowedFor(hot),
                "the anvil makes its tool parts, and no tongs");
        h.assertTrue(ToolStationRecipes.ALL.stream().filter(r -> ToolParts.tier(r.head().get()) == 5).count() == 7,
                "seven Umbrite tools at the Tool Station");
        ItemStack pick = new ItemStack(UmbriteGear.PICKAXE.get());
        ToolParts.apply(pick, Smithing.IRON_TOOL_ROD.get(), Mechanical.TOOL_ROD.get(),
                new ToolParts.Parts(UmbriteGear.PLATE.get(), UmbriteGear.TOOL_ROD.get(), 0));
        h.assertTrue(pick.getMaxDamage() > UmbriteGear.MATERIAL.durability(), "an Umbrite rod and plate make it last longer");
        h.assertTrue(!ToolParts.allowed(Smithing.STEEL_PICKAXE_HEAD.get(), Mechanical.TOOL_ROD.get(), UmbriteGear.PLATE.get(),
                Mechanical.TOOL_ROD.get()), "Umbrite parts do not go on a steel head");
        // hard to come by, so forged Umbrite beats netherite, and a unique still beats the best forged sword
        ItemStack netherite = new ItemStack(net.minecraft.world.item.Items.NETHERITE_SWORD), forged = new ItemStack(UmbriteGear.SWORD.get());
        ToolParts.apply(forged, Smithing.IRON_TOOL_ROD.get(), net.minecraft.world.item.Items.LEATHER,
                new ToolParts.Parts(UmbriteGear.PLATE.get(), UmbriteGear.TOOL_ROD.get(), 0));
        h.assertTrue(ToolStats.of(forged).damage() > ToolStats.of(netherite).damage() && forged.getMaxDamage() > netherite.getMaxDamage(),
                "a forged Umbrite Sword beats netherite");
        h.assertTrue(ToolStats.of(new ItemStack(RiftItems.THIRSTING_BLADE.get())).damage() > ToolStats.of(forged).damage(),
                "the Thirsting Blade hits harder still");
        for (String made : List.of("thirsting_blade", "sunless_staff", "sunless_hood"))
            h.assertTrue(h.getLevel().recipeAccess().byKey(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(MODID, made)))
                    .isEmpty() && ArmorStationRecipes.ALL.stream().noneMatch(r -> r.id().equals(MODID + ":" + made)), made + " is only found");
        h.assertTrue(ArmorStationRecipes.ALL.stream().anyMatch(r -> r.result().get() == UmbriteGear.CHESTPLATE.get()
                && r.parts().get(2).matches(new ItemStack(UmbriteGear.HARNESS.get(), 2))
                && !r.parts().get(2).matches(new ItemStack(UmbriteGear.HARNESS.get()))), "the Umbrite Chestplate is riveted onto two harnesses");
        var weave = net.minecraft.world.item.crafting.CraftingInput.of(3, 2, java.util.stream.Stream.of("shackle_iron", "", "shackle_iron",
                "wraith_thread", "ashen_hide", "wraith_thread")
                .map(n -> n.isEmpty() ? ItemStack.EMPTY
                        : new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(MODID, n)))).toList());
        h.assertTrue(h.getLevel().recipeAccess().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, weave, h.getLevel())
                .map(r -> r.value().assemble(weave).is(UmbriteGear.HARNESS.get())).orElse(false), "an Umbrite Harness is crafted");

        // Ashen Hide comes off the Ashen Wretch, which keeps posts on the island and is not in any reliquary
        var wretch = h.spawnWithNoFreeWill(RiftCreatures.MONSTERS.get(RiftMonster.Kind.ASHEN_WRETCH).get(), new BlockPos(4, 2, 2));
        h.assertTrue(wretch.getMaxHealth() == RiftMonster.Kind.ASHEN_WRETCH.health, "the Ashen Wretch spawns with its health");
        wretch.discard();
        var posts = RiftIsland.plan(h.getLevel().getServer()).features().posts();
        h.assertTrue(posts.stream().filter(p -> p.kind() == RiftMonster.Kind.ASHEN_WRETCH).count() == 7, "seven Ashen Wretch posts");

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
