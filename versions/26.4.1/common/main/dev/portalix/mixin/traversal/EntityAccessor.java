package dev.portalix.mixin.traversal;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface EntityAccessor {
  @Accessor("firstTick")
  boolean portalix$firstTick();

  @Invoker("onEnterFluid")
  void portalix$onEnterFluid(Holder<Fluid> fluid);

  @Accessor("fluidInteraction")
  EntityFluidInteraction portalix$fluidInteraction();
}
