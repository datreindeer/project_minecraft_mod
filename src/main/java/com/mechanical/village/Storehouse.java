package com.mechanical.village;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * A town's storehouse (docs/villages-plan.md phase 7): the chests by its door, where the workers bring their logs, stone
 * and finds. Twice a day it tops up the traders: a trader whose wares have run low gets new stock early, paid for out of
 * the storehouse. Taking from its chests is theft like any town chest (Towns).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Storehouse extends SavedData {
    /** Goods the storehouse gives for one trader's early restock; how far round its spot its chests may stand. */
    static final int PER_RESTOCK = 6, REACH = 3;

    private static final Codec<Storehouse> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, BlockPos.CODEC).xmap(Storehouse::new, s -> s.stores);
    private static final SavedDataType<Storehouse> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "town_storehouses"),
            () -> new Storehouse(Map.of()), CODEC);
    private final Map<UUID, BlockPos> stores;

    private Storehouse(Map<UUID, BlockPos> stores) {
        this.stores = new HashMap<>(stores);
    }

    Map<UUID, BlockPos> stores() {
        return stores;
    }

    static Storehouse get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** Remembers where a town keeps its stores (its workers tell it). */
    static void register(ServerLevel level, UUID town, BlockPos store) {
        Storehouse s = get(level);
        if (!store.equals(s.stores.put(town, store.immutable()))) s.setDirty();
    }

    static List<Container> chests(ServerLevel level, BlockPos store) {
        List<Container> out = new java.util.ArrayList<>();
        if (!level.isLoaded(store)) return out;
        for (BlockPos p : BlockPos.betweenClosed(store.offset(-REACH, -1, -REACH), store.offset(REACH, 2, REACH)))
            if (level.getBlockEntity(p) instanceof Container c) out.add(c);
        return out;
    }

    /** Puts what a worker brings into the storehouse's chests; what does not fit is left on the floor by them. */
    static void put(ServerLevel level, BlockPos store, List<ItemStack> goods) {
        List<Container> chests = chests(level, store);
        for (ItemStack g : goods) {
            ItemStack rest = g.copy();
            for (Container c : chests) {
                if (rest.isEmpty()) break;
                rest = HopperBlockEntity.addItem(null, c, rest, null);
            }
            if (!rest.isEmpty()) Containers.dropItemStack(level, store.getX() + 0.5, store.getY() + 0.5, store.getZ() + 0.5, rest);
        }
    }

    /** Takes {@code count} goods of any kind from the chests, if they hold that many. */
    static boolean pay(ServerLevel level, BlockPos store, int count) {
        List<Container> chests = chests(level, store);
        int have = 0;
        for (Container c : chests) for (int i = 0; i < c.getContainerSize(); i++) have += c.getItem(i).getCount();
        if (have < count) return false;
        int left = count;
        for (Container c : chests)
            for (int i = 0; i < c.getContainerSize() && left > 0; i++) {
                ItemStack s = c.getItem(i);
                int n = Math.min(left, s.getCount());
                if (n == 0) continue;
                s.shrink(n);
                left -= n;
                c.setChanged();
            }
        return true;
    }

    /** At mid morning and mid afternoon, traders in towns with full stores get fresh stock early. */
    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        long t = Math.floorMod(level.getOverworldClockTime(), 24000L);
        if (t != 3000 && t != 9000) return;
        Storehouse data = get(level);
        data.stores.forEach((town, store) -> {
            if (!level.isLoaded(store)) return;
            for (Villager v : level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(store).inflate(80, 32, 80))) {
                if (v.getOffers().stream().noneMatch(o -> o.isOutOfStock())) continue;
                var here = Towns.tribeAt(level, v.blockPosition());
                if (here == null || !here.id.equals(town) || !pay(level, store, PER_RESTOCK)) continue;
                v.restock();
            }
        });
    }
}
