package com.mechanical.rift;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.mechanical.Mechanical;
import com.mechanical.clan.Clans;
import com.mechanical.people.OakQuests;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * What the Watchers' trials 6 to 9 turn on, inside the Rift: the gates that open as the tribe passes each trial, the four
 * Watch Beacons, and the reliquaries, which give everyone loot of their own once, and the quest things to those whose
 * tribe is after them. Where they all are: the island's own data (RiftIsland).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class RiftQuests {
    public static final DeferredItem<Item> EMBER_SHARD = quest("ember_shard", Rarity.UNCOMMON);
    public static final DeferredItem<Item> SEAL_FRAGMENT = quest("seal_fragment", Rarity.RARE);
    public static final DeferredItem<Item> WARDEN_SIGIL = quest("warden_sigil", Rarity.EPIC);

    /** The trials by their place in the Watchers' line: a gate opens once the line stands past its trial. */
    public static final int EMBERS = 5, BEACONS = 6, SEALS = 7, SIGIL = 8;
    private static final String GATES = "ABCD";

    private static DeferredItem<Item> quest(String id, Rarity rarity) {
        return Mechanical.ITEMS.registerSimpleItem(id, p -> p.rarity(rarity).fireResistant());
    }

    public static void init() {} // loads the class, so the items are registered in time

    /** The picture of the beacons' trial. */
    public static Item beaconIcon() {
        return RiftBlocks.ALL.stream().filter(b -> b.getId().getPath().equals("watch_beacon")).findFirst().orElseThrow().get().asItem();
    }

    // ------------------------------------------------------------------ gates

    /** Whether gate {@code i} (0 to 3, A to D) stands open to a tribe this far along the Watchers' line. */
    static boolean open(int i, int stage) {
        return stage > EMBERS + i;
    }

    /** Sets island {@code n}'s gates as the line stands: barred or cleared. */
    static void gates(ServerLevel level, int n, int stage) {
        var gates = RiftIsland.plan(level.getServer()).features().gates();
        BlockPos middle = Rift.centre(n).atY(0);
        for (int i = 0; i < GATES.length(); i++) {
            var gate = gates.get(String.valueOf(GATES.charAt(i)));
            BlockPos first = middle.offset(gate.cells().getFirst());
            if (!level.hasChunkAt(first)) continue;
            boolean barred = level.getBlockState(first).is(gate.bars().getBlock());
            boolean should = !open(i, stage);
            if (barred == should) continue;
            BlockState state = should ? gate.bars() : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            for (BlockPos cell : gate.cells()) level.setBlock(middle.offset(cell), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (!should) {
                level.playSound(null, first, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 3.0F, 0.4F);
                level.players().stream().filter(p -> Math.abs(p.getX() - middle.getX()) < Rift.SPACING / 2.0
                                && Math.abs(p.getZ() - middle.getZ()) < Rift.SPACING / 2.0)
                        .forEach(p -> p.sendSystemMessage(Component.translatable("message.mechanical.rift.gate_opens")));
            }
        }
    }

    // ------------------------------------------------------------------ a hand on a beacon or a reliquary

    @SubscribeEvent
    static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().dimension() != Rift.dimension || !(event.getEntity() instanceof ServerPlayer player)
                || event.getHand() != InteractionHand.MAIN_HAND) return;
        var visit = RiftData.get(player.level().getServer()).visit(player.getUUID());
        if (visit == null) return;
        ServerLevel level = (ServerLevel) player.level();
        int n = RiftData.get(level.getServer()).island(visit.sharer());
        if (use(level, player, n, event.getPos())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /** True if {@code at} was one of island {@code n}'s beacons or reliquaries, and it has answered. */
    static boolean use(ServerLevel level, ServerPlayer player, int n, BlockPos at) {
        var features = RiftIsland.plan(level.getServer()).features();
        BlockPos rel = at.subtract(Rift.centre(n).atY(0));
        int beacon = features.beacons().indexOf(rel);
        if (beacon >= 0) {
            light(level, player, at, beacon, features.beacons().size());
            return true;
        }
        for (var reliquary : features.reliquaries())
            if (reliquary.pos().equals(rel)) {
                loot(level, player, n, at, reliquary);
                return true;
            }
        return false;
    }

    private static void light(ServerLevel level, ServerPlayer player, BlockPos at, int beacon, int all) {
        RiftData data = RiftData.get(level.getServer());
        UUID sharer = Clans.sharerOf(player);
        if (!data.lightBeacon(sharer, beacon)) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.rift.beacon_lit"));
            return;
        }
        // a pillar of the Watchers' own light, to be seen from the bridges
        for (int i = 0; i < 120; i++)
            level.sendParticles(ParticleTypes.END_ROD, at.getX() + 0.5, at.getY() + 1 + i * 0.35, at.getZ() + 0.5, 2, 0.12, 0.1, 0.12, 0.004);
        level.playSound(null, at, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 2.5F, 0.7F);
        player.sendSystemMessage(Component.translatable("message.mechanical.rift.beacon", data.beacons(sharer), all));
    }

    /** How many Watch Beacons this player's tribe has lit. */
    public static int beaconsLit(ServerPlayer player) {
        return RiftData.get(player.level().getServer()).beacons(Clans.sharerOf(player));
    }

    private static void loot(ServerLevel level, ServerPlayer player, int n, BlockPos at, RiftIsland.Reliquary reliquary) {
        RiftData data = RiftData.get(level.getServer());
        Set<ItemStack> given = new HashSet<>();
        boolean first = data.takeFrom(player.getUUID(), n, reliquary.pos());
        if (first) {
            ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE,
                    Identifier.fromNamespaceAndPath(Mechanical.MODID, "chests/rift/zone" + reliquary.zone()));
            LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(at))
                    .withOptionalParameter(LootContextParams.THIS_ENTITY, player).create(LootContextParamSets.CHEST);
            given.addAll(level.getServer().reloadableRegistries().getLootTable(key).getRandomItems(params));
        }
        // a quest thing comes with the first opening, and again while the trial is on and none of it is left or handed in
        var progress = OakQuests.of(OakQuests.Line.WATCHERS, player);
        Item quest = reliquary.kind().equals("seal") ? SEAL_FRAGMENT.get() : reliquary.kind().equals("sigil") ? WARDEN_SIGIL.get() : null;
        int trial = reliquary.kind().equals("seal") ? SEALS : SIGIL;
        if (quest != null && progress.stage() <= trial && (first || progress.delivered() == 0 && progress.stage() == trial
                && !player.getInventory().contains(s -> s.is(quest)))) given.add(new ItemStack(quest));
        if (given.isEmpty() && !first) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.rift.reliquary_empty"));
            return;
        }
        for (ItemStack stack : given) player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
        BlockState state = level.getBlockState(at);
        if (state.hasProperty(RiftShapes.ReliquaryBlock.OPEN))
            level.setBlock(at, state.setValue(RiftShapes.ReliquaryBlock.OPEN, true), Block.UPDATE_CLIENTS);
        level.sendParticles(ParticleTypes.FLAME, at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, 24, 0.2, 0.25, 0.2, 0.03);
        level.playSound(null, at, SoundEvents.ENDER_CHEST_OPEN, SoundSource.BLOCKS, 1.2F, 0.6F);
        com.mechanical.FirePit.award(player, "wilderness/rift_reliquary");
    }

    private RiftQuests() {}
}
