package dev.portalix.client.portal.scene;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

record PortalSceneViewport(
    int x, int y, int width, int height, int screenWidth, int screenHeight, int recursionDepth) {
  private static final int TILE = 64;
  private static final int TARGET_TILE = 32;

  static PortalSceneViewport full(int width, int height) {
    return new PortalSceneViewport(0, 0, width, height, width, height, 0);
  }

  static float resolutionScale(int recursionDepth) {
    return switch (recursionDepth) {
      case 0 -> 1.0F;
      case 1 -> 0.75F;
      case 2 -> 0.625F;
      default -> 0.5F;
    };
  }

  int targetWidth() {
    return targetDimension(width, screenWidth, resolutionScale(recursionDepth));
  }

  int interleavedWidth() {
    int raster = targetWidth();
    return recursionDepth == 0 ? raster : Math.min(raster, Math.ceilDiv(3 * raster, 4 * TARGET_TILE) * TARGET_TILE);
  }

  int targetHeight() {
    return targetDimension(height, screenHeight, resolutionScale(recursionDepth));
  }

  boolean isFullScreen() {
    return recursionDepth == 0 && x == 0 && y == 0 && width == screenWidth && height == screenHeight;
  }

  static Matrix4f cullingProjection(
      Matrix4fc projection, float near, float far, boolean zeroToOne) {
    var result = new Matrix4f(projection);
    setProjectionDepth(result, near, far, zeroToOne);
    return result;
  }

  static void setProjectionDepth(Matrix4f projection, float near, float far, boolean zeroToOne) {
    float scale = (zeroToOne ? far : far + near) / (far - near);
    float offset = -(zeroToOne ? far : 2 * far) * near / (far - near);
    var depth = projection.getRow(3, new Vector4f()).mul(scale);
    depth.w += offset;
    projection.setRow(2, depth);
  }

  static PortalSceneViewport of(PortalScreenVisibility.Bounds bounds, int width, int height) {
    return of(bounds, width, height, 0);
  }

  static PortalSceneViewport of(
      PortalScreenVisibility.Bounds bounds, int width, int height, int recursionDepth) {
    return of(bounds, width, height, recursionDepth, TILE);
  }

  static PortalSceneViewport raster(PortalScreenVisibility.Bounds bounds, int width, int height) {
    // Culling only needs the filter margin, not the extra pixels in the final allocation tile.
    return of(bounds, width, height, 0, 1);
  }

  private static PortalSceneViewport of(
      PortalScreenVisibility.Bounds bounds, int width, int height, int recursionDepth, int tile) {
    float scale = resolutionScale(recursionDepth);
    // Keep at least one target texel around the bounds so linear filtering never samples outside.
    int pad = Math.max(1, (int) Math.ceil(1.0 / scale));
    int x = Math.max(0, (int) Math.floor((bounds.left() + 1) * .5 * width - pad));
    int y = Math.max(0, (int) Math.floor((bounds.bottom() + 1) * .5 * height - pad));
    int right = Math.min(width, (int) Math.ceil((bounds.right() + 1) * .5 * width + pad));
    int top = Math.min(height, (int) Math.ceil((bounds.top() + 1) * .5 * height + pad));
    int w = Math.min(width, Math.ceilDiv(Math.max(1, right - x), tile) * tile);
    int h = Math.min(height, Math.ceilDiv(Math.max(1, top - y), tile) * tile);
    return new PortalSceneViewport(
        Math.min(x, width - w), Math.min(y, height - h), w, h, width, height, recursionDepth);
  }

  PortalSceneViewport retainSize(int previousTargetWidth, int previousTargetHeight) {
    float scale = resolutionScale(recursionDepth);
    int previousWidth = Math.round(previousTargetWidth / scale);
    int previousHeight = Math.round(previousTargetHeight / scale);
    int w = allocationSize(width, previousWidth, screenWidth);
    int h = allocationSize(height, previousHeight, screenHeight);
    // At the last growth step, reuse the main view's frame graph attachments instead of
    // allocating a second large set for the short interval before the portal fills the screen.
    if (recursionDepth == 0
        && previousWidth >= TILE && previousHeight >= TILE
        && (w != previousWidth || h != previousHeight)
        && (w == screenWidth || h == screenHeight)
        && (long) w * h * 2 > (long) screenWidth * screenHeight) {
      w = screenWidth;
      h = screenHeight;
    }
    return new PortalSceneViewport(
        Math.min(x, screenWidth - w),
        Math.min(y, screenHeight - h),
        w,
        h,
        screenWidth,
        screenHeight,
        recursionDepth);
  }

  private static int targetDimension(int screenSize, int maximum, float scale) {
    if (scale >= 1.0F) return screenSize;
    int scaled = Math.round(screenSize * scale);
    return Math.min(maximum, Math.ceilDiv(Math.max(1, scaled), TARGET_TILE) * TARGET_TILE);
  }

  private static int allocationSize(int required, int previous, int maximum) {
    // A new view may stay still, so allocate only the visible tiles at first.
    if (previous < TILE) return required;
    if (required <= previous && previous <= required * 2) return Math.min(previous, maximum);

    // The frame graph can reuse attachments only at identical dimensions. Work
    // down from the main target so growing views share sizes and eventually
    // reuse the main view's attachments. Round each step down to whole tiles.
    int size = maximum;
    while (size > required) {
      int smaller = size * 2 / 3 / TILE * TILE;
      if (smaller < required) break;
      size = smaller;
    }
    return size;
  }

  Matrix4f projection(Matrix4fc original) {
    return new Matrix4f()
        .scaling((float) screenWidth / width, (float) screenHeight / height, 1)
        .m30((float) (screenWidth - 2 * x - width) / width)
        .m31((float) (screenHeight - 2 * y - height) / height)
        .mul(original);
  }

  Vector4f from(PortalSceneViewport parent) {
    return new Vector4f(
        (float) parent.width / width,
        (float) parent.height / height,
        (float) (parent.x - x) / width,
        (float) (parent.y - y) / height);
  }
}
