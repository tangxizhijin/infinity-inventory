package dev.infinity.mixin;

import dev.infinity.client.ClientPick;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="me.aleksilassila.litematica.printer.guides.Guide", remap=false)
public abstract class PrinterGuideMixin {
    @Inject(method="getSlotWithItem", at=@At("RETURN"), cancellable=true)
    private void hidden(LocalPlayer player, ItemStack item, CallbackInfoReturnable<Integer> ci) {
        if (ci.getReturnValueI() == -1 && ClientPick.available(player, item)) ci.setReturnValue(ClientPick.HIDDEN);
    }
}
