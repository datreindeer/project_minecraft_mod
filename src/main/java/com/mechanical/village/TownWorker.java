package com.mechanical.village;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import com.mechanical.people.Tribe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A town worker (docs/villages-plan.md phase 7): townsfolk who keep the town going and sell nothing (only traders trade).
 * The woodcutter fells trees outside the wall, hews them up, replants and carries the logs to the storehouse; the miner
 * digs a stepped quarry outside the wall and carries the stone (and what ore turns up) home; the lamplighter lights the
 * town's street lamps at dusk and puts them out at dawn; the sweeper walks the streets, picking up what lies about and
 * clearing snow; the messenger walks out of the gate with letters and back again; the drover is the one who does sell:
 * farm animals, one kind to a town, dear ({@link #stock}). All go home at night. What they bring
 * lies in the storehouse's chests, from which the traders' stock is topped up (Storehouse).
 */
public class TownWorker extends PathfinderMob implements com.mechanical.people.TribeDialog.Talker, Npc {
    public enum Role {
        WOODCUTTER, MINER, LAMPLIGHTER, SWEEPER, MESSENGER, DROVER; // saved by ordinal: new ones last

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        ItemStack tool() {
            return new ItemStack(switch (this) {
                case WOODCUTTER -> Items.IRON_AXE;
                case MINER -> Items.IRON_PICKAXE;
                case LAMPLIGHTER -> Items.TORCH;
                case SWEEPER -> Items.BRUSH;
                case MESSENGER -> Items.PAPER;
                case DROVER -> Items.LEAD;
            });
        }
    }

    private static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(TownWorker.class, EntityDataSerializers.INT);
    /** How much a worker carries before he takes it home. */
    static final int LOAD = 8;
    private BlockPos home, store, outside, quarry;
    private final List<BlockPos> lamps = new ArrayList<>(), beat = new ArrayList<>();
    private final List<ItemStack> carried = new ArrayList<>();

    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> ARMS =
            net.minecraft.network.syncher.SynchedEntityData.defineId(TownWorker.class, net.minecraft.network.syncher.EntityDataSerializers.INT);

    /** His town's arms, once known (for his colours): null before. */
    public Heraldry arms() {
        return Heraldry.unpack(entityData.get(ARMS));
    }

    public TownWorker(EntityType<? extends TownWorker> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        getNavigation().setCanOpenDoors(true); // he lives in the storehouse, behind its doors
        getNavigation().setRequiredPathLength(Households.PATH_LENGTH);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.5).add(Attributes.FOLLOW_RANGE, 48);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROLE, 0);
        builder.define(ARMS, -1);
    }

    public Role role() {
        return Role.values()[Math.floorMod(entityData.get(ROLE), Role.values().length)];
    }

    /**
     * Sets the worker up: his trade, his home (where he spends the night), the storehouse chest, a spot just outside a gate
     * (where the woodcutter, miner and messenger go out), and for the lamplighter the lamps (where the lanterns hang), for
     * the sweeper the street spots of his round.
     */
    public void setup(Role role, BlockPos home, BlockPos store, BlockPos outside, List<BlockPos> lamps, List<BlockPos> beat) {
        entityData.set(ROLE, role.ordinal());
        this.home = home.immutable();
        setHomeTo(this.home, 64);
        this.store = store.immutable();
        this.outside = outside.immutable();
        this.lamps.clear();
        this.lamps.addAll(lamps);
        this.beat.clear();
        this.beat.addAll(beat);
        setItemSlot(EquipmentSlot.MAINHAND, role.tool());
        setDropChance(EquipmentSlot.MAINHAND, 0);
        setCustomName(Component.translatable("entity.mechanical.town_worker." + role.id()));
    }

    private boolean night() {
        long t = Math.floorMod(level().getOverworldClockTime(), 24000L);
        return t > 13000 && t < 23000;
    }

    private boolean dusk() {
        long t = Math.floorMod(level().getOverworldClockTime(), 24000L);
        return t > 11500 && t < 14000;
    }

    private boolean dawn() {
        long t = Math.floorMod(level().getOverworldClockTime(), 24000L);
        return t > 22800 || t < 1500;
    }

    private int carriedCount() {
        return carried.stream().mapToInt(ItemStack::getCount).sum();
    }

    void carry(ItemStack stack) {
        for (ItemStack c : carried)
            if (ItemStack.isSameItemSameComponents(c, stack)) {
                c.grow(stack.getCount());
                return;
            }
        carried.add(stack.copy());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 0.75));
        goalSelector.addGoal(1, new net.minecraft.world.entity.ai.goal.OpenDoorGoal(this, true));
        goalSelector.addGoal(2, new HomeGoal());
        goalSelector.addGoal(3, new DeliverGoal());
        goalSelector.addGoal(4, new WorkGoal());
        goalSelector.addGoal(6, new MoveTowardsRestrictionGoal(this, 0.5));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.4));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
    }

    boolean walkTo(BlockPos p, double speed) {
        // to near the spot (a lamp hangs over its post, a tree or the stone stands in the way): a path that ends beside it
        boolean lamp = lamps.contains(p);
        var path = getNavigation().createPath(lamp ? p.below(3) : p, lamp ? 2 : 1);
        return path != null ? getNavigation().moveTo(path, speed) : getNavigation().moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, speed);
    }

    /** Bare rock, soil, sand, gravel, clay or ore: never a paving, a trodden path or anything shaped. */
    private static boolean naturalGround(BlockState s) {
        if (s.is(com.mechanical.EarthBlocks.TRODDEN_EARTH.get()) || s.is(com.mechanical.EarthBlocks.TRODDEN_MUD.get())
                || s.getBlock() instanceof com.mechanical.TrampledPathBlock) return false;
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                || s.is(net.neoforged.neoforge.common.Tags.Blocks.ORES);
    }

    /** May the miner take this block: natural ground, off the roads and outside every structure (a town's whole earthwork too). */
    static boolean diggable(ServerLevel level, BlockPos p) {
        return naturalGround(level.getBlockState(p)) && !level.getBlockState(p.above()).is(BlockTags.LOGS)
                && !com.mechanical.Mechanical.roadBed(level, p) && !level.structureManager().getStructureWithPieceAt(p, s -> true).isValid();
    }

    /** Room for a pit at q (the surface): nothing but open natural ground and trees under it and a step beyond its rim. */
    static boolean quarrySite(ServerLevel level, BlockPos q) {
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = -5; dz <= 5; dz++) {
                BlockPos column = q.offset(dx, 0, dz);
                if (!level.isLoaded(column)) return false;
                BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below();
                for (int h = 0; h < 40 && level.getBlockState(top).is(BlockTags.LOGS); h++) top = top.below();
                if (level.getBlockState(top).is(Blocks.SNOW)) top = top.below();
                if (!naturalGround(level.getBlockState(top)) || com.mechanical.Mechanical.roadBed(level, top)
                        || level.structureManager().getStructureWithPieceAt(top, s -> true).isValid()) return false;
            }
        return true;
    }

    boolean near(BlockPos p, double reach) {
        return distanceToSqr(Vec3.atBottomCenterOf(p)) <= reach * reach;
    }

    /** At night everyone but the lamplighter at his rounds goes home and stays there. */
    class HomeGoal extends Goal {
        HomeGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return home != null && night() && !(role() == Role.LAMPLIGHTER && dusk()) && !near(home, 3);
        }

        @Override
        public void start() {
            walkTo(home, 0.6);
        }

        @Override
        public void tick() {
            if (getNavigation().isDone() && !near(home, 3)) walkTo(home, 0.6);
        }
    }

    /** A full load goes to the storehouse. */
    class DeliverGoal extends Goal {
        DeliverGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return store != null && (carriedCount() >= LOAD || carriedCount() > 0 && night());
        }

        @Override
        public void start() {
            walkTo(store, 0.6);
        }

        @Override
        public void tick() {
            if (!near(store, 2.5)) {
                if (getNavigation().isDone()) walkTo(store, 0.6);
                return;
            }
            Storehouse.put((ServerLevel) level(), store, carried);
            carried.clear();
            swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            playSound(SoundEvents.BARREL_CLOSE, 0.6F, 1.0F);
        }

        @Override
        public boolean canContinueToUse() {
            return !carried.isEmpty();
        }
    }

    /** The day's work, by trade. */
    class WorkGoal extends Goal {
        private BlockPos target;
        private int ticks, swings, step;
        private com.mechanical.FelledLogEntity log;

        WorkGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (getRandom().nextInt(40) != 0 || !(level() instanceof ServerLevel level)) return false;
            target = null;
            log = null;
            switch (role()) {
                case WOODCUTTER -> target = night() ? null : findTree(level);
                case MINER -> target = night() ? null : nextQuarryBlock(level);
                case LAMPLIGHTER -> target = nextLamp(level);
                case SWEEPER -> target = night() || beat.isEmpty() ? null : beat.get(step++ % beat.size());
                case MESSENGER -> target = night() || outside == null ? null : outside.offset(getRandom().nextInt(41) - 20, 0, getRandom().nextInt(41) - 20);
            }
            return target != null;
        }

        @Override
        public void start() {
            ticks = swings = 0;
            walkTo(target, 0.55);
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && ticks < 1200 && !(night() && role() != Role.LAMPLIGHTER);
        }

        @Override
        public void stop() {
            target = null;
            log = null;
        }

        @Override
        public void tick() {
            ticks++;
            ServerLevel level = (ServerLevel) level();
            getLookControl().setLookAt(Vec3.atCenterOf(target));
            double reach = role() == Role.MESSENGER || role() == Role.SWEEPER ? 2.0 : 2.4;
            // a lamp hangs three or four blocks up its post: the lamplighter reaches it with his pole from the ground
            double rise = role() == Role.LAMPLIGHTER ? 5.0 : 2.5;
            double dx = getX() - (target.getX() + 0.5), dz = getZ() - (target.getZ() + 0.5);
            if (dx * dx + dz * dz > reach * reach || Math.abs(getY() - target.getY()) > rise) {
                if (getNavigation().isDone()) walkTo(target, 0.55);
                return;
            }
            getNavigation().stop();
            switch (role()) {
                case WOODCUTTER -> chop(level);
                case MINER -> dig(level);
                case LAMPLIGHTER -> {
                    boolean lit = level.getBlockState(target).is(Blocks.LANTERN);
                    level.setBlock(target, lit ? Blocks.AIR.defaultBlockState() : Blocks.LANTERN.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
                    swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
                    level.playSound(null, target, lit ? SoundEvents.CANDLE_EXTINGUISH : SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
                    target = null;
                }
                case SWEEPER -> sweep(level);
                case MESSENGER -> {
                    if (ticks > 200) target = null; // a rest at the far end, then back through the gate
                }
            }
        }

        // ---- woodcutter ----

        private BlockPos findTree(ServerLevel level) {
            // felled trees he left lying are hewn up first
            var logs = level.getEntitiesOfClass(com.mechanical.FelledLogEntity.class, getBoundingBox().inflate(40, 12, 40),
                    l -> !l.isPassenger() && !l.isPulled() && l.size() > 0 && Towns.townAt(level, l.blockPosition()) == null);
            if (!logs.isEmpty()) {
                log = logs.getFirst();
                return log.cellPos(log.size() - 1);
            }
            if (outside == null) return null;
            for (int i = 0; i < 50; i++) {
                BlockPos col = outside.offset(getRandom().nextInt(57) - 28, 0, getRandom().nextInt(57) - 28);
                if (!level.isLoaded(col) || Towns.townAt(level, col) != null) continue;
                BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, col).below();
                for (int h = 0; h < 40 && level.getBlockState(p.below()).is(BlockTags.LOGS); h++) p = p.below();
                if (Math.abs(p.getY() - outside.getY()) <= 12 && com.mechanical.people.ChopWoodGoal.naturalTrunk(level, p)) return p.immutable();
            }
            return null;
        }

        private void chop(ServerLevel level) {
            if (ticks % 14 != 0) return;
            BlockState s = log != null ? log.states().get(Math.max(0, log.indexAt(target))) : level.getBlockState(target);
            swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            level.playSound(null, target, s.getSoundType().getHitSound(), SoundSource.NEUTRAL, 1.0F, 0.8F);
            Vec3 c = Vec3.atCenterOf(target);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), c.x, c.y, c.z, 8, 0.3, 0.3, 0.3, 0.05);
            if (++swings < (log != null ? 5 : 14)) return;
            swings = 0;
            if (log != null) {
                if (log.isAlive() && log.indexAt(target) >= 0 && com.mechanical.FelledLogEntity.removeAt(level, target)) carry(new ItemStack(s.getBlock().asItem()));
                target = log.isAlive() && log.size() > 0 ? log.cellPos(log.size() - 1) : null;
                return;
            }
            var tree = s.is(BlockTags.LOGS) ? com.mechanical.TreeFelling.find(level, target) : null;
            if (tree != null && tree.logs().stream().allMatch(p -> Towns.townAt(level, p) == null)) {
                Direction away = Direction.getApproximateNearest(c.x - getX(), 0, c.z - getZ());
                com.mechanical.people.PlantGoal.fellAndReplant(level, target, tree, away, TownWorker.this, getMainHandItem());
                level.playSound(null, target, SoundEvents.WOOD_BREAK, SoundSource.NEUTRAL, 1.2F, 0.6F);
            }
            target = null; // the tree falls; once it lies he comes back to hew it up
        }

        // ---- miner ----

        /**
         * The quarry: a 7 x 7 pit out past everything the town built, dug in steps (each layer one ring smaller, so he can
         * walk down into it) six deep; when done, the next pit is opened. Only ground that {@link #diggable} allows goes.
         */
        private BlockPos nextQuarryBlock(ServerLevel level) {
            if (outside == null) return null;
            for (int tries = 0; tries < 24; tries++) {
                if (quarry == null) {
                    int dx = getRandom().nextInt(97) - 48, dz = getRandom().nextInt(97) - 48;
                    if (Math.max(Math.abs(dx), Math.abs(dz)) < 20) continue; // nearer lies the town's own earthwork
                    BlockPos q = outside.offset(dx, 0, dz);
                    if (!level.isLoaded(q)) continue;
                    q = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q);
                    if (Math.abs(q.getY() - outside.getY()) > 12 || !quarrySite(level, q)) continue;
                    quarry = q;
                }
                for (int depth = 1; depth <= 6; depth++) {
                    int r = Math.max(0, 3 - (depth - 1) / 2);
                    for (int dx = -r; dx <= r; dx++)
                        for (int dz = -r; dz <= r; dz++) {
                            BlockPos p = quarry.offset(dx, -depth, dz);
                            if (diggable(level, p)) return p;
                        }
                }
                quarry = null; // dug out, or (a pit saved by an older version) somewhere he may not dig: open another
            }
            return null;
        }

        private void dig(ServerLevel level) {
            if (ticks % 12 != 0) return;
            BlockState s = level.getBlockState(target);
            if (!diggable(level, target)) {
                target = null;
                return;
            }
            swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            level.playSound(null, target, s.getSoundType().getHitSound(), SoundSource.BLOCKS, 1.0F, 0.8F);
            Vec3 c = Vec3.atCenterOf(target);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), c.x, c.y, c.z, 6, 0.3, 0.3, 0.3, 0.05);
            if (++swings < 8) return;
            for (ItemStack drop : net.minecraft.world.level.block.Block.getDrops(s, level, target, null, TownWorker.this, getMainHandItem())) carry(drop);
            // now and then a seam turns up in the stone
            if (s.is(BlockTags.BASE_STONE_OVERWORLD) && getRandom().nextInt(40) == 0) carry(new ItemStack(getRandom().nextBoolean() ? Items.COAL : Items.RAW_IRON));
            level.removeBlock(target, false);
            level.playSound(null, target, s.getSoundType().getBreakSound(), SoundSource.BLOCKS, 1.0F, 0.9F);
            target = null;
        }

        // ---- lamplighter ----

        /** At dusk the next lamp still dark, at dawn the next one still lit. */
        private BlockPos nextLamp(ServerLevel level) {
            boolean lighting = dusk(), dousing = dawn();
            if (!lighting && !dousing) return null;
            for (BlockPos p : lamps) {
                if (!level.isLoaded(p)) continue;
                boolean lit = level.getBlockState(p).is(Blocks.LANTERN);
                if (lighting && !lit && level.getBlockState(p).isAir() || dousing && lit) return p;
            }
            return null;
        }

        // ---- sweeper ----

        private void sweep(ServerLevel level) {
            if (ticks % 10 != 0) return;
            swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            level.playSound(null, blockPosition(), SoundEvents.BRUSH_GENERIC, SoundSource.NEUTRAL, 0.6F, 1.0F);
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(5, 2, 5), e -> !e.hasPickUpDelay())) {
                carry(item.getItem());
                item.discard();
            }
            for (BlockPos p : BlockPos.betweenClosed(blockPosition().offset(-2, -1, -2), blockPosition().offset(2, 1, 2)))
                if (level.getBlockState(p).is(Blocks.SNOW)) level.removeBlock(p, false);
            if (++swings >= 6) target = null;
        }
    }

    @Override
    public void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (entityData.get(ARMS) < 0 && tickCount % 40 == 7) { // wear the town's colours once its arms are known
            Tribe t = town();
            if (t != null) entityData.set(ARMS, Heraldry.of(t.id).pack());
        }
        if (home == null) { // not set up by a town (an egg, a command): at home where he stands, in the trade he has
            BlockPos here = blockPosition();
            setup(role(), here, here, here, List.of(), List.of(here));
        }
        if (tickCount % 600 == 1 && store != null) { // the town learns where its stores are
            Tribe t = town();
            if (t != null) Storehouse.register(level, t.id, store);
        }
    }

    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
            net.minecraft.world.entity.EntitySpawnReason reason, net.minecraft.world.entity.SpawnGroupData data) {
        var out = super.finalizeSpawn(level, difficulty, reason, data);
        if (home == null && reason == net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE) // from an egg: a trade at random
            entityData.set(ROLE, getRandom().nextInt(Role.values().length));
        return out;
    }

    /** What a drover may sell, and its price in Gold Coins. */
    public record Stock(EntityType<? extends net.minecraft.world.entity.animal.Animal> type, int gold) {}

    static final List<Stock> STOCK = List.of(new Stock(net.minecraft.world.entity.EntityTypes.CHICKEN, 1), new Stock(net.minecraft.world.entity.EntityTypes.PIG, 2),
            new Stock(net.minecraft.world.entity.EntityTypes.SHEEP, 2), new Stock(net.minecraft.world.entity.EntityTypes.COW, 3));

    /** The one kind this town's drover sells: it follows from the town (from himself, outside one), so it never changes. */
    public Stock stock() {
        Tribe town = town();
        return STOCK.get(Math.floorMod((town != null ? town.id : getUUID()).hashCode(), STOCK.size()));
    }

    /** Takes the price and puts the animal where the buyer stands; false (nothing taken) if he cannot pay. */
    boolean sell(Player player) {
        Stock stock = stock();
        ServerLevel level = (ServerLevel) level();
        var animal = stock.type().create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        if (animal == null || !com.mechanical.Coins.pay(player, stock.gold() * com.mechanical.Coins.GOLD)) return false;
        animal.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
        animal.finalizeSpawn(level, level.getCurrentDifficultyAt(player.blockPosition()), net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED, null);
        animal.setPersistenceRequired();
        level.addFreshEntity(animal);
        return true;
    }

    /** Buy: the price in gold (change given), and the animal stands beside the buyer, his to keep (it never despawns). */
    @Override
    public void answer(ServerPlayer player, int choice) {
        if (choice != com.mechanical.people.TribeDialog.CHOOSE_BUY || role() != Role.DROVER) return;
        if (!sell(player)) {
            playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
            com.mechanical.people.TribeDialog.open(player, this, Component.translatable("message.mechanical.town_worker.drover.poor", stock().gold()), 0);
            return;
        }
        playSound(SoundEvents.VILLAGER_YES, 1.0F, 1.0F);
        Towns.award(player, "town_drover");
        com.mechanical.people.TribeDialog.open(player, this, Component.translatable("message.mechanical.town_worker.drover.sold"), com.mechanical.people.TribeDialog.BUY);
    }

    /** Workers sell nothing: a word about their work instead. Only the drover has a Buy button, unless the town dislikes you. */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            boolean drover = role() == Role.DROVER;
            Stock stock = stock();
            Component text = drover ? Component.translatable("message.mechanical.town_worker.drover", stock.type().getDescription(), stock.gold())
                    : Component.translatable("message.mechanical.town_worker." + role().id());
            Tribe town = town();
            if (town != null) text = com.mechanical.people.NpcTalk.join(com.mechanical.people.NpcTalk.mood("town", town.reputation(sp)), text);
            getNavigation().stop();
            getLookControl().setLookAt(sp);
            com.mechanical.people.TribeDialog.open(sp, this, text, drover && (town == null || town.reputation(sp) >= 0) ? com.mechanical.people.TribeDialog.BUY : 0);
            playSound(SoundEvents.VILLAGER_AMBIENT, 1.0F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    public Tribe town() {
        return level() instanceof ServerLevel level ? Towns.tribeAt(level, home != null ? home : blockPosition()) : null;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (entityData.get(ARMS) >= 0) out.putInt("arms", entityData.get(ARMS));
        out.putInt("role", entityData.get(ROLE));
        if (home != null) out.putLong("home", home.asLong());
        if (store != null) out.putLong("store", store.asLong());
        if (outside != null) out.putLong("outside", outside.asLong());
        if (quarry != null) out.putLong("quarry", quarry.asLong());
        out.store("lamps", BlockPos.CODEC.listOf(), List.copyOf(lamps));
        out.store("beat", BlockPos.CODEC.listOf(), List.copyOf(beat));
        out.store("carried", ItemStack.CODEC.listOf(), List.copyOf(carried));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        in.getInt("arms").ifPresent(a -> entityData.set(ARMS, a));
        entityData.set(ROLE, in.getInt("role").orElse(0));
        in.getLong("home").ifPresent(p -> {
            home = BlockPos.of(p);
            setHomeTo(home, 64);
        });
        in.getLong("store").ifPresent(p -> store = BlockPos.of(p));
        in.getLong("outside").ifPresent(p -> outside = BlockPos.of(p));
        in.getLong("quarry").ifPresent(p -> quarry = BlockPos.of(p));
        lamps.clear();
        in.read("lamps", BlockPos.CODEC.listOf()).ifPresent(lamps::addAll);
        beat.clear();
        in.read("beat", BlockPos.CODEC.listOf()).ifPresent(beat::addAll);
        carried.clear();
        in.read("carried", ItemStack.CODEC.listOf()).ifPresent(carried::addAll);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.VILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VILLAGER_DEATH;
    }
}
