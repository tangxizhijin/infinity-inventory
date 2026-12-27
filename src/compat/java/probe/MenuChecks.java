package probe;

import dev.infinity.*;
import dev.infinity.client.ClientPick;
import java.util.*;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.input.*;
import net.minecraft.client.multiplayer.*;
import net.minecraft.client.player.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import static probe.Probe.*;

final class MenuChecks {
    // The headless harness has no Netty channel to deliver Fabric disconnect callbacks.
    static void releaseFabricListener() throws Exception {
        var hooks = Class.forName("net.fabricmc.fabric.impl.networking.client.ClientNetworkingImpl");
        set(hooks, null, "currentPlayAddon", null);
        set(hooks, null, "currentConfigurationAddon", null);
    }

    static ClientPacketListener connect(CommonListenerCookie cookie) throws Exception {
        var listener = new ServerConfigurationPacketListenerImpl(server, new Back(),
                net.minecraft.server.network.CommonListenerCookie.createInitial(cookie.localGameProfile(), false));
        received.clear();
        listener.startConfiguration();
        // Fabric Networking can defer startConfiguration until the vanilla ping is answered.
        for (var packet : List.copyOf(received))
            if (packet instanceof ClientboundPingPacket ping) listener.handlePong(new ServerboundPongPacket(ping.getId()));
        var hello = (ClientboundCustomPayloadPacket)received.stream().filter(p ->
                p instanceof ClientboundCustomPayloadPacket q && q.payload() instanceof Session.Hello).findFirst().orElseThrow();
        received.clear();
        var modded = new Out();
        var config = new ClientConfigurationPacketListenerImpl(mc, modded, cookie);
        config.handleCustomPayload(wire(ClientboundCustomPayloadPacket.CONFIG_STREAM_CODEC, hello));
        releaseFabricListener();
        var first = new ClientPacketListener(mc, modded, cookie);
        require(Session.enabled(), "configuration hello before menu construction");

        var mismatch = new java.util.concurrent.atomic.AtomicBoolean();
        var vanilla = new Out() {
            @Override public void disconnect(Component reason) { mismatch.set(true); }
            @Override public void send(Packet<?> packet) {
                if (packet instanceof ServerboundCustomPayloadPacket p && p.payload() instanceof Supply.Request)
                    throw new AssertionError("vanilla subscription");
            }
        };
        releaseFabricListener();
        var plain = new ClientPacketListener(mc, vanilla, cookie);
        Session.leave(first);
        require(!Session.enabled(), "different connection has no capability");
        ClientPick.connect(plain);
        mc.level = level = new World(plain);
        var player = mc.player = new LocalPlayer(mc, level, plain, new StatsCounter(), new net.minecraft.client.ClientRecipeBook(),
                Input.EMPTY, false, null, new ItemActivation());
        plain.handleContainerContent(new ClientboundContainerSetContentPacket(0, 4,
                Collections.nCopies(46, ItemStack.EMPTY), ItemStack.EMPTY));
        require(!mismatch.get() && player.inventoryMenu.getStateId() == 4, "normal vanilla sync accepted");
        var inv = player.getInventory();
        var menu = player.inventoryMenu;
        require(menu.slots.size() == 46 && menu.getInputGridSlots().size() == 4
                && menu.getCraftSlots().getWidth() == 2 && menu.getSlot(0).y == 28 && menu.getSlot(1).x == 98,
                "unmodded 2x2 and vanilla slot positions");
        require(menu.getSlot(9).getMaxStackSize(new ItemStack(Items.MINECART)) == 1
                && menu.getSlot(9).getMaxStackSize(new ItemStack(Items.STONE)) == 64, "vanilla stack limits");
        inv.setItem(0, new ItemStack(Items.STONE, 2));
        inv.setItem(40, new ItemStack(Items.STONE, 20));
        inv.add(new ItemStack(Items.STONE, 3));
        require(menu.getSlot(45).getMaxStackSize(new ItemStack(Items.STONE)) == 64
                && inv.getItem(0).getCount() == 5 && inv.getItem(40).getCount() == 20,
                "unmodded server keeps vanilla offhand limits and selected-slot priority");
        inv.clearContent();
        var chest = ChestMenu.threeRows(4, inv);
        inv.setItem(8, new ItemStack(Items.STONE, 60));
        chest.getSlot(0).set(new ItemStack(Items.STONE, 32));
        chest.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        require(inv.getItem(8).getCount() == 64 && inv.getItem(7).getCount() == 28 && !chest.getSlot(0).hasItem(),
                "vanilla shift transfer fills last hotbar slots");
        set(net.minecraft.client.Minecraft.class, mc, "tutorial", shell(net.minecraft.client.tutorial.Tutorial.class));
        chest.setCarried(new ItemStack(Items.STONE, 12));
        chest.clicked(62, 0, ContainerInput.PICKUP, player);
        require(inv.getItem(8).getCount() == 64 && chest.getCarried().getCount() == 12, "vanilla click cap");
        plain.handleContainerContent(new ClientboundContainerSetContentPacket(0, 5,
                Collections.nCopies(51, ItemStack.EMPTY), ItemStack.EMPTY));
        require(mismatch.get() && inv.getItem(8).getCount() == 64, "legacy 51-slot sync stopped before any overwrite");
        var scope = new java.util.concurrent.FutureTask<Boolean>(Session::enabled);
        Thread.ofPlatform().start(scope);
        require(scope.get(), "client fallback isolated from server thread");
        releaseFabricListener();
        var fresh = new Out();
        new ClientConfigurationPacketListenerImpl(mc, fresh, cookie)
                .handleCustomPayload(wire(ClientboundCustomPayloadPacket.CONFIG_STREAM_CODEC, hello));
        releaseFabricListener();
        var last = new ClientPacketListener(mc, fresh, cookie);
        require(Session.enabled(), "modded to vanilla to modded in one process");
        return last;
    }

