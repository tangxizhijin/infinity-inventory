package dev.infinity.mixin;

import com.mojang.serialization.Codec;
import dev.infinity.Counts;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ItemEntity.class)
public abstract class DroppedItemMixin {
    // Death can produce a very large drop. Avoid spawning millions of entities
    // and retain it across chunk unloads. The item still has its vanilla limit.
    @Redirect(method={"addAdditionalSaveData", "readAdditionalSaveData"},
        at=@At(value="FIELD", target="Lnet/minecraft/world/item/ItemStack;CODEC:Lcom/mojang/serialization/Codec;"), require=2)
    private Codec<ItemStack> droppedCodec() { return Counts.DROP; }
}
