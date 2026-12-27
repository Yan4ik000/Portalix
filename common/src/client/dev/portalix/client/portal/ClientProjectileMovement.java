package dev.portalix.client.portal;

import com.google.common.collect.MapMaker;
import dev.portalix.client.ClientNetworking;
import dev.portalix.network.portal.ProjectilePortalMovePayload;
import dev.portalix.network.portal.ProjectileStatePayload;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalEntityMovement;
import dev.portalix.portal.traversal.ProjectileStateSync;
import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

public final class ClientProjectileMovement {
  private static final Map<Entity, ProjectileFlight> flights = new MapMaker().weakKeys().makeMap();

  private ClientProjectileMovement() {}

  // The crossing bundle can arrive before the next tick starts.
  public static void afterTick(Entity entity) {
    var flight = flights.get(entity);
    if (flight == null) return;
    var update = flight.record(entity.tickCount, entity.position(), entity.getDeltaMovement());
    if (update == null) return;
    if (!update.at(entity.position())) entity.setPos(update.position());
    entity.setDeltaMovement(update.motion());
  }

  static boolean confirmed(Entity entity, Vec3 position, Vec3 motion) {
    var flight = flights.get(entity);
    return flight != null && flight.confirmed(position, motion);
  }

  public static boolean ignorePosition(Entity entity) {
    return ignorePosition(entity, false);
  }

  public static boolean ignoreRelativePosition(Entity entity) {
    return ignorePosition(entity, true);
  }

  private static boolean ignorePosition(Entity entity, boolean relative) {
    if (!(entity instanceof Projectile)) return false;
    if (EntityPortalState.of(entity).hasPredictions()) return true;
    var flight = flights.get(entity);
    if (flight == null) return false;
    var position = entity.getPositionCodec().getBase();
    if (flight.consume(position)) return true;
    if (relative) {
      var motion = flight.advance(entity.position(), entity.getDeltaMovement(), position);
      if (motion != null) {
        entity.setDeltaMovement(motion);
        return true;
      }
    }
    reset(entity);
    return false;
  }

  public static boolean ignoreMotion(Entity entity, Vec3 motion) {
    if (!(entity instanceof Projectile)) return false;
    // Until the crossing is confirmed the tracker still describes the approach.
    // Mixing that velocity with the predicted exit would undo gravity and drag.
    if (EntityPortalState.of(entity).hasPredictions()) return true;
    var flight = flights.get(entity);
    return flight != null && flight.matchesMotion(motion);
  }

  static void reset(Entity entity) {
    flights.remove(entity);
  }

  static void clear() {
    flights.clear();
  }

  public static void register(ClientNetworking.Registration registration) {
    ProjectileStateSync.setPredictionListener(entity -> {
      flights.put(entity, new ProjectileFlight());
      ClientNetworking.sendToServer(new ProjectilePortalMovePayload(entity.getId(), entity.getUUID()));
    });
    registration.register(
        ProjectileStatePayload.TYPE,
        (packet, context) -> {
          var level = context.level;
          var entity = level == null ? null : level.getEntity(packet.entityId());
          if (entity instanceof Projectile && entity.getUUID().equals(packet.entityUuid())) {
            var state = EntityPortalState.of(entity);
            boolean predicted = state.hasPredictions();
            PortalEntityMovement.projectileSnapshot(entity, packet);
            if (predicted && !state.hasPredictions()) reset(entity);
          }
        });
  }
}
