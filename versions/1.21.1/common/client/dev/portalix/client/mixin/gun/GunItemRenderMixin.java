package dev.portalix.client.mixin.gun;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.PortalixMod;
import dev.portalix.client.gun.render.PortalGunItemRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
abstract class GunItemRenderMixin {
  // 1.21.1 discards the owner between renderStatic and render. Capture held items while
  // it is still available so each remote player uses their own indicator and carry state.
  @Inject(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
      at = @At("HEAD"), cancellable = true)
  private void portalix$held(LivingEntity owner, ItemStack stack, ItemDisplayContext context,
      boolean left, PoseStack pose, MultiBufferSource buffers, Level level, int light, int overlay,
      int seed, CallbackInfo callback) {
    if (owner == null || context == ItemDisplayContext.GROUND || !PortalixMod.isPortalix(stack)) return;
    PortalGunItemRenderer.renderItem(stack, owner.getId(), context, pose, light, 0);
    callback.cancel();
  }

  @Inject(method = "render", at = @At("HEAD"), cancellable = true)
  private void portalix$item(ItemStack stack, ItemDisplayContext context, boolean left,
      PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel model,
      CallbackInfo callback) {
    if (!PortalixMod.isPortalix(stack)) return;
    // ItemEntityRenderer lifts the origin using the baked model's scale before calling render.
    float lift = context == ItemDisplayContext.GROUND
        ? .25F * model.getTransforms().ground.scale.y() : 0;
    PortalGunItemRenderer.renderItem(stack, -1, context, pose, light, lift);
    callback.cancel();
  }
}
