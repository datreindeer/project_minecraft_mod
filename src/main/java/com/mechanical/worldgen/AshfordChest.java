package com.mechanical.worldgen;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mechanical.Mechanical;

import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Ashford Chest (docs/warded-wood-ruins-plan.md §3): personal loot. Each player who opens it gets their own 27 slots,
 * rolled from {@link #LOOT} the first time and kept (by UUID) in the block entity, so the next player still finds it
 * full and nobody gets a second roll. It cannot be broken in survival (like a vault), so its contents cannot be duped
 * or spilled; creative players and commands can remove it. Every first roll also gets the player's Ward memories (a letter,
 * sometimes an insignia: people.WardMemories#stock), and a chest placed elsewhere may roll another table ({@link Entity#setLoot}).
 */
public class AshfordChest extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
    public static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "chests/ashford"));
    /** Highwatch's chest (worldgen.Highwatch): a few old things, the memories on top. */
    public static final ResourceKey<LootTable> HIGHWATCH_LOOT = ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "chests/highwatch"));
    public static final int SIZE = 27;
    private static final VoxelShape SHAPE = box(1, 0, 1, 15, 14, 15);

    public AshfordChest(Properties properties) {
        super(properties);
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
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof Entity chest) chest.open(sp);
        return InteractionResult.SUCCESS;
    }

    /** Every player's own contents, by UUID. */
    public static class Entity extends BlockEntity {
        private final Map<UUID, SimpleContainer> stores = new HashMap<>();
        private ResourceKey<LootTable> loot = LOOT;

        public Entity(BlockPos pos, BlockState state) {
            super(Ashford.ASHFORD_CHEST_ENTITY.get(), pos, state);
        }

        /** This player's contents: rolled from the loot table the first time they look in, the same slots after that. */
        public SimpleContainer contents(ServerPlayer player) {
            SimpleContainer box = stores.get(player.getUUID());
            if (box != null) return box;
            box = box();
            stores.put(player.getUUID(), box);
            if (level instanceof ServerLevel server) {
                LootParams params = new LootParams.Builder(server).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(worldPosition))
                        .withLuck(player.getLuck()).withParameter(LootContextParams.THIS_ENTITY, player).create(LootContextParamSets.CHEST);
                server.getServer().reloadableRegistries().getLootTable(loot).fill(box, params, 0L);
                CriteriaTriggers.GENERATE_LOOT.trigger(player, loot);
                com.mechanical.people.WardMemories.stock(player, box, com.mechanical.people.WardMemories.LETTER_CHANCE,
                        com.mechanical.people.WardMemories.INSIGNIA_CHANCE);
            }
            setChanged();
            return box;
        }

        /** The table every player's first look rolls (default {@link #LOOT}). */
        public void setLoot(ResourceKey<LootTable> table) {
            loot = table;
            setChanged();
        }

        public boolean opened(UUID player) {
            return stores.containsKey(player);
        }

        public void open(ServerPlayer player) {
            SimpleContainer box = contents(player);
            player.openMenu(new SimpleMenuProvider((id, inventory, who) -> ChestMenu.threeRows(id, inventory, box), getBlockState().getBlock().getName()));
            if (!player.isSpectator())
                level.playSound(null, worldPosition, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5F, 0.8F + level.getRandom().nextFloat() * 0.1F);
        }

        /** 27 slots that save with the chest and close when the player walks away. */
        private SimpleContainer box() {
            return new SimpleContainer(SIZE) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    Entity.this.setChanged();
                }

                @Override
                public boolean stillValid(Player player) {
                    return Container.stillValidBlockEntity(Entity.this, player);
                }
            };
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            if (loot != LOOT) output.store("Loot", Identifier.CODEC, loot.identifier());
            ValueOutput.ValueOutputList list = output.childrenList("Players");
            stores.forEach((id, box) -> {
                ValueOutput o = list.addChild();
                o.store("Id", UUIDUtil.CODEC, id);
                ContainerHelper.saveAllItems(o, box.getItems());
            });
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            stores.clear();
            loot = input.read("Loot", Identifier.CODEC).map(id -> ResourceKey.create(Registries.LOOT_TABLE, id)).orElse(LOOT);
            for (ValueInput in : input.childrenListOrEmpty("Players")) {
                UUID id = in.read("Id", UUIDUtil.CODEC).orElse(null);
                if (id == null) continue;
                SimpleContainer box = box();
                NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
                ContainerHelper.loadAllItems(in, items);
                for (int i = 0; i < SIZE; i++) box.getItems().set(i, items.get(i));
                stores.put(id, box);
            }
        }
    }
}
