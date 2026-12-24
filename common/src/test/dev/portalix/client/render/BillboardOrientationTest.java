package dev.portalix.client.render;

import static org.junit.jupiter.api.Assertions.*;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class BillboardOrientationTest {
  @Test void glowStaysInOnePlaneAlongTheBeamAsTheGunMoves() {
    var axis = new Vector3f(.1f, .2f, -1);
    for (float hand : new float[]{-1, 1}) {
      var view = new Matrix4f().translate(hand, -1, -4).rotateY(.5f).scale(hand * 2, 2, 1);
      var facing = new BillboardOrientation(view);
      var right = new Vector3f();
      var up = new Vector3f();
      var start = new Vector3f(1, 0, 0);
      facing.along(start, axis, right, up);
      var side = new Vector3f(right);
      for (float offset : new float[]{0, 1, 3}) {
        var center = new Vector3f(start).fma(offset, axis);
        facing.along(center, axis, right, up);
        assertEquals(0, side.distance(right), 1e-5);
        assertEquals(0, new Vector3f(up).cross(axis).length(), 1e-5);
        var ray = view.transformPosition(center).normalize();
        var across = view.transformDirection(new Vector3f(right));
        var along = view.transformDirection(new Vector3f(up));
        assertEquals(0, across.dot(ray), 1e-5);
        assertEquals(across.length(), along.cross(ray).length(), 1e-5);
      }
    }
  }

  @Test void endOnBeamFacesTheCamera() {
    var facing = new BillboardOrientation(new Matrix4f());
    var right = new Vector3f();
    var up = new Vector3f();
    facing.along(new Vector3f(0, 0, -3), new Vector3f(0, 0, 1), right, up);
    assertEquals(1, right.length(), 1e-6);
    assertEquals(1, up.length(), 1e-6);
    assertEquals(1, Math.abs(right.cross(up).z), 1e-6);
  }
}
