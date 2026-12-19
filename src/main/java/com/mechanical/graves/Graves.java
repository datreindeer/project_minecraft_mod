package com.mechanical.graves;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.clan.Downed;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.Equipment;
import com.mechanical.rift.Rift;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * Graves and ghost form (#38, docs/graves-plan.md). A player's death outside the Rift (rift.Rift keeps its own grave),
 * not in creative and without keepInventory, puts everything that would drop (inventory, armour, worn accessories) and
 * the XP vanilla would drop into a {@link Gravestone} where they died, or the nearest free spot on solid ground
 * ({@link #spot}). Only the owner opens it ({@link #claim}): worn things back to their empty slots, the rest to the
 * inventory, overflow on the ground; then it is gone. The player wakes as a ghost (clan.Downed.GHOSTS) and, while one,
 * sees a trail of lights to the newest grave in that dimension ({@link #trail}). Where the graves are is kept in {@link Index}
 * (saved with the overworld); what is in one, in its block entity. Assets and lang: scripts/gen_graves.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Graves {
    public static final DeferredBlock<Gravestone> GRAVESTONE = Mechanical.BLOCKS.registerBlock("gravestone", Gravestone::new,
            p -> p.mapColor(MapColor.STONE).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE).sound(SoundType.STONE)
                    .noOcclusion().isValidSpawn((s, l, pos, e) -> false));
    public static final Supplier<BlockEntityType<Gravestone.Entity>> ENTITY = Mechanical.BLOCK_ENTITIES.register("gravestone",
            () -> new BlockEntityType<>(Gravestone.Entity::new, GRAVESTONE.get()));
    static final String CLAIMED = "stone_age/back_for_what_was_mine";
    /** How far round the place of death a free spot is looked for; how far the trail reaches; how often it is drawn. */
    static final int SEARCH = 8, TRAIL = 32, TRAIL_EVERY = 10;
    /** The ghost's hidden Slow Falling, renewed while it lasts (so it wears off by itself if the ghost state is lost). */
    static final int HOVER = 60;

    /** Players whose death just left a grave, until they respawn (Downed.onRespawn makes them ghosts). */
    public static final Set<UUID> FRESH = new HashSet<>();
    /** The XP a dying player would have dropped, between the XP drop event and the drops event of the same death. */
    static final Map<UUID, Integer> XP = new HashMap<>();

    public static void init() {}

    /** Does this player's death leave a grave? */
    static boolean buries(ServerPlayer sp) {
        return !sp.isCreative() && !sp.isSpectator() && !sp.level().getGameRules().get(GameRules.KEEP_INVENTORY) && !Rift.inRift(sp.level());
    }

    // ---------------------------------------------------------------- dying

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onXp(LivingExperienceDropEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || !buries(sp)) return;
        XP.put(sp.getUUID(), event.getDroppedExperience());
        event.setDroppedExperience(0);
    }

    /** Last of all drop handlers, so it takes whatever the others left in the list. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        Integer xp = XP.remove(sp.getUUID());
        if (!buries(sp)) return;
        List<ItemStack> items = new ArrayList<>();
        for (ItemEntity drop : event.getDrops()) if (!drop.getItem().isEmpty()) items.add(drop.getItem().copy());
        int exp = xp == null ? 0 : xp;
        if (items.isEmpty() && exp <= 0) return;
        ServerLevel level = sp.level();
        BlockPos at = spot(level, com.mechanical.ritual.Ritual.graveSpot(sp)); // in a ritual: just outside its barrier
        bury(level, at, sp.getDirection().getOpposite(), sp, items, exp);
        event.setCanceled(true);
        FRESH.add(sp.getUUID());
        sp.sendSystemMessage(Component.translatable("message.mechanical.grave.buried", at.getX(), at.getY(), at.getZ()));
    }

    static void bury(ServerLevel level, BlockPos at, Direction facing, ServerPlayer owner, List<ItemStack> items, int xp) {
        level.setBlock(at, GRAVESTONE.get().defaultBlockState().setValue(Gravestone.FACING, facing), Block.UPDATE_ALL);
        if (level.getBlockEntity(at) instanceof Gravestone.Entity g) g.fill(owner.getUUID(), owner.getName().getString(), items, xp);
        Index.get(level.getServer()).add(owner.getUUID(), GlobalPos.of(level.dimension(), at));
    }

    /**
     * Where the grave goes: where they died if a grave stands there (free, no fluid, solid ground under it), else the
     * nearest such spot within {@link #SEARCH}. Failing that (deep water, lava, the void) on top of that column, on a
     * cobblestone of its own if there is nothing solid under it (in the void: the world's floor).
     */
    static BlockPos spot(ServerLevel level, BlockPos died) {
        int min = level.getMinY() + 1, max = level.getMaxY() - 1;
        BlockPos start = died;
        if (died.getY() < min || died.getY() > max)
            start = new BlockPos(died.getX(), Mth.clamp(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, died.getX(), died.getZ()), min, max), died.getZ());
        if (fits(level, start, min, max)) return start;
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(start.offset(-SEARCH, -SEARCH, -SEARCH), start.offset(SEARCH, SEARCH, SEARCH))) {
            double d = p.distSqr(start);
            if (d < bestD && fits(level, p, min, max)) {
                best = p.immutable();
                bestD = d;
            }
        }
        if (best != null) return best;
        BlockPos top = new BlockPos(start.getX(), Mth.clamp(level.getHeight(Heightmap.Types.MOTION_BLOCKING, start.getX(), start.getZ()), min, max), start.getZ());
        BlockState under = level.getBlockState(top.below());
        if (under.canBeReplaced()) level.setBlock(top.below(), Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
        return top;
    }

    static boolean fits(ServerLevel level, BlockPos p, int min, int max) {
        if (p.getY() < min || p.getY() > max) return false;
        BlockState s = level.getBlockState(p);
        return s.canBeReplaced() && s.getFluidState().isEmpty() && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP);
    }

    // ---------------------------------------------------------------- claiming

    /** {@code player} right-clicks the grave at {@code pos}: the owner gets it all back and the grave is gone; true if so. */
    static boolean claim(ServerLevel level, BlockPos pos, ServerPlayer player) {
        if (!(level.getBlockEntity(pos) instanceof Gravestone.Entity g)) return false;
        if (g.owner == null || !g.owner.equals(player.getUUID())) {
            player.sendOverlayMessage(g.owner == null ? Component.translatable("message.mechanical.grave.nameless")
                    : Component.translatable("message.mechanical.grave.not_yours", g.ownerName));
            level.playSound(null, pos, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.6F, 0.6F);
            return false;
        }
        List<ItemStack> items = g.take();
        int xp = g.xp;
        g.xp = 0;
        for (ItemStack stack : items) giveBack(level, pos, player, stack);
        if (xp > 0) player.giveExperiencePoints(xp);
        level.removeBlock(pos, false);
        Downed.endSpirit(player);
        FirePit.award(player, CLAIMED);
        Vec3 c = Vec3.atCenterOf(pos);
        level.playSound(null, pos, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 1.0F, 0.9F);
        level.playSound(null, pos, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.BLOCKS, 0.8F, 0.8F);
        level.sendParticles(ParticleTypes.SOUL, c.x, c.y, c.z, 8, 0.3, 0.3, 0.3, 0.03);
        player.sendOverlayMessage(Component.translatable("message.mechanical.grave.claimed"));
        return true;
    }

    /** Armour and accessories to their slot if it is empty, the rest to the inventory, what doesn't fit on the ground. */
    static void giveBack(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        EquipmentSlot slot = player.getEquipmentSlotForItem(stack);
        if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && player.getItemBySlot(slot).isEmpty()) {
            player.setItemSlot(slot, stack);
            return;
        }
        Accessory worn = Equipment.freeSlotFor(player, stack);
        if (worn != null) {
            Equipment.of(player).setItem(worn.ordinal(), stack.split(1));
            if (stack.isEmpty()) return;
        }
        player.getInventory().add(stack);
        if (!stack.isEmpty()) Block.popResource(level, pos, stack);
    }

    // ---------------------------------------------------------------- the ghost

    /** Server, each tick of a ghost (from Downed.tick): hovering, the grave still there, the trail. */
    public static void ghostTick(ServerPlayer sp, long now) {
        MobEffectInstance hover = sp.getEffect(MobEffects.SLOW_FALLING);
        if (hover == null || hover.getDuration() < HOVER / 2) sp.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, HOVER, 0, true, false, false));
        sp.resetFallDistance();
        if (now % 20 == 0 && Index.get(sp.level().getServer()).of(sp.getUUID()).isEmpty()) {
            Downed.endSpirit(sp); // no grave left: no ghost
            return;
        }
        if (now % TRAIL_EVERY == 0) trail(sp, now);
    }

    /** The ghost form ended: the hidden Slow Falling goes (a potion's stays). */
    public static void unhover(ServerPlayer sp) {
        MobEffectInstance hover = sp.getEffect(MobEffects.SLOW_FALLING);
        if (hover != null && hover.isAmbient() && !hover.isVisible()) sp.removeEffect(MobEffects.SLOW_FALLING);
    }

    /** The newest of this player's graves in his dimension, or null. */
    static @Nullable BlockPos newest(ServerPlayer sp) {
        List<GlobalPos> graves = Index.get(sp.level().getServer()).of(sp.getUUID());
        for (int i = graves.size() - 1; i >= 0; i--) if (graves.get(i).dimension() == sp.level().dimension()) return graves.get(i).pos();
        return null;
    }

    /**
     * Lights only this player sees: dots on the ground from him towards the grave, {@link #TRAIL} blocks at most, creeping
     * towards it from one drawing to the next, and a soft column over the grave once it is that near.
     */
    static int trail(ServerPlayer sp, long now) {
        BlockPos grave = newest(sp);
        if (grave == null) return 0;
        ServerLevel level = sp.level();
        if (level.isLoaded(grave) && !level.getBlockState(grave).is(GRAVESTONE.get())) {
            Index.get(level.getServer()).remove(sp.getUUID(), GlobalPos.of(level.dimension(), grave)); // gone some other way
            return 0;
        }
        Vec3 from = sp.position(), to = Vec3.atBottomCenterOf(grave);
        double dx = to.x - from.x, dz = to.z - from.z, dist = Math.sqrt(dx * dx + dz * dz);
        int sent = 0, y = sp.getBlockY();
        double phase = (now / TRAIL_EVERY % 4) * 0.5;
        for (double d = 1.5 + phase; d < Math.min(TRAIL, dist - 0.5); d += 2.0) {
            double x = from.x + dx / dist * d, z = from.z + dz / dist * d;
            BlockPos at = BlockPos.containing(x, y, z);
            if (!level.isLoaded(at)) break;
            y = ground(level, at);
            level.sendParticles(sp, ParticleTypes.END_ROD, true, true, x, y + 0.2, z, 1, 0.04, 0.02, 0.04, 0.0);
            sent++;
        }
        if (dist <= TRAIL) {
            level.sendParticles(sp, ParticleTypes.END_ROD, true, true, to.x, to.y + 1.3, to.z, 2, 0.12, 0.35, 0.12, 0.01);
            sent++;
        }
        return sent;
    }

    /** The ground's height near {@code at}: the first free block over a solid one, from 2 above down to 4 below; else as it was. */
    static int ground(ServerLevel level, BlockPos at) {
        for (int dy = 2; dy >= -4; dy--) {
            BlockPos p = at.above(dy);
            if (!level.getBlockState(p).isSolid() && level.getBlockState(p.below()).isSolid()) return p.getY();
        }
        return at.getY();
    }

    // ---------------------------------------------------------------- where the graves are

    /** Owner -> where his graves stand, oldest first. Saved with the overworld. */
    public static final class Index extends SavedData {
        private static final Codec<Index> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, GlobalPos.CODEC.listOf()).xmap(Index::new, i -> i.graves);
        private static final SavedDataType<Index> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "graves"),
                () -> new Index(Map.of()), CODEC);
        private final Map<UUID, List<GlobalPos>> graves = new HashMap<>();

        private Index(Map<UUID, List<GlobalPos>> saved) {
            saved.forEach((k, v) -> graves.put(k, new ArrayList<>(v)));
        }

        public static Index get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        public List<GlobalPos> of(UUID owner) {
            return graves.getOrDefault(owner, List.of());
        }

        void add(UUID owner, GlobalPos at) {
            graves.computeIfAbsent(owner, k -> new ArrayList<>()).add(at);
            setDirty();
        }

        void remove(UUID owner, GlobalPos at) {
            List<GlobalPos> list = graves.get(owner);
            if (list == null || !list.remove(at)) return;
            if (list.isEmpty()) graves.remove(owner);
            setDirty();
        }
    }

    private Graves() {}
}
