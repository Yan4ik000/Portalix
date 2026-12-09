package dev.portalix.client.compat.sodium.v08;

import dev.portalix.client.portal.scene.PortalSceneFrame;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;

public record SodiumViewCamera(Vec3 position, Frustum frustum) {
  public static SodiumViewCamera current() {
    var state = PortalSceneFrame.currentCameraState();
    return state == null ? null : new SodiumViewCamera(state.pos, state.cullFrustum);
  }

  public static SodiumViewCamera portal() {
    var state = PortalSceneFrame.cameraState();
    return new SodiumViewCamera(state.pos, state.cullFrustum);
  }
}
