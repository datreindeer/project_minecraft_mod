package com.mechanical.people;

import static com.mechanical.Mechanical.MODID;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;
import com.mechanical.worldgen.Ashford;
import com.mechanical.worldgen.AshfordChest;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * ward_letters: a player is never given the same letter twice, all twelve then nothing; chests roll them per player.
 * ward_translate: Eldrin translates only once all twelve are found (carried or not), once, with one scroll. ward_carving: a carved stone shows a line.
 * ward_insignia: each insignia handed in is taken and gives its XP once.
 */
@EventBusSubscriber(modid = MODID)
public final class WardMemoriesTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final List<String> NAMES = List.of("ward_letters", "ward_translate", "ward_carving", "ward_insignia");

    static {
        TEST_FUNCTIONS.register("ward_letters", () -> WardMemoriesTest::letters);
        TEST_FUNCTIONS.register("ward_translate", () -> WardMemoriesTest::translate);
        TEST_FUNCTIONS.register("ward_carving", () -> WardMemoriesTest::carving);
        TEST_FUNCTIONS.register("ward_insignia", () -> WardMemoriesTest::insignia);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : NAMES) {
            var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, name), new TestEnvironmentDefinition.AllOf(List.of()));
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, name));
            event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 8, true)));
        }
    }

    private static ServerPlayer fresh(ServerLevel level, String name) {
        return FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
    }

    private static void letters(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = fresh(level, "letters-a");
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < WardMemories.LETTERS; i++) {
            ItemStack s = WardMemories.letter(p, level.getRandom());
            Integer n = s.get(WardMemories.LETTER.get());
            h.assertTrue(n != null && seen.add(n), "letter " + i + " is new: " + n + " after " + seen);
        }
        h.assertTrue(WardMemories.letter(p, level.getRandom()).isEmpty(), "after all twelve, no more letters");
        SimpleContainer box = new SimpleContainer(27);
        WardMemories.stock(p, box, 1, 0);
        h.assertTrue(box.isEmpty(), "a chest rolls no thirteenth letter");

        // two players open the same Ashford Chest: each gets their own letter, and opening again rolls nothing new
        BlockPos at = h.absolutePos(new BlockPos(2, 1, 2));
        level.setBlock(at, Ashford.ASHFORD_CHEST.get().defaultBlockState(), 3);
        AshfordChest.Entity chest = (AshfordChest.Entity) level.getBlockEntity(at);
        for (String name : new String[] {"letters-b", "letters-c"}) {
            ServerPlayer q = fresh(level, name);
            int letters = 0;
            for (int k = 0; k < 40 && letters == 0; k++) { // a 70% chance each, so a fresh chest per try until one comes
                level.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(at, Ashford.ASHFORD_CHEST.get().defaultBlockState(), 3);
                chest = (AshfordChest.Entity) level.getBlockEntity(at);
                for (ItemStack s : chest.contents(q)) if (s.has(WardMemories.LETTER.get())) letters++;
            }
            h.assertTrue(letters == 1 && Integer.bitCount(q.getData(WardMemories.FOUND)) == 1, name + " found one letter in the chest: " + letters);
            SimpleContainer again = chest.contents(q);
            h.assertTrue(again == chest.contents(q) && Integer.bitCount(q.getData(WardMemories.FOUND)) == 1, "looking again rolls nothing");
        }
        h.succeed();
    }

    private static void translate(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = fresh(level, "translate-a");
        h.assertTrue(WardMemories.eldrin(p) == null, "no letters: his usual talk");
        for (int n = 1; n <= WardMemories.LETTERS; n++) p.getInventory().add(WardMemories.letter(n));
        h.assertTrue(WardMemories.eldrin(p) == null, "twelve letters carried but none found: his usual talk");
        p.getInventory().clearContent();
        for (int n = 0; n < 5; n++) WardMemories.letter(p, p.getRandom());
        h.assertTrue(WardMemories.eldrin(p) != null && !p.getData(WardMemories.TRANSLATED), "five found: a word, no translation");
        p.getInventory().clearContent(); // the letters lost: found still counts
        while (!WardMemories.letter(p, p.getRandom()).isEmpty()) {}
        p.getInventory().clearContent();
        h.assertTrue(WardMemories.eldrin(p) != null && p.getData(WardMemories.TRANSLATED), "all twelve found, none carried: translated");
        h.assertTrue(p.getInventory().countItem(ExperienceScrolls.SCROLL.get()) == 1, "one Scroll of Experience");
        h.assertTrue(WardMemories.eldrin(p) == null && !WardMemories.translate(p), "only once");
        h.assertTrue(p.getInventory().countItem(ExperienceScrolls.SCROLL.get()) == 1, "still one scroll");
        h.assertTrue(level.getServer().getAdvancements().get(Identifier.fromNamespaceAndPath(MODID, "stone_age/what_the_watch_saw")) != null,
                "What the Watch Saw exists to be given");
        h.succeed();
    }

    private static void carving(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(at, WardMemories.CARVED_STONE_BRICKS.get().defaultBlockState(), 3);
        ServerPlayer p = fresh(level, "carving-a");
        InteractionResult used = level.getBlockState(at).useWithoutItem(level, p, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        h.assertTrue(used.consumesAction(), "right-click reads it: " + used);
        Set<String> lines = new HashSet<>();
        for (int i = 0; i < 64; i++) {
            String key = WardMemories.carving(at.offset(i * 7, i % 3, i * 3));
            h.assertTrue(Language.getInstance().has(key), "a line for " + key);
            lines.add(key);
        }
        h.assertTrue(lines.size() >= 10 && WardMemories.carving(at).equals(WardMemories.carving(at)), "many different lines, the same for one stone: " + lines.size());
        h.succeed();
    }

    private static void insignia(GameTestHelper h) {
        ServerPlayer p = fresh(h.getLevel(), "insignia-a");
        h.assertTrue(WardMemories.handIn(p, "aldric") == null && Skills.xp(p, Skill.DEFENSE) == 0, "empty hand: nothing");
        for (var kind : WardMemories.INSIGNIA) {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(kind.get(), 2));
            int xp = Skills.xp(p, Skill.DEFENSE);
            h.assertTrue(WardMemories.handIn(p, "eldrin") != null && Skills.xp(p, Skill.DEFENSE) == xp + WardMemories.INSIGNIA_XP, "XP for " + kind.getId());
            h.assertTrue(p.getMainHandItem().getCount() == 1, "one taken");
            h.assertTrue(WardMemories.handIn(p, "aldric") != null && p.getMainHandItem().isEmpty(), "the second one too");
            h.assertTrue(WardMemories.handIn(p, "aldric") == null && Skills.xp(p, Skill.DEFENSE) == xp + 2 * WardMemories.INSIGNIA_XP, "nothing left: no more XP");
        }
        h.succeed();
    }

    private WardMemoriesTest() {}
}
