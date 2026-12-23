package dev.portalix.client.compat.minecraft;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class MinecraftCamera {
  private MinecraftCamera() {}

  public static Vec3 position(Minecraft client) {
    return position(MinecraftRenderAccess.camera(client));
  }

  public static Vec3 position(Camera camera) {
    return camera.getPosition();
  }

  public static Entity entity(Camera camera) {
    return camera.getEntity();
  }
}
