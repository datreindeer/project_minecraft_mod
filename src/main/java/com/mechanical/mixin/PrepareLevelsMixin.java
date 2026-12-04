package com.mechanical.mixin;

import com.mechanical.capital.CapitalBuild;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Raises the Capital at the end of the world's loading, before anyone is in. No event fires here, and the later ones come
 * after a dedicated server's watchdog has started, which would kill a start that takes minutes.
 */
@Mixin(MinecraftServer.class)
public abstract class PrepareLevelsMixin {
    @Shadow
    protected long nextTickTimeNanos;

    @Inject(method = "prepareLevels", at = @At("HEAD"))
    private void mechanical$shaping(CallbackInfo ci) {
        com.mechanical.LoadStatus.set("land");
    }

    @Inject(method = "prepareLevels", at = @At("TAIL"))
    private void mechanical$raiseCapital(CallbackInfo ci) {
        CapitalBuild.raise((MinecraftServer) (Object) this);
        nextTickTimeNanos = Util.getNanos(); // the watchdog starts next and measures from here
    }
}
