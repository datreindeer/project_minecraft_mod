package com.mechanical.people;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.Equipment;
import com.mechanical.folklore.Faith;
import com.mechanical.wildlife.night.NightFauna;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game tests for the Oak gifts (OakGifts).
 * <ul>
 * <li>oak_gift_salve: Keeper's Salve stops Bleeding and takes out stuck arrows at once, soothes, and is used up one at a time.</li>
 * <li>oak_gift_sprite_glass: Sprite Glass adds 10 Sight in the Charm slot (a Wisp shows at no Faith), nothing round the neck.</li>
 * </ul>
 */
@EventBusSubscriber(modid = MODID)
public final class OakGiftsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] NAMES = {"oak_gift_salve", "oak_gift_sprite_glass"};

    static {
        TEST_FUNCTIONS.register(NAMES[0], () -> OakGiftsTest::salve);
        TEST_FUNCTIONS.register(NAMES[1], () -> OakGiftsTest::spriteGlass);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "oak_gifts"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String name : NAMES) {
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, name));
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, name), new FunctionGameTestInstance(key, TestArea.of(env, 20, true)));
        }
    }

    private static void salve(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.addEffect(new MobEffectInstance(NightFauna.BLEEDING, 400));
        p.setArrowCount(3);
        h.assertTrue(p.hasEffect(NightFauna.BLEEDING) && p.getArrowCount() == 3, "bleeding, three arrows in");
        ItemStack salve = new ItemStack(OakGifts.KEEPERS_SALVE.get(), 2);
        ItemStack left = salve.finishUsingItem(h.getLevel(), p);
        h.assertTrue(!p.hasEffect(NightFauna.BLEEDING), "the bleeding stops at once");
        h.assertTrue(p.getArrowCount() == 0, "the arrows are out");
        h.assertTrue(p.hasEffect(MobEffects.REGENERATION), "the salve soothes");
        h.assertTrue(left.getCount() == 1 && left.is(OakGifts.KEEPERS_SALVE.get()), "one salve used, one left: " + left);
        h.assertTrue(new ItemStack(OakGifts.KEEPERS_SALVE.get()).getMaxStackSize() == 16, "stacks to 16");
        h.succeed();
    }

    private static void spriteGlass(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        Faith.set(p, 0);
        float base = Faith.sight(p);
        ItemStack glass = new ItemStack(OakGifts.SPRITE_GLASS.get());
        h.assertTrue(Equipment.fits(Accessory.CHARM, glass), "Sprite Glass is worn in the Charm slot");
        h.assertTrue(!Faith.canSee(p, Faith.WISP_SIGHT), "no Faith: no Wisp");
        Equipment.of(p).set(Accessory.NECK, glass.copy());
        h.assertTrue(Faith.sight(p) == base, "round the neck it does nothing");
        Equipment.of(p).set(Accessory.NECK, ItemStack.EMPTY);
        Equipment.of(p).set(Accessory.CHARM, glass.copy());
        h.assertTrue(Faith.sight(p) == base + Faith.GLASS_SIGHT && Faith.GLASS_SIGHT == 10, "+10 Sight with the glass worn: " + Faith.sight(p));
        h.assertTrue(Faith.canSee(p, Faith.WISP_SIGHT), "the glass alone shows a Wisp");
        Equipment.of(p).set(Accessory.CHARM, ItemStack.EMPTY);
        h.assertTrue(Faith.sight(p) == base, "taken off: back to " + base);
        h.succeed();
    }

    private OakGiftsTest() {}
}
