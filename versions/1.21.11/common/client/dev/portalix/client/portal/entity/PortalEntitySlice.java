package dev.portalix.client.portal.entity;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalRoutes;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.traversal.PortalPassagePose;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public record PortalEntitySlice(
    List<PortalLink> frame,
    PortalEndpoint portal,
    AABB bounds,
    boolean replica,
    Vec3 anchor,
    int light,
    PortalEntityShadows shadow,
    boolean oval) {
  public PortalEntitySlice(
      List<PortalLink> frame,
      PortalEndpoint portal,
      AABB bounds,
      boolean replica,
      Vec3 anchor,
      int light) {
    this(
        frame,
        portal,
        bounds,
        replica,
        anchor,
        light,
        null,
        portal != null && portal.normal().y > .999);
  }

  public PortalEntitySlice withLight(int value) {
    return new PortalEntitySlice(frame, portal, bounds, replica, anchor, value, shadow, oval);
  }

  public PortalEntitySlice withShadow(PortalEntityShadows value) {
    return new PortalEntitySlice(frame, portal, bounds, replica, anchor, light, value, oval);
  }

  public Vec3 position(Vec3 position) {
    for (var link : frame) position = link.transform().point(position);
    return position;
  }

  public Quaternionf rotation() {
    var rotation = new Quaternionf();
    for (var link : frame) rotation.premul(link.transform().rotation());
    return rotation;
  }

  static Vec3 anchor(Entity entity, AABB body) {
    // The arrow ray and model pivot travel along the bottom of the hitbox. Its center
    // can already be outside the opening while the shaft is still inside.
    return entity instanceof AbstractArrow ? entity.position() : body.getCenter();
  }

  private AABB bodyBounds(Entity entity, AABB body) {
    var shift = anchor.subtract(position(anchor(entity, body)));
    for (var link : frame) body = link.transform().bounds(body);
    return body.move(shift);
  }

  public boolean projectsShadow(Entity entity) {
    // Carried geometry can reach the aperture before the body that casts the shadow.
    if (!replica) return !frame.isEmpty() || portal != null;
    return PortalAperture.touches(portal, bodyBounds(entity, PortalPassagePose.interactionBounds(entity)));
  }

  boolean visibleInFirstPerson(
      List<PortalLink> rootFrame,
      List<PortalLink> cameraFrame,
      List<PortalLink> view,
      Vec3 camera,
      Entity entity) {
    if (frame.equals(cameraFrame) || bodyBounds(entity, entity.getBoundingBox()).contains(camera)) return false;
    // A slice can protrude past the edge of a pillar even when the eye is behind
    // the portal plane. Let the depth buffer occlude only the covered pixels.
    if (view.isEmpty()) return portal != null;
    return frame.equals(rootFrame) || view.getLast().exit().endpoint().equals(portal);
  }

  public static List<PortalEntitySlice> split(
      List<PortalLink> history, PortalLink crossing, AABB bounds, Vec3 anchor) {
    var frame = new ArrayList<PortalLink>();
    for (var link : history) {
      PortalRoutes.append(frame, link);
      bounds = link.transform().bounds(bounds);
      anchor = link.transform().point(anchor);
    }
    boolean oval =
        crossing != null
            && (crossing.entrance().endpoint().normal().y > .999
                || crossing.exit().endpoint().normal().y > .999);
    var source =
        new PortalEntitySlice(
            List.copyOf(frame),
            crossing == null ? null : crossing.entrance().endpoint(),
            bounds,
            false,
            anchor,
            -1,
            null,
            oval);
    if (crossing == null) return List.of(source);
    PortalRoutes.append(frame, crossing);
    return List.of(
        source,
        new PortalEntitySlice(
            List.copyOf(frame),
            crossing.exit().endpoint(),
            crossing.transform().bounds(bounds),
            true,
            crossing.transform().point(anchor),
            -1,
            null,
            oval));
  }
}
