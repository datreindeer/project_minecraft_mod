package com.mechanical.magic;

import org.jspecify.annotations.Nullable;

import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * The Gem Cutter's benches (Novice and Castle Arcane): gem and dust, or (Arcane) gem and rune, make a result, see {@link GemCutting}.
 * The result pocket shows what a success gives; the roll happens on the server when you click it, and the click never moves the
 * stack by itself, so a failed cut or a shift-click cannot duplicate anything. Slot positions: client/GemCutterScreen.
 */
public class GemCutterMenu extends AbstractContainerMenu {
    public static final int GEM = 0, DUST = 1, RUNE = 2, RESULT = 3, INV = 4;
    public static final int GEM_X = 26, DUST_X = 62, RUNE_X = 98, SLOT_Y = 34, RESULT_X = 26, RESULT_Y = 84, INVENTORY_X = 8, INVENTORY_Y = 142;

    private final ContainerLevelAccess access;
    /** Synced to the client (the client builds the menu without knowing the bench). */
    private final DataSlot arcane = DataSlot.standalone();
    private final @Nullable Block block;
    private final Player player;
    private final ResultContainer result = new ResultContainer();
    private final SimpleContainer inputs = new SimpleContainer(3) {
        @Override
        public void setChanged() {
            super.setChanged();
            GemCutterMenu.this.slotsChanged(this);
        }
    };

    public GemCutterMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, ContainerLevelAccess.NULL, false, null);
    }

    public GemCutterMenu(int containerId, Inventory inventory, ContainerLevelAccess access, boolean arcane, @Nullable Block block) {
        super(Staffs.GEM_MENU.get(), containerId);
        this.access = access;
        this.arcane.set(arcane ? 1 : 0);
        addDataSlot(this.arcane);
        this.block = block;
        this.player = inventory.player;
        addSlot(new Slot(inputs, GEM, GEM_X, SLOT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return StaffStats.row(stack.getItem()) != null || arcane() && GemCutting.magicCut(stack.getItem()) != null;
            }
        });
        addSlot(new Slot(inputs, DUST, DUST_X, SLOT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return StaffStats.dust(stack.getItem()) > 0;
            }
        });
        addSlot(new Slot(inputs, RUNE, RUNE_X, SLOT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return arcane() && Runes.isRune(stack);
            }

            @Override
            public boolean isActive() {
                return arcane();
            }
        });
        addSlot(new Slot(result, 0, RESULT_X, RESULT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public boolean mayPickup(Player player) {
                return false; // taking goes through clicked(): the cut is a roll
            }
        });
        addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
    }

    public boolean arcane() {
        return arcane.get() == 1;
    }

    /** What the bench would do now for this player (null: nothing): with a rune in its pocket it attunes, and leaves the dust. Also used by the screen, with the client's own MAGIC level. */
    public GemCutting.@Nullable Job job(int level) {
        ItemStack rune = inputs.getItem(RUNE);
        if (!rune.isEmpty()) return arcane() ? GemCutting.attune(inputs.getItem(GEM), rune.getItem()) : null;
        return GemCutting.job(arcane(), inputs.getItem(GEM).getItem(), inputs.getItem(DUST).getItem(), level);
    }

    /** What a success gives: the gem with its new element, or the job's item, still attuned if the gem was. */
    private ItemStack made(GemCutting.Job job) {
        ItemStack gem = inputs.getItem(GEM);
        if (job.kind() == GemCutting.Kind.ATTUNE) {
            ItemStack out = gem.copyWithCount(1);
            out.set(Staffs.GEM_ATTUNEMENT.get(), Runes.of(inputs.getItem(RUNE).getItem()).spell().element());
            return out;
        }
        ItemStack out = new ItemStack(job.out());
        out.set(Staffs.GEM_ATTUNEMENT.get(), gem.get(Staffs.GEM_ATTUNEMENT.get()));
        return out;
    }

    private int level() {
        return Skills.level(player, Skill.MAGIC);
    }

    @Override
    public void slotsChanged(Container container) {
        GemCutting.Job job = inputs.getItem(GEM).isEmpty() ? null : job(level());
        result.setItem(0, job != null && level() >= job.needs() ? made(job) : ItemStack.EMPTY);
        broadcastChanges();
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput type, Player player) {
        if (slotId != RESULT) {
            super.clicked(slotId, button, type, player);
            return;
        }
        if (player instanceof ServerPlayer sp && (type == ContainerInput.PICKUP || type == ContainerInput.QUICK_MOVE)) cut(sp);
    }

    /** One cut: the roll, the items, the XP and the advancements. Only here do the inputs change. */
    void cut(ServerPlayer sp) {
        cut(sp, sp.getRandom().nextDouble() * 100);
    }

    /** The cut with its roll (0 to 100) given: it succeeds when the roll is under the chance. */
    void cut(ServerPlayer sp, double roll) {
        GemCutting.Job job = job(level());
        if (job == null || inputs.getItem(GEM).isEmpty()) return;
        if (level() < job.needs()) {
            sp.sendOverlayMessage(Component.translatable("gui.mechanical.gem_cutter.needs", job.needs()));
            return;
        }
        boolean success = roll < job.chance(), attune = job.kind() == GemCutting.Kind.ATTUNE;
        ItemStack out = made(job); // before the gem and rune go
        inputs.removeItem(attune ? RUNE : DUST, 1);
        if (success) {
            inputs.removeItem(GEM, 1);
            sp.getInventory().placeItemBackInInventory(out, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        if (attune) {
            Skills.addXp(sp, Skill.MAGIC, GemCutting.XP_ATTUNE);
            Skills.award(sp, "folklore/attuned_gem");
            Spells.play(sp, Spells.sound("rune.inscribe"), 1, 1.2F);
            return;
        }
        if (job.kind() == GemCutting.Kind.MAGIC_CUT) {
            Skills.addXp(sp, Skill.MAGIC, GemCutting.XP_MAGIC_CUT);
            Skills.award(sp, "folklore/first_magic_cut");
        } else {
            Skills.addXp(sp, Skill.MAGIC, success ? GemCutting.XP_FLAWLESS : GemCutting.XP_FAIL);
            if (success) Skills.award(sp, "bronze_age/first_flawless");
            else sp.sendOverlayMessage(Component.translatable("gui.mechanical.gem_cutter.failed"));
        }
        access.execute((level, pos) -> level.playSound(null, pos, success ? net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_RESONATE
                : net.minecraft.sounds.SoundEvents.GRINDSTONE_USE, net.minecraft.sounds.SoundSource.BLOCKS, 1, success ? 1.3F : 0.8F));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        if (index == RESULT) return ItemStack.EMPTY;
        if (index < RESULT) {
            if (!moveItemStackTo(stack, INV, INV + 36, false)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            for (int to = GEM; to <= RUNE && !moved; to++)
                if (slots.get(to).mayPlace(stack)) moved = moveItemStackTo(stack, to, to + 1, false);
            if (!moved) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return stack.getCount() == copy.getCount() ? ItemStack.EMPTY : copy;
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
