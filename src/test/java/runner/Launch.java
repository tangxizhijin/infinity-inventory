package runner;

import java.nio.file.Path;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;

/** Run the test code in the actual transformed game class loader. */
public final class Launch {
    public static void main(String[] args) {
        try {
            boolean client = args.length > 0 && args[0].equals("client");
            Knot knot = new Knot(client ? EnvType.CLIENT : EnvType.SERVER);
            ClassLoader loader = knot.init(new String[0]);
            knot.addToClassPath(Path.of("tests").toAbsolutePath());
            if (client) {
                for (String cls : new String[] {"net.minecraft.client.gui.screens.inventory.InventoryScreen",
                        "net.minecraft.client.gui.screens.inventory.StonecutterScreen",
                        "net.minecraft.world.inventory.StonecutterMenu$1",
                        "net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen",
                        "net.minecraft.client.multiplayer.ClientPacketListener",
                        "net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket",
                        "net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket",
                        "net.minecraft.client.gui.GuiGraphicsExtractor", "net.minecraft.world.inventory.InventoryMenu",
                        "net.minecraft.world.entity.player.Inventory", "net.minecraft.server.network.ServerGamePacketListenerImpl",
                        "net.minecraft.world.entity.player.Player", "net.minecraft.world.item.ItemStack",
                        "net.minecraft.world.item.PotionItem", "net.minecraft.world.item.MinecartItem"}) {
                    Class.forName(cls, false, loader);
                    System.out.println("Transformed " + cls);
                }
            } else {
                Class.forName("dev.infinity.test.Integration", true, loader).getMethod("run").invoke(null);
            }
            System.out.println("PASS " + (client ? "client mixins" : "server integration"));
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }
}
