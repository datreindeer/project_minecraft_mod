package com.mechanical.magic;

import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * The staff maker's bench, a Y of pockets (docs/staff-crafting-plan.md): gem top left, dust top right, two rough logs below in a
 * column, the staff on the right. All four must be filled; taking the staff uses one of each, records the crafter's MAGIC level
 * and pays MAGIC XP (Novice 25, Arcane 50). Slot positions are drawn by client/StaffBenchScreen.
 * Below them two pockets for runes ({@link Runes}, from {@link Runes#INSCRIBE_LEVEL}): a rune alone goes onto the staff being
 * made; with a finished staff beside it the result is that same staff, inscribed. {@link #SCRAPE} removes
 * (and destroys) the active one. A staff takes one rune; at the Arcane bench a Runed Core in the rune pocket opens a second slot.
 */
public class StaffBenchMenu extends AbstractContainerMenu {
    public static final int GEM = 0, DUST = 1, LOG1 = 2, LOG2 = 3, STAFF = 4, RUNE = 5, RESULT = 6, INV = 7;
    /** The menu button that scrapes the rune off the staff in its pocket. */
    public static final int SCRAPE = 0;
    public static final int GEM_X = 18, DUST_X = 50, TOP_Y = 32, LOG_X = 34, LOG1_Y = 66, LOG2_Y = 96, RESULT_X = 112, RESULT_Y = 72,
            STAFF_X = 18, RUNE_X = 50, RUNE_Y = 147, INVENTORY_X = 86, INVENTORY_Y = 168; // a staff of pockets, the result, the stats box beside; fits 1080p at GUI scale 4

    private final ContainerLevelAccess access;
    private final String bench;
    /** Synced to the client, which builds the menu without knowing the bench (the screen's hint). */
    private final DataSlot arcaneFlag = DataSlot.standalone();
    private final @Nullable Block block;
    private final Player player;
    /** Drawn once per opening: a Flawless Opal's second element. */
    private final int seed;
    private final ResultContainer result = new ResultContainer();
    /** Does what lies in the rune pocket go into the result shown? */
    private boolean runeUsed;
    private final SimpleContainer inputs = new SimpleContainer(6) {
        @Override
        public void setChanged() {
            super.setChanged();
            StaffBenchMenu.this.slotsChanged(this);
        }
    };

    public StaffBenchMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, ContainerLevelAccess.NULL, StaffStats.NOVICE_BENCH, null);
    }

    public StaffBenchMenu(int containerId, Inventory inventory, ContainerLevelAccess access, String bench, @Nullable Block block) {
        super(Staffs.MENU.get(), containerId);
        this.access = access;
        this.bench = bench;
        arcaneFlag.set(StaffStats.ARCANE_BENCH.equals(bench) ? 1 : 0);
        addDataSlot(arcaneFlag);
        this.block = block;
        this.player = inventory.player;
        this.seed = player.getRandom().nextInt();
        input(GEM, GEM_X, TOP_Y, s -> StaffStats.takesGem(arcane(), s.getItem()));
        input(DUST, DUST_X, TOP_Y, s -> StaffStats.dust(s.getItem()) > 0);
        input(LOG1, LOG_X, LOG1_Y, s -> StaffStats.wood(s.getItem()) != null);
        input(LOG2, LOG_X, LOG2_Y, s -> StaffStats.wood(s.getItem()) != null);
        input(STAFF, STAFF_X, RUNE_Y, s -> s.has(Staffs.STAFF_PARTS.get()));
        input(RUNE, RUNE_X, RUNE_Y, s -> Runes.isRune(s) && Runes.canInscribe(player) || Runes.isCore(s) && arcane() && Runes.canOpen(player));
        addSlot(new Slot(result, 0, RESULT_X, RESULT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public void onTake(Player player, ItemStack carried) {
                // read first, taking the inputs changes them; finished: a new staff
                boolean finished = inputs.getItem(STAFF).isEmpty(), rune = runeUsed, core = Runes.isCore(inputs.getItem(RUNE));
                if (player instanceof ServerPlayer sp) {
                    if (finished) made(sp, carried);
                    if (rune) inscribed(sp, carried, core);
                }
                if (finished) for (int i = GEM; i <= LOG2; i++) inputs.removeItem(i, 1);
                else inputs.removeItem(STAFF, 1);
                if (rune) inputs.removeItem(RUNE, 1);
                super.onTake(player, carried);
            }
        });
        addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
    }

    private void input(int index, int x, int y, Predicate<ItemStack> takes) {
        addSlot(new Slot(inputs, index, x, y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return takes.test(stack);
            }
        });
    }

    public boolean arcane() {
        return arcaneFlag.get() == 1;
    }

    private void made(ServerPlayer sp, ItemStack staff) {
        Skills.addXp(sp, Skill.MAGIC, arcane() ? 50 : 25);
        Skills.award(sp, "bronze_age/first_staff");
        StaffStats.Parts parts = staff.get(Staffs.STAFF_PARTS.get());
        if (parts == null) return;
        var moonwood = com.mechanical.Mechanical.ROUGH_LOGS.get("moonwood").get();
        if (parts.log1() == moonwood || parts.log2() == moonwood) Skills.award(sp, "bronze_age/moonwood_staff");
        if (StaffStats.flawless(parts.gem())) Skills.award(sp, "bronze_age/flawless_staff");
        if (arcane() && StaffStats.element(parts).highEnd()) Skills.award(sp, "folklore/high_end_staff");
    }

    private static void inscribed(ServerPlayer sp, ItemStack staff, boolean core) {
        Skills.addXp(sp, Skill.MAGIC, Runes.INSCRIBE_XP);
        if (!core) Skills.award(sp, "bronze_age/inscribed_staff");
        if (Runes.canSwitch(staff)) Skills.award(sp, "folklore/second_rune");
        Spells.play(sp, Spells.sound("rune.inscribe"), 1, 1);
    }

    /** {@code staff} with what lies in the rune pocket on it, or empty: nothing there, or it cannot go on. */
    private ItemStack withRune(ItemStack staff) {
        ItemStack rune = inputs.getItem(RUNE);
        if (Runes.isCore(rune)) return arcane() && Runes.canOpen(player) && !Runes.twoSlots(staff) ? Runes.open(staff) : ItemStack.EMPTY;
        return Runes.isRune(rune) && Runes.canInscribe(player) && Runes.takes(staff, rune.getItem()) ? Runes.inscribe(staff, rune.getItem(), arcane()) : ItemStack.EMPTY;
    }

    /** With a staff in its pocket the result is that staff with the rune on it; else a new one of the four parts, the rune on it if there is one. */
    @Override
    public void slotsChanged(Container container) {
        ItemStack old = inputs.getItem(STAFF);
        if (!old.isEmpty()) {
            ItemStack changed = withRune(old);
            runeUsed = !changed.isEmpty();
            result.setItem(0, changed);
            broadcastChanges();
            return;
        }
        ItemStack gem = inputs.getItem(GEM), dust = inputs.getItem(DUST), log1 = inputs.getItem(LOG1), log2 = inputs.getItem(LOG2);
        ItemStack made = StaffStats.fits(arcane(), log1.getItem(), log2.getItem(), gem.getItem(), dust.getItem())
                ? Staffs.make(new StaffStats.Parts(log1.getItem(), log2.getItem(), gem.getItem(), dust.getItem(), bench, Skills.level(player, Skill.MAGIC), seed,
                        StaffStats.gem(gem.getItem()) == null ? null : gem.get(Staffs.GEM_ATTUNEMENT.get())))
                : ItemStack.EMPTY;
        ItemStack runed = made.isEmpty() ? made : withRune(made);
        runeUsed = !runed.isEmpty();
        result.setItem(0, runeUsed ? runed : made);
        broadcastChanges();
    }

    /** {@link #SCRAPE}: the active rune is destroyed, the staff is as it was before it. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        ItemStack staff = inputs.getItem(STAFF);
        if (id != SCRAPE || Runes.on(staff) == null) return false;
        if (player instanceof ServerPlayer sp) {
            Runes.scrape(staff);
            inputs.setChanged();
            Spells.play(sp, Spells.sound("rune.scrape"), 1, 1);
        }
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        if (index == RESULT) {
            if (!moveItemStackTo(stack, INV, INV + 36, true)) return ItemStack.EMPTY;
            slot.onQuickCraft(stack, copy);
        } else if (index < INV) {
            if (!moveItemStackTo(stack, INV, INV + 36, false)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            for (int to = GEM; to < RESULT && !moved; to++) // logs: the first log pocket, then the second
                if (slots.get(to).mayPlace(stack) && (slots.get(to).getItem().isEmpty() || ItemStack.isSameItemSameComponents(slots.get(to).getItem(), stack)))
                    moved = moveItemStackTo(stack, to, to + 1, false);
            if (!moved) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, index == RESULT ? copy : stack); // the moved stack is empty by now: the staff's awards read the copy
        return copy;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
        return target.container != result && super.canTakeItemForPickAll(carried, target);
    }

    @Override
    public boolean stillValid(Player player) {
        return block == null || stillValid(access, player, block);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        access.execute((level, pos) -> clearContainer(player, inputs));
    }
}
