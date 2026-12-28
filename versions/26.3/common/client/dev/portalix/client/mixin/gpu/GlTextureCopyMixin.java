package dev.portalix.client.mixin.gpu;

import com.mojang.renderpearl.api.textures.GpuTexture;
import dev.portalix.client.portal.render.PortalBackgroundCopy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlCommandEncoder")
abstract class GlTextureCopyMixin {
  @ModifyArgs(
      method = "copyTextureToTexture",
      at = @At(
          value = "INVOKE",
          target = "Lcom/mojang/renderpearl/backend/opengl/DirectStateAccess;blitFrameBuffers(IIIIIIIIIIII)V"),
      require = 1,
      allow = 1)
  private void portalix$copyTextureRegion(Args args, GpuTexture source, GpuTexture destination,
      int mip, int destX, int destY, int sourceX, int sourceY, int width, int height) {
    if (!PortalBackgroundCopy.targets(destination)) return;
    // A blit needs two corners. Leave coordinates already fixed by another renderer alone.
    if (args.<Integer>get(4) == width) args.set(4, sourceX + width);
    if (args.<Integer>get(5) == height) args.set(5, sourceY + height);
    if (args.<Integer>get(8) == width) args.set(8, destX + width);
    if (args.<Integer>get(9) == height) args.set(9, destY + height);
  }
}
