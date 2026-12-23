package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.portal.traversal.PortalPassagePose;
import dev.portalix.portal.query.PortalInteractionPath;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class PortalServerInteractionBoundsMixin {
  @WrapOperation(
      method = "handleInteract",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"),
      require = 1,
      allow = 1)
  private AABB portalix$targetBounds(Entity entity, Operation<AABB> original) {
    return PortalPassagePose.interactionBounds(entity, original.call(entity));
  }

  @WrapOperation(method = "handleInteract", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/server/level/ServerPlayer;canInteractWithEntity(Lnet/minecraft/world/phys/AABB;D)Z"))
  private boolean portalix$attackRange(ServerPlayer player, AABB target, double buffer,
      Operation<Boolean> original, ServerboundInteractPacket packet) {
    return original.call(player, target, buffer)
        && PortalInteractionPath.permitsInteraction(player, target, buffer, packet);
  }
}
