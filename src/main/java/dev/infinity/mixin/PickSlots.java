package dev.infinity.mixin;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Respect the configured pick-block slots, including Litematica's tool protections. */
@Pseudo
@Mixin(targets="fi.dy.masa.litematica.util.InventoryUtils", remap=false)
public interface PickSlots {
    @Invoker("canPickToSlot")
    static boolean infinity$allowed(Inventory inv, int slot) { throw new AssertionError(); }
    @Invoker("getEmptyPickBlockableHotbarSlot")
    static int infinity$empty(Inventory inv) { throw new AssertionError(); }
    @Invoker("getPickBlockTargetSlot")
    static int infinity$target(Player p) { throw new AssertionError(); }
}
