package dev.portalix.client.gun.model;

import java.util.function.Consumer;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class GunModelBounds {
  private final Vector3f min;
  private final Vector3f max;

  private GunModelBounds(Vector3f min, Vector3f max) {
    this.min = min;
    this.max = max;
  }

  public void getExtents(Consumer<Vector3fc> output) {
    output.accept(new Vector3f(min));
    output.accept(new Vector3f(max));
  }

  public Vector3fc[] extents() {
    return new Vector3fc[] {new Vector3f(min), new Vector3f(max)};
  }

  static final class Builder {
    private final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
    private final Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);

    void include(GunPose pose, Vector3fc point) {
      min.min(point);
      max.max(point);
    }

    GunModelBounds build() {
      return new GunModelBounds(min, max);
    }
  }
}
