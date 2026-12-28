package dev.portalix.client.compat;

public interface ShaderBackend extends ShaderRendering {
  ShaderBackend INSTANCE = OptionalRenderServices.load(ShaderBackend.class, "iris");

  boolean terrainSeparateOcclusion();
  PortalDepthTextures portalDepthTextures();

  record PortalDepthTextures(int world, int hand) {}
}
