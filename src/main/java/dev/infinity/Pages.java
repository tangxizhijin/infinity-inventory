package dev.infinity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Slots 0..35 remain the actual vanilla slots. Page changes swap rows 9..35
 * with an inactive page on the server. This keeps other menus' slot IDs stable.
 * Only the active page is synchronized as inventory slots. Compatible clients
 * receive a separate material index for hidden slots. 36..42 belong to equipment.
 */
public final class Pages {
    public static final int FIRST = 43, SIZE = 27;
    public static final int PREV = 7101, NEXT = 7102;
    private final List<ItemStack[]> rows = new ArrayList<>();
    private int current;
    private int remoteCount = 1;
    public final Supply supply = new Supply();

    public Pages() { rows.add(null); }

    private static ItemStack[] emptyPage() {
        ItemStack[] page = new ItemStack[SIZE];
        Arrays.fill(page, ItemStack.EMPTY);
        return page;
    }

    public int number() { return current + 1; }
    public int total() { return Math.max(remoteCount, rows.size()); }
    public int hiddenSize() { return (rows.size() - 1) * SIZE; }

    public void receive(int number, int total) {
        if (number < 1 || number > total || total > Integer.MAX_VALUE / SIZE || rows.size() != 1) return;
        remoteCount = total;
        current = number - 1;
    }

    // Split the two page counters over four vanilla signed-short data packets.
    public DataSlot word(boolean count, int shift) {
        return new DataSlot() {
            public int get() { return (short) ((count ? total() : current) >>> shift); }
            public void set(int value) {
                int old = count ? remoteCount : current;
                int updated = (old & ~(65535 << shift)) | ((value & 65535) << shift);
                if (count) remoteCount = updated;
                else current = updated;
            }
        };
    }

    public boolean turn(Inventory inv, int direction) {
        int next = current + direction;
        if (next < 0 || next >= rows.size() || next == current) return false;
        ItemStack[] outgoing = emptyPage();
        ItemStack[] incoming = rows.get(next);
        for (int i = 0; i < SIZE; ++i) {
            outgoing[i] = inv.getItem(9 + i);
            inv.setItem(9 + i, incoming[i]);
        }
        for (int i = 0; i < SIZE; ++i) {
            supply.changed(current * SIZE + i);
            supply.changed(next * SIZE + i);
        }
        rows.set(current, outgoing);
        rows.set(next, null);
        current = next;
        inv.setChanged();
        return true;
    }

    // Map contiguous extra inventory indices onto all pages except the active one.
    private ItemStack[] page(int offset) {
        int p = offset / SIZE;
        return rows.get(p < current ? p : p + 1);
    }

    public ItemStack get(int offset) { return page(offset)[offset % SIZE]; }
    public void set(int offset, ItemStack s) {
        page(offset)[offset % SIZE] = s;
        touch(offset);
    }
    public void touch(int offset) { supply.changed(absolute(offset)); }
    int absolute(int offset) { return offset < current * SIZE ? offset : offset + SIZE; }
    ItemStack hidden(int slot) {
        if (slot < 0 || slot / SIZE >= rows.size() || slot / SIZE == current) return ItemStack.EMPTY;
        return rows.get(slot / SIZE)[slot % SIZE];
    }
    void exchange(int slot, ItemStack outgoing) {
        rows.get(slot / SIZE)[slot % SIZE] = outgoing;
        supply.changed(slot);
    }

    /** Try existing stacks before using an empty slot. Never mutate an incoming
     * stack by more than the quantity successfully stored. */
    public boolean deposit(Inventory inv, ItemStack in, int preferred, ItemStack exclude) {
        if (in.isEmpty()) return false;
        int was = in.getCount();
        if (preferred != -1) {
            if ((preferred >= 0 && preferred < 36) || preferred == Inventory.SLOT_OFFHAND)
                insert(inv, preferred, in, exclude, true);
        } else {
            // Top up the player's chosen offhand item first, without equipping random drops.
            // insert skips the source itself (e.g. shift-clicking the offhand out).
            insert(inv, Inventory.SLOT_OFFHAND, in, exclude, false);
            int end = 36 + hiddenSize();
            int empty = -1;
            for (int n = 0; n < end && !in.isEmpty(); ++n) {
                int slot = n < 36 ? n : n - 36 + FIRST;
                ItemStack target = inv.getItem(slot);
                if (target.isEmpty()) {
                    if (empty < 0) empty = slot;
                } else {
                    int before = in.getCount();
                    insert(inv, slot, in, exclude, false);
                    if (slot >= FIRST && in.getCount() != before) touch(slot - FIRST);
                }
            }
            if (!in.isEmpty()) {
                // Hidden slots are authoritative on the server. Never invent a
                // client page from an unconfirmed quick-move prediction.
                if (empty < 0 && inv.player.level().isClientSide()) return was != in.getCount();
                if (empty < 0) {
                    empty = FIRST + hiddenSize();
                    rows.add(emptyPage());
                }
                insert(inv, empty, in, exclude, true);
            }
        }
        if (was == in.getCount()) return false;
        inv.setChanged();
        return true;
    }

    private static void insert(Inventory inv, int slot, ItemStack in, ItemStack exclude, boolean allowEmpty) {
        ItemStack target = inv.getItem(slot);
        if (target == in || target == exclude) return;
        if (target.isEmpty()) {
            if (allowEmpty) {
                ItemStack placed = in.copyAndClear();
                placed.setPopTime(Inventory.POP_TIME_DURATION);
                inv.setItem(slot, placed);
            }
        } else if (ToolStacks.merge(target, in, in.getCount(), Integer.MAX_VALUE) > 0) {
            target.setPopTime(Inventory.POP_TIME_DURATION);
        }
    }

    public void clear() {
        supply.invalidate();
        rows.clear();
        rows.add(null);
        current = 0;
        remoteCount = 1;
    }

    public void copyFrom(Pages source) {
        if (source == this) return;
        clear();
        rows.clear();
        current = source.current;
        for (ItemStack[] items : source.rows) {
            rows.add(items == null ? null : Arrays.stream(items).map(ItemStack::copy).toArray(ItemStack[]::new));
        }
    }

    public void save(ValueOutput out) {
        if (rows.size() == 1) return;
        out.putInt("InfinityPage", current);
        var list = out.list("InfinityPages", Counts.EXTRA);
        for (int p = 0; p < rows.size(); ++p) {
            if (p == current) continue;
            for (int i = 0; i < SIZE; ++i) {
                ItemStack s = rows.get(p)[i];
                if (!s.isEmpty()) list.add(new ItemStackWithSlot(p * SIZE + i, s));
            }
        }
    }

    public void load(ValueInput in) {
        clear();
        int selected = in.getIntOr("InfinityPage", 0);
        // Rebuild sparse saves without allocating pages for arbitrary NBT gaps.
        var pages = new java.util.TreeMap<Integer, ItemStack[]>();
        pages.put(selected, null);
        for (var entry : in.listOrEmpty("InfinityPages", Counts.EXTRA)) {
            int p = entry.slot() / SIZE;
            if (p == selected) continue;
            pages.computeIfAbsent(p, ignored -> emptyPage())[entry.slot() % SIZE] = entry.stack();
        }
        rows.clear();
        current = pages.headMap(selected).size();
        rows.addAll(pages.values());
    }
}
