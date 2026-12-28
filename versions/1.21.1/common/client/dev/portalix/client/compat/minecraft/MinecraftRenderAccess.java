package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.portalix.client.mixin.camera.CameraNearPlaneAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class MinecraftRenderAccess {
  private MinecraftRenderAccess() {}

  public static int frameRateLimit(Minecraft client) {
    return client.options.framerateLimit().get();
  }

  public static double chunkSectionFadeSeconds() {
    // 1.21.1 has no native section fade. Use the shared horizon fallback.
    return 0;
  }

  public static Camera camera(Minecraft client) {
    return client.gameRenderer.getMainCamera();
  }

  public static Camera.NearPlane nearPlane(Camera camera, float fov, float near, float aspect) {
    double halfHeight = Math.tan(Math.toRadians(fov) / 2) * near;
    return CameraNearPlaneAccessor.portalix$create(
        new Vec3(camera.getLookVector()).scale(near),
        new Vec3(camera.getLeftVector()).scale(halfHeight * aspect),
        new Vec3(camera.getUpVector()).scale(halfHeight));
  }

  public static EntityRenderDispatcher entityDispatcher(Minecraft client) {
    return client.getEntityRenderDispatcher();
  }

  public static RenderTarget mainTarget(Minecraft client) {
    return client.getMainRenderTarget();
  }

  public static boolean zeroToOneDepth() {
    return false;
  }

  public static boolean solidRender(ClientLevel level, BlockPos pos) {
    return level.getBlockState(pos).isSolidRender(level, pos);
  }

  public static boolean openGl() {
    return true;
  }

  public static boolean hardwareClipping() {
    return false;
  }
}
