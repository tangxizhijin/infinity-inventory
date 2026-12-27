package dev.infinity;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;

/** Keep vanilla recipe selection, slot numbers, menu packets and close handling. */
public final class PocketCutter extends StonecutterMenu {
    public static final int OPEN = 7103;
    public static final Component TITLE = Component.translatable("infinity_inventory.stonecutter");
    private final Player owner;

    public interface Input {
        void infinity$activate();
        boolean infinity$portable();
    }

    public static void bind(StonecutterMenu menu) {
        ((Input)menu.container).infinity$activate();
    }

    public static boolean active(StonecutterMenu menu) {
        return ((Input)menu.container).infinity$portable();
    }

    private PocketCutter(int id, Inventory inventory) {
        // Non-null access is needed for vanilla to return the input on close.
        super(id, inventory, ContainerLevelAccess.create(inventory.player.level(), inventory.player.blockPosition()));
        owner = inventory.player;
        bind(this);
    }

    public static boolean open(ServerPlayer player) {
        return player.openMenu(new SimpleMenuProvider((id, inv, p) -> new PocketCutter(id, inv), TITLE)).isPresent();
    }

    @Override public boolean stillValid(Player player) {
        return player == owner && player.isAlive() && !player.isSpectator();
    }

    @Override public void removed(Player player) {
        // The client has already left this window. Keep its remote slot snapshot
        // unchanged so transferState into inventoryMenu sends the refunds there.
        suppressRemoteUpdates();
        try {
            super.removed(player);
        } finally {
            resumeRemoteUpdates();
        }
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) {
        if (slot != RESULT_SLOT) return super.quickMoveStack(player, slot);
        if (player instanceof ServerPlayer server && player.containerMenu == this && stillValid(player)) batch(server);
        return ItemStack.EMPTY;
    }

    private void batch(ServerPlayer player) {
        var level = player.level();
        var input = getSlot(INPUT_SLOT).getItem();
        var result = getSlot(RESULT_SLOT);
        int selected = getSelectedRecipeIndex();
        if (input.isEmpty() || selected < 0 || !result.hasItem() || !result.mayPickup(player)) return;

        // Recheck the current recipe table, including after a data pack reload.
        var recipes = level.recipeAccess().stonecutterRecipes().selectByInput(input);
        if (selected >= recipes.size()) return;
        var holder = recipes.entries().get(selected).recipe().recipe().orElse(null);
        var preview = (ResultContainer)result.container;
        var single = new SingleRecipeInput(input);
        if (holder == null || !holder.equals(preview.getRecipeUsed()) || !holder.value().matches(single, level)) return;
        var output = holder.value().assemble(single);
        if (output.isEmpty() || !output.isItemEnabled(level.enabledFeatures())
                || !ItemStack.matches(output, result.getItem())) return;

        long made = (long)input.getCount() * output.getCount();
        ItemStack used = getSlot(INPUT_SLOT).remove(input.getCount());
        preview.awardUsedRecipes(player, List.of(used));
        output.onCraftedBy(player, (int)Math.min(Integer.MAX_VALUE, made));
        BatchCraft.credit(player.getInventory(), output, made);
        player.getInventory().setChanged();
        level.playSound(null, player.blockPosition(), SoundEvents.UI_STONECUTTER_TAKE_RESULT,
                SoundSource.BLOCKS, 1.0f, 1.0f);
        broadcastChanges();
    }
}
