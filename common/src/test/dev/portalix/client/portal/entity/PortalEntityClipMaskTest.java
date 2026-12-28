package dev.portalix.client.portal.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class PortalEntityClipMaskTest {
  private static final Vec3 EYE = new Vec3(13, 64, 21);

  @Test void theSourceKeepsAFlatFaceRestingOnThePortalPlane() {
    var face = wall(0);
    var source = new PortalEntityClipMask(face, face.center().add(0, 0, .5), false, false, false);
    var replica = new PortalEntityClipMask(face, face.center().add(0, 0, -.5), true, false, false);
    // The two views round camera-relative vertices independently.
    float error = Math.ulp(4.0f);
    assertTrue(-error >= source.bias());
    assertTrue(error < replica.bias());
    assertEquals(source.bias(), -replica.bias());
  }

  @Test void rejectsReplicasWhoseEntireProjectionStaysOutsideTheView() {
    for (int side : new int[] {-1, 1}) {
      var exit = wall(side * 2);
      var anchor = exit.center().add(0, 0, -.5);
      assertFalse(PortalEntityClipMask.replicaInView(exit, anchor, EYE, projection()));
      assertTrue(PortalEntityClipMask.replicaInView(exit, anchor, EYE, projection().rotateY(side * 1.2f)));
    }
  }

  @Test void anItemCanReachIntoViewFromAnOffscreenOpening() {
    var exit = wall(2);
    var anchor = exit.center().add(1.75, 0, -.5);
    // A ray through the left edge reaches the centre of the image in front of the eye.
    var edge = exit.center().add(-.5, 0, 0);
    var point = edge.add(edge.subtract(anchor).scale(2.0 / 3)).subtract(EYE);
    assertTrue(projection().testPoint((float) point.x, (float) point.y, (float) point.z));
    assertTrue(PortalEntityClipMask.replicaInView(exit, anchor, EYE, projection()));
  }

  @Test void touchingTheScreenOrThePortalPlaneKeepsTheReplica() {
    var exit = wall(1.25);
    assertTrue(PortalEntityClipMask.replicaInView(exit, exit.center().add(0, 0, -.5), EYE, projection()));
    var outside = wall(2);
    assertTrue(PortalEntityClipMask.replicaInView(outside, outside.center(), EYE, projection()));
  }

  private static PortalEndpoint wall(double x) {
    return new PortalEndpoint(TestLevel.DIMENSION, EYE.add(x, 0, -.5), new Vec3(0, 0, 1), new Vec3(0, 1, 0), 1, 2);
  }

  private static Matrix4f projection() {
    return new Matrix4f().perspective((float) (Math.PI / 2), 1.5f, .05f, 64);
  }
}
