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
