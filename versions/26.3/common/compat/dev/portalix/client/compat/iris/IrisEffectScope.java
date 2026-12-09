package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.portalix.client.compat.RenderScope;
import net.irisshaders.iris.vertices.ImmediateState;

final class IrisEffectScope implements RenderScope {
  private final RenderScope targetScope;
  private final boolean bypass = ImmediateState.bypass;
  private final boolean multiply = ImmediateState.safeToMultiply;

  IrisEffectScope(RenderTarget target) {
    targetScope = target == null ? null : IrisEffectTarget.override(target);
    ImmediateState.bypass = true;
    ImmediateState.safeToMultiply = false;
  }

  @Override
  public void close() {
    if (targetScope != null) targetScope.close();
    ImmediateState.bypass = bypass;
    ImmediateState.safeToMultiply = multiply;
  }
}
