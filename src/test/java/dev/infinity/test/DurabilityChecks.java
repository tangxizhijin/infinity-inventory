package dev.infinity.test;

import dev.infinity.Pack;
import dev.infinity.Pages;
import dev.infinity.ToolStacks;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static dev.infinity.test.Integration.check;
import static dev.infinity.test.Integration.drag;

final class DurabilityChecks {
    private static ItemStack picks(int count, int damage) {
        ItemStack tools = new ItemStack(Items.DIAMOND_PICKAXE, count);
        tools.setDamageValue(damage);
        return tools;
    }

    private static long life(ItemStack... stacks) {
        long total = 0;
        for (var stack : stacks) {
            if (!stack.isEmpty()) total += (long)stack.getMaxDamage() * stack.getCount() - stack.getDamageValue();
        }
        return total;
    }

    static void run(ServerPlayer p) {
        var inv = p.getInventory();
        var menu = p.inventoryMenu;
        inv.clearContent();
        inv.setSelectedSlot(0);
        var picks = picks(100, 0);
        inv.setSelectedItem(picks);
        int full = picks.getMaxDamage();
        picks.hurtAndBreak(100, p, EquipmentSlot.MAINHAND);
        check(inv.getSelectedItem() == picks && picks.getCount() == 100 && picks.getDamageValue() == 100
                && life(picks) == 100L * full - 100 && inv.getItem(1).isEmpty(), "100 picks share one active durability bar");
        picks.hurtAndBreak(full - 100, p, EquipmentSlot.MAINHAND);
        check(inv.getSelectedItem() == picks && picks.getCount() == 99 && picks.getDamageValue() == 0,
                "first tool breaks, next is fresh in same slot");
        picks.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
        check(picks.getCount() == 99 && picks.getDamageValue() == 1, "next tool works immediately");
        var pair = picks(2, full - 1);
        var callbacks = new AtomicInteger();
        pair.hurtAndBreak(1, p.level(), p, broken -> {
            if (!broken.isBroken() || broken.getCount() != 1 || pair.getDamageValue() != 0)
                throw new AssertionError("broken tool identity");
            callbacks.incrementAndGet();
        });
        check(callbacks.get() == 1 && pair.getCount() == 1 && !pair.isDamaged(), "one break callback, one replacement");
        pair.hurtAndBreak(full, p.level(), p, broken -> callbacks.incrementAndGet());
        check(pair.isEmpty() && callbacks.get() == 2, "last tool consumed without replacement");

        inv.add(picks(7, 0));
        check(picks.getCount() == 106 && picks.getDamageValue() == 1, "fresh pickup preserves active damage");
        inv.add(picks(2, 1));
        inv.add(picks(3, 30));
        check(inv.getItem(1).getCount() == 2 && inv.getItem(2).getCount() == 3 && picks.getCount() == 106,
                "two worn stacks never auto-merge, even with equal wear");
        var named = picks(2, 0);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("different"));
        inv.add(named);
        check(inv.getItem(3).getCount() == 2 && picks.getCount() == 106, "different name keeps tools separate");
        var mending = p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING);
        var enchanted = picks(7, 0);
        enchanted.enchant(mending, 1);
        inv.add(enchanted);
        check(inv.getItem(4).isEnchanted() && picks.getCount() == 106, "different enchantment keeps tools separate");

        inv.clearContent();
        var large = picks(Integer.MAX_VALUE, 254);
        long originalLife = life(large);
        inv.setSelectedItem(large);
        menu.clicked(36, 1, ContainerInput.PICKUP, p);
        check(large.getDamageValue() == 0 && menu.getCarried().getDamageValue() == 254
                && life(large, menu.getCarried()) == originalLife, "right split at INT_MAX moves wear only once");
        menu.clicked(36, 0, ContainerInput.PICKUP, p);
        check(menu.getCarried().isEmpty() && large.getDamageValue() == 254 && life(large) == originalLife,
                "reverse manual merge preserves total durability");
        inv.setSelectedItem(picks(3, 25));
        menu.setCarried(picks(5, 25));
        menu.clicked(36, 0, ContainerInput.PICKUP, p);
        check(inv.getSelectedItem().getCount() == 3 && menu.getCarried().getCount() == 5,
                "manual merge rejects identical damaged stacks");
        menu.setCarried(picks(5, 0));
        menu.clicked(36, 1, ContainerInput.PICKUP, p);
        check(inv.getSelectedItem().getCount() == 4 && inv.getSelectedItem().getDamageValue() == 25
                && menu.getCarried().getCount() == 4, "right-click adds a fresh spare");
        inv.setSelectedItem(picks(Integer.MAX_VALUE - 1, 0));
        menu.setCarried(picks(6, 37));
        menu.clicked(36, 0, ContainerInput.PICKUP, p);
        check(inv.getSelectedItem().getDamageValue() == 37 && inv.getSelectedItem().getCount() == Integer.MAX_VALUE
                && menu.getCarried().getCount() == 5 && !menu.getCarried().isDamaged(), "overflow remainder is pristine");

        inv.clearContent();
        menu.setCarried(picks(10, 95));
        drag(menu, p, 0, 11, 9, 10);
        check(inv.getItem(9).getDamageValue() == 95 && !inv.getItem(10).isDamaged() && !inv.getItem(11).isDamaged()
                && menu.getCarried().getCount() == 1 && !menu.getCarried().isDamaged()
                && life(inv.getItem(9), inv.getItem(10), inv.getItem(11), menu.getCarried()) == 10L * full - 95,
                "drag distributes one worn head deterministically");
        menu.setCarried(ItemStack.EMPTY);
        inv.clearContent();
        inv.setItem(9, picks(12, 55));
        var chest = ChestMenu.oneRow(1, inv);
        chest.clicked(9, 0, ContainerInput.QUICK_MOVE, p);
        check(chest.getSlot(0).getItem().getDamageValue() == 55 && !chest.getSlot(1).getItem().isDamaged()
                && inv.getItem(9).getCount() == 3 && !inv.getItem(9).isDamaged(), "shift into chest sends worn tool first");
        for (int i = 0; i < 9; i++) chest.clicked(i, 0, ContainerInput.QUICK_MOVE, p);
        check(inv.getItem(9).getCount() == 12 && life(inv.getItem(9)) == 12L * full - 55, "chest roundtrip conserves durability");

        menu.clicked(9, 40, ContainerInput.SWAP, p);
        check(inv.getItem(40).getDamageValue() == 55 && inv.getItem(40).getCount() == 12
                && inv.getItem(9).isEmpty(), "offhand takes whole tool stack with one worn head");
        // Put eleven pristine spares back in the pack for the next grid merge.
        menu.clicked(45, 0, ContainerInput.PICKUP, p);
        menu.clicked(45, 1, ContainerInput.PICKUP, p);
        menu.clicked(9, 0, ContainerInput.PICKUP, p);
        check(inv.getItem(40).getDamageValue() == 55 && inv.getItem(40).getCount() == 1
                && inv.getItem(9).getCount() == 11 && !inv.getItem(9).isDamaged(), "offhand split conserves wear");
        menu.setCarried(picks(2, 20));
        menu.clicked(50, 0, ContainerInput.PICKUP, p);
        menu.setCarried(picks(3, 0));
        menu.clicked(50, 0, ContainerInput.PICKUP, p);
        check(menu.getCarried().isEmpty() && menu.getSlot(50).getItem().getCount() == 5
                && menu.getSlot(50).getItem().getDamageValue() == 20, "crafting grid preserves wear when adding spares");
        menu.clicked(50, 0, ContainerInput.QUICK_MOVE, p);
        check(!menu.getSlot(50).hasItem() && inv.getItem(9).getCount() == 16
                && inv.getItem(9).getDamageValue() == 20 && inv.getItem(40).getDamageValue() == 55,
                "shift from crafting grid merges with pristine inventory tools");

        var anvil = new AnvilMenu(2, inv);
        anvil.setCarried(picks(10, 90));
        anvil.clicked(0, 0, ContainerInput.PICKUP, p);
        check(anvil.getSlot(0).getItem().getCount() == 1 && anvil.getSlot(0).getItem().getDamageValue() == 90
                && anvil.getCarried().getCount() == 9 && !anvil.getCarried().isDamaged(), "anvil receives only the active tool");
        anvil.getSlot(1).set(new ItemStack(Items.DIAMOND));
        check(anvil.getSlot(2).hasItem() && !anvil.getSlot(2).getItem().isDamaged(), "vanilla anvil repair preview");

        var drop = new ItemEntity(p.level(), 0, 80, 0, picks(10, 47));
        var hopper = new net.minecraft.world.SimpleContainer(5);
        HopperBlockEntity.addItem(hopper, drop);
        check(hopper.getItem(0).getDamageValue() == 47 && !hopper.getItem(1).isDamaged()
                && drop.getItem().getCount() == 5 && !drop.getItem().isDamaged(), "hopper extracts one worn head");

        inv.clearContent();
        var tool = picks(20, 40);
        tool.enchant(mending, 1);
        inv.setSelectedItem(tool);
        p.takeXpDelay = 0;
        new ExperienceOrb(p.level(), 0, 81, 0, 3).playerTouch(p);
        check(tool.getCount() == 20 && tool.getDamageValue() == 34 && inv.getItem(1).isEmpty(), "XP orb repairs only one active tool");
        p.takeXpDelay = 0;
        new ExperienceOrb(p.level(), 0, 81, 0, 30).playerTouch(p);
        check(tool.getCount() == 20 && !tool.isDamaged(), "XP repair caps at one full tool");
        tool.hurtAndBreak(full, p, EquipmentSlot.MAINHAND);
        check(tool.getCount() == 19 && tool.isEnchanted() && !tool.isDamaged(), "spares retain enchantments on break");

        var matching = picks(4, 27);
        matching.enchant(mending, 1);
        inv.add(matching);
        var taken = tool.split(1);
        check(tool.getCount() == 22 && tool.isEnchanted() && !tool.isDamaged() && taken.getDamageValue() == 27
                && taken.isEnchanted() && matching.isEmpty(), "matching enchantments retained on merge and split");

        var hoe = new ItemStack(Items.DIAMOND_HOE, 10);
        inv.setSelectedItem(hoe);
        BlockPos dirt = new BlockPos(3, 80, 2);
        p.level().setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState());
        var result = p.gameMode.useItemOn(p, p.level(), hoe, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(dirt), Direction.UP, dirt, false));
        check(result.consumesAction() && hoe.getCount() == 10 && hoe.getDamageValue() == 1 && inv.getItem(1).isEmpty(),
                "right-click hoe wears in place");
        var rods = new ItemStack(Items.CARROT_ON_A_STICK, 4);
        rods.setDamageValue(rods.getMaxDamage() - 1);
        inv.setSelectedItem(rods);
        var held = rods.hurtAndConvertOnBreak(1, Items.FISHING_ROD, p, EquipmentSlot.MAINHAND);
        check(held == rods && rods.getCount() == 3 && !rods.isDamaged() && Integration.sum(inv, Items.FISHING_ROD) == 1,
                "converted rod returned while next tool stays equipped");
        var armor = new ItemStack(Items.DIAMOND_HELMET, 4);
        armor.setDamageValue(70);
        inv.setSelectedItem(armor);
        p.gameMode.useItem(p, p.level(), armor, InteractionHand.MAIN_HAND);
        check(p.getItemBySlot(EquipmentSlot.HEAD).getDamageValue() == 70 && armor.getCount() == 3 && !armor.isDamaged(),
                "equipped helmet takes wear and leaves unused spares");

        inv.clearContent();
        for (int i = 0; i < 36; ++i) inv.setItem(i, new ItemStack(Items.STONE));
        var saved = picks(100, 99);
        saved.enchant(mending, 1);
        inv.add(saved);
        inv.setSelectedItem(picks(10, 55));
        var problems = new ProblemReporter.Collector();
        var out = TagValueOutput.createWithContext(problems, p.registryAccess());
        p.saveWithoutId(out);
        inv.clearContent();
        p.load(TagValueInput.create(problems, p.registryAccess(), out.buildResult()));
        check(problems.isEmpty() && inv.getSelectedItem().getDamageValue() == 55
                && inv.getSelectedItem().getCount() == 10 && Pack.of(inv).total() == 2 && inv.getItem(Pages.FIRST).isEnchanted()
                && life(inv.getItem(Pages.FIRST)) == 100L * full - 99, "wear survives hotbar and hidden-page save/load");

        Random rng = new Random(26303);
        for (int i = 0; i < 1000; ++i) {
            var src = picks(2 + rng.nextInt(Integer.MAX_VALUE - 2), rng.nextInt(full));
            long total = life(src);
            int count = src.getCount();
            var part = src.split(1 + rng.nextInt(count - 1));
            int moved = ToolStacks.merge(src, part, 1 + rng.nextInt(part.getCount()), Integer.MAX_VALUE);
            if (moved < 1 || life(src, part) != total || (long)src.getCount() + part.getCount() != count)
                throw new AssertionError("durability conservation trial " + i);
        }
        check(true, "1000 randomized split and partial remerge durability checks");
        inv.clearContent();
    }
}
