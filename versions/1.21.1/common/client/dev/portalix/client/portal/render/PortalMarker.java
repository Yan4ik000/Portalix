package dev.portalix.client.portal.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.PortalixMod;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.render.PortalRenderQueue;
import dev.portalix.item.PortalGunVariant;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public record PortalMarker(PortalEndpoint endpoint, Vec3 camera, ResourceLocation texture) {
  public record Texture(ResourceLocation id) {}

  public static Texture texture(PortalGunVariant variant, boolean secondary) {
    return new Texture(PortalixMod.id("textures/portals/markers/" + variant.palette()
        + (secondary ? "_secondary.png" : "_primary.png")));
  }

  public static void submit(PortalRenderQueue collector, PortalEndpoint endpoint,
      Texture texture, Vec3 camera) {
    if (!IrisShaders.shadowPass())
      PortalMarkerPass.submit(collector, new PortalMarker(endpoint, camera, texture.id()));
  }

  void draw(VertexConsumer vertices) {
    var origin = camera.subtract(endpoint.normal().scale(PortalSurfaceMesh.NORMAL_OFFSET));
    for (int i = 0; i < 4; i++) {
      var vertex = PortalSurfaceMesh.corner(endpoint, origin, i);
      var p = vertex.point();
      vertices.addVertex((float) p.x, (float) p.y, (float) p.z)
          .setColor(-1).setUv(vertex.u(), vertex.v());
    }
  }
}
