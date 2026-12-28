package dev.portalix.client.compat.iris;

import dev.portalix.client.compat.RenderScope;

abstract class IrisGlBackend extends IrisSceneBackend {
  @Override
  public boolean supportsColorEffects() {
    return IrisEffectFramebuffer.supportsColorEffects();
  }

  @Override
  public RenderScope beginEffect() {
    return IrisEffectFramebuffer.begin();
  }
}
