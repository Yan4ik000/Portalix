package dev.portalix.client.portal.render;

import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import dev.portalix.compat.java.ScopedValue;

public final class PortalBackgroundCopy {
  private static final ScopedValue<GpuTexture> TARGET = ScopedValue.newInstance();

  private PortalBackgroundCopy() {}

  public static void copy(CommandEncoder encoder, GpuTexture source, GpuTexture target,
      int x, int y, int width, int height) {
    ScopedValue.where(TARGET, target).run(() ->
        encoder.copyTextureToTexture(source, target, 0, x, y, x, y, width, height));
  }

  public static boolean targets(GpuTexture texture) {
    return TARGET.isBound() && TARGET.get() == texture;
  }
}
