package dev.portalix.client.mixin.compat.iris.nativebackend;

import net.irisshaders.iris.gl.buffer.ShaderStorageBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ShaderStorageBuffer.class)
public interface IrisStorageBufferAccessor {
  @Invoker("resize")
  void portalix$resize(int width, int height);
}
