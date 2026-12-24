package dev.portalix.gametest.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MouseHandler.class)
public interface ScrollProbe {
  @Invoker("onScroll")
  void portalix$scroll(long handle, double horizontal, double vertical);
}
