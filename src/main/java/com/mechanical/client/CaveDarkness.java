package com.mechanical.client;

import com.mechanical.CaveDark;
import com.mechanical.Mechanical;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Tracks whether the local player is underground ({@link CaveDark}) and fades it; DarkNightsMixin reads {@link #strength}.
 * Also whether the player is in the Underworld (below y -80 of the deep overworld, worldgen.Deep), where the caverns' own
 * faint red glow (the nether biomes' ambient light colour, gen_deep.py) is left on: {@link #underworld}.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CaveDarkness {
    private static boolean underground;
    private static float fade, underworldFade;
    /** Dev only: CaveShots turns the effect off for before/after pictures. */
    public static boolean harnessOff;

    /** Under ground by CaveDark's rule (the ambience follows it, whether or not the darkness is shown). */
    public static boolean underground() {
        return underground;
    }

    public static float strength() {
        return harnessOff ? 0 : CaveDark.strength(fade);
    }

    /** 0 .. 1 (eased): how far the Underworld's glow has faded in. */
    public static float underworld() {
        return harnessOff ? 0 : CaveDark.strength(underworldFade);
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.level.dimensionType().hasSkyLight()) {
            underground = false;
            fade = underworldFade = 0;
            return;
        }
        BlockPos eye = BlockPos.containing(mc.player.getEyePosition());
        int depth = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, eye.getX(), eye.getZ()) - eye.getY();
        // shortcut: water counts as surface for the heightmap, so deep sea floors would go black; diving never counts as underground
        boolean wet = mc.player.isEyeInFluid(FluidTags.WATER);
        underground = !wet && CaveDark.underground(underground, mc.level.getBrightness(LightLayer.SKY, eye), depth);
        fade = CaveDark.step(fade, underground);
        underworldFade = CaveDark.step(underworldFade, com.mechanical.worldgen.Deep.inUnderworld(mc.level, mc.player.getEyeY()));
    }

    private CaveDarkness() {}
}
