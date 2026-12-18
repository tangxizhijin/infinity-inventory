package dev.infinity.mixin;

import dev.infinity.Session;

import dev.infinity.ToolStacks;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HopperBlockEntity.class)
public abstract class HopperMixin {
    @Shadow private static ItemStack tryMoveInItem(Container from, Container to, ItemStack in, int slot, Direction side) {
        throw new AssertionError();
    }

    @Inject(method="tryMoveInItem", at=@At("HEAD"), cancellable=true)
    private static void limitDrop(Container from, Container to, ItemStack in, int slot, Direction side,
                                  CallbackInfoReturnable<ItemStack> ci) {
        if (!Session.enabled()) return;
        int limit = Math.min(in.getMaxStackSize(), to.getMaxStackSize(in));
        if (limit <= 0) { ci.setReturnValue(in); return; }
        if (in.getCount() <= limit) return;
        // The empty-slot path assumes all of the incoming stack fits. Let the
        // original method handle just a legal portion, then return the excess.
        ItemStack part = in.copyWithCount(limit);
        ItemStack left = tryMoveInItem(from, to, part, slot, side);
        int moved = limit - left.getCount();
        if (moved > 0) {
            in.shrink(moved);
            ToolStacks.advance(in);
        }
        ci.setReturnValue(in);
    }
}
