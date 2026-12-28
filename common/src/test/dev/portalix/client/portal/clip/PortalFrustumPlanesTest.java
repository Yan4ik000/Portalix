package dev.portalix.client.portal.clip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class PortalFrustumPlanesTest {
  private static final float[][] ANGLES = {{0, 0, 0}, {90, 35, 0}};

  @Test void preparedSectionsCoverTheWholeCameraCellAcrossZero() {
    var low = new Vec3(-8, 64, 0);
    var high = new Vec3(-.001, 71.999, 7.999);
    assertEquals(low, PortalFrustumPlanes.preparationCell(low));
    assertEquals(low, PortalFrustumPlanes.preparationCell(high));
    assertEquals(new Vec3(0, 72, -8), PortalFrustumPlanes.preparationCell(new Vec3(0, 72, -.001)));

    var projection = new Matrix4f().perspective(radians(70), 16f / 9, .05f, 128);
    var intersection = PortalFrustumPlanes.set(new FrustumIntersection(), projection);
    for (int corner = 0; corner < 8; corner++) {
      var eye = new Vec3((corner & 1) == 0 ? low.x : high.x,
          (corner & 2) == 0 ? low.y : high.y, (corner & 4) == 0 ? low.z : high.z);
      for (int x = -64; x <= 64; x += 16) {
        for (int z = -64; z <= 16; z += 16) {
          int prepared = PortalFrustumPlanes.intersectPreparationCell(
              intersection, low, x, 64, z, x + 16, 80, z + 16);
          float dx = (float) (x - eye.x);
          float dy = (float) (64 - eye.y);
          float dz = (float) (z - eye.z);
          if (intersection.testAab(dx, dy, dz, dx + 16, dy + 16, dz + 16))
            assertTrue(prepared == FrustumIntersection.INSIDE || prepared == FrustumIntersection.INTERSECT);
        }
      }
    }
  }

  @Test void infinitePlaneStillAllowsTheCameraCubeInside() {
    var projection = new Matrix4f().perspective(radians(70), 16f / 9, .05f, 128);
    assertFalse(PortalFrustumPlanes.hasInfiniteDepth(projection));
    for (int sign : new int[] {1, -1}) {
      projection.m22(sign * projection.m23()).m32(-sign * .1f);
      assertTrue(PortalFrustumPlanes.hasInfiniteDepth(projection));
      var frustum = PortalFrustumPlanes.set(new FrustumIntersection(), projection);
      assertEquals(FrustumIntersection.INSIDE, frustum.intersectAab(-4, -4, -20, 4, 4, -12));
    }
  }

  @Test void frustumClassificationMatchesTheProjectedView() {
    var intersection = new FrustumIntersection();
    for (boolean zeroToOne : new boolean[] {false, true}) {
      for (float[] angles : ANGLES) {
        var orientation = new Quaternionf().rotationYXZ(radians(angles[0]), radians(angles[1]), radians(angles[2]));
        var view = new Matrix4f().rotation(new Quaternionf(orientation).conjugate());
        var matrix = new Matrix4f().perspective(radians(70), 16f / 9, .05f, 128, zeroToOne).mul(view);
        PortalFrustumPlanes.set(intersection, matrix);
        var normalized = new FrustumIntersection(matrix);
        for (float z : new float[] {-10, -1, 1}) {
          for (float x : new float[] {-50, 0, 50}) {
            var point = orientation.transform(new Vector3f(x, .7f, z));
            var clip = matrix.transform(new Vector4f(point, 1));
            boolean inClip = clip.x >= -clip.w && clip.x <= clip.w && clip.y >= -clip.w && clip.y <= clip.w
                && clip.z >= -clip.w && clip.z <= clip.w;
            assertEquals(inClip, intersection.testPoint(point),
                "Point classification follows the actual native clip half-spaces");
            assertEquals(normalized.intersectAab(point.x - .23f, point.y - .17f, point.z - .31f,
                    point.x + .23f, point.y + .17f, point.z + .31f),
                intersection.intersectAab(point.x - .23f, point.y - .17f, point.z - .31f,
                    point.x + .23f, point.y + .17f, point.z + .31f),
                "AABB visibility follows the projected view");
          }
        }
      }
    }
  }

  private static float radians(float degrees) {
    return (float) Math.toRadians(degrees);
  }
}
