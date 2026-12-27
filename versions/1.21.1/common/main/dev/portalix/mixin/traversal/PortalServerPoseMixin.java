package dev.portalix.mixin.traversal;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.portalix.compat.minecraft.ServerPlayerMotion;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalPassagePose;
import dev.portalix.server.PortalServerEvents;
import dev.portalix.server.portal.PlayerPortalMoveState;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.Util;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class PortalServerPoseMixin {
  @Shadow public ServerPlayer player;
  @Unique private boolean portalix$positionCorrection;

  // Paper delegates to internalTeleport after firing the event. Observe only the committed move.
  @Inject(
      method = {"teleport(DDDFFLjava/util/Set;)V", "internalTeleport(DDDFFLjava/util/Set;)V"},
      at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, target =
          "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;awaitingPositionFromClient:Lnet/minecraft/world/phys/Vec3;"),
      require = 1, allow = 1)
  private void portalix$rememberPositionCorrection(CallbackInfo ci,
      @Share("replacingCorrection") LocalBooleanRef replacingCorrection) {
    replacingCorrection.set(portalix$positionCorrection && ServerPlayerMotion.awaitingTeleport(player));
    portalix$positionCorrection = ServerPlayerMotion.synchronizingPosition(player);
  }

  @Inject(method = "updateAwaitingTeleport", at = @At("HEAD"), cancellable = true)
  private void portalix$awaitPositionCorrection(CallbackInfoReturnable<Boolean> ci) {
    // TCP delivers the bundle; old queued movement must not invalidate its pending acknowledgement.
    if (portalix$positionCorrection && ServerPlayerMotion.awaitingTeleport(player)) ci.setReturnValue(true);
  }

  @WrapOperation(
      method = {"teleport(DDDFFLjava/util/Set;)V", "internalTeleport(DDDFFLjava/util/Set;)V"},
      at = {
          @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;absMoveTo(DDDFF)V"),
          @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;moveTo(DDDFF)V")
      },
      require = 1, allow = 1)
  private void portalix$preserveAuthoritativePosition(ServerPlayer player,
      double x, double y, double z, float yaw, float pitch, Operation<Void> original) {
    // A correction sends the current server pose. Teleporting it again clears pending block effects.
    if (!ServerPlayerMotion.synchronizingPosition(player)) original.call(player, x, y, z, yaw, pitch);
  }

  @WrapOperation(
      method = {"teleport(DDDFFLjava/util/Set;)V", "internalTeleport(DDDFFLjava/util/Set;)V"},
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"),
      require = 1, allow = 1)
  private void portalix$atomicPositionUpdates(
      ServerGamePacketListenerImpl listener, Packet<? super ClientGamePacketListener> packet,
      Operation<Void> original, @Share("replacingCorrection") LocalBooleanRef replacingCorrection) {
    var outgoing = ServerPlayerMotion.teleportPacket(player, packet, replacingCorrection.get());
    if (outgoing != null) original.call(listener, outgoing);
    if (!portalix$positionCorrection) PortalServerEvents.resetCamera(player);
  }

  @Inject(method = "tick", at = @At("TAIL"))
  private void portalix$synchronizeMovementClock(CallbackInfo ci) {
    var subject = player.getRootVehicle();
    if (subject != player && subject.getControllingPassenger() != player) return;
    var replay = PlayerPortalMoveState.of(player);
    if (!replay.continuesMovement(subject)
        && !PortalPassagePose.compact(subject) && !PlayerPortalVisibility.of(player).hasReadyLinks()) return;
    var probe = replay.clockProbe(Util.getMillis());
    if (probe != null) player.connection.send(probe);
  }

  @Inject(
      method = "tick",
      at =
          @At(
              value = "INVOKE",
              target = "Lnet/minecraft/server/level/ServerPlayer;absMoveTo(DDDFF)V",
              shift = At.Shift.AFTER),
      require = 1,
      allow = 1)
  private void portalix$poseAfterMovement(CallbackInfo ci) {
    PlayerPortalMoveState.of(player).nativeBaselineRefreshed();
    ServerPlayerMotion.updatePose(player);
    EntityPortalState.of(player).cameraHistory().discardThrough(player.tickCount - 1);
  }
}
