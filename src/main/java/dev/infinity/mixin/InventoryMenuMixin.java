package dev.infinity.mixin;

import dev.infinity.Session;
import dev.infinity.PocketCutter;
import dev.infinity.PickupFilter;
import net.minecraft.server.level.ServerPlayer;

import dev.infinity.GridSlot;
import dev.infinity.Pack;
import dev.infinity.Pages;
import java.util.List;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InventoryMenu.class)
public abstract class InventoryMenuMixin extends AbstractCraftingMenu {
    protected InventoryMenuMixin(MenuType<?> type, int id, int w, int h) { super(type, id, w, h); }

    @ModifyConstant(method="<init>", constant=@Constant(intValue=2), require=2, allow=2)
    private static int three(int original) { return Session.enabled() ? 3 : original; }

    @ModifyArg(method="<init>", index=2, at=@At(value="INVOKE",
            target="Lnet/minecraft/world/inventory/InventoryMenu;addResultSlot(Lnet/minecraft/world/entity/player/Player;II)Lnet/minecraft/world/inventory/Slot;"))
    private int outputY(int old) { return Session.enabled() ? 34 : old; }

    @Redirect(method="<init>", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/inventory/InventoryMenu;addCraftingGridSlots(II)V"))
    private void firstFour(InventoryMenu menu, int x, int y) {
        if (!Session.enabled()) {
            addCraftingGridSlots(x, y);
            return;
        }
        for (int i = 0; i < 4; ++i) addSlot(new GridSlot(craftSlots, i));
    }

    // Keep armor, inventory, hotbar and offhand indices exactly 5..45.
    @Inject(method="<init>", at=@At("TAIL"))
    private void extend(Inventory inv, boolean active, Player owner, CallbackInfo ci) {
        if (!Session.enabled()) return;
        for (int i = 4; i < 9; ++i) addSlot(new GridSlot(craftSlots, i));
        Pages pages = Pack.of(inv);
        addDataSlot(pages.word(false, 0));
        addDataSlot(pages.word(false, 16));
        addDataSlot(pages.word(true, 0));
        addDataSlot(pages.word(true, 16));
    }

    @Inject(method="getInputGridSlots", at=@At("HEAD"), cancellable=true)
    private void inputs(CallbackInfoReturnable<List<Slot>> ci) {
        if (!Session.enabled()) return;
        ci.setReturnValue(List.of(getSlot(1), getSlot(2), getSlot(3), getSlot(4),
                getSlot(46), getSlot(47), getSlot(48), getSlot(49), getSlot(50)));
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        infinity$publish();
    }

    @Override public void sendAllDataToRemote() {
        super.sendAllDataToRemote();
        infinity$publish();
    }

    @org.spongepowered.asm.mixin.Unique
    private void infinity$publish() {
        if (owner() instanceof net.minecraft.server.level.ServerPlayer p) {
            Pages pages = Pack.of(p.getInventory());
            pages.supply.flush(p, pages);
        }
    }

    @Override public boolean clickMenuButton(Player p, int id) {
        if (Session.enabled() && PickupFilter.handles(id)) {
            if (!(p instanceof ServerPlayer server) || p != owner() || p.containerMenu != this) return false;
            resetQuickCraft();
            return PickupFilter.of(server).edit(server, id);
        }
        if (Session.enabled() && id == PocketCutter.OPEN) {
            if (!(p instanceof ServerPlayer server) || p != owner() || p.containerMenu != this
                    || p.isSpectator() || p.hasInfiniteMaterials() || !p.isAlive()) return false;
            resetQuickCraft();
            removed(p);
            broadcastChanges();
            return PocketCutter.open(server);
        }
        if (!Session.enabled() || (id != Pages.PREV && id != Pages.NEXT)) return super.clickMenuButton(p, id);
        if (p != owner() || p.isSpectator() || p.level().isClientSide() || !p.isAlive()) return false;
        resetQuickCraft();
        return Pack.of(p.getInventory()).turn(p.getInventory(), id == Pages.NEXT ? 1 : -1);
    }
}
