package dev.infinity.mixin;

import dev.infinity.Session;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ServerConfigurationPacketListenerImpl.class, priority=1200)
public abstract class AnnounceMixin {
    @Inject(method="startConfiguration", at=@At("HEAD"))
    private void announce(CallbackInfo ci) {
        ((ServerConfigurationPacketListenerImpl)(Object)this).send(new ClientboundCustomPayloadPacket(new Session.Hello()));
    }
}
