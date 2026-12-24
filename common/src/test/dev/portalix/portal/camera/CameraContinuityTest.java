package dev.portalix.portal.camera;

import static org.junit.jupiter.api.Assertions.*;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

class CameraContinuityTest {
  @Test void correctionStartsAtTheMappedOrientationAndEndsUprightEvenWithInput() {
    for (boolean orbit : new boolean[] {false, true}) {
      for (int quarter = 0; quarter < 4; quarter++) {
        for (int sign : new int[] {-1, 1}) {
          var portal = new Quaternionf().rotationYXZ((float) (quarter * Math.PI / 2),
              (float) (sign * Math.PI / 2), 0);
          for (float pitch : new float[] {-90, -42, 0, 36, 90}) {
            var controller = new PortalCameraReorientation(orbit);
            controller.resetView(17, pitch);
            var expected = portal.mul(controller.orientation(), new Quaternionf());
            controller.teleport(new Matrix3f().rotation(portal));
            assertEquals(1, Math.abs(expected.dot(controller.orientation())), 1e-5);
            for (int i = 0; i < 300; i++) {
              var before = controller.orientation();
              if (i < 18) controller.mouse(1.25, .125);
              controller.update(1 / 60f);
              var after = controller.orientation();
              assertEquals(1, after.lengthSquared(), 1e-5);
              assertTrue(Math.abs(before.dot(after)) > .95, "Roll snapped at frame " + i);
            }
            assertFalse(controller.active());
            var angles = controller.angles();
            assertTrue(Math.abs(angles.pitch()) <= 90);
            var upright = PortalLookAngles.rotation(angles.yaw(), angles.pitch());
            assertEquals(1, Math.abs(controller.orientation().dot(upright)), 1e-5);
          }
        }
      }
    }
  }

  @Test void frozenTimeCannotAdvanceCameraCorrection() {
    var camera = new PortalCameraReorientation();
    camera.resetView(15, -18);
    camera.teleport(new Matrix3f().rotationZ(1.1f));
    var start = camera.orientation();
    camera.update(0);
    camera.update(-1);
    assertEquals(start, camera.orientation());
  }
}
