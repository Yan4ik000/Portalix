package dev.portalix.client.portal.scene;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.portal.clip.PortalCullPlane;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class PortalOccluderTest {
  private static final Vec3 UP = new Vec3(0, 1, 0);
  private static final Vec3 SOUTH = new Vec3(0, 0, 1);
  private static final PortalCullPlane EXIT = new PortalCullPlane(0, 0, -1, 6);

  @Test void cameraRotationAndScreenJitterKeepTheEyeButBobbingCanMoveIt() {
    var projection = new Matrix4f().perspective(1, 1, .05f, 256).translateLocal(.1f, 0, 0);
    var view = new Matrix4f().rotateY(.7f);
    assertTrue(PortalOccluder.projectsFromEye(projection, view));
    assertFalse(PortalOccluder.projectsFromEye(new Matrix4f(projection).translate(.05f, 0, 0), view));
    assertFalse(PortalOccluder.projectsFromEye(projection, view.translate(0, .05f, 0)));
  }

  @Test void primaryViewReappearsAsSoonAsTheEyePassesTheWall() {
    var probe = new PortalOccluder(portal(SOUTH, UP));
    var eye = new Vec3(.5, 1, 8);
    PortalOccluder.Face wall = (block, front) -> block.getZ() == 3;
    assertTrue(find(probe, eye, null, wall));
    assertFalse(probe.occluded(new Vec3(.5, 1, 2), null, wall));
    assertTrue(find(probe, eye, null, wall));
    assertFalse(probe.occluded(eye, null, (block, front) -> block.getY() == 0));
  }

  @Test void rechecksTheEntireOpeningBeforeSkippingAView() {
    var probe = new PortalOccluder(portal(SOUTH, UP));
    Vec3 eye = new Vec3(.5, 1, 8);
    PortalOccluder.Face wall = (block, front) -> block.getZ() == 2 && front.getZ() == 3 && block.getX() == 0;
    assertTrue(find(probe, eye, EXIT, wall));
    assertTrue(probe.occluded(eye, EXIT, wall));
    assertFalse(probe.occluded(eye, EXIT, (block, front) -> wall.opaque(block, front) && block.getY() == 1));
    assertTrue(find(probe, eye, EXIT, wall));
    assertFalse(probe.occluded(eye.add(1, 0, 0), EXIT, wall));
    assertFalse(find(probe, eye, new PortalCullPlane(0, 0, -1, 2), wall));
  }

  @Test void testsTheCameraFacingSideOnEveryAxis() {
    for (var normal : new Vec3[] {new Vec3(1, 0, 0), UP, SOUTH}) {
      for (int sign : new int[] {-1, 1}) {
        var direction = normal.scale(sign);
        var portal = portal(direction, normal == UP ? SOUTH : UP);
        var eye = portal.center().add(direction.scale(8));
        var exit = new PortalCullPlane(-direction.x, -direction.y, -direction.z, 7);
        var probe = new PortalOccluder(portal);
        assertTrue(find(probe, eye, exit, (block, front) ->
            Vec3.atCenterOf(block).subtract(portal.center()).dot(direction) >= 1
                && Vec3.atCenterOf(front).subtract(Vec3.atCenterOf(block)).dot(direction) == 1));
        assertFalse(probe.occluded(eye, exit, (block, front) -> false));
      }
    }
  }

  private static PortalEndpoint portal(Vec3 normal, Vec3 up) {
    return new PortalEndpoint(TestLevel.DIMENSION, new Vec3(.5, 1, 0), normal, up, 1, 2);
  }

  private static boolean find(PortalOccluder probe, Vec3 eye, PortalCullPlane exit, PortalOccluder.Face wall) {
    for (int i = 0; i < 8; i++) if (probe.occluded(eye, exit, wall)) return true;
    return false;
  }
}
