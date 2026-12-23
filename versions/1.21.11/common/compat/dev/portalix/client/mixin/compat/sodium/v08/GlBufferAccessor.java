package dev.portalix.client.mixin.compat.sodium.v08;

import com.mojang.blaze3d.opengl.GlBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GlBuffer.class)
public interface GlBufferAccessor {
  @Accessor("handle")
  int portalix$handle();
}
