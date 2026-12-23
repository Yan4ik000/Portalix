package dev.portalix.client.mixin.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntityRenderDispatcher.class)
abstract class PortalBlockEntityRangeMixin {
  @Inject(method = "render", at = @At("HEAD"), cancellable = true)
  private void portalix$viewColumn(BlockEntity entity, float partial, PoseStack pose,
      MultiBufferSource buffers, CallbackInfo ci) {
    var view = PortalSceneFrame.currentCameraState();
    if (view == null) return;
    var window = ((PortalFrustumState) view.cullFrustum).portalix$terrainWindow();
    if (window == null) return;
    // Global block entities such as beacons bypass terrain lists and can span the whole column.
    var pos = entity.getBlockPos();
    if (!window.containsOffset(SectionPos.blockToSectionCoord(pos.getX()) - window.center().x(), 0,
        SectionPos.blockToSectionCoord(pos.getZ()) - window.center().z())) ci.cancel();
  }
}
