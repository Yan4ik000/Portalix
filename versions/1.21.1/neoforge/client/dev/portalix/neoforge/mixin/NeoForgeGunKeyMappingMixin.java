package dev.portalix.neoforge.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.client.gun.GunInputHandler;
import java.util.List;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(KeyMapping.class)
abstract class NeoForgeGunKeyMappingMixin {
  @ModifyExpressionValue(method = "click", at = @At(value = "INVOKE", target =
      "Lnet/neoforged/neoforge/client/settings/KeyMappingLookup;getAll(Lcom/mojang/blaze3d/platform/InputConstants$Key;)Ljava/util/List;"))
  private static List<KeyMapping> portalix$resolveSharedKeys(List<KeyMapping> matches) {
    return GunInputHandler.resolveSharedKeys(matches);
  }
}
