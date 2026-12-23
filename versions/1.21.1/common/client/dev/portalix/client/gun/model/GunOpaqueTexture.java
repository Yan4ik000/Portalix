package dev.portalix.client.gun.model;

import dev.portalix.PortalixMod;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

final class GunOpaqueTexture extends SimpleTexture {
  private GunOpaqueTexture(ResourceLocation source) {
    super(source);
  }

  static ResourceLocation of(ResourceLocation source) {
    ResourceLocation id = PortalixMod.id("opaque/" + source.getNamespace() + "/" + source.getPath());
    // TextureManager discards aliases that failed to load on the previous resource reload.
    var textures = Minecraft.getInstance().getTextureManager();
    if (textures.getTexture(id, null) == null) textures.register(id, new GunOpaqueTexture(source));
    return id;
  }

  @Override
  protected TextureImage getTextureImage(ResourceManager resources) {
    try (var image = super.getTextureImage(resources)) {
      // In an opaque gun material alpha encodes reflectivity, not coverage.
      return new TextureImage(image.getTextureMetadata(),
          image.getImage().mappedCopy(color -> color | 0xFF000000));
    } catch (IOException failure) {
      return new TextureImage(failure);
    }
  }
}
