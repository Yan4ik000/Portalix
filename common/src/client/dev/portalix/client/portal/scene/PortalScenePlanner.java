package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.portal.clip.PortalCullPlane;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalViewLimits;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.jspecify.annotations.Nullable;

final class PortalScenePlanner {
  static final int SCREEN_AREA_LIMIT = 2;
  private static final double TRAVERSAL_VIEW_DISTANCE_SQUARED = 16;

  private final ResourceKey<Level> dimension;
  private final ToIntFunction<PortalLink> previewRadius;
  private final Vec3 rootOrigin;
  private final @Nullable PortalLink cameraView;
  private final BiFunction<Vec3, Double, List<PortalLink>> links;
  private final double range;
  private final Matrix4fc projection;
  private final Matrix4f viewEffects;
  private final double rangeSquared;
  private final Predicate<PortalEndpoint> primaryVisible;
  private final int width;
  private final int height;
  private final int viewLimit;
  private int selectedViews;
  private long remainingPixels;
  private final LongOpenHashSet regions = new LongOpenHashSet();

  private PortalScenePlanner(
      ResourceKey<Level> dimension, Quaternionfc rootOrientation, Matrix4fc projection,
      Matrix4fc modelView, BiFunction<Vec3, Double, List<PortalLink>> links, double range,
      Predicate<PortalEndpoint> primaryVisible, int width, int height, int viewLimit,
      Vec3 rootOrigin, @Nullable PortalLink cameraView, ToIntFunction<PortalLink> previewRadius) {
    this.dimension = dimension;
    this.previewRadius = previewRadius;
    this.cameraView = cameraView;
    this.rootOrigin = rootOrigin;
    if (cameraView != null) regions.add(chunk(rootOrigin));
    this.links = links;
    this.range = range;
    this.projection = projection;
    viewEffects = new Matrix4f(modelView).rotate(rootOrientation);
    rangeSquared = range * range;
    this.primaryVisible = primaryVisible;
    this.width = width;
    this.height = height;
    this.viewLimit = viewLimit;
    remainingPixels = (long) width * height * SCREEN_AREA_LIMIT;
  }

  static List<View> plan(
      ResourceKey<Level> dimension, Vec3 rootPosition, Quaternionfc rootOrientation, Matrix4fc projection,
      Matrix4fc modelView, BiFunction<Vec3, Double, List<PortalLink>> links, double range,
      Predicate<PortalEndpoint> primaryVisible, int width, int height, int viewLimit, int recursionDepth,
      Vec3 rootOrigin, @Nullable PortalLink cameraView, ToIntFunction<PortalLink> previewRadius) {
    return new PortalScenePlanner(dimension, rootOrientation, projection, modelView, links, range,
        primaryVisible, width, height, viewLimit, rootOrigin, cameraView, previewRadius)
        .plan(rootPosition, rootOrientation, modelView, recursionDepth);
  }

  private static long chunk(Vec3 point) {
    return ChunkPositions.pack((int) Math.floor(point.x) >> 4, (int) Math.floor(point.z) >> 4);
  }

  private List<View> plan(Vec3 rootPosition, Quaternionfc rootOrientation, Matrix4fc modelView, int recursionDepth) {
    var views = new ArrayList<View>();
    var roots = new ArrayList<Candidate>();
    collectCandidates(List.of(), rootPosition, rootOrientation, modelView, PortalScreenVisibility.SCREEN, roots, views);
    var parents = selectViews(roots, views);
    var childView = new Matrix4f();
    for (int depth = 1; depth <= recursionDepth && selectedViews < viewLimit && !parents.isEmpty(); depth++) {
      var candidates = new ArrayList<Candidate>();
      for (var parent : parents) {
        childView.rotation(new Quaternionf(parent.orientation()).conjugate()).mulLocal(viewEffects);
        collectCandidates(parent.path(), parent.position(), parent.orientation(),
            childView, parent.bounds(), candidates, views);
      }
      parents = selectViews(candidates, views);
    }
    return views;
  }

  private List<View> selectViews(List<Candidate> candidates, List<View> renderOrder) {
    candidates.sort(Comparator.comparing(Candidate::nearby).reversed()
        .thenComparing(Comparator.comparingLong(Candidate::pixels).reversed())
        .thenComparingDouble(Candidate::distanceSquared));
    var selected = new ArrayList<View>();
    for (var candidate : candidates) {
      if (selectedViews >= viewLimit) break;
      if (candidate.pixels() > remainingPixels) continue;
      var view = candidate.view();
      long region = chunk(PortalViewLimits.origin(view.link().exit().endpoint()));
      if (regions.size() == PortalViewLimits.REGIONS && !regions.contains(region)) continue;
      regions.add(region);
      selected.add(view);
      remainingPixels -= candidate.pixels();
      selectedViews++;
    }
    renderOrder.addAll(0, selected);
    return selected;
  }

  private void collectCandidates(
      List<PortalLink> path, Vec3 parentPosition, Quaternionfc parentOrientation, Matrix4fc modelView,
      PortalScreenVisibility.Bounds parentBounds, List<Candidate> visible, List<View> hidden) {
    var origin = path.isEmpty() ? rootOrigin : PortalViewLimits.origin(path.getLast().exit().endpoint());
    var viewThrough = path.isEmpty() ? cameraView : path.getLast();
    int radius = viewThrough == null ? 0 : previewRadius.applyAsInt(viewThrough);
    var candidates = links.apply(origin, viewThrough == null ? range : radius * 16.0);
    if (candidates.isEmpty()) return;
    var exitPlane = path.isEmpty() ? null : PortalCullPlane.of(path.getLast().exit().endpoint());
    var viewProjection = new Matrix4f(projection).mul(modelView);
    for (var link : candidates) {
      var entrance = link.entrance().endpoint();
      if (!entrance.dimension().equals(dimension)
          || !link.exit().endpoint().dimension().equals(dimension)) continue;
      if (!path.isEmpty() && path.getLast().exit().equals(link.entrance())) continue;
      double distanceSquared = parentPosition.distanceToSqr(entrance.center());
      if (viewThrough == null) {
        if (distanceSquared > rangeSquared) continue;
      } else if (!PortalViewLimits.containsEntrance(origin, entrance, radius)) continue;
      var bounds = PortalScreenVisibility.project(entrance, parentPosition, viewProjection, parentBounds, exitPlane);
      if (bounds != null && path.isEmpty() && !primaryVisible.test(entrance)) bounds = null;
      if (!path.isEmpty() && bounds == null) continue;
      var child = new ArrayList<>(path);
      child.add(link);
      var transform = link.transform();
      var view = new View(List.copyOf(child), bounds, transform.point(parentPosition),
          transform.rotation().mul(parentOrientation));
      if (bounds == null) {
        hidden.add(view);
      } else {
        var viewport = PortalSceneViewport.of(bounds, width, height);
        boolean nearby = path.isEmpty() && distanceSquared <= TRAVERSAL_VIEW_DISTANCE_SQUARED;
        visible.add(new Candidate(view, viewport.pixels(), distanceSquared, nearby));
      }
    }
  }

  private record Candidate(View view, long pixels, double distanceSquared, boolean nearby) {}

  record View(
      List<PortalLink> path, PortalScreenVisibility.Bounds bounds, Vec3 position,
      Quaternionf orientation) {
    PortalLink link() {
      return path.getLast();
    }
  }
}
