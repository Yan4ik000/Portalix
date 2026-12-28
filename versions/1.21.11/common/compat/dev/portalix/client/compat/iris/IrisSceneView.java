package dev.portalix.client.compat.iris;

import dev.portalix.client.compat.RenderScope;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.vertices.ImmediateState;

final class IrisSceneView extends IrisScene {
  private Environment environment;

  @Override
  boolean exchangePrimary(PipelinePool activePool, WorldRenderingPipeline primary) {
    // A hidden view owns no pipeline. Only its replacement needs a fresh history.
    if (pipeline == null) {
      pool = activePool;
      preparePipeline();
    }
    if (pool != activePool || needsHistoryReset || !(pipeline instanceof IrisRenderingPipeline)) return false;
    promote(primary, pipeline);
    return true;
  }

  @Override
  public RenderScope extract() {
    return IrisShaders.active() ? new ExtractionScope() : null;
  }

  private final class ExtractionScope implements RenderScope {
    private final Environment previous = Environment.capture();

    @Override
    public void close() {
      environment = Environment.capture();
      previous.apply();
    }
  }

  @Override
  void applyEnvironment() {
    if (environment != null) environment.apply();
  }

  @Override
  RenderScope preserveRenderState() {
    boolean multiply = ImmediateState.safeToMultiply;
    return () -> ImmediateState.safeToMultiply = multiply;
  }
}
