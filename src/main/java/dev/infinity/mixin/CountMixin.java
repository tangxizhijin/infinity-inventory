package dev.infinity.mixin;

import dev.infinity.Session;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
public abstract class CountMixin {
    @Inject(method="itemCount", at=@At("HEAD"), cancellable=true)
    private void compact(Font font, ItemStack stack, int x, int y, String custom, CallbackInfo ci) {
        if (!Session.enabled()) return;
        int count = stack.getCount();
        if (count < 100 || custom != null) return;
        ci.cancel();
        String label;
        if (count < 1000) label = Integer.toString(count);
        else {
            int unit = count >= 1_000_000_000 ? 1_000_000_000 : count >= 1_000_000 ? 1_000_000 : 1000;
            String suffix = unit == 1000 ? "k" : unit == 1_000_000 ? "M" : "B";
            int tenths = (count % unit) / (unit / 10);
            label = count / unit + (count / unit < 10 && tenths > 0 ? "." + tenths : "") + suffix;
        }
        GuiGraphicsExtractor g = (GuiGraphicsExtractor)(Object)this;
        float scale = Math.min(1f, 16f / font.width(label));
        g.pose().pushMatrix();
        g.pose().translate(x + 17f, y + 17f).scale(scale, scale);
        g.text(font, label, -font.width(label), -8, 0xffffffff, true);
        g.pose().popMatrix();
    }
}
