package dev.portalix.client.portal.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.PortalixMod;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.item.PortalGunVariant;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4dc;
import org.joml.Vector3d;

public record PortalMarker(PortalEndpoint endpoint, Vec3 camera, RenderType type, Matrix4dc depthBias)
    implements SubmitNodeCollector.CustomGeometryRenderer {
  private static final Map<Identifier, RenderType> materials = new HashMap<>();

  static {
    IrisShaders.register(PortalMarkerPass.PIPELINE);
  }

  public static Identifier texture(PortalGunVariant variant, boolean secondary) {
    return PortalixMod.id("textures/portals/markers/" + variant.palette()
        + (secondary ? "_secondary.png" : "_primary.png"));
  }

  public static void warmup() {
    materials.clear();
    for (var variant : PortalGunVariant.values()) {
      material(texture(variant, false));
      material(texture(variant, true));
    }
  }

  private static RenderType material(Identifier texture) {
    return materials.computeIfAbsent(texture, id -> RenderType.create("portal_marker",
        RenderSetup.builder(PortalMarkerPass.PIPELINE).withTexture("Sampler0", id)
            .useOverlay().useLightmap().createRenderSetup()));
  }

  public static void submit(OrderedSubmitNodeCollector collector, PortalEndpoint endpoint,
      Identifier texture, Vec3 camera) {
    if (IrisShaders.shadowPass()) return;
    var type = material(texture);
    Matrix4dc depthBias = null;
    if (IrisShaders.active()) {
      var state = PortalSceneFrame.currentCameraState();
      var projection = state.projectionMatrix;
      var viewProjection = new Matrix4d(projection).mul(state.viewRotationMatrix);
      // Shader-pack terrain and entity depth can round apart by several 24-bit steps.
      // Translate only projected Z, preserving screen coordinates at every viewing angle.
      double bias = Math.copySign((MinecraftRenderAccess.zeroToOneDepth() ? 4.0 : 8.0) / (1 << 24),
          projection.m32());
      depthBias = new Matrix4d(viewProjection).invert().translate(0, 0, bias).mul(viewProjection);
    }
    PortalMarkerPass.submit(collector, new PortalMarker(endpoint, camera, type, depthBias));
  }

  @Override
  public void render(PoseStack.Pose pose, VertexConsumer vertices) {
    draw(vertices);
  }

  void draw(VertexConsumer vertices) {
    var normal = endpoint.normal();
    var origin = camera.subtract(normal.scale(PortalSurfaceMesh.NORMAL_OFFSET));
    var position = new Vector3d();
    for (int i = 0; i < 4; i++) {
      var vertex = PortalSurfaceMesh.corner(endpoint, origin, i);
      var p = vertex.point();
      position.set(p.x, p.y, p.z);
      if (depthBias != null) depthBias.transformProject(position);
      vertices.addVertex((float) position.x, (float) position.y, (float) position.z)
          .setColor(-1).setUv(vertex.u(), vertex.v()).setOverlay(OverlayTexture.NO_OVERLAY)
          .setLight(0xf000f0).setNormal((float) normal.x, (float) normal.y, (float) normal.z);
    }
  }
}
