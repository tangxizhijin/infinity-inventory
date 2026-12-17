package dev.infinity.mixin;

import dev.infinity.Counts;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.util.NullOps;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerboundSetCreativeModeSlotPacket.class)
public abstract class CreativePacketMixin {
    // Keep the untrusted stream codec and component validation. Only the
    // creative player inventory packet may carry an extended count.
    @Redirect(method="<clinit>", at=@At(value="INVOKE", target="Lnet/minecraft/world/item/ItemStack;validatedStreamCodec(Lnet/minecraft/network/codec/StreamCodec;)Lnet/minecraft/network/codec/StreamCodec;"))
    private static StreamCodec<RegistryFriendlyByteBuf, ItemStack> validate(StreamCodec<RegistryFriendlyByteBuf, ItemStack> codec) {
        return StreamCodec.of(codec::encode, buf -> {
            ItemStack value = codec.decode(buf);
            if (!value.isEmpty()) {
                var ops = buf.registryAccess().createSerializationContext(NullOps.INSTANCE);
                Counts.DROP.encodeStart(ops, value).getOrThrow(DecoderException::new);
            }
            return value;
        });
    }
}
