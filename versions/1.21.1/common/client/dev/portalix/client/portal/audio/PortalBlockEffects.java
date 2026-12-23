package dev.portalix.client.portal.audio;

import dev.portalix.portal.audio.PortalSoundPropagation.Observer;
import dev.portalix.portal.geometry.PortalAperture;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;

// ClientLevel animates blocks, but LevelRenderer decides which particles are actually created.
public final class PortalBlockEffects {
  private static final ThreadLocal<Observer> OBSERVER = new ThreadLocal<>();

  private PortalBlockEffects() {}

  public static void animateRemote(
      ClientLevel level, PortalEffectObservers.Animation animation, Block marker) {
    var pos = new BlockPos.MutableBlockPos();
    var random = RandomSource.create();
    try {
      animation.animateRemote(level.getRandom(), (observer, bx, by, bz) -> {
        OBSERVER.set(observer);
        // A radius of one keeps vanilla's block, fluid and ambient effects at the chosen position.
        level.doAnimateTick(bx, by, bz, 1, random, marker, pos);
      });
    } finally {
      OBSERVER.remove();
    }
  }

  public static boolean visible(double x, double y, double z) {
    var observer = OBSERVER.get();
    return observer == null || PortalAperture.signedDistance(observer.exit(), x, y, z)
        >= -PortalAperture.PLANE_EPSILON;
  }
}
