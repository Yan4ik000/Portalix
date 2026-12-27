package dev.portalix.compat.minecraft;

import dev.portalix.mixin.traversal.PlayerAccessor;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class EntityMotion {
  public static final boolean APPLIES_EFFECTS_DURING_MOVE = true;

  private EntityMotion() {}

  public static void replayMove(Entity entity, MoverType mover, Vec3 movement) {
    EntityMovementAccess.replayMove(entity, mover, movement);
  }

  public static void syncVelocity(Entity entity) {
    EntityMovementAccess.syncVelocity(entity);
  }

  public static boolean locallyControlled(Entity entity) {
    return entity.isControlledByLocalInstance();
  }

  public static void stopFallFlying(Entity entity) {
    if (entity instanceof Player player && player.isFallFlying()) player.stopFallFlying();
  }

  public static void setFallDistance(Entity entity, double distance) {
    entity.fallDistance = (float) distance;
  }

  public static boolean isMinecart(Entity entity) {
    return entity instanceof AbstractMinecart;
  }

  public static @Nullable AbstractMinecart minecartOnRails(@Nullable Entity entity) {
    return entity instanceof AbstractMinecart cart && cart.isOnRails() ? cart : null;
  }

  public static @Nullable Vec3 railPosition(AbstractMinecart cart) {
    return cart.getPos(cart.getX(), cart.getY(), cart.getZ());
  }

  public static double stepGravity(Entity entity, MoverType mover, Vec3 velocity, Vec3 movement) {
    return entity instanceof Player player
            && !player.onGround()
            && !player.isFallFlying()
            && !player.getAbilities().flying
            && !player.isInWater()
            && !player.isInLava()
            && !player.hasEffect(MobEffects.LEVITATION)
            && (mover == MoverType.SELF || mover == MoverType.PLAYER)
            && velocity.distanceToSqr(movement) < 1e-12
        ? velocity.y <= 0 && player.hasEffect(MobEffects.SLOW_FALLING)
            ? Math.min(player.getGravity(), 0.01) : player.getGravity()
        : 0;
  }

  public static Vec3 backOffFromEdge(Player player, Vec3 movement, MoverType mover) {
    return ((PlayerAccessor) player).portalix$backOffFromEdge(movement, mover);
  }

  public static float airDrag(Player player) {
    return player.shouldDiscardFriction() ? 1 : EntityMovementAccess.airDrag(player);
  }

  public static void setArrivalPosition(Entity entity, Vec3 position) {
    entity.setPos(position);
  }

  public static void prepareTracking(Entity entity) {
    EntityMovementAccess.prepareTracking(entity);
  }

  public static Vec3 previousRenderPosition(Entity entity) {
    return new Vec3(entity.xOld, entity.yOld, entity.zOld);
  }

  public static Vec3 playerDirection(Player player, float partialTick) {
    return Vec3.directionFromRotation(Mth.lerp(partialTick, player.xRotO, player.getXRot()),
        Mth.rotLerp(partialTick, player.yRotO, player.getYRot()));
  }

  public static void place(Entity entity, Vec3 position, float yaw, float pitch, Vec3 velocity) {
    entity.moveTo(position, yaw, pitch);
    entity.setDeltaMovement(velocity);
  }

  public static void snap(Entity entity, Vec3 position, float yaw, float pitch, Vec3 velocity) {
    cancelInterpolation(entity);
    place(entity, position, yaw, pitch, velocity);
    entity.setOldPosAndRot();
  }

  public static void cancelInterpolation(Entity entity) {
    EntityMovementAccess.cancelInterpolation(entity);
  }
}
