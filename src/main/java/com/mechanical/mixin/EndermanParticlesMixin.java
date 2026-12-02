package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.mechanical.folklore.EmberEnderman;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.level.Level;

/** The Ember Enderman trails embers, not the Enderman's purple portal sparks (folklore.EmberEnderman#emberSparks). */
@Mixin(Enderman.class)
public abstract class EndermanParticlesMixin {
    @Redirect(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void mechanical$emberSparks(Level level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
        if ((Object) this instanceof EmberEnderman ember) ember.emberSparks();
        else level.addParticle(particle, x, y, z, dx, dy, dz);
    }
}
