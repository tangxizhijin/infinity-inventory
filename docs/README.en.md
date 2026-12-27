# Infinity Inventory for Minecraft Java 26.3

[Download 2.2](https://github.com/tangxizhijin/infinity-inventory/releases/tag/v2.2.0%2B26.3) · [Source](https://github.com/tangxizhijin/infinity-inventory/tree/26.3) · [中文说明](../README.md)

Player inventory slots, the hotbar and the built-in 3×3 grid hold up to **2,147,483,647 items per slot**. New pages add 27 slots as needed. Chests and placed crafting tables keep their vanilla limits.

## Installation

Back up the world. Use Java 25, Fabric Loader 0.20.1 or later, and Minecraft Java 26.3. Download the JAR from the release assets, remove older copies, and put the JAR in the instance's `mods` folder. For multiplayer with expanded inventories, update the server and all clients to 2.2. The inventory itself does not require Fabric API.

Do not load the old `inventorymod` alongside this mod. The 26.3 Beta 4 save format is supported. Earlier Inventory Mod pages are not migrated. **Removing this mod with hidden pages or oversized stacks can cause item loss.** Move the items into vanilla-sized container stacks before removal, or restore your backup.

## Joining servers

Keep the same client JAR installed. Each new connection checks for server support during configuration. Single-player and 2.2 servers enable the extended inventory. On servers without Infinity Inventory, the client uses the vanilla 2×2 grid, stack limits, dragging and Shift-click behavior. It sends no cross-page requests.

Beta 4 and older servers lack the configuration message. If the client expects 46 slots and receives 51, it disconnects before applying that inventory update. Update both sides to 2.2. Proxies must forward `infinity_inventory:menus_v1` during configuration.

## Portable stonecutter and offhand

Click the stonecutter below the recipe book. Select a recipe and click the output once, or Shift-click to process the entire input stack. Click the crafting table to return. Unused input goes back into your inventory. Placed stonecutters retain vanilla limits.

Press F to swap full stacks. To refill your offhand first, keep at least one matching item there. Reduce the offhand stack to its vanilla limit before downgrading to Beta 5 or earlier.

## Pickup filter

Click the hopper at the lower right of your character preview. Click an inventory item to add its type or a listed icon to remove it. The blacklist skips listed types. The whitelist accepts only listed types. Up to 180 types are saved per player. Damage, enchantments and container contents do not affect matching. **Destroy mode permanently deletes rejected drops, including contents.** It is off by default and requires confirmation. Inspired by [FiltPick](https://github.com/APeng215/FiltPick).

## Controls

- Open the survival inventory and scroll over the middle three rows or click the arrows beside the page number. The hotbar, offhand, equipment and crafting grid stay in place.
- With a container open, scroll down or up over the three player inventory rows or click the page arrows. The container, hotbar and carried stack stay in place. Shift-clicking items into a full inventory can add a page immediately. Closing the container keeps your selected page. Custom layouts may lack the standard three rows.
- Hover over a stack to see the exact count. Only the first tool in a stack wears out. Splitting a stack moves the worn tool with the portion taken.
- Left-click a crafting result once for one craft. Shift-click to batch craft using the smallest occupied input stack. Use single crafts for modded recipes with variable outputs or unusual ingredient costs.

## Building from schematics

Both Easy Place modes in Litematica 0.29.2 and Litematica Printer 3.2.3 can fetch matching stacks from other pages. Tested with MaLiLib 0.30.3 and Fabric API 0.169.4+26.3. These optional mods run on the client.

The server swaps a full stack into an eligible hotbar slot without changing your active page. The displaced item moves to the source slot. Keep a slot available in Litematica's `pickBlockableSlots`. Exact item components must match. The first cross-page swap waits for server confirmation. If you aim elsewhere before confirmation, Easy Place cancels the old placement.

Testing used a headless client and a local Minecraft game test server. Remote multiplayer and manual GUI play remain unverified.

## Building

Run `java Build.java test` on the 26.3 branch with JDK 25. On Windows x64, `java Build.java test compat` also runs the schematic tests with and without Printer. The JAR is written to `build/`. See [build details](BUILD.md).

Based on [Inventory Mod](https://github.com/NotAHero04/inventory-mod). Released under the [MIT license](../LICENSE).
