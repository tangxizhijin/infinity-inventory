package dev.infinity.mixin;

import dev.infinity.Supply;
import dev.infinity.Session;
import java.util.*;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.TypeAndCodec;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ClientboundCustomPayloadPacket.class)
public abstract class IndexCodecMixin {
    @ModifyArg(method="<clinit>", index=1, at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;codec(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$FallbackProvider;Ljava/util/List;)Lnet/minecraft/network/codec/StreamCodec;"))
    private static List<?> index(List<?> existing) {
        List<Object> types = new ArrayList<>(existing);
        types.add(new TypeAndCodec<>(Supply.Update.TYPE, Supply.Update.CODEC));
        types.add(new TypeAndCodec<>(dev.infinity.PickupFilter.State.TYPE, dev.infinity.PickupFilter.State.CODEC));
        types.add(new TypeAndCodec<>(Session.PageInfo.TYPE, Session.PageInfo.CODEC));
        return types;
    }

    @ModifyArg(method="<clinit>", index=1, at=@At(value="INVOKE", ordinal=1,
            target="Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;codec(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$FallbackProvider;Ljava/util/List;)Lnet/minecraft/network/codec/StreamCodec;"))
    private static List<?> config(List<?> existing) {
        List<Object> types = new ArrayList<>(existing);
        types.add(new TypeAndCodec<>(Session.Hello.TYPE, Session.Hello.CODEC));
        return types;
    }
}
