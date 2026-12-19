package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mechanical.Coins;
import com.mojang.serialization.Codec;

import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The steward's vault (docs/town-life-plan.md, phase 3): one chest of {@link #SLOTS} slots per player, the same in every town (it is
 * kept in the world's SavedData, not in a town), for {@link #FEE} Copper each time something is put in. What is in it is the
 * player's whatever happens to them. The steward also changes coins at Coins' own rates, as the old towns' mayors did.
 */
public final class TownVault {
    static final int SLOTS = 27, FEE = 1;

    static final class Vaults extends SavedData {
        static final Codec<Vaults> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, ItemContainerContents.CODEC).xmap(m -> {
            Vaults v = new Vaults();
            v.chests.putAll(m);
            return v;
        }, v -> v.chests).fieldOf("vaults").codec();
        static final SavedDataType<Vaults> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(MODID, "town_vaults"), Vaults::new, CODEC);
        final Map<UUID, ItemContainerContents> chests = new HashMap<>();

        static Vaults get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }
    }

    /**
     * The player's vault as a chest: what changes is written back at once. Anything put in (a slot that holds more than before)
     * costs {@link #FEE} Copper; nothing goes in from a player with no coin.
     */
    static SimpleContainer chest(ServerLevel level, Player player) {
        Vaults vaults = Vaults.get(level);
        NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        vaults.chests.getOrDefault(player.getUUID(), ItemContainerContents.EMPTY).copyInto(items);
        int[] had = new int[SLOTS];
        SimpleContainer c = new SimpleContainer(SLOTS) {
            @Override
            public boolean canPlaceItem(int slot, ItemStack stack) {
                return player.isCreative() || Coins.worth(player) >= FEE;
            }

            @Override
            public void setChanged() {
                super.setChanged();
                boolean in = false;
                for (int i = 0; i < SLOTS; i++) {
                    in |= getItem(i).getCount() > had[i];
                    had[i] = getItem(i).getCount();
                }
                if (in && !player.isCreative()) Coins.pay(player, FEE);
                vaults.chests.put(player.getUUID(), ItemContainerContents.fromItems(getItems()));
                vaults.setDirty();
            }
        };
        for (int i = 0; i < SLOTS; i++) {
            c.getItems().set(i, items.get(i)); // not setItem: filling it is no deposit
            had[i] = items.get(i).getCount();
        }
        return c;
    }

    static void open(ServerPlayer player) {
        SimpleContainer c = chest((ServerLevel) player.level(), player);
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> ChestMenu.threeRows(id, inv, c), Component.translatable("container.mechanical.town_vault")));
        Towns.award(player, "town_vault");
    }

    /** Copper to Silver to Gold and back at Coins' own rates, never out (as TownMayor). */
    static MerchantOffers exchange() {
        var c = Coins.COPPER_COIN.get();
        var s = Coins.SILVER_COIN.get();
        var g = Coins.GOLD_COIN.get();
        MerchantOffers out = new MerchantOffers();
        out.add(new MerchantOffer(new ItemCost(c, Coins.SILVER_IN_COPPER), new ItemStack(s), Integer.MAX_VALUE, 0, 0));
        out.add(new MerchantOffer(new ItemCost(s, Coins.GOLD_IN_SILVER), new ItemStack(g), Integer.MAX_VALUE, 0, 0));
        out.add(new MerchantOffer(new ItemCost(g, 1), new ItemStack(s, Coins.GOLD_IN_SILVER), Integer.MAX_VALUE, 0, 0));
        out.add(new MerchantOffer(new ItemCost(s, 1), new ItemStack(c, Coins.SILVER_IN_COPPER), Integer.MAX_VALUE, 0, 0));
        return out;
    }

    private TownVault() {}
}
