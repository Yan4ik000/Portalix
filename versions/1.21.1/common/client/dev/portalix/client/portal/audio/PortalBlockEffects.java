package dev.portalix.client.portal.audio;

import dev.portalix.portal.audio.PortalSoundPropagation.Observer;
import dev.portalix.portal.geometry.PortalAperture;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.Block;

// ClientLevel animates blocks, but LevelRenderer decides which particles are actually created.
public final class PortalBlockEffects {
  private static final ThreadLocal<Observer> OBSERVER = new ThreadLocal<>();

  private PortalBlockEffects() {}

  public static void animateRemote(
      ClientLevel level, PortalEffectObservers.Animation animation, Block marker) {
    animation.animateRemote(level, marker, OBSERVER);
  }

  public static boolean visible(double x, double y, double z) {
    var observer = OBSERVER.get();
    return observer == null || PortalAperture.signedDistance(observer.exit(), x, y, z)
        >= -PortalAperture.PLANE_EPSILON;
  }
}
