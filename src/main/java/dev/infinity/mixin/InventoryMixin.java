package dev.infinity.mixin;

import dev.infinity.Session;

import dev.infinity.Pack;
import dev.infinity.Pages;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
public abstract class InventoryMixin implements Pack {
    @Unique private final Pages infinity$storage = new Pages();
    @Override public Pages infinity$pages() { return infinity$storage; }
    @Unique private Inventory infinity$self() { return (Inventory)(Object)this; }

    @Inject(method="add(ILnet/minecraft/world/item/ItemStack;)Z", at=@At("HEAD"), cancellable=true)
    private void add(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> ci) {
        if (!Session.enabled()) return;
        if ((slot >= -1 && slot < 36) || slot == Inventory.SLOT_OFFHAND) {
            ci.setReturnValue(infinity$storage.deposit(infinity$self(), stack, slot, null));
        }
    }

    @Inject(method="getSlotWithRemainingSpace", at=@At("HEAD"), cancellable=true)
    private void preferOffhand(ItemStack item, CallbackInfoReturnable<Integer> ci) {
        if (!Session.enabled()) return;
        ItemStack held = infinity$self().getItem(Inventory.SLOT_OFFHAND);
        if (held.getCount() < Integer.MAX_VALUE && dev.infinity.ToolStacks.compatible(held, item))
            ci.setReturnValue(Inventory.SLOT_OFFHAND);
    }

    @Inject(method="placeItemBackInInventory(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)V",
            at=@At("HEAD"), cancellable=true)
    private void returnStack(ItemStack stack, boolean sync, Prediction prediction, CallbackInfo ci) {
        if (!Session.enabled()) return;
        Inventory inv = infinity$self();
        if (inv.add(stack) && sync && inv.player instanceof ServerPlayer p) p.containerMenu.broadcastChanges();
        ci.cancel();
    }

    @Inject(method="getContainerSize", at=@At("RETURN"), cancellable=true)
    private void size(CallbackInfoReturnable<Integer> ci) {
        if (!Session.enabled()) return;
        ci.setReturnValue(ci.getReturnValueI() + infinity$storage.hiddenSize());
    }

    @Unique private boolean infinity$extra(int i) {
        return i >= Pages.FIRST && i - Pages.FIRST < infinity$storage.hiddenSize();
    }

    @Inject(method="getItem", at=@At("HEAD"), cancellable=true)
    private void get(int i, CallbackInfoReturnable<ItemStack> ci) {
        if (infinity$extra(i)) ci.setReturnValue(infinity$storage.get(i - Pages.FIRST));
    }

    @Inject(method="setItem", at=@At("HEAD"), cancellable=true)
    private void set(int i, ItemStack item, CallbackInfo ci) {
        if (infinity$extra(i)) {
            infinity$storage.set(i - Pages.FIRST, item);
            ci.cancel();
        }
    }

    @Inject(method="removeItem(II)Lnet/minecraft/world/item/ItemStack;", at=@At("HEAD"), cancellable=true)
    private void remove(int i, int count, CallbackInfoReturnable<ItemStack> ci) {
        if (infinity$extra(i)) {
            ci.setReturnValue(infinity$storage.get(i - Pages.FIRST).split(count));
            infinity$storage.touch(i - Pages.FIRST);
        }
    }

    @Inject(method="removeItemNoUpdate", at=@At("HEAD"), cancellable=true)
    private void take(int i, CallbackInfoReturnable<ItemStack> ci) {
        if (infinity$extra(i)) {
            ci.setReturnValue(infinity$storage.get(i - Pages.FIRST));
            infinity$storage.set(i - Pages.FIRST, ItemStack.EMPTY);
        }
    }

    @Inject(method="isEmpty", at=@At("RETURN"), cancellable=true)
    private void empty(CallbackInfoReturnable<Boolean> ci) {
        if (!ci.getReturnValueZ()) return;
        for (int i = 0; i < infinity$storage.hiddenSize(); ++i) {
            if (!infinity$storage.get(i).isEmpty()) { ci.setReturnValue(false); return; }
        }
    }

    @Inject(method="replaceWith", at=@At("HEAD"))
    private void beforeReplace(Inventory other, CallbackInfo ci) {
        if (other != infinity$self()) infinity$storage.clear();
    }

    @Inject(method="replaceWith", at=@At("TAIL"))
    private void restore(Inventory other, CallbackInfo ci) { infinity$storage.copyFrom(Pack.of(other)); }

    @Inject(method="clearContent", at=@At("TAIL"))
    private void clear(CallbackInfo ci) { infinity$storage.clear(); }

    @Inject(method="dropAll", at=@At("TAIL"))
    private void drop(CallbackInfo ci) {
        Inventory inv = infinity$self();
        for (int i = 0; i < infinity$storage.hiddenSize(); ++i) {
            ItemStack s = infinity$storage.get(i);
            if (s.isEmpty()) continue;
            var entity = inv.player.createItemStackToDrop(s, true, false);
            if (entity != null) inv.player.level().addFreshEntity(entity);
        }
        infinity$storage.clear();
    }
}
