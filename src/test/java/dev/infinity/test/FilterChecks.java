package dev.infinity.test;

import static dev.infinity.test.Integration.*;
import static dev.infinity.PickupFilter.*;
import dev.infinity.PickupFilter;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.*;

final class FilterChecks {
    static ItemEntity touch(ServerPlayer player, ItemStack stack) {
        var drop = new ItemEntity(player.level(), 0, 81, 0, stack);
        drop.setNoPickUpDelay();
        drop.playerTouch(player);
        return drop;
    }

    static void run(ServerPlayer p) {
        var inv = p.getInventory();
        var menu = p.inventoryMenu;
        var f = PickupFilter.of(p);
        inv.clearContent();
        check(!f.blocks(Items.STONE) && !f.destroys(), "empty blacklist by default");
        var sword = new ItemStack(Items.DIAMOND_SWORD, Integer.MAX_VALUE);
        sword.setDamageValue(1300);
        sword.enchant(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING), 1);
        inv.setItem(9, sword);
        var before = sword.copy();
        var helm = new ItemStack(Items.IRON_HELMET);
        helm.setDamageValue(122);
        inv.setItem(39, helm);
        menu.clickMenuButton(p, ADD + 9);
        menu.clickMenuButton(p, ADD + 9);
        menu.clickMenuButton(p, ADD + 39);
        check(f.blocks(Items.DIAMOND_SWORD) && f.blocks(Items.IRON_HELMET)
                && ItemStack.matches(before, inv.getItem(9)) && inv.getItem(39).getDamageValue() == 122,
                "filter damaged enchanted MAX sword and equipped helmet without mutation");
        var bow = new ItemStack(Items.BOW, 1250);
        bow.setDamageValue(299);
        menu.setCarried(bow);
        menu.clickMenuButton(p, CURSOR);
        check(f.blocks(Items.BOW) && menu.getCarried() == bow && bow.getDamageValue() == 299
                && bow.getCount() == 1250, "cursor remains unchanged");
        menu.setCarried(ItemStack.EMPTY);
        var blocked = touch(p, new ItemStack(Items.DIAMOND_SWORD, 6));
        check(!blocked.isRemoved() && blocked.getItem().getCount() == 6 && sum(inv, Items.DIAMOND_SWORD) == Integer.MAX_VALUE,
                "type filter rejects pristine sword, leaves entire drop");
        menu.clickMenuButton(p, REMOVE + Item.getId(Items.DIAMOND_SWORD));
        check(!f.blocks(Items.DIAMOND_SWORD) && ItemStack.matches(sword, before), "remove duplicate type once");
        menu.clickMenuButton(p, WHITE);
        check(f.blocks(Items.STONE) && !f.blocks(Items.IRON_HELMET)
                && touch(p, new ItemStack(Items.IRON_HELMET)).isRemoved(), "whitelist allows helmet");
        inv.setItem(40, new ItemStack(Items.STONE, 77));
        check(!touch(p, new ItemStack(Items.STONE, 80)).isRemoved() && p.getOffhandItem().getCount() == 77,
                "blocked before offhand priority");
        inv.add(new ItemStack(Items.STONE, 9));
        check(p.getOffhandItem().getCount() == 86, "direct transfers bypass pickup filter");
        menu.clickMenuButton(p, DESTROY);
        var restricted = new ItemEntity(p.level(), 0, 81, 0, new ItemStack(Items.STONE, 90));
        restricted.setPickUpDelay(10);
        restricted.playerTouch(p);
        check(!restricted.isRemoved(), "destruction respects pickup delay");
        restricted.setNoPickUpDelay();
        restricted.setTarget(UUID.randomUUID());
        restricted.playerTouch(p);
        check(!restricted.isRemoved(), "destruction respects other player's ownership");
        restricted.setTarget(p.getUUID());
        restricted.playerTouch(p);
        check(restricted.isRemoved() && p.getOffhandItem().getCount() == 86, "opt-in void skips inventory");
        var report = new ProblemReporter.Collector();
        var out = TagValueOutput.createWithContext(report, p.registryAccess());
        p.saveWithoutId(out);
        var tag = out.buildResult();
        menu.clickMenuButton(p, RESET);
        check(!f.blocks(Items.STONE) && !f.blocks(Items.BOW) && !f.destroys(), "reset restores pickup");
        p.load(TagValueInput.create(report, p.registryAccess(), tag));
        check(report.isEmpty() && f.blocks(Items.STONE) && !f.blocks(Items.BOW) && f.destroys()
                && ItemStack.matches(before, inv.getItem(9)), "roundtrip type IDs, whitelist, destroy and original weapon");
        var other = new ServerPlayer(p.level().getServer(), p.level(), p.getGameProfile(), ClientInformation.createDefault());
        check(!of(other).blocks(Items.STONE), "per-player settings are independent");
        other.connection = p.connection;
        other.restoreFrom(p, false);
        check(of(other).blocks(Items.STONE) && of(other).destroys(), "filter survives respawn without keepInventory");
        menu.clickMenuButton(p, REMOVE + Item.getId(Items.BOW));
        check(!f.destroys() && of(other).destroys(), "expanding destruction scope disarms and copies do not alias");
        menu.clickMenuButton(p, RESET);
        menu.clickMenuButton(p, WHITE);
        menu.clickMenuButton(p, DESTROY);
        check(!f.destroys() && !touch(p, new ItemStack(Items.STONE)).isRemoved(), "empty whitelist cannot void");
        menu.clickMenuButton(p, RESET);
        menu.clickMenuButton(p, ADD + 40);
        p.setGameMode(GameType.CREATIVE);
        check(touch(p, new ItemStack(Items.STONE)).isRemoved() && !menu.clickMenuButton(p, RESET),
                "creative bypasses survival filter");
        p.setGameMode(GameType.ADVENTURE);
        check(!touch(p, new ItemStack(Items.STONE)).isRemoved(), "adventure applies filter");
        p.setGameMode(GameType.SURVIVAL);
        menu.clickMenuButton(p, RESET);
        inv.clearContent();
        for (int i = 1; i <= LIMIT + 1; ++i) {
            Item item = Item.byId(i);
            inv.setItem(0, new ItemStack(item));
            menu.clickMenuButton(p, ADD);
            if (f.blocks(item) != (i <= LIMIT)) throw new AssertionError("limit " + i);
        }
        check(!menu.clickMenuButton(p, ADD + 41) && !menu.clickMenuButton(p, Integer.MAX_VALUE),
                "180 entries and invalid edit ids");
        menu.clickMenuButton(p, RESET);
        inv.clearContent();
    }
}
