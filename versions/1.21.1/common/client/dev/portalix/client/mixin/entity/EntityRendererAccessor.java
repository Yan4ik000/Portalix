package dev.portalix.client.mixin.entity;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EntityRenderer.class)
public interface EntityRendererAccessor {
  @Invoker("getBlockLightLevel")
  int portalix$blockLight(Entity entity, BlockPos position);

  @Invoker("getSkyLightLevel")
  int portalix$skyLight(Entity entity, BlockPos position);
}
