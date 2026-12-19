package com.mechanical.village;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mechanical.people.Tribe;
import com.mechanical.worldgen.MedievalTownStructure;
import com.mechanical.worldgen.region.TownSites;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Every town (a medieval town, or an old vanilla village) is a people of its own (docs/villages-plan.md phase 1): its id
 * follows from the chunk its structure starts in, and players' standing with it lives in the tribes' reputation
 * ({@link Tribe}, temperament TOWN: start 0, trades from 0, hostile at -40). Breaking its blocks (not ones a player set
 * down, nor plants and snow), emptying its chests, hitting or killing its folk and lighting fires lower it; below 0 nobody
 * trades; a bad standing mends by itself, a little each day, back to 0.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Towns {
    /** The high half of every town's id; the low half is its start chunk. */
    private static final long MARK = 0x746F776E00004000L;
    public static final int BREAK = -2, MEND_PER_DAY = 3;

    /** Town names by id, learned on the server as towns are met (the tribe name of a town). */
    private static final Map<UUID, String> NAMES = new ConcurrentHashMap<>();

    /** The last day a player's bad standings with towns mended. */
    public static final Supplier<AttachmentType<Long>> MENDED = Mechanical.ATTACHMENTS.register("town_mended",
            () -> AttachmentType.builder(() -> -1L).serialize(Codec.LONG.fieldOf("day")).build());

    /** A village's own beasts (set when it is built): nobody leads them off, shears, milks or harms them. */
    public static final Supplier<AttachmentType<Boolean>> BEAST = Mechanical.ATTACHMENTS.register("village_beast",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("beast")).build());

    /**
     * Inside the wall of a town land, or a farming village's hedge: its ground, crops, fences and houses are not a player's to break, build on or
     * trample (a town only thinks less of him for it; a village has no wall and no watch to keep its harvest).
     */
    public static boolean protectedLand(ServerLevel level, BlockPos pos) {
        if (TownLands.at(level, pos) != null) return true;
        StructureStart start = townAt(level, pos);
        return start != null && start.getPieces().getFirst() instanceof MedievalTownStructure.Piece p && p.village();
    }

    private static void refuse(Player player) {
        if (player instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.mechanical.village.protected"));
    }

    @SubscribeEvent
    static void onTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (event.getLevel() instanceof ServerLevel level && protectedLand(level, event.getPos())) event.setCanceled(true);
    }

    /** What is used from the hand without touching a block first (a pail of water or lava): not at a village's ground either. */
    @SubscribeEvent
    static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getEntity().isCreative()) return;
        Player player = event.getEntity();
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition(), end = eye.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        // a bucket, a boat and a bottle each aim with their own fluid rule: every one of them must miss the village
        for (var fluid : net.minecraft.world.level.ClipContext.Fluid.values()) {
            var hit = level.clip(new net.minecraft.world.level.ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.OUTLINE, fluid, player));
            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) continue;
            if (protectedLand(level, hit.getBlockPos()) || protectedLand(level, hit.getBlockPos().relative(hit.getDirection()))) {
                event.setCanceled(true);
                event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
                return;
            }
        }
    }

    /** A blast breaks nothing of a village's. */
    @SubscribeEvent
    static void onBlast(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level) event.getAffectedBlocks().removeIf(p -> protectedLand(level, p));
    }

    /** A village beast boards no boat or cart. */
    @SubscribeEvent
    static void onMount(net.neoforged.neoforge.event.entity.EntityMountEvent event) {
        if (event.isMounting() && event.getEntityMounting().getData(BEAST)) event.setCanceled(true);
    }

    public static UUID id(ChunkPos start) {
        return new UUID(MARK, start.pack());
    }

    /** The chunk whose town a start belongs to: its own, or for a village the town's it lies by (one people, one land). */
    public static ChunkPos seat(StructureStart start) {
        return start.getPieces().getFirst() instanceof MedievalTownStructure.Piece p && p.seat() != null ? p.seat() : start.getChunkPos();
    }

    /** The name of the town a start belongs to (a village goes by its town's). */
    public static String townName(ServerLevel level, StructureStart start) {
        ChunkPos seat = seat(start);
        return seat.equals(start.getChunkPos()) ? com.mechanical.dashboard.Villages.name(level, start)
                : com.mechanical.dashboard.Villages.name(level.getSeed(), seat, com.mechanical.dashboard.Villages.kind("medieval_town"));
    }

    public static boolean isTown(UUID id) {
        return id.getMostSignificantBits() == MARK;
    }

    /** The town's name if known, else "Town". */
    public static Component name(UUID id) {
        String n = NAMES.get(id);
        return n != null ? Component.literal(n) : Component.translatable("tribe.mechanical.town");
    }

    /** The town whose streets or houses hold pos (inside the wall of a medieval town), or null. */
    public static StructureStart townAt(ServerLevel level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD || !level.isLoaded(pos)) return null;
        StructureStart start = level.structureManager().getStructureWithPieceAt(pos, StructureTags.VILLAGE);
        if (!start.isValid()) return null;
        if (start.getPieces().getFirst() instanceof MedievalTownStructure.Piece town && !town.insideWalls(pos)) return null;
        return start;
    }

    /** The people of the town at pos, or null. */
    public static Tribe tribeAt(ServerLevel level, BlockPos pos) {
        TownSites.Site land = TownLands.at(level, pos);
        if (land != null) {
            UUID id = id(TownLands.start(land));
            NAMES.computeIfAbsent(id, k -> TownLands.name(level.getSeed(), land));
            return Tribe.of(id);
        }
        StructureStart start = townAt(level, pos);
        if (start == null) return null;
        UUID id = id(seat(start));
        NAMES.computeIfAbsent(id, k -> townName(level, start));
        return Tribe.of(id);
    }

    // ---- what a player sets down is theirs ----

    /** Blocks players set down inside towns: theirs to take away again. */
    static final class Placed extends SavedData {
        static final Codec<Placed> CODEC = Codec.LONG.listOf().xmap(l -> {
            Placed p = new Placed();
            p.blocks.addAll(l);
            return p;
        }, p -> java.util.List.copyOf(p.blocks)).fieldOf("blocks").codec();
        static final SavedDataType<Placed> TYPE = new SavedDataType<>(net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "town_placed"), Placed::new, CODEC);
        final Set<Long> blocks = new HashSet<>();

        static Placed get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }
    }

    @SubscribeEvent
    static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (TownTitles.mine(player, event.getPos())) {
            TownTitles.built(player);
            return;
        }
        if (!player.isCreative() && protectedLand(level, event.getPos()) && !TownRequests.sowing(player, event.getPos(), event.getPlacedBlock(), net.minecraft.world.item.ItemStack.EMPTY)) {
            event.setCanceled(true);
            refuse(player);
            return;
        }
        Tribe town = tribeAt(level, event.getPos());
        if (town == null) return;
        if (event.getPlacedBlock().getBlock() instanceof BaseFireBlock) {
            town.addReputation(player, Tribe.FIRE);
            return;
        }
        Placed placed = Placed.get(level);
        if (placed.blocks.add(event.getPos().asLong())) placed.setDirty();
    }

    /** Grass, flowers, crops, snow and the like: free to pick. */
    private static boolean free(BlockState s) {
        return s.canBeReplaced() || s.is(BlockTags.FLOWERS) || s.is(BlockTags.CROPS) || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.LEAVES)
                || s.is(net.minecraft.world.level.block.Blocks.SNOW) || s.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK) || s.getBlock() instanceof BaseFireBlock;
    }

    @SubscribeEvent
    static void onBreak(BreakBlockEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getPlayer() instanceof ServerPlayer player) || player.isCreative()) return;
        if (TownRequests.harvest(player, event.getPos(), event.getState())) return; // helping a farmer with the harvest
        if (TownTitles.mine(player, event.getPos())) return; // a lord's own house
        if (protectedLand(level, event.getPos())) {
            event.setCanceled(true);
            refuse(player);
            return;
        }
        Placed placed = Placed.get(level);
        if (placed.blocks.remove(event.getPos().asLong())) {
            placed.setDirty();
            return;
        }
        if (free(event.getState())) return;
        Tribe town = tribeAt(level, event.getPos());
        if (town != null) town.addReputation(player, BREAK);
    }

    // ---- its chests ----

    /** The town and the item count of the town chest a player has open. */
    private static final Map<UUID, Object[]> OPEN = new HashMap<>();

    @SubscribeEvent
    static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)) return;
        // in a village nothing in the hand is used on its ground (a pail of water over the crops, a hoe, a flint); doors still open
        if (!player.isCreative() && (protectedLand(level, event.getPos()) || protectedLand(level, event.getPos().relative(event.getFace())))
                && !TownRequests.sowing(player, event.getPos(), null, event.getItemStack()) && !TownTitles.mine(player, event.getPos().relative(event.getFace()))) event.setUseItem(net.minecraft.util.TriState.FALSE);
        if (TownTitles.shut(player, event.getPos(), level.getBlockState(event.getPos()))) { // another's house: its doors stay shut
            event.setCanceled(true);
            return;
        }
        if (!(level.getBlockEntity(event.getPos()) instanceof Container) || Placed.get(level).blocks.contains(event.getPos().asLong())) return;
        Tribe town = tribeAt(level, event.getPos());
        if (town != null) OPEN.put(player.getUUID(), new Object[] {town, -1});
    }

    private static int townItems(net.minecraft.world.inventory.AbstractContainerMenu menu, Player player) {
        int n = 0;
        for (Slot slot : menu.slots) if (slot.container != player.getInventory()) n += slot.getItem().getCount();
        return n;
    }

    @SubscribeEvent
    static void onOpen(PlayerContainerEvent.Open event) {
        Object[] open = OPEN.get(event.getEntity().getUUID());
        if (open != null) open[1] = townItems(event.getContainer(), event.getEntity());
    }

    @SubscribeEvent
    static void onClose(PlayerContainerEvent.Close event) {
        Object[] open = OPEN.remove(event.getEntity().getUUID());
        if (open == null || (int) open[1] < 0 || event.getEntity().isCreative()) return;
        if (townItems(event.getContainer(), event.getEntity()) < (int) open[1]) ((Tribe) open[0]).addReputation(event.getEntity(), Tribe.THEFT);
    }

    // ---- its folk ----

    private static boolean townsfolk(net.minecraft.world.entity.Entity e) {
        return e instanceof AbstractVillager && !(e instanceof WanderingTrader) || e instanceof TownGuard || e instanceof TownMayor || e instanceof TownResident
                || e instanceof com.mechanical.people.Wizard w && w.isTownWizard();
    }

    @SubscribeEvent
    static void onHurt(LivingIncomingDamageEvent event) {
        // a village's beast takes no harm at all (an arrow, a wolf set on it, lava poured from outside), but from a creative player or the void
        if (event.getEntity().getData(BEAST) && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !(event.getSource().getEntity() instanceof Player c && c.isCreative())) {
            event.setCanceled(true);
            if (event.getSource().getEntity() instanceof Player p) refuse(p);
            return;
        }
        if (!townsfolk(event.getEntity()) || !(event.getSource().getEntity() instanceof ServerPlayer player) || player.isCreative()) return;
        Tribe town = tribeAt((ServerLevel) event.getEntity().level(), event.getEntity().blockPosition());
        if (town != null) town.addReputation(player, Tribe.HIT);
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (!townsfolk(event.getEntity()) || !(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        Tribe town = tribeAt((ServerLevel) event.getEntity().level(), event.getEntity().blockPosition());
        if (town != null) town.addReputation(player, Tribe.KILL);
    }

    /** Below 0 the townsfolk will not trade. */
    @SubscribeEvent
    static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget().getData(BEAST) && !event.getEntity().isCreative()) { // no lead, shears, pail or feed
            refuse(event.getEntity());
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
            return;
        }
        if (!townsfolk(event.getTarget()) || !(event.getEntity() instanceof ServerPlayer player)) return;
        Tribe town = tribeAt((ServerLevel) event.getLevel(), event.getTarget().blockPosition());
        if (town == null || town.reputation(player) >= 0) return;
        boolean main = event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND;
        if (main && event.getTarget() instanceof net.minecraft.world.entity.npc.villager.Villager villager)
            com.mechanical.people.TribeDialog.open(player, villager, Component.translatable("talk.mechanical.town.refuse", town.name()), 0);
        else if (main && event.getTarget() instanceof TownMayor mayor) MayorQuests.talk(player, mayor);
        else player.sendOverlayMessage(Component.translatable("message.mechanical.town.no_trade", town.name()));
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
    }

    /** Grants the advancement wilderness/{@code id} (the town rows of scripts/gen_advancements.py). */
    public static void award(ServerPlayer player, String id) {
        var holder = player.level().getServer().getAdvancements().get(net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "wilderness/" + id));
        if (holder != null) player.getAdvancements().award(holder, "done");
    }

    /** When each player was last ordered out of each town (player/town -> game time). */
    private static final Map<String, Long> WARNED = new ConcurrentHashMap<>();
    /** Seconds' grace after a warning; how long a warning holds before the next visit earns a new one. */
    static final int GRACE = 200, WARNING_HOLDS = 6000;

    /**
     * Whether the guards may set on a player the town is hostile to: first they order him out (one warning, then {@link
     * #GRACE} ticks to go); a warning holds for a few minutes, after which coming back earns a fresh one.
     */
    static boolean warnedOff(ServerLevel level, Player player, Tribe town) {
        String key = player.getUUID() + "/" + town.id;
        long now = level.getGameTime();
        Long at = WARNED.get(key);
        if (at == null || now - at > WARNING_HOLDS) {
            WARNED.put(key, now);
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("message.mechanical.town.warning", town.name()).withStyle(net.minecraft.ChatFormatting.RED));
                award(sp, "town_outlaw");
                level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.VILLAGER_NO, net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 0.7F);
            }
            return false;
        }
        return now - at > GRACE;
    }

    /** Each new day, every bad standing with a town mends a little, back toward 0. */
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 40 == 0) { // through the gate of a walled town
            StructureStart in = townAt((ServerLevel) player.level(), player.blockPosition());
            TownSites.Site land = TownLands.at((ServerLevel) player.level(), player.blockPosition());
            if (land != null && land.village()) award(player, "poor_village");
            else if (in != null && in.getPieces().getFirst() instanceof MedievalTownStructure.Piece || land != null) award(player, "town_gate");
        }
        if (player.tickCount % 200 != 0) return;
        long day = com.mechanical.Calendar.day(((ServerLevel) player.level()).getOverworldClockTime()), last = player.getData(MENDED);
        if (day <= last) return;
        player.setData(MENDED, day);
        if (last < 0) return;
        int mend = (int) Math.min(30, (day - last) * MEND_PER_DAY);
        for (var e : Map.copyOf(Tribe.standings(player)).entrySet()) {
            UUID id;
            try {
                id = UUID.fromString(e.getKey());
            } catch (IllegalArgumentException bad) {
                continue;
            }
            if (isTown(id) && e.getValue() < 0) Tribe.of(id).addReputation(player, Math.min(mend, -e.getValue()));
        }
    }

    private Towns() {}
}
