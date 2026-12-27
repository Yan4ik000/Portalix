package dev.portalix.mixin.world.tracking;

import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.portal.PortalPickupPayload;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.portal.query.PortalPlayerContacts;
import dev.portalix.server.EntityPositionSync;
import dev.portalix.server.PortalEntityTracking;
import java.util.Set;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class PortalEntityTrackingMixin implements EntityPositionSync.Tracker {
  @Shadow @Final private Entity entity;
  @Shadow @Final private ServerEntity serverEntity;
  @Shadow @Final private Set<ServerPlayerConnection> seenBy;

  @Shadow public abstract void updatePlayer(ServerPlayer player);

  @Override
  @Unique
  public Entity portalix$trackedEntity() {
    return entity;
  }

  @Override
  @Unique
  public void portalix$rebase() {
    var tracking = (ServerEntityAccessor) serverEntity;
    tracking.portalix$positionCodec().setBase(entity.trackingPosition());
    tracking.portalix$lastSentMovement(entity.getDeltaMovement());
    entity.hasImpulse = true;
  }

  @Override
  @Unique
  public boolean portalix$hasObserver(ServerPlayer observer) {
    return seenBy.contains(observer.connection);
  }

  @WrapOperation(method = "broadcast", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/server/network/ServerPlayerConnection;send(Lnet/minecraft/network/protocol/Packet;)V"),
      require = 1, allow = 1)
  private void portalix$pickup(ServerPlayerConnection connection, Packet<?> packet, Operation<Void> original) {
    if (packet instanceof ClientboundTakeItemEntityPacket pickup) {
      var routed = PortalPlayerContacts.pickup(entity, pickup);
      if (routed != null && ModNetworking.canPlayerReceive(connection.getPlayer(), PortalPickupPayload.TYPE)) {
        ModNetworking.sendToPlayer(connection.getPlayer(), routed);
        return;
      }
    }
    original.call(connection, packet);
  }

  @Expression("? <= ?")
  @WrapOperation(
      method = "updatePlayer(Lnet/minecraft/server/level/ServerPlayer;)V",
      // Paper also checks the vertical range before broadcastToPlayer.
      at = @At(value = "MIXINEXTRAS:EXPRESSION", ordinal = 0),
      slice = @Slice(
          from = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap$TrackedEntity;getEffectiveRange()I"),
          to = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;broadcastToPlayer(Lnet/minecraft/server/level/ServerPlayer;)Z")),
      require = 1, allow = 1)
  private boolean portalix$observer(double directSquared, double rangeSquared,
      Operation<Boolean> original, ServerPlayer player) {
    if (original.call(directSquared, rangeSquared) || PortalEntityTracking.requiredOwner(entity, player))
      return true;
    var visibility = PlayerPortalVisibility.of(player);
    if (visibility.eyes().isEmpty()) return false;
    var pos = entity.chunkPosition();
    var map = (ChunkMapAccessor) player.serverLevel().getChunkSource().chunkMap;
    return map.portalix$isChunkTracked(player, ChunkPositions.x(pos), ChunkPositions.z(pos))
        && visibility.eyeWithinHorizontalRange(entity.position(), rangeSquared);
  }

  @WrapOperation(
      method = "updatePlayer(Lnet/minecraft/server/level/ServerPlayer;)V",
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/world/entity/Entity;broadcastToPlayer(Lnet/minecraft/server/level/ServerPlayer;)Z"),
      require = 1, allow = 1)
  private boolean portalix$hookOwner(Entity entity, ServerPlayer player, Operation<Boolean> original) {
    return original.call(entity, player) && PortalEntityTracking.ownerAvailable(entity, player);
  }

  @WrapOperation(
      method = "updatePlayer(Lnet/minecraft/server/level/ServerPlayer;)V",
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/server/level/ChunkMap;isChunkTracked(Lnet/minecraft/server/level/ServerPlayer;II)Z"),
      require = 1, allow = 1)
  private boolean portalix$ownerChunk(ChunkMap chunks, ServerPlayer player, int x, int z,
      Operation<Boolean> original) {
    return original.call(chunks, player, x, z) || PortalEntityTracking.requiredOwner(entity, player);
  }

  @WrapOperation(
      method = "updatePlayer(Lnet/minecraft/server/level/ServerPlayer;)V",
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/server/level/ServerEntity;addPairing(Lnet/minecraft/server/level/ServerPlayer;)V"),
      require = 1, allow = 1)
  private void portalix$ownerFirst(ServerEntity sender, ServerPlayer player, Operation<Void> original) {
    PortalEntityTracking.updateOwner(entity, player);
    original.call(sender, player);
  }

  @WrapOperation(
      method = {
          "removePlayer(Lnet/minecraft/server/level/ServerPlayer;)V",
          "broadcastRemoved()V"
      },
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/server/level/ServerEntity;removePairing(Lnet/minecraft/server/level/ServerPlayer;)V"),
      require = 2, allow = 2)
  private void portalix$ownerAfterHook(ServerEntity sender, ServerPlayer player, Operation<Void> original) {
    original.call(sender, player);
    PortalEntityTracking.updateOwner(entity, player);
  }
}
