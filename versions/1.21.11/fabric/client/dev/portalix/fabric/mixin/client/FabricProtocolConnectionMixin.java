package dev.portalix.fabric.mixin.client;

import dev.portalix.fabric.client.FabricProtocolState;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Connection.class)
abstract class FabricProtocolConnectionMixin implements FabricProtocolState {
  @Unique private volatile boolean portalix$protocolVerified;

  @Override
  public boolean portalix$protocolVerified() {
    return portalix$protocolVerified;
  }

  @Override
  public void portalix$protocolVerified(boolean verified) {
    portalix$protocolVerified = verified;
  }
}
