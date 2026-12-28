package dev.portalix.gametest.gun;

import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;
import dev.portalix.client.portal.scene.PortalSceneManager;
import org.joml.Vector4f;

final class BlackTarget {
  private BlackTarget() {}

  static PortalSceneManager.Scene create() {
    var target = new TextureTarget(1, 1, false, Minecraft.ON_OSX);
    target.setClearColor(0, 0, 0, 1);
    target.clear(Minecraft.ON_OSX);
    Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    return new PortalSceneManager.Scene(target, new Vector4f(1, 1, 0, 0), null, 0, null);
  }
}
