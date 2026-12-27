package dev.portalix.client.gun.model;

import org.joml.Vector3f;
import org.joml.Vector3fc;

public record GunModelBounds(float itemRadius, float groundMinY) {
  static final class Builder {
    private final Vector3f extents = new Vector3f();
    private final Vector3f centered = new Vector3f();
    private float groundMinY = Float.POSITIVE_INFINITY;

    void include(GunPose pose, Vector3fc point) {
      if (pose == GunPose.GROUND) groundMinY = Math.min(groundMinY, point.y());
      extents.max(centered.set(point).sub(.5F, .5F, .5F).absolute());
    }

    GunModelBounds build() {
      return new GunModelBounds(extents.length(), groundMinY);
    }
  }
}
