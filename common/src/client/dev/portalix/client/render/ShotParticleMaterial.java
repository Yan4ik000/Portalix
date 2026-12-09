package dev.portalix.client.render;

public enum ShotParticleMaterial {
  PROJECTILE(1, false),
  MUZZLE(15, true),
  PORTAL_IMPACT(1, true),
  MISSED_IMPACT(3, true);

  final int overbright;
  final boolean tinted;

  ShotParticleMaterial(int overbright, boolean tinted) {
    this.overbright = overbright;
    this.tinted = tinted;
  }
}
