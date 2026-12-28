package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.portalix.client.mixin.camera.CameraNearPlaneAccessor;
import dev.portalix.client.mixin.feature.RenderSetupAccessor;
import dev.portalix.client.mixin.feature.RenderTypeStateAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class MinecraftRenderAccess {
  private MinecraftRenderAccess() {}

  public static int frameRateLimit(Minecraft client) {
    return client.getFramerateLimitTracker().getFramerateLimit();
  }

  public static double chunkSectionFadeSeconds() {
    return Minecraft.getInstance().options.chunkSectionFadeInTime().get();
  }

  public static Camera camera(Minecraft client) {
    return client.gameRenderer.getMainCamera();
  }

  public static Camera.NearPlane nearPlane(Camera camera, float fov, float near, float aspect) {
    double halfHeight = Math.tan(Math.toRadians(fov) / 2) * near;
    return CameraNearPlaneAccessor.portalix$create(
        new Vec3(camera.forwardVector()).scale(near),
        new Vec3(camera.leftVector()).scale(halfHeight * aspect),
        new Vec3(camera.upVector()).scale(halfHeight));
  }

  public static EntityRenderDispatcher entityDispatcher(Minecraft client) {
    return client.getEntityRenderDispatcher();
  }

  public static int packLight(int block, int sky) {
    return LightTexture.pack(block, sky);
  }

  public static RenderTarget mainTarget(Minecraft client) {
    return client.getMainRenderTarget();
  }

  public static CloudRenderer clouds(LevelRenderer renderer) {
    return renderer.getCloudRenderer();
  }

  public static SectionOcclusionGraph occlusionGraph(LevelRenderer renderer) {
    return renderer.getSectionOcclusionGraph();
  }

  public static OutputTarget outputTarget(RenderType type) {
    return ((RenderSetupAccessor) (Object) ((RenderTypeStateAccessor) type).portalix$state()).portalix$outputTarget();
  }

  public static boolean zeroToOneDepth() {
    return false;
  }

  public static boolean solidRender(ClientLevel level, BlockPos pos) {
    return level.getBlockState(pos).isSolidRender();
  }

  public static boolean openGl() {
    return true;
  }

  public static boolean hardwareClipping() {
    return true;
  }
}
