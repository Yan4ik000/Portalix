package dev.portalix;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.gun.GunMoisture;
import dev.portalix.item.GunUpgradeRecipe;
import dev.portalix.item.ModItems;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunItem;
import dev.portalix.item.PotatOS;
import dev.portalix.server.portal.PortalChunkTracker;
import dev.portalix.sound.GunSounds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class PortalixMod {
  public static final String MOD_ID = "portalix";

  public static boolean isPortalix(ItemStack stack) {
    return stack.getItem() instanceof PortalGunItem;
  }

  public static ResourceLocation id(String name) {
    return ResourceLocation.fromNamespaceAndPath(MOD_ID, name);
  }

  public static boolean isHoldingPortalix(Player player) {
    return isPortalix(player.getMainHandItem());
  }

  public static void initialize() {
    PortalGunIdentity.initialize();
    PotatOS.initialize();
    GunMoisture.initialize();
    ModItems.initialize();
    CarriedBlock.initialize();
    GunUpgradeRecipe.initialize();
    GunSounds.register();
    PortalChunkTracker.initialize();
  }
}
