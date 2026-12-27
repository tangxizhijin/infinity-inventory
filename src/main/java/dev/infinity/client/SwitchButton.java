package dev.infinity.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class SwitchButton extends Button {
    private final ItemStack icon;

    public SwitchButton(int x, int y, Item item, Component label, Runnable change) {
        super(x, y, 20, 18, label, button -> change.run(), DEFAULT_NARRATION);
        icon = new ItemStack(item);
        setTooltip(Tooltip.create(label));
    }

    @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float tick) {
        extractDefaultSprite(g);
        g.item(icon, getX() + 2, getY() + 1);
    }
}
