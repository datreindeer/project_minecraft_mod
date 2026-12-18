package com.mechanical.capital;

import com.mechanical.capital.CapitalBlocks.PortcullisBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/**
 * The windlass that works a gate's portcullis: at dusk it lets the grille down one course at a time, chains rattling,
 * until it stands on the ground, and at dawn winds it back up into its slot in the vault. The grille is {@link #width}
 * wide along {@link #along} from {@link #ox}, {@link #oy}, {@link #oz} (its foot's left end when shut, relative to the
 * windlass) and {@link #height} high; {@link #raised} is how far its foot stands above that, 0 shut, height open. It
 * waits while anyone stands where the next course would come down. A town's gatekeeper winds it up for a while at night
 * ({@link #letThrough}); under a Blood Moon monsters batter a shut grille until it breaks ({@link #batter}), and it is
 * mended at dawn.
 */
public class GateWinchBlockEntity extends BlockEntity {
    private static final int STEP_TICKS = 8;
    int ox, oy, oz, width, height, raised;
    Direction along = Direction.EAST;
    /** Kept shut day and night (the Capital's gates, closed for now: {@link CapitalGate}). */
    boolean locked;
    /** Hits a shut grille takes before it breaks. */
    public static final int HP = 60;
    /** Kept up at night until this game time (not saved: a moment's opening). */
    private long openUntil;
    /** Tests: the night as they set it, else the sky's. */
    public java.util.function.@org.jspecify.annotations.Nullable BooleanSupplier night;
    private int harm;
    private boolean broken;

    public GateWinchBlockEntity(BlockPos pos, BlockState state) {
        super(CapitalBlocks.GATE_WINCH_ENTITY.get(), pos, state);
    }

    /** Sets which grille this windlass works; the grille must already stand at {@code raised}. */
    public void configure(BlockPos foot, Direction along, int width, int height, int raised) {
        this.ox = foot.getX() - worldPosition.getX();
        this.oy = foot.getY() - worldPosition.getY();
        this.oz = foot.getZ() - worldPosition.getZ();
        this.along = along;
        this.width = width;
        this.height = height;
        this.raised = raised;
        setChanged();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, GateWinchBlockEntity be) {
        if (be.width == 0 || level.getGameTime() % STEP_TICKS != 0) return;
        boolean dark = be.night != null ? be.night.getAsBoolean() : level.isDarkOutside();
        if (be.broken) {
            if (!dark) be.mend();
            return;
        }
        if (!dark) be.harm = 0;
        boolean shut = be.locked || dark && level.getGameTime() >= be.openUntil;
        if (shut ? be.raised > 0 : be.raised < be.height) be.step(shut);
    }

    /** Wound up (or kept up) until {@code until}, whatever the hour; a broken or locked one stays as it is. */
    public void letThrough(long until) {
        openUntil = Math.max(openUntil, until);
    }

    /** Down and whole: nobody gets through. */
    public boolean shut() {
        return raised == 0 && !broken && width > 0;
    }

    public int width() {
        return width;
    }

    public boolean broken() {
        return broken;
    }

    /** The middle of the passage at the grille's foot (shut). */
    public BlockPos middle() {
        return cell(width / 2, 0);
    }

    /** How far p lies from the shut grille's line, across the passage. */
    public double off(net.minecraft.world.phys.Vec3 p) {
        BlockPos a = cell(0, 0), b = cell(width - 1, 0);
        double ax = a.getX() + 0.5, az = a.getZ() + 0.5, dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ(), len2 = dx * dx + dz * dz;
        double t = len2 == 0 ? 0 : Math.clamp(((p.x - ax) * dx + (p.z - az) * dz) / len2, 0, 1);
        return Math.hypot(p.x - ax - t * dx, p.z - az - t * dz);
    }

