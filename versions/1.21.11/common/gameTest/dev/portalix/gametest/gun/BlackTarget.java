package dev.portalix.gametest.gun;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.portal.scene.PortalSceneManager;
import org.joml.Vector4f;

final class BlackTarget {
  private BlackTarget() {}

  static PortalSceneManager.Scene create() {
    var target = new TextureTarget("Shader test", 1, 1, false);
    RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(),
        0xff000000);
    return new PortalSceneManager.Scene(target, new Vector4f(1, 1, 0, 0), null, 0, null);
  }
}
