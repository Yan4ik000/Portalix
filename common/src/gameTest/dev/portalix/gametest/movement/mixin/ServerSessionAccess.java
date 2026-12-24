package dev.portalix.gametest.movement.mixin;

import dev.portalix.server.PortalServerEvents;
import dev.portalix.server.PortalServerSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = PortalServerEvents.class, remap = false)
public interface ServerSessionAccess {
  @Accessor("session")
  static PortalServerSession session() {
    throw new AssertionError();
  }
}
