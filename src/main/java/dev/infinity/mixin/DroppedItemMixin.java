package dev.infinity.mixin;

import com.mojang.serialization.Codec;
import dev.infinity.Counts;
import dev.infinity.PickupFilter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ItemEntity.class)
public abstract class DroppedItemMixin {
    // After vanilla pickup delay and owner checks, before inventory or offhand merging.
    @Inject(method="playerTouch", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"),
            cancellable=true)
    private void filterPickup(Player player, CallbackInfo ci) {
        if (!(player instanceof ServerPlayer p) || p.hasInfiniteMaterials() || p.isSpectator() || !p.isAlive()) return;
        ItemEntity entity = (ItemEntity)(Object)this;
        var filter = PickupFilter.of(p);
        if (entity.isRemoved() || entity.getItem().isEmpty() || !filter.blocks(entity.getItem().getItem())) return;
        ci.cancel();
        if (filter.destroys()) entity.discard();
    }

    // Death can produce a very large drop. Avoid spawning millions of entities
    // and retain it across chunk unloads. The item still has its vanilla limit.
    @Redirect(method={"addAdditionalSaveData", "readAdditionalSaveData"},
        at=@At(value="FIELD", target="Lnet/minecraft/world/item/ItemStack;CODEC:Lcom/mojang/serialization/Codec;"), require=2)
    private Codec<ItemStack> droppedCodec() { return Counts.DROP; }
}
