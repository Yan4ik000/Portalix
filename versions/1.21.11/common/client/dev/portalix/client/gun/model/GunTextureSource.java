package dev.portalix.client.gun.model;

import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

final class GunTextureSource extends SimpleTexture {
  private GunTextureSource(Identifier source) {
    super(source);
  }

  static void register(Identifier id, Identifier source) {
    Minecraft.getInstance().getTextureManager().registerAndLoad(id, new GunTextureSource(source));
  }

  @Override
  public TextureContents loadContents(ResourceManager resources) throws IOException {
    return GunOpaqueTexture.makeOpaque(super.loadContents(resources));
  }
}
