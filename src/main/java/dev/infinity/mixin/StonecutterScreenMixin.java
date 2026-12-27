package dev.infinity.mixin;

import dev.infinity.PocketCutter;
import dev.infinity.Session;
import dev.infinity.client.SwitchButton;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StonecutterScreen.class)
public abstract class StonecutterScreenMixin extends AbstractContainerScreen<StonecutterMenu> {
    protected StonecutterScreenMixin(StonecutterMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Inject(method="<init>", at=@At("RETURN"))
    private void portable(StonecutterMenu menu, Inventory inv, Component title, CallbackInfo ci) {
        if (Session.enabled() && PocketCutter.TITLE.equals(title)) PocketCutter.bind(menu);
    }

    @Override protected void init() {
        super.init();
        if (!PocketCutter.active(menu)) return;
        addRenderableWidget(new SwitchButton(leftPos + 18, topPos + 51, Items.CRAFTING_TABLE,
                Component.translatable("infinity_inventory.to_crafting"), () -> {
            var player = minecraft.player;
            if (player == null || isQuickCrafting || player.containerMenu != menu) return;
            player.closeContainer();
            minecraft.gui.setScreen(new InventoryScreen(player));
        }));
    }
}
