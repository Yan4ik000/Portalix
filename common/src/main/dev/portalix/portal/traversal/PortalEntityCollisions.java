package dev.portalix.portal.traversal;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.geometry.PortalAperture;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class PortalEntityCollisions {
  private PortalEntityCollisions() {}

  public static Vec3 collide(Entity entity, Vec3 displacement) {
    var state = EntityPortalState.of(entity);
    var link = state.collisionLink;
    if (link == null) link = movementPortal(entity, displacement);
    if (link == null) return null;
    var hulls = PortalPassengerGroup.hulls(entity);
    AABB query = movementQuery(entity, hulls, displacement);
    var scene =
        state.collisionScene != null
            && (state.collisionQuery == null || state.collisionQuery.equals(query))
            ? state.collisionScene
            : PortalCollisionWorld.query(entity, link, query);
    Vec3 result = scene.collide(hulls, displacement, entity.maxUpStep(), entity.onGround());
    // Each native segment ends on the entrance side. Only crossAtPlane transfers the body.
    // Recheck the actual motion because stepping or native movement adjustments can change it.
    if (state.segmentMoving()) {
      var portal = link.entrance().endpoint();
      var body = entity.getBoundingBox();
      Vec3 center = body.getCenter();
      if (PortalAperture.signedDistance(portal, center.add(result)) < -PortalAperture.PLANE_EPSILON
          && PortalAperture.crossing(portal, center, result).isPresent())
        return scene.blockCrossing(portal, body, query)
            .collide(hulls, displacement, entity.maxUpStep(), entity.onGround());
    }
    return result;
  }

  static AABB movementQuery(Entity entity, List<AABB> hulls, Vec3 movement) {
    return PortalPassengerGroup.bounds(hulls).expandTowards(movement).expandTowards(0, entity.maxUpStep(), 0);
  }

  static PortalLink movementPortal(Entity entity, Vec3 movement) {
    if (PortalTopology.links(entity.level()).isEmpty()) return null;
    return intersectingPortal(
        entity, PortalPassengerGroup.bounds(entity), movement, entity.getBoundingBox().getCenter());
  }

  public static PortalLink intersectingPortal(Entity entity, AABB hull, Vec3 movement) {
    if (PortalTopology.links(entity.level()).isEmpty()) return null;
    return intersectingPortal(entity, hull, movement, hull.getCenter());
  }

  static PortalLink intersectingPortal(Entity entity, AABB hull, Vec3 movement, Vec3 anchor) {
    var links = PortalTopology.intersecting(entity.level(), hull, movement);
    if (links.isEmpty()) return null;
    var last = EntityPortalState.of(entity).lastCrossing();
    var selected = PortalAperture.selectMovementPortal(
        links,
        hull,
        movement,
        anchor,
        last == null ? null : last.link().inverse(),
        link -> convoyReady(entity, link));
    if (selected == null || !(entity instanceof CarriedBlock)) return selected;
    var normal = selected.entrance().endpoint().normal();
    if (movement.dot(normal) <= 0) return selected;
    // The rear half still touches the last exit. Only the leading end can carry
    // the pivot through the facing opening in this step.
    double nearest = Double.POSITIVE_INFINITY;
    for (var link : links) {
      var face = link.entrance().endpoint();
      if (normal.dot(face.normal()) != -1) continue;
      double distance = PortalAperture.signedDistance(face, anchor);
      if (distance >= -PortalAperture.PLANE_EPSILON && distance < nearest
          && PortalAperture.crossing(face, anchor, movement).isPresent()
          && convoyReady(entity, link)) {
        nearest = distance;
        selected = link;
      }
    }
    return selected;
  }

  private static boolean convoyReady(Entity entity, PortalLink link) {
    return PortalEntityMovement.vehicleAllowed(entity) && PortalTraversalReadiness.convoyReady(entity, link);
  }

  record LinkCrossing(PortalLink link, PortalCollisionWorld.Passage passage) {}

  record CrossingSearch(Optional<LinkCrossing> crossing, PortalCollisionWorld scene) {}

  static CrossingSearch firstCrossing(
      Entity entity, List<AABB> hulls, Vec3 movement, AABB query, PortalLink active) {
    LinkCrossing selected = null;
    PortalCollisionWorld selectedScene = null;
    PortalCollisionWorld activeScene = null;
    double progress = Double.POSITIVE_INFINITY;
    Vec3 anchor = entity.getBoundingBox().getCenter();
    Vec3 hullCenter = hulls.getFirst().getCenter();
    AABB search = query.inflate(PortalAperture.RIM_THICKNESS);
    for (var link : PortalTopology.intersecting(entity.level(), search)) {
      var entrance = link.entrance().endpoint();
      Vec3 normal = entrance.normal();
      double distanceToPlane = PortalAperture.signedDistance(entrance, anchor);
      // Axis sliding can discard outward components even when the full displacement points out.
      double inward = Math.min(0, movement.x * normal.x)
          + Math.min(0, movement.y * normal.y) + Math.min(0, movement.z * normal.z);
      if (inward == 0
          || PortalAperture.signedDistance(entrance, hullCenter) + inward > PortalAperture.PLANE_EPSILON
          || distanceToPlane < -PortalAperture.PLANE_EPSILON
          || !PortalAperture.touches(entrance, search)
          || !convoyReady(entity, link)) continue;
      var scene = PortalCollisionWorld.query(entity, link, query);
      if (link.equals(active)) activeScene = scene;
      var crossing = scene.crossing(hulls, movement, entrance, entity.maxUpStep(), entity.onGround());
      if (crossing.isEmpty()) continue;
      var at = crossing.orElseThrow().crossing();
      double distance = movement.subtract(at.remaining()).lengthSqr();
      if (distance < progress) {
        progress = distance;
        selected = new LinkCrossing(link, crossing.orElseThrow());
        selectedScene = scene;
      }
    }
    return new CrossingSearch(Optional.ofNullable(selected), selected == null ? activeScene : selectedScene);
  }

  public static PortalLink intersectingPortal(Entity entity) {
    if (entity.noPhysics) return null;
    if (entity.isPassenger()) return intersectingPortal(entity.getRootVehicle());
    var scoped = EntityPortalState.of(entity).collisionLink;
    return scoped != null ? scoped : movementPortal(entity, Vec3.ZERO);
  }

  public static Boolean isInWall(Entity entity) {
    var link = intersectingPortal(entity);
    if (link == null) return null;
    double width = entity.getBbWidth() * .8;
    AABB eye =
        AABB.ofSize(
            entity.getEyePosition().add(EntityPortalState.of(entity).eyeCorrection(entity.tickCount)),
            width,
            1e-6,
            width);
    return suffocates(entity, eye, link);
  }

  public static Boolean suffocates(Entity entity, AABB hull) {
    var link = intersectingPortal(entity);
    return link == null ? null : suffocates(entity, hull, link);
  }

  private static boolean suffocates(Entity entity, AABB hull, PortalLink link) {
    var local = suffocating(entity, hull);
    var remote = suffocating(entity, link.transform().bounds(hull));
    return PortalCollisionWorld.material(link, local, remote).intersects(hull);
  }

  private static List<AABB> suffocating(Entity entity, AABB query) {
    var result = new ArrayList<AABB>();
    for (var pos : BlockPos.betweenClosed(
        BlockPos.containing(query.minX, query.minY, query.minZ),
        BlockPos.containing(query.maxX, query.maxY, query.maxZ))) {
      var block = entity.level().getBlockState(pos);
      if (!block.isAir() && block.isSuffocating(entity.level(), pos))
        result.addAll(block.getCollisionShape(entity.level(), pos).move(pos.getX(), pos.getY(), pos.getZ()).toAabbs());
    }
    return result;
  }
}
