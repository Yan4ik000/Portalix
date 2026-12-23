package dev.portalix.fabric.mixin.client;

import dev.portalix.client.gun.GunInputHandler;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(KeyMapping.class)
public abstract class FabricGunKeyMappingMixin {
  // Vanilla 1.21.1 stores just one action per key. NeoForge already dispatches to all matches.
  @ModifyVariable(method = "click", at = @At("STORE"))
  private static KeyMapping portalix$resolveSharedKey(KeyMapping mapping) {
    return GunInputHandler.resolveSharedKey(mapping);
  }
}
