package dev.infinity.mixin;

import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerActionsMixin {
    @Shadow public ServerPlayer player;

    // Vanilla already checked the window id, spectator mode and stillValid.
    // Intercept here so menus with their own clickMenuButton overrides work too.
    @org.spongepowered.asm.mixin.injection.Redirect(method="handleContainerButtonClick", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/inventory/AbstractContainerMenu;clickMenuButton(Lnet/minecraft/world/entity/player/Player;I)Z"))
    private boolean page(net.minecraft.world.inventory.AbstractContainerMenu menu,
                         net.minecraft.world.entity.player.Player owner, int id) {
        if (menu != player.inventoryMenu && (id == dev.infinity.Pages.PREV || id == dev.infinity.Pages.NEXT))
            return player.isAlive() && ((dev.infinity.Session.PageMenu)menu).infinity$turn(player.getInventory(), id);
        return menu.clickMenuButton(owner, id);
    }

    @org.spongepowered.asm.mixin.injection.Redirect(method="handleSetCreativeModeSlot",
            at=@At(value="INVOKE", target="Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I"))
    private int creativeLimit(ItemStack stack, net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket packet) {
        int slot = packet.slotNum();
        return slot >= 9 && slot < 45 ? Integer.MAX_VALUE : stack.getMaxStackSize();
    }

    @Inject(method="handlePlayerAction", at=@At(value="INVOKE",
            target="Lnet/minecraft/server/level/ServerPlayer;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;",
            ordinal=1), cancellable=true)
    private void swap(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        ItemStack hand = player.getMainHandItem();
        if (hand.getCount() <= hand.getMaxStackSize()) return;
        ci.cancel();
        if (player.getOffhandItem().isEmpty()) {
            player.setItemInHand(InteractionHand.OFF_HAND, hand.split(hand.getMaxStackSize()));
            player.stopUsingItem();
        }
        player.inventoryMenu.broadcastChanges();
    }
}
