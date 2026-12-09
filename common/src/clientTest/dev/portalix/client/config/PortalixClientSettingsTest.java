package dev.portalix.client.config;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PortalixClientSettingsTest {
  @Test
  void legacySettingsGetOneNestedLayerAndEditsSurviveReload(@TempDir Path directory) throws IOException {
    var file = directory.resolve("portalix-client.json");
    Files.writeString(file, """
        {"showPortalCrosshair":false,"ownPortalRenderDistance":12,"otherPortalRenderDistance":4,"portalAmbientSound":false}
        """);
    PortalixClientSettings.load(directory);
    assertEquals(new PortalixClientSettings(false, 12, 4, 1, false), PortalixClientSettings.get());
    for (int depth : new int[] {0, 1, 2, 3}) {
      var updated = new PortalixClientSettings(false, 12, 4, depth, false);
      assertTrue(PortalixClientSettings.save(updated));
      PortalixClientSettings.load(directory);
      assertEquals(updated, PortalixClientSettings.get());
    }
    for (int value : new int[] {-1, 4, 5, Integer.MAX_VALUE}) {
      Files.writeString(file, "{\"portalRecursionDepth\":" + value + "}");
      PortalixClientSettings.load(directory);
      assertEquals(Math.clamp(value, 0, 3), PortalixClientSettings.get().portalRecursionDepth());
    }
    Files.delete(file);
    PortalixClientSettings.load(directory);
    assertEquals(1, PortalixClientSettings.get().portalRecursionDepth());
  }
}
