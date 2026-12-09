package dev.portalix.client.portal.terrain;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.culling.Frustum;
import dev.portalix.client.portal.scene.PortalCameraRenderState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

public interface PortalTerrainGraphAccess {
  void portalix$viewArea(ViewArea area);

  LongSet portalix$expectedChunks();

  PortalOcclusionContext.Snapshot portalix$visibility();

  boolean portalix$ready(Vec3 camera);

  boolean portalix$settled(Vec3 camera);

  boolean portalix$occludes(PortalCameraRenderState camera, AABB bounds);

  void portalix$initialVisibility(
      PortalCameraRenderState camera,
      Frustum frustum,
      List<RenderSection> visible,
      List<RenderSection> nearby);
}
