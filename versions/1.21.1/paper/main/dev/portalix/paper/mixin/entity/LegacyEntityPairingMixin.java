package dev.portalix.paper.mixin.entity;

import dev.portalix.portal.traversal.PortalEntityInitialization;
import java.util.function.Consumer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerEntity.class)
abstract class LegacyEntityPairingMixin {
  @Shadow @Final private Entity entity;

  @Inject(method = "sendPairingData", at = @At("TAIL"), require = 1, allow = 1)
  private void portalix$initialState(ServerPlayer observer,
      Consumer<Packet<? super ClientGamePacketListener>> packets, CallbackInfo callback) {
    PortalEntityInitialization.send(entity, observer, packets);
  }
}
