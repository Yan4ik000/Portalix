package dev.portalix.client.render;

public enum ShotParticleMaterial {
  FIBER(1, false),
  MUZZLE(15, true),
  GLOW(1, true),
  MISSED_IMPACT(3, true);

  final int overbright;
  final boolean tinted;

  ShotParticleMaterial(int overbright, boolean tinted) {
    this.overbright = overbright;
    this.tinted = tinted;
  }
}
