package dev.portalix.paper.mixin.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.item.PortalLoot;
import java.util.Map;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ReloadableServerRegistries.class)
abstract class PortalBuiltinLootMixin {
  @Inject(method = "*", at = @At(value = "INVOKE", target =
      "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V"),
      require = 1, allow = 1)
  private static void portalix$builtinLoot(
      CallbackInfoReturnable<?> cir, @Local(argsOnly = true) ResourceManager resources,
      @Local(argsOnly = true) RegistryOps<JsonElement> ops, @Local WritableRegistry<?> registry,
      @Local Map<ResourceLocation, JsonElement> entries) {
    if (!registry.key().equals(Registries.LOOT_TABLE)) return;
    var id = BuiltInLootTables.ABANDONED_MINESHAFT.location();
    var entry = entries.get(id);
    if (entry == null || !entry.isJsonObject()) return;
    var files = FileToIdConverter.json(Registries.elementsDirPath(Registries.LOOT_TABLE));
    resources.getResource(files.idToFile(id))
        .filter(resource -> resource.knownPackInfo().isPresent()
            || resource.source().location().source() == PackSource.BUILT_IN)
        .ifPresent(resource -> {
          // Paper only binds the loot table holders at freeze. Extend the input before decoding.
          var loot = entry.getAsJsonObject();
          if (!loot.has("pools")) loot.add("pools", new JsonArray());
          loot.getAsJsonArray("pools").add(LootPool.CODEC.encodeStart(ops, PortalLoot.aiModulePool().build())
              .getOrThrow());
        });
  }
}
