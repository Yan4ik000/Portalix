package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.ClientPortalMovement;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalRoutes;
import dev.portalix.portal.PortalViewLimits;
import dev.portalix.portal.PortalViewTransition;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

public final class PortalViewHorizon {
  private static double resumeLoadingAt = Double.NEGATIVE_INFINITY;
  private static double arrivalRadius;
  private static double expandedRadius;
  private static int residentRadius;
  private static long checkedTick = Long.MIN_VALUE;
  private static final Map<PortalLink, Departure> DEPARTURES = new HashMap<>();
  private static double frameTick;
  private static PortalLink enteredLink;
  private static double enteredStart;
  private static double enteredTarget;
  private static double enteredTick = Double.NEGATIVE_INFINITY;
  private static boolean enteredPrimary;

  private record Departure(double radius, long tick) {
    double visibleRadius(double now, int preview, int limit, double fadeTicks) {
      double elapsed = now - tick;
      double start = Math.clamp(radius, preview, limit);
      double progress = Math.clamp((elapsed - PortalViewTransition.LOAD_DELAY_TICKS) / fadeTicks, 0, 1);
      double fading = start + (preview - start) * progress;
      return Math.min(fading, PortalViewTransition.retainedRadius(radius, elapsed, preview, limit));
    }
  }

  private PortalViewHorizon() {}

  static boolean transitioning() {
    return resumeLoadingAt != Double.NEGATIVE_INFINITY;
  }

  // The eye can cross ahead of the body. An inverse view then sees the body side.
  static PortalLink terrainView(List<PortalLink> frame, List<PortalLink> path) {
    int remaining = frame.size();
    for (var link : path) {
      if (remaining == 0 || !PortalRoutes.areInverse(frame.get(remaining - 1), link)) return path.getLast();
      remaining--;
    }
    return remaining == 0 ? null : frame.get(remaining - 1);
  }

  static int terrainRadius(PortalLink view, int limit) {
    return (int) Math.ceil(fogRadius(view, limit));
  }

  static int recursiveRadius(int radius, int recursionDepth) {
    if (recursionDepth <= 0) return radius;
    int scaled = (int) Math.ceil(radius * PortalSceneViewport.resolutionScale(recursionDepth));
    return Math.min(radius, Math.max(PortalViewLimits.MIN_OTHER_RADIUS, scaled));
  }

  static double recursiveFogRadius(double radius, int recursionDepth) {
    if (recursionDepth <= 0) return radius;
    return Math.min(radius, recursiveRadius((int) Math.ceil(radius), recursionDepth));
  }

  static double frameTick() {
    return frameTick;
  }

  static double primaryViewFogRadius(PortalLink view, int limit) {
    double radius = fogRadius(view, limit);
    if (view != null && enteredLink != null && !enteredPrimary && enteredLink.equals(view)) {
      if (transitionComplete(enteredTick)) clearEntered();
      else return Math.min(radius, transitionRadius(enteredStart, enteredTarget, enteredTick));
    }
    return radius;
  }

  static void enterView(
      PortalLink crossing, double start, double target, double startTick, boolean eyeAhead) {
    if (startTick == Double.NEGATIVE_INFINITY || start >= target || transitionComplete(startTick)) {
      clearEntered();
      return;
    }
    enteredLink = crossing;
    enteredStart = start;
    enteredTarget = target;
    enteredTick = startTick;
    enteredPrimary = !eyeAhead;
  }

  static void clearEntered() {
    enteredLink = null;
    enteredStart = 0;
    enteredTarget = 0;
    enteredTick = Double.NEGATIVE_INFINITY;
    enteredPrimary = false;
  }

  static double transitionRadius(double start, double target, double startTick) {
    return transitionRadius(start, target, frameTick - startTick, horizonFadeTicks());
  }

  static double transitionRadius(double start, double target, double elapsed, double duration) {
    if (duration <= 0) return target;
    double progress = Math.clamp(elapsed / duration, 0, 1);
    return start + (target - start) * progress;
  }

  static boolean transitionComplete(double startTick) {
    return frameTick - startTick >= horizonFadeTicks();
  }

  static double fogRadius(PortalLink view, int limit) {
    return view == null ? primaryFogRadius(frameTick, limit) : remoteRadius(view, frameTick, limit);
  }

  public static float farPlane(PortalEndpoint exit, Vec3 eye, int radius, float ordinaryFar) {
    double reach = (radius + 2) * (16.0 * Math.sqrt(3));
    return Math.max(ordinaryFar, (float) (eye.distanceTo(PortalViewLimits.origin(exit)) + reach));
  }

  static boolean holdingPrimary() {
    return frameTick < resumeLoadingAt || ClientPortalMovement.awaitingCrossing();
  }

  public static void acceptLoadingDeadline(long tick) {
    resumeLoadingAt = tick > 0 ? tick : Double.NEGATIVE_INFINITY;
    expandedRadius = arrivalRadius;
    checkedTick = Long.MIN_VALUE;
  }

  public static void correctLoading(long tick, int serverArrivalRadius) {
    if (arrivalRadius == 0) arrivalRadius = serverArrivalRadius;
    acceptLoadingDeadline(tick);
  }

