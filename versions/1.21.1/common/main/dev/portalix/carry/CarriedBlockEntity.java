package dev.portalix.carry;

import dev.portalix.PortalixMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

abstract class CarriedBlockEntity extends Entity {
  CarriedBlockEntity(EntityType<?> type, Level level) {
    super(type, level);
    blocksBuilding = true;
  }

  public void applyBlockEffects() {
    // Entity.move already processes the traversed blocks on this version.
  }

  static EntityType<CarriedBlock> createType() {
    var id = PortalixMod.id("carried_block");
    return EntityType.Builder.<CarriedBlock>of(CarriedBlock::new, MobCategory.MISC)
        .sized(CarriedBlock.WIDTH, 1)
        .clientTrackingRange(10)
        .updateInterval(1)
        .noSummon()
        .build(id.toString());
  }

  static String biomeName(ResourceKey<Biome> biome) {
    return biome.location().toString();
  }

  static ResourceKey<Biome> biomeKey(String name) {
    return ResourceKey.create(Registries.BIOME, ResourceLocation.parse(name));
  }

  abstract @Nullable Tag saveContents();

  abstract void readContents(Tag input);

  abstract AABB extend(AABB box);

  @Override
  protected AABB makeBoundingBox() {
    return extend(super.makeBoundingBox());
  }

  // Shelves with visible items were introduced after 1.21.1.
  void defineDisplay(SynchedEntityData.Builder builder) {}

  void syncDisplay(ServerLevel level, @Nullable BlockEntity entity) {}

  @Override
  protected void addAdditionalSaveData(CompoundTag tag) {
    var data = saveContents();
    if (data != null) tag.put("Contents", data);
  }

  @Override
  protected void readAdditionalSaveData(CompoundTag tag) {
    if (tag.contains("Contents")) readContents(tag.get("Contents"));
  }
}
