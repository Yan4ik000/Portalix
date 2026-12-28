package dev.portalix.paper.mixin.network;

import dev.portalix.paper.network.PaperConnection;
import dev.portalix.paper.network.PaperHandshake;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Connection.class)
abstract class ConnectionMixin implements PaperConnection {
  @Unique private final PaperHandshake portalix$handshake = new PaperHandshake();

  @Override
  public PaperHandshake portalix$handshake() {
    return portalix$handshake;
  }
}
