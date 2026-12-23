package dev.portalix.client.portal.entity;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.mixin.entity.EntityRendererAccessor;
import dev.portalix.portal.geometry.PortalAperture;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public record PortalEntityShadows(float radius, List<EntityRenderState.ShadowPiece> pieces) {
  public static PortalEntityShadows extract(
      EntityRendererAccessor renderer,
      EntityRenderState state,
      Level level,
      Vec3 position,
      Vec3 camera, PortalEndpoint replica, PortalEndpoint exit) {
    double x = state.x, y = state.y, z = state.z, distance = state.distanceToCameraSq;
    float radius = state.shadowRadius;
    var pieces = List.copyOf(state.shadowPieces);
    try {
      state.x = position.x;
      state.y = position.y;
      state.z = position.z;
      state.distanceToCameraSq = position.distanceToSqr(camera);
      renderer.portalix$extractShadow(state, Minecraft.getInstance(), level);
      clipFloor(state, replica);
      clipFloor(state, exit);
      return new PortalEntityShadows(state.shadowRadius, List.copyOf(state.shadowPieces));
    } finally {
      state.x = x;
      state.y = y;
      state.z = z;
      state.distanceToCameraSq = distance;
      state.shadowRadius = radius;
      state.shadowPieces.clear();
      state.shadowPieces.addAll(pieces);
    }
  }

  static void clipFloor(EntityRenderState state, PortalEndpoint exit) {
    if (exit == null || exit.normal().y != 1) return;
    double height = exit.center().y + PortalAperture.PLANE_EPSILON - state.y;
    state.shadowPieces.removeIf(piece -> piece.relativeY() + piece.shapeBelow().bounds().minY <= height);
  }
}
