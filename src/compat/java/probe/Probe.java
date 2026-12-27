package probe;

import com.mojang.authlib.GameProfile;
import dev.infinity.*;
import dev.infinity.client.ClientPick;
import fi.dy.masa.litematica.util.EasyPlaceUtils;
import fi.dy.masa.litematica.util.InventoryUtils;
import fi.dy.masa.litematica.world.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.multiplayer.*;
import net.minecraft.client.player.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.common.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.*;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.sounds.*;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.phys.*;

/**
 * Isolated client with a minimal non-rendering world and captured packet queues. The server uses
 * real Minecraft chunks. Placement assertions check the server block, the inventory sum, the page
 * number and the number of use-item requests.
 */
@SuppressWarnings("deprecation")
public class Probe {
  static ServerPlayer sp;
  static GameTestServer server;
  static Shell mc;
  static ClientLevel level;
  static WorldSchematic schematic;
  static LocalPlayer cp;
  static List<Packet<?>> received = new ArrayList<>();
  static int swaps, uses, fetches;
  static boolean legacy;
  static ServerboundCustomPayloadPacket lastRequest;

  static <T> T shell(Class<T> c) throws Exception {
    var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    f.setAccessible(true);
    return c.cast(((sun.misc.Unsafe) f.get(null)).allocateInstance(c));
  }

  static void set(Class<?> c, Object o, String k, Object v) throws Exception {
    Field f = c.getDeclaredField(k);
    f.setAccessible(true);
    f.set(o, v);
  }

  static class Shell extends Minecraft {
    DebugScreenOverlay overlay;

    private Shell() {
      super(null);
    }

    public Entity getCameraEntity() {
      return player;
    }

    public DebugScreenOverlay getDebugOverlay() {
      return overlay;
    }
  }

  static class World extends ClientLevel {
    final Map<BlockPos, BlockState> blocks = new HashMap<>();

    World(ClientPacketListener listener) {
      super(
          listener,
          new ClientLevelData(Difficulty.PEACEFUL, false, true),
          Level.OVERWORLD,
          server.overworld().dimensionTypeRegistration(),
          4,
          4,
          null,
          false,
          0L,
          63);
    }

    public BlockState getBlockState(BlockPos p) {
      return blocks.getOrDefault(p, Blocks.AIR.defaultBlockState());
    }

    public boolean setBlock(BlockPos p, BlockState s, int flags, int count) {
      blocks.put(p.immutable(), s);
      return true;
    }

    public void playSeededSound(
        Entity a,
        double b,
        double c,
        double d,
        Holder<SoundEvent> e,
        SoundSource f,
        float g,
        float h,
        long i) {}

    public void playLocalSound(
        double a, double b, double c, SoundEvent d, SoundSource e, float f, float g, boolean h) {}
  }

  static int packets;

  static <P> P wire(
      net.minecraft.network.codec.StreamCodec<
              ? super net.minecraft.network.RegistryFriendlyByteBuf, P>
          codec,
      P p) {
    var buf =
        new net.minecraft.network.RegistryFriendlyByteBuf(
            io.netty.buffer.Unpooled.buffer(), server.registryAccess());
    try {
      codec.encode(buf, p);
      P decoded = codec.decode(buf);
      if (buf.readableBytes() != 0) throw new AssertionError("packet bytes left");
      packets++;
      return decoded;
    } finally {
      buf.release();
    }
  }

  static class Out extends Connection {
    Out() {
      super(PacketFlow.CLIENTBOUND);
    }

    public void send(Packet<?> p) {
      if (p instanceof ServerboundCustomPayloadPacket q
          && q.payload() instanceof Supply.Request req) {
        var packet = wire(ServerboundCustomPayloadPacket.STREAM_CODEC, q);
        if (req.ticket() != 0) {
          fetches++;
          lastRequest = packet;
        }
        sp.connection.handleCustomPayload(packet);
      }
      if (p instanceof ServerboundContainerClickPacket q) {
        swaps++;
        sp.connection.handleContainerClick(wire(ServerboundContainerClickPacket.STREAM_CODEC, q));
      }
      if (p instanceof ServerboundContainerButtonClickPacket q)
        sp.connection.handleContainerButtonClick(
            wire(ServerboundContainerButtonClickPacket.STREAM_CODEC, q));
      if (p instanceof ServerboundSetCarriedItemPacket q)
        sp.connection.handleSetCarriedItem(wire(ServerboundSetCarriedItemPacket.STREAM_CODEC, q));
      if (p instanceof ServerboundUseItemOnPacket q) {
        uses++;
        sp.connection.handleUseItemOn(wire(ServerboundUseItemOnPacket.STREAM_CODEC, q));
      }
      if (p instanceof ServerboundUseItemPacket q)
        sp.connection.handleUseItem(wire(ServerboundUseItemPacket.STREAM_CODEC, q));
    }
  }

