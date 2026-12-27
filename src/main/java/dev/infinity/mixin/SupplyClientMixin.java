package dev.infinity.mixin;

import dev.infinity.Supply;
import dev.infinity.Session;
import dev.infinity.Pack;
import net.minecraft.client.Minecraft;
import dev.infinity.client.ClientPick;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class SupplyClientMixin {
    @Inject(method="<init>", at=@At("TAIL"))
    private void selectLayout(CallbackInfo ci) {
        var connection = ((ClientPacketListener)(Object)this).getConnection();
        Session.enter(this, connection.isMemoryConnection() || ((Session.Link)connection).infinity$supported());
    }

    // Pre-handshake releases send 51 inventory slots to a client expecting 46.
    // Never switch layouts mid-click or apply only the first part of such a packet.
    @Inject(method="handleContainerContent", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/inventory/InventoryMenu;initializeContents(ILjava/util/List;Lnet/minecraft/world/item/ItemStack;)V"),
            cancellable=true)
    private void verifyLayout(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        var p = Minecraft.getInstance().player;
        if (p == null || p.connection != (Object)this || packet.containerId() != 0) return;
        int local = p.inventoryMenu.slots.size(), remote = packet.items().size();
        if (!Session.enabled() && local == 46 && remote == 51) {
            ci.cancel();
            p.connection.getConnection().disconnect(Component.literal(
                    "Infinity Inventory: 服务端发送了 51 格背包，但未收到版本声明。请确认双方均使用 26.3 的同一版本，并检查代理是否转发配置消息。"));
        }
    }

    @Inject(method="close", at=@At("HEAD"))
    private void disconnect(CallbackInfo ci) {
        Session.leave(this);
        ClientPick.disconnect((ClientPacketListener)(Object)this);
    }

    @Inject(method={"handleLogin","handleRespawn"}, at=@At("RETURN"))
    private void subscribe(CallbackInfo ci) {
        ClientPick.connect((ClientPacketListener)(Object)this);
    }

    @Inject(method="handleCustomPayload(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V",
            at=@At("HEAD"), cancellable=true)
    private void index(CustomPacketPayload payload, CallbackInfo ci) {
        if (!Session.enabled()) return;
        if (payload instanceof dev.infinity.PickupFilter.State state) {
            var mc = Minecraft.getInstance();
            if (mc.player != null && mc.player.connection == (Object)this
                    && mc.gui.screen() instanceof dev.infinity.client.FilterScreen screen) screen.receive(state);
            ci.cancel();
        } else if (payload instanceof Session.PageInfo info) {
            var p = Minecraft.getInstance().player;
            if (p != null && p.connection == (Object)this && info.menu() > 0 && info.menu() == p.containerMenu.containerId)
                Pack.of(p.getInventory()).receive(info.page(), info.total());
            ci.cancel();
        } else if (payload instanceof Supply.Update update) {
            ClientPick.receive((ClientPacketListener)(Object)this, update);
            ci.cancel();
        }
    }
}
