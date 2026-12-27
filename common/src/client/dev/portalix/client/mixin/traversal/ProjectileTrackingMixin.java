package dev.portalix.client.mixin.traversal;

import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.portal.ClientProjectileMovement;
import dev.portalix.portal.traversal.EntityPortalState;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ProjectileTrackingMixin {
  @Inject(method = "handleMoveEntity", cancellable = true, at = @At(value = "INVOKE",
      target = "Lnet/minecraft/network/protocol/game/ClientboundMoveEntityPacket;hasPosition()Z"))
  private void portalix$rotation(ClientboundMoveEntityPacket packet, CallbackInfo ci, @Local Entity entity) {
    if (!packet.hasPosition() && EntityPortalState.of(entity).hasPredictions()) ci.cancel();
  }

  // Skipping the decode would shift every subsequent relative packet by the ignored delta.
  @Inject(method = "handleMoveEntity", cancellable = true, at = @At(value = "INVOKE",
      target = "Lnet/minecraft/network/protocol/game/VecDeltaCodec;setBase(Lnet/minecraft/world/phys/Vec3;)V",
      shift = At.Shift.AFTER))
  private void portalix$position(ClientboundMoveEntityPacket packet, CallbackInfo ci, @Local Entity entity) {
    if (ClientProjectileMovement.ignoreRelativePosition(entity)) ci.cancel();
  }
}
