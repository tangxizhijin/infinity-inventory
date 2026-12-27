package dev.infinity.test;

import com.mojang.authlib.GameProfile;
import dev.infinity.*;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelStorageSource;

public final class Integration {
    public static void run() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Bootstrap.validate();
        var storage = LevelStorageSource.createDefault(Path.of("worlds"));
        var access = storage.createAccess("test-" + UUID.randomUUID());
        var server = GameTestServer.create(Thread.currentThread(), access,
                ServerPacksSource.createPackRepository(access), Optional.empty(), false, 1);
        var init = GameTestServer.class.getDeclaredMethod("initServer");
        init.setAccessible(true);
        init.invoke(server);
        var profile = new GameProfile(UUID.randomUUID(), "PackTester");
        ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND),
                player, CommonListenerCookie.createInitial(profile, false));
        player.setGameMode(GameType.SURVIVAL);
        check(player.inventoryMenu.getInputGridSlots().size() == 9, "3x3 menu");
        check(player.inventoryMenu.slots.size() == 51, "stable slot indices");
        player.getInventory().add(new ItemStack(Items.STONE, Integer.MAX_VALUE));
        check(player.getInventory().getItem(0).getCount() == Integer.MAX_VALUE, "max stack");
        var menu = player.inventoryMenu;
        var inv = player.getInventory();
        var pages = Pack.of(inv);
        int max = Integer.MAX_VALUE;
        check(menu.getGridWidth() == 3 && menu.getGridHeight() == 3 && menu.getInputGridSlots().getLast().index == 50, "3x3 geometry");
        check(menu.getSlot(36).getContainerSlot() == 0 && menu.getSlot(45).getContainerSlot() == 40, "hotbar and offhand");
        inv.add(new ItemStack(Items.STONE, 16));
        check(inv.getItem(0).getCount() == max && inv.getItem(1).getCount() == 16, "overflow to next slot");
        check(inv.getItem(0).getMaxStackSize() == 64 && menu.getSlot(36).getMaxStackSize(inv.getItem(0)) == max, "no global limit change");
        menu.clicked(36, 1, ContainerInput.PICKUP, player);
        check(menu.getCarried().getCount() == 1073741824 && inv.getItem(0).getCount() == 1073741823, "ceil half at max");
        menu.clicked(36, 0, ContainerInput.PICKUP, player);
        check(inv.getItem(0).getCount() == max && menu.getCarried().isEmpty(), "recombine at max");

        inv.clearContent();
        inv.add(new ItemStack(Items.DIAMOND_PICKAXE, 10));
        ItemStack damaged = new ItemStack(Items.DIAMOND_PICKAXE);
        damaged.setDamageValue(12);
        inv.add(damaged);
        check(inv.getItem(0).getCount() == 11 && inv.getSelectedItem().getDamageValue() == 12
                && inv.getItem(1).isEmpty(), "one damaged tool joins pristine spares");
        inv.getSelectedItem().hurtAndBreak(1, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        check(inv.getItem(0).getCount() == 11 && inv.getItem(0).getDamageValue() == 13 && inv.getItem(1).isEmpty(),
                "damage in place without consuming an inventory slot");
        inv.clearContent();
        menu.setCarried(new ItemStack(Items.STONE, max));
        drag(menu, player, 0, 9, 10, 11, 10);
        check(inv.getItem(9).getCount() == max / 3 && inv.getItem(10).getCount() == max / 3
                && inv.getItem(11).getCount() == max / 3 && menu.getCarried().getCount() == max % 3, "exact drag, repeated target");
        menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, 0), ContainerInput.QUICK_CRAFT, player);
        check(menu.getCarried().getCount() == max % 3, "duplicate drag end ignored");
        menu.setCarried(new ItemStack(Items.STONE, 50));
        inv.setItem(9, new ItemStack(Items.STONE, max - 3));
        inv.setItem(10, ItemStack.EMPTY);
        drag(menu, player, 0, 9, 10);
        check(inv.getItem(9).getCount() == max && inv.getItem(10).getCount() == 25
                && menu.getCarried().getCount() == 22, "near-full drag with leftovers");
        drag(menu, player, 1, 10, 11);
        check(inv.getItem(10).getCount() == 26 && menu.getCarried().getCount() == 20, "right drag one per slot");
        drag(menu, player, 2, 10, 11);
        check(inv.getItem(10).getCount() == 26 && menu.getCarried().getCount() == 20, "no survival clone");
        menu.setCarried(ItemStack.EMPTY);
        inv.clearContent();

        ChestMenu chest = ChestMenu.oneRow(1, inv);
        chest.setCarried(new ItemStack(Items.STONE, 1000));
        drag(chest, player, 0, 0, 9);
        check(chest.getSlot(0).getItem().getCount() == 64 && chest.getSlot(9).getItem().getCount() == 500
                && chest.getCarried().getCount() == 436, "mixed chest and inventory drag");
        chest.clicked(1, 0, ContainerInput.PICKUP, player);
        check(chest.getSlot(1).getItem().getCount() == 64 && chest.getCarried().getCount() == 372, "chest left click limit");
        chest.setCarried(new ItemStack(Items.ENDER_PEARL, 1000));
        chest.clicked(2, 0, ContainerInput.PICKUP, player);
        check(chest.getSlot(2).getItem().getCount() == 16 && chest.getCarried().getCount() == 984, "chest 16 limit");
        chest.setCarried(new ItemStack(Items.DIAMOND_PICKAXE, 1000));
        chest.clicked(3, 0, ContainerInput.PICKUP, player);
        check(chest.getSlot(3).getItem().getCount() == 1 && chest.getCarried().getCount() == 999, "chest 1 limit");
        chest.setCarried(ItemStack.EMPTY);
        inv.setItem(9, new ItemStack(Items.STONE, max));
        chest.clicked(9, 0, ContainerInput.QUICK_MOVE, player);
        check(inv.getItem(9).getCount() == max - 320 && chest.getSlot(8).getItem().getCount() == 64, "shift to chest at max");
        chest.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        check(inv.getItem(9).getCount() == max - 256 && !chest.getSlot(0).hasItem(), "shift back");
        var table = new CraftingMenu(2, inv);
        table.setCarried(new ItemStack(Items.STONE, 1234));
        table.clicked(1, 0, ContainerInput.PICKUP, player);
        check(table.getSlot(1).getItem().getCount() == 64 && table.getCarried().getCount() == 1170, "external workbench limit");

        inv.clearContent();
        for (int i = 0; i < 66; ++i) {
            ItemStack stack = new ItemStack(Items.STONE, 1_000_000 + i);
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("type-" + i));
            inv.add(stack);
        }
        check(pages.total() == 3 && inv.getContainerSize() == 97, "automatic page growth");
        check(menu.clickMenuButton(player, Pages.NEXT) && menu.clickMenuButton(player, Pages.NEXT)
                && !menu.clickMenuButton(player, Pages.NEXT), "server page bounds");
        check(inv.getItem(9).getCount() == 1_000_063 && inv.getItem(0).getCount() == 1_000_000, "fixed hotbar across pages");
        inv.add(inv.getItem(43).copyWithCount(33));
        check(inv.getItem(43).getCount() == 1_000_042, "merge into hidden page");
        var reporter = new net.minecraft.util.ProblemReporter.Collector();
        var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(reporter, player.registryAccess());
        player.saveWithoutId(out);
        var tag = out.buildResult();
        check(reporter.isEmpty(), "player save " + reporter.getReport());
        var slot = tag.getListOrEmpty("Inventory").getCompoundOrEmpty(0);
        check(slot.getIntOr("count", 0) == 64 && slot.getIntOr("CountInteger", 0) == 1_000_000, "capped count and CountInteger");
        inv.clearContent();
        player.load(net.minecraft.world.level.storage.TagValueInput.create(reporter, player.registryAccess(), tag));
        check(reporter.isEmpty(), "player load " + reporter.getReport());
        check(pages.total() == 3 && pages.number() == 3 && inv.getItem(43).getCount() == 1_000_042
                && inv.getItem(9).getCount() == 1_000_063, "roundtrip with inactive pages");
        check(menu.clickMenuButton(player, Pages.PREV) && inv.getItem(9).getCount() == 1_000_036, "restore previous page");

        inv.clearContent();
        menu.setCarried(new ItemStack(Items.OAK_LOG, max));
        menu.clicked(50, 0, ContainerInput.PICKUP, player);
        check(menu.getSlot(50).getItem().getCount() == max && menu.getResultSlot().getItem().getCount() == 4, "last grid slot, recipe preview");
        long start = System.nanoTime();
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        System.out.println("INT_MAX craft time (ms) = " + (System.nanoTime() - start) / 1_000_000.0);
        check(menu.getCraftSlots().isEmpty() && sum(inv, Items.OAK_PLANKS) == 4L * max, "8,589,934,588 output, four exact stacks");
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        check(sum(inv, Items.OAK_PLANKS) == 4L * max, "stale result click");
        inv.clearContent();
        var grid = menu.getCraftSlots();
        grid.setItem(1, new ItemStack(Items.OAK_PLANKS, 3_000_000));
        grid.setItem(4, new ItemStack(Items.OAK_PLANKS, 1_000_000));
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        check(sum(inv, Items.STICK) == 4_000_000 && grid.getItem(1).getCount() == 2_000_000 && grid.getItem(4).isEmpty(), "minimum ignoring blanks");
        grid.setItem(8, new ItemStack(Items.DIAMOND, 12));
        menu.getResultSlot().set(new ItemStack(Items.STICK, 4));
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        check(sum(inv, Items.STICK) == 4_000_000 && grid.getItem(8).getCount() == 12, "invalid recipe cannot pay out");
        grid.clearContent();
        inv.clearContent();
        var cake = new net.minecraft.world.item.Item[] {Items.MILK_BUCKET, Items.MILK_BUCKET, Items.MILK_BUCKET,
            Items.SUGAR, Items.EGG, Items.SUGAR, Items.WHEAT, Items.WHEAT, Items.WHEAT};
        for (int i = 0; i < 9; ++i) grid.setItem(i, new ItemStack(cake[i], 2500));
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        check(grid.isEmpty() && sum(inv, Items.CAKE) == 2500 && sum(inv, Items.BUCKET) == 7500, "cake buckets returned");
        grid.setItem(0, new ItemStack(Items.OAK_LOG, 50_000_000));
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(menu.getCarried().getCount() == 4 && grid.getItem(0).getCount() == 49_999_999, "normal click crafts once");
        menu.removed(player);
        check(grid.isEmpty() && menu.getCarried().isEmpty() && sum(inv, Items.OAK_LOG) == 49_999_999 && sum(inv, Items.OAK_PLANKS) == 4, "close returns cursor and grid");
        inv.clearContent();
        var pos = new net.minecraft.core.BlockPos(0, 80, 0);
        player.setPos(0.5, 81, 0.5);
        player.level().setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.CRAFTING_TABLE.defaultBlockState());
        var workbench = new CraftingMenu(3, inv, ContainerLevelAccess.create(player.level(), pos));
        workbench.getSlot(1).set(new ItemStack(Items.OAK_LOG, 64));
        workbench.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        check(sum(inv, Items.OAK_PLANKS) == 256 && !workbench.getSlot(1).hasItem(), "external workbench batch");

        inv.clearContent();
        var drop = new net.minecraft.world.entity.item.ItemEntity(player.level(), 0, 81, 0, new ItemStack(Items.ENDER_PEARL, max));
        var dropOut = net.minecraft.world.level.storage.TagValueOutput.createWithContext(reporter, player.registryAccess());
        drop.saveWithoutId(dropOut);
        drop.setItem(ItemStack.EMPTY);
        drop.load(net.minecraft.world.level.storage.TagValueInput.create(reporter, player.registryAccess(), dropOut.buildResult()));
        check(drop.getItem().getCount() == max && reporter.isEmpty(), "drop serialization");
        var hopper = new net.minecraft.world.SimpleContainer(5);
        net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(hopper, drop);
        check(drop.getItem().getCount() == max - 80 && hopper.getItem(0).getCount() == 16 && hopper.getItem(4).getCount() == 16,
                "hopper partial intake conserves oversized drop");
        inv.setItem(9, new ItemStack(Items.BUNDLE, 10));
        menu.setCarried(new ItemStack(Items.APPLE, 20));
        menu.clicked(9, 0, ContainerInput.PICKUP, player);
        check(inv.getItem(9).is(Items.APPLE) && menu.getCarried().is(Items.BUNDLE) && menu.getCarried().getCount() == 10,
                "no insert duplication across stacked bundles");
        menu.setCarried(ItemStack.EMPTY);
        inv.clearContent();
        inv.setItem(9, new ItemStack(Items.STONE, 1024));
        menu.clicked(9, 40, ContainerInput.SWAP, player);
        check(inv.getItem(40).getCount() == 1024 && inv.getItem(9).isEmpty(), "whole stack to offhand");
        inv.clearContent();
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), player.registryAccess());
        var creative = net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket.STREAM_CODEC;
        creative.encode(buffer, new net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket(9, new ItemStack(Items.STONE, max)));
        check(creative.decode(buffer).itemStack().getCount() == max, "creative wire count");
        inv.setItem(9, new ItemStack(Items.STONE, max));
        var content = net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket.STREAM_CODEC;
        content.encode(buffer, new net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket(0, 1, menu.getItems(), new ItemStack(Items.STONE, max)));
        var decoded = content.decode(buffer);
        check(decoded.items().get(9).getCount() == max && decoded.carriedItem().getCount() == max, "clientbound menu and cursor wire count");
        buffer.release();

        inv.clearContent();
        var random = new java.util.Random(2603);
        for (int i = 0; i < 500; ++i) {
            int cursor = random.nextInt(max) + 1;
            int a = random.nextInt(max);
            int b = random.nextInt(max);
            int c = random.nextInt(65);
            chest.setCarried(new ItemStack(Items.STONE, cursor));
            inv.setItem(9, new ItemStack(Items.STONE, a));
            inv.setItem(10, new ItemStack(Items.STONE, b));
            chest.getSlot(0).set(new ItemStack(Items.STONE, c));
            drag(chest, player, i % 2, 0, 9, 10, 9);
            long after = (long)chest.getCarried().getCount() + inv.getItem(9).getCount() + inv.getItem(10).getCount()
                    + chest.getSlot(0).getItem().getCount();
            if (after != (long)cursor + a + b + c || chest.getSlot(0).getItem().getCount() > 64)
                throw new AssertionError("conservation trial " + i);
        }
        check(true, "500 deterministic randomized drag conservation tests");
        DurabilityChecks.run(player);
        testRightClick(player);
        OffhandChecks.run(player);
        CutterChecks.run(player);
        FilterChecks.run(player);
        SupplyChecks.run(server);
        server.close();
    }

    static void testRightClick(ServerPlayer player) throws Exception {
        var inventory = player.getInventory();
        var level = player.level();
        var hand = InteractionHand.MAIN_HAND;
        inventory.clearContent();
        inventory.setSelectedSlot(3);
        player.setPos(0.5, 82, 0.5);
        BlockPos base = new BlockPos(1, 81, 1);
        level.setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atCenterOf(base), Direction.UP, base, false);
        var carts = new ItemStack(Items.MINECART, 100);
        inventory.setSelectedItem(carts);
        var denied = player.gameMode.useItemOn(player, level, carts, hand, hit);
        check(!denied.consumesAction() && inventory.getSelectedItem() == carts && carts.getCount() == 100
                && sum(inventory, Items.MINECART) == 100, "invalid rail keeps original minecart stack");

        int offset = 0;
        for (var cart : java.util.List.of(Items.MINECART, Items.CHEST_MINECART, Items.FURNACE_MINECART,
                Items.HOPPER_MINECART, Items.TNT_MINECART, Items.COMMAND_BLOCK_MINECART)) {
            inventory.clearContent();
            var rail = base.offset(offset++ * 2, 1, 0);
            level.setBlockAndUpdate(rail.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(rail, Blocks.RAIL.defaultBlockState());
            var stack = new ItemStack(cart, Integer.MAX_VALUE);
            inventory.setSelectedItem(stack);
            var railHit = new BlockHitResult(Vec3.atCenterOf(rail), Direction.UP, rail, false);
            var placed = player.gameMode.useItemOn(player, level, stack, hand, railHit);
            check(placed.consumesAction() && inventory.getSelectedItem() == stack && stack.getCount() == Integer.MAX_VALUE - 1
                    && sum(inventory, cart) == stack.getCount(), "place one in original slot " + cart);
        }

        inventory.clearContent();
        var drinks = PotionContents.createItemStack(Items.POTION, Potions.HEALING).copyWithCount(100);
        inventory.setSelectedItem(drinks);
        player.gameMode.useItem(player, level, drinks, hand);
        check(player.isUsingItem() && inventory.getSelectedItem() == drinks && drinks.getCount() == 100, "start drinking without splitting");
        player.releaseUsingItem();
        check(!player.isUsingItem() && drinks.getCount() == 100 && sum(inventory, Items.GLASS_BOTTLE) == 0, "cancelled drink has no cost");
        var complete = ServerPlayer.class.getDeclaredMethod("completeUsingItem");
        complete.setAccessible(true);
        for (int i = 1; i <= 2; i++) {
            player.gameMode.useItem(player, level, drinks, hand);
            complete.invoke(player);
            check(inventory.getSelectedItem() == drinks && drinks.getCount() == 100 - i
                    && sum(inventory, Items.POTION) == 100 - i && sum(inventory, Items.GLASS_BOTTLE) == i,
                    "drink one in place, return one bottle " + i);
        }

        inventory.clearContent();
        var last = PotionContents.createItemStack(Items.POTION, Potions.HEALING);
        inventory.setSelectedItem(last);
        player.gameMode.useItem(player, level, last, hand);
        complete.invoke(player);
        check(inventory.getSelectedItem().is(Items.GLASS_BOTTLE) && sum(inventory, Items.GLASS_BOTTLE) == 1,
                "last potion leaves bottle in hand");

        inventory.clearContent();
        level.setBlockAndUpdate(base, Blocks.DIRT.defaultBlockState());
        var water = PotionContents.createItemStack(Items.POTION, Potions.WATER).copyWithCount(50);
        inventory.setSelectedItem(water);
        player.gameMode.useItemOn(player, level, water, hand, hit);
        check(level.getBlockState(base).is(Blocks.MUD) && inventory.getSelectedItem() == water && water.getCount() == 49
                && sum(inventory, Items.GLASS_BOTTLE) == 1, "pour water on dirt, keep stack and exactly one bottle");
        inventory.clearContent();
        level.setBlockAndUpdate(base, Blocks.DIRT.defaultBlockState());
        inventory.setSelectedItem(PotionContents.createItemStack(Items.POTION, Potions.WATER));
        player.gameMode.useItemOn(player, level, inventory.getSelectedItem(), hand, hit);
        check(level.getBlockState(base).is(Blocks.MUD) && inventory.getSelectedItem().is(Items.GLASS_BOTTLE)
                && sum(inventory, Items.GLASS_BOTTLE) == 1, "last water bottle on dirt");

        for (var type : java.util.List.of(Items.SPLASH_POTION, Items.LINGERING_POTION)) {
            inventory.clearContent();
            var thrown = PotionContents.createItemStack(type, Potions.HEALING).copyWithCount(1000);
            inventory.setSelectedItem(thrown);
            player.gameMode.useItem(player, level, thrown, hand);
            check(inventory.getSelectedItem() == thrown && thrown.getCount() == 999 && sum(inventory, type) == 999
                    && sum(inventory, Items.GLASS_BOTTLE) == 0, "throw one from original slot " + type);
        }
        inventory.clearContent();
        player.setGameMode(GameType.CREATIVE);
        inventory.setSelectedItem(new ItemStack(Items.MINECART, 100));
        var otherRail = base.offset(0, 1, 2);
        level.setBlockAndUpdate(otherRail.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(otherRail, Blocks.RAIL.defaultBlockState());
        var result = player.gameMode.useItemOn(player, level, inventory.getSelectedItem(), hand,
                new BlockHitResult(Vec3.atCenterOf(otherRail), Direction.UP, otherRail, false));
        check(result.consumesAction() && inventory.getSelectedItem().getCount() == 100 && sum(inventory, Items.MINECART) == 100,
                "creative minecart placement keeps count");
        inventory.setSelectedItem(PotionContents.createItemStack(Items.POTION, Potions.HEALING).copyWithCount(100));
        player.gameMode.useItem(player, level, inventory.getSelectedItem(), hand);
        complete.invoke(player);
        check(inventory.getSelectedItem().getCount() == 100 && sum(inventory, Items.GLASS_BOTTLE) == 0,
                "creative drink keeps count and creates no bottle");
    }

    static long sum(net.minecraft.world.entity.player.Inventory inv, net.minecraft.world.item.Item item) {
        long count = 0;
        for (int i = 0; i < inv.getContainerSize(); ++i) {
            if (inv.getItem(i).is(item)) count += inv.getItem(i).getCount();
        }
        return count;
    }

    static void drag(AbstractContainerMenu menu, ServerPlayer player, int type, int... slots) {
        menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, type), ContainerInput.QUICK_CRAFT, player);
        for (int slot : slots) menu.clicked(slot, AbstractContainerMenu.getQuickcraftMask(1, type), ContainerInput.QUICK_CRAFT, player);
        menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, type), ContainerInput.QUICK_CRAFT, player);
    }

    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        System.out.println("OK " + name);
    }
}
