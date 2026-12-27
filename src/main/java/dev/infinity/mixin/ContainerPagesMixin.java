package dev.infinity.mixin;

import dev.infinity.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerPagesMixin {
    @Shadow @Final protected AbstractContainerMenu menu;
    @Shadow protected boolean isQuickCrafting;
    @Shadow protected abstract boolean isHovering(int x, int y, int w, int h, double mx, double my);
    @Unique private boolean infinity$pressed;

    @Unique private Slot infinity$rows() {
        if (!Session.enabled() || menu.containerId <= 0) return null;
        var p = Minecraft.getInstance().player;
        if (p == null || p.containerMenu != menu || p.isSpectator() || Pack.of(p.getInventory()).total() <= 1) return null;
        return Session.rows(menu, p.getInventory());
    }

    // Use the strip above the player's three rows, between the label and IPN's buttons.
    @Unique private boolean infinity$fits(Slot first) {
        for (Slot slot : menu.slots)
            if (slot.y < first.y - 1 && slot.y + 16 > first.y - 13
                    && slot.x < first.x + 110 && slot.x + 16 > first.x + 50) return false;
        return true;
    }

    @Inject(method="extractContents", at=@At(value="INVOKE",
            target="Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractLabels(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V",
            shift=At.Shift.AFTER))
    private void controls(GuiGraphicsExtractor g, int mx, int my, float tick, CallbackInfo ci) {
        Slot first = infinity$rows();
        if (first == null || !infinity$fits(first)) return;
        var mc = Minecraft.getInstance();
        Pages pages = Pack.of(mc.player.getInventory());
        int x = first.x + 50, y = first.y - 13;
        String label = pages.number() + "/" + pages.total();
        if (mc.font.width(label) > 32) label = Integer.toString(pages.number());
        g.text(mc.font, label, x + 30 - mc.font.width(label) / 2, y + 2, 0xff404040, false);
        infinity$arrow(g, x, y, "<", pages.number() > 1, mx, my);
        infinity$arrow(g, x + 48, y, ">", pages.number() < pages.total(), mx, my);
    }

    @Unique private void infinity$arrow(GuiGraphicsExtractor g, int x, int y, String text, boolean enabled, int mx, int my) {
        boolean hover = enabled && isHovering(x, y, 12, 11, mx, my);
        g.fill(x, y, x + 12, y + 11, enabled ? 0xff454545 : 0xffaaaaaa);
        g.fill(x + 1, y + 1, x + 11, y + 10, hover ? 0xff597fa1 : enabled ? 0xff737373 : 0xffbdbdbd);
        g.text(Minecraft.getInstance().font, text, x + 4, y + 2, enabled ? 0xffffffff : 0xff858585, false);
    }

    @Unique private void infinity$request(int id) {
        var mc = Minecraft.getInstance();
        if (mc.gameMode != null && !isQuickCrafting) mc.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Inject(method="mouseScrolled", at=@At("RETURN"), cancellable=true)
    private void scroll(double x, double y, double dx, double dy, CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ() || dy == 0 || isQuickCrafting) return;
        Slot first = infinity$rows();
        if (first != null && isHovering(first.x - 1, first.y - 1, 162, 54, x, y)) {
            infinity$request(dy > 0 ? Pages.PREV : Pages.NEXT);
            ci.setReturnValue(true);
        }
    }

    @Inject(method="mouseClicked", at=@At("HEAD"), cancellable=true)
    private void press(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> ci) {
        if (event.button() != 1 || isQuickCrafting) return;
        infinity$pressed = false;
        Slot first = infinity$rows();
        if (first == null || !infinity$fits(first)) return;
        for (int n = 0; n < 2; n++) {
            if (isHovering(first.x + 50 + 48 * n, first.y - 13, 12, 11, event.x(), event.y())) {
                infinity$pressed = true;
                infinity$request(n == 0 ? Pages.PREV : Pages.NEXT);
                ci.setReturnValue(true);
                return;
            }
        }
    }

    @Inject(method="mouseReleased", at=@At("HEAD"), cancellable=true)
    private void release(MouseButtonEvent event, CallbackInfoReturnable<Boolean> ci) {
        if (event.button() == 1 && infinity$pressed) {
            infinity$pressed = false;
            ci.setReturnValue(true);
        }
    }
}
