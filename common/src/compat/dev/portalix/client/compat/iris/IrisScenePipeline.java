package dev.portalix.client.compat.iris;

import java.util.Arrays;
import java.util.Objects;
import net.irisshaders.iris.gl.buffer.ShaderStorageBufferHolder;
import net.irisshaders.iris.gl.program.ComputeProgram;
import net.irisshaders.iris.targets.RenderTargets;

public interface IrisScenePipeline {
  interface Legacy extends IrisScenePipeline {
    ComputeProgram[] portalix$shadowComputes();
    ShaderStorageBufferHolder portalix$storage();

    default boolean portalix$compactPrewarm() {
      return Arrays.stream(portalix$shadowComputes()).noneMatch(Objects::nonNull);
    }

    default void portalix$bindStorage() {
      var storage = portalix$storage();
      if (storage != null) storage.setupBuffers();
    }
  }

  RenderTargets portalix$targets();
  boolean portalix$blockIdsInitialized();
  void portalix$blockIdsInitialized(boolean initialized);
  boolean portalix$compactPrewarm();
  void portalix$bindStorage();
}