  static class Back extends Connection {
    Back() {
      super(PacketFlow.SERVERBOUND);
    }

    public void send(Packet<?> p) {
      received.add(p);
    }

    public void send(Packet<?> p, io.netty.channel.ChannelFutureListener listener) {
      received.add(p);
    }

    public void send(Packet<?> p, io.netty.channel.ChannelFutureListener listener, boolean now) {
      received.add(p);
    }
  }

  public static void run(boolean printer) throws Exception {
    if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("litematica_printer")
        != printer) throw new AssertionError("Unexpected printer status");
    SharedConstants.tryDetectVersion();
    mc = shell(Shell.class);
    set(
        Minecraft.class,
        mc,
        "packetProcessor",
        new net.minecraft.network.PacketProcessor(Thread.currentThread()));
    set(Minecraft.class, mc, "gameThread", Thread.currentThread());
    set(Minecraft.class, null, "instance", mc);
    set(Minecraft.class, mc, "gameDirectory", new java.io.File("."));
    Bootstrap.bootStrap();
    net.fabricmc.loader.impl.game.minecraft.Hooks.startClient(
        new java.io.File(".").getAbsoluteFile(), mc);
    net.minecraft.core.registries.BuiltInRegistries.bootStrap();
    Class.forName("net.fabricmc.fabric.impl.registry.sync.trackers.vanilla.BlockInitTracker")
        .getMethod("postFreeze")
        .invoke(null);
    CreativeModeTabs.validate();
    Bootstrap.validate();
    var storage = LevelStorageSource.createDefault(Path.of("worlds"));
    var access = storage.createAccess("probe-" + UUID.randomUUID());
    server =
        GameTestServer.create(
            Thread.currentThread(),
            access,
            ServerPacksSource.createPackRepository(access),
            Optional.empty(),
            false,
            1);
    var init = GameTestServer.class.getDeclaredMethod("initServer");
    init.setAccessible(true);
    init.invoke(server);
    var profile = new GameProfile(UUID.randomUUID(), "ProbeTester");
    sp = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
    sp.connection =
        new ServerGamePacketListenerImpl(
            server,
            new Back(),
            sp,
            net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
    sp.setGameMode(GameType.SURVIVAL);
    sp.initInventoryMenu();
    sp.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
    System.out.println("server ready " + sp.connection.hasClientLoaded() + " " + received.size());
    mc.overlay = shell(DebugScreenOverlay.class);
    var cookie =
        new CommonListenerCookie(
            null,
            profile,
            null,
            server.registryAccess(),
            server.overworld().enabledFeatures(),
            null,
            null,
            null,
            Map.of(),
            null,
            Map.of(),
            null,
            Map.of(),
            false);
    set(Minecraft.class, mc, "gui", shell(net.minecraft.client.gui.Gui.class));
    var listener = MenuChecks.connect(cookie);
    mc.gameMode = new MultiPlayerGameMode(mc, listener);
    mc.level = level = new World(listener);
    set(ClientPacketListener.class, listener, "level", level);
    cp =
        mc.player =
            new LocalPlayer(
                mc,
                level,
                listener,
                new StatsCounter(),
                new ClientRecipeBook(),
                Input.EMPTY,
                false,
                null,
                new ItemActivation());
    mc.gameMode.setLocalMode(GameType.SURVIVAL, null);
    System.out.println("client ready " + cp.getInventory().getContainerSize());
    InventoryUtils.setPickBlockableSlots(
        fi.dy.masa.litematica.config.Configs.Generic.PICK_BLOCKABLE_SLOTS.getStringValue());
    schematic = SchematicWorldHandler.createSchematicWorld(null);
    set(SchematicWorldHandler.class, SchematicWorldHandler.INSTANCE, "world", schematic);
    schematic.getChunkSource().loadChunk(0, 0);
    System.out.println("schematic ready");
    ClientPick.connect(listener);
    sync();
    MenuChecks.containers();
    test(printer);
    server.close();
  }

