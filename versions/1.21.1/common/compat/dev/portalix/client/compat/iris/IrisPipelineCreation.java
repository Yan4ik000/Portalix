package dev.portalix.client.compat.iris;

import dev.portalix.client.mixin.compat.iris.IrisStorageBufferAccessor;
import dev.portalix.client.mixin.compat.iris.IrisStorageBuffersAccessor;
import java.util.Set;
import net.irisshaders.iris.gl.program.Program;
import org.lwjgl.opengl.GL20C;

final class IrisPipelineCreation extends IrisScene.Resources {
  private final Set<?> existingBuffers = Set.copyOf(IrisStorageBuffersAccessor.portalix$activeBuffers());

  @Override
  void trackTexture(int texture) {
    resources.add(() -> IrisGl.deleteTexture(texture));
  }

  @Override
  void rollback() {
    Program.unbind();
    resources.reversed().forEach(Runnable::run);
    for (int program : programs) {
      if (GL20C.glIsProgram(program)) IrisGl.deleteProgram(program);
    }
    for (int shader : shaders) {
      if (GL20C.glIsShader(shader) && GL20C.glGetShaderi(shader, GL20C.GL_DELETE_STATUS) == GL20C.GL_FALSE)
        IrisGl.deleteShader(shader);
    }
    IrisStorageBuffersAccessor.portalix$activeBuffers().removeIf(buffer -> {
      if (existingBuffers.contains(buffer)) return false;
      ((IrisStorageBufferAccessor) buffer).portalix$destroy();
      return true;
    });
  }
}
