package dev.portalix.gametest.movement.mixin;

import dev.portalix.client.config.PortalixClientSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = PortalixClientSettings.class, remap = false)
public interface PreviewSettings {
  // Only the running test should see the override. Never persist it to the user's config.
  @Accessor("current")
  static void set(PortalixClientSettings settings) {
    throw new AssertionError();
  }
}
