package dev.infinity.client;

import dev.infinity.*;
import static dev.infinity.PickupFilter.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

/** A read-only view of player slots. All edits refer to a slot or an item type,
 * never a container click, so no cursor swap, tool split, or item transfer occurs. */
public final class FilterScreen extends Screen {
    private static final int WIDTH = 220, HEIGHT = 216, PAGE = 27;
    private static final int TEXT = 0xff333333, WARNING = 0xff9b2121;
    private int x, y, page;
    private boolean white, destroy, confirming, ready;
    private List<ItemStack> icons = List.of();
    private Button mode, disposal, reset, prev, next, invPrev, invNext;

    public FilterScreen() { super(label("title")); }

    private static Component label(String key) {
        return Component.translatable("infinity_inventory.filter." + key);
    }

    private Button button(int dx, int dy, int width, Component message, Runnable action) {
        return addRenderableWidget(Button.builder(message, b -> action.run())
                .bounds(x + dx, y + dy, width, 18).build());
    }

    @Override protected void init() {
        x = (width - WIDTH) / 2;
        y = (height - HEIGHT) / 2;
        confirming = false;
        button(165, 5, 48, label("back"), this::onClose);
        mode = button(7, 26, 70, label("black"), () -> send(white ? BLACK : WHITE));
        disposal = button(79, 26, 78, label("keep"), () -> {
            if (destroy) send(KEEP);
            else { confirming = !confirming; refresh(); }
        });
        reset = button(159, 26, 54, label("reset"), () -> send(confirming ? DESTROY : RESET));
        prev = button(7, 67, 18, Component.literal("<"), () -> flip(-1));
        next = button(195, 67, 18, Component.literal(">"), () -> flip(1));
        invPrev = button(195, 150, 18, Component.literal("<"), () -> send(Pages.PREV));
        invNext = button(195, 169, 18, Component.literal(">"), () -> send(Pages.NEXT));
        refresh();
        send(OPEN);
    }

    private void send(int id) {
        var p = minecraft.player;
        if (p == null || minecraft.gameMode == null || p.containerMenu != p.inventoryMenu || !Session.enabled()) return;
        if (id != Pages.PREV && id != Pages.NEXT) {
            ready = confirming = false;
            refresh();
        }
        minecraft.gameMode.handleInventoryButtonClick(p.inventoryMenu.containerId, id);
    }

    public void receive(State state) {
        white = state.whitelist();
        destroy = state.destroy();
        var updated = state.ids().stream().map(BuiltInRegistries.ITEM::getValue)
                .filter(i -> i != null && i != Items.AIR).map(ItemStack::new).toList();
        if (ready || updated.size() <= icons.size()) page = Math.min(page, Math.max(0, updated.size() - 1) / PAGE);
        else if (!icons.isEmpty()) page = (updated.size() - 1) / PAGE;
        icons = updated;
        ready = true;
        confirming = false;
        refresh();
    }

    private int pages() { return 1 + Math.max(0, icons.size() - 1) / PAGE; }

    private void flip(int step) {
        page = Math.clamp(page + step, 0, pages() - 1);
        refresh();
    }

    private void refresh() {
        mode.setMessage(label(white ? "white" : "black"));
        mode.setTooltip(Tooltip.create(label(white ? "white_hint" : "black_hint")));
        disposal.setMessage(label(confirming ? "cancel" : destroy ? "destroy" : "keep"));
        disposal.setTooltip(Tooltip.create(label("warning")));
        reset.setMessage(label(confirming ? "confirm" : "reset"));
        reset.setTooltip(Tooltip.create(label(confirming ? "warning" : "reset_hint")));
        mode.active = ready && !confirming;
        disposal.active = ready && !icons.isEmpty();
        reset.active = ready && (white || !icons.isEmpty());
        prev.active = page > 0;
        next.active = page + 1 < pages();
        updateInventoryPages();
    }

