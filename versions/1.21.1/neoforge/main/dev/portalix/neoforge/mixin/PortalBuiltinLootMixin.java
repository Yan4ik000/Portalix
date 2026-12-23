package dev.portalix.neoforge.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.WritableRegistry;
import java.util.function.BiConsumer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.item.PortalLoot;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ReloadableServerRegistries.class)
abstract class PortalBuiltinLootMixin {
  @WrapOperation(method = "*", at = @At(value = "INVOKE", target =
      "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V"), require = 1, allow = 1)
  private static void portalix$builtinLoot(
      Map<?, ?> entries, BiConsumer<?, ?> parse, Operation<Void> original,
      @Local(argsOnly = true) ResourceManager resources,
      @Local WritableRegistry<?> registry) {
    original.call(entries, parse);
    if (!registry.key().equals(Registries.LOOT_TABLE)) return;
    var id = BuiltInLootTables.ABANDONED_MINESHAFT.location();
    if (!(registry.get(id) instanceof LootTable loot)) return;
    var files = FileToIdConverter.json(Registries.elementsDirPath(Registries.LOOT_TABLE));
    resources.getResource(files.idToFile(id))
        .filter(resource -> resource.knownPackInfo().isPresent()
            || resource.source().location().source() == PackSource.BUILT_IN)
        .ifPresent(resource -> loot.addPool(PortalLoot.aiModulePool().build()));
  }
}
