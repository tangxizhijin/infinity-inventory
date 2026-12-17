package dev.infinity.mixin;

import dev.infinity.Supply;
import dev.infinity.client.ClientPick;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class SupplyClientMixin {
    @Inject(method="close", at=@At("HEAD"))
    private void disconnect(CallbackInfo ci) {
        ClientPick.disconnect((ClientPacketListener)(Object)this);
    }

    @Inject(method={"handleLogin","handleRespawn"}, at=@At("RETURN"))
    private void subscribe(CallbackInfo ci) {
        ClientPick.connect((ClientPacketListener)(Object)this);
    }

    @Inject(method="handleCustomPayload(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V",
            at=@At("HEAD"), cancellable=true)
    private void index(CustomPacketPayload payload, CallbackInfo ci) {
        if (payload instanceof Supply.Update update) {
            ClientPick.receive((ClientPacketListener)(Object)this, update);
            ci.cancel();
        }
    }
}
