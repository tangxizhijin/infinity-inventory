package dev.infinity.mixin;

import dev.infinity.Session;

import dev.infinity.Pack;
import dev.infinity.ToolStacks;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class StackMixin {
    @Inject(method="getTooltipLines", at=@At("RETURN"), cancellable=true)
    private void total(Item.TooltipContext ctx, Player p, TooltipFlag flag, CallbackInfoReturnable<List<Component>> ci) {
        if (!Session.enabled()) return;
        int n = ((ItemStack)(Object)this).getCount();
        if (n < 100 || ci.getReturnValue().isEmpty()) return;
        var lines = new ArrayList<>(ci.getReturnValue());
        lines.add(1, Component.literal(String.format(Locale.ROOT, "× %,d", n)).withStyle(ChatFormatting.GRAY));
        ci.setReturnValue(lines);
    }

    // A bundle's contents belong to one bundle. Do not apply a mutable click
    // (insert/extract) to every copy in a large stack. Right-click can split it.
    @Inject(method={"overrideStackedOnOther", "overrideOtherStackedOnMe"}, at=@At("HEAD"), cancellable=true, require=2)
    private void singleBundle(CallbackInfoReturnable<Boolean> ci) {
        if (!Session.enabled()) return;
        ItemStack self = (ItemStack)(Object)this;
        if (self.getCount() > 1 && self.has(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS))
            ci.setReturnValue(false);
    }

    // Isolate mutable items before a use can change components on the entire stack.
    @Inject(method="use", at=@At("HEAD"))
    private void beforeUse(net.minecraft.world.level.Level level, Player p, net.minecraft.world.InteractionHand hand,
                           CallbackInfoReturnable<net.minecraft.world.InteractionResult> ci) {
        infinity$isolate(p);
    }

    @Inject(method="useOn", at=@At("HEAD"))
    private void beforeUseOn(net.minecraft.world.item.context.UseOnContext ctx,
                             CallbackInfoReturnable<net.minecraft.world.InteractionResult> ci) {
        infinity$isolate(ctx.getPlayer());
    }

    @org.spongepowered.asm.mixin.Unique
    private void infinity$isolate(Player player) {
        ItemStack self = (ItemStack)(Object)this;
        if (player == null || player.level().isClientSide() || self.getCount() < 2 || self.getMaxStackSize() != 1) return;
        // Vanilla consumes these in place only on success. PotionItem includes
        // splash and lingering potions. Keep vanilla's glass bottle handling.
        if (self.getItem() instanceof MinecartItem || self.getItem() instanceof PotionItem) return;
        // Tools can wear in place. A crossbow also owns its individual ammunition.
        if (self.isDamageableItem() && !(self.getItem() instanceof CrossbowItem)) return;
        var inv = player.getInventory();
        if (inv.getSelectedItem() == self || player.getOffhandItem() == self) {
            ItemStack spares = self.copyWithCount(self.getCount() - 1);
            ToolStacks.advance(spares);
            self.setCount(1);
            Pack.of(inv).deposit(inv, spares, -1, self);
        }
    }

    // Vanilla computes effective damage, processes enchantments and shrinks
    // the stack once. Reset before the break callback observes the next tool.
    @Redirect(method="applyDamage", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;copy()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack oneBrokenTool(ItemStack stack) {
        return Session.enabled() ? stack.copyWithCount(1) : stack.copy();
    }

    @Inject(method="applyDamage", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;shrink(I)V", shift=At.Shift.AFTER))
    private void replaceBrokenTool(CallbackInfo ci) {
        if (!Session.enabled()) return;
        ToolStacks.advance((ItemStack)(Object)this);
    }

    // A carrot/warped fungus on a stick turns into a fishing rod. When the
    // next tool stays in hand, return that rod to the player's inventory.
    @Inject(method="hurtAndConvertOnBreak", at=@At("HEAD"), cancellable=true)
    private void convertTool(int amount, ItemLike replacement, LivingEntity owner, EquipmentSlot slot,
                             CallbackInfoReturnable<ItemStack> ci) {
        ItemStack tools = (ItemStack)(Object)this;
        int before = tools.getCount();
        if (before <= 1 || !(owner instanceof ServerPlayer player) || !tools.isDamageableItem()) return;
        tools.hurtAndBreak(amount, owner, slot);
        if (tools.getCount() < before) {
            ItemStack converted = tools.transmuteCopy(replacement, 1);
            if (converted.isDamageableItem()) converted.setDamageValue(0);
            player.getInventory().add(converted);
        }
        ci.setReturnValue(tools);
    }

    @Inject(method="split", at=@At("RETURN"))
    private void splitTool(int amount, CallbackInfoReturnable<ItemStack> ci) {
        if (!Session.enabled()) return;
        if (!ci.getReturnValue().isEmpty()) ToolStacks.advance((ItemStack)(Object)this);
    }

    // Equipping armor and throwing tridents use consumeAndReturn instead of split.
    @Inject(method="consumeAndReturn", at=@At("RETURN"))
    private void takeTool(int amount, LivingEntity owner, CallbackInfoReturnable<ItemStack> ci) {
        if (!Session.enabled()) return;
        if (!ci.getReturnValue().isEmpty() && (owner == null || !owner.hasInfiniteMaterials()))
            ToolStacks.advance((ItemStack)(Object)this);
    }
}
