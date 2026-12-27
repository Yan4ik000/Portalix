package dev.portalix.client.gun.model;

import dev.portalix.PortalixMod;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;

final class GunOpaqueTexture {
  // TextureManager owns these textures and reloads them from their original resources.
  private static final Map<Identifier, Identifier> TEXTURES = new HashMap<>();

  private GunOpaqueTexture() {}

  static Identifier of(Identifier source) {
    return TEXTURES.computeIfAbsent(source, texture -> {
      Identifier id = PortalixMod.id("opaque/" + texture.getNamespace() + "/" + texture.getPath());
      GunTextureSource.register(id, texture);
      return id;
    });
  }

  static TextureContents makeOpaque(TextureContents contents) {
    try (contents) {
      // Alpha in an opaque gun material does not control surface coverage.
      return new TextureContents(
          contents.image().mappedCopy(color -> color | 0xFF000000), contents.metadata());
    }
  }
}
