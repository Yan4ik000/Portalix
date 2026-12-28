package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.portal.render.PortalOpeningAnimation;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalRoutes;
import dev.portalix.portal.geometry.PortalAperture;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

final class PortalSurfaceTransitions {
  record Surface(List<PortalLink> parent, PortalEndpoint entrance) {}

  private static final class Transition {
    final PortalOpeningAnimation animation = new PortalOpeningAnimation(0, false);
    long lastFrame;
    double span;
    float opacity = 1;
  }

  private Map<Surface, Transition> transitions = new HashMap<>();

  void beginFrame(long frame) {
    transitions.values().removeIf(transition -> transition.lastFrame < frame - 1);
  }

  float unlinkedOpacity(List<PortalLink> parent, PortalEndpoint entrance, boolean hasImage,
      int recursionDepth, long frame, double time, Vec3 camera) {
    var key = new Surface(parent, entrance);
    if (!hasImage && parent.size() > recursionDepth) {
      var boundary = transitions.computeIfAbsent(key, ignored -> new Transition());
      boundary.lastFrame = frame;
      boundary.span = 0;
      boundary.opacity = 1;
      boundary.animation.link(false, time);
      return 1;
    }
    var transition = transitions.get(key);
    if (!hasImage) {
      if (transition != null) transition.lastFrame = frame;
      return 1;
    }
    if (transition == null) return 0;
    transition.lastFrame = frame;
    transition.animation.link(true, time);
    float opacity = transition.animation.unlinkedOpacity(time);
    if (transition.span > 0) {
      // Keep the normal fade at walking speed, but reveal the view by the midpoint
      // of the next pass. Moving away from the entrance must not close it again.
      double distance = PortalAperture.signedDistance(entrance, camera);
      double t = Math.clamp(2 * distance / transition.span - 1, 0, 1);
      opacity = Math.min(opacity, (float) (t * t * (3 - 2 * t)));
    }
    transition.opacity = Math.min(transition.opacity, opacity);
    if (transition.opacity == 0) transitions.remove(key);
    return transition.opacity;
  }

  void changeCameraSpace(PortalLink crossing) {
    if (transitions.isEmpty()) return;
    var rebased = new HashMap<Surface, Transition>();
    transitions.forEach((surface, transition) -> {
      var parent = PortalRoutes.afterCrossing(surface.parent, crossing);
      if (parent.size() < surface.parent.size() && surface.entrance.equals(crossing.entrance().endpoint())) {
        // A whole pass can fit between two rendered frames.
        if (transition.span > 0) return;
        transition.span = PortalAperture.signedDistance(surface.entrance, crossing.exit().endpoint().center());
      }
      rebased.put(new Surface(parent, surface.entrance), transition);
    });
    transitions = rebased;
  }

  void clear() {
    transitions.clear();
  }
}
