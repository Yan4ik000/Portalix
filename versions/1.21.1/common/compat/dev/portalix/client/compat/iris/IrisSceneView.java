package dev.portalix.client.compat.iris;

import dev.portalix.client.compat.RenderScope;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.uniforms.CapturedRenderingState;

final class IrisSceneView extends IrisScene {
  @Override
  boolean exchangePrimary(PipelinePool activePool, WorldRenderingPipeline primary) {
    // Walking backwards through a hidden entrance leaves the old primary view
    // visible through the exit. Preserve its history and start the new side clean.
    WorldRenderingPipeline promoted;
    if (pipeline == null) {
      var spare = activePool.available.pollFirst();
      if (spare == null) return false;
      pool = activePool;
      promoted = spare.pipeline();
      ((IrisPipelineHistory) promoted).portalix$invalidateHistory();
    } else {
      if (pool != activePool || needsHistoryReset || !(pipeline instanceof IrisRenderingPipeline)) return false;
      promoted = pipeline;
      exchangeView(promoted);
    }
    promote(primary, promoted);
    exchangeView(primary);
    return true;
  }

  private static void exchangeView(WorldRenderingPipeline pipeline) {
    var targets = ((IrisScenePipeline) pipeline).portalix$targets();
    ((IrisTargetHistory) targets).portalix$exchangeView();
  }

  @Override
  public RenderScope extract() {
    // Hidden views only prepare terrain. Visible passes compute their own fog in renderLevel
    // and share the current frame's light texture, including the player's darkness effect.
    return IrisShaders.active() ? Environment.capture()::apply : null;
  }

  @Override
  RenderScope preserveRenderState() {
    var state = CapturedRenderingState.INSTANCE;
    float realTickDelta = state.getRealTickDelta();
    return () -> state.setRealTickDelta(realTickDelta);
  }
}
