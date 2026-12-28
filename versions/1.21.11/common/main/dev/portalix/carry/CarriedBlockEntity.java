package dev.portalix.carry;

import dev.portalix.PortalixMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

abstract class CarriedBlockEntity extends Entity {
  private static final EntityDataAccessor<ItemStack> DISPLAY =
      SynchedEntityData.defineId(CarriedBlockEntity.class, EntityDataSerializers.ITEM_STACK);

  CarriedBlockEntity(EntityType<?> type, Level level) {
    super(type, level);
    blocksBuilding = true;
  }

  public void applyBlockEffects() {
    applyEffectsFromBlocks();
  }

  static EntityType<CarriedBlock> createType() {
    var id = PortalixMod.id("carried_block");
    return EntityType.Builder.<CarriedBlock>of(CarriedBlock::new, MobCategory.MISC)
        .sized(CarriedBlock.WIDTH, 1)
        .clientTrackingRange(10)
        .updateInterval(1)
        .noSummon()
        .noLootTable()
        .build(ResourceKey.create(Registries.ENTITY_TYPE, id));
  }

  static String biomeName(ResourceKey<Biome> biome) {
    return biome.identifier().toString();
  }

  static ResourceKey<Biome> biomeKey(String name) {
    return ResourceKey.create(Registries.BIOME, Identifier.parse(name));
  }

  abstract @Nullable Tag saveContents();

  abstract void readContents(Tag input);

  abstract AABB extend(AABB box);

  @Override
  protected AABB makeBoundingBox(Vec3 position) {
    return extend(super.makeBoundingBox(position));
  }

  void defineDisplay(SynchedEntityData.Builder builder) {
    builder.define(DISPLAY, ItemStack.EMPTY);
  }

  void syncDisplay(ServerLevel level, @Nullable BlockEntity entity) {
    // Only the shelf's public update, never a container's saved inventory.
    if (!(entity instanceof ShelfBlockEntity shelf)) return;
    var stack = new ItemStack(shelf.getBlockState().getBlock());
    stack.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(shelf.getType(), shelf.getUpdateTag(level.registryAccess())));
    entityData.set(DISPLAY, stack);
  }

  public void applyDisplay(BlockEntity entity) {
    var data = entityData.get(DISPLAY).get(DataComponents.BLOCK_ENTITY_DATA);
    if (data != null && data.type() == entity.getType()) data.loadInto(entity, level().registryAccess());
  }

  @Override
  protected void addAdditionalSaveData(ValueOutput output) {
    var data = saveContents();
    if (data != null) output.store("Contents", CarriedBlockStorage.RAW, data);
  }

  @Override
  protected void readAdditionalSaveData(ValueInput input) {
    input.read("Contents", CarriedBlockStorage.RAW).ifPresent(this::readContents);
  }

  @Override
  public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
    return false;
  }
}
