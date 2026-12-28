package dev.portalix.paper.mixin.bootstrap;

import dev.portalix.paper.PaperRegistryPlatform;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MappedRegistry.class)
abstract class ItemAliasesMixin<T> {
  @Shadow @Final private ResourceKey<? extends Registry<T>> key;

  // Resolve old names only on reads. Registering them as entries would change the network IDs.
  @ModifyVariable(method = {
      "getValue(Lnet/minecraft/resources/Identifier;)Ljava/lang/Object;",
      "get(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;"
  }, at = @At("HEAD"), argsOnly = true, require = 2)
  private Identifier portalix$resolveItemId(Identifier id) {
    return key.equals(Registries.ITEM) && id != null ? PaperRegistryPlatform.resolveItem(id) : id;
  }

  @ModifyVariable(method = {
      "getValue(Lnet/minecraft/resources/ResourceKey;)Ljava/lang/Object;",
      "get(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;"
  }, at = @At("HEAD"), argsOnly = true, require = 2)
  private ResourceKey<?> portalix$resolveItemKey(ResourceKey<?> id) {
    if (!key.equals(Registries.ITEM) || id == null) return id;
    var current = PaperRegistryPlatform.resolveItem(id.identifier());
    return current == id.identifier() ? id : ResourceKey.create(Registries.ITEM, current);
  }
}
