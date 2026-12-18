package dev.infinity.client;

import dev.infinity.Supply;
import dev.infinity.Session;
import dev.infinity.Supply.Entry;
import dev.infinity.mixin.PickSlots;
import java.lang.ref.WeakReference;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Runs on the client thread. No extra clickable slots, optimistic stacks or
 * inventory tick scans. The server is the only writer of the hidden pages. */
public final class ClientPick {
    private ClientPick() {}
    private static final Map<Integer, Entry> slots = new HashMap<>();
    private static final Map<Item, NavigableMap<Integer, Entry>> byItem = new IdentityHashMap<>();
    private static WeakReference<ClientPacketListener> connection = new WeakReference<>(null);
    private static Pending pending;
    private static Pending replay;
    private record Pending(Entry entry, int hotbar, int selected, long started, BlockPos pos, Runnable retry) {}

    public static void connect(ClientPacketListener listener) {
        pending = replay = null;
        if (connection.get() != listener) {
            slots.clear(); byItem.clear();
            connection = new WeakReference<>(listener);
        }
        if (Session.enabled() && FabricLoader.getInstance().isModLoaded("litematica"))
            listener.send(new ServerboundCustomPayloadPacket(Supply.Request.SUBSCRIBE));
    }

    public static void disconnect(ClientPacketListener listener) {
        if (connection.get() == listener) {
            connection.clear(); pending = replay = null;
            slots.clear(); byItem.clear();
        }
    }

    public static void receive(ClientPacketListener listener, Supply.Update update) {
        if (connection.get() != listener) return;
        if (update.reset()) { slots.clear(); byItem.clear(); pending = null; }
        for (Entry e : update.entries()) {
            Entry old = slots.remove(e.slot());
            if (old != null) {
                var list = byItem.get(old.sample().getItem());
                list.remove(old.slot());
                if (list.isEmpty()) byItem.remove(old.sample().getItem());
            }
            if (!e.sample().isEmpty()) {
                slots.put(e.slot(), e);
                byItem.computeIfAbsent(e.sample().getItem(), ignored -> new TreeMap<>()).put(e.slot(), e);
            }
        }
        if (update.reply() == 0 || !waiting() || pending.entry.ticket() != update.reply()) return;
        Pending done = pending;
        pending = null;
        LocalPlayer p = Minecraft.getInstance().player;
        if (!update.accepted() || p == null || !eligible(p) || done.retry == null
                || p.getInventory().getSelectedSlot() != done.selected
                || !ItemStack.isSameItemSameComponents(done.entry.sample(), p.getInventory().getItem(done.hotbar))) return;
        // Re-run Litematica's own ray trace and placement checks exactly once.
        // The hook below cancels if the crosshair or the schematic material changed.
        replay = done;
        try { done.retry.run(); }
        finally { replay = null; }
    }

    public static boolean waiting() {
        if (!Session.enabled()) return false;
        if (pending != null && System.nanoTime() - pending.started > 3_000_000_000L) pending = null;
        return pending != null;
    }

    private static boolean eligible(LocalPlayer p) {
        return Session.enabled() && p.connection == connection.get() && p.isAlive() && !p.hasInfiniteMaterials() && !p.isSpectator()
                && !p.isUsingItem() && p.containerMenu == p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty()
                && Minecraft.getInstance().gui.screen() == null;
    }

    private static Entry lookup(LocalPlayer p, ItemStack want) {
        if (want.isEmpty() || !eligible(p)) return null;
        var matches = byItem.get(want.getItem());
        if (matches != null) for (Entry e : matches.values())
            if (ItemStack.isSameItemSameComponents(want, e.sample())) return e;
        return null;
    }

    private static boolean request(LocalPlayer p, Entry e, BlockPos pos, Runnable retry) {
        Inventory inv = p.getInventory();
        int target = PickSlots.infinity$empty(inv);
        if (target == -1) target = PickSlots.infinity$target(p);
        if (!Inventory.isHotbarSlot(target)) return false;
        pending = new Pending(e, target, inv.getSelectedSlot(), System.nanoTime(), pos, retry);
        p.connection.send(new ServerboundCustomPayloadPacket(new Supply.Request(
                e.ticket(), e.slot(), target, p.inventoryMenu.getStateId())));
        return true;
    }

    public static boolean beforeEasy(ItemStack want, BlockPos pos, Runnable retry) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (replay != null) return !pos.equals(replay.pos)
                || !ItemStack.isSameItemSameComponents(want, replay.entry.sample());
        if (p == null || !eligible(p)) return false;
        if (waiting()) return true;
        if (p.getInventory().findSlotMatchingItem(want) != -1 || (p.getMainHandItem().isEmpty()
                && ItemStack.isSameItemSameComponents(want, p.getOffhandItem()))) return false;
        Entry e = lookup(p, want);
        return e != null && request(p, e, pos.immutable(), retry);
    }

    // The marker exists only in Printer's plan, never in Inventory or a click packet.
    public static final int HIDDEN = Integer.MAX_VALUE;
    public static boolean available(LocalPlayer p, ItemStack stack) {
        if (waiting() || lookup(p, stack) == null) return false;
        for (int i = 0; i < 9; i++) if (PickSlots.infinity$allowed(p.getInventory(), i)) return true;
        return false;
    }
    public static void prepare(ItemStack want) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || waiting()) return;
        Entry entry = lookup(p, want);
        if (entry != null) request(p, entry, null, null);
    }
}
