package dev.portalix.gametest.movement.mixin;

import dev.portalix.server.PortalServerSession;
import dev.portalix.server.portal.GunPortalRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = PortalServerSession.class, remap = false)
public interface RegistryAccess {
  @Accessor("portalRegistry")
  GunPortalRegistry registry();
}