  static void sync() {
    sp.inventoryMenu.broadcastChanges();
    var batch = List.copyOf(received);
    received.clear();
    for (var p : batch) {
      if (p instanceof ClientboundCustomPayloadPacket packet
          && packet.payload() instanceof Supply.Update) {
        var q = wire(ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC, packet);
        cp.connection.handleCustomPayload(q);
      }
      if (p instanceof ClientboundContainerSetContentPacket packet && packet.containerId() == 0) {
        var q = wire(ClientboundContainerSetContentPacket.STREAM_CODEC, packet);
        cp.inventoryMenu.initializeContents(q.stateId(), q.items(), q.carriedItem());
      }
      if (p instanceof ClientboundContainerSetDataPacket packet && packet.getContainerId() == 0) {
        var q = wire(ClientboundContainerSetDataPacket.STREAM_CODEC, packet);
        cp.inventoryMenu.setData(q.getId(), q.getValue());
      }
      if (p instanceof ClientboundContainerSetSlotPacket packet && packet.getContainerId() == 0) {
        var q = wire(ClientboundContainerSetSlotPacket.STREAM_CODEC, packet);
        cp.inventoryMenu.setItem(q.getSlot(), q.getStateId(), q.getItem());
      }
    }
    var s = Pack.of(sp.getInventory());
    var c = Pack.of(cp.getInventory());
    if (s.number() != c.number() || s.total() != c.total() || c.hiddenSize() != 0)
      throw new AssertionError(
          "sync " + s.number() + "/" + s.total() + " " + c.number() + "/" + c.total());
    if (!ItemStack.matches(cp.getOffhandItem(), sp.getOffhandItem())) throw new AssertionError("sync offhand");
    for (int i = 0; i < 36; i++)
      if (!ItemStack.matches(cp.getInventory().getItem(i), sp.getInventory().getItem(i)))
        throw new AssertionError("sync slot " + i);
  }

  static void turn(int n) {
    for (int i = 0; i < 7 && Pack.of(cp.getInventory()).number() != n; i++) {
      mc.gameMode.handleInventoryButtonClick(
          0, Pack.of(cp.getInventory()).number() < n ? Pages.NEXT : Pages.PREV);
      sync();
    }
    sp.connection.handleContainerClose(
        wire(ServerboundContainerClosePacket.STREAM_CODEC, new ServerboundContainerClosePacket(0)));
    sync();
    if (Pack.of(cp.getInventory()).number() != n) throw new AssertionError("page " + n);
  }

  static long total(Item it) {
    long sum = 0;
    var inv = sp.getInventory();
    for (int i = 0; i < inv.getContainerSize(); i++)
      if (inv.getItem(i).is(it)) sum += inv.getItem(i).getCount();
    return sum;
  }

  static int cases;

  static void one(boolean print, int src, int dst, int count, int slot, boolean full)
      throws Exception {
    var inv = sp.getInventory();
    inv.clearContent();
    for (int i = 0; i < 91; i++) inv.add(new ItemStack(Items.COBBLESTONE, Integer.MAX_VALUE));
    for (int i = 0; i < inv.getContainerSize(); i++)
      if (inv.getItem(i).is(Items.COBBLESTONE))
        inv.setItem(i, new ItemStack(Items.COBBLESTONE, 1000));
    if (!full) inv.setItem(2, ItemStack.EMPTY);
    int idx = src == 0 ? slot : src == 1 ? slot : 43 + 27 * (src - 2) + slot - 9;
    inv.setItem(idx, new ItemStack(Items.STONE, count));
    sp.inventoryMenu.broadcastFullState();
    sync();
    turn(dst);
    attempt(print, src, dst, count, slot, full);
  }

  static void flow(boolean print) throws Exception {
    var inv = sp.getInventory();
    inv.clearContent();
    for (int i = 0; i < 63; i++) inv.add(new ItemStack(Items.COBBLESTONE, Integer.MAX_VALUE));
    inv.add(new ItemStack(Items.STONE, 8192));
    if (!inv.getItem(70).is(Items.STONE)) throw new AssertionError("did not expand automatically");
    inv.setItem(43, new ItemStack(Items.STONE, 2));
    sp.inventoryMenu.broadcastFullState();
    sync();
    turn(2);
    System.out.println("START flow print=" + print);
    attempt(print, 2, 2, 8194, 9, true);
    if (sp.getMainHandItem().getCount() != 1) throw new AssertionError("last item");
    attempt(print, 0, 2, 8193, inv.getSelectedSlot(), true);
    if (!sp.getMainHandItem().isEmpty()) throw new AssertionError("should be empty");
    attempt(print, 3, 2, 8192, 9, true);
    turn(3);
    attempt(print, 0, 3, 8191, inv.getSelectedSlot(), false);
    turn(1);
    attempt(print, 0, 1, 8190, inv.getSelectedSlot(), true);
    if (sp.getMainHandItem().getCount() != 8189) throw new AssertionError("hotbar");
    System.out.println("END flow print=" + print);
  }

