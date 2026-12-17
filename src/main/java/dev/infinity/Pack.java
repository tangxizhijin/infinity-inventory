package dev.infinity;

import net.minecraft.world.entity.player.Inventory;

public interface Pack {
    Pages infinity$pages();

    static Pages of(Inventory inventory) {
        return ((Pack) inventory).infinity$pages();
    }
}
