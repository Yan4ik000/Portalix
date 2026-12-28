package dev.portalix.client.compat.iris;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.Supplier;
import net.irisshaders.iris.gl.buffer.ShaderStorageBufferHolder;
import net.irisshaders.iris.gl.program.ComputeProgram;

public interface IrisLegacyPipeline extends IrisScenePipeline {
  ComputeProgram[] portalix$shadowComputes();
  ShaderStorageBufferHolder portalix$storage();

  @Override
  default Supplier<IrisScene.Resources> portalix$resourceTracker() {
    return IrisPipelineCreation::new;
  }

  @Override
  default boolean portalix$compactPrewarm() {
    return Arrays.stream(portalix$shadowComputes()).noneMatch(Objects::nonNull);
  }

  @Override
  default void portalix$bindStorage() {
    var storage = portalix$storage();
    if (storage != null) storage.setupBuffers();
  }
}