  static void attempt(boolean print, int src, int dst, int count, int slot, boolean full)
      throws Exception {
    if (Pack.of(cp.getInventory()).number() != dst) throw new AssertionError("unexpected page");
    long before = total(Items.STONE), other = total(Items.COBBLESTONE);
    if (before != count) throw new AssertionError("setup");
    BlockPos pos = new BlockPos(2 + cases % 11, 81 + cases / 11 * 5, 7);
    if (cases > 0)
      schematic.setBlock(
          new BlockPos(2 + (cases - 1) % 11, 81 + (cases - 1) / 11 * 5, 7),
          Blocks.AIR.defaultBlockState(),
          3);
    cases++;
    sp.setPos(pos.getX() + .5, pos.getY() - 1, 4.5);
    cp.setPos(sp.position());
    cp.setYRot(0);
    cp.setXRot(0);
    cp.setOldPosAndRot();
    for (var world : List.of(level, server.overworld())) {
      world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
      world.setBlock(pos.below(), Blocks.BEDROCK.defaultBlockState(), 3);
      world.setBlock(pos.south(), Blocks.BEDROCK.defaultBlockState(), 3);
    }
    schematic.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
    if (!schematic.getBlockState(pos).is(Blocks.STONE)) throw new AssertionError("schematic");
    int found = cp.getInventory().findSlotMatchingItem(new ItemStack(Items.STONE));
    swaps = uses = fetches = 0;
    Object result;
    if (print) {
      var printer = new me.aleksilassila.litematica.printer.Printer(mc, cp);
      result = printer.onGameTick();
      if (ClientPick.waiting()) {
        for (int i = 0; i < 20; i++) {
          printer.onGameTick();
          printer.actionHandler.onGameTick();
        }
        if (uses != 0 || fetches != 1) throw new AssertionError("printer in-flight");
        sync();
        result = printer.onGameTick();
      }
      for (int i = 0; i < 100 && !printer.actionHandler.acceptsActions(); i++)
        printer.actionHandler.onGameTick();
    } else {
      result = easy();
      if (ClientPick.waiting()) {
        for (int i = 0; i < 20; i++) easy();
        if (uses != 0 || fetches != 1) throw new AssertionError("easy in-flight");
        sync();
      }
    }
    boolean placed = sp.level().getBlockState(pos).is(Blocks.STONE);
    long used = before - total(Items.STONE);
    if (fetches != (found == -1 ? 1 : 0) || uses != 1 || Pack.of(sp.getInventory()).number() != dst)
      throw new AssertionError("wrong fetch count or page");
    if (fetches == 1) {
      sp.connection.handleCustomPayload(lastRequest);
      if (total(Items.STONE) != before - 1 || !sp.getMainHandItem().is(Items.STONE))
        throw new AssertionError("replayed packet");
    }
    System.out.println(
        "fetches=" + fetches + " version=" + (print ? "Printer" : legacy ? "legacy" : "rewrite"));
    System.out.printf(
        "CASE %s src=%d current=%d count=%d full=%s slot=%d found=%d result=%s swaps=%d uses=%d"
            + " placed=%s debit=%d otherDelta=%d client=%s server=%s%n",
        print ? "Printer" : "Easy",
        src,
        dst,
        count,
        full,
        slot,
        found,
        result,
        swaps,
        uses,
        placed,
        used,
        other - total(Items.COBBLESTONE),
        cp.getMainHandItem(),
        sp.getMainHandItem());
    if (!placed
        || used != 1
        || other != total(Items.COBBLESTONE)
        || !cp.inventoryMenu.getCarried().isEmpty()
        || !sp.inventoryMenu.getCarried().isEmpty()) throw new AssertionError("mismatch");
    sync();
  }

  static boolean easy() {
    return legacy
        ? fi.dy.masa.litematica.util.WorldUtils.handleEasyPlace(mc)
        : EasyPlaceUtils.handleEasyPlaceWithMessage();
  }

