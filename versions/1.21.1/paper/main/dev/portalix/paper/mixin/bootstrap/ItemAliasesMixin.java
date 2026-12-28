package dev.portalix.paper.mixin.bootstrap;

import dev.portalix.paper.PaperRegistryPlatform;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MappedRegistry.class)
abstract class ItemAliasesMixin<T> {
  @Shadow @Final ResourceKey<? extends Registry<T>> key;

  // Resolve old names only on reads. Registering them as entries would change the network IDs.
  @ModifyVariable(method = {
      "get(Lnet/minecraft/resources/ResourceLocation;)Ljava/lang/Object;",
      "getHolder(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;"
  }, at = @At("HEAD"), argsOnly = true, require = 2)
  private ResourceLocation portalix$resolveItemId(ResourceLocation id) {
    return key.equals(Registries.ITEM) && id != null ? PaperRegistryPlatform.resolveItem(id) : id;
  }

  @ModifyVariable(method = {
      "get(Lnet/minecraft/resources/ResourceKey;)Ljava/lang/Object;",
      "getHolder(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;"
  }, at = @At("HEAD"), argsOnly = true, require = 2)
  private ResourceKey<?> portalix$resolveItemKey(ResourceKey<?> id) {
    if (!key.equals(Registries.ITEM) || id == null) return id;
    var current = PaperRegistryPlatform.resolveItem(id.location());
    return current == id.location() ? id : ResourceKey.create(Registries.ITEM, current);
  }
}
