package dev.infinity.mixin;

import dev.infinity.Session;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ClientCommonPacketListenerImpl.class, priority=1100)
public abstract class HandshakeMixin {
    @Shadow @Final protected Connection connection;
    @Inject(method="handleCustomPayload(Lnet/minecraft/network/protocol/common/ClientboundCustomPayloadPacket;)V",
            at=@At("HEAD"), cancellable=true)
    private void hello(ClientboundCustomPayloadPacket packet, CallbackInfo ci) {
        if ((Object)this instanceof ClientConfigurationPacketListenerImpl && packet.payload() instanceof Session.Hello) {
            ((Session.Link)connection).infinity$announce();
            ci.cancel();
        }
    }
}