  static void require(boolean value, String name) {
    if (!value) throw new AssertionError(name);
    System.out.println("GUARD " + name);
  }

  static void guards() throws Exception {
    var inv = sp.getInventory();
    inv.clearContent();
    // The first stone stack enters page 12 via the normal inventory insertion path.
    for (int i = 0; i < 36 + 10 * 27; i++)
      inv.add(new ItemStack(Items.COBBLESTONE, Integer.MAX_VALUE));
    inv.add(new ItemStack(Items.STONE, 1024));
    var tool = new ItemStack(Items.DIAMOND_PICKAXE, 9);
    tool.setDamageValue(83);
    inv.setItem(0, tool);
    inv.setItem(1, new ItemStack(Items.DIRT, 88888));
    sp.inventoryMenu.broadcastFullState();
    sync();
    var stone = new ItemStack(Items.STONE);
    int hidden = 43 + 10 * 27;
    require(
        Pack.of(cp.getInventory()).total() == 12 && ClientPick.available(cp, stone),
        "12 pages, chunked index and auto expansion");
    InventoryUtils.setPickBlockableSlots("1");
    require(
        !ClientPick.available(cp, stone) && !ClientPick.beforeEasy(stone, BlockPos.ZERO, () -> {}),
        "protected worn tool left alone");
    InventoryUtils.setPickBlockableSlots("2");
    var named = stone.copy();
    named.set(
        net.minecraft.core.component.DataComponents.CUSTOM_NAME,
        net.minecraft.network.chat.Component.literal("named stone"));
    require(!ClientPick.available(cp, named), "component mismatch refused");
    inv.setItem(hidden, named);
    sync();
    require(
        !ClientPick.available(cp, stone) && ClientPick.available(cp, named),
        "changed components update hidden index");
    inv.setItem(hidden, new ItemStack(Items.STONE, 1024));
    sync();
    cp.inventoryMenu.setCarried(stone.copy());
    require(!ClientPick.available(cp, stone), "occupied cursor blocks auto swap");
    cp.inventoryMenu.setCarried(ItemStack.EMPTY);
    // The client has not seen this server-side replacement yet.
    inv.setItem(hidden, new ItemStack(Items.GRAVEL, 432));
    int[] replays = {0};
    ClientPick.beforeEasy(stone, BlockPos.ZERO, () -> replays[0]++);
    sync();
    require(
        replays[0] == 0
            && !ClientPick.waiting()
            && !ClientPick.available(cp, stone)
            && inv.getItem(1).is(Items.DIRT)
            && inv.getItem(hidden).is(Items.GRAVEL),
        "stale offer rejected and corrected");
    inv.setItem(hidden, new ItemStack(Items.STONE, 1024));
    sync();
    // Keep the same ray until a real request is sent; turn before feeding the acknowledgement back.
    legacy = false;
    fi.dy.masa.litematica.config.Configs.Generic.EASY_PLACE_POST_REWRITE.setBooleanValue(true);
    BlockPos pos = new BlockPos(6, 150, 7);
    for (int x = 6; x <= 7; x++) {
      BlockPos at = new BlockPos(x, 150, 7);
      schematic.setBlock(at, Blocks.STONE.defaultBlockState(), 3);
      for (var world : List.of(level, server.overworld())) {
        world.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
        world.setBlock(at.below(), Blocks.BEDROCK.defaultBlockState(), 3);
        world.setBlock(at.south(), Blocks.BEDROCK.defaultBlockState(), 3);
      }
    }
    sp.setPos(6.5, 149, 4.5);
    cp.setPos(sp.position());
    cp.setXRot(0);
    cp.setYRot(0);
    cp.setOldPosAndRot();
    uses = fetches = 0;
    easy();
    require(
        fetches == 1 && uses == 0 && ClientPick.waiting(), "defer until server acknowledgement");
    cp.setYRot(-18.43f);
    cp.setOldPosAndRot();
    sync();
    require(
        uses == 0
            && total(Items.STONE) == 1024
            && sp.level().getBlockState(pos).isAir()
            && sp.level().getBlockState(pos.east()).isAir(),
        "changed crosshair cancels replay");
    require(
        inv.getItem(1).is(Items.STONE)
            && inv.getItem(hidden).is(Items.DIRT)
            && inv.getItem(hidden).getCount() == 88888
            && inv.getItem(0) == tool
            && tool.getDamageValue() == 83
            && ClientPick.available(cp, new ItemStack(Items.DIRT)),
        "allowed hotbar slot and displaced stack indexed");
    var old = (Supply.Request) lastRequest.payload();
    var reused = new Supply.Request(old.ticket(), old.slot(), 1, sp.inventoryMenu.getStateId());
    sp.connection.handleCustomPayload(
        wire(
            ServerboundCustomPayloadPacket.STREAM_CODEC,
            new ServerboundCustomPayloadPacket(reused)));
    sync();
    require(
        inv.getItem(1).is(Items.STONE) && inv.getItem(hidden).is(Items.DIRT),
        "reused ticket rejected even with fresh state");
    ClientPick.beforeEasy(new ItemStack(Items.DIRT), BlockPos.ZERO, () -> replays[0]++);
    sync();
    require(
        replays[0] == 1
            && inv.getItem(1).getCount() == 88888
            && inv.getItem(hidden).getCount() == 1024,
        "fetch previously displaced stack");
    // The server rejects an otherwise well-formed request while a chest is open.
    sp.containerMenu = net.minecraft.world.inventory.ChestMenu.oneRow(8, inv);
    ClientPick.beforeEasy(stone, BlockPos.ZERO, () -> replays[0]++);
    sync();
    sp.containerMenu = sp.inventoryMenu;
    require(
        replays[0] == 1 && !ClientPick.waiting() && inv.getItem(1).is(Items.DIRT),
        "open server chest rejects request");
    var valid = (Supply.Request) lastRequest.payload();
    for (int slot : new int[] {-1, 9, 36, 45}) {
      var bad =
          new Supply.Request(valid.ticket(), valid.slot(), slot, sp.inventoryMenu.getStateId());
      sp.connection.handleCustomPayload(
          wire(
              ServerboundCustomPayloadPacket.STREAM_CODEC,
              new ServerboundCustomPayloadPacket(bad)));
      sync();
    }
    require(
        inv.getItem(hidden).is(Items.STONE) && total(Items.STONE) == 1024,
        "invalid destination indices rejected");
    long dirt = total(Items.DIRT);
    for (int i = 0; i < 100; i++) {
      var want = new ItemStack(i % 2 == 0 ? Items.STONE : Items.DIRT);
      if (!ClientPick.beforeEasy(want, BlockPos.ZERO, () -> replays[0]++))
        throw new AssertionError("alternating request " + i);
      sync();
      if (!inv.getItem(1).is(want.getItem())
          || total(Items.STONE) != 1024
          || total(Items.DIRT) != dirt) throw new AssertionError("alternation " + i);
    }
    require(
        replays[0] == 101 && Pack.of(inv).number() == 1,
        "100 repeated alternating swaps conserve both stacks and active page");
    inv.removeItem(hidden, 1024);
    sync();
    require(!ClientPick.available(cp, stone), "exhausted hidden material disappears from index");
    inv.clearContent();
    sync();
    ClientPick.disconnect(cp.connection);
    require(
        !ClientPick.waiting() && !ClientPick.available(cp, new ItemStack(Items.COBBLESTONE)),
        "clear and disconnect release the index");
  }

