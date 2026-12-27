package dev.infinity.mixin;

import dev.infinity.PickupFilter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class FilterOwnerMixin implements PickupFilter.Owner {
    @Unique private final PickupFilter infinity$pickup = new PickupFilter();
    public PickupFilter infinity$filter() { return infinity$pickup; }

    @Inject(method="addAdditionalSaveData", at=@At("TAIL"))
    private void saveFilter(ValueOutput out, CallbackInfo ci) { infinity$pickup.save(out); }

    @Inject(method="readAdditionalSaveData", at=@At("TAIL"))
    private void loadFilter(ValueInput in, CallbackInfo ci) { infinity$pickup.load(in); }

    @Inject(method="restoreFrom", at=@At("TAIL"))
    private void restoreFilter(ServerPlayer old, boolean keep, CallbackInfo ci) {
        infinity$pickup.copyFrom(PickupFilter.of(old));
    }
}
