package dev.infinity.mixin;

import dev.infinity.Supply;
import java.util.*;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.TypeAndCodec;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ServerboundCustomPayloadPacket.class)
public abstract class RequestCodecMixin {
    @ModifyArg(method="<clinit>", index=1, at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;codec(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$FallbackProvider;Ljava/util/List;)Lnet/minecraft/network/codec/StreamCodec;"))
    private static List<?> request(List<?> existing) {
        List<Object> types = new ArrayList<>(existing);
        types.add(new TypeAndCodec<>(Supply.Request.TYPE, Supply.Request.CODEC));
        return types;
    }
}
