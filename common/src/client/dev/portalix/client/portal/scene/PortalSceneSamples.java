package dev.portalix.client.portal.scene;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.iris.IrisShaders;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

/** Interleave columns in a recursive view using the preceding frame's raster. */
final class PortalSceneSamples implements AutoCloseable {
  private static final double MAX_PIXEL_DRIFT = 1.0 / 16;
  private static final float REPROJECT = 2;

  private final Matrix4d lastView = new Matrix4d();
  private final Matrix4d currentView = new Matrix4d();
  private final Matrix4d oldFromCurrent = new Matrix4d();
  private final Matrix4f reprojection = new Matrix4f();
  private PortalSceneViewport viewport;
  private Vec3 eye;
  private RenderTarget previous;
  private float shift;
  private float phase;
  private int width;

  void prepare(PortalRenderScene scene, Vec3 position, Matrix4fc view, boolean consecutive) {
    var window = scene.viewport;
    // Shader packs can jitter their own projection and accumulate their own history.
    if (window.interleavedWidth() == window.targetWidth()
        || IrisShaders.active() || !ModResourceReload.bundledPortalShaders()) {
      close();
      width = window.targetWidth();
      return;
    }

    boolean reuse = advance(window, position, view, scene.environmentProjection, consecutive);
    if (reuse) previous = scene.rendering.rotateHistory(previous);
    else releaseImage();
  }

  boolean advance(PortalSceneViewport window, Vec3 position, Matrix4fc view,
                  Matrix4f rasterProjection, boolean consecutive) {
    currentView.set(rasterProjection).mul(oldFromCurrent.set(view));
    boolean compatible = consecutive && viewport != null
        && window.screenWidth() == viewport.screenWidth() && window.screenHeight() == viewport.screenHeight()
        && window.recursionDepth() == viewport.recursionDepth()
        && window.interleavedWidth() == viewport.interleavedWidth()
        && window.targetHeight() == viewport.targetHeight();
    boolean stationary = compatible && position.equals(eye) && currentView.equals(lastView);
    if (compatible && !stationary) {
      // Form the relative transform in double precision before narrowing for the shader.
      currentView.invert(oldFromCurrent);
      lastView.translate(position.x - eye.x, position.y - eye.y, position.z - eye.z)
          .mul(oldFromCurrent, oldFromCurrent);
      stationary = aligned();
    }
    boolean interleave = stationary || compatible && overlaps(rasterProjection);
    width = interleave ? window.interleavedWidth() : window.targetWidth();
    boolean reuse = interleave && shift != 0;
    float oldShift = shift;
    shift = interleave ? (reuse ? -oldShift : .25F) : 0;
    if (shift != 0) rasterProjection.translateLocal(2 * shift / width, 0, 0);
    phase = 0;
    if (reuse) {
      if (stationary) phase = Math.signum(shift);
      else {
        // Undo the new raster shift before mapping to the old, shifted clip coordinates.
        reprojection.set(oldFromCurrent.translateLocal(2 * oldShift / width, 0, 0).translate(-2 * shift / width, 0, 0));
        phase = REPROJECT;
      }
    }
    viewport = window;
    eye = position;
    lastView.set(currentView);
    return reuse;
  }

  private boolean aligned() {
    var m = oldFromCurrent;
    // For |x|, |y|, |z| <= 1, each absolute row sum bounds its component of (M - I).
    // Perspective division adds at most the w error to the numerator of each displacement.
    double dw = Math.abs(m.m03()) + Math.abs(m.m13()) + Math.abs(m.m23()) + Math.abs(m.m33() - 1);
    double dx = Math.abs(m.m00() - 1) + Math.abs(m.m10()) + Math.abs(m.m20()) + Math.abs(m.m30());
    double dy = Math.abs(m.m01()) + Math.abs(m.m11() - 1) + Math.abs(m.m21()) + Math.abs(m.m31());
    double pixels = .5 * Math.max((dx + dw) * viewport.targetWidth(), (dy + dw) * viewport.targetHeight());
    return pixels <= (1 - dw) * MAX_PIXEL_DRIFT;
  }

  private boolean overlaps(Matrix4fc projection) {
    // The crop can follow the portal across the screen. Check the centre ray at
    // infinity in the old crop, then use actual scene depth per pixel for parallax.
    if (projection.m23() == 0) return false;
    double z = (double) projection.m22() / projection.m23();
    double w = oldFromCurrent.m23() * z + oldFromCurrent.m33();
    return Math.abs(oldFromCurrent.m20() * z + oldFromCurrent.m30()) < w
        && Math.abs(oldFromCurrent.m21() * z + oldFromCurrent.m31()) < w;
  }

  int width() {
    return width;
  }

  int retainedWidth(int fallback) {
    return shift == 0 ? fallback : viewport.targetWidth();
  }

  RenderTarget previous() {
    return previous;
  }

  float phase() {
    return phase;
  }

  Matrix4fc reprojection() {
    return phase == REPROJECT ? reprojection : null;
  }

  void align(Vector4f uv, PortalSceneSamples parent) {
    if (parent != null && parent.shift != 0) uv.z -= uv.x * parent.shift / parent.width;
    if (shift != 0) uv.z += shift / width;
  }

  private void releaseImage() {
    if (previous != null) {
      previous.destroyBuffers();
      previous = null;
    }
  }

  @Override
  public void close() {
    releaseImage();
    viewport = null;
    shift = 0;
    phase = 0;
  }
}
