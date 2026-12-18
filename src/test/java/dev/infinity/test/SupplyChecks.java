package dev.infinity.test;

import static dev.infinity.test.Integration.check;
import com.mojang.authlib.GameProfile;
import dev.infinity.Pack;
import dev.infinity.Supply;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.RunningOnDifferentThreadException;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** Standalone dedicated-server side, without Fabric API, Litematica or any client classes. */
final class SupplyChecks {
    static class Link extends Connection {
        int announcements;
        final List<Supply.Update> updates = new ArrayList<>();
        Link() { super(PacketFlow.SERVERBOUND); }
        @Override public boolean isConnected() { return true; }
        @Override public void send(Packet<?> packet, io.netty.channel.ChannelFutureListener callback, boolean flush) {
            if (packet instanceof ClientboundCustomPayloadPacket p && p.payload() instanceof dev.infinity.Session.Hello)
                announcements++;
            if (packet instanceof ClientboundCustomPayloadPacket p && p.payload() instanceof Supply.Update u)
                updates.add(u);
        }
    }
    static void run(GameTestServer server) throws Exception {
        var profile = new GameProfile(UUID.randomUUID(), "CrossPage");
        var p = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        var config = new Link();
        new net.minecraft.server.network.ServerConfigurationPacketListenerImpl(server, config,
                CommonListenerCookie.createInitial(profile, false)).startConfiguration();
        check(config.announcements == 1, "server advertises menu support without Fabric API");
        var link = new Link();
        var listener = new ServerGamePacketListenerImpl(server, link, p, CommonListenerCookie.createInitial(profile, false));
        p.connection = listener;
        p.setGameMode(GameType.SURVIVAL);
        var inv = p.getInventory();
        for (int i = 0; i < 36; ++i) inv.setItem(i, new ItemStack(Items.DIRT, 73));
        inv.add(new ItemStack(Items.STONE, Integer.MAX_VALUE));
        p.inventoryMenu.broadcastChanges();
        check(link.updates.isEmpty(), "no material index without subscription");
        listener.handleCustomPayload(new ServerboundCustomPayloadPacket(Supply.Request.SUBSCRIBE));
        check(link.updates.size() == 1 && link.updates.getFirst().entries().size() == 1, "initial index on dedicated server");
        var entry = link.updates.getFirst().entries().getFirst();
        check(entry.slot() == 27 && entry.sample().getCount() == 1, "index only contains a normalized sample");
        link.updates.clear();
        for (int i = 0; i < 1000; i++) p.inventoryMenu.broadcastChanges();
        check(link.updates.isEmpty(), "1000 idle inventory broadcasts send no material packets");
        int state = p.inventoryMenu.getStateId();
        listener.handleCustomPayload(new ServerboundCustomPayloadPacket(new Supply.Request(entry.ticket(), 27, 1, state + 1)));
        check(!link.updates.getLast().accepted() && inv.getItem(1).is(Items.DIRT), "ignore obsolete menu state");
        var packet = new ServerboundCustomPayloadPacket(new Supply.Request(entry.ticket(), 27, 1, state));
        p.setGameMode(GameType.CREATIVE);
        listener.handleCustomPayload(packet);
        check(!link.updates.getLast().accepted() && inv.getItem(1).is(Items.DIRT), "no creative auto-fetch");
        p.setGameMode(GameType.SURVIVAL);
        link.updates.clear();
        var network = Thread.ofPlatform().start(() -> {
            try { listener.handleCustomPayload(packet); }
            catch (RunningOnDifferentThreadException scheduled) { /* handled by the game thread */ }
        });
        network.join();
        check(inv.getItem(1).is(Items.DIRT) && link.updates.isEmpty(), "network thread cannot mutate inventory");
        server.packetProcessor().processQueuedPackets();
        check(link.updates.size() == 2 && link.updates.getLast().accepted() && inv.getItem(1).getCount() == Integer.MAX_VALUE
                && inv.getItem(1).is(Items.STONE) && inv.getItem(43).is(Items.DIRT) && inv.getItem(43).getCount() == 73
                && Pack.of(inv).number() == 1, "main thread moves entire stack, index update precedes acknowledgement");
        listener.handleCustomPayload(packet);
        check(!link.updates.getLast().accepted() && inv.getItem(43).is(Items.DIRT), "one-time server ticket");
        var reporter = new net.minecraft.util.ProblemReporter.Collector();
        var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(reporter, p.registryAccess());
        p.saveWithoutId(out);
        inv.clearContent();
        p.load(net.minecraft.world.level.storage.TagValueInput.create(reporter, p.registryAccess(), out.buildResult()));
        check(reporter.isEmpty() && inv.getItem(1).getCount() == Integer.MAX_VALUE && inv.getItem(43).is(Items.DIRT)
                && inv.getItem(43).getCount() == 73, "both sides of swap survive save and reload");
    }
}
