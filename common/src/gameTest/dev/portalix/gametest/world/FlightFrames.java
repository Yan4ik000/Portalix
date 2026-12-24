package dev.portalix.gametest.world;

import dev.portalix.client.portal.PortalEntityPlayback;
import dev.portalix.client.portal.entity.PortalEntityClipMask;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.entity.PortalEntitySlice;
import dev.portalix.gametest.ClientChecks;
import dev.portalix.gametest.Course;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Inspect the interpolated geometry used for rendering, once per frame even with recursive views. */
public final class FlightFrames implements AutoCloseable {
  private static FlightFrames active;
  private final Course c;
  private final int id;
  private final ProjectileScene.Arc arc;
  private final boolean trident;
  private PortalEntitySlice source, replica;
  private int before, after, missing, invalid;
  private int shaftFrames, clipped;
  private boolean tailCleared;
  private Vec3 previous;
  private String firstIssue;
  private double previousTime, largestStep, heightError;
  private int skyFrames;
  private final int[] sky = new int[2];
  private int skyChange;

  FlightFrames(Course c, int id, ProjectileScene.Arc arc, boolean trident) {
    this.c = c;
    this.id = id;
    this.arc = arc;
    this.trident = trident;
    c.client(mc -> active = this);
  }

  boolean cleared() {
    return !trident || tailCleared;
  }

  public static FlightFrames current() {
    return active;
  }

  // The camera is stationary and every trajectory stays below the top quarter.
  // Compare each side to its own sky so clouds and shader packs can differ.
  public synchronized void inspectSky(int[] pixels, int width, int height) {
    for (int side = 0; side < 2; side++) {
      int total = 0, samples = 0;
      for (int y = 16; y < height / 4; y += 32) {
        for (int x = side * width / 2 + 16; x < (side + 1) * width / 2; x += 32) {
          int color = pixels[y * width + x];
          total += (color >> 16 & 255) + (color >> 8 & 255) + (color & 255);
          samples++;
        }
      }
      int brightness = total / (3 * samples);
      if (skyFrames == 0) sky[side] = brightness;
      skyChange = Math.max(skyChange, Math.abs(brightness - sky[side]));
    }
    skyFrames++;
  }

  public static void slices(Entity entity, List<PortalEntitySlice> slices) {
    var probe = active;
    if (probe == null || entity.getId() != probe.id) return;
    for (var slice : slices) {
      if (slice.portal() == null) continue;
      if (slice.replica()) probe.replica = slice;
      else probe.source = slice;
    }
  }

  public static void endFrame() {
    var probe = active;
    if (probe == null) return;
    var mc = Minecraft.getInstance();
    var entity = mc.level == null ? null : mc.level.getEntity(probe.id);
    probe.sample(entity, ClientChecks.partialTick(mc));
    probe.source = probe.replica = null;
  }

  private void sample(Entity entity, float partial) {
    boolean split = source != null && replica != null;
    boolean visible = entity != null && PortalEntityScenes.visibleThroughPortal(entity);
    boolean straddling = (arc != null || trident) && entity != null && shaft(entity, partial, split);
    if (!split || !visible) {
      // Outside the aperture vanilla draws a single, unsplit projectile.
      if (straddling || (before > 0 && after == 0) || source != null || replica != null
          || (entity != null && PortalEntityScenes.isManaged(entity))) {
        if (firstIssue == null) firstIssue = "Missing geometry at " + (entity == null ? "despawn" : entity.position());
        missing++;
      }
      return;
    }

    boolean exited = source.portal().center().equals(Arena.BACK);
    Vec3 origin = exited ? Arena.BACK : Arena.FRONT;
    Vec3 destination = exited ? Arena.FRONT : Arena.BACK;
    Vec3 point = source.anchor().subtract(origin);
    int oldInvalid = invalid;
    if (!source.portal().center().equals(origin) || !replica.portal().center().equals(destination)
        || !Double.isFinite(point.lengthSqr()) || Math.abs(point.x) > .05
        || point.distanceToSqr(replica.anchor().subtract(destination)) > 1e-8) invalid++;
    if (exited) after++;
    else {
      if (after != 0) invalid++;
      before++;
    }

    double time = entity.tickCount + (double) partial;
    if (previous != null) {
      double step = point.distanceTo(previous);
      largestStep = Math.max(largestStep, step);
      // Launch speed is .56 horizontally, with gravity on the vertical axis.
      // Account for missed ticks on slow frames without hiding within-tick jumps.
      if (point.z < previous.z - .05 || step > .8 * (time - previousTime) + .12) invalid++;
    }
    if (invalid > oldInvalid && firstIssue == null)
      firstIssue = "Previous " + previous + ", current " + point + ", projection "
          + replica.anchor().subtract(destination) + ", delta ticks " + (time - previousTime);
    previous = point;
    previousTime = time;
  }

