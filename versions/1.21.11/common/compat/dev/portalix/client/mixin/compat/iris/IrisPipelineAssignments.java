package dev.portalix.client.mixin.compat.iris;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import it.unimi.dsi.fastutil.Function;
import net.irisshaders.iris.pipeline.IrisPipelines;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = IrisPipelines.class, remap = false)
public interface IrisPipelineAssignments {
  @Invoker("assignToShadow")
  static void portalix$assignShadow(RenderPipeline pipeline, Function<IrisRenderingPipeline, ShaderKey> shader) {
    throw new AssertionError();
  }
}
