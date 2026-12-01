package com.mechanical.worldgen;

import com.mechanical.Mechanical;
import com.mechanical.deepfolk.DeepFolk;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;

/**
 * A dwarf hall (docs/caves-upgrade-plan.md phase 4b) cut into the solid Deep Rock band: a {@link #W}x{@link #D} room
 * {@link #H} high walled, floored and vaulted in Deep Rock masonry, Chiseled Deep Rock pillars in the corners, hanging
 * Lanterns (they burn in the bad air, where torches go out), the dwarves' worktable (Crafting Table, Smithing Table, Anvil
 * and a cold Blast Furnace), barrels of their stores (chests/dwarf_hall), and a lit tunnel driven {@link #TUNNEL_MIN}..
 * {@link #TUNNEL_MAX} blocks out from one end. One or two {@link com.mechanical.deepfolk.Dwarf}s live in it. Only where
 * the rock is solid (it never hangs in a cave or the Underworld's roof) and within the band. Placement: gen_deep_folk.py.
 */
public final class DwarfHall extends StoneAgeFeature {
    static final MapCodec<DwarfHall> CODEC = MapCodec.unit(DwarfHall::new);
    /** Inner size: along the long axis, across, and high. */
    static final int W = 9, D = 7, H = 4, TUNNEL_MIN = 6, TUNNEL_MAX = 12;
    /** At most this share of the hall's box may already be open (else it would hang in a cave). */
    static final float MAX_OPEN = 0.25F;

