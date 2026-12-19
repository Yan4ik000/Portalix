package dev.portalix.client.render;

import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class BillboardOrientation {
  private final Matrix4f modelToView;
  private final Matrix4f viewToModel;
  private final float unitScale;

  public BillboardOrientation(Matrix4f modelToView) {
    this.modelToView = modelToView;
    this.viewToModel = new Matrix4f(modelToView).invert();
    this.unitScale = (float) Math.cbrt(Math.abs(modelToView.determinant()));
  }

  public Vector3f camera() {
    return this.viewToModel.transformPosition(new Vector3f());
  }

  public Basis at(Vector3f center) {
    Vector3f right = new Vector3f();
    Vector3f up = new Vector3f();
    at(center, right, up, new Vector3f());
    return new Basis(right, up);
  }

  public void at(Vector3f center, Vector3f right, Vector3f up, Vector3f normal) {
    this.modelToView.transformPosition(normal.set(center));
    if (normal.lengthSquared() < 1.0E-8) {
      normal.set(0.0F, 0.0F, -1.0F);
    }

    normal.normalize();
    right
        .set(normal)
        .cross(
            0.0F,
            Math.abs(normal.y) > 0.99F ? 0.0F : 1.0F,
            Math.abs(normal.y) > 0.99F ? 1.0F : 0.0F)
        .normalize();
    up.set(right).cross(normal).normalize();
    this.viewToModel.transformDirection(right).mul(this.unitScale);
    this.viewToModel.transformDirection(up).mul(this.unitScale);
    this.viewToModel.transformDirection(normal).mul(this.unitScale);
  }

  // Keep the glow on the beam axis. Camera-facing cards intersect the end of the barrel
  // at different depths, leaving moving stripes across the glass.
  public void along(Vector3f center, Vector3f axis, Vector3f right, Vector3f up) {
    modelToView.transformPosition(center, right);
    modelToView.transformDirection(axis, up);
    float distance = right.length();
    right.cross(up);
    float width = right.length();
    if (width <= 1.0E-4F * distance * up.length()) {
      at(center, right, up, new Vector3f());
      return;
    }
    // Compensate for foreshortening so both axes have the same projected radius.
    viewToModel.transformDirection(right).mul(unitScale / width);
    viewToModel.transformDirection(up).mul(unitScale * distance / width);
  }

  public record Basis(Vector3f right, Vector3f up) {}
}
