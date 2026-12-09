package dev.portalix.client.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.core.PositionAndRotation;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.PositionStep;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class RemotePortalInterpolationTest {
  private final PositionAndRotation landing = PositionAndRotation.of(
      new Vec3(16.38471, 90.12507, 10.21043), 231.4F, -23.11F);

  @Test
  void nativeRelativeLandingSharesTheCrossingPose() {
    var codec = new VecDeltaCodec();
    var previous = new Vec3(15.857, 90.12491, 12.234);
    codec.setBase(previous);
    var path = PositionPath.stepped(List.of(new PositionStep(landing.position(), 1)));
    var decoded = codec.tryEncode(path).decode(codec);
    float yaw = Mth.unpackDegrees(Mth.packDegrees(landing.yRot()));
    float pitch = Mth.unpackDegrees(Mth.packDegrees(landing.xRot()));

    assertNotEquals(landing.position(), decoded.endPosition());
    assertEquals(previous.y, decoded.endPosition().y);
    assertNotEquals(landing.yRot(), yaw);
    assertTrue(RemotePortalInterpolation.repeatsLanding(landing, decoded, yaw, pitch, true));
    assertTrue(RemotePortalInterpolation.repeatsLanding(landing, path, landing.yRot(), landing.xRot(), true));
    assertTrue(RemotePortalInterpolation.repeatsLanding(landing, null, yaw, pitch, true));
  }

  @Test
  void preservesFurtherMovementAndRotation() {
    var next = landing.position().add(.3, 0, .15);
    var samePoseAtLaterTick = PositionPath.stepped(List.of(new PositionStep(landing.position(), 2)));
    var followUpStep = PositionPath.stepped(List.of(new PositionStep(next, 1)));
    var path = PositionPath.stepped(List.of(new PositionStep(next, 1), new PositionStep(landing.position(), 1)));

    assertFalse(RemotePortalInterpolation.repeatsLanding(landing, samePoseAtLaterTick, 0, 0, false));
    assertFalse(RemotePortalInterpolation.repeatsLanding(landing, followUpStep, 0, 0, false));
    assertFalse(RemotePortalInterpolation.repeatsLanding(landing, path, 0, 0, false));
    assertFalse(RemotePortalInterpolation.repeatsLanding(landing, null, 30, landing.xRot(), true));
  }
}
