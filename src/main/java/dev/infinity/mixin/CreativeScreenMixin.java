package dev.infinity.mixin;

import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.NonNullList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeScreenMixin {
    // The creative tab treats every slot past 45 as another hotbar slot.
    @Redirect(method="selectTab", at=@At(value="INVOKE", target="Lnet/minecraft/core/NonNullList;size()I"))
    private int standardSlots(NonNullList<?> slots) { return Math.min(slots.size(), 46); }
}
