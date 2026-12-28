package dev.portalix.paper.mixin.item;

import dev.portalix.PortalixMod;
import java.util.Map;
import net.minecraft.world.item.Item;
import org.bukkit.Material;
import org.bukkit.craftbukkit.util.CraftMagicNumbers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CraftMagicNumbers.class)
abstract class ItemMaterialsMixin {
  @Shadow @Final private static Map<Item, Material> ITEM_MATERIAL;
  @Shadow @Final private static Map<Material, Item> MATERIAL_ITEM;

  @Inject(method = "<clinit>", at = @At("TAIL"))
  private static void portalix$mapItems(CallbackInfo ci) {
    // Only the Material -> Item lookup retains the namespace in CraftMagicNumbers.
    MATERIAL_ITEM.forEach((material, item) -> {
      if (material.getKey().getNamespace().equals(PortalixMod.MOD_ID)) ITEM_MATERIAL.put(item, material);
    });
  }
}
