package dev.portalix.gametest.world;

import com.terraformersmc.modmenu.ModMenu;
import dev.portalix.PortalixMod;
import net.minecraft.client.gui.screens.Screen;

public final class ModMenuSettings implements SettingsPage {
  @Override
  public Screen create(Screen parent) {
    return ModMenu.getConfigScreen(PortalixMod.MOD_ID, parent);
  }
}
