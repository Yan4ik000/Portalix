package dev.portalix.gametest.gun;

import dev.portalix.item.GunUpgradeRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.item.crafting.display.SlotDisplay;

final class GunVersion {
  private GunVersion() {}

  static String id(SoundInstance sound) {
    return sound.getIdentifier().toString();
  }

  static boolean placeUpgrade(Minecraft mc) {
    for (var collection : mc.player.getRecipeBook().getCollections()) {
      for (var entry : collection.getRecipes()) {
        if (entry.display().result() instanceof SlotDisplay.ItemStackSlotDisplay result
            && GunUpgradeRecipe.installsPotatos(result)) {
          mc.gameMode.handlePlaceRecipe(mc.player.inventoryMenu.containerId, entry.id(), false);
          return true;
        }
      }
    }
    return false;
  }
}
