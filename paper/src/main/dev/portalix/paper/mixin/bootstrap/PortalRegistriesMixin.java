package dev.portalix.paper.mixin.bootstrap;

import dev.portalix.PortalixMod;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(BuiltInRegistries.class)
abstract class PortalRegistriesMixin {
  // Paper runs this callback after vanilla registration and before freezing the registries.
  @ModifyVariable(method = "bootStrap(Ljava/lang/Runnable;)V", at = @At("HEAD"), argsOnly = true)
  private static Runnable portalix$register(Runnable bootstrap) {
    return () -> {
      bootstrap.run();
      PortalixMod.initialize();
    };
  }
}
