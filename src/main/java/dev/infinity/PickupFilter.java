package dev.infinity;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Per-player type rules. No ItemStack, components or slot ownership in the list. */
public final class PickupFilter {
    public static final int LIMIT = 180;
    public static final int OPEN = 7200, BLACK = 7201, WHITE = 7202, KEEP = 7203, DESTROY = 7204,
            RESET = 7205, CURSOR = 7206, ADD = 7210, REMOVE = 100000;
    private static final String KEY = "infinity_inventory_pickup";
    private final Set<Item> items = new LinkedHashSet<>();
    private boolean whitelist, destroy;

    public interface Owner {
        PickupFilter infinity$filter();
    }

    public static PickupFilter of(ServerPlayer player) {
        return ((Owner)player).infinity$filter();
    }

    public boolean blocks(Item item) { return items.contains(item) != whitelist; }
    public boolean destroys() { return destroy; }

    public void copyFrom(PickupFilter source) {
        if (source == this) return;
        items.clear();
        items.addAll(source.items);
        whitelist = source.whitelist;
        destroy = source.destroy;
    }

    private List<Identifier> ids() {
        return items.stream().map(BuiltInRegistries.ITEM::getKey).toList();
    }

    public void save(ValueOutput out) {
        if (items.isEmpty() && !whitelist) return;
        var tag = out.child(KEY);
        tag.store("items", Identifier.CODEC.listOf(), ids());
        tag.putBoolean("whitelist", whitelist);
        tag.putBoolean("destroy", destroy);
    }

    public void load(ValueInput in) {
        var tag = in.childOrEmpty(KEY);
        items.clear();
        var list = tag.read("items", Identifier.CODEC.listOf()).orElse(List.of());
        for (var id : list) {
            if (items.size() >= LIMIT) break;
            Item item = BuiltInRegistries.ITEM.getValue(id);
            if (item != null && item != Items.AIR) items.add(item);
        }
        whitelist = tag.getBooleanOr("whitelist", false);
        // Never delete unexpected items after a missing mod or invalid entry.
        destroy = !items.isEmpty() && items.size() == list.size() && tag.getBooleanOr("destroy", false);
    }

    public static boolean handles(int id) {
        return id >= OPEN && id <= CURSOR || id >= ADD && id <= ADD + 40
                || id >= REMOVE && id - REMOVE < BuiltInRegistries.ITEM.size();
    }

    public boolean edit(ServerPlayer player, int id) {
        if (player.containerMenu != player.inventoryMenu || !player.isAlive() || player.isSpectator()
                || player.hasInfiniteMaterials() || !handles(id)) return false;
        switch (id) {
            case OPEN -> player.inventoryMenu.broadcastFullState();
            case BLACK, WHITE -> {
                whitelist = id == WHITE;
                destroy = false;
            }
            case KEEP, DESTROY -> destroy = id == DESTROY && !items.isEmpty();
            case RESET -> {
                items.clear();
                whitelist = destroy = false;
            }
            default -> {
                if (id >= REMOVE) {
                    if (items.remove(Item.byId(id - REMOVE)) && whitelist) destroy = false;
                } else {
                    ItemStack source = id == CURSOR ? player.inventoryMenu.getCarried()
                            : player.getInventory().getItem(id - ADD);
                    if (!source.isEmpty() && items.size() < LIMIT && items.add(source.getItem()) && !whitelist)
                        destroy = false;
                }
                if (items.isEmpty()) destroy = false;
            }
        }
        player.connection.send(new ClientboundCustomPayloadPacket(new State(whitelist, destroy, ids())));
        return true;
    }

    public record State(boolean whitelist, boolean destroy, List<Identifier> ids) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(Identifier.fromNamespaceAndPath("infinity_inventory","pickup_v1"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC =
                CustomPacketPayload.codec(State::write, State::read);
        public Type<State> type() { return TYPE; }
        private void write(FriendlyByteBuf buf) {
            buf.writeBoolean(whitelist);
            buf.writeBoolean(destroy);
            buf.writeVarInt(ids.size());
            for (var id : ids) buf.writeIdentifier(id);
        }
        private static State read(FriendlyByteBuf buf) {
            boolean whitelist = buf.readBoolean(), destroy = buf.readBoolean();
            int n = buf.readVarInt();
            if (n < 0 || n > LIMIT) throw new IllegalArgumentException("Invalid pickup filter size");
            var items = new ArrayList<Identifier>(n);
            for (int i = 0; i < n; i++) items.add(buf.readIdentifier());
            return new State(whitelist, destroy, List.copyOf(items));
        }
    }
}
