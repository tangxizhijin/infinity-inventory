package dev.infinity.mixin;

import dev.infinity.Session;

import dev.infinity.Pack;
import dev.infinity.Pages;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin extends AbstractRecipeBookScreen<InventoryMenu> {
    protected InventoryScreenMixin(InventoryMenu m, RecipeBookComponent<?> book, Inventory inv, Component title) {
        super(m, book, inv, title);
    }

    @Inject(method="getRecipeBookButtonPosition", at=@At("HEAD"), cancellable=true)
    private void moveBook(CallbackInfoReturnable<ScreenPosition> ci) {
        if (!Session.enabled()) return;
        ci.setReturnValue(new ScreenPosition(leftPos + 74, topPos + 26));
    }

    @Inject(method="extractBackground", at=@At("TAIL"))
    private void grid(GuiGraphicsExtractor g, int mx, int my, float tick, CallbackInfo ci) {
        if (!Session.enabled()) return;
        g.fill(leftPos + 95, topPos + 5, leftPos + 172, topPos + 79, 0xffc6c6c6);
        for (var slot : menu.getInputGridSlots()) infinity$well(g, leftPos + slot.x, topPos + slot.y);
        infinity$well(g, leftPos + 154, topPos + 41);
        g.fill(leftPos + 149, topPos + 48, leftPos + 153, topPos + 50, 0xff686868);
        g.fill(leftPos + 150, topPos + 47, leftPos + 152, topPos + 51, 0xff686868);
    }

    @Unique private static void infinity$well(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xff373737);
        g.fill(x, y, x + 17, y + 17, 0xffffffff);
        g.fill(x, y, x + 16, y + 16, 0xff8b8b8b);
    }

    @Inject(method="extractLabels", at=@At("HEAD"), cancellable=true)
    private void pages(GuiGraphicsExtractor g, int mx, int my, CallbackInfo ci) {
        if (!Session.enabled()) return;
        ci.cancel();
        Pages pages = Pack.of(minecraft.player.getInventory());
        String text = pages.number() + " / " + pages.total();
        if (font.width(text) > 45) text = pages.number() + "/" + pages.total();
        if (font.width(text) > 45) text = Integer.toString(pages.number());
        g.text(font, text, 133 - font.width(text) / 2, 9, 0xff323232, false);
        infinity$arrow(g, 95, "<", pages.number() > 1, mx, my);
        infinity$arrow(g, 158, ">", pages.number() < pages.total(), mx, my);
    }

    @Unique private void infinity$arrow(GuiGraphicsExtractor g, int x, String mark, boolean enabled, int mx, int my) {
        boolean hover = enabled && isHovering(x, 6, 13, 13, mx, my);
        g.fill(x, 6, x + 13, 19, enabled ? 0xff454545 : 0xffaaaaaa);
        g.fill(x + 1, 7, x + 12, 18, hover ? 0xff597fa1 : enabled ? 0xff737373 : 0xffbdbdbd);
        g.text(font, mark, x + 4, 9, enabled ? 0xffffffff : 0xff858585, false);
    }

    @Unique private void infinity$page(int button) {
        if (!isQuickCrafting && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (Session.enabled() && event.button() == 1) {
            if (isHovering(95, 6, 13, 13, event.x(), event.y())) { infinity$page(Pages.PREV); return true; }
            if (isHovering(158, 6, 13, 13, event.x(), event.y())) { infinity$page(Pages.NEXT); return true; }
        }
        return super.mouseClicked(event, twice);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (super.mouseScrolled(x, y, dx, dy)) return true;
        if (Session.enabled() && dy != 0 && isHovering(7, 83, 162, 54, x, y)) {
            infinity$page(dy > 0 ? Pages.PREV : Pages.NEXT);
            return true;
        }
        return false;
    }
}
