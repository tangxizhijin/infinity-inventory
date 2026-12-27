package dev.infinity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.EquipmentSlot;
import java.util.EnumMap;
import net.minecraft.world.item.ItemStack;

/**
 * Use the normal item fields and cap only the serialized vanilla count.
 * CountInteger never becomes an item component, so it cannot change equality,
 * be copied onto split stacks or be smuggled into a chest.
 */
public final class Counts {
    private Counts() {}

    private static final MapCodec<ItemStack> LARGE = RecordCodecBuilder.mapCodec(i -> i.group(
            ItemStack.MAP_CODEC.forGetter((ItemStack s) -> s.getCount() > s.getMaxStackSize()
                    ? s.copyWithCount(s.getMaxStackSize()) : s),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("CountInteger", 0)
                    .forGetter((ItemStack s) -> s.getCount() > s.getMaxStackSize() ? s.getCount() : 0)
    ).apply(i, (stack, total) -> total > stack.getCount() ? stack.copyWithCount(total) : stack));

    public static final Codec<ItemStack> DROP = LARGE.codec();
    // In 26.3 player offhand stacks live in equipment.offhand, not Inventory.
    // PlayerEquipment.get(MAINHAND) aliases the hotbar. Never serialize it twice.
    public static final Codec<EntityEquipment> PLAYER_EQUIPMENT =
            Codec.<EquipmentSlot, ItemStack>dispatchedMap(EquipmentSlot.CODEC,
                    slot -> slot == EquipmentSlot.OFFHAND ? DROP : ItemStack.CODEC)
            .xmap(items -> {
                EntityEquipment equipment = new EntityEquipment();
                items.forEach(equipment::set);
                return equipment;
            }, equipment -> {
                var items = new EnumMap<EquipmentSlot, ItemStack>(EquipmentSlot.class);
                for (var slot : EquipmentSlot.values()) {
                    if (slot == EquipmentSlot.MAINHAND) continue;
                    ItemStack stack = equipment.get(slot);
                    if (!stack.isEmpty()) items.put(slot, stack);
                }
                return items;
            });
    public static final Codec<ItemStackWithSlot> MAIN = slotted(ExtraCodecs.UNSIGNED_BYTE);
    public static final Codec<ItemStackWithSlot> EXTRA = slotted(Codec.intRange(0, Integer.MAX_VALUE));

    private static Codec<ItemStackWithSlot> slotted(Codec<Integer> index) {
        return RecordCodecBuilder.create(i -> i.group(
                ExtraCodecs.optionalAlwaysPresentFieldOf(index, "Slot", 0).forGetter(ItemStackWithSlot::slot),
                LARGE.forGetter(ItemStackWithSlot::stack)
        ).apply(i, ItemStackWithSlot::new));
    }
}
