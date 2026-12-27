package dev.infinity.mixin;

import dev.infinity.*;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(AbstractContainerMenu.class)
public abstract class PageMenuMixin implements Session.PageMenu {
    @Shadow protected abstract void resetQuickCraft();
    @Unique private Inventory infinity$viewer;
    @Unique private ItemStack infinity$offhand = ItemStack.EMPTY;
    @Unique private int infinity$number, infinity$total;

    @Inject(method="addSlot", at=@At("RETURN"))
    private void viewer(Slot slot, CallbackInfoReturnable<Slot> ci) {
        if (slot.container instanceof Inventory inv && slot.getContainerSlot() == 9
                && inv.player instanceof ServerPlayer && ((AbstractContainerMenu)(Object)this).containerId > 0)
            infinity$viewer = inv;
    }

    public boolean infinity$turn(Inventory inv, int button) {
        var menu = (AbstractContainerMenu)(Object)this;
        if (inv != infinity$viewer || menu != inv.player.containerMenu || Session.rows(menu, inv) == null
                || (button != Pages.PREV && button != Pages.NEXT)) return false;
        resetQuickCraft();
        return Pack.of(inv).turn(inv, button == Pages.NEXT ? 1 : -1);
    }

    // Keep vanilla data indices (furnace progress, enchant costs, etc.) untouched.
    @Inject(method="sendAllDataToRemote", at=@At("RETURN"))
    private void initial(CallbackInfo ci) { infinity$sync(true); }

    @Inject(method="broadcastChanges", at=@At("RETURN"))
    private void changed(CallbackInfo ci) { infinity$sync(false); }

    @Unique private void infinity$sync(boolean initial) {
        if (infinity$viewer == null) return;
        var menu = (AbstractContainerMenu)(Object)this;
        ServerPlayer p = (ServerPlayer)infinity$viewer.player;
        if (p.connection == null || (!initial && menu != p.containerMenu)) return;
        // Container windows do not include inventory slot 40. Correct pickup and
        // F-key predictions even if the player never closes the active menu.
        ItemStack held = infinity$viewer.getItem(Inventory.SLOT_OFFHAND);
        if (initial || !ItemStack.matches(held, infinity$offhand)) {
            infinity$offhand = held.copy();
            p.connection.send(infinity$viewer.createInventoryUpdatePacket(Inventory.SLOT_OFFHAND));
        }
        Pages pages = Pack.of(infinity$viewer);
        if (initial || infinity$number != pages.number() || infinity$total != pages.total()) {
            infinity$number = pages.number();
            infinity$total = pages.total();
            p.connection.send(new ClientboundCustomPayloadPacket(
                    new Session.PageInfo(menu.containerId, infinity$number, infinity$total)));
        }
        pages.supply.flush(p, pages);
    }
}
