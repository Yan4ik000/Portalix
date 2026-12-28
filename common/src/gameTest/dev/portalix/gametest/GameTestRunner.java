package dev.portalix.gametest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.GuiAccess;
import dev.portalix.compat.minecraft.InventoryAccess;
import dev.portalix.platform.ModPresence;
import dev.portalix.gametest.gun.GunScenes;
import dev.portalix.gametest.movement.MovementScenes;
import dev.portalix.gametest.movement.Portals;
import dev.portalix.gametest.world.SyncScene;
import dev.portalix.gametest.world.WorldScenes;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public final class GameTestRunner {
  private static boolean created;
  private static boolean started;
  private static final long START = System.nanoTime();
  private static final long LOAD_TIMEOUT_NANOS = 300_000_000_000L; // 5 minutes
  static final int DEFAULT_WIDTH = 1824;
  static final int DEFAULT_HEIGHT = 1026;
  private static volatile LiveCourse active;
  private static final List<String> selection = List.of(System.getProperty("portalix.gameTests").split(","));
  private static final Path output = Path.of(System.getProperty("portalix.output"));
  private static final boolean dedicated = "paper".equals(System.getProperty("portalix.server"));

  private GameTestRunner() {}

  public static void beforeTick(Minecraft client) {
    var course = active;
    if (course != null) course.beforeTick();
  }

  public static void beforeFrame() {
    var course = active;
    if (course != null) course.beforeFrame();
  }

  public static void rendered() {
    var course = active;
    if (course != null) course.rendered();
  }

  public static void afterTick(Minecraft mc) {
    var course = active;
    if (course != null) course.advance();
    if (started) return;
    if (System.nanoTime() - START > LOAD_TIMEOUT_NANOS) {
      throw new IllegalStateException("Timed out loading test world at " + GuiAccess.screen(mc));
    }
    if (!mc.isGameLoadFinished() || !ClientAdapter.ready(mc)) return;
    if (dedicated && GuiAccess.screen(mc) instanceof DisconnectedScreen screen) {
      System.err.println("[Portalix] Could not join test server: " + screen.getNarrationMessage().getString());
      mc.stop();
      return;
    }
    if (!dedicated && !created && GuiAccess.screen(mc) instanceof TitleScreen) {
      created = true;
      mc.getWindow().setWindowed(DEFAULT_WIDTH, DEFAULT_HEIGHT);
      mc.executeIfPossible(() -> GameTestWorld.create(mc, selection.contains("benchmark")));
    } else if ((dedicated || created) && mc.player != null && GuiAccess.screen(mc) == null) {
      started = true;
      UUID id = mc.player.getUUID();
      var server = mc.getSingleplayerServer();
      if (dedicated != (server == null)) throw new IllegalStateException("Unexpected test server");
      Thread worker = new Thread(() -> run(mc, server, id), "Portalix game tests");
      worker.setDaemon(true);
      worker.start();
    }
  }

  private static void run(Minecraft mc, MinecraftServer server, UUID playerId) {
    var gson = new GsonBuilder().setPrettyPrinting().create();
    Map<String, JsonElement> results = null;
    String key = null;
    Map<String, Object> result = null;
    try {
      results = loadResults();
      for (String name : selection) {
        boolean variants = List.of("model", "beam", "shader").contains(name);
        for (String gun : (variants ? System.getProperty("portalix.guns") : "standard").split(",")) {
          if (!name.matches("[a-z0-9]+") || !gun.matches("[a-z]+")) throw new IllegalArgumentException("Invalid test or gun");
          Path directory = output.resolve(variants ? name + "/" + gun : name);
          Files.createDirectories(directory);
          key = name + "/" + gun;
          result = new LinkedHashMap<>();
          result.put("scene", name);
          result.put("gun", gun);
          result.put("status", "running");
          result.put("updatedAt", Instant.now().toString());
          results.put(key, gson.toJsonTree(result));
          report(gson, results);
          var c = new LiveCourse(mc, server, playerId, directory, gun, result);
          System.out.println("[Portalix] Starting " + key);
          if (name.equals("sync")) {
            sync(c, mc, server, playerId, result);
          } else {
            execute(c, name, result, () -> {
              switch (name) {
                case "connection", "model", "animation", "beam", "shader", "water", "audio" -> GunScenes.run(name, c);
                case "carry", "projectiles", "interaction", "bump", "support" -> WorldScenes.run(name, c);
                default -> MovementScenes.run(name, c);
              }
            });
          }
          results.put(key, gson.toJsonTree(result));
          report(gson, results);
        }
      }
    } catch (Exception | AssertionError | LinkageError failure) {
      failure.printStackTrace();
      if (results != null && result != null && "running".equals(result.get("status"))) {
        result.put("status", "failed");
        result.put("error", stackTrace(failure));
        results.put(key, gson.toJsonTree(result));
        try {
          report(gson, results);
        } catch (IOException writeFailure) {
          writeFailure.printStackTrace();
        }
      }
    } finally {
      mc.execute(mc::stop);
    }
  }

  private static void execute(LiveCourse c, String name, Map<String,Object> result, Runnable scene) {
    active = c;
    try {
      try {
        prepare(c, name);
        scene.run();
        c.verifyFrameLimit();
        c.verifyObservations();
      } finally {
        c.keys();
        c.stopTiming();
      }
      result.put("status", "passed");
    } catch (Exception | AssertionError | LinkageError failure) {
      result.put("status", "failed");
      result.put("error", stackTrace(failure));
      failure.printStackTrace();
      try { c.photo("failure"); }
      catch (Exception | AssertionError capture) { failure.addSuppressed(capture); }
    } finally {
      active = null;
    }
  }

  private static String stackTrace(Throwable failure) {
    var trace = new StringWriter();
    failure.printStackTrace(new PrintWriter(trace));
    return trace.toString();
  }

  private static void sync(LiveCourse parent, Minecraft mc, MinecraftServer server, UUID playerId,
                           Map<String,Object> result) throws IOException {
    var failures = new ArrayList<String>();
    for (int latency : new int[]{250, 500}) {
      for (String scene : List.of("traversal", "carry")) {
        String id = "delay-" + latency + "/" + scene;
        var run = new LinkedHashMap<String,Object>();
        parent.metric(id, run);
        var directory = Files.createDirectories(parent.output().resolve(id));
        var c = new LiveCourse(mc, server, playerId, directory, "standard", run);
        execute(c, scene, run, () -> SyncScene.run(c, scene, latency));
        if (!"passed".equals(run.get("status"))) failures.add(id);
      }
    }
    result.put("status", failures.isEmpty() ? "passed" : "failed");
    if (!failures.isEmpty()) result.put("error", "Failed synchronization runs: " + failures);
  }

  private static Map<String, JsonElement> loadResults() throws IOException {
    var existing = new LinkedHashMap<String, JsonElement>();
    Path path = output.resolve("results.json");
    if (!Files.exists(path)) return existing;
    JsonElement root = JsonParser.parseString(Files.readString(path));
    if (!root.isJsonArray()) throw new IllegalStateException("Expected JSON array in " + path);
    for (JsonElement element : root.getAsJsonArray()) {
      var object = element.getAsJsonObject();
      existing.put(object.get("scene").getAsString() + "/" + object.get("gun").getAsString(), element);
    }
    return existing;
  }

  private static void report(Gson gson, Map<String, JsonElement> results) throws IOException {
    var array = new JsonArray();
    results.values().forEach(array::add);
    Files.writeString(output.resolve("results.json"), gson.toJson(array));
  }

  private static void prepare(LiveCourse c, String name) {
    boolean benchmark = name.equals("benchmark");
    boolean night = name.equals("beam") || name.equals("shader");
    c.client(mc -> {
      if (mc.player.isDeadOrDying()) mc.player.respawn();
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      mc.options.fov().set(name.equals("distance") ? 95 : 90);
      // Carry checks the jukebox timer. A record stream can finish loading after the block is gone.
      mc.options.getSoundSourceOptionInstance(SoundSource.RECORDS).set(name.equals("carry") ? 0.0 : 1.0);
      c.metric("fov", mc.options.fov().get());
      if (GuiAccess.screen(mc) != null) GuiAccess.setScreen(mc, null);
    });
    c.await("Player alive", 100, () -> c.readClient(mc -> mc.player != null && mc.player.isAlive()));
    if (!dedicated) prepareWorld(c, benchmark, night);
    checkClient(c, name, benchmark);
  }

  private static void prepareWorld(LiveCourse c, boolean benchmark, boolean night) {
    c.server(p -> {
      var server = p.level().getServer();
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
          night ? "time set midnight" : "time set day");
      p.stopRiding();
      // The benchmark runs alone in a fresh world. Leave the registry cold until placement.
      if (!benchmark) Portals.registry().clearAll();
      p.setGameMode(GameType.CREATIVE);
      p.setHealth(p.getMaxHealth());
      p.clearFire();
      p.getInventory().clearContent();
      p.inventoryMenu.broadcastChanges();
      if (!benchmark) {
        for (var block : BlockPos.betweenClosed(-2, 30, -2, 2, 30, 2))
          p.level().setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
      }
    });
    if (!benchmark) c.teleport(.5, 31, .5, 0, 0);
  }

  private static void checkClient(LiveCourse c, String name, boolean benchmark) {
    String renderer = System.getProperty("portalix.renderer");
    c.client(mc -> {
      String backend = ClientAdapter.backend().toLowerCase(Locale.ROOT);
      c.metric("backend", backend);
      c.metric("renderer", renderer);
      boolean oit = ClientChecks.oit(mc);
      c.metric("oit", oit);
      c.metric("minecraft", System.getProperty("portalix.mc"));
      c.metric("loader", System.getProperty("portalix.loader"));
      int limit = benchmark ? 260 : 120;
      c.metric("fpsLimit", benchmark ? "unlimited" : "120");
      c.check(mc.options.framerateLimit().get() == limit && ClientChecks.fpsLimit(mc) == limit
          && !mc.options.enableVsync().get(), "Configured frame limit without VSync");
      c.check(backend.contains(System.getProperty("portalix.backend")), "Graphics API " + backend);
      String requestedOit = System.getProperty("portalix.oit");
      if (requestedOit != null) {
        c.check(oit == requestedOit.equals("on"), "Requested OIT " + requestedOit + ", active " + oit);
      }
      c.check(ModPresence.INSTANCE.isLoaded("sodium") == !renderer.equals("vanilla"), "Sodium profile");
      c.check(IrisShaders.active() == renderer.equals("iris"), "Shader profile");
      c.check(!mc.options.fullscreen().get() && mc.getWindow().getWidth() == 1824
          && mc.getWindow().getHeight() == 1026, "Windowed 1824 x 1026");
      int slot = InventoryAccess.selectedSlot(mc.player);
      ClientInput.scrollAndPressEscape(mc);
      c.check(InventoryAccess.selectedSlot(mc.player) == slot && GuiAccess.screen(mc) == null,
          "Mouse wheel and Escape ignored by the test client");
      c.check(mc.options.languageCode.equals("en_us") && mc.options.tutorialStep.getName().equals("none"),
          "English client without tutorials");
      c.check(mc.options.getSoundSourceVolume(SoundSource.MUSIC) == 0 &&
          Math.abs(mc.options.getSoundSourceVolume(SoundSource.MASTER) - .2f) < .001, "Music off, master 20%");
    });
  }
}
