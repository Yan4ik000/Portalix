package dev.portalix.client.portal.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.platform.ClientPlatform;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;

public final class PortalEntityRenderHooks {
  private PortalEntityRenderHooks() {}

  public static void extractParts(
      Frustum frustum, DeltaTracker delta, LevelRenderState output, boolean showOutlines) {
    var client = Minecraft.getInstance();
    PortalEntityScenes.extractParts(frustum, delta, (entity, state) -> {
      output.entityRenderStates.add(state);
      if (showOutlines && (state.appearsGlowing()
          || ClientPlatform.INSTANCE.hasCustomOutline(entity, client.player))) {
        output.haveGlowingEntities = true;
      }
    });
  }

  public static void submit(
      EntityRenderDispatcher dispatcher,
      EntityRenderState state,
      CameraRenderState camera,
      double x,
      double y,
      double z,
      PoseStack poses,
      SubmitNodeCollector collector,
      Operation<Void> original) {
    var slices = ((PortalEntityRenderStateAccess) state).portalix$slices();
    if (slices == null) {
      original.call(dispatcher, state, camera, x, y, z, poses, collector);
      return;
    }
    PortalEntityScenes.submitSlices(
        state, slices, camera.pos, camera.orientation, poses, collector,
        (position, orientation, pitch, yaw) -> {
          var localCamera = camera;
          if (orientation != null) {
            localCamera = new CameraRenderState();
            localCamera.pos = position;
            localCamera.orientation = orientation;
            if (state instanceof DisplayEntityRenderState display) {
              display.cameraXRot = pitch;
              display.cameraYRot = yaw;
            }
          }
          original.call(dispatcher, state, localCamera, 0.0, 0.0, 0.0, poses, collector);
        });
  }
}
