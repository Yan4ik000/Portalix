package dev.portalix.server;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.portal.PortalViewLimits;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PortalixServerSettingsTest {
  @Test void newAndExistingWorldsKeepPortalsByDefault(@TempDir Path world) throws IOException {
    assertFalse(new PortalixServerSettings(world, true).closeOnLogout());
    Files.writeString(world.resolve("portalix-server.json"), """
        {"access":{"restricted":false},"portals":{"maxOwnRenderDistance":12}}
        """);
    var settings = new PortalixServerSettings(world, true);
    assertFalse(settings.closeOnLogout());
    assertEquals(12, settings.limits().maxOwnRadius());
  }

  @Test void logoutRuleSurvivesAccessAndLimitChanges(@TempDir Path world) throws IOException {
    var settings = new PortalixServerSettings(world, false);
    settings.setCloseOnLogout(true);
    var limits = new PortalViewLimits(12, 6, 0);
    settings.setLimits(limits);
    settings.setAccess(new PortalixServerSettings.Access(true, Map.of()));
    var reloaded = new PortalixServerSettings(world, true);
    assertTrue(reloaded.closeOnLogout());
    reloaded.setCloseOnLogout(false);
    var disabled = new PortalixServerSettings(world, true);
    assertFalse(disabled.closeOnLogout());
    assertTrue(disabled.access().restricted());
    assertEquals(limits, disabled.limits());
  }
}
