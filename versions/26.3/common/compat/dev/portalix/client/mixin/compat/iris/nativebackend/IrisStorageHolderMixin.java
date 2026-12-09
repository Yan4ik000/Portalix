package dev.portalix.client.mixin.compat.iris.nativebackend;

import dev.portalix.client.compat.iris.IrisStorageHistory;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.irisshaders.iris.gl.buffer.ShaderStorageBuffer;
import net.irisshaders.iris.gl.buffer.ShaderStorageBufferHolder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ShaderStorageBufferHolder.class)
abstract class IrisStorageHolderMixin implements IrisStorageHistory {
  @Shadow @Final private Int2ObjectMap<ShaderStorageBuffer> buffers;
  @Shadow private int cachedWidth;
  @Shadow private int cachedHeight;

  @Override
  public void portalix$restoreInitialContents() {
    for (var buffer : buffers.values())
      ((IrisStorageBufferAccessor) (Object) buffer).portalix$resize(cachedWidth, cachedHeight);
  }
}
