package com.mechanical.people;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.AncientOak;
import com.mechanical.Calendar;
import com.mechanical.OfferingAltarBlockEntity;
import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game tests for the sacred grove and the Verdant Staff's charges (OakGrove, GroveShape, OakFolk.VerdantStaff).
 * <ul>
 * <li>grove_staff_charges: each use on a crop or sapling spends a charge, grass is left alone, an empty staff does nothing,
 * a staff without the component counts as full.</li>
 * <li>grove_altar_recharge: a spent staff that lay on an altar through a whole night is full at dawn; one put down after
 * dusk, or checked while it is still night, is not.</li>
 * <li>grove_grows: a planted acorn becomes a young tree, then (from its planting time, on its own tick) the full grove: rune
 * foot, a tall trunk, leaves, glow plants, a cobblestone pillar in its way untouched; a PLANT quest is then done and claimed.</li>
 * <li>grove_refused: no planting on stone, under a roof, within 1000 blocks of an Ancient Oak, or on the spawn monument's ground.</li>
 * </ul>
 */
@EventBusSubscriber(modid = MODID)
public final class OakGroveTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] NAMES = {"grove_staff_charges", "grove_altar_recharge", "grove_grows", "grove_refused"};

    static {
        TEST_FUNCTIONS.register(NAMES[0], () -> OakGroveTest::staffCharges);
        TEST_FUNCTIONS.register(NAMES[1], () -> OakGroveTest::altarRecharge);
        TEST_FUNCTIONS.register(NAMES[2], () -> OakGroveTest::grows);
        TEST_FUNCTIONS.register(NAMES[3], () -> OakGroveTest::refused);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "oak_grove"), new TestEnvironmentDefinition.AllOf(List.of()));
        int[] ticks = {40, 40, 200, 40};
        for (int i = 0; i < NAMES.length; i++) {
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, NAMES[i]));
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, NAMES[i]), new FunctionGameTestInstance(key, TestArea.of(env, ticks[i], true)));
        }
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
    }

    /** A fresh player each time, so the staff's cooldown never stands in the way. */
    private static InteractionResult use(GameTestHelper h, ItemStack staff, BlockPos rel) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, staff);
        BlockPos abs = h.absolutePos(rel);
        return staff.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false)));
    }

    private static void staffCharges(GameTestHelper h) {
        floor(h);
        ItemStack staff = new ItemStack(OakFolk.VERDANT_STAFF.get());
        h.assertTrue(OakFolk.VerdantStaff.charges(staff) == OakFolk.VerdantStaff.MAX_CHARGES && OakFolk.VerdantStaff.MAX_CHARGES == 32,
                "a staff without charges stored is full (32)");
        OakFolk.VerdantStaff.setCharges(staff, 2);
        BlockPos wheat = new BlockPos(4, 1, 4), sapling = new BlockPos(8, 1, 4), grass = new BlockPos(12, 0, 4);
        h.setBlock(wheat.below(), Blocks.FARMLAND.defaultBlockState());
        h.setBlock(wheat, Blocks.WHEAT.defaultBlockState());
        h.setBlock(sapling, Blocks.OAK_SAPLING.defaultBlockState());
        use(h, staff, wheat);
        h.assertTrue(OakFolk.VerdantStaff.charges(staff) == 1, "a crop spends one charge");
        h.assertTrue(h.getBlockState(wheat).getValue(CropBlock.AGE) > 0, "and the wheat grew");
        h.assertTrue(use(h, staff, grass) == InteractionResult.PASS && OakFolk.VerdantStaff.charges(staff) == 1, "grass: nothing happens, no charge");
        use(h, staff, sapling);
        h.assertTrue(OakFolk.VerdantStaff.charges(staff) == 0, "a sapling spends one too");
        h.setBlock(wheat, Blocks.WHEAT.defaultBlockState());
        h.assertTrue(use(h, staff, wheat) == InteractionResult.FAIL, "empty: the staff fails");
        h.assertTrue(h.getBlockState(wheat).getValue(CropBlock.AGE) == 0 && OakFolk.VerdantStaff.charges(staff) == 0, "and the crop stays as it was");
        h.succeed();
    }

    private static void altarRecharge(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        BlockPos rel = new BlockPos(8, 1, 8);
        h.setBlock(rel, AncientOak.ALTAR.get().defaultBlockState());
        OfferingAltarBlockEntity altar = (OfferingAltarBlockEntity) level.getBlockEntity(h.absolutePos(rel));
        ItemStack staff = new ItemStack(OakFolk.VERDANT_STAFF.get());
        OakFolk.VerdantStaff.setCharges(staff, 0);
        altar.place(level, staff);
        long day = 40L * Calendar.CLOCK_DAY, dusk = day - Calendar.CLOCK_DAY / 2, morning = day + 1000;
        altar.setPlacedClock(dusk + 2000);
        h.assertFalse(altar.restStaff(level, morning), "put down in the middle of the night: not rested yet");
        altar.setPlacedClock(dusk - 3000);
        h.assertFalse(altar.restStaff(level, dusk + 4000), "still night: not yet");
        h.assertTrue(altar.restStaff(level, morning), "a whole night on the altar: refilled at dawn");
        h.assertTrue(OakFolk.VerdantStaff.charges(altar.item()) == OakFolk.VerdantStaff.MAX_CHARGES, "to all 32 charges");
        h.assertFalse(altar.restStaff(level, morning + 2000), "once");
        h.succeed();
    }

    private static int questIndex() {
        for (int i = 0; i < OakQuests.QUESTS.size(); i++) if (OakQuests.QUESTS.get(i).task() == OakQuests.Task.PLANT) return i;
        return -1;
    }

    private static void grows(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        BlockPos rel = new BlockPos(8, 1, 8), foot = h.absolutePos(rel);
        // someone's wall in the way of the crown and the floor: never built over
        for (int y = 1; y <= 12; y++) h.setBlock(new BlockPos(11, y, 8), Blocks.COBBLESTONE.defaultBlockState());
        int quest = questIndex();
        if (quest >= 0) OakQuests.set(p, new OakQuests.Progress(quest, 0, false));
        else h.assertFalse(OakQuests.groveGrown(level.getServer(), com.mechanical.clan.Clans.sharerOf(p)), "no PLANT quest in the line: nothing to mark");
        var why = OakGrove.refusal(level, foot);
        h.assertTrue(why == null || why.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().endsWith("too_close"),
                "grass, open sky: it may grow here, unless the test world has an Ancient Oak near (" + (why == null ? "" : why.getString()) + ")");
        OakGrove.GroveEntity grove = OakGrove.plant(level, foot, p);
        h.assertTrue(OakGrove.GroveEntity.stageAt(0) == 0 && OakGrove.GroveEntity.stageAt(OakGrove.FULL_AT) == 3
                && OakGrove.FULL_AT == 3L * Calendar.CLOCK_DAY, "three calendar days from acorn to grove");
        grove.growTo(level, 2);
        h.assertTrue(h.getBlockState(rel).getValue(OakGrove.GroveBlock.STAGE) == 2, "the sapling is now the young tree's foot");
        h.assertTrue(OakFolk.isTree(h.getBlockState(rel.above())) && OakFolk.isTree(h.getBlockState(rel.above(2))), "a young trunk stands on it");
        grove.setAge(OakGrove.FULL_AT + 10);
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(h.getBlockState(rel).is(AncientOak.RUNE_LOG.get()), "full grown on its own tick: a rune log at the foot"))
                .thenExecute(() -> {
                    int top = 0, leaves = 0, blooms = 0, caps = 0;
                    for (int x = 0; x <= 16; x++)
                        for (int y = 1; y <= 16; y++)
                            for (int z = 0; z <= 16; z++) {
                                var s = h.getBlockState(new BlockPos(x, y, z));
                                if (OakFolk.isTree(s)) top = Math.max(top, y);
                                if (s.is(AncientOak.LEAVES.get())) leaves++;
                                if (s.is(AncientOak.SPIRIT_BLOOM.get())) blooms++;
                                if (s.is(AncientOak.GLOWCAP.get())) caps++;
                            }
                    h.assertTrue(top >= 9 && top <= 15, "9-15 high (" + top + ")");
                    h.assertTrue(leaves >= 60, "a real crown (" + leaves + " leaves)");
                    h.assertTrue(blooms >= 2 && caps >= 2, "Spirit Blooms and Glowcaps round it (" + blooms + ", " + caps + ")");
                    for (int y = 1; y <= 12; y++) h.assertTrue(h.getBlockState(new BlockPos(11, y, 8)).is(Blocks.COBBLESTONE), "the wall is untouched at y " + y);
                    h.assertTrue(level.getBlockEntity(foot) == null, "the growing is over");
                    if (quest >= 0) {
                        h.assertTrue(OakQuests.of(p).delivered() == OakQuests.QUESTS.get(quest).count(), "the PLANT quest is done (" + OakQuests.of(p) + ")");
                        OakQuests.handIn(p);
                        h.assertTrue(OakQuests.of(p).stage() == quest + 1, "and claimed at the Keeper");
                        OakQuests.set(p, null);
                    }
                })
                .thenSucceed();
    }

    private static void refused(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        h.assertTrue(OakGrove.farEnough(new BlockPos(0, 64, 0), null), "no oak near: fine");
        h.assertFalse(OakGrove.farEnough(new BlockPos(0, 64, 0), new BlockPos(600, 70, 700)), "922 blocks away: too close");
        h.assertTrue(OakGrove.farEnough(new BlockPos(0, 64, 0), new BlockPos(800, 70, 600)), "1000 blocks away: far enough");
        h.setBlock(new BlockPos(4, 0, 4), Blocks.STONE.defaultBlockState());
        h.assertTrue(OakGrove.refusal(level, h.absolutePos(new BlockPos(4, 1, 4))) != null, "not on stone");
        h.setBlock(new BlockPos(8, 6, 8), Blocks.OAK_PLANKS.defaultBlockState());
        h.assertTrue(OakGrove.refusal(level, h.absolutePos(new BlockPos(8, 1, 8))) != null, "not under a roof");
        BlockPos open = h.absolutePos(new BlockPos(12, 1, 12));
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack acorn = new ItemStack(OakGrove.MOTHERS_ACORN.get());
        BlockPos old = com.mechanical.worldgen.SpawnMonument.centre(level);
        try {
            com.mechanical.worldgen.SpawnMonument.setCentreForTest(level, open.offset(20, 0, 0)); // its ground reaches over the grove's footprint
            h.assertTrue(OakGrove.refusal(level, open, p, acorn) != null, "not on the spawn monument's protected ground");
        } finally {
            com.mechanical.worldgen.SpawnMonument.setCentreForTest(level, old);
        }
        h.succeed();
    }
}
