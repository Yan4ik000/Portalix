package dev.portalix.paper.mixin.item;

import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.paper.PaperLoot;
import java.util.Map;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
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
      @Local WritableRegistry<?> registry, @Local Map<Identifier, ?> entries) {
    if (!registry.key().equals(Registries.LOOT_TABLE)) return;
    var id = BuiltInLootTables.ABANDONED_MINESHAFT.identifier();
    if (!(entries.get(id) instanceof LootTable loot)) return;
    resources.getResource(FileToIdConverter.registry(Registries.LOOT_TABLE).idToFile(id))
        .ifPresent(resource -> PaperLoot.addAiModule(resource, loot));
  }
}
