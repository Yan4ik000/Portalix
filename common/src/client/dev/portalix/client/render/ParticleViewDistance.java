package dev.portalix.client.render;

import net.minecraft.world.phys.Vec3;

public interface ParticleViewDistance {
  boolean portalix$withinViewDistance(Vec3 observer);

  void portalix$viewDistanceSquared(double distance);
}
