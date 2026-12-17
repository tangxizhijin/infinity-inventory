package dev.infinity.mixin;

import com.mojang.serialization.Codec;
import dev.infinity.Counts;
import dev.infinity.Pack;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class PlayerMixin {
    @Shadow public abstract Inventory getInventory();

    // Ordinal zero is "Inventory". The next use is "EnderItems" and must remain vanilla.
    @Redirect(method={"addAdditionalSaveData", "readAdditionalSaveData"},
        at=@At(value="FIELD", target="Lnet/minecraft/world/ItemStackWithSlot;CODEC:Lcom/mojang/serialization/Codec;", ordinal=0),
        require=2)
    private Codec<ItemStackWithSlot> inventoryCodec() { return Counts.MAIN; }

    @Inject(method="addAdditionalSaveData", at=@At("TAIL"))
    private void save(ValueOutput out, CallbackInfo ci) { Pack.of(getInventory()).save(out); }

    @Inject(method="readAdditionalSaveData", at=@At("TAIL"))
    private void load(ValueInput in, CallbackInfo ci) { Pack.of(getInventory()).load(in); }
}
