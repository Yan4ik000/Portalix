package dev.portalix.client.compat.sodium;

final class SodiumShaderLayout {
  static final SodiumShaderAbi.VertexInputs INPUTS = SodiumRenderVersions.SECTION_COLLECTORS
      ? SodiumShaderAbi.VertexInputs.STANDALONE_UNIFORMS : SodiumShaderAbi.VertexInputs.UNIFORM_BLOCK;
  static final boolean OCCLUSION_DEFINE = false;

  private SodiumShaderLayout() {}
}
