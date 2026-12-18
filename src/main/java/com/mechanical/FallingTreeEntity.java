package com.mechanical;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.network.syncher.SynchedEntityData;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

/**
 * A felled tree tipping over. Sits at the bottom-centre of the cut log; blocks are stored as offsets from it.
 * It tips as far as it can ({@link #stop}); after FALL_TICKS the logs come to rest there as a FelledLogEntity, whatever
 * gave way in its path is broken and the leaves drop their loot and litter.
 * It is saved with its blocks: a fall cut short by the server stopping or the chunk unloading starts over when it is back.
 */
public class FallingTreeEntity extends Entity implements IEntityWithComplexSpawn {
    public static final int FALL_TICKS = 25;

    private final List<BlockPos> offsets = new ArrayList<>();
    private final List<BlockState> states = new ArrayList<>();
    private Direction direction = Direction.NORTH;
    /** Server: degrees above level where the trunk strikes something on the way down; 0: it falls all the way. */
    private float stop;
    /** Where the motion ends: just where its felled log will be. */
    private FelledLogEntity.FallEnd end = new FelledLogEntity.FallEnd(0.5F, 0.5F, 0, 0);
    // server only: who felled it, with what (for loot conditions like fortune)
    private net.minecraft.world.entity.Entity feller;
    private ItemStack tool = ItemStack.EMPTY;
    /** Server: blown down by a storm (worldgen.StormFelling): the trunk comes to rest as log blocks, a fallen log that rots. */
    public boolean windfall;

    public FallingTreeEntity(EntityType<? extends FallingTreeEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public static FallingTreeEntity create(Level level, BlockPos base, Direction direction, List<BlockPos> blocks, net.minecraft.world.entity.Entity feller, ItemStack tool) {
        FallingTreeEntity tree = new FallingTreeEntity(Mechanical.FALLING_TREE.get(), level);
        tree.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        tree.direction = direction;
        tree.feller = feller;
        tree.tool = tool.copy();
        for (BlockPos pos : blocks) {
            tree.offsets.add(pos.subtract(base));
            tree.states.add(level.getBlockState(pos));
        }
        return tree;
    }

    /** Server, before it is added and once the tree's blocks are gone: how far it can tip before it strikes something. */
    void aim(ServerLevel level) {
        List<BlockPos> logOffsets = new ArrayList<>();
        List<BlockState> logStates = new ArrayList<>();
        logs(logOffsets, logStates);
        stop = (float) FelledLogEntity.fallStop(level, blockPosition(), direction, logOffsets, logStates);
        if (!logOffsets.isEmpty()) end = FelledLogEntity.fallEnd(level, blockPosition(), direction, logOffsets, logStates, stop);
    }

    private void logs(List<BlockPos> logOffsets, List<BlockState> logStates) {
        for (int i = 0; i < offsets.size(); i++) if (states.get(i).is(net.minecraft.tags.BlockTags.LOGS)) {
            logOffsets.add(offsets.get(i));
            // a date palm falls with its slender trunk but lies (and is cut up) as Date Palm Logs, like every other tree
            logStates.add(states.get(i).is(Trees.DATE_PALM_TRUNK.get()) ? Trees.WOODS.get("date_palm").log().get().defaultBlockState() : states.get(i));
        }
    }

    public float stop() {
        return stop;
    }

    public FelledLogEntity.FallEnd end() {
        return end;
    }

    public List<BlockPos> offsets() {
        return offsets;
    }

    public List<BlockState> states() {
        return states;
    }

    public Direction direction() {
        return direction;
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel level && tickCount >= FALL_TICKS) land(level);
    }

