package com.mechanical.capital;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The castle's furniture: one block a piece, its model made by scripts/gen_castle_furniture.py (which also writes
 * {@link CapitalFurnitureList}). A piece faces the way its front looks and may have up to four {@link #PART}s: the
 * ends and middle of a long table, the head and foot of a bed, four tapestries.
 */
public final class CapitalFurniture {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 3);
    private static final Map<String, DeferredBlock<Piece>> PIECES = new LinkedHashMap<>();
    /** Pieces that shine in one part only: the timber post's length with the lantern on it. */
    private static final Map<String, Integer> LIT_PART = Map.ofEntries(Map.entry("castle_library_chandelier", 0), Map.entry("castle_bank_chandelier", 1), Map.entry("castle_order_chandelier", 1), Map.entry("castle_order_sealing_desk", 1), Map.entry("castle_bank_lamp_standard", 2), Map.entry("castle_library_lamp_standard", 2),
            Map.entry("castle_library_librarian_desk", 2), Map.entry("castle_library_study_desk", 0), Map.entry("castle_melee_post", 2), Map.entry("castle_cathedral_lectern", 1),
            Map.entry("castle_cathedral_standing_candle", 1), Map.entry("castle_cathedral_candelabrum", 1), Map.entry("castle_cathedral_reliquary", 1), Map.entry("castle_cathedral_organ_console", 1),
            Map.entry("castle_temple_stone_lantern", 0), Map.entry("castle_catacombs_loculus_broken", 3), Map.entry("castle_catacombs_bone_chandelier", 0), Map.entry("castle_thieves_forger_desk", 0),
            Map.entry("castle_market_canopy", 0), Map.entry("castle_market_lamp_standard", 2), Map.entry("castle_market_lantern", 1),
            Map.entry("castle_craft_forge", 0), Map.entry("castle_craft_glass_furnace", 0), Map.entry("castle_craft_kiln", 0),
            Map.entry("castle_village_hearth", 1));

    static {
        for (CapitalFurnitureList.Def d : CapitalFurnitureList.DEFS)
            PIECES.put(d.name(), CapitalBlocks.block(d.name(), p -> FurnitureUse.STORAGE.containsKey(d.name()) ? new StoragePiece(p, d) : new Piece(p, d), () -> {
                Integer lit = LIT_PART.get(d.name());
                Properties p = Properties.of().mapColor(MapColor.WOOD).strength(1.5F, 3.0F).sound(SoundType.WOOD).noOcclusion()
                        .lightLevel(s -> lit == null || s.getValue(PART) == lit ? d.light() : 0);
                return d.collide() ? p : p.noCollision();
            }));
    }

    static void init() {} // loads the class with CapitalBlocks, so the pieces are registered in time

    /** The block of the piece with the full id {@code name} ("castle_crate"). */
    static Block block(String name) {
        return PIECES.get(name).get();
    }

    /** The piece {@code name} (without its "castle_" prefix), its front looking {@code facing}, in its given part. */
    public static BlockState of(String name, Direction facing, int part) {
        DeferredBlock<Piece> b = PIECES.get("castle_" + name);
        if (b == null) throw new IllegalArgumentException("no furniture castle_" + name);
        return b.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, facing).setValue(PART, part);
    }

    /**
     * What a piece of the Magic Guild's gives off (docs/capital-plan.md, "Magic Guild"): motes of its school's colour rising
     * from {@code y} over its foot, one in {@code rarity} ticks, or circling it; from {@code part} only (-1: any part).
     */
    private record Glow(int rgb, double y, int rarity, boolean orbit, int part) {}

    private static final Map<String, Glow> GLOWS = Map.ofEntries(
            Map.entry("castle_arcane_focus", new Glow(0xC078FF, 0.5, 2, true, 1)), Map.entry("castle_arcane_rune_circle", new Glow(0xB08CFF, 0.1, 4, false, -1)),
            Map.entry("castle_arcane_summoning_circle", new Glow(0xAA82FF, 0.1, 5, false, -1)), Map.entry("castle_arcane_crystal_ball", new Glow(0xAAC8FF, 1.1, 5, true, -1)),
            Map.entry("castle_arcane_flame_brazier", new Glow(0xFF963C, 1.0, 2, false, -1)), Map.entry("castle_arcane_frost_brazier", new Glow(0xA0DCFF, 1.0, 2, false, -1)),
            Map.entry("castle_arcane_storm_jar", new Glow(0xFFE26E, 0.8, 4, true, -1)), Map.entry("castle_arcane_lightning_rod", new Glow(0xFFE26E, 0.7, 3, true, 1)),
            Map.entry("castle_arcane_cauldron", new Glow(0xAADC5A, 1.0, 4, false, -1)), Map.entry("castle_arcane_alembic", new Glow(0xAADC5A, 1.0, 9, false, -1)),
            Map.entry("castle_arcane_tome_stand", new Glow(0xFFCE82, 1.2, 5, false, -1)), Map.entry("castle_arcane_floating_books", new Glow(0xD696F0, 0.9, 4, true, -1)),
            Map.entry("castle_arcane_geode", new Glow(0xC078FF, 0.6, 8, false, -1)), Map.entry("castle_arcane_mirror", new Glow(0x82E6D7, 0.5, 8, false, -1)),
            Map.entry("castle_arcane_lamp", new Glow(0xC082FF, 0.5, 6, false, 2)), Map.entry("castle_arcane_sconce", new Glow(0xC082FF, 0.5, 9, false, -1)),
            Map.entry("castle_arcane_stone_circle", new Glow(0xAA82FF, 0.5, 8, false, -1)), Map.entry("castle_arcane_ice_sculpture", new Glow(0xA0DCFF, 0.5, 10, false, -1)),
            Map.entry("castle_arcane_book_arch_veil", new Glow(0xFFE2A0, 0.3, 3, false, -1)), Map.entry("castle_arcane_teleport_plinth", new Glow(0xB08CFF, 0.4, 2, true, -1)),
            Map.entry("castle_arcane_standing_stone", new Glow(0xB9A0FF, 0.5, 14, false, -1)), Map.entry("castle_arcane_rite_table", new Glow(0xD2B4FF, 1.1, 10, false, -1)),
            Map.entry("castle_cathedral_censer_stand", new Glow(0xC8C8C8, 0.9, 3, false, 1)),
            Map.entry("castle_temple_incense_burner", new Glow(0xC8C8C8, 0.9, 3, false, -1)),
            Map.entry("castle_arcane_chandelier", new Glow(0xC89BFF, 0.3, 12, false, -1)), Map.entry("castle_arcane_moon_dial", new Glow(0xDCE6FF, 1.0, 12, false, -1)));

    public static class Piece extends CapitalBlocks.Facing {
        private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
        private final Glow glow;
        private final String name;
        /** Height of the piece's top in blocks: where you sit or lie on it. */
        private final double top;

        Piece(Properties p, CapitalFurnitureList.Def d) {
            super(p);
            glow = GLOWS.get(d.name());
            name = d.name();
            top = d.box()[4] / 16.0;
            for (Direction f : Direction.Plane.HORIZONTAL) shapes.put(f, CapitalBlocks.CorbelBlock.turned(d.box(), f));
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, PART);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        public String name() {
            return name;
        }

        public double top() {
            return top;
        }

        @Override
        protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
                net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
            return FurnitureUse.use(this, state, level, pos, player);
        }

        /** A sleeping bench or cot brings you back like a bed does (FurnitureUse.BEDS); other pieces don't. */
        @Override
        public java.util.Optional<net.minecraft.server.level.ServerPlayer.RespawnPosAngle> getRespawnPosition(BlockState state,
                net.minecraft.world.entity.EntityType<?> type, net.minecraft.world.level.LevelReader level, BlockPos pos, float yaw) {
            if (!FurnitureUse.BEDS.contains(name)) return super.getRespawnPosition(state, type, level, pos, yaw);
            return net.minecraft.world.level.block.AbstractBedBlock.findStandUpPosition(type, level, pos, state.getValue(FACING), yaw)
                    .map(p -> net.minecraft.server.level.ServerPlayer.RespawnPosAngle.of(p, pos, 0.0F));
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shapes.get(state.getValue(FACING));
        }

        @Override
        public void animateTick(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.util.RandomSource random) {
            if (glow == null || glow.part >= 0 && state.getValue(PART) != glow.part || random.nextInt(glow.rarity) != 0) return;
            double y = pos.getY() + glow.y;
            if (glow.orbit) // the particle reads its velocity as radius, rise a tick and the angle it starts at
                level.addParticle(com.mechanical.people.StoneWatchers.orbit(glow.rgb), pos.getX() + 0.5, y, pos.getZ() + 0.5, 0.3 + random.nextDouble() * 0.25,
                        0.004 + random.nextDouble() * 0.012, random.nextDouble() * Math.PI * 2);
            else
                level.addParticle(com.mechanical.people.StoneWatchers.mote(glow.rgb), pos.getX() + 0.15 + random.nextDouble() * 0.7, y, pos.getZ() + 0.15 + random.nextDouble() * 0.7,
                        (random.nextDouble() - 0.5) * 0.01, 0.015 + random.nextDouble() * 0.03, (random.nextDouble() - 0.5) * 0.01);
        }
    }

    /** A trunk, crate, sack or basket: holds things (FurnitureStorage). */
    public static final class StoragePiece extends Piece implements net.minecraft.world.level.block.EntityBlock {
        StoragePiece(Properties p, CapitalFurnitureList.Def d) {
            super(p, d);
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new FurnitureStorage(pos, state);
        }
    }

    private CapitalFurniture() {}
}
