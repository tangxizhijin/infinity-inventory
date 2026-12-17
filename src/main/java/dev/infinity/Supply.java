package dev.infinity;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Hidden slots are never addressable by vanilla click packets. A ticket identifies
 * one server offer. Clients may name it, but never supply an item or a count. */
public final class Supply {
    private static final AtomicLong NEXT = new AtomicLong();
    private static final int LIMIT = 128;
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("infinity_inventory", path));
    }

    public record Request(long ticket, int slot, int hotbar, int state) implements CustomPacketPayload {
        public static final Type<Request> TYPE = Supply.type("fetch_v1");
        public static final StreamCodec<FriendlyByteBuf, Request> CODEC =
                CustomPacketPayload.codec(Request::write, Request::new);
        public static final Request SUBSCRIBE = new Request(0, -1, -1, -1);
        private Request(FriendlyByteBuf b) { this(b.readLong(), b.readVarInt(), b.readByte(), b.readVarInt()); }
        private void write(FriendlyByteBuf b) {
            b.writeLong(ticket); b.writeVarInt(slot); b.writeByte(hotbar); b.writeVarInt(state);
        }
        public Type<Request> type() { return TYPE; }
    }

    // Slot numbers here are absolute page * 27 + column/row offset, independent of the current page.
    public record Entry(int slot, long ticket, ItemStack sample) {}
    public record Update(boolean reset, List<Entry> entries, long reply, boolean accepted) implements CustomPacketPayload {
        public static final Type<Update> TYPE = Supply.type("index_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf, Update> CODEC =
                CustomPacketPayload.codec(Update::write, Update::read);
        private static Update read(RegistryFriendlyByteBuf b) {
            boolean reset = b.readBoolean();
            int n = b.readVarInt();
            if (n < 0 || n > LIMIT) throw new IllegalArgumentException("Invalid index length");
            List<Entry> changes = new ArrayList<>(n);
            for (int i = 0; i < n; ++i) changes.add(new Entry(b.readVarInt(), b.readLong(),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(b)));
            return new Update(reset, changes, b.readLong(), b.readBoolean());
        }
        private void write(RegistryFriendlyByteBuf b) {
            b.writeBoolean(reset); b.writeVarInt(entries.size());
            for (Entry e : entries) {
                b.writeVarInt(e.slot); b.writeLong(e.ticket);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(b, e.sample);
            }
            b.writeLong(reply); b.writeBoolean(accepted);
        }
        public Type<Update> type() { return TYPE; }
        private void send(ServerPlayer p) { p.connection.send(new ClientboundCustomPayloadPacket(this)); }
    }

    private final Map<Integer, Entry> offers = new HashMap<>();
    private final Set<Integer> dirty = new LinkedHashSet<>();
    private boolean subscribed, reset;
    private long lastSubscribe = Long.MIN_VALUE;

    void changed(int slot) {
        if (subscribed && !reset) dirty.add(slot);
    }
    void invalidate() {
        dirty.clear(); offers.clear(); reset = subscribed;
    }

    private void publish(int slot, ItemStack stack, List<Entry> changes) {
        Entry old = offers.get(slot);
        if (stack.isEmpty()) {
            if (old != null) {
                offers.remove(slot);
                changes.add(new Entry(slot, 0, ItemStack.EMPTY));
            }
        } else if (old == null || !ItemStack.isSameItemSameComponents(old.sample, stack)) {
            Entry entry = new Entry(slot, NEXT.incrementAndGet(), stack.copyWithCount(1));
            offers.put(slot, entry);
            changes.add(entry);
        }
    }

    public void flush(ServerPlayer p, Pages pages) {
        if (!subscribed || (!reset && dirty.isEmpty()) || p.connection == null) return;
        List<Entry> changes = new ArrayList<>();
        if (reset) {
            for (int i = 0; i < pages.hiddenSize(); ++i) publish(pages.absolute(i), pages.get(i), changes);
        } else {
            for (int slot : dirty) publish(slot, pages.hidden(slot), changes);
        }
        // Ordinary material identifiers are batched. Keep component-bearing items in
        // separate packets so that many large containers cannot fill one packet.
        boolean first = reset;
        dirty.clear(); reset = false;
        int start = 0;
        while (start < changes.size()) {
            int end = start;
            while (end < changes.size() && end - start < LIMIT &&
                    changes.get(end).sample.getComponentsPatch().isEmpty()) end++;
            if (end == start) end++;
            new Update(first, List.copyOf(changes.subList(start, end)), 0, false).send(p);
            first = false; start = end;
        }
        if (first) new Update(true, List.of(), 0, false).send(p);
    }

    /** Called only from the server thread. Commit the two references as a single swap
     * and send the ordinary hotbar correction before acknowledging the operation. */
    public static void handle(ServerPlayer p, Request r) {
        Inventory inv = p.getInventory();
        Pages pages = Pack.of(inv);
        Supply cache = pages.supply;
        if (r.equals(Request.SUBSCRIBE)) {
            long tick = p.level().getGameTime();
            if (cache.subscribed && tick >= cache.lastSubscribe && tick - cache.lastSubscribe < 20) return;
            cache.lastSubscribe = tick;
            cache.subscribed = true;
            cache.invalidate();
            cache.flush(p, pages);
            return;
        }
        Entry entry = cache.offers.get(r.slot);
        boolean allowed = entry != null && entry.ticket == r.ticket && Inventory.isHotbarSlot(r.hotbar)
                && p.isAlive() && !p.isSpectator() && !p.hasInfiniteMaterials() && !p.isUsingItem()
                && p.containerMenu == p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty()
                && p.inventoryMenu.getStateId() == r.state;
        if (allowed) {
            ItemStack source = pages.hidden(r.slot);
            allowed = !source.isEmpty() && ItemStack.isSameItemSameComponents(source, entry.sample)
                    && source.isItemEnabled(p.level().enabledFeatures())
                    && !ItemStack.isSameItemSameComponents(source, inv.getItem(r.hotbar));
            if (allowed) {
                ItemStack outgoing = inv.getItem(r.hotbar);
                pages.exchange(r.slot, outgoing);
                inv.setItem(r.hotbar, source);
                inv.setChanged();
            } else cache.changed(r.slot);
        }
        if (allowed) p.inventoryMenu.broadcastChanges();
        cache.flush(p, pages);
        new Update(false, List.of(), r.ticket, allowed).send(p);
    }
}
