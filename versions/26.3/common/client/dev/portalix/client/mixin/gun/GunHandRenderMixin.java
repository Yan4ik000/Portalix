package dev.portalix.client.mixin.gun;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.gun.render.GunHandRenderer;
import dev.portalix.client.gun.render.PortalGunItemRenderer;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class GunHandRenderMixin {
  @WrapWithCondition(method = "submitHandsWithItems", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;submitArmWithItem(Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
  private boolean portalix$hand(
      FirstPersonHandsAndItemsRenderer renderer,
      PlayerRenderState player,
      FirstPersonHandsAndItemsRenderState state,
      float partial,
      float pitch,
      InteractionHand hand,
      float attack,
      ItemStack stack,
      float equip,
      PoseStack pose,
      SubmitNodeCollector collector,
      int light) {
    return GunHandRenderer.renderVanillaArm(hand, stack, state.mainHandItem, displayed ->
        PortalGunItemRenderer.hand(
            pose, collector, light, partial, player.avatarRenderState.mainArm == HumanoidArm.LEFT, displayed));
  }
}
