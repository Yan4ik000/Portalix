package dev.portalix.mixin.traversal;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.platform.PortalPlatform;
import dev.portalix.portal.traversal.PortalEntityInitialization;
import dev.portalix.portal.traversal.PortalTrackingSender;
import dev.portalix.portal.traversal.ProjectileStateSync;
import dev.portalix.server.PortalEntityTracking;
import java.util.function.Consumer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerEntity;
import net.neoforged.neoforge.network.bundle.PacketAndPayloadAcceptor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerEntity.class)
public abstract class PortalEntitySyncMixin {
  @Shadow @Final private Entity entity;
  @Unique private PortalTrackingSender portalix$trackingSender;

  @ModifyExpressionValue(method = "sendPairingData(Lnet/minecraft/server/level/ServerPlayer;Lnet/neoforged/neoforge/network/bundle/PacketAndPayloadAcceptor;)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isPassenger()Z"),
      require = 1, allow = 1)
  private boolean portalix$knownVehicle(boolean passenger, @Local(argsOnly = true) ServerPlayer observer) {
    return passenger && PortalEntityTracking.tracksVehicle(entity.getVehicle(), observer);
  }

  @Inject(method = "sendPairingData(Lnet/minecraft/server/level/ServerPlayer;Lnet/neoforged/neoforge/network/bundle/PacketAndPayloadAcceptor;)V",
      at = @At("TAIL"), require = 1, allow = 1)
  private void portalix$initialState(ServerPlayer observer,
      PacketAndPayloadAcceptor<ClientGamePacketListener> packets, CallbackInfo callback) {
    PortalEntityInitialization.send(entity, observer, packets::accept);
  }

  @ModifyVariable(method = "<init>", at = @At("LOAD"), argsOnly = true, require = 1, allow = 1)
  private Consumer<Packet<?>> portalix$sender(
      Consumer<Packet<?>> original, @Local(argsOnly = true) Entity entity) {
    return portalix$trackingSender = new PortalTrackingSender(entity, original);
  }

  @Inject(method = "broadcastAndSend", at = @At("HEAD"), cancellable = true)
  private void portalix$includeSelf(Packet<?> packet, CallbackInfo ci) {
    if (portalix$trackingSender.collect(packet, true)) ci.cancel();
  }

  @WrapMethod(method = "sendChanges")
  private void portalix$tracking(Operation<Void> original) {
    var sender = portalix$trackingSender;
    sender.begin();
    try {
      original.call();
      sender.finish();
      ProjectileStateSync.afterTracking(entity);
      // Remote interpolation must receive the crossing before its attachment pose update.
      PortalPlatform.INSTANCE.syncPortalData(entity);
    } finally {
      sender.clear();
    }
  }
}
