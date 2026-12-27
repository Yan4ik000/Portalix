package dev.portalix.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.mojang.logging.LogUtils;
import dev.portalix.portal.PortalViewLimits;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

final class PortalixServerSettings {
  private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

  record Access(boolean restricted, Map<UUID, String> trusted) {
    Access {
      trusted = Collections.unmodifiableMap(new TreeMap<>(trusted));
    }
  }

  private final Path file;
  private Access access;
  private PortalViewLimits limits;
  private boolean closeOnLogout;

  PortalixServerSettings(Path worldDirectory, boolean dedicated) {
    file = worldDirectory.resolve("portalix-server.json");
    var legacy = worldDirectory.resolve("portalix-access.json");
    Path source = file;
    try {
      var document = read(file);
      if (document != null) {
        if (!document.has("access")) throw new JsonParseException("Missing access rules");
        access = readAccess(document.get("access").getAsJsonObject());
        var portals = document.has("portals") ? document.get("portals").getAsJsonObject() : new JsonObject();
        limits = readLimits(portals);
        if (portals.has("closeOnLogout")) {
          var value = portals.get("closeOnLogout").getAsJsonPrimitive();
          if (!value.isBoolean()) throw new JsonParseException("Expected a boolean portals.closeOnLogout");
          closeOnLogout = value.getAsBoolean();
        }
        return;
      }

      source = legacy;
      var rules = read(legacy);
      access = rules == null ? new Access(false, Map.of()) : readAccess(rules);
      limits = PortalViewLimits.UNRESTRICTED;
      source = file;
      if (rules != null || dedicated) save(access, limits, closeOnLogout);
      if (rules != null) {
        // Only retire the original once the complete replacement is on disk.
        try {
          Files.move(legacy, legacy.resolveSibling("portalix-access.json.bak"),
              StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException failure) {
          LogUtils.getLogger().warn("Kept the original Portalix access rules at {}", legacy, failure);
        }
      }
    } catch (IOException | JsonParseException | IllegalStateException | IllegalArgumentException | ArithmeticException failure) {
      throw new IllegalStateException("Could not load Portalix server settings from " + source, failure);
    }
  }

  Access access() {
    return access;
  }

  PortalViewLimits limits() {
    return limits;
  }

  boolean closeOnLogout() {
    return closeOnLogout;
  }

  void setAccess(Access next) throws IOException {
    save(next, limits, closeOnLogout);
  }

  boolean setLimits(PortalViewLimits next) throws IOException {
    if (next.equals(limits)) return false;
    save(access, next, closeOnLogout);
    return true;
  }

  void setCloseOnLogout(boolean enabled) throws IOException {
    if (enabled != closeOnLogout) save(access, limits, enabled);
  }

  private static @Nullable JsonObject read(Path file) throws IOException {
    try (var reader = new JsonReader(Files.newBufferedReader(file))) {
      var document = JSON.getAdapter(JsonElement.class).read(reader);
      if (reader.peek() != JsonToken.END_DOCUMENT) throw new JsonParseException("Trailing data after server settings");
      return document.getAsJsonObject();
    } catch (NoSuchFileException missing) {
      return null;
    }
  }

  private static Access readAccess(JsonObject object) {
    var restricted = object.get("restricted");
    if (restricted == null || !restricted.getAsJsonPrimitive().isBoolean())
      throw new JsonParseException("Expected a boolean access.restricted");
    var trusted = new TreeMap<UUID, String>();
    if (object.has("trusted")) {
      for (var entry : object.get("trusted").getAsJsonObject().entrySet()) {
        var id = UUID.fromString(entry.getKey());
        if (!id.toString().equalsIgnoreCase(entry.getKey()) || !entry.getValue().getAsJsonPrimitive().isString()
            || trusted.containsKey(id))
          throw new JsonParseException("Invalid trusted player " + entry.getKey());
        trusted.put(id, entry.getValue().getAsString());
      }
    }
    return new Access(restricted.getAsBoolean(), trusted);
  }

  private static PortalViewLimits readLimits(JsonObject object) {
    return new PortalViewLimits(
        limit(object, "maxOwnRenderDistance", PortalViewLimits.MAX_OWN_RADIUS),
        limit(object, "maxOtherRenderDistance", PortalViewLimits.MAX_OTHER_RADIUS),
        limit(object, "maxRecursionDepth", PortalViewLimits.MAX_RECURSION_DEPTH));
  }

  private static int limit(JsonObject object, String key, int fallback) {
    if (!object.has(key)) return fallback;
    var value = object.get(key).getAsJsonPrimitive();
    if (!value.isNumber()) throw new JsonParseException("Expected a number for " + key);
    return value.getAsBigDecimal().intValueExact();
  }

  private void save(Access access, PortalViewLimits limits, boolean closeOnLogout) throws IOException {
    var document = new JsonObject();
    var rules = new JsonObject();
    rules.addProperty("restricted", access.restricted());
    rules.add("trusted", JSON.toJsonTree(access.trusted()));
    document.add("access", rules);
    var portals = new JsonObject();
    portals.addProperty("maxOwnRenderDistance", limits.maxOwnRadius());
    portals.addProperty("maxOtherRenderDistance", limits.maxOtherRadius());
    portals.addProperty("maxRecursionDepth", limits.maxRecursionDepth());
    portals.addProperty("closeOnLogout", closeOnLogout);
    document.add("portals", portals);
    var temporary = Files.createTempFile(file.getParent(), "portalix-server-", ".tmp");
    try {
      Files.writeString(temporary, JSON.toJson(document) + "\n");
      try {
        Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException unsupported) {
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
      }
    } finally {
      Files.deleteIfExists(temporary);
    }
    this.access = access;
    this.limits = limits;
    this.closeOnLogout = closeOnLogout;
  }
}
