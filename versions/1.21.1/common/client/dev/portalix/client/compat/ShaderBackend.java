package dev.portalix.client.compat;

import dev.portalix.client.compat.iris.IrisDrawContext;
import net.minecraft.world.item.Item;
import org.joml.Matrix4f;

public interface ShaderBackend {
  ShaderBackend INSTANCE = OptionalRenderServices.load(ShaderBackend.class, "iris");

  boolean active();
  boolean sceneRenderingReady();
  boolean shadowPass();
  void shadowMatrices(Matrix4f projection, Matrix4f rotation);
  boolean vanillaEntityShadows();
  boolean terrainSeparateOcclusion();
  void invalidatePrimaryHistory();
  Scene scene();
  void renderLevel(Runnable render);
  IrisDrawContext captureDrawContext();
  RenderScope itemContext(Item item);
  RenderScope drawContext(IrisDrawContext context);
  long vertexKey();
  boolean supportsColorEffects();
  RenderScope beginEffect();
  PortalDepthTextures portalDepthTextures();
  void submit(Runnable draw);

  record PortalDepthTextures(int world, int hand) {}

  interface Scene extends AutoCloseable {
    void invalidateHistory();
    boolean exchangePrimary();
    RenderScope extract();
    RenderScope begin();
    @Override void close();
  }
}
