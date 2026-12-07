package com.mechanical.village;

import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Every house in a town has its own household (docs/villages-plan.md): as many folk as it has beds, born in it, each bound
 * to a bed of that house, and the first of them to the house's work block, so the baker lives over his bakery. The binding
 * is given when the town is built (MedievalTownStructure) and taken up by the villager once its chunk is in the world: it
 * claims that very bed and work block (their POI tickets) and remembers them as its home and job site, the way vanilla
 * villagers do when they find a bed for themselves. After that it is a plain villager.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Households {
    private static final long NONE = Long.MIN_VALUE;

    /** The bed a villager was born to, and its work block (NONE: none, or already taken up). */
    public static final Supplier<AttachmentType<Long>> BED = Mechanical.ATTACHMENTS.register("household_bed",
            () -> AttachmentType.builder(() -> NONE).serialize(Codec.LONG.fieldOf("bed")).build());
    public static final Supplier<AttachmentType<Long>> WORK = Mechanical.ATTACHMENTS.register("household_work",
            () -> AttachmentType.builder(() -> NONE).serialize(Codec.LONG.fieldOf("work")).build());

    public static void init() {}

    /** Binds a villager (before it is added to the world) to a bed and, for the head of the house, its work block. */
    public static void bind(Villager villager, BlockPos bed, BlockPos work) {
        villager.setData(BED, bed.asLong());
        villager.setData(WORK, work == null ? NONE : work.asLong());
    }

    // ---- when one of them dies ----

    /** How long at most a dead townsman's bed stays empty: a week. */
    static final int WEEK = 7 * 24000;

    /** Beds whose villager died, each with its work block (NONE: none) and the game time a newcomer takes it: {bed, work, due} in a row. */
    static final class Vacant extends net.minecraft.world.level.saveddata.SavedData {
        static final Codec<Vacant> CODEC = Codec.LONG.listOf().xmap(l -> {
            Vacant v = new Vacant();
            v.slots.addAll(l);
            return v;
        }, v -> java.util.List.copyOf(v.slots)).fieldOf("slots").codec();
        static final net.minecraft.world.level.saveddata.SavedDataType<Vacant> TYPE = new net.minecraft.world.level.saveddata.SavedDataType<>(
                net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "town_vacant_beds"), Vacant::new, CODEC);
        final java.util.List<Long> slots = new java.util.ArrayList<>();
    }

    /** A townsman who dies leaves his bed (and work block) to a newcomer, who moves in within the week. */
    @SubscribeEvent
    static void onDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Villager villager) || !(villager.level() instanceof ServerLevel level)) return;
        long bound = villager.getData(BED);
        BlockPos bed = bound != NONE ? BlockPos.of(bound) : villager.getBrain().getMemory(MemoryModuleType.HOME)
                .filter(g -> g.dimension() == level.dimension()).map(GlobalPos::pos).orElse(null);
        if (bed == null || Towns.townAt(level, bed) == null) return; // only the towns' own folk, in their towns
        long work = villager.getData(WORK) != NONE ? villager.getData(WORK) : villager.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                .map(g -> g.pos().asLong()).orElse(NONE);
        Vacant vacant = level.getDataStorage().computeIfAbsent(Vacant.TYPE);
        for (int i = 0; i < vacant.slots.size(); i += 3) if (vacant.slots.get(i) == bed.asLong()) return; // one newcomer to a bed
        vacant.slots.addAll(java.util.List.of(bed.asLong(), work, level.getGameTime() + 24000 + level.getRandom().nextInt(WEEK - 24000)));
        vacant.setDirty();
    }

    @SubscribeEvent
    static void onLevelTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.getGameTime() % 200 == 7) arrive(level);
    }

    /** Newcomers move into the beds whose time has come. */
    static void arrive(ServerLevel level) {
        Vacant vacant = level.getDataStorage().computeIfAbsent(Vacant.TYPE);
        for (int i = vacant.slots.size() - 3; i >= 0; i -= 3) {
            BlockPos bed = BlockPos.of(vacant.slots.get(i));
            if (vacant.slots.get(i + 2) > level.getGameTime() || !level.isLoaded(bed)) continue; // waits till someone is near to see him arrive
            long work = vacant.slots.get(i + 1);
            vacant.slots.subList(i, i + 3).clear();
            vacant.setDirty();
            // the bed is gone, or someone has taken it meanwhile: nobody comes
            if (!level.getBlockState(bed).is(net.minecraft.tags.BlockTags.BEDS) || level.getPoiManager().getType(bed).isPresent()
                    && level.getPoiManager().findAll(t -> true, q -> q.equals(bed), bed, 1, net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.HAS_SPACE).findAny().isEmpty()) continue;
            Villager v = net.minecraft.world.entity.EntityTypes.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            if (v == null) continue;
            v.snapTo(bed.getX() + 0.5, bed.getY() + 0.6, bed.getZ() + 0.5, 0, 0);
            v.finalizeSpawn(level, level.getCurrentDifficultyAt(bed), net.minecraft.world.entity.EntitySpawnReason.EVENT, null);
            bind(v, bed, work == NONE ? null : BlockPos.of(work));
            level.addFreshEntity(v);
        }
    }

    /** Lane distance townsfolk plan over: vanilla's 48 ends most walks across a town short, in a blind alley. */
    static final float PATH_LENGTH = 192;

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof Villager villager) villager.getNavigation().setRequiredPathLength(PATH_LENGTH);
    }

    @SubscribeEvent
    static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Villager villager) || villager.tickCount % 20 != 3 || !(villager.level() instanceof ServerLevel level)) return;
        long bed = villager.getData(BED), work = villager.getData(WORK);
        if (bed == NONE && work == NONE) return;
        if (bed != NONE && claim(level, villager, BlockPos.of(bed), true)) villager.setData(BED, NONE);
        if (work != NONE && claim(level, villager, BlockPos.of(work), false)) villager.setData(WORK, NONE);
    }

    /**
     * Takes the bed's (or work block's) ticket and remembers it; true once settled either way (taken, or someone else
     * has it, or it is gone), false while its chunk or POI is not there yet.
     */
    private static boolean claim(ServerLevel level, Villager villager, BlockPos pos, boolean bed) {
        if (!level.isLoaded(pos)) return false;
        var poi = level.getPoiManager();
        var type = poi.getType(pos);
        if (type.isEmpty()) return villager.tickCount > 400; // not registered yet; after a while: the block is gone
        if (bed && !type.get().is(PoiTypes.HOME)) return true;
        var taken = poi.take(t -> true, (t, p) -> p.equals(pos), pos, 1);
        if (taken.isEmpty()) return true; // someone has it already
        villager.getBrain().setMemory(bed ? MemoryModuleType.HOME : MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), pos));
        return true;
    }

    private Households() {}
}
