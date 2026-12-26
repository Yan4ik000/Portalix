package dev.portalix.client.portal.audio;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.portal.audio.PortalSoundPropagation.Observer;
import dev.portalix.portal.geometry.PortalAperture;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class PortalEffectObserversTest {
  private static final Vec3 UP = new Vec3(0, 1, 0);
  private static final Vec3 FORWARD = new Vec3(0, 0, 1);

  private static Observer remote(Vec3 eye, Vec3 center, Vec3 normal) {
    var exit = new PortalEndpoint(TestLevel.DIMENSION, center, normal, UP, 1, 2);
    return new Observer(List.of(), eye, exit);
  }

  @Test void localSamplesStayLocalWhenTheExitFacesThePlayer() {
    var player = new Observer(List.of(), new Vec3(.5, 1.5, 4.5), null);
    var mirror = remote(new Vec3(.5, 1.5, -4.5), Vec3.ZERO, FORWARD);
    var distant = remote(new Vec3(160, 1.5, -4.5), new Vec3(160, 1.5, 0), FORWARD);
    var primary = new BlockPos(0, 0, 4);
    var animation = new PortalEffectObservers.Animation(List.of(player, mirror, distant), primary);
    assertFalse(animation.filtersLocal());
    var sample = new BlockPos.MutableBlockPos();
    for (int radius : new int[] {16, 32}) {
      for (int x = 1 - radius; x < radius; x++)
        for (int y = 1 - radius; y < radius; y++)
          for (int z = 1 - radius; z < radius; z++)
            assertTrue(animation.ownsLocal(sample.set(x, y, primary.getZ() + z), radius));
    }

    var count = new int[1];
    animation.animateRemote(RandomSource.create(123), (observer, x, y, z) -> {
      if (observer == distant) count[0]++;
    });
    assertTrue(count[0] > 0);
  }

  @Test void aSecondExitCanOwnOnlyTheOuterSamples() {
    var player = new Observer(List.of(), new Vec3(.5, 1.5, 4.5), null);
    var mirror = remote(new Vec3(.5, 1.5, -4.5), Vec3.ZERO, FORWARD);
    var offset = remote(new Vec3(40.5, 1.5, -4.5), new Vec3(40, 1.5, 0), FORWARD);
    var animation = new PortalEffectObservers.Animation(
        List.of(player, mirror, offset), new BlockPos(0, 0, 4));
    assertTrue(animation.filtersLocal());
    assertTrue(animation.ownsLocal(new BlockPos(15, 1, 0), 16));
    assertFalse(animation.ownsLocal(new BlockPos(31, 1, 0), 32));
  }

  @Test void aBlockCenterWithinTheExitToleranceCanBelongToTheRemoteObserver() {
    var player = new Observer(List.of(), new Vec3(-4.5, 1.5, .5), null);
    var exit = new Vec3(-.5 - PortalAperture.PLANE_EPSILON / 2, 1.5, .5);
    var other = remote(new Vec3(3, 1.5, .5), exit, new Vec3(-1, 0, 0));
    var animation = new PortalEffectObservers.Animation(List.of(player, other), new BlockPos(-5, 0, 0));
    assertTrue(animation.filtersLocal());
    assertFalse(animation.ownsLocal(new BlockPos(-1, 1, 0), 16));
  }
}
