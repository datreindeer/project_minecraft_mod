package com.mechanical.graves;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Gravestone (Graves): an old hewn headstone at the head end of a low mound of earth. It holds what a player carried
 * when he died; unbreakable, only its owner opens it (right-click). Should it be removed anyway (creative, commands), what
 * is still in it falls out. Model and textures: scripts/gen_graves.py (facing north there: the carved face and the mound
 * towards low z).
 */
public class Gravestone extends HorizontalDirectionalBlock implements EntityBlock {
    private static final VoxelShape[] SHAPES = new VoxelShape[4];

    static {
        // the headstone and its foot at the back, the mound in front, for each facing (2D data value order: S, W, N, E)
        for (Direction d : Direction.Plane.HORIZONTAL) {
            SHAPES[d.get2DDataValue()] = Shapes.or(rotated(d, 3, 0, 11, 13, 13.5, 14), rotated(d, 2, 0, 10.5, 14, 2, 15),
                    rotated(d, 3, 0, 1.5, 13, 3, 10.5));
        }
    }

    /** box(x0, y0, z0, x1, y1, z1) as drawn facing north, turned to face {@code d}. */
    private static VoxelShape rotated(Direction d, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (d) {
            case SOUTH -> box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case EAST -> box(16 - z1, y0, x0, 16 - z0, y1, x1);
            case WEST -> box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            default -> box(x0, y0, z0, x1, y1, z1);
        };
    }

    public Gravestone(Properties p) {
        super(p);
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
        return SHAPES[state.getValue(FACING).get2DDataValue()];
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        Graves.claim(server, pos, sp);
        return InteractionResult.SUCCESS_SERVER;
    }

    /** Whose grave, what is in it, the XP. */
    public static class Entity extends BlockEntity {
        @Nullable UUID owner;
        String ownerName = "";
        final List<ItemStack> items = new ArrayList<>();
        int xp;

        public Entity(BlockPos pos, BlockState state) {
            super(Graves.ENTITY.get(), pos, state);
        }

        void fill(UUID owner, String name, List<ItemStack> items, int xp) {
            this.owner = owner;
            this.ownerName = name;
            this.items.clear();
            this.items.addAll(items);
            this.xp = xp;
            setChanged();
        }

        /** Takes everything out. */
        List<ItemStack> take() {
            List<ItemStack> out = new ArrayList<>(items);
            items.clear();
            setChanged();
            return out;
        }

        public @Nullable UUID owner() {
            return owner;
        }

        public List<ItemStack> items() {
            return items;
        }

        public int xp() {
            return xp;
        }

        /** Removed (claimed, or by creative or a command): off the index, and anything still in it falls out. */
        @Override
        public void preRemoveSideEffects(BlockPos pos, BlockState state) {
            super.preRemoveSideEffects(pos, state);
            if (!(level instanceof ServerLevel server)) return;
            if (owner != null) Graves.Index.get(server.getServer()).remove(owner, GlobalPos.of(server.dimension(), pos));
            for (ItemStack stack : take()) Block.popResource(server, pos, stack);
            if (xp > 0) ExperienceOrb.award(server, Vec3.atCenterOf(pos), xp);
            xp = 0;
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            if (owner != null) output.store("owner", UUIDUtil.CODEC, owner);
            output.putString("owner_name", ownerName);
            output.store("items", ItemStack.CODEC.listOf(), items);
            output.putInt("xp", xp);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
            ownerName = input.getStringOr("owner_name", "");
            items.clear();
            input.read("items", ItemStack.CODEC.listOf()).ifPresent(items::addAll);
            xp = input.getIntOr("xp", 0);
        }
    }
}
