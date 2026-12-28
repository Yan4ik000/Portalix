package dev.portalix.gametest.gun;

import dev.portalix.PortalixMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;

final class GunVersion {
  private GunVersion() {}

  static String id(SoundInstance sound) {
    return sound.getLocation().toString();
  }

  static boolean placeUpgrade(Minecraft mc) {
    var id = PortalixMod.id("potato_portal_gun");
    if (!mc.player.getRecipeBook().contains(id)) return false;
    var recipe = mc.level.getRecipeManager().byKey(id).orElseThrow();
    mc.gameMode.handlePlaceRecipe(mc.player.inventoryMenu.containerId, recipe, false);
    return true;
  }
}
