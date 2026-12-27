package dev.portalix.client.compat.minecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class MinecraftEntityMotion {
  private MinecraftEntityMotion() {}

  public static float partial(Minecraft client) {
    return client.getTimer().getGameTimeDeltaPartialTick(false);
  }

  public static float modelYaw(Entity entity, float delta) {
    return -delta;
  }

  public static Vec3 feet(Entity entity, float partial) {
    return entity.getPosition(partial);
  }
}
