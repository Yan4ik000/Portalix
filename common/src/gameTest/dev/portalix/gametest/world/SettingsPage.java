package dev.portalix.gametest.world;

import dev.portalix.client.compat.minecraft.GuiAccess;
import dev.portalix.client.config.PortalixSettingsScreen;
import dev.portalix.gametest.Course;
import dev.portalix.platform.ModPresence;
import java.util.ServiceLoader;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public interface SettingsPage {
  Screen create(Screen parent);

  static void check(Course c) {
    var mods = ModPresence.INSTANCE;
    if (!mods.loaderId().equals("fabric") || !mods.isLoaded("modmenu")) return;
    c.label("Portalix settings in Mod Menu");
    var factory = ServiceLoader.load(SettingsPage.class, SettingsPage.class.getClassLoader())
        .findFirst().orElseThrow();
    var parent = c.readClient(GuiAccess::screen);
    try {
      c.client(mc -> {
        var settings = factory.create(parent);
        c.check(settings instanceof PortalixSettingsScreen, "Mod Menu provides the Portalix settings page");
        GuiAccess.setScreen(mc, settings);
      });
      c.photo("settings");
      c.client(mc -> {
        var page = GuiAccess.screen(mc);
        c.check(page instanceof PortalixSettingsScreen, "Portalix settings open");
        for (String option : new String[] {"crosshair", "portal_ambient_sound", "own_portal_distance",
            "other_portal_distance", "recursion_depth"}) {
          var label = Component.translatable("options.portalix." + option).getString();
          c.check(page.children().stream().anyMatch(child -> child instanceof AbstractWidget button
              && button.getMessage().getString().contains(label)
              && button.getX() >= 0 && button.getX() + button.getWidth() <= page.width
              && button.getY() >= 0 && button.getY() + button.getHeight() <= page.height
              && button.isMouseOver(button.getX() + button.getWidth() / 2, button.getY() + button.getHeight() / 2)),
              "Visible setting: " + label);
        }
      });
    } finally {
      c.client(mc -> GuiAccess.setScreen(mc, parent));
    }
  }
}
