package dev.portalix.client.compat.iris;

import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;

public final class IrisShaderBackend extends IrisGlBackend {
  @Override
  public boolean terrainSeparateOcclusion() {
    return WorldRenderingSettings.INSTANCE.shouldUseSeparateAo();
  }
}
