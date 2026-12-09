package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.portalix.client.mixin.compat.iris.IrisPipelineAssignments;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.api.v0.IrisProgram;
import net.irisshaders.iris.pipeline.programs.ShaderKey;

final class IrisPipelineState {
  private IrisPipelineState() {}

  static void registerEmissive(RenderPipeline pipeline) {
    IrisApi.getInstance().assignPipeline(pipeline, IrisProgram.EMISSIVE_ENTITIES);
    IrisPipelineAssignments.portalix$assignShadow(pipeline, ignored -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
  }
}
