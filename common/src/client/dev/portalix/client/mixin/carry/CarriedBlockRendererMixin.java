package dev.portalix.client.mixin.carry;

import dev.portalix.client.carry.CarriedBlockHandoff;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntityRenderDispatcher.class)
abstract class CarriedBlockRendererMixin {
  @Inject(method = "getRenderer(Lnet/minecraft/world/level/block/entity/BlockEntity;)"
      + "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;", at = @At("HEAD"), cancellable = true)
  private void portalix$lifted(BlockEntity entity, CallbackInfoReturnable<?> cir) {
    if (entity.getLevel() instanceof ClientLevel level && CarriedBlockHandoff.of(level).lifted(entity))
      cir.setReturnValue(null);
  }
}
