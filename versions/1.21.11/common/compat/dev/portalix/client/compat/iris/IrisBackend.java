package dev.portalix.client.compat.iris;

abstract class IrisBackend extends IrisGlBackend {
  @Override
  public void clearEffects() {
    IrisEffectFramebuffer.clear();
  }

  @Override
  public void endFrame() {
    IrisEffectFramebuffer.endFrame();
  }

  @Override
  public void clearComposite() {
    IrisPortalComposite.clear();
  }
}