    private static void deliver() {
        var menu = cp.containerMenu;
        for (var p : List.copyOf(received)) {
            if (p instanceof ClientboundSetPlayerInventoryPacket packet)
                cp.connection.handleSetPlayerInventory(wire(ClientboundSetPlayerInventoryPacket.STREAM_CODEC, packet));
            if (p instanceof ClientboundCustomPayloadPacket packet)
                cp.connection.handleCustomPayload(wire(ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC, packet));
            if (p instanceof ClientboundContainerSetContentPacket packet && packet.containerId() == menu.containerId) {
                var data = wire(ClientboundContainerSetContentPacket.STREAM_CODEC, packet);
                menu.initializeContents(data.stateId(), data.items(), data.carriedItem());
            }
            if (p instanceof ClientboundContainerSetSlotPacket packet && packet.getContainerId() == menu.containerId) {
                var data = wire(ClientboundContainerSetSlotPacket.STREAM_CODEC, packet);
                menu.setItem(data.getSlot(), data.getStateId(), data.getItem());
            }
            if (p instanceof ClientboundContainerSetDataPacket packet && packet.getContainerId() == menu.containerId)
                menu.setData(packet.getId(), packet.getValue());
        }
        received.clear();
        var a = Pack.of(sp.getInventory());
        var b = Pack.of(cp.getInventory());
        if (a.number() != b.number() || a.total() != b.total()) throw new AssertionError("container counters");
        if (!ItemStack.matches(cp.getOffhandItem(), sp.getOffhandItem())) throw new AssertionError("container offhand");
        for (int i = 0; i < 36; i++)
            if (!ItemStack.matches(cp.getInventory().getItem(i), sp.getInventory().getItem(i)))
                throw new AssertionError("container slot " + i);
    }

