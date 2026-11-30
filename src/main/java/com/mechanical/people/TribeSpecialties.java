package com.mechanical.people;

import java.util.List;
import java.util.Optional;

import com.mechanical.Farming;
import com.mechanical.Foraging;
import com.mechanical.Mechanical;
import com.mechanical.Preserving;
import com.mechanical.wildlife.Wildlife;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * Each tribe's elders barter mostly in what their tribe is best at ({@link Tribe.Specialty}): woodworkers sell rough logs,
 * firewood and bark, stoneworkers flint, stone and stone tools, hunters meat, hides, furs and hunting gear, fishers fish
 * and fishing gear, gatherers berries, mushrooms, fibre and dried food, toolmakers knapped flint tools and arrows. What
 * they ask in return is what such a tribe is short of. An elder offers {@link #OWN} of their tribe's goods and
 * {@link #OTHER} of the common barter (more of both in a trading tribe).
 */
final class TribeSpecialties {
    static final int OWN = 5, OTHER = 2, OWN_TRADERS = 7, OTHER_TRADERS = 3;

    private TribeSpecialties() {}

    private static MerchantOffer offer(Item cost, int n, ItemStack result, int uses) {
        return new MerchantOffer(new ItemCost(cost, n), result, uses, 0, 0);
    }

    private static MerchantOffer offer(Item cost, int n, Item cost2, int n2, ItemStack result, int uses) {
        return new MerchantOffer(new ItemCost(cost, n), Optional.of(new ItemCost(cost2, n2)), result, uses, 0, 0);
    }

    private static ItemStack of(Item item, int n) {
        return new ItemStack(item, n);
    }

    /** Everything a tribe of this speciality may offer; each elder gets a handful (Tribesperson#getOffers). */
    static List<MerchantOffer> offers(Tribe.Specialty specialty) {
        Item hide = Mechanical.RAW_HIDE.get(), scraped = Mechanical.SCRAPED_HIDE.get(), cordage = Mechanical.CORDAGE.get(), flint = Items.FLINT;
        Item venison = Wildlife.COOKED_VENISON_SCRAPS.get(), logs = Mechanical.ROUGH_LOGS.get("oak").get(), stone = Mechanical.STONE_CHUNK.get();
        Item raspberry = Foraging.BERRIES.get("raspberry").get(), fibre = Mechanical.PLANT_FIBRE.get(), sinew = Wildlife.SINEW.get();
        return switch (specialty) {
            case WOODWORKERS -> List.of(
                    offer(cordage, 6, of(logs, 6), 6),
                    offer(hide, 3, of(Mechanical.ROUGH_LOGS.get("spruce").get(), 8), 6),
                    offer(venison, 4, of(Mechanical.FIREWOOD.get("oak").get(), 16), 8),
                    offer(flint, 6, of(Mechanical.BARKS.get("oak").get(), 12), 6),
                    offer(scraped, 2, of(Mechanical.BARKS.get("birch").get(), 12), 6),
                    offer(stone, 12, of(Items.STICK, 24), 8),
                    offer(hide, 4, of(Mechanical.BARK_BASKET.get(), 1), 2),
                    offer(sinew, 3, of(Mechanical.WALKING_STAFF.get(), 1), 2));
            case STONEWORKERS -> List.of(
                    offer(cordage, 4, of(flint, 10), 8),
                    offer(hide, 3, of(stone, 16), 8),
                    offer(logs, 6, of(Mechanical.GRANITE_CHUNK.get(), 12), 6),
                    offer(venison, 6, of(Mechanical.FLINT_PICKAXE.get(), 1), 2),
                    offer(hide, 6, of(Mechanical.CRUDE_STONE_PICKAXE.get(), 1), 2),
                    offer(scraped, 3, of(Mechanical.CRUDE_STONE_AXE.get(), 1), 2),
                    offer(raspberry, 12, of(Mechanical.DIORITE_CHUNK.get(), 12), 6),
                    offer(fibre, 16, of(Mechanical.ANDESITE_CHUNK.get(), 12), 6));
            case HUNTERS -> List.of(
                    offer(raspberry, 10, of(venison, 6), 8),
                    offer(cordage, 6, of(hide, 3), 6),
                    offer(flint, 10, of(Mechanical.FLINT_SPEAR.get(), 1), 2),
                    offer(sinew, 3, cordage, 2, of(Mechanical.CRUDE_BOW.get(), 1), 2),
                    offer(logs, 8, of(sinew, 3), 4),
                    offer(scraped, 6, of(Mechanical.FUR_HOOD.get(), 1), 1),
                    offer(stone, 12, of(Preserving.VENISON_JERKY.get(), 4), 6),
                    offer(fibre, 12, of(Mechanical.BONE_ARROW.get(), 12), 6));
            case FISHERS -> List.of(
                    offer(cordage, 6, of(Mechanical.WHOLE_COD.get(), 4), 8),
                    offer(hide, 4, of(Mechanical.WHOLE_SALMON.get(), 4), 6),
                    offer(Wildlife.ANTLER.get(), 2, of(Mechanical.BONE_FISH_HOOK.get(), 3), 4),
                    offer(logs, 6, of(Mechanical.CRUDE_FISHING_ROD.get(), 1), 2),
                    offer(sinew, 3, of(Mechanical.BONE_HOOK_FISHING_ROD.get(), 1), 2),
                    offer(raspberry, 12, of(Preserving.DRIED_FISH.get(), 4), 6),
                    offer(stone, 10, of(Preserving.SMOKED_FISH.get(), 3), 6),
                    offer(fibre, 16, of(Preserving.STOCKFISH.get(), 2), 4));
            case GATHERERS -> List.of(
                    offer(hide, 3, of(raspberry, 12), 8),
                    offer(cordage, 4, of(Foraging.BERRIES.get("blueberry").get(), 12), 8),
                    offer(flint, 8, of(Foraging.MUSHROOM_ITEMS.get("chanterelle").get(), 6), 6),
                    offer(stone, 8, of(Preserving.DRIED_BERRIES.get(), 8), 6),
                    offer(logs, 6, of(fibre, 32), 8),
                    offer(scraped, 2, of(Preserving.DRIED_MUSHROOMS.get(), 6), 6),
                    offer(venison, 4, of(Mechanical.TWINE.get(), 6), 8),
                    offer(hide, 2, of(Farming.PEAS.get(), 6), 4));
            case TOOLMAKERS -> List.of(
                    offer(hide, 4, of(Mechanical.FLINT_KNIFE.get(), 1), 3),
                    offer(logs, 10, of(Mechanical.FLINT_AXE.get(), 1), 2),
                    offer(hide, 8, of(Mechanical.FLINT_PICKAXE.get(), 1), 2),
                    offer(cordage, 6, of(Mechanical.FLINT_SHOVEL.get(), 1), 2),
                    offer(venison, 6, of(Mechanical.FLINT_HOE.get(), 1), 2),
                    offer(sinew, 4, of(Mechanical.BARBED_ARROW.get(), 12), 4),
                    offer(Wildlife.ANTLER.get(), 2, of(Mechanical.BONE_NEEDLE.get(), 2), 4),
                    offer(scraped, 3, of(Farming.FLINT_SICKLE.get(), 1), 2));
        };
    }
}
