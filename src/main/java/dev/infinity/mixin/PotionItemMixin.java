package dev.infinity.mixin;

import dev.infinity.Session;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.PotionItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(PotionItem.class)
public abstract class PotionItemMixin {
    // Using water on dirt already grants a bottle in createFilledResult. For a
    // stack, ItemStack.useOn also grants USE_REMAINDER. Let only the latter pay.
    @Redirect(method="useOn", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemUtils;createFilledResult(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack oneBottle(ItemStack water, Player player, ItemStack bottle) {
        var remainder = water.get(DataComponents.USE_REMAINDER);
        if (Session.enabled() && water.getCount() > 1 && !player.hasInfiniteMaterials() && remainder != null
                && ItemStack.matches(remainder.convertInto().create(), bottle)) {
            water.consume(1, player);
            return water;
        }
        return ItemUtils.createFilledResult(water, player, bottle);
    }
}
