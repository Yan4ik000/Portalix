package dev.portalix.client.mixin.feature;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderType.class)
public interface RenderTypeStateAccessor {
  @Accessor("state")
  RenderSetup portalix$state();

  @Accessor("name")
  String portalix$name();
}
