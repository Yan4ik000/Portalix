package dev.portalix.gametest.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class BenchmarkTimerMixin {
  @Unique private static final boolean portalix$benchmark = "benchmark".equals(System.getProperty("portalix.gameTests"));

  // Enable Minecraft's existing GPU timer without drawing the debug overlay over the scene.
  @ModifyExpressionValue(method = "renderFrame", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntryList;isCurrentlyEnabled(Lnet/minecraft/resources/Identifier;)Z"), allow = 1)
  private boolean measureGPU(boolean enabled) {
    return enabled || portalix$benchmark;
  }
}
