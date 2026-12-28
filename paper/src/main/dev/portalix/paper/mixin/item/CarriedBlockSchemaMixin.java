package dev.portalix.paper.mixin.item;

import com.mojang.datafixers.schemas.Schema;
import com.mojang.datafixers.types.templates.TypeTemplate;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.util.datafix.schemas.V3938;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(V3938.class)
abstract class CarriedBlockSchemaMixin {
  // Portalix owns the Contents tag. Leave it intact when upgrading the enclosing 1.21 entity.
  @Inject(method = "registerEntities", at = @At("RETURN"))
  private void portalix$carriedBlock(Schema schema, CallbackInfoReturnable<Map<String, Supplier<TypeTemplate>>> cir) {
    schema.registerSimple(cir.getReturnValue(), "portalix:carried_block");
  }
}
