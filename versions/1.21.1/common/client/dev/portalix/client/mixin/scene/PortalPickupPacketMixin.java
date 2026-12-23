package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.particle.PortalPickupParticle;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
abstract class PortalPickupPacketMixin {
  @WrapOperation(method = "handleTakeItemEntity", at = @At(value = "NEW",
      target = "net/minecraft/client/particle/ItemPickupParticle"), require = 1, allow = 1)
  private ItemPickupParticle portalix$pickup(EntityRenderDispatcher dispatcher, RenderBuffers buffers,
      ClientLevel level, Entity item, Entity target, Operation<ItemPickupParticle> original,
      ClientboundTakeItemEntityPacket packet) {
    return packet instanceof PortalPickupParticle.Event routed
        ? new PortalPickupParticle(dispatcher, buffers, level, item, target,
            routed.route().entry(), routed.route().exit())
        : original.call(dispatcher, buffers, level, item, target);
  }
}
