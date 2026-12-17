package dev.infinity;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/** One server recipe lookup, one assembly, one debit per occupied cell.
 * No client-provided count or result is trusted. */
public final class BatchCraft {
    private BatchCraft() {}

    public static void run(AbstractCraftingMenu menu, ServerPlayer player) {
        Slot result = menu.getResultSlot();
        if (!result.hasItem() || !result.mayPickup(player) || !menu.stillValid(player)) return;
        List<Slot> cells = menu.getInputGridSlots();
        CraftingContainer grid = (CraftingContainer)cells.getFirst().container;
        CraftingInput input = grid.asCraftInput();
        var level = player.level();
        if (input.isEmpty()) return;
        var match = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        if (match.isEmpty()) return;
        var holder = match.get();
        var recipe = holder.value();
        ItemStack output = recipe.assemble(input);
        if (output.isEmpty() || !output.isItemEnabled(level.enabledFeatures())
                || !ItemStack.matches(output, result.getItem())
                || !((ResultContainer)result.container).setRecipeUsed(player, holder)) return;

        int batches = Integer.MAX_VALUE;
        for (Slot cell : cells) {
            if (cell.hasItem()) batches = Math.min(batches, cell.getItem().getCount());
        }
        var remains = recipe.getRemainingItems(input);
        if (remains.size() != input.size()) return;
        long made = (long) batches * output.getCount();
        // Preserve vanilla crafting hooks and unlocks. Statistics use signed ints.
        output.onCraftedBy(player, (int)Math.min(Integer.MAX_VALUE, made));
        ((ResultContainer)result.container).awardUsedRecipes(player, grid.getItems());
        Inventory inv = player.getInventory();
        credit(inv, output, made);
        for (int i = 0; i < remains.size(); ++i) {
            ItemStack back = remains.get(i);
            if (!back.isEmpty()) credit(inv, back, (long)batches * back.getCount());
        }
        // TransientCraftingContainer.removeItem triggers a recipe lookup per cell.
        // Mutate the counts in place and notify it once after the whole batch.
        for (int i = 0; i < grid.getContainerSize(); ++i) {
            ItemStack ingredient = grid.getItem(i);
            if (ingredient.isEmpty()) continue;
            if (ingredient.getCount() == batches) grid.removeItemNoUpdate(i);
            else ingredient.shrink(batches);
        }
        result.container.clearContent();
        menu.slotsChanged(grid);
        inv.setChanged();
    }

    private static void credit(Inventory inv, ItemStack template, long count) {
        // Bound by the number of output stacks, never by the number of crafts.
        for (long left = count; left > 0; left -= Integer.MAX_VALUE) {
            inv.add(template.copyWithCount((int)Math.min(left, Integer.MAX_VALUE)));
        }
    }
}
