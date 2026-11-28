package com.mechanical;

import static com.mechanical.StationRecipe.Part.of;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mechanical.wildlife.Wildlife;
import com.mechanical.wildlife.forestbirds.ForestBirdsFauna;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Fletching table recipes: tip + shaft + fletching -> result (bows are made at the Tool Station). All unlocked from the start.
 * shortcut: hardcoded like the Tool Station recipes; move to datapack recipes if modpacks need to edit them.
 */
public final class FletchingRecipes {
    private static final TagKey<Item> ARROW_BARBS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Mechanical.MODID, "arrow_barbs"));

    /** One row per tip; any shaft and any fletching of {@link ArrowParts} fits (FletchingMenu, {@link #variant}). */
    public static final List<StationRecipe> ALL = List.of(
            arrow(() -> Items.ARROW, of(() -> Items.FLINT, 1)),
            arrow(() -> Mechanical.BONE_ARROW.get(), of(() -> Mechanical.FISH_BONES.get(), 1, () -> Items.BONE)),
            // any claw or fang barbs an arrow: bear claw, eagle talon, hyena, centipede and sand viper fangs
            arrow(() -> Mechanical.BARBED_ARROW.get(), of(ARROW_BARBS, () -> Wildlife.BEAR_CLAW.get(), 1)),
            // bronze: four ground Bronze Arrowheads (one cast) on four shafts; a Poor Bronze head makes poor arrows (Bronze.inheritPoor)
            arrow(() -> Bronze.BRONZE_ARROW.get(), of(() -> Bronze.BRONZE_ARROWHEAD.get(), 4)),
            // iron: four forged Iron Bolt Heads (one ingot) on four short shafts, crossbow bolts
            arrow(() -> Smithing.IRON_BOLT.get(), of(() -> Smithing.IRON_BOLT_HEAD.get(), 4)),
            // the crossbows' other bolts: cast bronze heads (a Poor Bronze head makes poor bolts) and forged steel ones
            arrow(() -> Smithing.BRONZE_BOLT.get(), of(() -> Bronze.BRONZE_BOLT_HEAD.get(), 4)),
            arrow(() -> Smithing.STEEL_BOLT.get(), of(() -> Smithing.STEEL_BOLT_HEAD.get(), 4)),
            StationRecipe.of(() -> Mechanical.FIRE_ARROW.get(), 1, of(() -> Mechanical.TALLOW.get(), 1), of(() -> Items.ARROW, 1), of(() -> Mechanical.TWINE.get(), 1), null));

    private static StationRecipe arrow(Supplier<Item> result, StationRecipe.Part tip) {
        return StationRecipe.of(result, 4, tip, of(() -> Items.STICK, 1), of(() -> Items.FEATHER, 1), null);
    }

    /** True for the rows whose shaft and fletching are a choice (not the Fire Arrow, which coats a finished flint arrow). */
    public static boolean dynamic(StationRecipe row) {
        return row.result().get() != Mechanical.FIRE_ARROW.get();
    }

    /**
     * A row made with this shaft and fletching. A flint tip with eagle or owl vanes is the Eagle-Fletched or Silent Arrow;
     * feathers that go further make 6, but never more arrows than there are tips (the metal ones stay at 4).
     */
    public static StationRecipe variant(StationRecipe row, Item shaft, Item fletching) {
        Item result = row.result().get(), kind = ArrowParts.kind(fletching);
        if (result == Items.ARROW && kind == ForestBirdsFauna.EAGLE_FEATHER.get()) result = ForestBirdsFauna.EAGLE_FLETCHED_ARROW.get();
        else if (result == Items.ARROW && kind == ForestBirdsFauna.OWL_FEATHER.get()) result = ForestBirdsFauna.SILENT_ARROW.get();
        Item made = result;
        int count = row.parts().get(0).count() == 1 ? ArrowParts.yield(fletching) : row.count();
        return StationRecipe.of(() -> made, count, row.parts().get(0), of(() -> shaft, 1), of(() -> fletching, 1), null);
    }

    /** The rows plus the flint arrows other feathers make, for the recipe viewer. */
    public static List<StationRecipe> shown() {
        List<StationRecipe> out = new ArrayList<>(ALL);
        for (Item fletching : ArrowParts.fletchings()) if (fletching != Items.FEATHER) out.add(variant(ALL.get(0), Items.STICK, fletching));
        return out;
    }

    private FletchingRecipes() {}
}
