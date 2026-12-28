package dev.portalix.client.compat.iris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class ShadowCasterVisibilityTest {
  @Test void reusesStableBoxesButRechecksTheShadowEdge() {
    float[][] planes = {{1, 0, 0, 0}};
    var first = ShadowCasterVisibility.prepare(null, planes, 1);
    var next = ShadowCasterVisibility.prepare(first, planes, 1);
    var calls = new int[1];
    ShadowCasterVisibility.Test check = (x0, y0, z0, x1, y1, z1) -> {
      calls[0]++;
      return x1 < 0 ? 0 : x0 >= 0 ? 1 : 2;
    };
    assertEquals(0, next.classify(check, -32, 0, 0, -16, 16, 16));
    next = ShadowCasterVisibility.prepare(next, planes, 1);
    assertEquals(0, next.classify(check, -32, 0, 0, -16, 16, 16));
    int warm = calls[0];
    next = ShadowCasterVisibility.prepare(next, planes, 1);
    assertEquals(0, next.classify(check, -31.5f, 0, 0, -15.5f, 16, 16));
    assertEquals(warm, calls[0]);
    for (int i = 0; i < 2; i++) {
      next = ShadowCasterVisibility.prepare(next, planes, 1);
      assertEquals(0, next.classify(check, -16, 0, 0, -.25f, 16, 16));
    }
    var moved = ShadowCasterVisibility.prepare(next, new float[][] {{1, 0, 0, .5f}}, 1);
    assertEquals(2, moved.classify((a, b, c, d, e, f) -> d < -.5f ? 0 : 2, -16, 0, 0, -.25f, 16, 16));
  }

  @Test void cameraAndLightMotionMatchFreshFrustumTests() {
    var random = new Random(231);
    var calls = new int[1];
    ShadowCasterVisibility cache = null;
    for (int frame = 0; frame < 60; frame++) {
      var matrix = new Matrix4f().ortho(-90, 90, -140, 140, -250, 250)
          .rotateY((frame / 30) * 1.3f + frame * .00005f).rotateX(.3f);
      var planes = new float[6][];
      for (int i = 0; i < 6; i++) {
        var plane = matrix.frustumPlane(i, new Vector4f());
        planes[i] = new float[] {plane.x, plane.y, plane.z, plane.w};
      }
      cache = ShadowCasterVisibility.prepare(cache, planes, planes.length);
      var frustum = new FrustumIntersection(matrix);
      ShadowCasterVisibility.Test check = (x0, y0, z0, x1, y1, z1) -> {
        calls[0]++;
        return frustum.intersectAab(x0, y0, z0, x1, y1, z1);
      };
      for (int x = -8; x < 8; x++) {
        for (int z = -8; z < 8; z++) {
          float left = 16 * x + random.nextFloat() * .95f;
          float near = 16 * z + random.nextFloat() * .95f;
          float right = left + 16;
          float far = near + 16;
          assertEquals(frustum.intersectAab(left, 0, near, right, 16, far),
              cache.classify(check, left, 0, near, right, 16, far));
        }
      }
    }
    assertTrue(calls[0] < 60 * 16 * 16);
  }
}
