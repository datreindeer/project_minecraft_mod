package com.mechanical;

import static com.mechanical.Mechanical.MODID;

import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * A zombie killed by a player leaves a carcass of rotten flesh with no Slaughter; skeletons give bones; hoglins count as food;
 * butchered Endermen give Arcane Dust.
 */
@EventBusSubscriber(modid = MODID)
public final class MonsterCarcassTest {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(MODID, "monster_carcass");

    @SubscribeEvent
    static void registerFunction(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, ID, () -> (Consumer<GameTestHelper>) MonsterCarcassTest::test);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(ID, new TestEnvironmentDefinition.AllOf(java.util.List.of()));
        event.registerTest(ID, new FunctionGameTestInstance(net.minecraft.resources.ResourceKey.create(Registries.TEST_FUNCTION, ID), TestArea.of(env, 100, true)));
    }

    private static void test(GameTestHelper h) {
        h.assertTrue(Butchery.yieldFor(EntityTypes.ZOMBIE).meat().get() == Items.ROTTEN_FLESH, "zombie yields rotten flesh");
        h.assertTrue(Butchery.yieldFor(EntityTypes.SKELETON).meat().get() == Items.BONE, "skeleton yields bones");
        h.assertFalse(Butchery.yieldsCleanFood(EntityTypes.ZOMBIE), "zombie is no clean food");
        h.assertTrue(Butchery.yieldsCleanFood(EntityTypes.HOGLIN) && Butchery.yieldsCleanFood(EntityTypes.COW), "hoglin and cow are food");
        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 4; z++) h.setBlock(new net.minecraft.core.BlockPos(x, 0, z), Blocks.STONE);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        Zombie zombie = h.spawn(EntityTypes.ZOMBIE, new net.minecraft.core.BlockPos(2, 1, 2));
        // butchering Endermen gives Arcane Dust (75% a body): 40 bodies cannot all come up empty
        for (int i = 0; i < 40; i++) Butchery.dropInner(h.getLevel(), zombie, EntityTypes.ENDERMAN, 1.0F, false, false, false, false);
        int dust = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, zombie.getBoundingBox().inflate(4)).stream()
                .filter(i -> i.getItem().is(com.mechanical.people.MagicGoods.ARCANE_DUST.get())).mapToInt(i -> i.getItem().getCount()).sum();
        h.assertTrue(dust >= 12, "butchered Endermen give Arcane Dust: " + dust);
        // the Ember Enderman's body: an Uncut Seer's Eye 50% and 1-2 Superior Arcane Dust 75% a body, so 40 bodies give plenty
        var ember = com.mechanical.folklore.Beings.EMBER_ENDERMAN.get();
        for (int i = 0; i < 40; i++) Butchery.dropInner(h.getLevel(), zombie, ember, 1.0F, false, false, false, false);
        var dropped = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, zombie.getBoundingBox().inflate(4));
        int eyes = dropped.stream().filter(i -> i.getItem().is(com.mechanical.people.MagicGoods.UNCUT_SEERS_EYE.get())).mapToInt(i -> i.getItem().getCount()).sum();
        int superior = dropped.stream().filter(i -> i.getItem().is(com.mechanical.people.MagicGoods.SUPERIOR_ARCANE_DUST.get())).mapToInt(i -> i.getItem().getCount()).sum();
        h.assertTrue(eyes >= 8 && eyes <= 32 && superior >= 20, "butchered Ember Endermen give Uncut Seer's Eyes and Superior Arcane Dust: " + eyes + ", " + superior);
        zombie.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(player), 1000);
        h.runAfterDelay(60, () -> {
            h.assertTrue(!h.getLevel().getEntitiesOfClass(CarcassEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(new net.minecraft.core.BlockPos(2, 1, 2))).inflate(4)).isEmpty(), "a zombie killed by a player leaves a carcass");
            h.succeed();
        });
    }

    private MonsterCarcassTest() {}
}