    private void updateInventoryPages() {
        var pages = Pack.of(minecraft.player.getInventory());
        invPrev.active = pages.number() > 1;
        invNext.active = pages.number() < pages.total();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void tick() {
        var p = minecraft.player;
        if (p == null || !p.isAlive() || p.containerMenu != p.inventoryMenu || p.isSpectator() || p.hasInfiniteMaterials()) {
            minecraft.gui.setScreen(null);
            return;
        }
        updateInventoryPages();
    }

    @Override public void onClose() {
        if (minecraft.player != null && minecraft.player.containerMenu == minecraft.player.inventoryMenu)
            minecraft.gui.setScreen(new InventoryScreen(minecraft.player));
        else super.onClose();
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (minecraft.options.keyInventory.matches(event)) {
            minecraft.player.closeContainer();
            return true;
        }
        return super.keyPressed(event);
    }

    // Slots 36..39 are feet..head, 40 is the offhand, 41 is the cursor.
    private static int sx(int slot) { return slot < 36 ? 29 + slot % 9 * 18 : slot < 40 ? 7 : 195; }
    private static int sy(int slot) {
        if (slot < 9 || slot == 41 || slot == 36) return 190;
        if (slot < 36) return 132 + (slot / 9 - 1) * 18;
        return slot == 40 ? 132 : 132 + (39 - slot) * 18;
    }

    private ItemStack stack(int slot) {
        var p = minecraft.player;
        return slot == 41 ? p.inventoryMenu.getCarried() : p.getInventory().getItem(slot);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (super.mouseClicked(event, twice)) return true;
        if (!ready || confirming || event.button() != 1) return false;
        int mx = (int)event.x() - x, my = (int)event.y() - y;
        if (mx >= 29 && mx < 191 && my >= 49 && my < 103) {
            int index = page * PAGE + (my - 49) / 18 * 9 + (mx - 29) / 18;
            if (index < icons.size()) send(REMOVE + Item.getId(icons.get(index).getItem()));
            else if (!stack(41).isEmpty()) send(CURSOR);
            return true;
        }
        for (int i = 0; i <= 41; i++) {
            int dx = mx - sx(i), dy = my - sy(i);
            if (dx >= 0 && dx < 18 && dy >= 0 && dy < 18) {
                if (!stack(i).isEmpty()) send(i == 41 ? CURSOR : ADD + i);
                return true;
            }
        }
        return false;
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (dy == 0 || mx < x || mx >= x + WIDTH || my < y || my >= y + HEIGHT) return false;
        if (my < y + 118) flip(dy > 0 ? -1 : 1);
        else send(dy > 0 ? Pages.PREV : Pages.NEXT);
        return true;
    }

    private void cell(GuiGraphicsExtractor g, ItemStack item, int dx, int dy, int mx, int my, boolean rule) {
        int a = x + dx, b = y + dy;
        boolean hover = mx >= a && mx < a + 18 && my >= b && my < b + 18;
        g.fill(a, b, a + 18, b + 18, 0xff373737);
        g.fill(a + 1, b + 1, a + 18, b + 18, 0xffffffff);
        g.fill(a + 1, b + 1, a + 17, b + 17, hover ? 0xffb0b0b0 : rule
                ? (white ? 0xff718671 : 0xff876f6f) : 0xff8b8b8b);
        if (item.isEmpty()) return;
        g.item(item, a + 1, b + 1);
        if (!rule) g.itemDecorations(font, item, a + 1, b + 1);
        if (hover) g.setTooltipForNextFrame(Component.translatable(
                "infinity_inventory.filter." + (rule ? "remove" : "add"), item.getHoverName()), mx, my);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        int r = x + WIDTH, b = y + HEIGHT;
        g.fill(x, y, r, b, 0xff101010);
        g.fill(x + 1, y + 1, r - 1, b - 1, 0xffffffff);
        g.fill(x + 3, y + 3, r - 1, b - 1, 0xff555555);
        g.fill(x + 3, y + 3, r - 3, b - 3, 0xffc6c6c6);
        g.text(font, title, x + 9, y + 10, TEXT, false);
        String count = icons.size() + "/" + LIMIT + "   " + (page + 1) + "/" + pages();
        g.text(font, count, x + 159 - font.width(count), y + 10, TEXT, false);
        for (int i = 0; i < PAGE; i++) {
            int index = page * PAGE + i;
            cell(g, index < icons.size() ? icons.get(index) : ItemStack.EMPTY,
                    29 + i % 9 * 18, 49 + i / 9 * 18, mx, my, true);
        }
        var hint = label(!ready ? "loading" : confirming || destroy ? "warning"
                : icons.size() == LIMIT ? "full" : white && icons.isEmpty() ? "empty" : "hint");
        g.text(font, hint, x + (WIDTH - font.width(hint)) / 2, y + 107,
                destroy || confirming || white && icons.isEmpty() ? WARNING : TEXT, false);
        var pages = Pack.of(minecraft.player.getInventory());
        g.text(font, Component.translatable("container.inventory"), x + 29, y + 120, TEXT, false);
        String number = pages.number() + "/" + pages.total();
        g.text(font, number, x + 190 - font.width(number), y + 120, TEXT, false);
        for (int i = 0; i <= 41; i++) cell(g, stack(i), sx(i), sy(i), mx, my, false);
        super.extractRenderState(g, mx, my, tick);
    }
}
