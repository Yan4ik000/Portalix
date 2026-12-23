package dev.portalix.neoforge.mixin;

import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Entity.class)
public interface NeoForgeFluidHeightAccessor {
  @Accessor(value = "forgeFluidTypeHeight", remap = false)
  Object2DoubleMap<FluidType> portalix$fluidTypeHeights();
}
