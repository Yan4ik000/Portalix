package dev.portalix.client.compat.iris;

import java.util.function.Supplier;
import net.irisshaders.iris.targets.RenderTargets;

public interface IrisScenePipeline {
  default Supplier<IrisScene.Resources> portalix$resourceTracker() {
    return null;
  }

  RenderTargets portalix$targets();
  boolean portalix$blockIdsInitialized();
  void portalix$blockIdsInitialized(boolean initialized);
  boolean portalix$compactPrewarm();
  void portalix$bindStorage();
}
