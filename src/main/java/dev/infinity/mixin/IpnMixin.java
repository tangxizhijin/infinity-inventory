package dev.infinity.mixin;

import dev.infinity.Session;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

// IPN 2.3.8 anchors its optional inventory crafting checkbox in the
// original 2x2 area. Keep the user's own offsets relative to the new anchor.
@Pseudo
@Mixin(targets="org.anti_ad.mc.ipnext.gui.inject.SortingButtonCollectionWidget$InitWidgets", remap=false)
public abstract class IpnMixin {
    @ModifyConstant(method="reHint", constant=@Constant(intValue=113), require=0)
    private int checkboxX(int original) { return Session.enabled() ? 136 : original; }

    @ModifyConstant(method="reHint", constant=@Constant(intValue=31), require=0)
    private int checkboxY(int original) { return Session.enabled() ? 9 : original; }
}
