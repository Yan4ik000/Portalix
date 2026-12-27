package dev.portalix.mixin.traversal;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.portalix.compat.minecraft.ServerPlayerMotion;
import java.util.List;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class PortalNativeMovementValidationMixin extends ServerCommonPacketListenerImpl {
  @Shadow public ServerPlayer player;

  protected PortalNativeMovementValidationMixin(
      MinecraftServer server, Connection connection, CommonListenerCookie cookie) {
    super(server, connection, cookie);
  }

  @Shadow
  private boolean shouldCheckPlayerMovement(boolean fallFlying) {
    throw new AssertionError();
  }

  @Shadow
  private static double clampHorizontal(double value) {
    throw new AssertionError();
  }

  @Shadow
  private static double clampVertical(double value) {
    throw new AssertionError();
  }

  @Inject(
      method = "handlePlayerPositionChange",
      at = @At("HEAD"),
      cancellable = true, require = 1, allow = 1)
  private void portalix$playerMovementBudget(
      double x, double y, double z, float yaw, float pitch, boolean onGround,
      boolean horizontalCollision, CallbackInfo ci, @Share("before") LocalRef<Vec3> before) {
    before.set(player.position());
    if (!ServerPlayerMotion.checksNativePlayerMovement(player)) return;
    var target = new Vec3(clampHorizontal(x), clampVertical(y), clampHorizontal(z));
    boolean fallFlying = player.isFallFlying();
    boolean checkDistance = player.level().tickRateManager().runsNormally()
        && shouldCheckPlayerMovement(fallFlying);
    if (!ServerPlayerMotion.acceptNativeMovement(player, player, target, fallFlying, checkDistance)) {
      ServerPlayerMotion.synchronizePosition(player, List.of());
      ci.cancel();
    }
  }

  @Inject(
      method = "handleMoveVehicle",
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;clampHorizontal(D)D", ordinal = 0),
      cancellable = true, require = 1, allow = 1)
  private void portalix$vehicleMovementBudget(ServerboundMoveVehiclePacket packet, CallbackInfo ci) {
    var vehicle = player.getRootVehicle();
    if (!ServerPlayerMotion.checksNativeMovement(player, vehicle)) return;
    Vec3 position = packet.movingTo().position();
    var target = new Vec3(clampHorizontal(position.x),
        clampVertical(position.y), clampHorizontal(position.z));
    if (!ServerPlayerMotion.acceptNativeMovement(player, vehicle, target, false, !isSingleplayerOwner())) {
      player.connection.send(ClientboundMoveVehiclePacket.fromEntity(vehicle));
      ci.cancel();
    }
  }

  @Inject(method = "handleAcceptTeleportPacket", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;handlePlayerPositionChange(DDDFFZZ)V"),
      require = 1, allow = 1)
  private void portalix$rebaseAfterTeleport(CallbackInfo ci) {
    // The acknowledgement supplies movement from the position the server just installed.
    ServerPlayerMotion.rebaseMovementBudget(player, player);
  }

  @Definition(id = "player", field =
      "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;player:Lnet/minecraft/server/level/ServerPlayer;")
  @Definition(id = "getDeltaMovement", method =
      "Lnet/minecraft/server/level/ServerPlayer;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;")
  @Definition(id = "lengthSqr", method = "Lnet/minecraft/world/phys/Vec3;lengthSqr()D")
  @Expression("this.player.getDeltaMovement().lengthSqr()")
  @ModifyExpressionValue(method = "handlePlayerPositionChange", at = @At("MIXINEXTRAS:EXPRESSION"),
      require = 1, allow = 1)
  private double portalix$trustedPlayerImpulse(double original,
      @Share("nativeImpulse") LocalDoubleRef impulse) {
    return portalix$trustedTickImpulse(original, impulse);
  }

  @Definition(id = "vehicle", local = @Local(type = Entity.class, name = "vehicle"))
  @Definition(id = "getDeltaMovement", method =
      "Lnet/minecraft/world/entity/Entity;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;")
  @Definition(id = "lengthSqr", method = "Lnet/minecraft/world/phys/Vec3;lengthSqr()D")
  @Expression("vehicle.getDeltaMovement().lengthSqr()")
  @ModifyExpressionValue(method = "handleMoveVehicle", at = @At("MIXINEXTRAS:EXPRESSION"),
      require = 1, allow = 1)
  private double portalix$trustedVehicleImpulse(double original,
      @Share("nativeImpulse") LocalDoubleRef impulse) {
    return portalix$trustedTickImpulse(original, impulse);
  }

  @Unique
  private double portalix$trustedTickImpulse(double original, LocalDoubleRef impulse) {
    impulse.set(original);
    return ServerPlayerMotion.validatedNativeImpulse(player, original);
  }

  @WrapOperation(
      method = "handlePlayerPositionChange",
      at = @At(value = "INVOKE", ordinal = 1, target =
          "Lnet/minecraft/server/level/ServerChunkCache;move(Lnet/minecraft/server/level/ServerPlayer;)V"),
      require = 1, allow = 1)
  private void portalix$observePlayerMotion(ServerChunkCache chunks, ServerPlayer player, Operation<Void> original,
      @Share("before") LocalRef<Vec3> before) {
    var start = before.get();
    ServerPlayerMotion.withAcceptedMovement(player, player, start.x, start.y, start.z, () -> original.call(chunks, player));
  }

  @WrapOperation(
      method = "handleMoveVehicle",
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/server/level/ServerChunkCache;move(Lnet/minecraft/server/level/ServerPlayer;)V"),
      require = 1, allow = 1)
  private void portalix$observeVehicleMotion(ServerChunkCache chunks, ServerPlayer player, Operation<Void> original,
      @Local(name = "vehicle") Entity vehicle,
      @Local(name = "oldX") double x, @Local(name = "oldY") double y, @Local(name = "oldZ") double z) {
    ServerPlayerMotion.withAcceptedMovement(player, vehicle, x, y, z, () -> original.call(chunks, player));
  }

  @WrapOperation(
      method = {"handlePlayerPositionChange", "handleMoveVehicle"},
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;handlePlayerKnownMovement(Lnet/minecraft/world/phys/Vec3;)V"),
      require = 2, allow = 2)
  private void portalix$recordNativeMovement(
      ServerGamePacketListenerImpl listener, Vec3 movement, Operation<Void> original,
      @Share("nativeImpulse") LocalDoubleRef impulse) {
    original.call(listener, ServerPlayerMotion.recordNativeMovement(player, movement, impulse.get()));
  }
}
