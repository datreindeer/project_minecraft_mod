package com.mechanical;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * One block of a standing trunk being cut through ({@link TreeCutBlock}): the log it was, and the cut it shares with the
 * other blocks of the cross-section. {@code progress} (0..1) is how far the whole cut has got, going in from {@code side}
 * through {@code rows} blocks; this block is in row {@code row} (0 nearest the mouth).
 */
public class TreeCutBlockEntity extends BlockEntity {
    private BlockState original = Blocks.AIR.defaultBlockState();
    private List<BlockPos> cells = List.of();
    private Direction side = Direction.SOUTH;
    private int row, rows = 1;
    private double progress;
    private boolean notch;
    private long lastStroke;

    public TreeCutBlockEntity(BlockPos pos, BlockState state) {
        super(TreeCutBlock.ENTITY.get(), pos, state);
    }

    public BlockState original() {
        return original;
    }

    public List<BlockPos> cells() {
        return cells;
    }

    public Direction side() {
        return side;
    }

    public int row() {
        return row;
    }

    public double progress() {
        return progress;
    }

    /** An axe has been at it: drawn as a stepped V, else a saw's thin slot. */
    public boolean notch() {
        return notch;
    }

    long lastStroke() {
        return lastStroke;
    }

    /**
     * How deep (0..1 of this block) a slice of the kerf is cut that reaches {@code reach} (0..1) of the way through the
     * trunk when the whole cut is done. A block behind stays closed off until the cut gets into it.
     */
    public float depth(float reach) {
        float in = (float) progress * reach * rows - row;
        return row < rows - 1 && in <= 1 ? Mth.clamp(in, 0, 0.995F) : Mth.clamp(in, 0, 1);
    }

    void start(BlockState original, List<BlockPos> cells, Direction side, int row, int rows) {
        this.original = original;
        this.cells = List.copyOf(cells);
        this.side = side;
        this.row = row;
        this.rows = rows;
        lastStroke = level.getGameTime();
        sync();
    }

    void deepen(double progress, boolean notch) {
        this.progress = progress;
        this.notch |= notch;
        lastStroke = level.getGameTime();
        sync();
    }

    private void sync() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("original", BlockState.CODEC, original);
        output.store("cells", BlockPos.CODEC.listOf(), cells);
        output.store("side", Direction.CODEC, side);
        output.putInt("row", row);
        output.putInt("rows", rows);
        output.putDouble("progress", progress);
        output.putBoolean("notch", notch);
        output.putLong("last_stroke", lastStroke);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        original = input.read("original", BlockState.CODEC).orElse(Blocks.AIR.defaultBlockState());
        cells = input.read("cells", BlockPos.CODEC.listOf()).orElse(List.of());
        side = input.read("side", Direction.CODEC).orElse(Direction.SOUTH);
        row = input.getIntOr("row", 0);
        rows = input.getIntOr("rows", 1);
        progress = input.getDoubleOr("progress", 0);
        notch = input.getBooleanOr("notch", false);
        lastStroke = input.getLongOr("last_stroke", 0);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
