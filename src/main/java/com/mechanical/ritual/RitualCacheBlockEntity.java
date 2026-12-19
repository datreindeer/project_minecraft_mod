package com.mechanical.ritual;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A Ritual Cache's shares: per player UUID the reward he won, opened as a chest that holds only his own; to anyone
 * else the cache is sealed. A share he has emptied is gone when he closes it, and the cache with the last one.
 */
public class RitualCacheBlockEntity extends BlockEntity {
    public static final int SIZE = 27;
    private static final Component TITLE = Component.translatable("container.mechanical.ritual_cache");

    record Saved(UUID owner, List<ItemStack> items) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.CODEC.fieldOf("owner").forGetter(Saved::owner),
                ItemStack.CODEC.listOf().fieldOf("items").forGetter(Saved::items)).apply(i, Saved::new));
    }

    private final Map<UUID, Share> shares = new LinkedHashMap<>();

    public RitualCacheBlockEntity(BlockPos pos, BlockState state) {
        super(RitualBlocks.CACHE_ENTITY.get(), pos, state);
    }

    /** One player's share: a chest's worth; changes are saved with the cache, closing it may clear it away. */
    final class Share extends SimpleContainer {
        Share() {
            super(SIZE);
        }

        @Override
        public void setChanged() {
            RitualCacheBlockEntity.this.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return !isRemoved() && Container.stillValidBlockEntity(RitualCacheBlockEntity.this, player);
        }

        @Override
        public void stopOpen(ContainerUser user) {
            closed();
        }
    }

    /** Adds this player's reward (to his share, if he has one here already). */
    public void give(UUID player, List<ItemStack> items) {
        Share share = shares.computeIfAbsent(player, u -> new Share());
        for (ItemStack s : items) {
            ItemStack left = share.addItem(s.copy());
            if (!left.isEmpty() && level instanceof ServerLevel sl) // shortcut: a full share spills; rolls are ~10 stacks, far under 27
                net.minecraft.world.Containers.dropItemStack(sl, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, left);
        }
        setChanged();
    }

    public @Nullable Container share(UUID player) {
        return shares.get(player);
    }

    public boolean canOpen(Player player) {
        return shares.containsKey(player.getUUID());
    }

    /** His share opens; anyone else hears the lock. */
    public void open(ServerPlayer player) {
        Share share = shares.get(player.getUUID());
        if (share == null) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.ritual.cache_sealed"));
            level.playSound(null, worldPosition, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1.0F, 0.6F);
            return;
        }
        level.playSound(null, worldPosition, SoundEvents.ENDER_CHEST_OPEN, SoundSource.BLOCKS, 0.8F, 0.6F);
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> ChestMenu.threeRows(id, inventory, share), TITLE));
    }

    /** Emptied shares go; the cache crumbles to ash once none is left. */
    void closed() {
        shares.values().removeIf(SimpleContainer::isEmpty);
        setChanged();
        if (shares.isEmpty() && level instanceof ServerLevel sl && !isRemoved()) {
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 0.6, worldPosition.getZ() + 0.5, 14, 0.3, 0.3, 0.3, 0.02);
            sl.sendParticles(ParticleTypes.FLAME, worldPosition.getX() + 0.5, worldPosition.getY() + 0.6, worldPosition.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.02);
            sl.playSound(null, worldPosition, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 0.8F, 1.2F);
            sl.removeBlock(worldPosition, false);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        List<Saved> saved = new ArrayList<>();
        shares.forEach((u, s) -> saved.add(new Saved(u, s.getItems().stream().filter(i -> !i.isEmpty()).toList())));
        output.store("shares", Saved.CODEC.listOf(), saved);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        shares.clear();
        input.read("shares", Saved.CODEC.listOf()).ifPresent(list -> {
            for (Saved s : list) {
                Share share = new Share();
                s.items().forEach(share::addItem);
                shares.put(s.owner(), share);
            }
        });
    }
}
