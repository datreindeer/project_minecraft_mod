package com.mechanical.client;

import com.mechanical.Mechanical;

import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Rarity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

/**
 * Item tooltips framed by rarity: bronze (uncommon), silver with aqua stones (rare), gold with violet stones and a
 * crest (epic). Enchanting raises an item's rarity, so enchanted gear gets the better frame. Sprites come from
 * scripts/gen_gui_textures.py (rarity_tooltips); an item with its own tooltip style keeps it.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class RarityTooltips {
    private static final Identifier CREST = Identifier.fromNamespaceAndPath(Mechanical.MODID, "tooltip/epic_crest");

    private RarityTooltips() {}

    @SubscribeEvent
    static void onTexture(RenderTooltipEvent.Texture event) {
        if (event.getOriginalTexture() != null || event.getItemStack().isEmpty()) return;
        Rarity rarity = event.getItemStack().getRarity();
        if (rarity == Rarity.COMMON) return;
        event.setTexture(Identifier.fromNamespaceAndPath(Mechanical.MODID, rarity.getSerializedName()));
        if (rarity == Rarity.EPIC) {
            int w = 0;
            for (ClientTooltipComponent line : event.getComponents()) w = Math.max(w, line.getWidth(event.getFont()));
            // the box is centred on x + w / 2 and its 9 px margin starts 12 px above y; the crest meets the gold band
            event.getGraphics().blitSprite(RenderPipelines.GUI_TEXTURED, CREST, event.getX() + w / 2 - 15, event.getY() - 17, 31, 11);
        }
    }
}
