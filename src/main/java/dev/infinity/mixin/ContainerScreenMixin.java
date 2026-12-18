package dev.infinity.mixin;

import dev.infinity.Session;

import dev.infinity.ToolStacks;
import dev.infinity.Transfers;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Shadow @Final protected AbstractContainerMenu menu;
    @Shadow @Final protected Set<Slot> quickCraftSlots;
    @Shadow private int quickCraftingType;
    @Shadow private int quickCraftingRemainder;
    @Shadow protected boolean isQuickCrafting;
    @Unique private Slot infinity$wornDestination;

    // Render the same single recipient as the sorted server drag. Only change
    // temporary display copies, never the inventory, cursor or synced snapshots.
    @Redirect(method="extractSlot", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;copyWithCount(I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack previewWear(ItemStack cursor, int count, GuiGraphicsExtractor g, Slot slot, int x, int y) {
        if (!Session.enabled()) return cursor.copyWithCount(count);
        if (quickCraftingType != 2 && slot.getItem().isDamaged()) return slot.getItem().copyWithCount(count);
        ItemStack preview = cursor.copyWithCount(count);
        if (infinity$wornDestination != null && slot != infinity$wornDestination) ToolStacks.advance(preview);
        return preview;
    }

    @Redirect(method="extractCarriedItem", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;copyWithCount(I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack previewCursor(ItemStack cursor, int count) {
        ItemStack preview = cursor.copyWithCount(count);
        if (Session.enabled() && infinity$wornDestination != null) ToolStacks.advance(preview);
        return preview;
    }

    @Redirect(method="extractSlot", at=@At(value="INVOKE", target="Ljava/lang/Math;min(II)I"))
    private int slotCap(int itemLimit, int slotLimit) { return Session.enabled() ? slotLimit : Math.min(itemLimit, slotLimit); }

    @Redirect(method="extractSlot", at=@At(value="INVOKE",
        target="Lnet/minecraft/world/inventory/AbstractContainerMenu;getQuickCraftPlaceCount(IILnet/minecraft/world/item/ItemStack;)I"))
    private int preview(int count, int mode, ItemStack stack, GuiGraphicsExtractor g, Slot slot, int mx, int my) {
        if (!Session.enabled()) return AbstractContainerMenu.getQuickCraftPlaceCount(count, mode, stack);
        int share = Transfers.share(count, mode, stack);
        if (mode == 2) share = Math.max(0, share - slot.getItem().getCount());
        return Math.min(share, Transfers.space(slot, stack));
    }

    @Inject(method="recalculateQuickCraftRemaining", at=@At("HEAD"), cancellable=true)
    private void remainder(CallbackInfo ci) {
        if (!Session.enabled()) return;
        ci.cancel();
        ItemStack cursor = menu.getCarried();
        quickCraftingRemainder = cursor.getCount();
        infinity$wornDestination = null;
        if (!isQuickCrafting || cursor.isEmpty() || quickCraftingType == 2) return;
        int amount = Transfers.share(quickCraftSlots.size(), quickCraftingType, cursor);
        for (Slot target : quickCraftSlots) {
            if (!Transfers.accepts(target, cursor) || !target.mayPlace(cursor) || !menu.canDragTo(target)) continue;
            int moved = Math.min(amount, Transfers.space(target, cursor));
            quickCraftingRemainder -= moved;
            if (moved > 0 && cursor.isDamaged() && (infinity$wornDestination == null
                    || target.index < infinity$wornDestination.index)) infinity$wornDestination = target;
        }
    }
}
