package dev.infinity.mixin;

import dev.infinity.Session;

import dev.infinity.*;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerMenu.class)
public abstract class MenuMixin {
    @Shadow private int quickcraftStatus;
    @Shadow private int quickcraftType;
    @Shadow @Final private Set<Slot> quickcraftSlots;
    @Shadow protected abstract void resetQuickCraft();
    @Shadow public abstract ItemStack getCarried();
    @Shadow public abstract void setCarried(ItemStack stack);
    @Shadow public abstract boolean canDragTo(Slot slot);
    @Shadow public abstract Slot getSlot(int slot);
    @Unique private ItemStack infinity$start = ItemStack.EMPTY;

    @Inject(method="moveItemStackTo", at=@At("HEAD"), cancellable=true)
    private void move(ItemStack src, int start, int end, boolean reverse, CallbackInfoReturnable<Boolean> ci) {
        if (!Session.enabled()) return;
        ci.setReturnValue(Transfers.move((AbstractContainerMenu)(Object)this, src, start, end, reverse));
    }

    @Inject(method="canItemQuickReplace", at=@At("HEAD"), cancellable=true)
    private static void accepts(Slot slot, ItemStack cursor, boolean ignoreSize, CallbackInfoReturnable<Boolean> ci) {
        if (!Session.enabled()) return;
        if (slot != null && slot.hasItem()) {
            ci.setReturnValue(Transfers.accepts(slot, cursor) && (ignoreSize || cursor.getCount() <= Transfers.space(slot, cursor)));
        }
    }

    @Inject(method="getQuickCraftPlaceCount", at=@At("HEAD"), cancellable=true)
    private static void share(int size, int type, ItemStack stack, CallbackInfoReturnable<Integer> ci) {
        if (!Session.enabled()) return;
        ci.setReturnValue(Transfers.share(size, type, stack));
    }

    @Inject(method="doClick", at=@At("HEAD"), cancellable=true)
    private void click(int index, int button, ContainerInput action, Player player, CallbackInfo ci) {
        if (!Session.enabled()) return;
        AbstractContainerMenu menu = (AbstractContainerMenu)(Object)this;
        if (action == ContainerInput.QUICK_CRAFT) {
            int stage = AbstractContainerMenu.getQuickcraftHeader(button);
            int type = AbstractContainerMenu.getQuickcraftType(button);
            if (stage == 0) infinity$start = getCarried().copy();
            if (stage == 1 && (index < 0 || index >= menu.slots.size() || quickcraftStatus != 1
                    || type != quickcraftType)) {
                resetQuickCraft();
                ci.cancel();
            }
            if (stage == 2) {
                ci.cancel();
                int mode = quickcraftType;
                boolean valid = quickcraftStatus == 1 && type == mode
                        && AbstractContainerMenu.isValidQuickcraftType(mode, player)
                        && !getCarried().isEmpty() && ItemStack.matches(infinity$start, getCarried());
                // Ensure prediction and server agree on which slot receives the worn tool.
                List<Slot> slots = quickcraftSlots.stream().sorted(java.util.Comparator.comparingInt(s -> s.index)).toList();
                resetQuickCraft();
                infinity$start = ItemStack.EMPTY;
                if (!valid || slots.isEmpty()) return;
                if (slots.size() == 1 && mode != 2) {
                    Slot single = slots.getFirst();
                    if (single.mayPlace(getCarried()) && Transfers.accepts(single, getCarried()) && canDragTo(single))
                        menu.clicked(single.index, mode, ContainerInput.PICKUP, player);
                    return;
                }
                int amount = Transfers.share(slots.size(), mode, getCarried());
                for (Slot slot : slots) {
                    ItemStack cursor = getCarried();
                    if (cursor.isEmpty() || !slot.mayPlace(cursor) || !canDragTo(slot)
                            || !Transfers.accepts(slot, cursor)) continue;
                    if (mode == 2) {
                        int max = Math.min(slot.getMaxStackSize(cursor), cursor.getMaxStackSize());
                        if (max > slot.getItem().getCount()) slot.setByPlayer(cursor.copyWithCount(max));
                    } else {
                        // safeInsert debits only what fits, including mixed chest/pack drags.
                        setCarried(slot.safeInsert(cursor, Math.min(amount, Transfers.space(slot, cursor))));
                    }
                }
            }
            return;
        }
        if (quickcraftStatus != 0 || index < 0 || index >= menu.slots.size()) return;
        Slot target = getSlot(index);
        if (action == ContainerInput.PICKUP && (button == 0 || button == 1)
                && ToolStacks.packSlot(target) && target.hasItem() && !getCarried().isEmpty()
                && (getCarried().isDamaged() || target.getItem().isDamaged())
                && ToolStacks.sameTools(target.getItem(), getCarried())
                && target.mayPickup(player) && target.mayPlace(getCarried())) {
            ci.cancel();
            setCarried(target.safeInsert(getCarried(), button == 1 ? 1 : getCarried().getCount()));
            return;
        }
        boolean cutterResult = index == StonecutterMenu.RESULT_SLOT
                && menu instanceof StonecutterMenu cutter && PocketCutter.active(cutter);
        if (cutterResult && action == ContainerInput.QUICK_MOVE) {
            // Avoid running vanilla's per-result loop on either side.
            ci.cancel();
            if ((button == 0 || button == 1) && menu instanceof PocketCutter portable)
                portable.quickMoveStack(player, index);
            return;
        }
        if (index == 0 && action == ContainerInput.QUICK_MOVE && (button == 0 || button == 1)
                && (menu instanceof InventoryMenu || menu instanceof CraftingMenu)) {
            ci.cancel();
            if (player instanceof ServerPlayer server) BatchCraft.run((AbstractCraftingMenu)menu, server);
            return;
        }
        // Vanilla Ctrl+Q on a result repeats until the recipe disappears.
        // A large portable grid would lock the game thread. Drop one result.
        if (action == ContainerInput.THROW && button == 1 && (cutterResult || index == 0 && menu instanceof InventoryMenu)) {
            ci.cancel();
            menu.clicked(index, 0, ContainerInput.THROW, player);
            return;
        }
        if (action == ContainerInput.PICKUP && button == 1 && getCarried().isEmpty()
                && target.getItem().getCount() == Integer.MAX_VALUE && target.mayPickup(player)) {
            // Vanilla uses (count + 1) / 2, which wraps at INT_MAX.
            setCarried(target.safeTake(1 + Integer.MAX_VALUE / 2, Integer.MAX_VALUE, player));
            ci.cancel();
        }
    }
}
