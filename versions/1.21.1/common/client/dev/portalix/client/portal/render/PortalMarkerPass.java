package dev.portalix.client.portal.render;

import static org.lwjgl.opengl.GL33C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.portalix.client.compat.iris.IrisEffectTarget;
import dev.portalix.client.platform.ClientPlatform.Phase;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.render.PortalDraw;
import dev.portalix.client.render.PortalRenderQueue;
import dev.portalix.client.render.PortalShader;
import dev.portalix.client.render.PortalTextures;
import java.util.List;

final class PortalMarkerPass {
  private static final PortalRenderQueue.Feature<PortalMarker> FEATURE =
      new PortalRenderQueue.Feature<>(PortalMarkerPass::draw);

  private PortalMarkerPass() {}

  static void submit(PortalRenderQueue collector, PortalMarker marker) {
    collector.add(Phase.BEFORE_ENTITIES, FEATURE, marker);
  }

  @SuppressWarnings("try")
  private static void draw(List<PortalMarker> markers) {
    // Test against terrain before entities and the hand add their own depth.
    // Deferring this pass with the portal surface makes them count as walls.
    try (var ignored = IrisEffectTarget.begin(); var pass = PortalDraw.world()) {
      var shader = PortalShader.Program.MARKER.shader();
      shader.use();
      shader.matrix("ProjMat", PortalSceneManager.surfaceProjection());
      shader.matrix("ModelViewMat", RenderSystem.getModelViewMatrix());
      // At distance the normal offset is smaller than a depth step. Allow four
      // window-depth steps for independent terrain and marker rasterization.
      glUniform1f(shader.uniform("DepthBias"), -8F / (1 << 24));
      glDepthFunc(GL_GREATER);
      for (var marker : markers) {
        pass.texture(shader, "Sampler0", 0, PortalTextures.id(marker.texture()));
        PortalDraw.draw(VertexFormat.Mode.QUADS, marker::draw);
      }
    }
  }
}
