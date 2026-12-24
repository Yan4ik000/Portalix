package dev.portalix.gametest.world;

import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;

public final class Spawns {
  private Spawns() {}

  public static Entity create(String id, ServerLevel level) {
    var key = Identifier.withDefaultNamespace(id);
    var type = BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElseThrow(
        () -> new IllegalArgumentException("Unknown entity " + key));
    return Objects.requireNonNull(type.create(level, EntitySpawnReason.COMMAND), id);
  }
}
