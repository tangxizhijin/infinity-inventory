package dev.infinity;

import java.lang.ref.WeakReference;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Server advertises the menu layout during configuration, before LocalPlayer exists. */
public final class Session {
    private Session() {}

    public record Hello() implements CustomPacketPayload {
        public static final Type<Hello> TYPE = new Type<>(Identifier.fromNamespaceAndPath("infinity_inventory", "menus_v1"));
        public static final StreamCodec<FriendlyByteBuf, Hello> CODEC = StreamCodec.unit(new Hello());
        public Type<Hello> type() { return TYPE; }
    }

    public record PageInfo(int menu, int page, int total) implements CustomPacketPayload {
        public static final Type<PageInfo> TYPE = new Type<>(Identifier.fromNamespaceAndPath("infinity_inventory", "pages_v1"));
        public static final StreamCodec<FriendlyByteBuf, PageInfo> CODEC =
                CustomPacketPayload.codec(PageInfo::write, b -> new PageInfo(b.readVarInt(), b.readVarInt(), b.readVarInt()));
        private void write(FriendlyByteBuf b) {
            b.writeVarInt(menu); b.writeVarInt(page); b.writeVarInt(total);
        }
        public Type<PageInfo> type() { return TYPE; }
    }

    // Only the client game thread can enter vanilla mode. The integrated server
    // has its own thread and must keep the extended save format at all times.
    private static final ThreadLocal<WeakReference<Object>> vanilla = new ThreadLocal<>();
    public static boolean enabled() { return vanilla.get() == null; }
    public static void enter(Object listener, boolean supported) {
        if (supported) vanilla.remove();
        else vanilla.set(new WeakReference<>(listener));
    }
    public static void leave(Object listener) {
        var owner = vanilla.get();
        if (owner != null && owner.get() == listener) vanilla.remove();
    }

    public interface Link {
        void infinity$announce();
        boolean infinity$supported();
    }

    public interface PageMenu {
        boolean infinity$turn(Inventory inv, int button);
    }

    // Only standard, complete player rows. Do not assume how many machine slots precede them.
    public static Slot rows(AbstractContainerMenu menu, Inventory inv) {
        if (menu.containerId <= 0) return null;
        for (int i = 0; i + Pages.SIZE <= menu.slots.size(); i++) {
            Slot first = menu.getSlot(i);
            if (first.container != inv || first.getContainerSlot() != 9) continue;
            for (int j = 0; j < Pages.SIZE; j++) {
                Slot slot = menu.getSlot(i + j);
                if (slot.container != inv || slot.getContainerSlot() != 9 + j || !slot.isActive()
                        || slot.x != first.x + 18 * (j % 9) || slot.y != first.y + 18 * (j / 9)) return null;
            }
            return first;
        }
        return null;
    }
}
