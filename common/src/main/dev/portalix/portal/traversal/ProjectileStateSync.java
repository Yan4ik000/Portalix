package dev.portalix.portal.traversal;

import dev.portalix.network.ModNetworking;
import dev.portalix.network.portal.ProjectilePortalMovePayload;
import dev.portalix.network.portal.ProjectileStatePayload;
import dev.portalix.server.EntityObservers;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.jspecify.annotations.Nullable;

public final class ProjectileStateSync {
  private static Consumer<Entity> clientPrediction = entity -> {};

  private ProjectileStateSync() {}

  static @Nullable Packet<ClientGamePacketListener> initialMovement(
      Entity entity, ServerEntity tracker, ClientboundMoveEntityPacket move) {
    if (!(entity instanceof Projectile) || entity.tickCount != 0 || !move.hasPosition()) return move;
    // The spawn packet already supplied this pose. Repeating it on the tracker's first
    // update can rewind a client that has already simulated its first flight step.
    if (!move.isOnGround() && entity.trackingPosition().equals(tracker.getPositionBase())
        && (!move.hasRotation() || sameAngle(entity.getYRot(), tracker.getLastSentYRot())
            && sameAngle(entity.getXRot(), tracker.getLastSentXRot()))) return null;
    // A real correction must also restore velocity after client-side gravity and drag.
    return new ClientboundBundlePacket(List.of(move, new ClientboundSetEntityMotionPacket(entity)));
  }

  private static boolean sameAngle(float current, float tracked) {
    return (byte) Mth.floor(current * 256 / 360) == (byte) Mth.floor(tracked * 256 / 360);
  }

  public static void requestSnapshot(ServerPlayer player, ProjectilePortalMovePayload request) {
    var entity = player.level().getEntity(request.entityId());
    if (!(entity instanceof Projectile)
        || !entity.getUUID().equals(request.entityUuid())
        || !EntityObservers.tracking(entity).contains(player)) return;
    var state = EntityPortalState.of(entity);
    if (state.snapshotRequests == null) state.snapshotRequests = new IdentityHashMap<>(2);
    state.snapshotRequests.putIfAbsent(player, entity.tickCount);
  }

  public static void entityRemoved(Entity entity) {
    EntityPortalState.of(entity).snapshotRequests = null;
  }

  public static void trackingStopped(Entity entity, ServerPlayer observer) {
    var state = EntityPortalState.of(entity);
    var requests = state.snapshotRequests;
    if (requests != null && requests.remove(observer) != null && requests.isEmpty())
      state.snapshotRequests = null;
  }

  public static void setPredictionListener(Consumer<Entity> prediction) {
    clientPrediction = prediction;
  }

  static void predicted(Entity entity) {
    clientPrediction.accept(entity);
  }

  public static void afterTracking(Entity entity) {
    if (!(entity instanceof Projectile)) return;
    var state = EntityPortalState.of(entity);
    var requests = state.snapshotRequests;
    if (requests == null) return;
    // Tracking runs before projectile physics. The current position can still be
    // the start of the predicted step, so it cannot reject the crossing yet.
    var ready = requests.entrySet().stream()
        .filter(request -> request.getValue() != entity.tickCount)
        .map(request -> request.getKey())
        .toList();
    if (ready.isEmpty()) return;
    ready.forEach(requests::remove);
    if (requests.isEmpty()) state.snapshotRequests = null;
    var packet =
        new ProjectileStatePayload(
            entity.getId(),
            entity.getUUID(),
            entity.level().getGameTime(),
            state.sequence,
            entity.position(),
            entity.getDeltaMovement(),
            entity.getYRot(),
            entity.getXRot());
    var tracking = EntityObservers.tracking(entity);
    for (var observer : ready)
      if (tracking.contains(observer)) ModNetworking.sendToPlayer(observer, packet);
  }
}
