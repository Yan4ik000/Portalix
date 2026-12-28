package dev.portalix.mixin.carry;

import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractFurnaceBlockEntity.class)
public interface FurnaceAccessor {
  @Accessor("litDuration")
  int portalix$litDuration();

  @Accessor("litDuration")
  void portalix$setLitDuration(int ticks);
}
