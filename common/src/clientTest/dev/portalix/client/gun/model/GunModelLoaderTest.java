package dev.portalix.client.gun.model;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.item.PortalixVariant;
import dev.portalix.resource.ModAssetLoader;
import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GunModelLoaderTest {
  private static final String TEXTURES = "/assets/portalix/textures/model/";

  @ParameterizedTest
  @ValueSource(strings = {"view", "world"})
  void bundledMeshLoadsWithItsMetadata(String kind) throws IOException {
    var asset = GunModelLoader.load(kind);
    assertFalse(asset.groups().isEmpty());
    for (var group : asset.groups()) {
      var base = texture(group.texture());
      if (group.material().equals("v_portalix") || group.material().equals("w_portalix")) {
        for (var variant : PortalixVariant.values()) {
          if (variant.skin().isEmpty()) continue;
          var skin = texture(group.texture() + variant.skin());
          assertEquals(base.getWidth(), skin.getWidth(), variant.name());
          assertEquals(base.getHeight(), skin.getHeight(), variant.name());
        }
      }
    }
    assertTrue(asset.clips().containsKey("idle"));
    assertEquals(GunAttachment.values().length, asset.attachments().size());
    assertEquals(GunPose.values().length, asset.presentation().size());
    assertEquals(kind.equals("world"), asset.world());
  }

  private static BufferedImage texture(String name) throws IOException {
    String path = TEXTURES + name + ".png";
    try (var stream = ModAssetLoader.open(path)) {
      var image = ImageIO.read(stream);
      assertNotNull(image, path);
      return image;
    }
  }
}
