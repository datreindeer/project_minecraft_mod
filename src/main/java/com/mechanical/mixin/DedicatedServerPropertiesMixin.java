package com.mechanical.mixin;

import java.util.Properties;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mechanical.AnimalSettings;

import net.minecraft.server.dedicated.DedicatedServerProperties;
import net.minecraft.server.dedicated.Settings;

/** Our keys in server.properties: read at start, and written there with their defaults if missing. */
@Mixin(DedicatedServerProperties.class)
public abstract class DedicatedServerPropertiesMixin extends Settings<DedicatedServerProperties> {
    private DedicatedServerPropertiesMixin(Properties properties) {
        super(properties);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void mechanical$animalSettings(CallbackInfo ci) {
        AnimalSettings.creatureCap = Math.max(0, get("mechanical-creature-cap", 50));
        AnimalSettings.monsterCap = Math.max(0, get("mechanical-monster-cap", 140));
        AnimalSettings.restockDays = Math.max(0, get("mechanical-restock-days", 1));
        AnimalSettings.restockMinAnimals = Math.max(0, get("mechanical-restock-min-animals", 8));
        com.mechanical.ClassicSettings.treefell = get("classic.treefell", true);
        com.mechanical.worldgen.MainQuestSetting.settle(java.nio.file.Path.of(get("level-name", "world")), get("classic.mainquest", true));
        com.mechanical.dashboard.Dashboard.loadingData();
    }
}
