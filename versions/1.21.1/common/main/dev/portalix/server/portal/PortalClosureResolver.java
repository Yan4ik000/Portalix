package dev.portalix.server.portal;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.compat.minecraft.ServerPlayerMotion;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.portal.PortalEntityCorrectionPayload;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.geometry.PortalPenetrationResolver;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalCrossingSync;
import dev.portalix.portal.traversal.PortalPassengerGroup;
import dev.portalix.portal.traversal.WorldCollisionShapes;
import dev.portalix.server.EntityObservers;
import dev.portalix.server.PortalEntityTracking;
import dev.portalix.server.PortalServerEvents;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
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
                  member.hurt(member.damageSources().inWall(), 1000);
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
        // TeleportEntity resets the receiver's delta codec. Relative updates must
        // start at the displaced position on both ends of the connection.
        PortalEntityTracking.rebase(member);
        var packet = new ClientboundTeleportEntityPacket(member);
        var correction = new PortalEntityCorrectionPayload(member.getId(), member.getUUID(), member.getDeltaMovement());
        var bundle = new ClientboundBundlePacket(List.of(packet, new ClientboundCustomPayloadPacket(correction)));
        var vanilla = new ClientboundBundlePacket(List.of(packet, new ClientboundSetEntityMotionPacket(member)));
        for (var observer : EntityObservers.tracking(member))
          PortalCrossingSync.sendAfterCrossing(member, observer,
              ModNetworking.canPlayerReceive(observer, PortalEntityCorrectionPayload.TYPE) ? bundle : vanilla);
        if (member instanceof ServerPlayer player) ServerPlayerMotion.synchronizePosition(player, List.of());
      });
    }
  }
}
