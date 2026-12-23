package dev.portalix.client.compat.iris;

public interface IrisTargetHistory {
  void portalix$invalidateHistory();
  boolean portalix$consumeSetupReset();
  void portalix$exchangeView();
}
