package dev.infinity;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * One stack represents one active tool and count - 1 unused spares.
 * The vanilla DAMAGE component is the wear of the active tool only.
 * Total remaining durability = (long) count * maxDamage - damage.
 * Never change vanilla item equality globally, especially for network snapshots.
 */
public final class ToolStacks {
    private ToolStacks() {}

    public static boolean packSlot(Slot slot) {
        if (slot instanceof GridSlot || slot.container instanceof PocketCutter.Input input && input.infinity$portable()) return true;
        if (!(slot.container instanceof Inventory)) return false;
        int id = slot.getContainerSlot();
        // InventoryMenu creates an anonymous Slot subclass for the shield icon.
        return id == Inventory.SLOT_OFFHAND || (slot.getClass() == Slot.class && id >= 0 && id < 36);
    }

    public static boolean sameTools(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty() || !a.is(b.getItem()) || !a.isDamageableItem() || !b.isDamageableItem()) return false;
        ItemStack normalized = a.getCount() == b.getCount() ? b : b.copyWithCount(a.getCount());
        return ItemStack.matchesIgnoringComponents(a, normalized, component -> component == DataComponents.DAMAGE);
    }

    public static boolean compatible(ItemStack a, ItemStack b) {
        if (a == b || a.isEmpty() || b.isEmpty() || !a.is(b.getItem())) return false;
        if (a.isDamaged() && b.isDamaged()) return false;
        if (!a.isDamaged() && !b.isDamaged()) return ItemStack.isSameItemSameComponents(a, b);
        return sameTools(a, b);
    }

    /** Transfer the active tool first. A partial transfer leaves only fresh spares. */
    public static int merge(ItemStack target, ItemStack input, int request, int limit) {
        int moved = Math.min(request, Math.min(input.getCount(), limit - target.getCount()));
        if (moved <= 0 || !compatible(target, input)) return 0;
        if (input.isDamaged()) target.setDamageValue(input.getDamageValue());
        target.grow(moved);
        input.shrink(moved);
        advance(input);
        return moved;
    }

    /** Called only when at least one item was actually removed. */
    public static void advance(ItemStack source) {
        if (!source.isEmpty() && source.isDamaged()) source.setDamageValue(0);
    }
}
