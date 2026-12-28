package dev.portalix.paper.mixin.item;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.util.Either;
import dev.portalix.paper.PaperLoot;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.resources.RegistryLoadTask$PendingRegistration")
abstract class PortalBuiltinLootMixin {
  @Inject(method = "loadFromResource", at = @At("RETURN"))
  private static void portalix$builtinLoot(
      CallbackInfoReturnable<Either<?, Exception>> cir,
      @Local(argsOnly = true) ResourceKey<?> key, @Local(argsOnly = true) Resource resource) {
    if (key.equals(BuiltInLootTables.ABANDONED_MINESHAFT)
        && cir.getReturnValue().left().orElse(null) instanceof LootTable table) {
      PaperLoot.addAiModule(resource, table);
    }
  }
}
