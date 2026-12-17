package dev.infinity.mixin;

import dev.infinity.Supply;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ServerGamePacketListenerImpl.class, priority=1100)
public abstract class SupplyServerMixin {
    @Inject(method="handleCustomPayload", at=@At("HEAD"), cancellable=true)
    private void fetch(ServerboundCustomPayloadPacket packet, CallbackInfo ci) {
        if (!(packet.payload() instanceof Supply.Request r)) return;
        ci.cancel();
        ServerGamePacketListenerImpl game = (ServerGamePacketListenerImpl)(Object)this;
        PacketUtils.ensureRunningOnSameThread(packet, game, game.player.level());
        if (game.player.connection == game && !game.player.isRemoved()) Supply.handle(game.player, r);
    }
}
