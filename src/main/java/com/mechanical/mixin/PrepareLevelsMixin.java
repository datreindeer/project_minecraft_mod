package com.mechanical.mixin;

import net.minecraft.server.MinecraftServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells the loading screen the land is being made while the world prepares, and clears it at the end (the Capital is
 * generated with its chunks, so nothing else is left to wait for).
 */
@Mixin(MinecraftServer.class)
public abstract class PrepareLevelsMixin {
    @Inject(method = "prepareLevels", at = @At("HEAD"))
    private void mechanical$shaping(CallbackInfo ci) {
        com.mechanical.LoadStatus.set("land");
    }

    @Inject(method = "prepareLevels", at = @At("TAIL"))
    private void mechanical$done(CallbackInfo ci) {
        com.mechanical.LoadStatus.clear();
    }
}
