package dev.portalix.client.gun.model;

import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

final class GunTextureSource extends TextureProvider2d {
  private final Identifier source;

  private GunTextureSource(Identifier source) {
    this.source = source;
  }

  static void register(Identifier id, Identifier source) {
    Minecraft.getInstance().getTextureManager().registerProvider(id, new GunTextureSource(source));
  }

  @Override
  public TextureContents prepareState(ResourceManager resources, Identifier id) throws IOException {
    return GunOpaqueTexture.makeOpaque(super.prepareState(resources, source));
  }
}
