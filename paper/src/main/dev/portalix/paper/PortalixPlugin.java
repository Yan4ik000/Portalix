package dev.portalix.paper;

import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;

public final class PortalixPlugin extends JavaPlugin {
  @Override
  public void onEnable() {
    // Horizon must apply BukkitTypes before Paper loads plugins. A plain Paper launch is too late.
    if (Material.getMaterial("PORTALIX_PORTAL_GUN") == null) {
      throw new IllegalStateException("Portalix requires Horizon. Start the server with java -jar horizon.jar --nogui");
    }
  }
}
