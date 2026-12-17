package dev.infinity.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.infinity.client.ClientPick;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="fi.dy.masa.litematica.util.WorldUtils", remap=false)
public abstract class EasyLegacyMixin {
    @Shadow private static InteractionResult doEasyPlaceAction(Minecraft mc) { throw new AssertionError(); }

    @Inject(method="doEasyPlaceAction", cancellable=true, at=@At(value="INVOKE",
            target="Lfi/dy/masa/litematica/util/InventoryUtils;schematicWorldPickBlock(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Level;Lnet/minecraft/client/Minecraft;)V"))
    private static void pick(Minecraft mc, CallbackInfoReturnable<InteractionResult> ci,
            @Local(ordinal=0) ItemStack stack, @Local(ordinal=0) BlockPos pos) {
        if (ClientPick.beforeEasy(stack, pos, () -> doEasyPlaceAction(mc)))
            ci.setReturnValue(InteractionResult.SUCCESS);
    }
}
