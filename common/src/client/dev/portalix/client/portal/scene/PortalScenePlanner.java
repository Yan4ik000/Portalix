package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.portal.clip.PortalCullPlane;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalViewLimits;
import java.util.ArrayList;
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
  static final double MIN_RECURSIVE_DIMENSION = 4.0;
  static final double MIN_RECURSIVE_AREA = 64.0;

  private final PortalScreenVisibility visibility;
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
  private final int screenWidth;
  private final int screenHeight;

  private PortalScenePlanner(
      PortalScreenVisibility visibility, ResourceKey<Level> dimension, Quaternionfc rootOrientation, Matrix4fc projection,
      Matrix4fc modelView, BiFunction<Vec3, Double, List<PortalLink>> links, double range,
      Predicate<PortalEndpoint> primaryVisible,
      Vec3 rootOrigin, @Nullable PortalLink cameraView, ToIntFunction<PortalLink> previewRadius,
      int screenWidth, int screenHeight) {
    this.visibility = visibility;
    this.dimension = dimension;
    this.previewRadius = previewRadius;
    this.cameraView = cameraView;
    this.rootOrigin = rootOrigin;
    this.links = links;
    this.range = range;
    this.projection = projection;
    viewEffects = new Matrix4f(modelView).rotate(rootOrientation);
    rangeSquared = range * range;
    this.primaryVisible = primaryVisible;
    this.screenWidth = screenWidth;
    this.screenHeight = screenHeight;
  }

  static List<View> plan(
      PortalScreenVisibility visibility, ResourceKey<Level> dimension, Vec3 rootPosition,
      Quaternionfc rootOrientation, Matrix4fc projection,
      Matrix4fc modelView, BiFunction<Vec3, Double, List<PortalLink>> links, double range,
      Predicate<PortalEndpoint> primaryVisible, int recursionDepth,
      Vec3 rootOrigin, @Nullable PortalLink cameraView, ToIntFunction<PortalLink> previewRadius,
      int screenWidth, int screenHeight) {
    return new PortalScenePlanner(visibility, dimension, rootOrientation, projection, modelView, links, range,
        primaryVisible, rootOrigin, cameraView, previewRadius, screenWidth, screenHeight)
        .plan(rootPosition, rootOrientation, modelView, recursionDepth);
  }

  private List<View> plan(Vec3 rootPosition, Quaternionfc rootOrientation, Matrix4fc modelView, int recursionDepth) {
    var views = new ArrayList<View>();
    var parents = new ArrayList<View>();
    collectViews(List.of(), rootPosition, rootOrientation, modelView, PortalScreenVisibility.SCREEN,
        parents, views, recursionDepth > 0);
    if (parents.isEmpty()) return views;
    if (recursionDepth == 0 && views.isEmpty()) return parents;
    views.addAll(0, parents);
    if (recursionDepth == 0) return views;
    var childView = new Matrix4f();
    var inverse = new Quaternionf();
    for (int depth = 1; depth <= recursionDepth && !parents.isEmpty(); depth++) {
      var children = new ArrayList<View>();
      for (var parent : parents) {
        childView.rotation(inverse.set(parent.orientation()).conjugate()).mulLocal(viewEffects);
        collectViews(parent.path(), parent.position(), parent.orientation(),
            childView, parent.bounds(), children, views, depth < recursionDepth);
      }
      if (children.isEmpty()) break;
      views.addAll(0, children);
      parents = children;
    }
    return views;
  }

  private void collectViews(
      List<PortalLink> path, Vec3 parentPosition, Quaternionfc parentOrientation, Matrix4fc modelView,
      PortalScreenVisibility.Bounds parentBounds, List<View> visible, List<View> hidden, boolean hasChildren) {
    var origin = path.isEmpty() ? rootOrigin : PortalViewLimits.origin(path.getLast().exit().endpoint());
    var viewThrough = path.isEmpty() ? cameraView : path.getLast();
    int radius = viewThrough == null ? 0
        : PortalViewHorizon.recursiveRadius(previewRadius.applyAsInt(viewThrough), Math.max(0, path.size() - 1));
    var candidates = links.apply(origin, viewThrough == null ? range : radius * 16.0);
    if (candidates.isEmpty()) return;
    PortalCullPlane exitPlane = null;
    Matrix4f viewProjection = null;
    // Include two texels for filtering when a child is sampled through this view.
    double pad = hasChildren ? 4.0 / PortalSceneViewport.resolutionScale(path.size()) : 0;
    for (var link : candidates) {
      var entrance = link.entrance().endpoint();
      if (!entrance.dimension().equals(dimension)
          || !link.exit().endpoint().dimension().equals(dimension)) continue;
      if (!path.isEmpty() && path.getLast().exit().equals(link.entrance())) continue;
      if (viewThrough == null) {
        if (parentPosition.distanceToSqr(entrance.center()) > rangeSquared) continue;
      } else if (!PortalViewLimits.containsEntrance(origin, entrance, radius)) continue;
      // Many destinations contain only the reverse link, already rejected above.
      if (viewProjection == null) {
        viewProjection = new Matrix4f(projection).mul(modelView);
        if (!path.isEmpty()) exitPlane = PortalCullPlane.of(path.getLast().exit().endpoint());
      }
      var bounds = visibility.project(entrance, parentPosition, viewProjection, parentBounds, exitPlane,
          pad / screenWidth, pad / screenHeight);
      if (bounds != null && path.isEmpty() && !primaryVisible.test(entrance)) bounds = null;
      if (!path.isEmpty() && (bounds == null || tooSmall(bounds))) continue;
      List<PortalLink> child;
      if (path.isEmpty()) child = List.of(link);
      else {
        var route = new ArrayList<PortalLink>(path.size() + 1);
        route.addAll(path);
        route.add(link);
        child = List.copyOf(route);
      }
      var transform = link.transform();
      var view = new View(child, bounds, transform.point(parentPosition),
          transform.rotation().mul(parentOrientation));
      if (bounds == null) hidden.add(view);
      else visible.add(view);
    }
  }

  private boolean tooSmall(PortalScreenVisibility.Bounds bounds) {
    double width = (bounds.right() - bounds.left()) * .5 * screenWidth;
    double height = (bounds.top() - bounds.bottom()) * .5 * screenHeight;
    return width < MIN_RECURSIVE_DIMENSION || height < MIN_RECURSIVE_DIMENSION
        || width * height < MIN_RECURSIVE_AREA;
  }

  static List<View> nearestHidden(List<View> views, Vec3 eye, int limit, Predicate<PortalLink> loaded) {
    // At most four hidden views can be retained. Preserve encounter order for equal distances
    // and avoid a chunk lookup once a candidate cannot displace the farthest retained view.
    var nearest = new ArrayList<View>(limit);
    for (var view : views) {
      if (view.bounds() != null || view.path().size() != 1) continue;
      double distance = view.entranceDistanceSquared(eye);
      int index = nearest.size();
      while (index > 0 && distance < nearest.get(index - 1).entranceDistanceSquared(eye)) index--;
      if (index == limit || !loaded.test(view.link())) continue;
      if (nearest.size() == limit) nearest.removeLast();
      nearest.add(index, view);
    }
    return nearest;
  }

  record View(
      List<PortalLink> path, PortalScreenVisibility.Bounds bounds, Vec3 position,
      Quaternionf orientation) {
    private double entranceDistanceSquared(Vec3 eye) {
      return eye.distanceToSqr(link().entrance().endpoint().center());
    }

    PortalLink link() {
      return path.getLast();
    }
  }
}
