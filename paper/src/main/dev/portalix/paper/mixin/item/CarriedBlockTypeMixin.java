package dev.portalix.paper.mixin.item;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.paper.CraftCarriedBlock;
import org.bukkit.craftbukkit.entity.CraftEntityTypes;
import org.bukkit.craftbukkit.entity.CraftEntityTypes.EntityTypeData;
import org.bukkit.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CraftEntityTypes.class)
abstract class CarriedBlockTypeMixin {
  @Shadow
  private static void register(EntityTypeData<?, ?> type) {
    throw new AssertionError();
  }

  @Inject(method = "<clinit>", at = @At("TAIL"))
  private static void portalix$register(CallbackInfo ci) {
    register(new EntityTypeData<CraftCarriedBlock, CarriedBlock>(
        EntityType.valueOf("PORTALIX_CARRIED_BLOCK"), CraftCarriedBlock.class, CraftCarriedBlock::new, null));
  }
}
