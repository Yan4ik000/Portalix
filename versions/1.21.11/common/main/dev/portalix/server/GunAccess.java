package dev.portalix.server;

import java.io.IOException;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

final class GunAccess {
  private final PortalixServerSettings settings;

  GunAccess(PortalixServerSettings settings) {
    this.settings = settings;
  }

  boolean allows(ServerPlayer player) {
    return !restricted() || trusted().containsKey(player.getUUID())
        || player.level().getServer().getPlayerList().isOp(player.nameAndId());
  }

  boolean restricted() {
    return settings.access().restricted();
  }

  Map<UUID, String> trusted() {
    return settings.access().trusted();
  }

  boolean setRestricted(boolean value) throws IOException {
    if (value == restricted()) return false;
    settings.setAccess(new PortalixServerSettings.Access(value, trusted()));
    return true;
  }

  int addTrusted(Collection<NameAndId> profiles) throws IOException {
    var updated = new TreeMap<>(trusted());
    for (var profile : profiles) updated.put(profile.id(), profile.name());
    if (updated.equals(trusted())) return 0;
    int changed = (int) updated.entrySet().stream()
        .filter(entry -> !entry.getValue().equals(trusted().get(entry.getKey()))).count();
    settings.setAccess(new PortalixServerSettings.Access(restricted(), updated));
    return changed;
  }

  void removeTrusted(UUID player) throws IOException {
    var updated = new TreeMap<>(trusted());
    updated.remove(player);
    settings.setAccess(new PortalixServerSettings.Access(restricted(), updated));
  }
}