    private static void ipn(AbstractContainerScreen<?> screen) throws Exception {
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("inventoryprofilesnext")) return;
        var group = Class.forName("org.anti_ad.mc.ipnext.gui.inject.SortingButtonCollectionWidget");
        var hints = Class.forName("org.anti_ad.mc.ipnext.integration.HintClassData");
        var widget = Class.forName("org.anti_ad.mc.common.gui.widgets.Widget");
        Object root = group.getConstructor(AbstractContainerScreen.class, hints)
                .newInstance(screen, hints.getConstructor().newInstance());
        widget.getMethod("setWidth", int.class).invoke(root, 176);
        widget.getMethod("setHeight", int.class).invoke(root, 166);
        group.getMethod("init").invoke(root);
        var reserved = new ArrayList<java.awt.Rectangle>();
        for (Slot slot : screen.getMenu().slots)
            reserved.add(new java.awt.Rectangle(slot.x - 1, slot.y - 1, 18, 18));
        for (var element : screen.children())
            if (element instanceof net.minecraft.client.gui.components.Button button)
                reserved.add(new java.awt.Rectangle(button.getX(), button.getY(), button.getWidth(), button.getHeight()));
        if (screen instanceof InventoryScreen) reserved.add(new java.awt.Rectangle(95, 4, 76, 10));
        else {
            reserved.add(new java.awt.Rectangle(58, 71, 60, 11));
            reserved.add(new java.awt.Rectangle(51, 14, 81, 54));
        }
        int checked = 0;
        for (Object child : (List<?>)widget.getMethod("getChildren").invoke(root)) {
            int x = (int)widget.getMethod("getLeft").invoke(child);
            int y = (int)widget.getMethod("getTop").invoke(child);
            int w = (int)widget.getMethod("getWidth").invoke(child);
            int h = (int)widget.getMethod("getHeight").invoke(child);
            boolean visible = (boolean)widget.getMethod("getVisible").invoke(child);
            if (!visible || w <= 0 || h <= 0) continue;
            var box = new java.awt.Rectangle(x, y, w, h);
            if (reserved.stream().anyMatch(box::intersects))
                throw new AssertionError("IPN overlap " + child.getClass().getSimpleName() + " " + box);
            checked++;
        }
        require(checked >= 3, "IPN layout " + screen.getClass().getSimpleName() + " checked " + checked);
    }

    private static PickupFilter.State filterReply() {
        for (var packet : List.copyOf(received)) {
            if (packet instanceof ClientboundCustomPayloadPacket q && q.payload() instanceof PickupFilter.State) {
                var decoded = wire(ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC, q);
                cp.connection.handleCustomPayload(decoded);
                sync();
                return (PickupFilter.State)decoded.payload();
            }
        }
        throw new AssertionError("missing pickup filter reply");
    }

    private static void filter() throws Exception {
        var inv = sp.getInventory();
        inv.clearContent();
        var sword = new ItemStack(Items.DIAMOND_SWORD, Integer.MAX_VALUE);
        sword.setDamageValue(1384);
        sword.enchant(sp.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.MENDING), 1);
        var helm = new ItemStack(Items.DIAMOND_HELMET);
        helm.setDamageValue(33);
        inv.setItem(9, sword);
        inv.setItem(39, helm);
        var bow = new ItemStack(Items.BOW, 300);
        bow.setDamageValue(220);
        sp.inventoryMenu.setCarried(bow);
        var screen = new dev.infinity.client.FilterScreen();
        set(net.minecraft.client.gui.Gui.class, mc.gui, "screen", screen);
        screen.width = 220;
        screen.height = 216;
        var init = screen.getClass().getDeclaredMethod("init");
        init.setAccessible(true);
        init.invoke(screen);
        require(filterReply().ids().isEmpty(), "empty filter received on open");
        var click = new MouseButtonInfo(1, 0);
        require(screen.mouseClicked(new MouseButtonEvent(33, 137, click), false) && filterReply().ids().size() == 1
                && PickupFilter.of(sp).blocks(Items.DIAMOND_SWORD), "click MAX enchanted sword in filter screen");
        require(screen.mouseClicked(new MouseButtonEvent(9, 134, click), false) && filterReply().ids().size() == 2
                && PickupFilter.of(sp).blocks(Items.DIAMOND_HELMET), "click damaged equipped helmet in filter screen");
        // Simulate the carried update that the inventory sync harness does not forward.
        cp.inventoryMenu.setCarried(bow.copy());
        require(screen.mouseClicked(new MouseButtonEvent(75, 54, click), false) && filterReply().ids().size() == 3
                && PickupFilter.of(sp).blocks(Items.BOW), "cursor to empty filter cell");
        require(screen.mouseClicked(new MouseButtonEvent(34, 54, click), false) && filterReply().ids().size() == 2
                && !PickupFilter.of(sp).blocks(Items.DIAMOND_SWORD), "remove by item id on wire");
        require(ItemStack.matches(cp.getInventory().getItem(9), sword) && sword.getCount() == Integer.MAX_VALUE
                && sword.getDamageValue() == 1384 && sword.isEnchanted() && helm.getDamageValue() == 33
                && ItemStack.matches(sp.inventoryMenu.getCarried(), bow), "filter edits preserve equipment and cursor");
        mc.gameMode.handleInventoryButtonClick(0, PickupFilter.RESET);
        require(filterReply().ids().isEmpty(), "filter reset over network");
        for (int i = 1; i <= 28; i++) {
            inv.setItem(9, new ItemStack(Item.byId(i)));
            sp.inventoryMenu.broadcastChanges();
            sync();
            if (!screen.mouseClicked(new MouseButtonEvent(35, 136, click), false) || filterReply().ids().size() != i)
                throw new AssertionError("filter page fill " + i);
        }
        require(screen.mouseClicked(new MouseButtonEvent(33, 54, click), false)
                && filterReply().ids().size() == 27 && !PickupFilter.of(sp).blocks(Item.byId(28))
                && PickupFilter.of(sp).blocks(Item.byId(1)), "remove first entry of second filter page only");
        var buttons = screen.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                .map(net.minecraft.client.gui.components.Button.class::cast).toList();
        var disposal = buttons.stream().filter(b -> b.getX() == 79).findFirst().orElseThrow();
        var confirm = buttons.stream().filter(b -> b.getX() == 159).findFirst().orElseThrow();
        var mode = buttons.stream().filter(b -> b.getX() == 7 && b.getY() == 26).findFirst().orElseThrow();
        disposal.onPress(new MouseButtonEvent(82, 29, click));
        require(!PickupFilter.of(sp).destroys() && !mode.active, "destroy waits for explicit confirmation");
        confirm.onPress(new MouseButtonEvent(165, 29, click));
        require(filterReply().destroy(), "confirm enables destruction");
        mode.onPress(new MouseButtonEvent(13, 29, click));
        require(filterReply().whitelist() && !PickupFilter.of(sp).destroys(), "changing mode disables destruction");
        confirm.onPress(new MouseButtonEvent(165, 29, click));
        require(filterReply().ids().isEmpty(), "reset via UI");
        set(net.minecraft.client.gui.Gui.class, mc.gui, "screen", null);
        sp.inventoryMenu.setCarried(ItemStack.EMPTY);
        cp.inventoryMenu.setCarried(ItemStack.EMPTY);
        inv.clearContent();
        sp.inventoryMenu.broadcastFullState();
        sync();
        System.out.println("PASS pickup filter client and server");
    }

    static void cutter() throws Exception {
        var recipes = server.getRecipeManager();
        cp.connection.handleUpdateRecipes(wire(ClientboundUpdateRecipesPacket.STREAM_CODEC,
                new ClientboundUpdateRecipesPacket(recipes.getSynchronizedItemProperties(),
                        recipes.getSynchronizedStonecutterRecipes())));
        var inv = sp.getInventory();
        inv.clearContent();
        inv.setItem(9, new ItemStack(Items.STONE, 1200000000));
        sp.inventoryMenu.broadcastFullState();
        sync();
        var inventory = new InventoryScreen(cp);
        inventory.width = 176;
        inventory.height = 166;
        var inventoryInit = InventoryScreen.class.getDeclaredMethod("init");
        inventoryInit.setAccessible(true);
        inventoryInit.invoke(inventory);
        var button = inventory.children().stream().filter(dev.infinity.client.SwitchButton.class::isInstance)
                .map(dev.infinity.client.SwitchButton.class::cast).filter(sw -> sw.getX() == 75).findFirst().orElseThrow();
        require(button.getX() == 75 && button.getY() == 42, "switch between book and offhand");
        require(inventory.children().stream().anyMatch(child -> child instanceof dev.infinity.client.SwitchButton sw
                && sw.getX() == 55 && sw.getY() == 60), "pickup button at lower right of player preview");
        ipn(inventory);
        button.onPress(new MouseButtonEvent(78, 48, new MouseButtonInfo(1, 0)));
        var open = wire(ClientboundOpenScreenPacket.STREAM_CODEC, (ClientboundOpenScreenPacket)received.stream()
                .filter(ClientboundOpenScreenPacket.class::isInstance).findFirst().orElseThrow());
        var a = (PocketCutter)sp.containerMenu;
        var b = new StonecutterMenu(open.getContainerId(), cp.getInventory());
        cp.containerMenu = b;
        var ui = new StonecutterScreen(b, cp.getInventory(), open.getTitle());
        require(PocketCutter.active(b), "portable flag survives network title");
        var init = ui.getClass().getDeclaredMethod("init");
        init.setAccessible(true);
        ui.width = 176;
        ui.height = 166;
        init.invoke(ui);
        ipn(ui);
        require(ui.children().stream().anyMatch(c -> c instanceof dev.infinity.client.SwitchButton sw
                && sw.getX() == 18 && sw.getY() == 51), "return button below input");
        deliver();
        b.clicked(2, 0, ContainerInput.QUICK_MOVE, cp);
        a.clicked(2, 0, ContainerInput.QUICK_MOVE, sp);
        a.broadcastChanges();
        deliver();
        require(b.getSlot(0).getItem().getCount() == 1200000000 && b.hasInputItem()
                && b.getNumberOfVisibleRecipes() == a.getNumberOfVisibleRecipes(), "portable input and recipe sync");
        int selected = 0;
        while (selected < a.getNumberOfVisibleRecipes()) {
            b.clickMenuButton(cp, selected);
            mc.gameMode.handleInventoryButtonClick(a.containerId, selected);
            deliver();
            if (b.getSlot(1).getItem().is(Items.STONE_SLAB)) break;
            selected++;
        }
        require(selected < a.getNumberOfVisibleRecipes(), "network slab preview");
        b.clicked(1, 0, ContainerInput.QUICK_MOVE, cp);
        require(b.getSlot(0).hasItem(), "no local per-craft prediction");
        a.clicked(1, 0, ContainerInput.QUICK_MOVE, sp);
        deliver();
        require(!b.getSlot(0).hasItem() && !b.getSlot(1).hasItem() && total(Items.STONE_SLAB) == 2400000000L,
                "batch results synced across slots");
        a.getSlot(0).set(new ItemStack(Items.STONE, 70000));
        a.setCarried(new ItemStack(Items.GRAVEL, 4000));
        a.broadcastChanges();
        deliver();
        cp.containerMenu = cp.inventoryMenu;
        sp.connection.handleContainerClose(wire(ServerboundContainerClosePacket.STREAM_CODEC,
                new ServerboundContainerClosePacket(a.containerId)));
        sync();
        require(total(Items.STONE) == 70000 && total(Items.GRAVEL) == 4000, "close syncs input and cursor");
        inv.clearContent();
        sp.inventoryMenu.broadcastFullState();
        sync();
        System.out.println("PASS portable cutter menu, button and recipe sync");
    }

    static void containers() throws Exception {
        filter();
        cutter();
        var inv = sp.getInventory();
        require(cp.inventoryMenu.slots.size() == 51 && cp.inventoryMenu.getInputGridSlots().size() == 9,
                "modded layout restored");
        inv.clearContent();
        for (int i = 0; i < 63; i++) inv.add(new ItemStack(Items.COBBLESTONE, Integer.MAX_VALUE));
        inv.add(new ItemStack(Items.STONE, 127));
        inv.setItem(43, new ItemStack(Items.DIRT, 1000));
        sp.inventoryMenu.broadcastFullState();
        sync();
        int id = 1;
        for (var factory : List.<java.util.function.BiFunction<Integer,net.minecraft.world.entity.player.Inventory,AbstractContainerMenu>>of(
                ChestMenu::threeRows, ChestMenu::sixRows, ShulkerBoxMenu::new, FurnaceMenu::new, CraftingMenu::new,
                HopperMenu::new, EnchantmentMenu::new)) {
            var a = sp.containerMenu = factory.apply(id, inv);
            var b = cp.containerMenu = factory.apply(id, cp.getInventory());
            var init = net.minecraft.server.level.ServerPlayer.class.getDeclaredMethod("initMenu", AbstractContainerMenu.class);
            init.setAccessible(true);
            init.invoke(sp, a);
            deliver();
            var first = Session.rows(b, cp.getInventory());
            require(first != null, "rows " + b.getClass().getSimpleName());
            if (a instanceof ChestMenu) a.getSlot(0).set(new ItemStack(Items.APPLE, 5));
            a.setCarried(new ItemStack(Items.GOLD_INGOT, 23));
            a.broadcastChanges();
            deliver();
            mc.gameMode.handleInventoryButtonClick(id + 1, Pages.NEXT);
            require(Pack.of(inv).number() == 1, "stale menu id ignored");
            if (b instanceof ChestMenu chest) {
                var ui = shell(ContainerScreen.class);
                set(AbstractContainerScreen.class, ui, "menu", chest);
                require(!ui.mouseScrolled(10, 20, 0, -1), "no paging over chest");
                require(ui.mouseScrolled(first.x, first.y, 0, -1), "player rows scroll");
                deliver();
                var click = new MouseButtonEvent(first.x + 102, first.y - 9, new MouseButtonInfo(1, 0));
                require(ui.mouseClicked(click, false) && ui.mouseReleased(click), "arrow press and release");
            } else {
                mc.gameMode.handleInventoryButtonClick(id, Pages.NEXT);
                deliver();
                mc.gameMode.handleInventoryButtonClick(id, Pages.NEXT);
            }
            deliver();
            require(Pack.of(inv).number() == 3 && inv.getItem(9).is(Items.STONE)
                    && a.getCarried().getCount() == 23 && inv.getItem(0).getCount() == Integer.MAX_VALUE,
                    "page 3, carried and hotbar preserved");
            if (a instanceof ChestMenu) {
                require(a.getSlot(0).getItem().getCount() == 5, "chest contents preserved");
                a.setCarried(ItemStack.EMPTY);
                a.clicked(first.index, 0, ContainerInput.QUICK_MOVE, sp);
                a.broadcastChanges();
                deliver();
                require(a.getSlot(1).getItem().getCount() == 64 && a.getSlot(2).getItem().getCount() == 63,
                        "shift from page 3 at vanilla limits");
                a.clicked(1, 0, ContainerInput.QUICK_MOVE, sp);
                a.clicked(2, 0, ContainerInput.QUICK_MOVE, sp);
                a.broadcastChanges();
                deliver();
                require(inv.getItem(9).getCount() == 127, "return to active page");
            }
            a.setCarried(ItemStack.EMPTY);
            mc.gameMode.handleInventoryButtonClick(id, Pages.PREV);
            deliver();
            require(inv.getItem(9).is(Items.DIRT) && inv.getItem(9).getCount() == 1000, "page 2");
            mc.gameMode.handleInventoryButtonClick(id, Pages.PREV);
            deliver();
            sp.doCloseContainer();
            cp.containerMenu = cp.inventoryMenu;
            sync();
            ++id;
        }
        inv.clearContent();
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.STONE, Integer.MAX_VALUE));
        sp.inventoryMenu.broadcastFullState();
        sync();
        var chest = ChestMenu.threeRows(id, inv);
        sp.containerMenu = chest;
        cp.containerMenu = ChestMenu.threeRows(id, cp.getInventory());
        var init = net.minecraft.server.level.ServerPlayer.class.getDeclaredMethod("initMenu", AbstractContainerMenu.class);
        init.setAccessible(true);
        init.invoke(sp, chest);
        deliver();
        inv.setItem(40, new ItemStack(Items.DIAMOND, Integer.MAX_VALUE - 64));
        chest.broadcastChanges();
        deliver();
        chest.getSlot(0).set(new ItemStack(Items.DIAMOND, 64));
        chest.clicked(0, 0, ContainerInput.QUICK_MOVE, sp);
        chest.broadcastChanges();
        deliver();
        require(cp.getOffhandItem().getCount() == Integer.MAX_VALUE && !chest.getSlot(0).hasItem()
                && Pack.of(cp.getInventory()).total() == 1, "open chest fills offhand before growing a page");
        for (int i = 0; i < 100; i++) chest.broadcastChanges();
        require(received.stream().noneMatch(p -> p instanceof ClientboundSetPlayerInventoryPacket),
                "no repeated idle offhand packets");
        chest.getSlot(0).set(new ItemStack(Items.EMERALD, 51));
        chest.clicked(0, 0, ContainerInput.QUICK_MOVE, sp);
        chest.broadcastChanges();
        deliver();
        require(!chest.getSlot(0).hasItem() && Pack.of(cp.getInventory()).total() == 2,
                "full inventory grows while chest is open");
        mc.gameMode.handleInventoryButtonClick(id, Pages.NEXT);
        deliver();
        require(cp.getInventory().getItem(9).getCount() == 51 && inv.getItem(9).is(Items.EMERALD),
                "newly created page immediately available");
        mc.gameMode.handleInventoryButtonClick(id, Pages.NEXT);
        deliver();
        require(Pack.of(inv).number() == 2, "page boundary");
        sp.doCloseContainer();
        cp.containerMenu = cp.inventoryMenu;
        sync();
        require(cp.getOffhandItem().getCount() == Integer.MAX_VALUE,
                "full offhand preserved after paging and closing");
        require(Pack.of(cp.getInventory()).number() == 2 && cp.getInventory().getItem(9).getCount() == 51,
                "selected page survives close");
        cp.connection.handleCustomPayload(wire(ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC,
                new ClientboundCustomPayloadPacket(new Session.PageInfo(id, 1, 1))));
        require(Pack.of(cp.getInventory()).number() == 2, "stale page updates ignored");
        inv.clearContent();
        sp.inventoryMenu.broadcastFullState();
        sync();
    }
}
