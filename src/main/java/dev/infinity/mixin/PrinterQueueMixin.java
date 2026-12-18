package dev.infinity.mixin;

import dev.infinity.Session;

import dev.infinity.client.ClientPick;
import me.aleksilassila.litematica.printer.actions.Action;
import me.aleksilassila.litematica.printer.actions.PrepareAction;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** Only fetch once a placement has passed all guide checks. Discard the old
 * plan: after confirmation Printer recomputes support, orientation and reach. */
@Pseudo
@Mixin(targets="me.aleksilassila.litematica.printer.ActionHandler", remap=false)
public abstract class PrinterQueueMixin {
    @Inject(method="addActions", at=@At("HEAD"), cancellable=true)
    private void prepare(Action[] actions, CallbackInfo ci) {
        if (!Session.enabled()) return;
        for (Action action : actions) {
            if (action instanceof PrepareAction a && a.context.requiredItemSlot == ClientPick.HIDDEN) {
                ci.cancel();
                ClientPick.prepare(a.context.getItemInHand());
                return;
            }
        }
    }
    @Inject(method="acceptsActions", at=@At("HEAD"), cancellable=true)
    private void waiting(CallbackInfoReturnable<Boolean> ci) {
        if (ClientPick.waiting()) ci.setReturnValue(false);
    }
}