  private boolean shaft(Entity entity, float partial, boolean split) {
    var pose = PortalEntityPlayback.pose(entity, partial);
    var pivot = pose == null
        ? new Vec3(entity.xOld, entity.yOld, entity.zOld).lerp(entity.position(), partial)
        : pose.feet();
    var position = split ? source.position(pivot) : pivot;
    boolean exited = Math.abs(position.x - Arena.OUT) < .05;
    var local = position.subtract(exited ? Arena.BACK : Arena.FRONT);
    if (arc != null)
      heightError = Math.max(heightError, Math.abs(position.y - arc.heightAt(local.z + Arena.FRONT.z)));

    // Both lanes run along +Z. Probe inside the shaft towards the head on approach,
    // then towards the tail on exit. The trident's pole ends 27 model pixels behind its pivot.
    float pitch = Mth.lerp(partial, entity.xRotO, entity.getXRot());
    var axis = Vec3.directionFromRotation(-pitch, 0);
    double tail = trident ? 27.0 / 16 : .4;
    var end = local.add(axis.scale(exited ? -tail : .18));
    if (exited && end.z >= 0) tailCleared = true;
    if (exited ? end.z >= 0 : end.z <= 0) return false;
    if (Math.abs(local.y - local.z * axis.y / axis.z) >= 1) return false;
    if (!split) return true;

    // Evaluate the point against the actual aperture planes passed to the fragment shader.
    // Matching transforms alone cannot detect an entire projected tip clipped at the rim.
    shaftFrames++;
    var portal = replica.portal();
    var mask = new PortalEntityClipMask(portal, replica.anchor(), true, replica.oval(), false);
    for (var edge : mask.aperture()) {
      if (edge.dot((float) end.dot(portal.right()), (float) end.dot(portal.up()),
          (float) end.dot(portal.normal()), 1) < -1e-5) {
        clipped++;
        break;
      }
    }
    return true;
  }

  synchronized void verify(String name) {
    c.metric(name + "Sky", Map.of("frames", skyFrames, "maxChange", skyChange));
    c.expect(skyFrames > 1 && skyChange < 64, name + " leaves the sky above the flight path unobstructed");
    if (firstIssue != null) c.metric(name + "FirstRenderIssue", firstIssue);
    c.metric(name + "Render", Map.of("entranceFrames", before, "exitFrames", after,
        "missing", missing, "invalid", invalid, "maxFrameStep", largestStep));
    if (arc != null) {
      c.metric(name + "RenderHeightError", heightError);
      c.expect(heightError < .05, name + " stays on the open-lane arc throughout the flight");
    }
    if (trident) c.expect(tailCleared, name + " tail cleared the exit");
    if (arc != null || trident) {
      c.metric(name + "ShaftFrames", shaftFrames);
      c.metric(name + "ClippedFrames", clipped);
      c.expect(shaftFrames > 0 && clipped == 0, name + " shaft remains visible through the aperture");
    }
    c.expect(before > 0 && after > 0, name + " rendered split geometry on both sides");
    c.expect(missing == 0, name + " had no missing render slices at the opening");
    c.expect(invalid == 0, name + " kept both rendered halves aligned and moving continuously");
  }

  @Override public void close() {
    c.client(mc -> active = null);
  }
}
