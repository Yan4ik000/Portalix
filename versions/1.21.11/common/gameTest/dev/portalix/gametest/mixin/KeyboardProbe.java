package dev.portalix.gametest.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(KeyboardHandler.class)
public interface KeyboardProbe {
  @Invoker("keyPress")
  void portalix$keyPress(long handle, int action, KeyEvent event);
}
