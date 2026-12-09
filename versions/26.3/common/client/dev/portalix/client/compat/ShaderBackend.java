package dev.portalix.client.compat;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.portalix.client.compat.iris.IrisDrawContext;
import dev.portalix.client.compat.iris.IrisRenderVersions;
import dev.portalix.client.compat.iris.IrisShaders;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.world.item.Item;
import org.joml.Matrix4f;

public interface ShaderBackend {
  ShaderBackend INSTANCE = IrisShaders.available()
      ? (IrisRenderVersions.NATIVE_BACKEND ? OptionalRenderServices.require(Native.class, "iris")
          : OptionalRenderServices.require(ShaderBackend.class, "iris")) : null;

  interface Native extends ShaderBackend {}

  boolean active();
  boolean sceneRenderingReady();
  boolean shadowPass();
  void shadowMatrices(Matrix4f projection, Matrix4f rotation);
  boolean vanillaEntityShadows();
  boolean overrides(RenderPipeline pipeline);
  boolean overridesGeometry(RenderPipeline pipeline);
  RenderPipeline terrainPipeline(RenderPipeline pipeline, VertexFormat format);
  void register(RenderPipeline pipeline);
  void invalidatePrimaryHistory();
  Scene scene();
  void renderLevel(Runnable render);
  IrisDrawContext captureDrawContext();
  RenderScope itemContext(Item item);
  RenderScope drawContext(IrisDrawContext context);
  long vertexKey();
  boolean supportsColorEffects();
  RenderScope beginEffect();
  void clearEffects();
  void endFrame();
  PortalDepthTextures portalDepthTextures();
  void submit(Runnable draw);
  void clearComposite();

  record PortalDepthTextures(PreparedRenderType.Texture world, PreparedRenderType.Texture hand) {}

  interface Scene extends AutoCloseable {
    void invalidateHistory();
    boolean exchangePrimary();
    RenderScope extract();
    RenderScope begin();
    @Override void close();
  }
}
