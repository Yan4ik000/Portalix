package dev.portalix.client.mixin.traversal;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.portal.ClientPortalMovement;
import dev.portalix.client.portal.ClientProjectileMovement;
import dev.portalix.client.portal.RemotePortalInterpolation;
import dev.portalix.compat.minecraft.EntityMotion;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalEntityMovement;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
abstract class PortalRemotePositionMixin {
  @WrapOperation(method = "handleTeleportEntity",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isControlledByLocalInstance()Z"),
      require = 1, allow = 1)
  private boolean portalix$predictedPosition(Entity entity, Operation<Boolean> original) {
    return original.call(entity) || ClientProjectileMovement.ignorePosition(entity);
  }

  @WrapOperation(method = "handleMovePlayer", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/player/Player;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"))
  private Vec3 portalix$baseline(Player player, Operation<Vec3> original, ClientboundPlayerPositionPacket packet) {
    if (!packet.getRelativeArguments().isEmpty()) ClientPortalMovement.restoreTeleportFrame(player);
    portalix$correct(player);
    return original.call(player);
  }

  @WrapOperation(method = "handleMovePlayer", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/player/Player;setDeltaMovement(DDD)V"))
  private void portalix$playerMotion(Player player, double x, double y, double z, Operation<Void> original) {
    // The vanilla 1.21.1 position packet has no velocity fields.
    var correction = ClientPortalMovement.positionCorrection();
    if (correction == null) original.call(player, x, y, z);
    else {
      var velocity = correction.velocity();
      original.call(player, velocity.x, velocity.y, velocity.z);
    }
  }

  @WrapOperation(method = "handleMoveVehicle", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/Entity;absMoveTo(DDDFF)V"))
  private void portalix$vehicle(Entity entity, double x, double y, double z, float yaw, float pitch,
      Operation<Void> original) {
    portalix$correct(entity);
    original.call(entity, x, y, z, yaw, pitch);
  }

  @Unique
  private static void portalix$correct(Entity entity) {
    RemotePortalInterpolation.finishAccepted(entity);
    ClientPortalMovement.corrected(entity);
    PortalEntityMovement.cancelPredictions(entity);
    EntityMotion.cancelInterpolation(entity);
    EntityPortalState.of(entity).resetCamera();
  }

  @WrapOperation(method = "handleSetEntityMotion", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/Entity;lerpMotion(DDD)V"))
  private void portalix$motion(Entity entity, double x, double y, double z, Operation<Void> original) {
    var motion = new Vec3(x, y, z);
    if (ClientProjectileMovement.ignoreMotion(entity, motion)) return;
    var interpolation = RemotePortalInterpolation.of(entity);
    if (interpolation != null) motion = interpolation.sourceMotion(motion);
    original.call(entity, motion.x, motion.y, motion.z);
  }
}
