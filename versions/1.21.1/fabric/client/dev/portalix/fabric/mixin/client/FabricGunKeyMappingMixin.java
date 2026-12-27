package dev.portalix.fabric.mixin.client;

import dev.portalix.client.gun.SharedGunKeys;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(KeyMapping.class)
public abstract class FabricGunKeyMappingMixin {
  // Vanilla 1.21.1 stores just one action per key. NeoForge already dispatches to all matches.
  @ModifyVariable(method = {"click", "set"}, at = @At("STORE"), require = 2)
  private static KeyMapping portalix$resolveSharedKey(KeyMapping mapping) {
    return SharedGunKeys.resolve(mapping);
  }
}
