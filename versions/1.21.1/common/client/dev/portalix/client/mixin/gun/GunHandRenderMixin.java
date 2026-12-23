package dev.portalix.client.mixin.gun;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.PortalixMod;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.gun.render.PortalGunItemRenderer;
import dev.portalix.client.mixin.entity.EntityRendererAccessor;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.portal.traversal.PortalEntityCollisions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class GunHandRenderMixin {
  @Shadow @Final private Minecraft minecraft;
  @Shadow private ItemStack mainHandItem;
  @Shadow private float mainHandHeight;
  @Shadow private float oMainHandHeight;

  // Iris bypasses GameRenderer.renderItemInHand. Both paths reach this method
  // even when the interpolated player light probe is still behind the portal.
  @ModifyVariable(method = "renderHandsWithItems", at = @At("HEAD"), argsOnly = true, ordinal = 0)
  private int portalix$handLight(int light) {
    var view = PortalCameraController.currentView();
    var player = minecraft.player;
    if (view == null || player == null
        || !PortalCameraController.active() && PortalEntityCollisions.intersectingPortal(player) == null)
      return light;
    var renderer = (EntityRendererAccessor) minecraft.getEntityRenderDispatcher().getRenderer(player);
    var probe = BlockPos.containing(view.position());
    return LightTexture.pack(renderer.portalix$blockLight(player, probe), renderer.portalix$skyLight(player, probe));
  }

  @Inject(method = "tick", at = @At("TAIL"))
  private void portalix$deferItemEquip(CallbackInfo ci) {
    if (!PortalixClient.displayedGun().isEmpty()) {
      mainHandItem = minecraft.player.getMainHandItem();
      mainHandHeight = 0.0F;
      oMainHandHeight = 0.0F;
    }
  }

  @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
  private void portalix$hand(
      AbstractClientPlayer player,
      float partial,
      float pitch,
      InteractionHand hand,
      float attack,
      ItemStack stack,
      float equip,
      PoseStack pose,
      MultiBufferSource buffers,
      int light,
      CallbackInfo ci) {
    if (hand == InteractionHand.MAIN_HAND) {
      ItemStack displayed = PortalixClient.displayedGun();
      if (!displayed.isEmpty()) {
        PortalGunItemRenderer.hand(
            pose, light, partial, player.getMainArm() == HumanoidArm.LEFT, displayed);
        ci.cancel();
      } else if (PortalixMod.isPortalix(stack)) {
        ci.cancel();
      }
    } else if (PortalixMod.isHoldingPortalix(player) || PortalixMod.isPortalix(stack)) {
      ci.cancel();
    }
  }
}
