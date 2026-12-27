package dev.infinity.mixin;

import dev.infinity.PocketCutter;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

// Only the stonecutter's input container. Physical cutters keep vanilla limits.
@Mixin(targets="net.minecraft.world.inventory.StonecutterMenu$1")
public abstract class CutterInputMixin extends SimpleContainer implements PocketCutter.Input {
    @Unique private boolean infinity$portable;
    protected CutterInputMixin() { super(1); }
    public void infinity$activate() { infinity$portable = true; }
    public boolean infinity$portable() { return infinity$portable; }

    @Override public int getMaxStackSize(ItemStack stack) {
        return infinity$portable ? Integer.MAX_VALUE : super.getMaxStackSize(stack);
    }
}
