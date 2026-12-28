package dev.portalix.paper;

import org.bukkit.NamespacedKey;

public final class BukkitNames {
  private BukkitNames() {}

  public static NamespacedKey key(String name) {
    return name.startsWith("portalix_")
        ? new NamespacedKey("portalix", name.substring("portalix_".length()))
        : NamespacedKey.minecraft(name);
  }
}