    /**
     * The logs come to rest as one {@link FelledLogEntity} (or several, if the crown breaks apart) lying along the fall
     * direction; leaves drop their loot (saplings, sticks, apples) and settle on the ground as leaf litter.
     */
    private void land(ServerLevel level) {
        BlockPos base = blockPosition();
        List<BlockPos> logOffsets = new ArrayList<>();
        List<BlockState> logStates = new ArrayList<>();
        logs(logOffsets, logStates);
        if (!logOffsets.isEmpty()) FelledLogEntity.flatten(level, base, direction, logOffsets, logStates, stop, feller);
        for (int i = 0; i < offsets.size(); i++) {
            BlockState state = states.get(i);
            BlockPos o = offsets.get(i);
            if (state.is(net.minecraft.tags.BlockTags.LOGS)) continue;
            // rotating 90 degrees away from the feller turns height into distance along the fall direction
            BlockPos column = base.offset(o.getX() + direction.getStepX() * o.getY(), 0, o.getZ() + direction.getStepZ() * o.getY());
            landLeaves(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column), state);
        }
        if (!logOffsets.isEmpty() && !ClassicSettings.treefell && !windfall) landAsRoughLogs(level, base, logOffsets, logStates);
        else if (!logOffsets.isEmpty() && !(windfall && com.mechanical.worldgen.StormFelling.lie(level, base, direction, logOffsets, logStates)))
            FelledLogEntity.land(level, base, direction, logOffsets, logStates, stop);
        level.playSound(null, base.relative(direction, 3), SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 2.0F, 0.5F);
        discard();
    }

    /** classic.treefell=false: every log block comes down as Rough Logs where it would have lain (no Felled Log entity). */
    private void landAsRoughLogs(ServerLevel level, BlockPos base, List<BlockPos> logOffsets, List<BlockState> logStates) {
        for (int i = 0; i < logOffsets.size(); i++) {
            BlockPos o = logOffsets.get(i);
            BlockPos column = base.offset(o.getX() + direction.getStepX() * o.getY(), 0, o.getZ() + direction.getStepZ() * o.getY());
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            Block block = logStates.get(i).getBlock();
            String wood = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath().replace("stripped_", "").replace("_log", "").replace("_wood", "");
            var rough = Mechanical.ROUGH_LOGS.get(wood);
            Block.popResource(level, at, rough != null ? new ItemStack(rough.get(), ClassicSettings.ROUGH_LOGS_PER_LOG) : new ItemStack(block));
        }
    }

    private void landLeaves(ServerLevel level, BlockPos ground, BlockState leaves) {
        Block.dropResources(leaves, level, ground, null, feller, tool);
        BlockState there = level.getBlockState(ground);
        var amount = net.minecraft.world.level.block.state.properties.BlockStateProperties.SEGMENT_AMOUNT;
        // any litter already there (fresh or dried) just gets thicker
        if (there.getBlock() instanceof net.minecraft.world.level.block.LeafLitterBlock) {
            if (there.getValue(amount) < 4) level.setBlock(ground, there.setValue(amount, there.getValue(amount) + 1), Block.UPDATE_ALL);
            return;
        }
        String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(leaves.getBlock()).getPath().replace("_leaves", "").replace("flowering_moonwood", "moonwood");
        var fresh = Mechanical.LEAF_LITTERS.get(name.equals("apple") ? "wild_apple" : name); // the grafted apple sheds wild apple leaves
        BlockState litter = (fresh != null ? fresh.get() : net.minecraft.world.level.block.Blocks.LEAF_LITTER).defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeafLitterBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(level.getRandom()));
        if (litter.canSurvive(level, ground) && crush(level, ground, there)) level.setBlock(ground, litter, Block.UPDATE_ALL);
    }

    /**
     * Can the falling tree land here? Grass and other replaceable blocks just go; flowers, saplings, bushes and mushrooms
     * (any VegetationBlock) are crushed and drop what they normally drop.
     */
    private static boolean crush(ServerLevel level, BlockPos pos, BlockState there) {
        if (there.canBeReplaced()) return true;
        if (!(there.getBlock() instanceof net.minecraft.world.level.block.VegetationBlock)) return false;
        level.destroyBlock(pos, true);
        return true;
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(direction.get3DDataValue());
        buf.writeFloat(end.edge());
        buf.writeFloat(end.along());
        buf.writeFloat(end.up());
        buf.writeFloat(end.degrees());
        buf.writeVarInt(offsets.size());
        for (int i = 0; i < offsets.size(); i++) {
            buf.writeBlockPos(offsets.get(i));
            buf.writeVarInt(Block.getId(states.get(i)));
        }
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        direction = Direction.from3DDataValue(buf.readVarInt());
        end = new FelledLogEntity.FallEnd(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat());
        int count = buf.readVarInt();
        for (int i = 0; i < count; i++) {
            offsets.add(buf.readBlockPos());
            states.add(Block.stateById(buf.readVarInt()));
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        List<BlockPos> o = input.read("offsets", BlockPos.CODEC.listOf()).orElse(List.of());
        List<BlockState> s = input.read("states", BlockState.CODEC.listOf()).orElse(List.of());
        offsets.clear();
        states.clear();
        if (o.size() == s.size()) {
            offsets.addAll(o);
            states.addAll(s);
        }
        direction = input.read("direction", Direction.CODEC).orElse(Direction.NORTH);
        stop = input.getFloatOr("stop", 0);
        end = new FelledLogEntity.FallEnd(input.getFloatOr("edge", 0.5F), input.getFloatOr("along", 0.5F), input.getFloatOr("up", 0), input.getFloatOr("degrees", 0));
        windfall = input.getBooleanOr("windfall", false);
        tool = input.read("tool", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY); // the feller isn't kept: only loot asks for it
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.store("offsets", BlockPos.CODEC.listOf(), offsets);
        output.store("states", BlockState.CODEC.listOf(), states);
        output.store("direction", Direction.CODEC, direction);
        output.putFloat("stop", stop);
        output.putFloat("edge", end.edge());
        output.putFloat("along", end.along());
        output.putFloat("up", end.up());
        output.putFloat("degrees", end.degrees());
        output.putBoolean("windfall", windfall);
        output.store("tool", ItemStack.OPTIONAL_CODEC, tool);
    }
}
