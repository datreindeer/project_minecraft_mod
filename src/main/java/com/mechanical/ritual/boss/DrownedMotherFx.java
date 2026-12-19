package com.mechanical.ritual.boss;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The Drowned Mother's own particles on the client: drool, the mire's bubbles, the tendril's rope, the water orb. */
final class DrownedMotherFx {
    private static final DustParticleOptions DROOL = new DustParticleOptions(0x8CFF6A, 0.6F), ROPE = new DustParticleOptions(0x24301C, 1.2F);

    static void clientTick(DrownedMother m) {
        Level level = m.level();
        RandomSource r = m.getRandom();
        float s = m.getScale();
        Vec3 ahead = Vec3.directionFromRotation(0, m.yBodyRot);
        if (m.isDeadOrDying()) return;
        if (m.tickCount % (m.ritualLevel() >= 5 ? 2 : 4) == 0) { // green drool from the open mouth
            Vec3 mouth = m.position().add(ahead.scale(0.42 * s)).add(0, (m.seated() ? 1.45 : 1.75) * s, 0);
            level.addParticle(DROOL, mouth.x + (r.nextDouble() - 0.5) * 0.3 * s, mouth.y, mouth.z + (r.nextDouble() - 0.5) * 0.3 * s, 0, -0.05, 0);
        }
        float mire = m.mireShown(0);
        if (mire > 0.05F) { // the mire's surface: bubbles that pop, green motes over it
            Vec3 c = Vec3.atBottomCenterOf(m.centre());
            for (int i = 0; i < 3; i++) {
                double a = r.nextDouble() * Mth.TWO_PI, d = Math.sqrt(r.nextDouble()) * (DrownedMother.ARENA - 0.3);
                level.addParticle(i == 0 ? DrownedMother.BILE : ParticleTypes.BUBBLE_POP, c.x + Math.cos(a) * d, c.y + mire + 0.02, c.z + Math.sin(a) * d, 0, 0.01, 0);
            }
        }
        Entity held = m.holding();
        if (held == null) return;
        Vec3 hand = m.hand();
        if (m.action() == DrownedMother.DRAG) { // the tendril: a dripping rope of mud from her arm to him
            Vec3 to = held.position().add(0, held.getBbHeight() * 0.5, 0);
            for (int i = 0; i < 10; i++) {
                Vec3 p = hand.lerp(to, i / 10.0).add(0, -Math.sin(Math.PI * i / 10.0) * 0.4, 0);
                level.addParticle(ROPE, p.x, p.y, p.z, 0, -0.01, 0);
            }
        } else if (m.action() == DrownedMother.GRASP) { // the water orb he drowns in
            Vec3 c = held.position().add(0, held.getBbHeight() * 0.5, 0);
            for (int i = 0; i < 4; i++) {
                double a = r.nextDouble() * Mth.TWO_PI, b = (r.nextDouble() - 0.5) * Math.PI;
                level.addParticle(i % 2 == 0 ? ParticleTypes.BUBBLE_POP : ParticleTypes.FALLING_WATER, c.x + Math.cos(a) * Math.cos(b) * 0.95,
                        c.y + Math.sin(b) * 1.1, c.z + Math.sin(a) * Math.cos(b) * 0.95, 0, 0.02, 0);
            }
        }
    }

    private DrownedMotherFx() {}
}
