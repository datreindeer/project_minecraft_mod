package com.mechanical.village;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * A town craftsman's work place ({@link TownProfessions}): faces the player who sets it down, shaped like its model
 * (boxes given for the north-facing model, turned with the block). A villager without a job takes it as their job site.
 * {@code smoke}: where, in 16ths of the north-facing model, a wisp of smoke rises now and then (the oven's flue).
 */
public class JobSiteBlock extends HorizontalDirectionalBlock {
    private final Map<Direction, VoxelShape> shapes;
    private final @Nullable Vec3 smoke;

    public JobSiteBlock(Properties properties, VoxelShape north, @Nullable Vec3 smoke) {
        super(properties);
        this.shapes = Shapes.rotateHorizontal(north);
        this.smoke = smoke;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state.getValue(FACING));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (smoke == null || random.nextInt(3) != 0) return;
        // the north-facing spot turned like the model: east is the model turned 90° clockwise seen from above
        double x = smoke.x / 16 - 0.5, z = smoke.z / 16 - 0.5;
        double rx = switch (state.getValue(FACING)) { case EAST -> -z; case SOUTH -> -x; case WEST -> z; default -> x; };
        double rz = switch (state.getValue(FACING)) { case EAST -> x; case SOUTH -> -z; case WEST -> -x; default -> z; };
        level.addParticle(ParticleTypes.SMOKE, pos.getX() + 0.5 + rx + (random.nextDouble() - 0.5) * 0.1, pos.getY() + smoke.y / 16,
                pos.getZ() + 0.5 + rz + (random.nextDouble() - 0.5) * 0.1, 0, 0.03, 0);
    }
}
