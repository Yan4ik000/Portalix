package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.LightCoordsUtil;

public final class MinecraftRenderAccess {
  private MinecraftRenderAccess() {}

  public static Camera camera(Minecraft client) {
    return client.gameRenderer.getMainCamera();
  }

  public static EntityRenderDispatcher entityDispatcher(Minecraft client) {
    return client.getEntityRenderDispatcher();
  }

  public static int packLight(int block, int sky) {
    return LightCoordsUtil.pack(block, sky);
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

  public static SectionRenderDispatcher sectionDispatcher(LevelRenderer renderer) {
    return renderer.getSectionRenderDispatcher();
  }

  public static boolean zeroToOneDepth() {
    return RenderSystem.getDevice().isZZeroToOne();
  }

  public static boolean hardwareClipping() {
    return true;
  }
}
