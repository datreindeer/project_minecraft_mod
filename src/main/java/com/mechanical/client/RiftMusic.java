package com.mechanical.client;

import com.mechanical.Mechanical;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;

/**
 * The Rift's own song, looping for as long as you are inside, under the Jukebox/Note Blocks slider. The game's own music
 * is held quiet there. The file (assets/mechanical/sounds/rift/theme.ogg) is the user's and is not in git; it is made
 * with: ffmpeg -i Dishonored-Dead.opus -vn -c:a libvorbis -q:a 4 theme.ogg
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class RiftMusic {
    private static final SoundEvent THEME = SoundEvent.createVariableRangeEvent(
            Identifier.fromNamespaceAndPath(Mechanical.MODID, "rift.music"));
    /** Ticks to fade all the way in, and out again. */
    private static final int FADE_IN = 100, FADE_OUT = 60;

    private static Theme playing;

    private static final class Theme extends AbstractTickableSoundInstance {
        Theme() {
            super(THEME, SoundSource.RECORDS, RandomSource.create());
            looping = true;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = 0.001F; // the engine refuses to start a silent sound
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            volume = RiftSky.here() ? Math.min(1, volume + 1F / FADE_IN) : volume - 1F / FADE_OUT;
            if (volume <= 0) {
                volume = 0;
                stop();
            }
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!RiftSky.here() || mc.isPaused()) return;
        // also starts it again if the sound engine was reloaded, or the slider was at nothing when we came in
        if (playing == null || playing.isStopped() || !mc.getSoundManager().isActive(playing)) {
            playing = new Theme();
            mc.getSoundManager().play(playing);
        }
    }

    @SubscribeEvent
    static void quiet(SelectMusicEvent event) {
        if (RiftSky.here()) event.overrideMusic(null);
    }

    private RiftMusic() {}
}
