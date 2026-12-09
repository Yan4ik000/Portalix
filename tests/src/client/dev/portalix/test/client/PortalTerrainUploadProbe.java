package dev.portalix.test.client;

import dev.portalix.portal.PortalLink;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.AABB;

/** Waits for a portal image rendered after the watched terrain updates reached the renderer. */
public final class PortalTerrainUploadProbe implements AutoCloseable {
  private record Upload(long count, long committedNanos, BooleanSupplier hasPendingBuild) {}
  private record Render(long extractedNanos, long completedNanos, boolean terrainReady) {}
  private static volatile PortalTerrainUploadProbe active;
  private final Map<Long, Upload> uploads = new LinkedHashMap<>();
  private final Map<List<PortalLink>, Render> renderedViews = new LinkedHashMap<>();
  private final boolean waitForSettledTerrain;

  PortalTerrainUploadProbe(AABB bounds) {
    this(bounds, false);
  }

  static PortalTerrainUploadProbe watchingSettledTerrain(AABB bounds) {
    return new PortalTerrainUploadProbe(bounds, true);
  }

  private PortalTerrainUploadProbe(AABB bounds, boolean waitForSettledTerrain) {
    this.waitForSettledTerrain = waitForSettledTerrain;
    synchronized (PortalTerrainUploadProbe.class) {
      if (active != null) throw new IllegalStateException("A terrain upload observation is already active");
      for (BlockPos position : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
          BlockPos.containing(bounds.maxX - .01, bounds.maxY - .01, bounds.maxZ - .01)))
        uploads.put(SectionPos.asLong(position), new Upload(0, 0, null));
      active = this;
    }
  }

  public static void uploaded(long section) {
    uploaded(section, null);
  }

  public static synchronized void uploaded(long section, BooleanSupplier hasPendingBuild) {
    if (active != null && active.uploads.containsKey(section))
      active.uploads.compute(section, (ignored, previous) ->
          new Upload(previous.count + 1, FrameCapture.monotonicNanos(), hasPendingBuild));
  }

  public static synchronized long extractionStarted() {
    return active == null ? 0 : FrameCapture.monotonicNanos();
  }

  public static boolean waitsForSettledTerrain() {
    var probe = active;
    return probe != null && probe.waitForSettledTerrain;
  }

  public static void rendered(List<PortalLink> path, long extractedNanos) {
    rendered(path, extractedNanos, true);
  }

  public static synchronized void rendered(List<PortalLink> path, long extractedNanos, boolean terrainReady) {
    if (active != null && extractedNanos > 0)
      active.renderedViews.put(List.copyOf(path), new Render(extractedNanos, FrameCapture.monotonicNanos(), terrainReady));
  }

  boolean complete(PortalLink link) {
    synchronized (PortalTerrainUploadProbe.class) {
      Render render = renderedViews.get(List.of(link));
      return render != null && render.terrainReady && render.completedNanos >= render.extractedNanos
          && uploads.values().stream().allMatch(upload -> upload.count > 0
              && render.extractedNanos > upload.committedNanos
              && (!waitForSettledTerrain || upload.hasPendingBuild == null || !upload.hasPendingBuild.getAsBoolean()));
    }
  }

  List<Map<String, Object>> diagnostics() {
    synchronized (PortalTerrainUploadProbe.class) {
      var views = renderedViews.entrySet().stream().map(entry -> Map.of("path", entry.getKey().toString(),
          "extractedNanos", entry.getValue().extractedNanos, "renderCompletedNanos", entry.getValue().completedNanos,
          "terrainReady", entry.getValue().terrainReady)).toList();
      return uploads.entrySet().stream().map(entry -> Map.<String, Object>of(
          "section", SectionPos.of(entry.getKey()).toString(),
          "completedUploads", entry.getValue().count,
          "lastCommitNanos", entry.getValue().committedNanos,
          "portalRenders", views)).toList();
    }
  }

  @Override public void close() {
    synchronized (PortalTerrainUploadProbe.class) {
      if (active == this) active = null;
    }
  }
}
