package dev.portalix.client.mixin.compat.iris;

import dev.portalix.client.compat.iris.IrisScenePipeline;
import net.irisshaders.iris.gl.buffer.ShaderStorageBufferHolder;
import net.irisshaders.iris.gl.framebuffer.GlFramebuffer;
import net.irisshaders.iris.gl.program.ComputeProgram;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.targets.RenderTargets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(IrisRenderingPipeline.class)
public interface IrisRenderingPipelineAccessor extends IrisScenePipeline.Legacy {
  @Accessor("initializedBlockIds")
  boolean portalix$blockIdsInitialized();

  @Accessor("initializedBlockIds")
  void portalix$blockIdsInitialized(boolean initialized);

  @Accessor("defaultFB")
  GlFramebuffer portalix$beforeTranslucents();

  @Accessor("defaultFBAlt")
  GlFramebuffer portalix$afterTranslucents();

  @Accessor("renderTargets")
  RenderTargets portalix$targets();

  @Accessor("shaderStorageBufferHolder")
  ShaderStorageBufferHolder portalix$storage();

  @Accessor("shadowComputes")
  ComputeProgram[] portalix$shadowComputes();
}
