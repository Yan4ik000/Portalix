package dev.portalix.client.compat.minecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.phys.Vec3;

public final class MinecraftEntityMotion {
  private MinecraftEntityMotion() {}

  public static float partial(Minecraft client) {
    return client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
  }

  public static float modelYaw(Entity entity, float delta) {
    // The experimental minecart renderer uses the opposite yaw convention.
    return entity instanceof AbstractMinecart cart && cart.getBehavior() instanceof NewMinecartBehavior ? delta : -delta;
  }

  public static Vec3 feet(Entity entity, float partial) {
    if (entity instanceof AbstractMinecart cart
        && cart.getBehavior() instanceof NewMinecartBehavior behavior && behavior.cartHasPosRotLerp())
      return behavior.getCartLerpPosition(partial);
    Vec3 feet = entity.oldPosition().lerp(entity.position(), partial);
    if (entity.getVehicle() instanceof AbstractMinecart cart
        && cart.getBehavior() instanceof NewMinecartBehavior behavior && behavior.cartHasPosRotLerp())
      feet = feet.add(behavior.getCartLerpPosition(partial)
          .subtract(cart.oldPosition().lerp(cart.position(), partial)));
    return feet;
  }
}
