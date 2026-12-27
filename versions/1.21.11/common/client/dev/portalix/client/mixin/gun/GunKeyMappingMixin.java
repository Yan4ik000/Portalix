package dev.portalix.client.mixin.gun;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.InputConstants;
import dev.portalix.client.gun.SharedGunKeys;
import java.util.ArrayList;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(KeyMapping.class)
abstract class GunKeyMappingMixin {
  // Resolve only the click. A key release must reach all bindings even after switching items.
  @WrapOperation(method = "click", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/KeyMapping;forAllKeyMappings(Lcom/mojang/blaze3d/platform/InputConstants$Key;Ljava/util/function/Consumer;)V"))
  private static void portalix$resolveSharedKeys(InputConstants.Key key, Consumer<KeyMapping> click,
      Operation<Void> original) {
    var matches = new ArrayList<KeyMapping>(2);
    original.call(key, (Consumer<KeyMapping>) matches::add);
    SharedGunKeys.resolve(matches).forEach(click);
  }
}