  static void test(boolean printer) throws Exception {
    if (printer)
      me.aleksilassila.litematica.printer.config.Configs.PRINT_MODE.setBooleanValue(true);
    fi.dy.masa.litematica.config.Configs.Generic.EASY_PLACE_MODE.setBooleanValue(true);
    for (int mode = 0; mode < (printer ? 3 : 2); mode++) {
      boolean print = mode == 2;
      legacy = mode == 1;
      fi.dy.masa.litematica.config.Configs.Generic.EASY_PLACE_POST_REWRITE.setBooleanValue(!legacy);
      one(print, 1, 1, 64, 13, false);
      one(print, 2, 1, 8192, 9, false);
      one(print, 2, 2, 8192, 9, false);
      one(print, 3, 1, Integer.MAX_VALUE, 35, true);
      one(print, 3, 2, Integer.MAX_VALUE, 35, true);
      one(print, 3, 3, Integer.MAX_VALUE, 35, true);
      one(print, 4, 1, 1000000, 9, false);
      one(print, 4, 4, 1000000, 9, false);
      one(print, 1, 3, 127, 22, true);
      one(print, 0, 3, 9000, 6, true);
      flow(print);
    }
    guards();
    System.out.println("VALIDATED " + cases + " packets=" + packets);
  }
}
