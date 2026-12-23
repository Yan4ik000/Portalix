package dev.portalix.client.mixin.camera;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Camera.class)
public interface CameraAccessor {
  @Accessor("entity")
  void portalix$entity(Entity entity);

  @Accessor("partialTickTime")
  void portalix$partialTickTime(float partialTick);

  @Accessor("level")
  void portalix$level(BlockGetter level);
}
