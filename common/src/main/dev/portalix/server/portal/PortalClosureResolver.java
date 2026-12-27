package dev.portalix.server.portal;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.compat.minecraft.ServerMovementAccess;
import dev.portalix.compat.minecraft.ServerPlayerMotion;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.geometry.PortalPenetrationResolver;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalCollisionWorld;
import dev.portalix.portal.traversal.PortalEntityCollisions;
import dev.portalix.portal.traversal.PortalPassengerGroup;
import dev.portalix.portal.traversal.WorldCollisionShapes;
import dev.portalix.server.EntityPositionSync;
import dev.portalix.server.PortalServerEvents;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class PortalClosureResolver {
  private PortalClosureResolver() {}

  public static void updateLinks(ServerLevel level, List<PortalLink> links) {
    var current = PortalTopology.links(level);
    var releases = List.<Release>of();
    if (!current.isEmpty()) {
      var retained = new HashSet<>(links);
      var retired = current.stream().filter(link -> !retained.contains(link)).toList();
      releases = prepare(level, retired);
    }
    PortalTopology.updateLinks(level, links);
    releases.forEach(Release::resolve);
  }

  private static List<Release> prepare(ServerLevel level, List<PortalLink> retired) {
    if (retired.isEmpty()) return List.of();
    var releases = new ArrayList<Release>();
    var candidates = new LinkedHashSet<Entity>();
    for (var link : retired) {
      var portal = link.entrance().endpoint();
      double extent = portal.width() + portal.height();
      var bounds = AABB.ofSize(portal.center(), extent, extent, extent).inflate(1e-5);
      for (var entity : level.getEntities((Entity) null, bounds))
        candidates.add(entity.getRootVehicle());
    }
    for (Entity entity : candidates) {
      if (entity.noPhysics || entity.isPassenger() || !entity.isAlive()) continue;
      var body = PortalPassengerGroup.bounds(entity);
      var last = EntityPortalState.of(entity).lastCrossing();
      PortalLink selected = null;
      double nearest = Double.POSITIVE_INFINITY;
      for (var link : retired) {
        var portal = link.entrance().endpoint();
        if (!PortalAperture.touches(portal, body)) continue;
        double depth = Math.abs(PortalAperture.signedDistance(portal, entity.getBoundingBox().getCenter()));
        if (depth < nearest || depth == nearest && last != null && last.link().exit().equals(link.entrance())) {
          nearest = depth;
          selected = link;
        }
      }
      if (selected != null) releases.add(new Release(level, entity, selected.entrance().endpoint()));
    }
    PortalServerEvents.portalsClosing(level, retired);
    return releases;
  }

  private record Release(ServerLevel level, Entity entity, PortalEndpoint portal) {
    void resolve() {
      // Replacing the other end retires the route, but may leave this opening clear.
      var link = PortalEntityCollisions.intersectingPortal(entity);
      if (link != null && link.entrance().endpoint().equals(portal)) {
        var hulls = PortalPassengerGroup.hulls(entity);
        var scene = PortalCollisionWorld.query(entity, link, PortalPassengerGroup.bounds(hulls));
        if (hulls.stream().noneMatch(scene::intersects)) return;
      }
      var resolution =
          PortalPenetrationResolver.resolve(
              PortalPassengerGroup.hulls(entity),
              portal,
              query -> WorldCollisionShapes.boxes(entity, query));
      if (resolution == PortalPenetrationResolver.Failure.BLOCKED) {
        entity
            .getSelfAndPassengers()
            .filter(ServerPlayer.class::isInstance)
            .forEach(
                member -> {
                  ServerMovementAccess.suffocate(level, member, 1000);
                  member.setDeltaMovement(0, -0.00125, 0);
                });
      }
      if (!(resolution instanceof PortalPenetrationResolver.Displacement displacement)) return;
      Vec3 shift = displacement.offset();
      if (shift.lengthSqr() == 0) return;
      entity.setPos(entity.position().add(shift));
      PortalPassengerGroup.positionPassengers(entity);
      ServerPlayerMotion.rebase(entity);
      entity.getSelfAndPassengers().forEach(member -> {
        EntityPortalState.of(member).resetCamera();
        EntityPositionSync.sendDisplacement(member);
        if (member instanceof ServerPlayer player) ServerPlayerMotion.synchronizePosition(player, List.of());
      });
    }
  }
}
