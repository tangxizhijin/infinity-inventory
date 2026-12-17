package dev.infinity;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class Transfers {
    private Transfers() {}

    public static int share(int slots, int type, ItemStack cursor) {
        if (slots <= 0 || cursor.isEmpty()) return 0;
        return switch (type) {
            case 0 -> cursor.getCount() / slots;
            case 1 -> 1;
            case 2 -> cursor.getMaxStackSize();
            default -> 0;
        };
    }

    public static int space(Slot slot, ItemStack cursor) {
        return Math.max(0, slot.getMaxStackSize(cursor) - slot.getItem().getCount());
    }

    public static boolean accepts(Slot slot, ItemStack cursor) {
        if (space(slot, cursor) <= 0) return false;
        if (!slot.hasItem()) return true;
        return ToolStacks.packSlot(slot) ? ToolStacks.compatible(slot.getItem(), cursor)
                : ItemStack.isSameItemSameComponents(slot.getItem(), cursor);
    }

    public static boolean move(AbstractContainerMenu menu, ItemStack from, int start, int end, boolean reverse) {
        int before = from.getCount();
        if (before <= 0 || start >= end) return false;
        // A full player range also includes the hidden pages. Do not use this
        // shortcut for hotbar-only transfers or equipment.
        if (end - start == 36 && menu.getSlot(start).container instanceof Inventory inv) {
            boolean whole = true;
            for (int i = start; i < end; ++i) {
                Slot s = menu.getSlot(i);
                if (s.container != inv || s.getClass() != Slot.class || s.getContainerSlot() >= 36
                        || s.getItem() == from || !s.mayPlace(from)) { whole = false; break; }
            }
            if (whole) return inv.add(from);
        }
        // Subtract from available capacity first. Adding the counts could overflow.
        for (int pass = 0; pass < 2 && !from.isEmpty(); ++pass) {
            for (int n = 0; n < end - start && !from.isEmpty(); ++n) {
                Slot target = menu.getSlot(reverse ? end - 1 - n : start + n);
                if (target.getItem() == from || target.hasItem() != (pass == 0)
                        || !target.mayPlace(from) || !accepts(target, from)) continue;
                target.safeInsert(from, Math.min(from.getCount(), space(target, from)));
                if (pass == 1) break;
            }
        }
        return from.getCount() < before;
    }
}
