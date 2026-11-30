package com.mechanical.rift;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.people.CorruptWatcher;
import com.mechanical.people.StoneWatchers;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Ichor: the black blood the Rift's islands stand in. It looks like a liquid but never flows (so a pool of it can never
 * run anywhere): nothing stands on it, whoever is in it sinks slowly and is burnt by it. Textures: scripts/gen_rift.py.
 */
public class IchorBlock extends Block {
    public static final float DAMAGE = 3.0F;
    public static final ResourceKey<DamageType> SOURCE =
            ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "ichor"));
    /** How much of one's movement is left in it: wading and sinking. */
    private static final Vec3 DRAG = new Vec3(0.4, 0.7, 0.4);

    public IchorBlock(Properties p) {
        super(p);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean precise) {
        if (!(entity instanceof LivingEntity living) || entity instanceof Player p && (p.isCreative() || p.isSpectator())) return;
        living.makeStuckInBlock(state, DRAG);
        if (living instanceof ServerPlayer player) FirePit.award(player, "wilderness/rift_ichor");
        // the hurt cooldown spaces the burns half a second apart
        if (level instanceof ServerLevel server) living.hurtServer(server, server.damageSources().source(SOURCE), DAMAGE);
    }

    /** Nothing to aim at: the hand goes straight through. */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState neighbour, Direction side) {
        return neighbour.is(this) || super.skipRendering(state, neighbour, side);
    }

    /** Bubbles bursting, and now and then an ember or a rag of black smoke coming off the surface. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!level.getBlockState(pos.above()).isAir()) return;
        double x = pos.getX() + random.nextDouble(), y = pos.getY() + 1.02, z = pos.getZ() + random.nextDouble();
        if (random.nextInt(500) == 0) {
            level.addParticle(ParticleTypes.LAVA, x, y, z, 0, 0, 0);
            level.playLocalSound(x, y, z, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.35F, 0.4F + random.nextFloat() * 0.2F, false);
        }
        if (random.nextInt(90) == 0)
            level.addParticle(StoneWatchers.mote(random.nextInt(3) == 0 ? CorruptWatcher.BLACK : CorruptWatcher.RED), x, y, z,
                    random.nextGaussian() * 0.01, 0.015 + random.nextDouble() * 0.03, random.nextGaussian() * 0.01);
        if (random.nextInt(700) == 0) level.addParticle(ParticleTypes.LARGE_SMOKE, x, y, z, 0, 0.015, 0);
    }
}
