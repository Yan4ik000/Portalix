package dev.portalix.client.compat.iris;

import dev.portalix.client.compat.RenderScope;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.minecraft.world.item.Item;
import org.joml.Matrix4f;

abstract class IrisBackend implements ShaderBackend {
  @Override
  public boolean active() {
    return Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline;
  }

  @Override
  public boolean sceneRenderingReady() {
    var primary = Iris.getPipelineManager().getPipelineNullable();
    return !(primary instanceof IrisScenePipeline scene) || scene.portalix$blockIdsInitialized();
  }

  @Override
  public boolean shadowPass() {
    return IrisApi.getInstance().isRenderingShadowPass();
  }

  @Override
  public void shadowMatrices(Matrix4f projection, Matrix4f rotation) {
    projection.set(net.irisshaders.iris.shadows.ShadowRenderer.PROJECTION);
    rotation.set(net.irisshaders.iris.shadows.ShadowRenderer.MODELVIEW);
  }

  @Override
  public boolean vanillaEntityShadows() {
    if (!active()) return true;
    var pipeline = Iris.getPipelineManager().getPipelineNullable();
    return pipeline == null || !pipeline.shouldDisableVanillaEntityShadows();
  }

  @Override
  public Scene scene() {
    return new IrisScene();
  }

  @Override
  public void renderLevel(Runnable render) {
    IrisPortalComposite.renderLevel(render);
  }

  @Override
  public void invalidatePrimaryHistory() {
    if (!active()) return;
    var primary = Iris.getPipelineManager().getPipelineNullable();
    if (primary instanceof IrisPipelineHistory history) history.portalix$invalidateHistory();
  }

  @Override
  public IrisDrawContext captureDrawContext() {
    return IrisDrawState.capture();
  }

  @Override
  public RenderScope itemContext(Item item) {
    return IrisDrawState.forItem(item);
  }

  @Override
  public RenderScope drawContext(IrisDrawContext context) {
    return IrisDrawState.begin(context);
  }

  @Override
  public long vertexKey() {
    return IrisDrawState.vertexKey();
  }

  @Override
  public boolean supportsColorEffects() {
    return IrisEffectFramebuffer.supportsColorEffects();
  }

  @Override
  public RenderScope beginEffect() {
    return IrisEffectFramebuffer.begin();
  }

  @Override
  public void clearEffects() {
    IrisEffectFramebuffer.clear();
  }

  @Override
  public void endFrame() {
    IrisEffectFramebuffer.endFrame();
  }

  @Override
  public PortalDepthTextures portalDepthTextures() {
    return PortalSceneManager.isPortalView() ? null : IrisPortalComposite.portalDepthTextures();
  }

  @Override
  public void submit(Runnable draw) {
    IrisPortalComposite.submit(draw);
  }

  @Override
  public void clearComposite() {
    IrisPortalComposite.clear();
  }
}
