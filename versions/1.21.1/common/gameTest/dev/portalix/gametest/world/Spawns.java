package dev.portalix.gametest.world;

import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

public final class Spawns {
  private Spawns() {}

  public static Entity create(String id, ServerLevel level) {
    var key = ResourceLocation.withDefaultNamespace(id.equals("splash_potion") ? "potion" : id);
    var type = BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElseThrow(
        () -> new IllegalArgumentException("Unknown entity " + key));
    return Objects.requireNonNull(type.create(level), id);
  }

  static Entity reload(Entity entity) {
    var tag = new CompoundTag();
    if (!entity.save(tag)) throw new AssertionError("Cannot save " + entity);
    return EntityType.create(tag, entity.level()).orElseThrow();
  }
}
