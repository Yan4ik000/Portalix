package dev.portalix.test.client;

import static dev.portalix.test.client.ClientAssertions.check;

import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.portal.traversal.EntityPortalState;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

public final class PortalFallingViewCase {
  public static final double VERTICAL_FOV = 2.1;
  private static final double FALL_SPEED = 3.9200038;

  interface Fixture extends AutoCloseable {
    default Optional<PortalSystemFixture.Arrangement> prepareFallingView() { return Optional.empty(); }
  }

  public interface Zoom {
    void portalix$zoomForFallingView(boolean active);
  }

  private final Minecraft client;
  private final ScenarioFrames frames;
  private final PortalSystemFixture fixture;
  private final Vec3 terminal;
  private final double separation;
  private final int previousRadius;
  private final long originalCrossing;
  private final Zoom zoom;
  private CompletableFuture<Void> release;
  private boolean falling;
  private int checkedFrames, foregroundFrames;
  private long firstFrame, lastFrame;
  private double maxLeak;
  private int maxHelmetRed;
  private int minimumWidth = Integer.MAX_VALUE, maximumWidth;

  PortalFallingViewCase(Minecraft client, ScenarioFrames frames, PortalSystemFixture fixture,
                        PortalSystemFixture.Arrangement scene) {
    this.client = client;
    this.frames = frames;
    this.fixture = fixture;
    separation = scene.exit().center().y - scene.entrance().center().y;
    terminal = scene.imagePoint(scene.imagePoint(scene.entrance().center()));
    previousRadius = client.options.renderDistance().get();
    originalCrossing = EntityPortalState.of(client.player).crossingSequence();
    zoom = (Zoom) MinecraftRenderAccess.camera(client);
    zoom.portalix$zoomForFallingView(true);
    client.options.renderDistance().set(24);
  }

  void checkCamera(FrameCapture.Frame frame) {
    check(Math.abs(frame.cameraPitch() - 89.99377) < .001 && Math.abs(frame.cameraYaw() - 3.024389) < .001,
        "Expected the downward fall camera pose");
    float focalLength = ((float[]) frame.metadata().get("worldProjectionColumnMajor"))[5];
    double fov = Math.toDegrees(2 * Math.atan(1 / focalLength));
    check(Math.abs(fov - VERTICAL_FOV) < .01, "Incorrect falling view projection: " + fov);
  }

  boolean tick() {
    if (release == null) {
      frames.setTerrainCheck(() -> {
        long crossing = EntityPortalState.of(client.player).crossingSequence();
        return frame -> {
          if (crossing > originalCrossing) checkFrame(frame);
        };
      });
      release = client.getSingleplayerServer().submit(() -> fixture.startFloorFall(FALL_SPEED));
    }
    if (!release.isDone() || client.player.getAbilities().flying) return false;
    release.join();
    if (!falling) {
      client.player.setDeltaMovement(0, -FALL_SPEED, 0);
      falling = true;
    }
    return EntityPortalState.of(client.player).crossingSequence() >= originalCrossing + 7 && frames.pause();
  }

  private void checkFrame(FrameCapture.Frame frame) {
    if (checkedFrames == 0) firstFrame = frame.id();
    else check(frame.id() == lastFrame + 1, "Missing a presented frame during the repeated fall");
    lastFrame = frame.id();
    checkedFrames++;
    var aperture = frame.project(new AABB(terminal.add(-.5, 0, -1), terminal.add(.5, 0, 1))).orElseThrow();
    minimumWidth = Math.min(minimumWidth, aperture.width());
    maximumWidth = Math.max(maximumWidth, aperture.width());
    checkHelmet(frame);

    // Sample the lower arc away from the head, independently on both sides and at the centre.
    var band = frame.project(new AABB(terminal.add(-.17, 0, -.79), terminal.add(.17, 0, -.61))).orElseThrow();
    var inverse = frame.inverseCameraTransform();
    var eye = frame.cameraPosition();
    var ray = new Vector4f();
    var samples = new int[3];
    var leaks = new int[3];
    for (int y = band.y(); y < band.y() + band.height(); y++) {
      for (int x = band.x(); x < band.x() + band.width(); x++) {
        PortalSceneAssertions.pixelRay(frame, inverse, x, y, ray);
        double distance = (terminal.y - eye.y) / ray.y;
        double dz = eye.z - terminal.z + distance * ray.z;
        if (dz < -.78 || dz > -.62) continue;
        double dx = eye.x - terminal.x + distance * ray.x;
        int column = (int) Math.round(dx / .12);
        if (Math.abs(column) > 1 || Math.abs(dx - column * .12) > .044) continue;
        samples[column + 1]++;
        int rgb = frame.pixel(x, y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        if (r > 30 && r > 1.8 * g && r > 1.8 * b) leaks[column + 1]++;
      }
    }
    for (int i = 0; i < samples.length; i++) {
      check(samples[i] >= 3, "The terminal rim is too small to resolve");
      double leak = (double) leaks[i] / samples[i];
      maxLeak = Math.max(maxLeak, leak);
      check(leak < .30, "The backing block covered " + leaks[i] + "/" + samples[i]
          + " pixels of terminal rim sector " + i + " at camera Y=" + eye.y + ", frame " + frame.id());
    }
  }

  private void checkHelmet(FrameCapture.Frame frame) {
    // The top of the player's helmet in the first recursive image is one portal spacing below the eye.
    var eye = frame.cameraPosition().add(0, -separation, 0);
    var region = frame.project(new AABB(eye.add(.08, .2, .26), eye.add(.17, .2, .39))).orElseThrow();
    int[] red = new int[region.area()], green = new int[region.area()], blue = new int[region.area()];
    int i = 0;
    for (int y = region.y(); y < region.y() + region.height(); y++) {
      for (int x = region.x(); x < region.x() + region.width(); x++) {
        int pixel = frame.pixel(x, y);
        red[i] = pixel >> 16 & 255;
        green[i] = pixel >> 8 & 255;
        blue[i++] = pixel & 255;
      }
    }
    Arrays.sort(red);
    Arrays.sort(green);
    Arrays.sort(blue);
    int middle = region.area() / 2;
    if (green[middle] >= 150 && blue[middle] >= 145 && green[middle] - red[middle] >= 35) {
      foregroundFrames++;
      maxHelmetRed = Math.max(maxHelmetRed, red[middle]);
      check(red[middle] <= 60, "Red backing blended through the cyan helmet, RGB " + red[middle]
          + "/" + green[middle] + "/" + blue[middle] + " in frame " + frame.id());
    }
  }

  Map<String, Object> report() {
    check(checkedFrames >= 32 && foregroundFrames >= checkedFrames / 3,
        "The camera did not retain the foreground helmet during the fall: " + foregroundFrames + "/" + checkedFrames);
    return Map.of("case", "repeating-floor-vertical", "crossings", EntityPortalState.of(client.player).crossingSequence() - originalCrossing,
        "presentedFrames", checkedFrames, "firstFrame", firstFrame, "lastFrame", lastFrame, "foregroundFrames", foregroundFrames,
        "maxHelmetRed", maxHelmetRed, "maxBackingFraction", maxLeak, "minimumThumbnailWidth", minimumWidth, "maximumThumbnailWidth", maximumWidth);
  }

  void close() {
    frames.setTerrainCheck(null);
    zoom.portalix$zoomForFallingView(false);
    client.options.renderDistance().set(previousRadius);
  }
}
