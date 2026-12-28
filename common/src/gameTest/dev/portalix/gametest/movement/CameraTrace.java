package dev.portalix.gametest.movement;

import dev.portalix.client.compat.minecraft.MinecraftCamera;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.entity.PortalEntitySlice;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.portal.PortalLink;
import dev.portalix.gametest.Course;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Collect on the render thread, including frames between client ticks. */
public final class CameraTrace implements AutoCloseable {
  private static CameraTrace active;
  private final Course c;
  private final PortalLink link;
  private final Set<PortalLink> replicaViews = new HashSet<>();
  private int frames, replicas, originals, missingSlices, misalignedSlices, nearPlaneFrames;
  private boolean sawReplica, sawOriginal;
  private int remoteFrames;
  private int invalid;
  private Vec3 last;
  private Quaternionf previous;
  private long previousTick;
  private double largestMove, largestTurn;
  private float lowestUp = 1, lastUp, lastForward;

  CameraTrace(Course course, PortalLink link) {
    this.c = course;
    this.link = link;
    course.client(mc -> active = this);
  }

  public static void slices(List<PortalEntitySlice> slices) {
    if (active == null) return;
    PortalEntitySlice source = null, projected = null;
    for (var slice : slices) {
      if (slice.portal() == null) continue;
      if (slice.replica()) projected = slice;
      else source = slice;
    }
    active.sawOriginal |= source != null;
    active.sawReplica |= projected != null;
    if (projected != null && active.link.exit().endpoint().equals(projected.portal())) {
      var view = PortalSceneManager.path();
      if (view.size() == 1) active.replicaViews.add(view.getFirst());
    }
    if (source != null && projected != null) {
      var route = active.link;
      if (!route.entrance().endpoint().equals(source.portal())) route = route.inverse();
      if (!route.exit().endpoint().equals(projected.portal())
          || route.transform().point(source.anchor()).distanceToSqr(projected.anchor()) > 1e-8)
        active.misalignedSlices++;
    }
  }

  public static void frame() {
    if (active != null) active.sample();
  }

  private void sample() {
    var mc = Minecraft.getInstance();
    if (mc.player == null) return;
    frames++;
    if (sawReplica) replicas++;
    if (sawOriginal) originals++;
    var pos = MinecraftCamera.position(mc);
    TraversalPixels.distance(Math.abs(pos.z - Stage.Z));
    var entry = link.entrance().endpoint().center();
    var exit = link.exit().endpoint().center();
    if (Math.abs(mc.player.getZ() - entry.z) < .20) {
      nearPlaneFrames++;
      if (!sawOriginal || !sawReplica) missingSlices++;
    }
    sawOriginal = sawReplica = false;

    // Compare consecutive poses in entrance space so the teleport itself costs zero.
    var rotation = new Quaternionf(MinecraftRenderAccess.camera(mc).rotation());
    if (pos.distanceToSqr(exit) < pos.distanceToSqr(entry)) {
      remoteFrames++;
      pos = link.transform().inversePoint(pos);
      rotation.premul(link.inverse().transform().rotation());
    }
    // Restoration starts as the body crosses, before the eye reaches the plane.
    // Measure the full rotation in exit space, including that part of the approach.
    var outgoing = link.transform().rotation().mul(rotation);
    lastUp = outgoing.transform(new Vector3f(0, 1, 0)).y;
    lowestUp = Math.min(lowestUp, lastUp);
    lastForward = outgoing.transform(new Vector3f(0, 0, -1)).z;
    if (!Double.isFinite(pos.lengthSqr()) || !(Math.abs(rotation.lengthSquared() - 1) < 1e-3)) invalid++;
    long tick = mc.level.getGameTime();
    if (last != null) {
      double interval = Math.max(1, tick - previousTick);
      largestMove = Math.max(largestMove, pos.distanceTo(last) / interval);
      double cosine = Math.clamp(Math.abs(rotation.dot(previous)), 0, 1);
      largestTurn = Math.max(largestTurn, Math.toDegrees(2 * Math.acos(cosine)) / interval);
    }
    last = pos;
    previous = rotation;
    previousTick = tick;
  }

  @Override public void close() {
    c.client(mc -> active = null);
  }

  void report(String id) {
    c.metric(id, Map.of("frames", frames, "exitFrames", remoteFrames,
        "maxDistancePerTick", largestMove, "maxDegreesPerTick", largestTurn,
        "replicas", replicas, "originals", originals, "atPlane", nearPlaneFrames, "missing", missingSlices,
        "misaligned", misalignedSlices));
    c.check(frames > 1 && invalid == 0, id + ": valid camera position and orientation in every frame");
    c.check(remoteFrames > 0 && remoteFrames < frames, id + ": camera rendered both sides");
  }

  void smoothWalking() {
    c.check(largestMove < .45, "No camera jumps at walking speed, peak " + largestMove);
    c.check(largestTurn < 20, "No uncommanded camera spins, peak " + largestTurn);
  }

  void noSpin() {
    c.check(largestTurn < 80, "No instantaneous camera flip during reorientation, peak " + largestTurn);
  }

  void halfRoll() {
    c.metric("rollUp", List.of(lowestUp, lastUp));
    c.check(lowestUp < -.9 && lastUp > .9 && lastForward < -.9,
        "Camera rolled from inverted to upright while looking out of the exit");
  }

  void body() {
    c.check(replicas > 0 && originals > 0, "Both projected and original player slices submitted");
    c.check(nearPlaneFrames > 0 && missingSlices == 0, "No player slice gaps during plane intersections");
    c.check(misalignedSlices == 0, "Both halves shared one position through the aperture");
  }

  boolean replicaVisibleThrough(PortalLink view) {
    return c.readClient(mc -> replicaViews.contains(view));
  }
}
