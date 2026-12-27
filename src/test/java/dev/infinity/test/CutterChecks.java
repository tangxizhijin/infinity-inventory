package dev.infinity.test;

import static dev.infinity.test.Integration.*;
import dev.infinity.PocketCutter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.SingleRecipeInput;

final class CutterChecks {
    private static final int MAX = Integer.MAX_VALUE;

    static int find(StonecutterMenu menu, Item want) {
        var input = new SingleRecipeInput(menu.getSlot(0).getItem());
        var list = menu.getVisibleRecipes().entries();
        for (int i = 0; i < list.size(); i++) {
            var holder = list.get(i).recipe().recipe().orElseThrow();
            if (holder.value().assemble(input).is(want)) return i;
        }
        throw new AssertionError("No recipe for " + want);
    }

    static void run(ServerPlayer p) {
        var inv = p.getInventory();
        var grid = p.inventoryMenu;
        inv.clearContent();
        grid.getSlot(50).set(new ItemStack(Items.OAK_LOG, 4096));
        grid.setCarried(new ItemStack(Items.APPLE, 100));
        check(grid.clickMenuButton(p, PocketCutter.OPEN) && p.containerMenu instanceof PocketCutter,
                "open portable cutter from 3x3");
        var m = (PocketCutter)p.containerMenu;
        check(grid.getCarried().isEmpty() && !grid.getSlot(50).hasItem() && !grid.getSlot(0).hasItem()
                && sum(inv, Items.OAK_LOG) == 4096 && sum(inv, Items.APPLE) == 100,
                "switch returns cursor and ninth crafting cell without creating output");
        check(!grid.clickMenuButton(p, PocketCutter.OPEN) && m.stillValid(p), "reject duplicate open");
        inv.clearContent();
        inv.setItem(9, new ItemStack(Items.STONE, MAX));
        m.clicked(2, 0, ContainerInput.QUICK_MOVE, p);
        check(inv.getItem(9).isEmpty() && m.getSlot(0).getItem().getCount() == MAX && m.hasInputItem(),
                "shift full stack into portable cutter");
        m.clickMenuButton(p, -9);
        m.clicked(1, 0, ContainerInput.QUICK_MOVE, p);
        check(m.getSlot(0).getItem().getCount() == MAX && !m.getSlot(1).hasItem(), "no recipe no debit");
        m.clickMenuButton(p, find(m, Items.STONE_SLAB));
        check(m.getSlot(1).getItem().getCount() == 2, "slab recipe preview");
        m.clicked(1, 0, ContainerInput.QUICK_MOVE, p);
        check(sum(inv, Items.STONE_SLAB) == 2L * MAX && !m.getSlot(0).hasItem() && !m.getSlot(1).hasItem()
                && m.getSelectedRecipeIndex() == -1, "4294967294 slabs in two stacks");
        m.clicked(1, 0, ContainerInput.QUICK_MOVE, p);
        check(sum(inv, Items.STONE_SLAB) == 2L * MAX, "repeated shift cannot duplicate");
        inv.clearContent();
        m.setCarried(new ItemStack(Items.STONE, 88888));
        m.clicked(0, 0, ContainerInput.PICKUP, p);
        m.clickMenuButton(p, find(m, Items.STONE_SLAB));
        m.clicked(1, 0, ContainerInput.PICKUP, p);
        check(m.getCarried().getCount() == 2 && m.getSlot(0).getItem().getCount() == 88887,
                "portable cutter single take consumes one");
        m.clicked(2, 0, ContainerInput.PICKUP, p);
        m.clickMenuButton(p, find(m, Items.STONE_STAIRS));
        inv.setItem(40, new ItemStack(Items.STONE_STAIRS, 42));
        m.clicked(1, 0, ContainerInput.QUICK_MOVE, p);
        check(p.getOffhandItem().getCount() == 88929 && sum(inv, Items.STONE_SLAB) == 2,
                "changed recipe and batch offhand priority");
        inv.clearContent();
        m.getSlot(0).set(new ItemStack(Items.STONE, 10000));
        m.clickMenuButton(p, find(m, Items.STONE_SLAB));
        m.getSlot(1).set(new ItemStack(Items.DIAMOND, 99));
        m.clicked(1, 0, ContainerInput.QUICK_MOVE, p);
        check(m.getSlot(0).getItem().getCount() == 10000 && sum(inv, Items.DIAMOND) == 0,
                "stale preview rejected");
        m.setCarried(new ItemStack(Items.GRAVEL, 500));
        p.doCloseContainer();
        check(p.containerMenu == grid && sum(inv, Items.STONE) == 10000 && sum(inv, Items.GRAVEL) == 500
                && sum(inv, Items.DIAMOND) == 0, "close refunds unused input and cursor exactly once");
        inv.clearContent();
        var physical = new StonecutterMenu(39, inv);
        physical.setCarried(new ItemStack(Items.STONE, 1000));
        physical.clicked(0, 0, ContainerInput.PICKUP, p);
        check(!PocketCutter.active(physical) && physical.getSlot(0).getItem().getCount() == 64
                && physical.getCarried().getCount() == 936, "placed cutter remains capped at 64");
    }
}
