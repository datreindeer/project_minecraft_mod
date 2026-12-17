package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mechanical.dashboard.Dashboard;

import net.minecraft.server.Main;

/** Opens the dashboard before the dedicated server loads anything (the game test server has a main of its own), so the page can show it start. */
@Mixin(Main.class)
public abstract class ServerMainMixin {
    @Inject(method = "main", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/Bootstrap;bootStrap()V"))
    private static void mechanical$dashboard(String[] args, CallbackInfo ci) {
        Dashboard.openEarly();
    }
}
