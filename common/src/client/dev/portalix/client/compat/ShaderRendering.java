package dev.portalix.client.compat;

import dev.portalix.client.compat.iris.IrisDrawContext;
import net.minecraft.world.item.Item;
import org.joml.Matrix4f;

public interface ShaderRendering {
  boolean active();
  boolean sceneRenderingReady();
  boolean shadowPass();
  void shadowMatrices(Matrix4f projection, Matrix4f rotation);
  boolean vanillaEntityShadows();
  void invalidatePrimaryHistory();
  Scene scene();
  void renderLevel(Runnable render);
  IrisDrawContext captureDrawContext();
  RenderScope itemContext(Item item);
  RenderScope drawContext(IrisDrawContext context);
  long vertexKey();
  boolean supportsColorEffects();
  RenderScope beginEffect();
  void submit(Runnable draw);

  interface Scene extends AutoCloseable {
    void invalidateHistory();
    boolean exchangePrimary();
    RenderScope extract();
    RenderScope begin();
    @Override void close();
  }
}
