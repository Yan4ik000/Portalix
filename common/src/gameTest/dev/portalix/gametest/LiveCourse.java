package dev.portalix.gametest;

import dev.portalix.client.PortalixClient;
import dev.portalix.item.ModItems;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.item.PotatOS;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.gametest.movement.TraversalPixels;
import dev.portalix.gametest.world.CarryBlockPixels;
import dev.portalix.gametest.world.FlightFrames;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class LiveCourse implements Course {
  private final Minecraft client;
  private final MinecraftServer server;
  private final UUID playerId;
  private final Path output;
  private final PortalGunVariant gun;
  private final boolean potatos;
  private final ArrayList<String> checks = new ArrayList<>();
  private final ArrayList<String> failures = new ArrayList<>();
  private final Map<String,Object> metrics = new LinkedHashMap<>();
  private final AtomicReference<CompletableFuture<BufferedImage>> photo = new AtomicReference<>();
  private volatile FrameTimings timings;
  private volatile GameRecording video;
  private volatile long tick;
  private volatile String label = "";
  private Set<String> buttons = Set.of();
  private Motion motion;
  private int backgroundFrames;
  private int unexpectedLimit = -1;

  LiveCourse(Minecraft client, MinecraftServer server, UUID playerId, Path output,
             String gun, Map<String,Object> result) {
    this.client = client;
    this.server = server;
    this.playerId = playerId;
    this.output = output;
    potatos = gun.equals("potato");
    this.gun = potatos ? PortalGunVariant.STANDARD : PortalGunVariant.valueOf(gun.toUpperCase(Locale.ROOT));
    result.put("checks", checks);
    result.put("metrics", metrics);
  }

  @Override public Path output() { return output; }
  @Override public PortalGunVariant variant() { return gun; }

  @Override public void client(Consumer<Minecraft> action) {
    readClient(mc -> { action.accept(mc); return null; });
  }

  @Override public <T> T readClient(Function<Minecraft,T> action) {
    if (client.isSameThread()) return action.apply(client);
    if (server != null && server.isSameThread()) throw new IllegalStateException("Server cannot wait on client");
    return CompletableFuture.supplyAsync(() -> action.apply(client), client).orTimeout(60, TimeUnit.SECONDS).join();
  }

  @Override public void server(Consumer<ServerPlayer> action) {
    readServer(p -> { action.accept(p); return null; });
  }

  @Override public <T> T readServer(Function<ServerPlayer,T> action) {
    if (server == null) throw new IllegalStateException("This scene requires an integrated server");
    if (server.isSameThread()) return action.apply(server.getPlayerList().getPlayer(playerId));
    if (client.isSameThread()) throw new IllegalStateException("Client cannot wait on server");
    return CompletableFuture.supplyAsync(() -> action.apply(server.getPlayerList().getPlayer(playerId)), server)
        .orTimeout(60, TimeUnit.SECONDS).join();
  }

  synchronized void advance() {
    tick++;
    notifyAll();
  }

  @Override public synchronized void ticks(int count) {
    if (client.isSameThread() || server != null && server.isSameThread())
      throw new IllegalStateException("Cannot wait on a game thread");
    long end = tick + count;
    while (tick < end) {
      long previous = tick;
      try {
        wait(30000);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException(e);
      }
      if (previous == tick) throw new AssertionError("Client stopped ticking at " + tick + " during " + label);
    }
  }

  @Override public void await(String condition, int timeoutTicks, BooleanSupplier predicate) {
    long start = tick;
    while (!predicate.getAsBoolean()) {
      if (tick - start >= timeoutTicks)
        throw new AssertionError(condition + " timed out after " + (tick - start) + " ticks during " + label);
      ticks(1);
    }
    checks.add(condition);
  }

  @Override public void check(boolean ok, String description) {
    if (!ok) throw new AssertionError(description + " during " + label + " at tick " + tick);
    checks.add(description);
  }

  @Override public void expect(boolean ok, String description) {
    if (ok) checks.add(description);
    else failures.add(description + " during " + label + " at tick " + tick);
  }

  void verifyObservations() {
    if (!failures.isEmpty()) throw new AssertionError(String.join("\n", failures));
  }

  @Override public void metric(String name, Object value) { metrics.put(name, value); }

  @Override public void label(String text) {
    label = text;
    System.out.println("[Portalix] " + text);
    client(mc -> ClientAdapter.message(mc, text));
  }

  @Override public void teleport(double x, double y, double z, float yaw, float pitch) {
    server(p -> {
      p.setDeltaMovement(Vec3.ZERO);
      p.connection.teleport(x, y, z, yaw, pitch);
    });
    await("Arrived at " + x + ", " + y + ", " + z, 120, () ->
        readClient(mc -> mc.player.position().distanceToSqr(x, y, z) < .36));
  }

  @Override public void aim(Vec3 target, int count) {
    Vec3 d = target.subtract(readClient(mc -> mc.player.getEyePosition()));
    look((float) Math.toDegrees(Math.atan2(-d.x, d.z)),
        (float) Math.toDegrees(Math.atan2(-d.y, d.horizontalDistance())), count);
  }

  @Override public void look(float yaw, float pitch, int count) {
    var start = readClient(mc -> new Pose(mc.player.getYRot(), mc.player.getXRot()));
    double turn = Mth.wrapDegrees(yaw - start.yaw());
    double tilt = Math.clamp(pitch, -90, 90) - start.pitch();
    motion(Math.max(1, count), t -> {
      double progress = t * t * (3 - 2 * t);
      return new Pose(start.yaw() + turn * progress, start.pitch() + tilt * progress);
    });
  }

  private record Motion(long start, int duration, DoubleFunction<Pose> path, int viewDelay) {
    Motion(long start, int duration, DoubleFunction<Pose> path) {
      // Only a camera following scripted feet needs to wait for vanilla position interpolation.
      this(start, duration, path, path.apply(0).feet() == null ? 0 : 1);
    }

    Pose at(double tick) {
      return path.apply(Math.clamp((tick - start) / duration, 0, 1));
    }
  }

  // Movement packets follow physics ticks. Render the same curve between them, including
  // unwrapped angles, so a full revolution needs no turn commands at intermediate headings.
  void beforeTick() {
    applyInput();
    if (motion == null) return;
    var pose = motion.at(tick + 1);
    var target = pose.feet();
    if (target == null) {
      // Steering must use the tick's heading even if no frame was drawn since the last tick.
      face(pose);
    } else {
      var p = client.player;
      p.setDeltaMovement(target.x - p.getX(), p.getDeltaMovement().y, target.z - p.getZ());
    }
  }

  void beforeFrame() {
    if (motion == null) return;
    face(motion.at(tick - motion.viewDelay + (double) ClientChecks.partialTick(client)));
  }

  private void face(Pose pose) {
    var p = client.player;
    p.setYRot(p.yRotO = (float) pose.yaw());
    p.setXRot(p.xRotO = (float) pose.pitch());
    p.setYHeadRot(p.getYRot());
  }

  @Override public void motion(int duration, DoubleFunction<Pose> path, Runnable observe) {
    client(mc -> motion = new Motion(tick, duration, path));
    try {
      observe.run();
      await("Completed continuous camera path", duration + 5,
          () -> readClient(mc -> tick >= motion.start + duration + motion.viewDelay));
    } finally {
      client(mc -> {
        beforeFrame();
        motion = null;
      });
    }
  }

  @Override public void equip(PortalGunVariant variant) {
    client(mc -> ClientAdapter.selectFirst(mc.player));
    UUID id = readServer(p -> {
      ClientAdapter.selectFirst(p);
      ItemStack stack = new ItemStack(ModItems.gun(variant));
      if (potatos) PotatOS.attach(stack);
      UUID identity = PortalGunIdentity.ensure(stack);
      p.getInventory().setItem(0, stack);
      p.inventoryMenu.broadcastChanges();
      return identity;
    });
    await("Equipped " + variant, 100,
        () -> readClient(mc -> id.equals(PortalGunIdentity.get(mc.player.getMainHandItem()))));
    await("Gun ready", 80, () -> readClient(mc -> id.equals(PortalGunIdentity.get(PortalixClient.displayedGun()))
        && !PortalixClient.localAnimation().isDrawing() && !PortalixClient.localAnimation().isHolstering()));
  }

  @Override public void command(GunCommand command) {
    client(mc -> PortalixClient.input().firePressed(command));
  }

  @Override public void keys(String... pressed) {
    var keys = Set.of(pressed);
    if (!Set.of("forward","back","left","right","shift","jump","sprint","attack","use").containsAll(keys))
      throw new IllegalArgumentException(keys.toString());
    client(mc -> { buttons = keys; applyInput(); });
  }

  void applyInput() {
    var o = client.options;
    o.keyUp.setDown(buttons.contains("forward"));
    o.keyDown.setDown(buttons.contains("back"));
    o.keyLeft.setDown(buttons.contains("left"));
    o.keyRight.setDown(buttons.contains("right"));
    o.keyShift.setDown(buttons.contains("shift"));
    o.keyJump.setDown(buttons.contains("jump"));
    o.keySprint.setDown(buttons.contains("sprint"));
    o.keyAttack.setDown(buttons.contains("attack"));
    o.keyUse.setDown(buttons.contains("use"));
  }

  @Override public BufferedImage frame() {
    var next = new CompletableFuture<BufferedImage>();
    if (!photo.compareAndSet(null, next)) throw new IllegalStateException("Capture already requested");
    return next.orTimeout(15, TimeUnit.SECONDS).join();
  }

  void rendered() {
    if (!client.isWindowActive()) backgroundFrames++;
    int effective = ClientChecks.fpsLimit(client);
    if (effective != client.options.framerateLimit().get()) unexpectedLimit = effective;
    long now = System.nanoTime();
    var current = timings;
    if (current != null) current.sample(now, client.getGpuUtilization());
    var recording = video;
    var frame = recording == null ? null : recording.request(now);
    var capture = photo.getAndSet(null);
    var crossing = TraversalPixels.request();
    var carried = CarryBlockPixels.current();
    if (frame == null && capture == null && crossing == null && carried == null) return;
    var flight = FlightFrames.current();
    ClientAdapter.capture(client, image -> {
      try (image) {
        int w = image.getWidth(), h = image.getHeight();
        if (w != 1824 || h != 1026) throw new IllegalStateException("Unexpected frame " + w + "x" + h);
        int[] pixels = ClientAdapter.pixels(image);
        if (flight != null) flight.inspectSky(pixels, w, h);
        if (frame != null) frame.complete(pixels);
        if (crossing != null) crossing.inspect(pixels);
        if (carried != null) carried.inspect(pixels);
        if (capture != null) {
          BufferedImage result = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
          result.setRGB(0, 0, w, h, pixels, 0, w);
          capture.complete(result);
        }
      }
    });
  }

  void verifyFrameLimit() {
    client(mc -> {
      metric("backgroundFrames", backgroundFrames);
      check(unexpectedLimit == -1, "Frame limiter stayed at the configured value"
          + (unexpectedLimit == -1 ? "" : ", observed " + unexpectedLimit));
    });
  }

  @Override public void save(String name, BufferedImage image) {
    try {
      if (!ImageIO.write(image, "png", output.resolve(name + ".png").toFile()))
        throw new IOException("Missing PNG writer");
    } catch (IOException e) { throw new UncheckedIOException(e); }
  }

  @Override public void startTiming(String name) {
    if (timings != null) throw new IllegalStateException("Already measuring a phase");
    boolean benchmark = "benchmark".equals(System.getProperty("portalix.gameTests"));
    if (!benchmark) video = new GameRecording(output, name);
    timings = new FrameTimings(output, name, benchmark);
  }

  @Override public void mark(String phase) {
    var current = timings;
    if (current == null) throw new IllegalStateException("No active timing");
    current.mark(phase);
  }

  @Override public void stopTiming() {
    var current = timings;
    timings = null;
    if (current == null) return;
    try (var recording = video) {
      video = null;
      current.close();
    }
    catch (IOException e) { throw new UncheckedIOException(e); }
  }
}
