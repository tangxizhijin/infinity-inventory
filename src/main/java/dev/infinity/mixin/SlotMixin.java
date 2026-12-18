package dev.infinity.mixin;

import dev.infinity.Session;

import dev.infinity.ToolStacks;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Slot.class)
public abstract class SlotMixin {
    @Inject(method="getMaxStackSize(Lnet/minecraft/world/item/ItemStack;)I", at=@At("HEAD"), cancellable=true)
    private void packLimit(ItemStack stack, CallbackInfoReturnable<Integer> ci) {
        if (!Session.enabled()) return;
        Slot s = (Slot)(Object)this;
        if (ToolStacks.packSlot(s)) ci.setReturnValue(Integer.MAX_VALUE);
    }

    @Inject(method="safeInsert(Lnet/minecraft/world/item/ItemStack;I)Lnet/minecraft/world/item/ItemStack;",
            at=@At("HEAD"), cancellable=true)
    private void joinTools(ItemStack input, int count, CallbackInfoReturnable<ItemStack> ci) {
        if (!Session.enabled()) return;
        Slot slot = (Slot)(Object)this;
        if (!ToolStacks.packSlot(slot) || !slot.hasItem() || input.isEmpty()) return;
        ItemStack target = slot.getItem();
        if (!input.isDamaged() && !target.isDamaged()) return;
        if (slot.mayPlace(input) && ToolStacks.merge(target, input, count, slot.getMaxStackSize(input)) > 0)
            slot.setByPlayer(target);
        ci.setReturnValue(input);
    }
}