    /** A blow against the shut grille; true when this one broke it: its courses fall and the way stands open till it is mended at dawn. */
    public boolean batter(int blow) {
        if (!shut() || locked || !(getLevel() instanceof ServerLevel level)) return false;
        harm += blow;
        BlockPos mid = middle();
        level.playSound(null, mid, SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, SoundSource.BLOCKS, 1.5F, 0.8F + level.getRandom().nextFloat() * 0.3F);
        if (harm < HP) return false;
        for (int i = 0; i < width; i++)
            for (int y = 0; y < height; y++) {
                BlockPos c = cell(i, y);
                if (level.getBlockState(c).is(CapitalBlocks.PORTCULLIS.get())) level.destroyBlock(c, false);
            }
        level.playSound(null, mid, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 3.0F, 0.6F);
        broken = true;
        harm = 0;
        setChanged();
        return true;
    }

    /** At dawn a broken grille is hung anew, wound up in its slot. */
    private void mend() {
        Level level = getLevel();
        for (int i = 0; i < width; i++)
            for (int y = 0; y < height; y++) {
                BlockState s = level.getBlockState(cell(i, height + y));
                if (s.isAir() || s.canBeReplaced()) level.setBlock(cell(i, height + y), grille(y == 0), Block.UPDATE_ALL);
            }
        raised = height;
        broken = false;
        setChanged();
        level.playSound(null, middle(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1.0F, 0.8F);
    }

    private BlockPos cell(int i, int y) {
        return worldPosition.offset(ox + along.getStepX() * i, oy + y, oz + along.getStepZ() * i);
    }

    private BlockState grille(boolean bottom) {
        return CapitalBlocks.PORTCULLIS.get().defaultBlockState().setValue(PortcullisBlock.AXIS, along.getAxis()).setValue(PortcullisBlock.BOTTOM, bottom);
    }

    /** Moves the grille one course down ({@code down}) or up; false if something stands in the way. */
    boolean step(boolean down) {
        Level level = getLevel();
        if (down ? raised == 0 : raised == height) return false;
        int foot = raised, top = raised + height - 1;
        int enter = down ? foot - 1 : top + 1, leave = down ? top : foot;
        for (int i = 0; i < width; i++) {
            BlockState s = level.getBlockState(cell(i, enter));
            if (!s.isAir() && !s.canBeReplaced()) return false;
        }
        if (down && !level.getEntitiesOfClass(LivingEntity.class, new AABB(cell(0, enter)).minmax(new AABB(cell(width - 1, enter)))).isEmpty())
            return false;
        for (int i = 0; i < width; i++) {
            level.setBlock(cell(i, enter), grille(down), Block.UPDATE_ALL);
            level.setBlock(cell(i, leave), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(cell(i, down ? foot : foot + 1), grille(!down), Block.UPDATE_ALL);
        }
        raised += down ? -1 : 1;
        setChanged();
        if (level instanceof ServerLevel server) {
            BlockPos mid = cell(width / 2, raised);
            server.playSound(null, mid, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 2.0F, 0.5F + server.getRandom().nextFloat() * 0.2F);
            if (raised == 0 || raised == height) server.playSound(null, mid, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 2.5F, 0.5F);
        }
        return true;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("ox", ox);
        output.putInt("oy", oy);
        output.putInt("oz", oz);
        output.putInt("width", width);
        output.putInt("height", height);
        output.putInt("raised", raised);
        output.putInt("along", along.get3DDataValue());
        output.putBoolean("locked", locked);
        output.putBoolean("broken", broken);
        output.putInt("harm", harm);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ox = input.getIntOr("ox", 0);
        oy = input.getIntOr("oy", 0);
        oz = input.getIntOr("oz", 0);
        width = input.getIntOr("width", 0);
        height = input.getIntOr("height", 0);
        raised = input.getIntOr("raised", 0);
        along = Direction.from3DDataValue(input.getIntOr("along", Direction.EAST.get3DDataValue()));
        locked = input.getBooleanOr("locked", false);
        broken = input.getBooleanOr("broken", false);
        harm = input.getIntOr("harm", 0);
    }
}