    @Override
    public MapCodec<DwarfHall> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (origin.getY() > DeepFolk.BAND_TOP - 2 || origin.getY() < DeepFolk.BAND_BOTTOM + 2) return false;
        // the chunk's middle: the hall and its tunnel (up to 17 blocks out) stay within the chunks a feature may write
        BlockPos c = new BlockPos((origin.getX() & ~15) + 8, origin.getY(), (origin.getZ() & ~15) + 8);
        Direction along = random.nextBoolean() ? Direction.EAST : Direction.SOUTH;
        if (!solid(level, c, along)) return false;
        build(level, random, c, along);
        return true;
    }

    private static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, id)).defaultBlockState();
    }

    /** Offset from the floor centre c: a along the hall, b across it, y up. */
    private static BlockPos at(BlockPos c, Direction along, int a, int y, int b) {
        Direction across = along.getClockWise();
        return c.relative(along, a).relative(across, b).above(y);
    }

    /** Mostly rock where the hall goes, and no fluid. */
    public static boolean solid(WorldGenLevel level, BlockPos c, Direction along) {
        int open = 0, all = 0;
        for (int a = -W / 2 - 1; a <= W / 2 + 1; a++) for (int b = -D / 2 - 1; b <= D / 2 + 1; b++) for (int y = -1; y <= H; y++) {
            BlockState s = level.getBlockState(at(c, along, a, y, b));
            if (!s.getFluidState().isEmpty()) return false;
            if (!s.isSolid()) open++;
            all++;
        }
        return open <= all * MAX_OPEN;
    }

    /** The hall with its floor centre at c, long along {@code along}; its folk spawned in it. */
    public static void build(WorldGenLevel level, RandomSource random, BlockPos c, Direction along) {
        build(level, random, c, along, TUNNEL_MAX);
    }

    /** As above, the tunnel at most {@code tunnelMax} long (gametests keep it inside their area). */
    public static void build(WorldGenLevel level, RandomSource random, BlockPos c, Direction along, int tunnelMax) {
        BlockState bricks = block("deep_rock_bricks"), cracked = block("cracked_deep_rock_bricks"), tiles = block("deep_rock_tiles"),
                polished = block("polished_deep_rock"), chiseled = block("chiseled_deep_rock"), stairs = block("deep_rock_brick_stairs");
        int ha = W / 2, hb = D / 2;
        // the shell: walls and vault of bricks (a few cracked), a floor of polished rock framed by tiles; inside cleared
        for (int a = -ha - 1; a <= ha + 1; a++) for (int b = -hb - 1; b <= hb + 1; b++) for (int y = -1; y <= H; y++) {
            boolean wall = Math.abs(a) == ha + 1 || Math.abs(b) == hb + 1;
            BlockPos p = at(c, along, a, y, b);
            if (y == -1) set(level, p, wall ? bricks : Math.abs(a) == ha || Math.abs(b) == hb ? tiles : (a + b) % 2 == 0 ? polished : tiles);
            else if (wall || y == H) set(level, p, random.nextInt(9) == 0 ? cracked : bricks);
            else set(level, p, AIR);
        }
        // corner pillars and a vault: upside-down stairs along the top of the long walls
        for (int sa : new int[] {-ha, ha}) for (int sb : new int[] {-hb, hb}) for (int y = 0; y < H; y++) set(level, at(c, along, sa, y, sb), chiseled);
        Direction across = along.getClockWise();
        for (int a = -ha + 1; a <= ha - 1; a++) {
            set(level, at(c, along, a, H - 1, -hb), stairs.setValue(StairBlock.FACING, across).setValue(StairBlock.HALF, Half.TOP));
            set(level, at(c, along, a, H - 1, hb), stairs.setValue(StairBlock.FACING, across.getOpposite()).setValue(StairBlock.HALF, Half.TOP));
        }
        // lanterns hanging from the vault, one on the worktable
        for (int a : new int[] {-2, 2}) set(level, at(c, along, a, H - 1, 0), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        // the worktable along one long wall, stores along the other
        set(level, at(c, along, -2, 0, -hb), Blocks.CRAFTING_TABLE.defaultBlockState());
        set(level, at(c, along, -1, 0, -hb), Blocks.SMITHING_TABLE.defaultBlockState());
        set(level, at(c, along, 0, 0, -hb), Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, along));
        set(level, at(c, along, 1, 0, -hb), Blocks.BLAST_FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, across));
        set(level, at(c, along, -2, 1, -hb), Blocks.LANTERN.defaultBlockState());
        for (int a : new int[] {-2, 0, 2}) {
            BlockPos barrel = at(c, along, a, 0, hb);
            set(level, barrel, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, across.getOpposite()));
            if (a == 0) RandomizableContainer.setBlockEntityLootTable(level, random, barrel,
                    ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "chests/dwarf_hall")));
        }
        set(level, at(c, along, -1, 0, hb), Blocks.RAW_IRON_BLOCK.defaultBlockState()); // the ore they bought, piled up
        set(level, at(c, along, 1, 0, hb), Blocks.COAL_BLOCK.defaultBlockState());
        tunnel(level, random, c, random.nextBoolean() ? along : along.getOpposite(), bricks, polished, tunnelMax);
        int folk = 1 + random.nextInt(2);
        for (int i = 0; i < folk; i++) {
            BlockPos p = at(c, along, i == 0 ? 0 : 2, 0, i == 0 ? 0 : 1);
            spawn(level, random, DeepFolk.DWARF.get(), p, d -> d.setHome(c));
        }
    }

    /** A tunnel two wide and three high out of the hall's end, floored in bricks, a lantern on the way, ending in rock. */
    private static void tunnel(WorldGenLevel level, RandomSource random, BlockPos c, Direction out, BlockState bricks, BlockState polished, int max) {
        int len = Math.min(max, TUNNEL_MIN + random.nextInt(TUNNEL_MAX - TUNNEL_MIN + 1));
        int start = W / 2 + 1;
        for (int i = 0; i < len; i++) for (int b = 0; b <= 1; b++) {
            BlockPos p = at(c, out, start + i, 0, b);
            BlockState under = level.getBlockState(p.below());
            if (!under.getFluidState().isEmpty()) return; // never into lava or water
            set(level, p.below(), i % 4 == 3 ? polished : bricks);
            for (int y = 0; y < 3; y++) set(level, p.above(y), AIR);
        }
        set(level, at(c, out, start + len / 2, 2, 0), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }
}
