package dev.portalix.client.compat.iris;

import dev.portalix.client.compat.RenderScope;

public interface IrisTargetHistory {
  void portalix$invalidateHistory();
  boolean portalix$consumeSetupReset();

  static RenderScope preserveFramebuffer() {
    return null;
  }
}
