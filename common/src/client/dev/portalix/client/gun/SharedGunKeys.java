package dev.portalix.client.gun;

import static dev.portalix.client.gun.GunInputHandler.grabKey;
import static dev.portalix.client.gun.GunInputHandler.resetKey;

import dev.portalix.client.compat.minecraft.GuiAccess;
import dev.portalix.gun.GunPermissions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public final class SharedGunKeys {
  private SharedGunKeys() {}

  public static KeyMapping resolve(KeyMapping mapping) {
    if (mapping == null || grabKey == null || resetKey == null) return mapping;
    Minecraft client = Minecraft.getInstance();
    KeyMapping swap = client.options.keySwapOffhand;
    if (mapping != swap && mapping != grabKey && mapping != resetKey && !irisReload(mapping)) return mapping;
    // Fabric 1.21.1 keeps just one binding per key. A rebind may change
    // which action wins, so also recover Iris when the gun is put away.
    if (gunControlsActive(client)) {
      if (mapping.same(grabKey)) return grabKey;
      if (mapping.same(resetKey)) return resetKey;
    } else if (mapping == grabKey || mapping == resetKey) {
      if (mapping.same(swap)) return swap;
      for (var key : client.options.keyMappings)
        if (irisReload(key) && mapping.same(key)) return key;
    }
    return mapping;
  }

  public static List<KeyMapping> resolve(List<KeyMapping> matches) {
    // NeoForge has already selected the active modifiers and conflict contexts.
    if (matches.size() < 2 || grabKey == null || resetKey == null) return matches;
    if (!matches.contains(resetKey) && !matches.contains(grabKey)) return matches;
    var client = Minecraft.getInstance();
    var swap = client.options.keySwapOffhand;
    boolean active = gunControlsActive(client);
    var resolved = new ArrayList<>(matches);
    for (var key : matches) {
      if (key != swap && !irisReload(key)) continue;
      for (var gun : matches)
        if ((gun == grabKey || gun == resetKey) && gun.same(key)) resolved.remove(active ? key : gun);
    }
    return resolved;
  }

  private static boolean irisReload(KeyMapping key) {
    return "iris.keybind.reload".equals(key.getName());
  }

  private static boolean gunControlsActive(Minecraft client) {
    return GuiAccess.screen(client) == null && !client.isPaused() && GunPermissions.canUse(client.player);
  }
}
