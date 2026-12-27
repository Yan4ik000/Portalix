package dev.portalix.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class ParticleVisibility {
  private static final double RENDER_DISTANCE = 128.0;

  private ParticleVisibility() {}

  public static int stride(Minecraft client) {
    return switch (client.options.particles().get()) {
      case ALL -> 1;
      case DECREASED -> 2;
      case MINIMAL -> 8;
    };
  }

  public static boolean inRange(AABB bounds, Vec3 camera) {
    double x = Math.max(bounds.minX - camera.x, Math.max(0.0, camera.x - bounds.maxX));
    double y = Math.max(bounds.minY - camera.y, Math.max(0.0, camera.y - bounds.maxY));
    double z = Math.max(bounds.minZ - camera.z, Math.max(0.0, camera.z - bounds.maxZ));
    return x * x + y * y + z * z <= RENDER_DISTANCE * RENDER_DISTANCE;
  }

  public static boolean visible(AABB bounds, ParticleView view) {
    return inRange(bounds, view.position()) && view.frustum().test(bounds);
  }
}
