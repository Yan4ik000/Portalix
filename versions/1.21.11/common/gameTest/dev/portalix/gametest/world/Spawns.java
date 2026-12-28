package dev.portalix.gametest.world;

import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

public final class Spawns {
  private Spawns() {}

  public static Entity create(String id, ServerLevel level) {
    var key = Identifier.withDefaultNamespace(id);
    var type = BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElseThrow(
        () -> new IllegalArgumentException("Unknown entity " + key));
    return Objects.requireNonNull(type.create(level, EntitySpawnReason.COMMAND), id);
  }

  static Entity reload(Entity entity) {
    var registries = entity.level().registryAccess();
    var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
    if (!entity.save(output)) throw new AssertionError("Cannot save " + entity);
    var input = TagValueInput.create(ProblemReporter.DISCARDING, registries, output.buildResult());
    return EntityType.create(entity.getType(), input, entity.level(), EntitySpawnReason.LOAD).orElseThrow();
  }
}
