package dev.portalix.client.mixin.carry;

import net.minecraft.world.level.block.entity.ChestLidController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChestLidController.class)
public interface ChestLidAccessor {
  @Accessor("openness")
  void portalix$openness(float openness);

  @Accessor("oOpenness")
  void portalix$previousOpenness(float openness);
}
