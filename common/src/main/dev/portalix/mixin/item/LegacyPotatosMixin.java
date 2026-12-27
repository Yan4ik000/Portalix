package dev.portalix.mixin.item;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.portalix.item.LegacyPotatos;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
abstract class LegacyPotatosMixin {
  @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", remap = false, target =
      "Lcom/mojang/serialization/Codec;lazyInitialized(Ljava/util/function/Supplier;)Lcom/mojang/serialization/Codec;"))
  private static Codec<ItemStack> portalix$legacyGun(Codec<ItemStack> codec) {
    return codec.mapResult(LegacyPotatos.INSTANCE);
  }

  // Since 1.21.11 inventories read the slot and the stack together through MAP_CODEC.
  @ModifyExpressionValue(method = "<clinit>", require = 0, at = @At(value = "INVOKE", remap = false, target =
      "Lcom/mojang/serialization/MapCodec;recursive(Ljava/lang/String;Ljava/util/function/Function;)Lcom/mojang/serialization/MapCodec;"))
  private static MapCodec<ItemStack> portalix$legacyInventoryGun(MapCodec<ItemStack> codec) {
    return codec.mapResult(LegacyPotatos.INSTANCE);
  }
}
