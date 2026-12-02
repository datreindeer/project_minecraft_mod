package com.mechanical.client.map;

import com.mechanical.Mechanical;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.Equipment;
import com.mechanical.people.MagicGoods;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * The Atlas Charm's minimap, top right while the charm is in the Charm slot: a {@link MapScreen} that is never opened,
 * so the same explored land, fog, marks and facing arrow as the world map (M), at a fixed zoom, north up. Overworld only,
 * hidden with the HUD (F1). It asks the server for its few regions like the open map does, more seldom.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class Minimap {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Mechanical.MODID, "minimap");
    /** GUI pixels per block (the world map's zoom unit): 0.5 shows {@link #SIZE} * 2 = 208 blocks across. Tune here. */
    public static final float ZOOM = 0.5F;
    static final int SIZE = 104, EDGE = 4, REFRESH_TICKS = 40;
    private static MapScreen map;

    static MapScreen map() {
        return map;
    }

    private static boolean wanted(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.level.dimension() == Level.OVERWORLD
                && Equipment.get(mc.player, Accessory.CHARM).is(MagicGoods.ATLAS_CHARM.get());
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean wanted = wanted(mc);
        if (wanted && map == null) map = new MapScreen(ZOOM);
        else if (!wanted && map != null) {
            map.removed(); // its pictures are let go
            map = null;
        }
        // the open map asks for itself, and one request at a time per player is all the server takes
        if (map != null && !(mc.gui.screen() instanceof MapScreen)) map.tick();
    }

    @SubscribeEvent
    static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.EFFECTS, ID, Minimap::render);
    }

    private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (map == null || mc.gui.hud.isHidden() || mc.getDebugOverlay().showDebugScreen()) return;
        map.extractMini(g, g.guiWidth() - SIZE - EDGE, top(mc), SIZE, delta.getGameTimeDeltaPartialTick(false));
    }

    /** Below the vanilla effect icons in the top right corner: a row of good ones at y 1, bad ones at y 26, 24 high. */
    private static int top(Minecraft mc) {
        int top = EDGE + 2;
        for (MobEffectInstance e : mc.player.getActiveEffects())
            if (e.showIcon() && IClientMobEffectExtensions.of(e).isVisibleInGui(e)) top = Math.max(top, e.getEffect().value().isBeneficial() ? 29 : 55);
        return top;
    }

    private Minimap() {}
}
