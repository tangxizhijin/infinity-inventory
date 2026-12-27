package dev.infinity.test;

import static dev.infinity.test.Integration.*;
import dev.infinity.Pack;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.*;

final class OffhandChecks {
    private static final int OFF = Inventory.SLOT_OFFHAND;
    private static final int MAX = Integer.MAX_VALUE;

    static void run(ServerPlayer p) {
        var inv = p.getInventory();
        var menu = p.inventoryMenu;
        var off = menu.getSlot(InventoryMenu.SHIELD_SLOT);
        p.setGameMode(GameType.SURVIVAL);
        inv.clearContent();
        inv.setSelectedSlot(0);
        inv.add(new ItemStack(Items.STONE, 33));
        check(p.getOffhandItem().isEmpty() && p.getMainHandItem().getCount() == 33, "empty offhand stays free");
        check(off.getMaxStackSize(new ItemStack(Items.MINECART)) == MAX
                && menu.getSlot(5).getMaxStackSize(new ItemStack(Items.DIAMOND_HELMET)) == 1,
                "offhand extended, armor unchanged");

        menu.setCarried(new ItemStack(Items.STONE, 1000));
        menu.clicked(45, 0, ContainerInput.PICKUP, p);
        check(off.getItem().getCount() == 1000 && menu.getCarried().isEmpty(), "cursor to offhand");
        inv.setItem(9, new ItemStack(Items.STONE, 111));
        check(inv.getSlotWithRemainingSpace(new ItemStack(Items.STONE)) == OFF, "offhand wins slot lookup");
        var base = new BlockPos(2, 81, 3);
        p.level().setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
        var face = new BlockHitResult(Vec3.atCenterOf(base), Direction.UP, base, false);
        for (int n = 0; n < 500; n++) {
            p.level().setBlockAndUpdate(base.above(), Blocks.AIR.defaultBlockState());
            var result = p.gameMode.useItemOn(p, p.level(), p.getOffhandItem(), InteractionHand.OFF_HAND, face);
            if (!result.consumesAction() || !p.level().getBlockState(base.above()).is(Blocks.STONE)
                    || off.getItem().getCount() != 999 + n) throw new AssertionError("AFK placement " + n);
            var drop = new ItemEntity(p.level(), 0, 81, 0, new ItemStack(Items.STONE, 2));
            drop.setNoPickUpDelay();
            drop.playerTouch(p);
            if (!drop.isRemoved() || off.getItem().getCount() != 1001 + n)
                throw new AssertionError("AFK pickup " + n);
        }
        check(inv.getItem(9).getCount() == 111 && p.getMainHandItem().getCount() == 33
                && off.getItem().getCount() == 1500, "500 AFK cycles with offhand block placement and real ground pickups");
        var named = new ItemStack(Items.STONE, 6);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("special"));
        inv.add(named);
        check(off.getItem().getCount() == 1500 && inv.getItem(1).getCount() == 6, "named stack not merged");
        off.getItem().setCount(MAX - 3);
        inv.add(new ItemStack(Items.STONE, 15));
        check(off.getItem().getCount() == MAX && inv.getItem(0).getCount() == 45,
                "offhand overflow credited exactly once");
        menu.clicked(45, 1, ContainerInput.PICKUP, p);
        check(menu.getCarried().getCount() == 1073741824 && off.getItem().getCount() == 1073741823, "offhand half at max");
        menu.clicked(45, 0, ContainerInput.PICKUP, p);
        check(off.getItem().getCount() == MAX && menu.getCarried().isEmpty(), "offhand recombine at max");
        menu.setCarried(new ItemStack(Items.STONE, 10));
        drag(menu, p, 0, 45, 10);
        check(off.getItem().getCount() == MAX && inv.getItem(10).getCount() == 10
                && menu.getCarried().isEmpty(), "drag skips full offhand at integer maximum");
        inv.setItem(OFF, new ItemStack(Items.MINECART, 500));
        inv.add(new ItemStack(Items.MINECART, 100));
        check(p.getOffhandItem().getCount() == 600, "offhand priority for nonstackables");
        p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        var swap = new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                BlockPos.ZERO, Direction.DOWN);
        p.connection.handlePlayerAction(swap);
        check(p.getOffhandItem().getCount() == 45 && p.getMainHandItem().getCount() == 600, "F swaps two extended hands");
        menu.clicked(9, OFF, ContainerInput.SWAP, p);
        check(p.getOffhandItem().getCount() == 111 && inv.getItem(9).getCount() == 45, "F on occupied pack slot");
        var chest = ChestMenu.oneRow(1, inv);
        chest.clicked(0, OFF, ContainerInput.SWAP, p);
        check(chest.getSlot(0).getItem().getCount() == 64 && off.getItem().getCount() == 47, "F into chest obeys 64");
        chest.clicked(0, 0, ContainerInput.QUICK_MOVE, p);
        check(off.getItem().getCount() == 111 && !chest.getSlot(0).hasItem(), "shift from chest to offhand");
        menu.clicked(45, 0, ContainerInput.QUICK_MOVE, p);
        check(!off.hasItem() && inv.getItem(9).getCount() == 156, "offhand shift out does not feed itself");

        inv.clearContent();
        for (int i = 0; i < 36; ++i) inv.setItem(i, new ItemStack(Items.COBBLESTONE, MAX));
        inv.add(new ItemStack(Items.MINECART, 300));
        inv.setItem(OFF, new ItemStack(Items.MINECART, MAX - 2));
        inv.add(new ItemStack(Items.MINECART, 11));
        check(off.getItem().getCount() == MAX && inv.getItem(43).getCount() == 309 && Pack.of(inv).total() == 2,
                "offhand before hidden pages, only excess goes to hidden page");
        var rail = new BlockPos(1, 82, 5);
        p.level().setBlockAndUpdate(rail.below(), Blocks.STONE.defaultBlockState());
        p.level().setBlockAndUpdate(rail, Blocks.RAIL.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atCenterOf(rail), Direction.UP, rail, false);
        var use = p.gameMode.useItemOn(p, p.level(), p.getOffhandItem(), InteractionHand.OFF_HAND, hit);
        check(use.consumesAction() && p.getOffhandItem().getCount() == MAX - 1
                && inv.getItem(43).getCount() == 309, "offhand rail placement uses exactly one");

        inv.clearContent();
        inv.setItem(OFF, new ItemStack(Items.OAK_PLANKS, 99));
        menu.getSlot(1).set(new ItemStack(Items.OAK_LOG, 400));
        menu.slotsChanged(menu.getCraftSlots());
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, p);
        check(p.getOffhandItem().getCount() == 1699 && sum(inv, Items.OAK_PLANKS) == 1699,
                "batch crafting tops up offhand");
        inv.clearContent();
        var pick = new ItemStack(Items.DIAMOND_PICKAXE, MAX - 10);
        pick.setDamageValue(24);
        inv.setItem(OFF, pick);
        inv.add(new ItemStack(Items.DIAMOND_PICKAXE, 10));
        var worn = new ItemStack(Items.DIAMOND_PICKAXE, 2);
        worn.setDamageValue(91);
        pick.shrink(1);
        inv.add(worn);
        check(pick.getCount() == MAX - 1 && pick.getDamageValue() == 24 && inv.getItem(0).getDamageValue() == 91,
                "offhand tool merges only pristine spares");
        pick.grow(1);
        inv.setItem(39, new ItemStack(Items.DIAMOND_HELMET));
        var reporter = new ProblemReporter.Collector();
        var out = TagValueOutput.createWithContext(reporter, p.registryAccess());
        p.saveWithoutId(out);
        var tag = out.buildResult();
        var eq = tag.getCompoundOrEmpty("equipment");
        var hand = eq.getCompoundOrEmpty("offhand");
        check(reporter.isEmpty() && hand.getIntOr("CountInteger", 0) == MAX && hand.getIntOr("count", 1) == 1
                && !eq.contains("mainhand") && !eq.getCompoundOrEmpty("head").contains("CountInteger"),
                "only equipment.offhand carries expanded count");
        inv.clearContent();
        p.load(TagValueInput.create(reporter, p.registryAccess(), tag));
        check(reporter.isEmpty() && p.getOffhandItem().getCount() == MAX && p.getOffhandItem().getDamageValue() == 24
                && inv.getItem(0).getCount() == 2 && inv.getItem(39).is(Items.DIAMOND_HELMET),
                "save/load max offhand and preserve armor, hotbar and wear");
        hand.remove("CountInteger");
        p.load(TagValueInput.create(reporter, p.registryAccess(), tag));
        check(p.getOffhandItem().getCount() == 1 && p.getOffhandItem().getDamageValue() == 24,
                "read vanilla and Beta 5 offhand without count tag");
        inv.clearContent();
        p.setGameMode(GameType.CREATIVE);
        p.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(45, new ItemStack(Items.TOTEM_OF_UNDYING, MAX)));
        check(p.getOffhandItem().getCount() == MAX, "creative offhand accepts full stack");
        p.setGameMode(GameType.SURVIVAL);
        inv.clearContent();
    }
}
