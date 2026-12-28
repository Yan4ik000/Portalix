package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.particle.PortalPickupEvent;
import dev.portalix.client.particle.PortalPickupParticle;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
abstract class PortalPickupPacketMixin {
  @WrapOperation(method = "handleTakeItemEntity", at = @At(value = "NEW",
      target = "net/minecraft/client/particle/ItemPickupParticle"), require = 1, allow = 1)
  private ItemPickupParticle portalix$pickup(ClientLevel level, EntityRenderState item, Entity target,
      Vec3 motion, Operation<ItemPickupParticle> original, ClientboundTakeItemEntityPacket packet) {
    var route = PortalPickupEvent.route(packet);
    return route != null
        ? new PortalPickupParticle(level, item, target, motion, route.entry(), route.exit())
        : original.call(level, item, target, motion);
  }
}
