package dev.portalix.portal.query;

import dev.portalix.compat.java.ScopedValue;
import dev.portalix.network.portal.PortalPickupPayload;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.geometry.ConvexPolyhedron;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.traversal.PortalEntityMovement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class PortalPlayerContacts {
  private static final ScopedValue<Pickup> PICKUP = ScopedValue.newInstance();

  private PortalPlayerContacts() {}

  public static Contacts collect(Player player, AABB area, List<Entity> local) {
    Vec3 origin = player.getBoundingBox().getCenter();
    List<Entity> result = local;
    Map<Entity, Route> through = null;
    for (var link : PortalTopology.intersecting(player.level(), area)) {
      var entrance = link.entrance().endpoint();
      double near = PortalAperture.signedDistance(entrance, origin);
      if (near <= 0 || !PortalAperture.touches(entrance, area))
        continue;
      if (result == local) result = new ArrayList<>(local);
      result.removeIf(entity -> {
        if (!isPickup(entity)) return false;
        var target = entity.getBoundingBox();
        return PortalAperture.signedDistance(entrance, target.getCenter())
                + PortalAperture.supportRadius(target, entrance.normal()) <= 0
            && PortalAperture.crossing(link, origin, target.getCenter().subtract(origin)).isPresent();
      });
      if (!PortalEntityMovement.canTraverse(player, link)) continue;
      var transform = link.transform();
      var remote = player.level().getEntities(player, transform.bounds(area), PortalPlayerContacts::isPickup);
      if (remote.isEmpty()) continue;
      var reach = ConvexPolyhedron.box(area).transform(transform);
      var virtualOrigin = transform.point(origin);
      var exit = link.exit().endpoint();
      var route = List.of(link);
      PortalInteractionGeometry.Sightline sightline = point -> PortalInteractionPath.occlusion(
          player, origin, virtualOrigin, point, route, ClipContext.Block.COLLIDER);
      for (var entity : remote) {
        if (through != null && through.containsKey(entity)) continue;
        var contact = ConvexPolyhedron.box(entity.getBoundingBox()).intersection(reach);
        if (contact.isEmpty()) continue;
        var witness = PortalInteractionGeometry.closestFrom(
            virtualOrigin, contact, route, Double.POSITIVE_INFINITY, sightline).orElse(null);
        if (witness == null) continue;
        double far = Math.max(0, PortalAperture.signedDistance(exit, witness));
        Vec3 entry = virtualOrigin.lerp(witness, near / (near + far));
        if (through == null) through = new LinkedHashMap<>();
        through.put(entity, new Route(entry, transform.inversePoint(entry)));
      }
    }
    if (through == null) return new Contacts(result, Map.of());
    through.keySet().removeAll(result);
    result.addAll(through.keySet());
    return new Contacts(result, through);
  }

  private static boolean isPickup(Entity entity) {
    return entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof AbstractArrow;
  }

  public static void touch(Player player, Entity entity, Route route, Runnable touch) {
    ScopedValue.where(PICKUP, new Pickup(player, entity, route)).run(touch);
  }

  public static @Nullable PortalPickupPayload pickup(Entity entity, ClientboundTakeItemEntityPacket packet) {
    var contact = PICKUP.orElse(null);
    return contact != null && contact.entity() == entity && contact.player().getId() == packet.getPlayerId()
        ? new PortalPickupPayload(packet.getItemId(), packet.getPlayerId(), packet.getAmount(),
            contact.route().entry(), contact.route().exit()) : null;
  }

  public record Contacts(List<Entity> entities, Map<Entity, Route> routes) {}

  public record Route(Vec3 entry, Vec3 exit) {}

  private record Pickup(Player player, Entity entity, Route route) {}
}
