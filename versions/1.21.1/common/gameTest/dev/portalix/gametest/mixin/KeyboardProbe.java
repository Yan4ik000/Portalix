package dev.portalix.gametest.mixin;

import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(KeyboardHandler.class)
public interface KeyboardProbe {
  @Invoker("keyPress")
  void portalix$keyPress(long handle, int key, int scan, int action, int modifiers);
}
