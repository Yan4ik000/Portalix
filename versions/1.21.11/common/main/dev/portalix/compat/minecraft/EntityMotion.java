package dev.portalix.compat.minecraft;

import dev.portalix.mixin.traversal.EntityCollisionAccessor;
import dev.portalix.mixin.traversal.LivingEntityAccessor;
import dev.portalix.mixin.traversal.PlayerAccessor;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalEntityMovement.MoveResult;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class EntityMotion {
  public static final boolean APPLIES_EFFECTS_DURING_MOVE = false;

  private EntityMotion() {}

  public static void replayMove(Entity entity, MoverType mover, Vec3 movement) {
    EntityMovementAccess.replayMove(entity, mover, movement);
  }

  public static void syncVelocity(Entity entity) {
    EntityMovementAccess.syncVelocity(entity);
  }

  public static boolean locallyControlled(Entity entity) {
    return entity.isLocalInstanceAuthoritative();
  }

  public static void stopFallFlying(Entity entity) {
    if (entity instanceof LivingEntity living && living.isFallFlying()) living.stopFallFlying();
  }

  public static void setFallDistance(Entity entity, double distance) {
    entity.fallDistance = distance;
  }

  public static boolean isMinecart(Entity entity) {
    return entity instanceof AbstractMinecart;
  }

  public static @Nullable AbstractMinecart minecartOnRails(@Nullable Entity entity) {
    return entity instanceof AbstractMinecart cart && cart.isOnRails() ? cart : null;
  }

  public static @Nullable Vec3 railPosition(AbstractMinecart cart) {
    if (!(cart.getBehavior() instanceof OldMinecartBehavior behavior)) return null;
    return behavior.getPos(cart.getX(), cart.getY(), cart.getZ());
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
        ? ((LivingEntityAccessor) player).portalix$effectiveGravity()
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
    recordArrival(entity, position);
  }

  private static void recordArrival(Entity entity, Vec3 position) {
    ((EntityCollisionAccessor) entity).portalix$recordMovement(new Entity.Movement(position, position));
  }

  public static final class PistonMovement {
    private final List<Entity.Movement> pending;
    private final MoveResult previousMove;
    private final long epoch;

    public PistonMovement(Entity entity) {
      var state = EntityPortalState.of(entity);
      pending = List.copyOf(((EntityCollisionAccessor) entity).portalix$movementRecords());
      previousMove = state.lastMove();
      epoch = state.movementRecordEpoch();
    }

    public boolean applyEffects(Entity entity, Vec3 from, Vec3 to) {
      var state = EntityPortalState.of(entity);
      var result = state.lastMove();
      if (result == null || result == previousMove
          || result.mover() != MoverType.PISTON
          || !result.beforeFeet().equals(from) || !result.afterFeet().equals(to)) return false;

      var movements = new ArrayList<Entity.Movement>(result.crossings().size() + 1);
      Vec3 start = from;
      for (var crossing : result.crossings()) {
        movements.add(new Entity.Movement(start, crossing.beforeFeet()));
        start = crossing.afterFeet();
      }
      movements.add(new Entity.Movement(start, to));
      var access = (EntityCollisionAccessor) entity;
      var records = access.portalix$movementRecords();
      records.clear();
      if (state.movementRecordEpoch() == epoch) records.addAll(pending);
      // Tick-end effects start at the arrival without tracing the teleport.
      recordArrival(entity, to);
      MovementEffects.piston(access, movements);
      return true;
    }
  }

  public static void prepareTracking(Entity entity) {
    EntityMovementAccess.prepareTracking(entity);
    if (entity instanceof AbstractMinecart minecart
        && minecart.getBehavior() instanceof NewMinecartBehavior behavior)
      behavior.lerpSteps.clear();
  }

  public static Vec3 previousRenderPosition(Entity entity) {
    return entity.oldPosition();
  }

  public static Vec3 playerDirection(Player player, float partialTick) {
    return Vec3.directionFromRotation(player.getXRot(partialTick), player.getYRot(partialTick));
  }

  public static void place(Entity entity, Vec3 position, float yaw, float pitch, Vec3 velocity) {
    entity.snapTo(position, yaw, pitch);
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