  public static void bodyCrossed(PortalLink link, long tick) {
    int limit = Minecraft.getInstance().options.getEffectiveRenderDistance();
    var returnView = link.inverse();
    double departed = primaryFogRadius(tick, limit);
    arrivalRadius = remoteRadius(link, tick, limit);
    if (enteredLink != null && enteredLink.equals(link) && !transitionComplete(enteredTick)) {
      enteredPrimary = true;
    } else clearEntered();
    DEPARTURES.remove(link);
    if (departed > PortalixClient.portalPreviewRadius(returnView, limit))
      DEPARTURES.put(returnView, new Departure(departed, tick));
    else DEPARTURES.remove(returnView);
    acceptLoadingDeadline(tick + PortalViewTransition.LOAD_DELAY_TICKS);
  }

  public static void reset() {
    arrivalRadius = 0;
    acceptLoadingDeadline(0);
    DEPARTURES.clear();
    clearEntered();
  }

  public static void beginFrame(DeltaTracker delta) {
    var client = Minecraft.getInstance();
    double previousTick = frameTick;
    frameTick = client.level.getGameTime() + (double) delta.getGameTimeDeltaPartialTick(false);
    if (!DEPARTURES.isEmpty()) {
      int limit = client.options.getEffectiveRenderDistance();
      double fadeTicks = horizonFadeTicks();
      DEPARTURES.entrySet().removeIf(entry -> {
        int preview = PortalixClient.portalPreviewRadius(entry.getKey(), limit);
        return entry.getValue().visibleRadius(frameTick, preview, Math.max(limit, preview), fadeTicks) <= preview;
      });
    }
    if (!transitioning() || holdingPrimary() || client.player == null) return;
    int limit = client.options.getEffectiveRenderDistance();
    double start = arrivalRadius(limit);
    if (start < limit) {
      double elapsed = Math.max(0, frameTick - Math.max(previousTick, resumeLoadingAt));
      double rate = (limit - start) / horizonFadeTicks();
      long tick = client.level.getGameTime();
      if (checkedTick != tick) {
        checkedTick = tick;
        int next = (int) Math.ceil(Math.max(start, expandedRadius) + rate * (elapsed + 1));
        residentRadius = readyRadius(client, Math.min(next, limit), (int) Math.floor(start));
      }
      expandedRadius = expand(Math.max(start, expandedRadius), residentRadius, rate * elapsed);
      if (expandedRadius < limit) return;
    }
    resumeLoadingAt = Double.NEGATIVE_INFINITY;
  }

  // Sending prioritizes nearby ready chunks, but a farther column can arrive first.
  // Include the native neighbour margin so a newly revealed ring can be meshed.
  private static int readyRadius(Minecraft client, int requested, int minimum) {
    var center = client.player.chunkPosition();
    int cx = ChunkPositions.x(center), cz = ChunkPositions.z(center);
    var chunks = client.level.getChunkSource();
    int radius = requested;
    for (int dx = -requested - 1; dx <= requested + 1; dx++)
      for (int dz = -requested - 1; dz <= requested + 1; dz++) {
        if (!ChunkTrackingView.isWithinDistance(0, 0, radius, dx, dz, true)
            || chunks.getChunk(cx + dx, cz + dz, ChunkStatus.FULL, false) != null) continue;
        do {
          if (radius <= minimum) return minimum;
          radius--;
        } while (ChunkTrackingView.isWithinDistance(0, 0, radius, dx, dz, true));
      }
    return radius;
  }

  static double expand(double previous, int ready, double step) {
    // A delayed batch must neither pull the horizon back nor let it jump ahead.
    return Math.max(previous, Math.min(previous + step, ready));
  }

  private static double horizonFadeTicks() {
    double seconds = MinecraftRenderAccess.chunkSectionFadeSeconds();
    // Already compiled terrain still needs a horizon transition when section fading is disabled.
    return (seconds > 0 ? seconds * 20 : PortalViewTransition.DEFAULT_FADE_TICKS) * PortalViewTransition.SLOWDOWN;
  }

  private static double remoteRadius(PortalLink view, double tick, int limit) {
    int preview = PortalixClient.portalPreviewRadius(view, limit);
    if (DEPARTURES.isEmpty()) return preview;
    var departure = DEPARTURES.get(view);
    return departure == null ? preview
        : departure.visibleRadius(tick, preview, Math.max(limit, preview), horizonFadeTicks());
  }

  private static double arrivalRadius(int limit) {
    return arrivalRadius > 0 ? Math.min(arrivalRadius, limit) : PortalViewLimits.preview(limit);
  }

  private static double primaryFogRadius(double tick, int limit) {
    double start = arrivalRadius(limit);
    double radius;
    if (ClientPortalMovement.awaitingCrossing() || tick < resumeLoadingAt) radius = start;
    else if (resumeLoadingAt == Double.NEGATIVE_INFINITY) radius = limit;
    else radius = Math.clamp(expandedRadius, start, limit);
    if (enteredPrimary && enteredTick != Double.NEGATIVE_INFINITY) {
      if (transitionComplete(enteredTick)) clearEntered();
      else return Math.min(radius, transitionRadius(enteredStart, enteredTarget, enteredTick));
    }
    return radius;
  }
}
