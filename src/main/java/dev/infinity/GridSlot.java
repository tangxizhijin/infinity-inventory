package dev.infinity;

import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class GridSlot extends Slot {
    public GridSlot(CraftingContainer grid, int i) {
        super(grid, i, 96 + 18 * (i % 3), 23 + 18 * (i / 3));
    }

    @Override public int getMaxStackSize(ItemStack stack) { return Integer.MAX_VALUE; }
}
