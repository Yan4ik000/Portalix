package dev.portalix.client.compat.minecraft;

import net.minecraft.client.renderer.LevelRenderer;

final class SceneClouds {
  private SceneClouds() {}

  static void shareTexture(LevelRenderer owner, LevelRenderer scene) {
    var source = MinecraftRenderAccess.clouds(owner).texture;
    var clouds = MinecraftRenderAccess.clouds(scene);
    if (clouds.texture != source) {
      clouds.texture = source;
      clouds.markForRebuild();
    }
  }
}
